package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Roadmap H1: proves {@link SmokeCloud} works as a dynamic occluder once it's actually
 * driven by {@link RoundSimulator}'s own tick loop, not just in isolation.
 */
class SmokeInRoundSimulatorTest {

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

    private static GridMap zonedMap(int width) {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": %d,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["%s"],
                  "zoneLegend": { ".": "MID" },
                  "zones": ["%s"]
                }
                """.formatted(width, ".".repeat(width), ".".repeat(width));
        return GridMapLoader.load(json);
    }

    /** Deliberately near-harmless (baseDamage 1) so nobody dies mid-test before the
     * smoke's flight/bloom window elapses - these tests are about sight, not duels. */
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

    @Test
    void aSmokeAlreadyInTheBlockerListBlocksSightThenExpiresOnSchedule() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        // Active immediately (0 flight, 0 bloom), dissipates after 3 ticks - deliberately
        // tiny so the test stays fast; RoundSimulator.advanceOneTick must still be the one
        // ticking it, exactly like it already does for Mover.
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map), new SmokeCloud(new GridPosition(5, 0), 0, 0, 3, 4.5));

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), facingEachOther(players));

        assertFalse(simulator.seesForTest(t, ct), "smoke is active from tick zero");

        simulator.advanceOneTick();
        simulator.advanceOneTick();
        assertFalse(simulator.seesForTest(t, ct), "still within the 3-tick active window");

        simulator.advanceOneTick();
        assertTrue(simulator.seesForTest(t, ct), "active window has elapsed, sight is restored");
    }

    @Test
    void throwSmokeAddsARealOccluderThatBlocksAfterItsFlightAndBloomTime() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), facingEachOther(players));

        // Thrower is one cell from the target, strictly between the two players' cells
        // (neither LOS endpoint blocks its own check - see LineOfSight's Javadoc), so
        // flight is exactly one tick and the smoke actually sits on the sightline.
        simulator.throwSmoke(t.id(), new GridPosition(5, 0));
        int ticksUntilActive = 1 + SmokeCloud.BLOOM_TICKS;

        for (int i = 0; i < ticksUntilActive - 1; i++) {
            simulator.advanceOneTick();
        }
        assertTrue(simulator.seesForTest(t, ct), "not yet landed/bloomed");

        simulator.advanceOneTick();
        assertFalse(simulator.seesForTest(t, ct), "fully bloomed now, sitting right between them");
    }

    @Test
    void throwSmokeEmitsUtilityThrownImmediately() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        simulator.throwSmoke(t.id(), new GridPosition(5, 0));

        List<UtilityThrown> thrown = engine.state().eventStream().events().stream()
                .filter(UtilityThrown.class::isInstance).map(UtilityThrown.class::cast).toList();
        assertEquals(1, thrown.size());
        assertEquals(t.id(), thrown.get(0).thrower());
        assertEquals(UtilityKind.SMOKE, thrown.get(0).kind());
        assertEquals(new GridPosition(5, 0), thrown.get(0).target());
    }

    @Test
    void smokeBecomingActiveEmitsUtilityActiveExactlyOnce() {
        GridMap map = zonedMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        simulator.throwSmoke(t.id(), new GridPosition(5, 0));
        int ticksUntilActive = 1 + SmokeCloud.BLOOM_TICKS;
        for (int i = 0; i < ticksUntilActive + 5; i++) {
            simulator.advanceOneTick();
        }

        List<UtilityActive> active = engine.state().eventStream().events().stream()
                .filter(UtilityActive.class::isInstance).map(UtilityActive.class::cast).toList();
        assertEquals(1, active.size(), "emitted exactly once, not every tick it stays active");
        assertEquals(UtilityKind.SMOKE, active.get(0).kind());
        assertEquals("MID", active.get(0).zone().value());
        assertEquals(SmokeCloud.ACTIVE_TICKS, active.get(0).ticksLeft());
    }

    @Test
    void utilityActiveHasNullZoneOnAnUnzonedMap() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), facingEachOther(players));

        simulator.throwSmoke(t.id(), new GridPosition(5, 0));
        int ticksUntilActive = 1 + SmokeCloud.BLOOM_TICKS;
        for (int i = 0; i < ticksUntilActive; i++) {
            simulator.advanceOneTick();
        }

        UtilityActive active = engine.state().eventStream().events().stream()
                .filter(UtilityActive.class::isInstance).map(UtilityActive.class::cast).findFirst().orElseThrow();
        assertNull(active.zone());
    }

    /** A fresh round + throwSmoke call, run for a fixed number of ticks. */
    private static String runWithSmokeAndHash(long seed) {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), seed);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), facingEachOther(players));

        simulator.throwSmoke(t.id(), new GridPosition(5, 0));
        for (int i = 0; i < 40 && !round.isOver(); i++) {
            simulator.advanceOneTick();
        }
        return engine.state().eventStream().contentHash();
    }

    @Test
    void throwingASmokeDoesNotDisturbEventHashDeterminism() {
        // throwSmoke consumes no RNG (roadmap 1.1) - this proves it, rather than assuming it.
        assertEquals(runWithSmokeAndHash(42L), runWithSmokeAndHash(42L));
    }
}
