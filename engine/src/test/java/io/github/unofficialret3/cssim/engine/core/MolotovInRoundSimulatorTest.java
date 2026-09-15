package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.utility.GrenadeFlight;
import io.github.unofficialret3.cssim.engine.utility.MolotovFire;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Roadmap H3: proves a thrown molotov actually damages (with a ramping, not flat,
 * per-tick amount) whoever stands in it once {@link RoundSimulator} drives it, leaves
 * an out-of-range player untouched, and can kill.
 */
class MolotovInRoundSimulatorTest {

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

    /** Near-harmless (baseDamage 1) so gunfire never confuses a fire-damage-only test. */
    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                1, 0.7, 0.97, 4.0, 600);
    }

    private static Player player(GridMap map, int id, Side side, GridPosition at) {
        Mover mover = new Mover(map, map.cellCenter(at), 100.0);
        return new Player(new PlayerId(id), side, mover, Attributes.AVERAGE);
    }

    /** Both players stationary and facing perpendicular to each other - no combat,
     * ever - so fire damage is the only thing that can happen in these tests. */
    private static RoundDriver stationary() {
        return new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId id) { return 90; }
        };
    }

    @Test
    void throwMolotovEmitsUtilityThrownImmediately() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(6, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary());

        simulator.throwMolotov(t.id(), new GridPosition(5, 0));

        List<UtilityThrown> thrown = engine.state().eventStream().events().stream()
                .filter(UtilityThrown.class::isInstance).map(UtilityThrown.class::cast).toList();
        assertEquals(1, thrown.size());
        assertEquals(t.id(), thrown.get(0).thrower());
        assertEquals(UtilityKind.MOLOTOV, thrown.get(0).kind());
        assertEquals(new GridPosition(5, 0), thrown.get(0).target());
    }

    @Test
    void ignitionEmitsUtilityActiveExactlyOnce() {
        GridMap map = zonedMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(10, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary());

        simulator.throwMolotov(t.id(), new GridPosition(5, 0));
        int flightTicks = GrenadeFlight.ticksBetween(new GridPosition(0, 0), new GridPosition(5, 0));
        for (int i = 0; i < flightTicks + MolotovFire.IGNITE_TICKS + 5; i++) {
            simulator.advanceOneTick();
        }

        List<UtilityActive> active = engine.state().eventStream().events().stream()
                .filter(UtilityActive.class::isInstance).map(UtilityActive.class::cast).toList();
        assertEquals(1, active.size(), "emitted exactly once, not every tick it stays active");
        assertEquals(UtilityKind.MOLOTOV, active.get(0).kind());
        assertEquals("MID", active.get(0).zone().value());
        assertEquals(MolotovFire.ACTIVE_TICKS, active.get(0).ticksLeft());
    }

    @Test
    void standingInFireTakesRampedDamageEachTick() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary());

        // Thrown right onto ct's own cell - ct stands in the fire for its whole active window.
        simulator.throwMolotov(t.id(), new GridPosition(5, 0));
        int ticksUntilActive = GrenadeFlight.ticksBetween(new GridPosition(0, 0), new GridPosition(5, 0))
                + MolotovFire.IGNITE_TICKS;
        for (int i = 0; i < ticksUntilActive - 1; i++) {
            simulator.advanceOneTick();
        }
        assertEquals(Player.FULL_HEALTH, ct.health(), "not yet ignited");

        simulator.advanceOneTick(); // first active tick
        double afterFirstTick = ct.health();
        assertEquals(Player.FULL_HEALTH - MolotovFire.damagePerTick(1), afterFirstTick, 1e-9);

        for (int i = 0; i < MolotovFire.DAMAGE_RAMP_TICKS; i++) {
            simulator.advanceOneTick();
        }
        double afterRamping = ct.health();
        assertTrue(Player.FULL_HEALTH - afterFirstTick < afterFirstTick - afterRamping,
                "later ticks in the same fire must cost more health than the first tick (ramping, not flat DPS)");

        List<FireDamage> damageEvents = engine.state().eventStream().events().stream()
                .filter(FireDamage.class::isInstance).map(FireDamage.class::cast).toList();
        assertFalse(damageEvents.isEmpty());
        assertTrue(damageEvents.stream().allMatch(d -> d.thrower().equals(t.id()) && d.victim().equals(ct.id())));
        // t never entered the fire (stayed at (0,0)) - only ct should ever appear as a victim.
        assertTrue(damageEvents.stream().noneMatch(d -> d.victim().equals(t.id())));
    }

    @Test
    void fireCanKillAndEmitsFireKill() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary());

        simulator.throwMolotov(t.id(), new GridPosition(5, 0));
        // Comfortably enough ticks: MolotovFire.ACTIVE_TICKS at up to MAX_DAMAGE_PER_TICK
        // each is far more than FULL_HEALTH; run until dead or the fire itself expires.
        int flightAndIgnite = GrenadeFlight.ticksBetween(new GridPosition(0, 0), new GridPosition(5, 0))
                + MolotovFire.IGNITE_TICKS;
        for (int i = 0; i < flightAndIgnite + MolotovFire.ACTIVE_TICKS && ct.alive(); i++) {
            simulator.advanceOneTick();
        }

        assertFalse(ct.alive());
        List<FireKill> kills = engine.state().eventStream().events().stream()
                .filter(FireKill.class::isInstance).map(FireKill.class::cast).toList();
        assertEquals(1, kills.size());
        assertEquals(t.id(), kills.get(0).thrower());
        assertEquals(ct.id(), kills.get(0).victim());
    }

    @Test
    void aPlayerOutOfRangeTakesNoFireDamage() {
        GridMap map = openMap(21);
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(20, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary());

        simulator.throwMolotov(t.id(), new GridPosition(5, 0));
        int ticksUntilActive = GrenadeFlight.ticksBetween(new GridPosition(0, 0), new GridPosition(5, 0))
                + MolotovFire.IGNITE_TICKS;
        for (int i = 0; i < ticksUntilActive + 10; i++) {
            simulator.advanceOneTick();
        }

        assertEquals(Player.FULL_HEALTH, ct.health());
        boolean anyDamageToCt = engine.state().eventStream().events().stream()
                .filter(FireDamage.class::isInstance).map(FireDamage.class::cast)
                .anyMatch(d -> d.victim().equals(ct.id()));
        assertFalse(anyDamageToCt);
    }

    @Test
    void throwingAMolotovDoesNotDisturbEventHashDeterminism() {
        assertEquals(runWithMolotovAndHash(42L), runWithMolotovAndHash(42L));
    }

    private static String runWithMolotovAndHash(long seed) {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), seed);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary());

        simulator.throwMolotov(t.id(), new GridPosition(5, 0));
        for (int i = 0; i < 30 && !round.isOver(); i++) {
            simulator.advanceOneTick();
        }
        return engine.state().eventStream().contentHash();
    }

    /**
     * Same-seed-twice (above) proves internal repeatability, but not that throwing and
     * burning consume no RNG - a run that consumed an extra draw would still match
     * itself. This isolates that specifically, the same way the equivalent flash test
     * does: both players face perpendicular to their shared row ({@link #stationary},
     * so {@code sees()} is never true and no combat/relay ever draws from the RNG),
     * leaving fire damage as the only thing that could touch it.
     */
    @Test
    void throwingAndBurningConsumesNoRngDraws() {
        Rng rngWithMolotov = finalRngState(42L, true);
        Rng rngWithoutMolotov = finalRngState(42L, false);

        for (int i = 0; i < 20; i++) {
            assertEquals(rngWithoutMolotov.nextDouble(), rngWithMolotov.nextDouble(),
                    "draw #" + i + " diverged - something in the molotov path consumed the match RNG");
        }
    }

    private static Rng finalRngState(long seed, boolean withMolotov) {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, new GridPosition(0, 0));
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0));
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), seed);
        RoundSimulator simulator = new RoundSimulator(
                engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary());

        if (withMolotov) {
            simulator.throwMolotov(t.id(), new GridPosition(5, 0));
        }
        for (int i = 0; i < 30 && !round.isOver(); i++) {
            simulator.advanceOneTick();
        }
        return engine.state().rng();
    }
}
