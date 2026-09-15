package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Direct {@link Consideration#score} tests — the actual response-curve formulas
 *  roadmap F2's Approach B keeps as hardcoded Java, verified independent of
 *  {@code TacticalAi}'s own multi-tick decision timing. */
class ConsiderationsTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    private static GridMap corridorMap() {
        return GridMapLoader.load("""
                {"mapId":"considerations_test","cellSize":32,"width":9,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["........."],
                "zoneLegend":{"T":"T_SPAWN","A":"A_SITE","B":"B_SITE"},
                "zones":["TTTAAABBB"]}
                """);
    }

    private static Player player(GridMap map, int id, Side side, int x) {
        return new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, 0)), 320), STEADY);
    }

    private static RoundState round(GridMap map, List<Player> players) {
        return new RoundState(new RoundRules(1000, 5, 5, 400, List.of(A_SITE, B_SITE)), map, players,
                players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
    }

    private static RoundState plantedRound(GridMap map, List<Player> players, PlayerId planterId, int plantTicks) {
        RoundState r = new RoundState(new RoundRules(1000, plantTicks, 5, 400, List.of(A_SITE, B_SITE)), map, players, planterId);
        r.startPlant(planterId);
        for (int i = 0; i < plantTicks; i++) r.advanceOneTick();
        return r;
    }

    private static RoundSimulator simulator(GridMap map, RoundState round) {
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 30, 1, 1, 1, 600);
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        RoundDriver inert = new RoundDriver() {
            @Override public void advanceOneTick(RoundState r) { }
            @Override public double facingDegrees(PlayerId id) { return 0.0; }
        };
        return new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, inert);
    }

    @Test
    void healthConfidenceFallsAsHealthDrops() {
        var map = corridorMap();
        var p = player(map, 1, Side.T, 1);
        var round = round(map, List.of(p));
        var consideration = new HealthConfidenceConsideration();

        assertEquals(1.0, consideration.score(new TacticalContext(p, round, map, null, 0), new Push(A_SITE)), 1e-9);
        round.applyDamage(p.id(), 65);
        assertTrue(consideration.score(new TacticalContext(p, round, map, null, 0), new Push(A_SITE)) < 0.7,
                "badly hurt should lower confidence");
    }

    @Test
    void healthUrgencyIsTheInverseOfHealthConfidence() {
        var map = corridorMap();
        var p = player(map, 1, Side.T, 1);
        var round = round(map, List.of(p));
        round.applyDamage(p.id(), 65);
        var ctx = new TacticalContext(p, round, map, null, 0);

        double confidence = new HealthConfidenceConsideration().score(ctx, new Fallback(A_SITE));
        double urgency = new HealthUrgencyConsideration().score(ctx, new Fallback(A_SITE));
        assertEquals(1.0, confidence + urgency, 1e-9);
    }

    @Test
    void distanceConfidenceFavorsTheCloserZoneAndIsNeutralOtherwise() {
        var map = corridorMap();
        var p = player(map, 1, Side.T, 1); // T_SPAWN, closer to A_SITE than B_SITE
        var round = round(map, List.of(p));
        var ctx = new TacticalContext(p, round, map, null, 0);
        var consideration = new DistanceConfidenceConsideration();

        assertTrue(consideration.score(ctx, new Push(A_SITE)) > consideration.score(ctx, new Push(B_SITE)));
        assertEquals(0.5, consideration.score(ctx, new Plant()), 1e-9, "neutral for a non-ZoneObjective candidate");
    }

    @Test
    void teamBalancePrefersTheLessCommittedSite() {
        var map = corridorMap();
        var committed = player(map, 1, Side.T, 4); // already sitting in A_SITE
        var deciding = player(map, 2, Side.T, 1);
        var round = round(map, List.of(committed, deciding));
        var ctx = new TacticalContext(deciding, round, map, null, 0);
        var consideration = new TeamBalanceConsideration();

        assertTrue(consideration.score(ctx, new Push(B_SITE)) > consideration.score(ctx, new Push(A_SITE)),
                "a teammate already committed to A should make B look better");
        assertEquals(0.5, consideration.score(ctx, new Plant()), 1e-9, "neutral for a non-ZoneObjective candidate");
    }

    @Test
    void informationUrgencyIsHighWithNoBeliefsAndDropsOnceAccountedFor() {
        var map = corridorMap();
        var t = player(map, 1, Side.T, 1);
        var enemy = player(map, 2, Side.CT, 7);
        var round = round(map, List.of(t, enemy));
        var sim = simulator(map, round);
        var ctx = new TacticalContext(t, round, map, sim, sim.currentTick());
        var consideration = new InformationUrgencyConsideration();

        assertEquals(1.0, consideration.score(ctx, new Peek(A_SITE, B_SITE)), 1e-9, "no belief at all - fully unaccounted");

        sim.beliefStateOf(t.id()).update(new EnemyBelief(enemy.id(), B_SITE, sim.currentTick(), 1.0, InfoSource.SIGHT));
        assertEquals(0.0, consideration.score(ctx, new Peek(A_SITE, B_SITE)), 1e-9, "fresh full-confidence sighting - fully accounted");
    }

    @Test
    void beliefMatchReadsTheStrongestMatchingBeliefAndOnlyThatZone() {
        var map = corridorMap();
        var t = player(map, 1, Side.T, 1);
        var enemy = player(map, 2, Side.CT, 7);
        var round = round(map, List.of(t, enemy));
        var sim = simulator(map, round);
        var ctx = new TacticalContext(t, round, map, sim, sim.currentTick());
        var consideration = new BeliefMatchConsideration();

        assertEquals(0.0, consideration.score(ctx, new Trade(B_SITE)), 1e-9, "no belief yet");

        sim.beliefStateOf(t.id()).update(new EnemyBelief(enemy.id(), B_SITE, sim.currentTick(), 1.0, InfoSource.DEATH_INFO));
        assertEquals(1.0, consideration.score(ctx, new Trade(B_SITE)), 1e-9);
        assertEquals(0.0, consideration.score(ctx, new Trade(A_SITE)), 1e-9, "belief points at B, not A");

        // Roadmap F6 catalog "Rotation" pass 1: generalized beyond Trade/Peek to any
        // ZoneObjective, so the same belief also drives a Hold candidate's score.
        assertEquals(1.0, consideration.score(ctx, new Hold(B_SITE)), 1e-9);
        assertEquals(0.0, consideration.score(ctx, new Hold(A_SITE)), 1e-9);
    }

    @Test
    void threatAbsenceDropsWhenABeliefPlacesAnEnemyRightHere() {
        var map = corridorMap();
        var t = player(map, 1, Side.T, 4); // sits in A_SITE
        var enemy = player(map, 2, Side.CT, 7);
        var round = round(map, List.of(t, enemy));
        var sim = simulator(map, round);
        var ctx = new TacticalContext(t, round, map, sim, sim.currentTick());
        var consideration = new ThreatAbsenceConsideration();

        assertEquals(1.0, consideration.score(ctx, new Plant()), 1e-9, "no belief of anyone here - looks clear");

        sim.beliefStateOf(t.id()).update(new EnemyBelief(enemy.id(), A_SITE, sim.currentTick(), 1.0, InfoSource.SIGHT));
        assertEquals(0.0, consideration.score(ctx, new Plant()), 1e-9, "a confident belief right here - not clear");
    }

    @Test
    void fuseUrgencyRisesAsTheFuseRunsLow() {
        var map = corridorMap();
        var t = player(map, 1, Side.T, 4);
        var ct = player(map, 2, Side.CT, 7);
        var round = plantedRound(map, List.of(t, ct), t.id(), 2);
        assertTrue(round.bomb().state() instanceof Planted);
        var ctx = new TacticalContext(ct, round, map, null, 0);
        var consideration = new FuseUrgencyConsideration();

        double urgencyFresh = consideration.score(ctx, new Defuse());
        for (int i = 0; i < 350; i++) round.advanceOneTick();
        double urgencyLate = consideration.score(ctx, new Defuse());

        assertTrue(urgencyLate > urgencyFresh, "less fuse time remaining should mean more urgency");
    }

    @Test
    void fuseUrgencyIsZeroWithNoBombPlanted() {
        var map = corridorMap();
        var t = player(map, 1, Side.T, 1);
        var round = round(map, List.of(t));
        assertEquals(0.0, new FuseUrgencyConsideration().score(new TacticalContext(t, round, map, null, 0), new Defuse()), 1e-9);
    }

    @Test
    void teammatesCoveringRisesWithMoreTeammatesAtTheSite() {
        var map = corridorMap();
        var carrier1 = player(map, 1, Side.T, 4);
        var defuser1 = player(map, 2, Side.CT, 4);
        var alone = plantedRound(map, List.of(carrier1, defuser1), carrier1.id(), 2);
        double aloneScore = new TeammatesCoveringConsideration().score(new TacticalContext(defuser1, alone, map, null, 0), new Defuse());

        var carrier2 = player(map, 3, Side.T, 4);
        var defuser2 = player(map, 4, Side.CT, 4);
        var covering = player(map, 5, Side.CT, 4);
        var covered = plantedRound(map, List.of(carrier2, defuser2, covering), carrier2.id(), 2);
        double coveredScore = new TeammatesCoveringConsideration().score(new TacticalContext(defuser2, covered, map, null, 0), new Defuse());

        assertTrue(coveredScore > aloneScore, "a covering teammate at the site should raise confidence to commit");
    }

    @Test
    void teamCommitmentRisesWithMoreNearbyTeammates() {
        var map = corridorMap();
        var lonelyLurker = player(map, 1, Side.T, 1);
        var lonely = round(map, List.of(lonelyLurker, player(map, 2, Side.CT, 7)));
        double loneScore = new TeamCommitmentConsideration()
                .score(new TacticalContext(lonelyLurker, lonely, map, null, 0), new PickupBomb());

        var grouped = player(map, 3, Side.T, 1);
        var groupedRound = round(map, List.of(grouped, player(map, 4, Side.T, 1), player(map, 5, Side.CT, 7)));
        double groupedScore = new TeamCommitmentConsideration()
                .score(new TacticalContext(grouped, groupedRound, map, null, 0), new PickupBomb());

        assertTrue(groupedScore > loneScore,
                "a player with teammates nearby should score higher than one about to lurk alone");
    }

    @Test
    void repositionBoredomIsAFixedNeutralScore() {
        var map = corridorMap();
        var p = player(map, 1, Side.T, 1);
        var round = round(map, List.of(p));
        var ctx = new TacticalContext(p, round, map, null, 0);

        assertEquals(0.5, new RepositionBoredomConsideration().score(ctx, new Reposition(new GridPosition(2, 0))), 1e-9);
    }

    @Test
    void pressureIsZeroAtEvenNumbers() {
        var map = corridorMap();
        var lone = player(map, 1, Side.CT, 7);
        var round = round(map, List.of(lone, player(map, 2, Side.T, 1)));

        assertEquals(0.0, new PressureConsideration().score(new TacticalContext(lone, round, map, null, 0), new ThrowSmoke(A_SITE)));
    }

    @Test
    void pressureRisesWhenOutnumbered() {
        var map = corridorMap();
        var anchor = player(map, 1, Side.CT, 7);
        var round = round(map, List.of(anchor,
                player(map, 2, Side.T, 1), player(map, 3, Side.T, 1), player(map, 4, Side.T, 1)));

        double score = new PressureConsideration().score(new TacticalContext(anchor, round, map, null, 0), new ThrowSmoke(A_SITE));

        assertEquals(2.0 / 3.0, score, 1e-9, "1 CT vs 3 T: (3-1)/3");
    }

    @Test
    void pressureIsZeroWithANumericAdvantage() {
        var map = corridorMap();
        var advantaged = player(map, 1, Side.CT, 7);
        var round = round(map, List.of(advantaged,
                player(map, 2, Side.CT, 7), player(map, 3, Side.CT, 7), player(map, 4, Side.T, 1)));

        double score = new PressureConsideration().score(new TacticalContext(advantaged, round, map, null, 0), new ThrowSmoke(A_SITE));

        assertEquals(0.0, score, "3 CT vs 1 T is an advantage, not pressure - never negative");
    }
}
