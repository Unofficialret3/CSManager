package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.utility.GrenadeFlight;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Roadmap H2: proves a thrown flashbang actually blinds a player who had it in view,
 * leaves an out-of-view player untouched, and that {@code sees()}/{@code tReact} pick
 * the resulting state up automatically once {@link RoundSimulator} drives it.
 */
class FlashInRoundSimulatorTest {

    private static GridMap openMap(int width) {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": %d,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["%s"],
                  "zoneLegend": { ".": null },
                  "zones": ["%s"]
                }
                """.formatted(width, ".".repeat(width), ".".repeat(width));
        return GridMapLoader.load(json);
    }

    private static GridMap wallSeparatedMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 5,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": ["..#.."],
                  "zoneLegend": { ".": null, "#": null },
                  "zones": ["....."]
                }
                """;
        return GridMapLoader.load(json);
    }

    /** Near-harmless (baseDamage 1) so nobody dies mid-test before the flash lands. */
    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                1, 0.7, 0.97, 4.0, 600);
    }

    private static Player player(GridMap map, int id, Side side, GridPosition at) {
        Mover mover = new Mover(map, map.cellCenter(at), 100.0);
        return new Player(new PlayerId(id), side, mover, Attributes.AVERAGE);
    }

    private static RoundDriver facingEachOther(List<Player> players) {
        return new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId id) {
                return players.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow().side() == Side.T ? 0 : 180;
            }
        };
    }

    private static RoundSimulator simulator(GridMap map, List<Player> players, List<SightBlocker> blockers) {
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, players.get(0).id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        return new RoundSimulator(engine, round, map, blockers, weapon(), facingEachOther(players));
    }

    @Test
    void throwFlashBlindsAVictimWhoHadItInView() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundSimulator simulator = simulator(map, players, List.of(new StaticSightBlocker(map)));

        // ct faces 180 (toward -x), so the detonation point at (5,0) is squarely in its FOV.
        simulator.throwFlash(t.id(), new GridPosition(5, 0));
        int flightTicks = GrenadeFlight.ticksBetween(new GridPosition(4, 0), new GridPosition(5, 0));

        for (int i = 0; i < flightTicks; i++) {
            simulator.advanceOneTick();
        }

        assertTrue(ct.isFullyBlind(flightTicks), "ct had the detonation in view (FOV + LOS)");
    }

    @Test
    void throwFlashEmitsUtilityThrownImmediately() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        simulator.throwFlash(t.id(), new GridPosition(5, 0));

        List<UtilityThrown> thrown = engine.state().eventStream().events().stream()
                .filter(UtilityThrown.class::isInstance).map(UtilityThrown.class::cast).toList();
        assertEquals(1, thrown.size());
        assertEquals(t.id(), thrown.get(0).thrower());
        assertEquals(UtilityKind.FLASH, thrown.get(0).kind());
        assertEquals(new GridPosition(5, 0), thrown.get(0).target());
    }

    @Test
    void detonationEmitsPlayerBlindedOnlyForTheExposedVictim() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        simulator.throwFlash(t.id(), new GridPosition(5, 0));
        int flightTicks = GrenadeFlight.ticksBetween(new GridPosition(4, 0), new GridPosition(5, 0));
        for (int i = 0; i < flightTicks; i++) {
            simulator.advanceOneTick();
        }

        List<PlayerBlinded> blinded = engine.state().eventStream().events().stream()
                .filter(PlayerBlinded.class::isInstance).map(PlayerBlinded.class::cast).toList();
        // t faces east straight at its own throw, ct faces west straight at it too - both
        // equidistant (1 cell) and both in FOV+LOS, so the thrower flashes themself as well
        // as ct (no side/team exemption, roadmap H2).
        assertEquals(2, blinded.size());
        assertTrue(blinded.stream().allMatch(b -> b.thrower().equals(t.id())));
        assertEquals(Set.of(t.id(), ct.id()), blinded.stream().map(PlayerBlinded::victim).collect(Collectors.toSet()));
    }

    @Test
    void detonationBehindAWallDoesNotBlindTheVictimOnTheOtherSide() {
        GridMap map = wallSeparatedMap();
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(4, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        simulator.throwFlash(t.id(), new GridPosition(1, 0));
        int flightTicks = GrenadeFlight.ticksBetween(new GridPosition(0, 0), new GridPosition(1, 0));
        for (int i = 0; i < flightTicks; i++) {
            simulator.advanceOneTick();
        }

        // t threw it right in front of itself (self-flash, no exemption), but the wall at
        // (2,0) blocks ct's LOS from (4,0) - only t appears as a victim.
        List<PlayerBlinded> blinded = engine.state().eventStream().events().stream()
                .filter(PlayerBlinded.class::isInstance).map(PlayerBlinded.class::cast).toList();
        assertEquals(1, blinded.size());
        assertEquals(t.id(), blinded.get(0).victim());
    }

    @Test
    void throwFlashDoesNotBlindAVictimBehindAWall() {
        GridMap map = wallSeparatedMap();
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(4, 0));
        List<Player> players = List.of(t, ct);
        RoundSimulator simulator = simulator(map, players, List.of(new StaticSightBlocker(map)));

        // Detonating right next to the thrower, on the thrower's own side of the wall -
        // ct at (4,0) has no LOS through the wall at (2,0) to see it.
        simulator.throwFlash(t.id(), new GridPosition(1, 0));
        int flightTicks = GrenadeFlight.ticksBetween(new GridPosition(0, 0), new GridPosition(1, 0));

        for (int i = 0; i < flightTicks; i++) {
            simulator.advanceOneTick();
        }

        assertFalse(ct.isFullyBlind(flightTicks), "the wall blocks ct's LOS to the detonation point");
    }

    @Test
    void aFullyBlindPlayerCannotSeeAnyoneEvenWithClearLosAndFov() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundSimulator simulator = simulator(map, players, List.of(new StaticSightBlocker(map)));

        simulator.throwFlash(t.id(), new GridPosition(6, 0)); // detonate right on ct's own cell
        int flightTicks = GrenadeFlight.ticksBetween(new GridPosition(4, 0), new GridPosition(6, 0));
        for (int i = 0; i < flightTicks; i++) {
            simulator.advanceOneTick();
        }

        assertTrue(ct.isFullyBlind(flightTicks));
        assertFalse(simulator.seesForTest(ct, t), "a fully blind player can't see anyone, regardless of LOS/FOV");
    }

    @Test
    void throwingAFlashDoesNotDisturbEventHashDeterminism() {
        String hashA = runWithFlashAndHash(42L, true);
        String hashB = runWithFlashAndHash(42L, true);

        assertEquals(hashA, hashB);
    }

    /**
     * Same-seed-twice (above) proves internal repeatability, but not that {@code
     * throwFlash}/detonation never draws from the match RNG - a run that consumed an
     * extra draw would still match itself on a second run with the same seed. This
     * test isolates that specifically: {@code t} and {@code ct} are on opposite sides
     * of a wall with no LOS to each other or to the detonation point (behind the wall
     * from both), so nothing except the flash-throwing code itself could touch the RNG
     * during the run. If {@code throwFlash}/{@code detonateFlash} ever drew from it,
     * the "with flash" run's RNG would sit one or more draws further along than the
     * "without flash" run's - and since {@link Rng} wraps a fixed seeded sequence,
     * every subsequent draw would then diverge between the two.
     */
    @Test
    void throwingAFlashConsumesNoRngDraws() {
        Rng rngAfterFlash = finalRngState(42L, true);
        Rng rngWithoutFlash = finalRngState(42L, false);

        for (int i = 0; i < 20; i++) {
            assertEquals(rngWithoutFlash.nextDouble(), rngAfterFlash.nextDouble(),
                    "draw #" + i + " diverged - something in the flash path consumed the match RNG");
        }
    }

    private static Rng finalRngState(long seed, boolean withFlash) {
        GridMap map = wallSeparatedMap();
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(4, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), seed);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        if (withFlash) {
            // Detonates at (1,0) - on the thrower's own side of the wall at (2,0), so
            // neither player (nor the detonation point itself, from ct's side) ever has
            // LOS across it; sees() stays false throughout, so no acquisition/relay
            // RNG draw happens either, isolating this to the flash path alone.
            simulator.throwFlash(t.id(), new GridPosition(1, 0));
        }
        for (int i = 0; i < 40 && !round.isOver(); i++) {
            simulator.advanceOneTick();
        }
        return engine.state().rng();
    }

    private static String runWithFlashAndHash(long seed, boolean withFlash) {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), seed);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        if (withFlash) {
            simulator.throwFlash(t.id(), new GridPosition(5, 0));
        }
        for (int i = 0; i < 40 && !round.isOver(); i++) {
            simulator.advanceOneTick();
        }
        return engine.state().eventStream().contentHash();
    }
}
