package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Impact observations must precede death/depletion and remain behaviorally inert. */
class CombatImpactObservationTest {
    private record Fixture(Engine engine, RoundState round, RoundSimulator simulator, Player victim) { }

    /** Small stationary geometry isolates facing, blindness and finite armor. */
    private static Fixture fixture(boolean equipped, boolean facesShooter, boolean blind) throws Exception {
        var map = GridMapLoader.load("""
                {"mapId":"impact-test","cellSize":32,"width":5,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},"cells":["....."],
                "zoneLegend":{".":null},"zones":["....."]}
                """);
        var weapon = new WeaponDefinition("impact_test", "Impact test", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 1, 5, .5, 1, 4, 600);
        var players = new ArrayList<Player>();
        for (int id = 1; id <= 3; id++) {
            var side = id == 1 ? Side.T : Side.CT;
            var attributes = id == 1 ? new Attributes(100,100,100,100,100,100,50) : Attributes.AVERAGE;
            players.add(new Player(new PlayerId(id), side,
                    new Mover(map, map.cellCenter(new GridPosition(id == 1 ? 0 : id + 1, 0)), 100), attributes));
        }
        if (equipped) {
            var data = Path.of(System.getProperty("cssim.dataDir"));
            var weapons = new ArrayList<>(WeaponCatalogLoader.load(data.resolve("weapons.json")).weapons());
            weapons.add(weapon);
            var rules = EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"),
                    new WeaponCatalog("impact-fixture", weapons));
            for (var player : players) player.equip(new Loadout("impact_test", "",
                    player.id().value() == 2 ? 3 : 100, true, false, 0, 0), rules);
        }
        var victim = players.get(1);
        if (blind) victim.applyFlash(0, 200, 10);
        var round = new RoundState(new RoundRules(300, 1, 100, 400, List.of()), map, players, players.getFirst().id());
        var engine = new Engine(new MatchSetup(map.mapId()), 7);
        var driver = new RoundDriver() {
            @Override public void advanceOneTick(RoundState ignored) { }
            @Override public double facingDegrees(PlayerId id) {
                return id.value() == 1 || id.value() == 2 && !facesShooter ? 0 : 180;
            }
        };
        return new Fixture(engine, round, new RoundSimulator(engine, round, map,
                List.of(new StaticSightBlocker(map)), weapon, driver), victim);
    }

    /** Drain each tick before advancing again, just as a sidecar consumer must. */
    private static List<CombatImpactObservation> run(Fixture fixture, boolean observe) {
        if (observe) fixture.simulator().enableCombatImpactObservations();
        var all = new ArrayList<CombatImpactObservation>();
        while (!fixture.round().isOver()) {
            fixture.simulator().advanceOneTick();
            var tick = fixture.simulator().combatImpactObservations();
            assertThrows(UnsupportedOperationException.class, () -> tick.add(null));
            all.addAll(tick);
        }
        return all;
    }

    @Test void observationDoesNotChangeEventsOrDownstreamRng() throws Exception {
        var off = fixture(true, true, false);
        var on = fixture(true, true, false);
        assertTrue(run(off, false).isEmpty());
        assertFalse(run(on, true).isEmpty());
        assertEquals(off.engine().state().eventStream().events(), on.engine().state().eventStream().events());
        assertEquals(off.engine().state().rng().nextDouble(), on.engine().state().rng().nextDouble());
    }

    @Test void consecutiveHitsObserveArmorBeforeEachConsumptionAndMatchDamage() throws Exception {
        var fixture = fixture(true, true, false);
        var impacts = run(fixture, true);
        var victimHits = impacts.stream().filter(i -> i.target().equals(fixture.victim().id())).toList();
        assertTrue(victimHits.size() >= 2);
        int previous = 3;
        for (var hit : victimHits) {
            var armor = hit.armor().orElseThrow();
            assertEquals(previous, armor.before());
            previous -= armor.used();
        }
        assertEquals(0, previous);
        var damage = fixture.engine().state().eventStream().events().stream()
                .filter(Damage.class::isInstance).map(Damage.class::cast).toList();
        assertEquals(damage.size(), impacts.size());
        for (int i = 0; i < damage.size(); i++) {
            assertEquals(damage.get(i).tickIndex(), impacts.get(i).tickIndex());
            assertEquals(damage.get(i).amount(), impacts.get(i).healthDamage());
        }
    }

    @Test void visibilityIsReadBeforeDeathAndUsesFacingAndLiveTeammates() throws Exception {
        var fixture = fixture(false, false, false);
        var hits = run(fixture, true).stream().filter(i -> i.target().equals(fixture.victim().id())).toList();
        assertFalse(hits.isEmpty());
        assertTrue(hits.stream().allMatch(i -> !i.targetSeesShooter()));
        assertTrue(hits.getFirst().supportingTeammates().contains(new PlayerId(3)));
        assertTrue(hits.stream().allMatch(i -> i.armor().isEmpty()));
        var facing = fixture(false, true, false);
        assertTrue(run(facing, true).stream().filter(i -> i.target().equals(facing.victim().id()))
                .anyMatch(CombatImpactObservation::targetSeesShooter));
    }

    @Test void blindVictimCannotSeeShooterAtImpact() throws Exception {
        var fixture = fixture(false, true, true);
        var hits = run(fixture, true).stream().filter(i -> i.target().equals(fixture.victim().id())).toList();
        assertFalse(hits.isEmpty());
        assertTrue(hits.stream().allMatch(i -> !i.targetSeesShooter()));
    }

    @Test void latestTickClearsWithoutMutatingAnEarlierReturnedSnapshot() throws Exception {
        var fixture = fixture(true, true, false);
        fixture.simulator().enableCombatImpactObservations();
        while (fixture.simulator().combatImpactObservations().isEmpty()) {
            fixture.simulator().advanceOneTick();
            assertFalse(fixture.round().isOver());
        }
        var previous = fixture.simulator().combatImpactObservations();
        int count = previous.size();
        assertTrue(previous.stream().allMatch(i -> i.tickIndex() == fixture.engine().state().tickIndex() - 1));
        for (var player : fixture.round().players()) player.applyFlash(fixture.engine().state().tickIndex(), 200, 0);
        fixture.simulator().advanceOneTick();
        assertTrue(fixture.simulator().combatImpactObservations().isEmpty());
        assertEquals(count, previous.size());
        assertThrows(UnsupportedOperationException.class, () -> previous.getFirst().supportingTeammates().add(new PlayerId(4)));
    }
}
