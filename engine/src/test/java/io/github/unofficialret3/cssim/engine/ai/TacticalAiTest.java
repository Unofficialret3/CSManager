package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Behavior tests for the F1 Action-Set decision layer. */
class TacticalAiTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);
    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");
    private static final ZoneId MID = new ZoneId("MID");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    /** A straight corridor: T_SPAWN(0-2) | MID(3-5) | A_SITE(6-8) | B_SITE(9-11), plus a
     *  walled-off (x=12), fully disconnected OFF_MAP cell (x=13) for a filler player that
     *  must never interact with anyone. */
    private static GridMap corridorMap() {
        return GridMapLoader.load("""
                {"mapId":"tactical_test","cellSize":32,"width":14,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["............#."],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","#":null,"O":"OFF_MAP"},
                "zones":["TTTMMMAAABBB#O"]}
                """);
    }

    private static Player player(GridMap map, int id, Side side, int x) {
        return new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, 0)), 320), STEADY);
    }

    private static ZoneId zoneOf(GridMap map, Player p) {
        return io.github.unofficialret3.cssim.engine.perception.Perception.zoneOf(map, p);
    }

    private static final class Fixture {
        private final GridMap map;
        private final List<Player> players = new ArrayList<>();
        private TacticalAi tactical;
        private RoundState round;
        private RoundSimulator sim;

        Fixture(GridMap map) {
            this.map = map;
        }

        Player add(int id, Side side, int x) {
            Player p = player(map, id, side, x);
            players.add(p);
            return p;
        }

        void start(long seed, double damage, ZoneId siteA, ZoneId siteB, int plantTicks, int defuseTicks) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, damage, 1, 1, 1, 600);
            tactical = new TacticalAi(map, players, siteA, siteB);
            var engine = new Engine(new MatchSetup(map.mapId()), seed);
            round = new RoundState(new RoundRules(1000, plantTicks, defuseTicks, 400, List.of(siteA, siteB)), map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, tactical);
            tactical.attachSimulator(sim);
        }

        void ticks(int count) {
            for (int i = 0; i < count && !round.isOver(); i++) sim.advanceOneTick();
        }
    }

    @Test
    void defaultActionsAlternateSitesByRosterOrderForBothSides() {
        var f = new Fixture(corridorMap());
        var t1 = f.add(1, Side.T, 1);
        var t2 = f.add(2, Side.T, 1);
        var ctFiller = f.add(3, Side.CT, 13); // isolated behind the wall - never interacts
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);
        f.ticks(40);

        assertEquals(A_SITE, zoneOf(f.map, t1), "first T (index 0) pushes site A");
        assertEquals(B_SITE, zoneOf(f.map, t2), "second T (index 1) pushes site B");
        assertTrue(ctFiller.alive());
    }

    @Test
    void ctDefaultActionsHoldAlternatingSites() {
        var f = new Fixture(corridorMap());
        var tFiller = f.add(1, Side.T, 13); // isolated behind the wall - never interacts
        var ct1 = f.add(2, Side.CT, 1);
        var ct2 = f.add(3, Side.CT, 1);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);
        f.ticks(60); // long enough to also finish a Peek cycle triggered once holding settles

        assertEquals(A_SITE, zoneOf(f.map, ct1), "first CT (index 0) holds site A");
        assertEquals(B_SITE, zoneOf(f.map, ct2), "second CT (index 1) holds site B");
        assertTrue(tFiller.alive());
    }

    @Test
    void immobilizedPlayerIsSkippedEntirelyEvenUnderAStrongTrigger() {
        var f = new Fixture(corridorMap());
        var carrier = f.add(1, Side.T, 6); // starts right on site A
        f.add(2, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);

        f.ticks(1);
        assertTrue(round(f).bomb().state() instanceof Planting, () -> "expected Planting, was " + round(f).bomb().state());
        assertTrue(round(f).isImmobilized(carrier.id()));

        var positionBefore = carrier.mover().position();
        round(f).applyDamage(carrier.id(), 65); // 35 health left - would normally force an immediate Fallback
        f.ticks(1);

        assertEquals(positionBefore, carrier.mover().position(),
                "immobilized players are skipped entirely by TacticalAi, even under a strong trigger");
        assertTrue(round(f).bomb().state() instanceof Planting, "the plant itself continues uninterrupted");
    }

    @Test
    void plantSucceedsOnceTheCarrierReachesASite() {
        var f = new Fixture(corridorMap());
        var carrier = f.add(1, Side.T, 1);
        f.add(2, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);

        f.ticks(60);

        assertTrue(round(f).bomb().state() instanceof Planted, () -> "expected Planted, was " + round(f).bomb().state());
    }

    @Test
    void pickupBombRetrievesADroppedBombAfterTheCarrierDies() {
        var f = new Fixture(corridorMap());
        var carrier = f.add(1, Side.T, 1);
        var teammate = f.add(2, Side.T, 5); // starts in MID, closer to where the carrier will drop it
        f.add(3, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);

        f.ticks(3); // let the carrier start moving away from spawn
        round(f).reportDeath(carrier.id());
        assertTrue(round(f).bomb().state() instanceof Dropped, "carrier's death should drop the bomb");

        f.ticks(60);

        // The bomb can only leave Dropped by being picked up - if it's gone all the way
        // to Planting/Planted, that's even stronger proof the teammate fetched it first.
        assertFalse(round(f).bomb().state() instanceof Dropped,
                () -> "expected the teammate to fetch the dropped bomb, bomb is " + round(f).bomb().state());
        assertTrue(teammate.alive());
    }

    @Test
    void defuseSucceedsOnceACtReachesAPlantedBomb() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 6); // starts right on site A
        f.add(2, Side.CT, 6); // also starts right on site A, holding it
        f.start(42, 0.01, A_SITE, B_SITE, 3, 3);

        f.ticks(20);

        assertTrue(round(f).bomb().state() instanceof Defused, () -> "expected Defused, was " + round(f).bomb().state());
    }

    @Test
    void fallbackRetreatsOneZoneWhenHurtAndCanRetriggerAfterTheCommitWindow() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13); // isolated filler - the (unused) bomb carrier, so Plant never preempts t's Fallback
        var t = f.add(2, Side.T, 1); // T_SPAWN
        f.add(3, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);

        f.ticks(4); // still walking through MID toward A_SITE; previousZone is now T_SPAWN
        assertEquals(MID, zoneOf(f.map, t));

        round(f).applyDamage(t.id(), 65); // 35 health left, below the 40% threshold
        f.ticks(10); // strong trigger fires next tick; plenty of time to fully retreat
        assertEquals(T_SPAWN, zoneOf(f.map, t), "retreats exactly one zone back, not all the way to spawn and beyond");

        f.ticks(40); // resumes pushing once the fallback settles, well past the commit window
        assertNotEquals(T_SPAWN, zoneOf(f.map, t), "not one-shot - resumes pushing once the fallback settles");

        ZoneId beforeSecondHit = zoneOf(f.map, t);
        round(f).applyDamage(t.id(), 5); // still below the threshold
        f.ticks(10);
        assertNotEquals(beforeSecondHit, zoneOf(f.map, t),
                "still-low health keeps re-triggering Fallback, unlike the retired one-shot DisengageAi reflex");
    }

    @Test
    void tradeMovesTowardAFreshDeathInfoBelief() {
        var f = new Fixture(corridorMap());
        var survivor = f.add(1, Side.T, 1);
        var enemyZoneMarker = f.add(2, Side.CT, 13); // isolated - only its id is used, kept invisible
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);
        f.ticks(1);

        int now = f.sim.currentTick();
        BeliefState beliefs = f.sim.beliefStateOf(survivor.id());
        beliefs.update(new EnemyBelief(enemyZoneMarker.id(), B_SITE, now, 1.0, InfoSource.DEATH_INFO));

        f.ticks(1);
        assertNotEquals(A_SITE, zoneOf(f.map, survivor), "abandons the default push toward A to chase the trade");
        f.ticks(30);
        assertEquals(B_SITE, zoneOf(f.map, survivor), "ends up at the believed killer's zone");
    }

    @Test
    void rotateSwitchesToTheOtherSiteOnAConfidentBelief() {
        var f = new Fixture(corridorMap());
        var t = f.add(1, Side.T, 1); // default objective is A_SITE (first T)
        var enemy = f.add(2, Side.CT, 13); // isolated - only its id is used, kept invisible
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);
        f.ticks(1);

        int now = f.sim.currentTick();
        f.sim.beliefStateOf(t.id()).update(new EnemyBelief(enemy.id(), B_SITE, now, 1.0, InfoSource.SIGHT));

        f.ticks(30);

        assertEquals(B_SITE, zoneOf(f.map, t), "rotates to B once a confident belief places an enemy there");
    }

    @Test
    void peekStepsIntoANeighborZoneThenReturns() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13); // isolated filler - just needs to exist as the (unused) bomb carrier
        var ct = f.add(2, Side.CT, 6); // starts at A_SITE, which is also its default objective
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5);

        f.ticks(1); // already at the objective, no belief about anyone - Peek should trigger
        assertNotEquals(A_SITE, zoneOf(f.map, ct), "left the site to peek into a neighboring zone");

        f.ticks(TacticalAi.PEEK_HOLD_TICKS + 20);

        assertEquals(A_SITE, zoneOf(f.map, ct), "returns to the site once the peek's hold time elapses");
    }

    private static RoundState round(Fixture f) {
        return f.round;
    }
}
