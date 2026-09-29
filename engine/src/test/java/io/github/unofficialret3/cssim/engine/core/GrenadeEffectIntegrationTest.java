package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalogLoader;
import io.github.unofficialret3.cssim.engine.economy.EconomyRules;
import io.github.unofficialret3.cssim.engine.economy.Loadout;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer;
import io.github.unofficialret3.cssim.engine.utility.FlashBang;
import io.github.unofficialret3.cssim.engine.utility.GrenadeFlight;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Controlled Gate 3 probes through the real round scheduler and sight blockers. */
class GrenadeEffectIntegrationTest {
    private static GridMap map(String cells) {
        return GridMapLoader.load("""
                {"mapId":"gate3","cellSize":32,"width":%d,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},
                          "#":{"walkable":false,"blocksSight":true}},
                "cells":["%s"],"zoneLegend":{".":null,"#":null},"zones":["%s"]}
                """.formatted(cells.length(), cells, ".".repeat(cells.length())));
    }

    private static GridMap threeRowMap(String north) {
        return GridMapLoader.load("""
                {"mapId":"gate3-cover","cellSize":32,"width":7,"height":3,
                "legend":{".":{"walkable":true,"blocksSight":false},
                          "#":{"walkable":false,"blocksSight":true}},
                "cells":["%s",".......","......."],
                "zoneLegend":{".":null},"zones":[".......",".......","......."]}
                """.formatted(north));
    }

    private static Player player(GridMap map, int id, Side side, int x) {
        return new Player(new PlayerId(id), side,
                new Mover(map, map.cellCenter(new GridPosition(x, 0)), 100), Attributes.AVERAGE);
    }

