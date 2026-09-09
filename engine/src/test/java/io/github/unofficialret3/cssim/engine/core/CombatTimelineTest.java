package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Behavior tests for interruptible, shared combat timelines, independent of tactical AI. */
class CombatTimelineTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);

    private static final class Fixture implements RoundDriver {
        private final GridMap map = GridMapLoader.load("""
                {"mapId":"combat_test","cellSize":32,"width":12,"height":5,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":[".....#......",".....#......",".....#......","............","............"],
                "zoneLegend":{"Z":"ZONE"},"zones":["ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ"]}
                """);
        private final List<Player> players = new ArrayList<>();
        private final Map<PlayerId, Double> facing = new LinkedHashMap<>();
        private Engine engine;
        private RoundState round;
        private RoundSimulator sim;
        private boolean obscured;

        private Player add(int id, Side side, int x, int y, double gaze) {
            var p = new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, y)), 320), STEADY);
            players.add(p); facing.put(p.id(), gaze); return p;
        }
        private void start(double damage, long seed) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, damage, 1, 1, 1, 600);
            engine = new Engine(new MatchSetup(map.mapId()), seed);
            round = new RoundState(new RoundRules(100, 32, 100, 400, List.of()), map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map),
                    cell -> obscured && cell.x() == 6), weapon, this);
        }
        private List<CombatActivity> activities(CombatActivity.Kind kind) {
            return engine.state().eventStream().events().stream().filter(CombatActivity.class::isInstance)
                    .map(CombatActivity.class::cast).filter(a -> a.kind() == kind).toList();
        }
        private void ticks(int count) { for (int i = 0; i < count; i++) sim.advanceOneTick(); }
        private void untilHit(Player victim) {
            for (int i = 0; i < 30 && victim.health() == 100; i++) sim.advanceOneTick();
            assertTrue(victim.health() < 100 && victim.alive());
        }
        /** Test movement remains subject to Mover's actual path traversal. */
        @Override public void advanceOneTick(RoundState state) {
            for (Player p : players) if (p.alive()) p.mover().advanceOneTick();
        }
        /** Test-controlled facing makes visibility and target changes explicit. */
        @Override public double facingDegrees(PlayerId id) { return facing.get(id); }
    }

    @Test void firstContactTakesTimeAndDamageArrivesInSeparateQuanta() {
        var f = new Fixture();
        var a = f.add(1, Side.T, 3, 3, 0); var b = f.add(2, Side.CT, 8, 3, 180);
        f.start(10, 42); f.ticks(1);
        assertEquals(100, a.health()); assertEquals(100, b.health());
        assertEquals(2, f.activities(CombatActivity.Kind.ACQUIRED).size());
        assertNotEquals(CombatStatus.Phase.IDLE, f.sim.combatStatusOf(a.id()).phase());
        f.untilHit(a);
        assertTrue(a.health() > 0 && b.alive());
        assertTrue(f.activities(CombatActivity.Kind.FIRED).getFirst().tickIndex() > 0);
        var due = new LinkedHashMap<PlayerId, Double>();
        f.ticks(10);
        for (var shot : f.activities(CombatActivity.Kind.FIRED)) {
            double time = shot.tickIndex() * 100 + shot.offsetMs();
            if (due.containsKey(shot.player())) assertTrue(time - due.get(shot.player()) >= 100);
            due.put(shot.player(), time);
        }
    }

    @Test void aShortPeekCanReachCoverWithoutAnyDamageOrDeath() {
        var f = new Fixture();
        var a = f.add(1, Side.T, 3, 3, 0); var b = f.add(2, Side.CT, 8, 3, 180);
        f.start(10, 42); f.ticks(1);
        a.mover().followPath(Pathfinder.findPath(f.map, new GridPosition(3, 3), new GridPosition(3, 1)).orElseThrow());
        f.ticks(10);
        assertEquals(100, a.health()); assertEquals(100, b.health());
        assertTrue(f.activities(CombatActivity.Kind.FIRED).isEmpty());
        assertFalse(f.activities(CombatActivity.Kind.DISENGAGED).isEmpty());
        assertEquals(CombatStatus.Phase.IDLE, f.sim.combatStatusOf(b.id()).phase());
    }

    @Test void woundedRetreatPreservesHealthAndCancelsPendingAttacks() {
        var f = new Fixture();
        var a = f.add(1, Side.T, 3, 3, 0); f.add(2, Side.CT, 8, 3, 180);
        f.start(10, 42); f.untilHit(a);
        a.mover().followPath(Pathfinder.findPath(f.map, new GridPosition(3, 3), new GridPosition(3, 1)).orElseThrow());
        f.ticks(3);
        double escapedHealth = a.health(); int shots = f.activities(CombatActivity.Kind.FIRED).size();
        f.ticks(10);
        assertTrue(a.alive()); assertTrue(escapedHealth < 100);
        assertEquals(escapedHealth, a.health());
        assertEquals(shots, f.activities(CombatActivity.Kind.FIRED).size());
    }

    @Test void newOccluderCancelsDirectFireAndReappearancePaysAcquisitionAgain() {
        var f = new Fixture();
        var a = f.add(1, Side.T, 3, 3, 0); var b = f.add(2, Side.CT, 8, 3, 180);
        f.start(10, 42); f.untilHit(a);
        f.obscured = true; f.ticks(1);
        int shots = f.activities(CombatActivity.Kind.FIRED).size();
        f.ticks(10); assertEquals(shots, f.activities(CombatActivity.Kind.FIRED).size());
        assertEquals(CombatStatus.Phase.IDLE, f.sim.combatStatusOf(b.id()).phase());
        f.obscured = false; f.ticks(1);
        assertEquals(shots, f.activities(CombatActivity.Kind.FIRED).size());
        assertEquals(4, f.activities(CombatActivity.Kind.ACQUIRED).size());
    }

    @Test void supportCanJoinBeforeAnyoneDiesAndDefenderKeepsOneTarget() {
        var f = new Fixture();
        var entry = f.add(1, Side.T, 3, 3, 0);
        var support = f.add(2, Side.T, 3, 4, 180);
        var defender = f.add(3, Side.CT, 8, 3, 180);
        f.start(10, 42); f.ticks(3);
        assertNull(f.sim.combatStatusOf(support.id()).target());
        f.facing.put(support.id(), 0.0); f.ticks(5);
        assertTrue(entry.alive() && support.alive() && defender.alive(), () -> "health " + entry.health() + "/" + support.health() + "/" + defender.health() + " shots " + f.activities(CombatActivity.Kind.FIRED));
        assertTrue(f.activities(CombatActivity.Kind.FIRED).stream().anyMatch(a -> a.player().equals(support.id())));
        assertEquals(defender.id(), f.sim.combatStatusOf(entry.id()).target());
        assertEquals(defender.id(), f.sim.combatStatusOf(support.id()).target());
        assertEquals(entry.id(), f.sim.combatStatusOf(defender.id()).target());
        assertTrue(f.activities(CombatActivity.Kind.FIRED).stream().filter(a -> a.player().equals(defender.id()))
                .allMatch(a -> a.target().equals(entry.id())));
    }

    @Test void losingATargetPaysNewAimAndDoesNotResetWeaponCooldown() {
        var f = new Fixture();
        var shooter = f.add(1, Side.T, 3, 3, 0);
        var first = f.add(2, Side.CT, 8, 3, 0); var second = f.add(3, Side.CT, 9, 3, 0);
        f.start(10, 42); f.untilHit(first);
        f.round.reportDeath(first.id());
        int shots = f.activities(CombatActivity.Kind.FIRED).size();
        f.ticks(1);
        assertEquals(second.id(), f.sim.combatStatusOf(shooter.id()).target());
        assertEquals(shots, f.activities(CombatActivity.Kind.FIRED).size());
        f.ticks(10); assertTrue(second.health() < 100);
        var actual = f.activities(CombatActivity.Kind.FIRED);
        for (int i = 1; i < actual.size(); i++) {
            var previous = actual.get(i - 1); var next = actual.get(i);
            assertTrue((next.tickIndex() - previous.tickIndex()) * 100 + next.offsetMs() - previous.offsetMs() >= 100);
        }
    }

    @Test void lethalFireCancelsTheOtherAttackAndProducesOneSurvivorDeterministically() {
        for (long seed = 0; seed < 30; seed++) {
            String hash = null;
            for (int repeat = 0; repeat < 2; repeat++) {
                var f = new Fixture();
                var a = f.add(9, Side.T, 3, 3, 0); var b = f.add(2, Side.CT, 8, 3, 180);
                f.start(100, seed); f.ticks(30);
                assertNotEquals(a.alive(), b.alive());
                assertEquals(1, f.activities(CombatActivity.Kind.FIRED).size());
                assertEquals(CombatStatus.Phase.DEAD, f.sim.combatStatusOf(a.alive() ? b.id() : a.id()).phase());
                String actual = f.engine.state().eventStream().contentHash();
                if (hash != null) assertEquals(hash, actual);
                hash = actual;
            }
        }
    }
    @Test void acquisitionAndFireOrderingDoNotDependOnRosterListOrder() {
        String hash = null;
        for (boolean reverse : new boolean[]{false, true}) {
            var f = new Fixture();
            f.add(8, Side.T, 3, 3, 0); f.add(4, Side.T, 3, 4, 0);
            f.add(2, Side.CT, 8, 3, 180); f.add(9, Side.CT, 8, 4, 180);
            if (reverse) Collections.reverse(f.players);
            f.start(30, 42); f.ticks(30);
            String actual = f.engine.state().eventStream().contentHash();
            if (hash != null) assertEquals(hash, actual);
            hash = actual;
        }
    }

    @Test void exactFireTimeTiesUsePlayerIdAndCancelTheLosingShot() {
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 100, 1, 1, 1, 600);
        var combatant = new Combatant(STEADY, weapon, 160, MovementState.STANDING, 1, false);
        long seed = 0;
        for (; seed < 10000; seed++) {
            var rng = new Rng(seed);
            if (CombatTiming.acquire(combatant, rng).reactionMs() == 1
                    && CombatTiming.acquire(combatant, rng).reactionMs() == 1) break;
        }
        assertTrue(seed < 10000, "find two clamped reactions to create an exact scheduling tie");
        var f = new Fixture();
        var highId = f.add(9, Side.T, 3, 3, 0); var lowId = f.add(2, Side.CT, 8, 3, 180);
        f.start(100, seed);
        for (var pair : List.of(List.of(highId, lowId), List.of(lowId, highId))) {
            f.sim.beliefStateOf(pair.get(0).id()).update(new io.github.unofficialret3.cssim.engine.perception.EnemyBelief(
                    pair.get(1).id(), new ZoneId("ZONE"), 0, 1, io.github.unofficialret3.cssim.engine.perception.InfoSource.SIGHT));
        }
        f.ticks(20);
        assertTrue(lowId.alive()); assertFalse(highId.alive());
        assertEquals(1, f.activities(CombatActivity.Kind.FIRED).size());
        assertEquals(lowId.id(), f.activities(CombatActivity.Kind.FIRED).getFirst().player());
    }

}
