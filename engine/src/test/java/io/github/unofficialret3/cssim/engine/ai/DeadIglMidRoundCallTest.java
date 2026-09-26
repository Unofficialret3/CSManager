package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Covers this plan's named Review Focus risk (roadmap gate 2, Phase 5, Task 25): a
 * dead designated IGL's mid-round call must never move because of an enemy nobody
 * can currently see, and the whole dead-recipient -> relay -> belief update ->
 * {@link io.github.unofficialret3.cssim.engine.tactics.RestrictedRoundView} ->
 * {@link MidRoundCaller} pipeline must work end to end, not just as isolated pieces
 * (each of which {@code GameplanPhaseExecutorMidRoundTest} and {@code
 * RoundSimulatorTest}'s Task 24 tests already cover separately).
 *
 * <p>Fixture construction mirrors {@code GameplanPhaseExecutorMidRoundTest} and
 * {@code MidRoundCallerScenarioTest} (same helper shapes, duplicated here since the
 * originals are {@code private} to those classes), but uses purpose-built tiny maps
 * instead of the shared {@code arena_01} fixture: both tests need a provable
 * sight/sound guarantee (an enemy that is provably unseeable by anyone, or seen by
 * exactly one teammate and no one else) that a production map's incidental geometry
 * can't be trusted to give byte-for-byte, tick after tick.
 */
class DeadIglMidRoundCallTest {

    private static AiWeights weights(String name) {
        return new AiWeights(name, Map.of());
    }

    private static List<GameplanSlot> slotsAt(String zoneName) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId(zoneName), Optional.empty()));
        }
        return slots;
    }

    private static GameplanDefinition definition(String id, GridMap map, String zoneName) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), Side.T, id, Set.of(TacticArchetype.DEFAULT), slotsAt(zoneName));
    }

    private static List<PlayerId> fiveT() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    /** Does nothing at all - every player in both tests below stays exactly where it
     *  was constructed, for the whole run. That's what lets a hand-placed enemy's
     *  sight/sound exposure stay fully under this test's control tick after tick. */
    private static class NoOpDriver implements RoundDriver {
        @Override public void advanceOneTick(RoundState round) {
        }
        @Override public double facingDegrees(PlayerId playerId) {
            return 0;
        }
    }

    private static Player player(GridMap map, int id, Side side, GridPosition at, Attributes attributes, boolean isDesignatedIgl) {
        Mover mover = new Mover(map, map.cellCenter(at), 100.0);
        return new Player(new PlayerId(id), side, mover, attributes, Disposition.NEUTRAL, isDesignatedIgl);
    }

    private static RoundState freshRound(GridMap map, List<Player> players, PlayerId bombCarrier) {
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        return new RoundState(rules, map, players, bombCarrier);
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    /** One round per minute, one point of damage per hit - the observed enemy in
     *  {@link #aDeadIglCallsFromDeliveredTeammateReportsOnly()} must stay alive (and
     *  thus keep every belief about it valid - a confirmed death forgets them all,
     *  {@code RoundSimulator#forgetDeadPlayer}) for the whole drive window, despite
     *  being in an observer's permanent, unbroken line of sight. */
    private static WeaponDefinition nonLethalWeapon() {
        return new WeaponDefinition("slow_weapon", "Slow Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 1.0, 0.0, 1.0, 1.0, 1.0);
    }

    private static RoundSimulator newSimulator(RoundState round, GridMap map, TacticalAi tactical, RoundDriver driver, WeaponDefinition weapon) {
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, driver);
        tactical.attachSimulator(simulator);
        return simulator;
    }

    /** Three single-cell zones in a row, each isolated from its neighbors by a solid,
     *  sight-and-movement-blocking wall cell: {@code A_SITE | # | T_SPAWN | # |
     *  B_SITE}. No path and no line of sight connects any two of them, regardless of
     *  facing - the strongest guarantee this test can give that a T_SPAWN occupant
     *  never perceives whatever stands at either site. */
    private static GridMap threeIsolatedZonesMap() {
        return GridMapLoader.load("""
                {
                  "mapId": "test", "cellSize": 32, "width": 5, "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": [".#.#."],
                  "zoneLegend": { "A": "A_SITE", "T": "T_SPAWN", "B": "B_SITE", "#": null },
                  "zones": ["A#T#B"]
                }
                """);
    }

    /** {@code B_SITE | # | T_SPAWN | # | SCOUT | A_SITE} - T_SPAWN stays walled off
     *  from everything else exactly like {@link #threeIsolatedZonesMap()}, but SCOUT
     *  and A_SITE are open, adjacent, unwalled cells: whoever stands at SCOUT, facing
     *  the map's zero-degree ("east") axis, has an unbroken, unobstructed line of
     *  sight to A_SITE - and, since 0 degrees always points the same way, whoever
     *  stands at A_SITE facing that same axis is looking away from SCOUT, not at it. */
    private static GridMap oneSightlineMap() {
        return GridMapLoader.load("""
                {
                  "mapId": "test", "cellSize": 32, "width": 6, "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": [".#.#.."],
                  "zoneLegend": { "B": "B_SITE", "T": "T_SPAWN", "S": "SCOUT", "A": "A_SITE", "#": null },
                  "zones": ["B#T#SA"]
                }
                """);
    }

    @Test
    void movingAnEnemyNobodyCanSeeDoesNotChangeTheDeadIglsCall() {
        List<String> withEnemyAtASite = runLeakageScenario(new ZoneId("A_SITE"));
        List<String> withEnemyAtBSite = runLeakageScenario(new ZoneId("B_SITE"));

        assertEquals(withEnemyAtASite, withEnemyAtBSite,
                "moving an enemy nobody can perceive must not change a single one of the dead IGL's "
                        + "per-tick phase decisions - the RestrictedRoundView it's built from must be "
                        + "byte-for-byte the same regardless of where that unseen enemy stands");
    }

    /**
     * Builds and drives one full run of the leakage scenario with the single live
     * enemy standing at {@code enemySite} for the entire run - walled off from every
     * living T teammate's sight and sound radius ({@link #threeIsolatedZonesMap()}),
     * and never moving (the {@link NoOpDriver} moves no one, so there's never even a
     * footstep). The designated IGL starts with a fixed, empty pre-death belief
     * state (no evidence at either candidate site) and is killed outright before the
     * first tick; no living teammate ever relays anything, since nothing ever gives
     * them anything to relay.
     *
     * @param enemySite where the sole live enemy stands for this run - {@code
     *                  A_SITE} or {@code B_SITE}
     * @return the T side's {@code currentPhaseIdForTesting}, recorded after every
     *         tick of the drive window, for a byte-for-byte comparison against the
     *         other site
     */
    private static List<String> runLeakageScenario(ZoneId enemySite) {
        GridMap map = threeIsolatedZonesMap();
        GridPosition tSpawnCell = new GridPosition(2, 0);
        GridPosition enemyCell = enemySite.value().equals("A_SITE") ? new GridPosition(0, 0) : new GridPosition(4, 0);

        List<Player> players = new ArrayList<>();
        players.add(player(map, 1, Side.T, tSpawnCell, Attributes.AVERAGE, true));
        for (int id = 2; id <= 5; id++) {
            players.add(player(map, id, Side.T, tSpawnCell, Attributes.AVERAGE, false));
        }
        players.add(player(map, 6, Side.CT, enemyCell, Attributes.AVERAGE, false));

        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                weights("test-dead-igl-leakage"), new Rng(1L));
        var wrapped = new NoOpDriver();

        var optA = new GameplanPhase("opt-a", definition("opt-a", map, "A_SITE"), List.of());
        var optB = new GameplanPhase("opt-b", definition("opt-b", map, "B_SITE"), List.of());
        var start = new GameplanPhase("start", definition("start", map, "T_SPAWN"), List.of(
                new PhaseTransition("opt-a", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED),
                new PhaseTransition("opt-b", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, optA, optB), "start");

        // patience 0.0 keeps the forced-call ceiling at its minimum (300 ticks) so
        // this resolves within the same drive window both runs use; riskTolerance and
        // adaptability are irrelevant here since both candidates score identically -
        // this scenario's whole point is that they stay identical between runs, not
        // which one eventually wins the noise-driven tie.
        var profile = new IglProfile(List.of(), 0.0, 0.0, 0.0);
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players, Map.of(Side.T, profile));
        var round = freshRound(map, players, new PlayerId(2));
        var simulator = newSimulator(round, map, tactical, executor, dummyWeapon());
        executor.attachSimulator(simulator);

        // Kill the designated IGL outright, with a fixed (empty) pre-death belief
        // state - buildView only checks igl != null, never isAlive, so this dead IGL
        // still reaches MidRoundCaller every tick from here on.
        round.applyDamage(new PlayerId(1), 1000);

        List<String> observed = new ArrayList<>();
        for (int tick = 0; tick < 320; tick++) {
            simulator.advanceOneTick();
            observed.add(executor.currentPhaseIdForTesting(Side.T));
        }
        return observed;
    }

    @Test
    void aDeadIglCallsFromDeliveredTeammateReportsOnly() {
        GridMap map = oneSightlineMap();
        GridPosition tSpawnCell = new GridPosition(2, 0);
        GridPosition scoutCell = new GridPosition(4, 0);
        GridPosition enemyCell = new GridPosition(5, 0); // A_SITE

        // Full Communication on both the observer and the (dead) IGL - the recipient
        // of the relay - so the delivered report never gets dropped or discounted
        // (CommsTest.neverDropsAtMaxCombinedCommunication /
        // deliveredConfidenceIsDiscountedByBothSidesAtOnce): the resulting belief
        // must be as unambiguous as this pipeline can produce.
        Attributes fullComms = new Attributes(50, 50, 50, 50, 50, 50, 100);

        List<Player> players = new ArrayList<>();
        players.add(player(map, 1, Side.T, tSpawnCell, fullComms, true)); // designated IGL, killed below
        players.add(player(map, 2, Side.T, tSpawnCell, Attributes.AVERAGE, false)); // bomb carrier / filler
        players.add(player(map, 3, Side.T, scoutCell, fullComms, false)); // sees the enemy directly, relays it
        players.add(player(map, 4, Side.T, tSpawnCell, Attributes.AVERAGE, false));
        players.add(player(map, 5, Side.T, tSpawnCell, Attributes.AVERAGE, false));
        // Facing the map's fixed zero-degree axis (NoOpDriver), the SCOUT occupant
        // (west of A_SITE) sees this enemy, but this enemy - facing the same axis,
        // with SCOUT behind it - never sees back, so it never returns fire, dies or
        // otherwise complicates this scenario.
        players.add(player(map, 6, Side.CT, enemyCell, Attributes.AVERAGE, false));

        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                weights("test-dead-igl-relay"), new Rng(1L));
        var wrapped = new NoOpDriver();

        var favored = new GameplanPhase("favored", definition("favored", map, "A_SITE"), List.of());
        var rival = new GameplanPhase("rival", definition("rival", map, "B_SITE"), List.of());
        var start = new GameplanPhase("start", definition("start", map, "T_SPAWN"), List.of(
                new PhaseTransition("favored", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED),
                new PhaseTransition("rival", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, favored, rival), "start");

        // riskTolerance -1.0 (maximally risk-averse) maximizes "rival"'s zero-evidence
        // uncertaintyPenalty to its ceiling ((1-(-1))/2 * 0.3 = 0.3) - strictly greater
        // than the noise term's maximum possible swing in rival's favor (two
        // independent +/-0.1 draws, so at most 0.2) regardless of how much A_SITE's
        // relayed, decayed confidence has faded by the time either the margin check or
        // the 300-tick forced-call ceiling (patience 0.0) actually decides. This makes
        // "favored" the unconditionally correct pick by construction, not a
        // this-seed-happens-to-work coin flip.
        var profile = new IglProfile(List.of(), -1.0, 0.0, 0.0);
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players, Map.of(Side.T, profile));
        var round = freshRound(map, players, new PlayerId(2));
        var simulator = newSimulator(round, map, tactical, executor, nonLethalWeapon());
        executor.attachSimulator(simulator);

        // Kill the designated IGL immediately - a fresh BeliefState starts with no
        // entries at all, so its pre-death belief state is already cleared/neutral.
        // Any evidence this dead IGL's team later acts on from here must arrive
        // purely through Task 24's relay path: the observer's real sighting, queued
        // by Comms.relay, delivered by RoundSimulator's deliverPendingComms three
        // ticks later (Comms.CALLOUT_DELAY_TICKS) straight into this dead IGL's own
        // belief state.
        round.applyDamage(new PlayerId(1), 1000);

        // Past Comms.CALLOUT_DELAY_TICKS for the relayed sighting to land, past
        // GameplanPhaseExecutor.MIN_PHASE_DURATION_TICKS (50) for the phase graph to
        // start evaluating transitions at all, and past the reduced 300-tick
        // forced-call ceiling (patience 0.0) plus call delivery, so the decision is
        // reached deterministically rather than left to margin-timing precision.
        for (int tick = 0; tick < 320; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals("favored", executor.currentPhaseIdForTesting(Side.T),
                "a dead designated IGL must call the site its living teammate actually relayed to it - "
                        + "sourced purely from the delivered comms report, through the full dead-recipient "
                        + "-> relay -> belief update -> RestrictedRoundView -> MidRoundCaller pipeline");
    }
}