    private static Fixture fixture(GridMap map, List<Player> players, List<SightBlocker> extra,
                                   double... facing) {
        List<SightBlocker> blockers = new ArrayList<>();
        blockers.add(new StaticSightBlocker(map));
        blockers.addAll(extra);
        RoundDriver driver = new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId id) { return facing[id.value()]; }
        };
        RoundState round = new RoundState(new RoundRules(300, 32, 100, 400, List.of()),
                map, players, players.get(0).id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 37L);
        WeaponDefinition weapon = new WeaponDefinition("probe", "Probe", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 0.01, 0.7, 0.97, 4, 600);
        return new Fixture(engine, new RoundSimulator(engine, round, map, blockers, weapon, driver));
    }

    private static void advance(Fixture fixture, int ticks) {
        for (int i = 0; i < ticks; i++) fixture.simulator().advanceOneTick();
    }

    private static List<PlayerBlinded> blindEvents(Fixture fixture, Player victim) {
        return fixture.engine().state().eventStream().events().stream()
                .filter(PlayerBlinded.class::isInstance).map(PlayerBlinded.class::cast)
                .filter(e -> e.victim().equals(victim.id())).toList();
    }

    @Test
    void flashRequiresFacingAndStaticOrDynamicLineOfSight() {
        for (String caseName : List.of("clear", "turned", "wall", "smoke")) {
            GridMap map = map(caseName.equals("wall") ? "..#...." : ".......");
            Player thrower = player(map, 0, Side.T, 0);
            Player victim = player(map, 1, Side.CT, 6);
            List<SightBlocker> extra = caseName.equals("smoke")
                    ? List.of(new SmokeCloud(new GridPosition(3, 0), 0, 0, 10, 0.5)) : List.of();
            Fixture fixture = fixture(map, List.of(thrower, victim), extra,
                    0, caseName.equals("turned") ? 0 : 180);
            fixture.simulator().throwFlash(thrower.id(), new GridPosition(1, 0));
            advance(fixture, GrenadeFlight.ticksBetween(new GridPosition(0, 0), new GridPosition(1, 0)));
            assertEquals(caseName.equals("clear") ? 1 : 0, blindEvents(fixture, victim).size(), caseName);
            assertEquals(caseName.equals("clear"), victim.isFullyBlind(fixture.engine().state().tickIndex()), caseName);
        }
    }

    @Test
    void flashDistanceControlsActualEventAndEffectiveBlindWindow() {
        GridMap map = map(".".repeat(55));
        Player thrower = player(map, 0, Side.T, 0);
        Player near = player(map, 1, Side.CT, 3);
        Player far = player(map, 2, Side.CT, 20);
        Player beyond = player(map, 3, Side.CT, 53);
        Fixture fixture = fixture(map, List.of(thrower, near, far, beyond), List.of(), 0, 180, 180, 180);
        fixture.simulator().throwFlash(thrower.id(), new GridPosition(1, 0));
        advance(fixture, 1);
        assertEquals(new FlashBang.Exposure(48, 29), exposure(blindEvents(fixture, near)),
                "64 units gives 0.96 of the declared 50/30-tick maximum");
        assertEquals(new FlashBang.Exposure(31, 19), exposure(blindEvents(fixture, far)),
                "608 units gives 0.62 of the declared 50/30-tick maximum");
        assertTrue(blindEvents(fixture, beyond).isEmpty(), "52 cells = 1664 units, beyond the 1600-unit cutoff");
        assertTrue(near.isFullyBlind(1));
        assertTrue(far.isFullyBlind(1));
        assertFalse(beyond.isFullyBlind(1));
        assertTrue(exposure(blindEvents(fixture, near)).fullBlindTicks()
                > exposure(blindEvents(fixture, far)).fullBlindTicks());
    }

    private static FlashBang.Exposure exposure(List<PlayerBlinded> events) {
        assertEquals(1, events.size());
        return new FlashBang.Exposure(events.get(0).fullBlindTicks(), events.get(0).fadeTicks());
    }

    @Test
    void weakerOverlappingFlashCannotShortenExistingEffectiveExposure() {
        GridMap map = map(".".repeat(12));
        Player thrower = player(map, 0, Side.T, 1);
        Player victim = player(map, 1, Side.CT, 10);
        Fixture fixture = fixture(map, List.of(thrower, victim), List.of(), 0, 180);
        fixture.simulator().throwFlash(thrower.id(), new GridPosition(10, 0));
        advance(fixture, GrenadeFlight.ticksBetween(new GridPosition(1, 0), new GridPosition(10, 0)));
        int strongTick = blindEvents(fixture, victim).get(0).tickIndex();
        assertEquals(FlashBang.MAX_FULL_BLIND_TICKS, blindEvents(fixture, victim).get(0).fullBlindTicks());
        fixture.simulator().throwFlash(thrower.id(), new GridPosition(2, 0));
        advance(fixture, 1);
        assertEquals(2, blindEvents(fixture, victim).size());
        assertTrue(blindEvents(fixture, victim).get(1).fullBlindTicks() < FlashBang.MAX_FULL_BLIND_TICKS);
        advance(fixture, strongTick + FlashBang.MAX_FULL_BLIND_TICKS - 1
                - fixture.engine().state().tickIndex());
        assertTrue(victim.isFullyBlind(fixture.engine().state().tickIndex()));
        advance(fixture, 1);
        assertFalse(victim.isFullyBlind(fixture.engine().state().tickIndex()));
        assertEquals(1.0, victim.flashPenalty(fixture.engine().state().tickIndex()), 1e-9);
        advance(fixture, FlashBang.MAX_FADE_TICKS);
        assertEquals(0.0, victim.flashPenalty(fixture.engine().state().tickIndex()), 1e-9);
    }

    @Test
    void overlappingSmokesBlockUntilTheLastCloudExpires() {
        GridMap map = map(".......");
        Player thrower = player(map, 0, Side.T, 1);
        Player victim = player(map, 1, Side.CT, 5);
        SmokeCloud first = new SmokeCloud(new GridPosition(3, 0), 0, 0, 3, 0.5);
        SmokeCloud second = new SmokeCloud(new GridPosition(3, 0), 1, 1, 3, 0.5);
        Fixture fixture = fixture(map, List.of(thrower, victim), List.of(first, second), 0, 180);
        assertFalse(fixture.simulator().canSee(thrower.id(), victim.id()));
        advance(fixture, 2);
        assertFalse(fixture.simulator().canSee(thrower.id(), victim.id()));
        advance(fixture, 1);
        assertFalse(fixture.simulator().canSee(thrower.id(), victim.id()), "second cloud still active");
        advance(fixture, 2);
        assertTrue(fixture.simulator().canSee(thrower.id(), victim.id()));
    }

    @Test
    void changingOffLineDirectionalCoverDoesNotChangeDamageOrArmor() throws Exception {
        GridMap open = threeRowMap(".......");
        GridMap covered = threeRowMap("....#..");
        assertFalse(SpatialAtlasComputer.compute(open).approaches(12)
                .equals(SpatialAtlasComputer.compute(covered).approaches(12)),
                "the off-line wall must actually change the static directional opportunities");
        CombatResult a = combatResult(open);
        CombatResult b = combatResult(covered);
        assertFalse(a.damage().isEmpty(), "the controlled sightline must produce actual shots");
        assertTrue(a.remainingArmor() < 100, "at least one hit must actually deplete armor");
        assertEquals(a.damage(), b.damage(), "the changed spatial feature cannot enter the damage calculation");
        assertEquals(a.remainingArmor(), b.remainingArmor(), "armor depletion is tied to hits, not cover scores");
    }

    private static CombatResult combatResult(GridMap map) throws Exception {
        Path data = Path.of(System.getProperty("cssim.dataDir"));
        EconomyRules rules = EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"),
                WeaponCatalogLoader.load(data.resolve("weapons.json")));
        Player victim = new Player(new PlayerId(1), Side.CT,
                new Mover(map, map.cellCenter(new GridPosition(5, 1)), 100), Attributes.AVERAGE);
        // Place the T on the same middle-row sightline as the CT.
        Player attacker = new Player(new PlayerId(0), Side.T,
                new Mover(map, map.cellCenter(new GridPosition(1, 1)), 100), Attributes.AVERAGE);
        attacker.equip(new Loadout("ak_47", "glock_18", 0, false, false, 0, 0), rules);
        victim.equip(new Loadout("", "usp_s", 100, true, false, 0, 0), rules);
        Fixture fixture = fixture(map, List.of(attacker, victim), List.of(), 0, 180);
        advance(fixture, 30);
        List<Double> damage = fixture.engine().state().eventStream().events().stream()
                .filter(Damage.class::isInstance).map(Damage.class::cast)
                .filter(e -> e.attacker().equals(attacker.id())).map(Damage::amount).toList();
        return new CombatResult(damage, victim.loadout().orElseThrow().armor());
    }

    private record CombatResult(List<Double> damage, int remainingArmor) { }

    private record Fixture(Engine engine, RoundSimulator simulator) { }
}
