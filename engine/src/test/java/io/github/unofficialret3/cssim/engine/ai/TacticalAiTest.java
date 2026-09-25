package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Behavior tests for the F2 scored Action-Set decision layer. */
class TacticalAiTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);
    /** Maximum GameSense/Consistency - minimizes F3 decision noise, for tests that need
     *  a disposition-driven score gap to survive comfortably regardless of noise draw. */
    private static final Attributes LOW_NOISE = new Attributes(50, 50, 50, 50, 100, 100, 50);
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

    private static Player player(GridMap map, int id, Side side, int x, Disposition disposition) {
        return new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, 0)), 320), STEADY, disposition);
    }

    private static ZoneId zoneOf(GridMap map, Player p) {
        return io.github.unofficialret3.cssim.engine.perception.Perception.zoneOf(map, p);
    }

    /** Every registered consideration weighted equally at 1.0 - a fair fight between
     *  candidates, used wherever a test doesn't need one factor to dominate. */
    private static AiWeights uniformWeights() {
        Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
        for (String action : ConsiderationRegistry.actionNames()) {
            Map<String, Double> perConsideration = new LinkedHashMap<>();
            for (Consideration c : ConsiderationRegistry.considerationsFor(action)) {
                perConsideration.put(c.name(), 1.0);
            }
            weights.put(action, perConsideration);
        }
        return new AiWeights("test-uniform", weights);
    }

    /** Every (action, consideration) pair at a token weight, except the one named pair
     *  at a dominant weight - isolates whether a single consideration, when it clearly
     *  matters for that action, can win against competing actions regardless of exact
     *  map geometry: every unfavored candidate has zero total weight, so it scores
     *  exactly {@code TacticalAi.MIN_FACTOR} (the zero-weight floor) - any candidate
     *  with a real, positive score for the favored consideration beats that cleanly. */
    private static AiWeights weightsFavoring(String favoredAction, String favoredConsideration) {
        return headToHead(favoredAction, favoredConsideration, null, null);
    }

    /** Like {@link #weightsFavoring}, but also gives one specific competing action a
     *  real (non-floored) baseline via one of its own considerations - needed whenever
     *  a test cares about the *losing* side too (e.g. "holds instead of defusing"),
     *  since two candidates both floored at the zero-weight minimum would otherwise tie. */
    private static AiWeights headToHead(String favoredAction, String favoredConsideration,
                                         String competingAction, String competingConsideration) {
        Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
        for (String action : ConsiderationRegistry.actionNames()) {
            Map<String, Double> perConsideration = new LinkedHashMap<>();
            for (Consideration c : ConsiderationRegistry.considerationsFor(action)) {
                boolean isFavored = action.equals(favoredAction) && c.name().equals(favoredConsideration);
                boolean isCompeting = action.equals(competingAction) && c.name().equals(competingConsideration);
                perConsideration.put(c.name(), (isFavored || isCompeting) ? 1.0 : 0.0);
            }
            weights.put(action, perConsideration);
        }
        return new AiWeights("test-headtohead", weights);
    }

    /** Like {@link #weightsFavoring}, plus a small extra weight on one more (action,
     *  consideration) pair - since F3, two candidates that both floor at exactly
     *  {@link TacticalAi#MIN_FACTOR} no longer tie deterministically by enumeration
     *  order (see {@code TacticalAi}'s F3 class doc): each gets its own independent
     *  decision-noise draw, so an otherwise-exact tie becomes a coin flip. A test that
     *  needs one particular side of such a tie deterministically (not the tie-break
     *  behavior itself, which {@code fallbackDoesNotWinATieOverTheSafeDefault}-style
     *  tests cover directly) should give the intended winner a small real edge here,
     *  well above decision-noise magnitude, instead of relying on enumeration order. */
    private static AiWeights weightsFavoringWithTiebreak(String favoredAction, String favoredConsideration,
                                                           String tiebreakAction, String tiebreakConsideration, double tiebreakWeight) {
        Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
        for (String action : ConsiderationRegistry.actionNames()) {
            Map<String, Double> perConsideration = new LinkedHashMap<>();
            for (Consideration c : ConsiderationRegistry.considerationsFor(action)) {
                boolean isFavored = action.equals(favoredAction) && c.name().equals(favoredConsideration);
                boolean isTiebreak = action.equals(tiebreakAction) && c.name().equals(tiebreakConsideration);
                perConsideration.put(c.name(), isFavored ? 1.0 : (isTiebreak ? tiebreakWeight : 0.0));
            }
            weights.put(action, perConsideration);
        }
        return new AiWeights("test-tiebreak", weights);
    }

    private static final class Fixture {
        private final GridMap map;
        private final List<Player> players = new ArrayList<>();
        private TacticalAi tactical;
        private RoundState round;
        private RoundSimulator sim;
        private Engine engine;

        Fixture(GridMap map) {
            this.map = map;
        }

        Player add(int id, Side side, int x) {
            Player p = player(map, id, side, x);
            players.add(p);
            return p;
        }

        Player add(int id, Side side, int x, Disposition disposition) {
            Player p = player(map, id, side, x, disposition);
            players.add(p);
            return p;
        }

        Player addRaw(Player p) {
            players.add(p);
            return p;
        }

        void start(long seed, double damage, ZoneId siteA, ZoneId siteB, int plantTicks, int defuseTicks, AiWeights weights) {
            start(seed,damage,siteA,siteB,plantTicks,defuseTicks,weights,RoundPressureContext.NEUTRAL);
        }

        void start(long seed, double damage, ZoneId siteA, ZoneId siteB, int plantTicks, int defuseTicks,
                AiWeights weights, RoundPressureContext pressure) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, damage, 1, 1, 1, 600);
            engine = new Engine(new MatchSetup(map.mapId()), seed);
            tactical = new TacticalAi(map, players, siteA, siteB, weights, engine.state().rng());
            round = new RoundState(new RoundRules(1000, plantTicks, defuseTicks, 400, List.of(siteA, siteB)), map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id(), pressure);
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, tactical);
            tactical.attachSimulator(sim);
        }

        void ticks(int count) {
            for (int i = 0; i < count && !round.isOver(); i++) sim.advanceOneTick();
        }
    }

    @Test
    void pushPrefersTheLessCommittedSiteOverASimpleDefaultAssignment() {
        var f = new Fixture(corridorMap());
        var committed = f.add(1, Side.T, 6); // already sitting in A_SITE
        var deciding = f.add(2, Side.T, 1);
        f.add(3, Side.CT, 13); // isolated filler - a round with no living opponent ends instantly
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Push", "teamBalance"));

        f.ticks(30);

        assertEquals(B_SITE, zoneOf(f.map, deciding),
                "a teammate already at A should make B look better than a fixed roster-order assignment would");
        assertEquals(A_SITE, zoneOf(f.map, committed), "the already-committed player has no reason to move");
    }

    @Test
    void holdReachesAndSettlesAtASite() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13); // isolated filler - the (unused) bomb carrier
        var ct = f.add(2, Side.CT, 1);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, uniformWeights());

        f.ticks(40);

        ZoneId zone = zoneOf(f.map, ct);
        assertTrue(A_SITE.equals(zone) || B_SITE.equals(zone), () -> "expected a site, was " + zone);
    }

    @Test
    void immobilizedPlayerIsSkippedEntirelyEvenUnderAStrongTrigger() {
        var f = new Fixture(corridorMap());
        var carrier = f.add(1, Side.T, 6); // starts right on site A
        f.add(2, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, uniformWeights());

        f.ticks(1);
        assertTrue(round(f).bomb().state() instanceof Planting, () -> "expected Planting, was " + round(f).bomb().state());
        assertTrue(round(f).isImmobilized(carrier.id()));

        var positionBefore = carrier.mover().position();
        round(f).applyDamage(carrier.id(), 90); // 10 health left - would normally force an immediate Fallback
        f.ticks(1);

        assertEquals(positionBefore, carrier.mover().position(),
                "immobilized players are skipped entirely by TacticalAi, even under a strong trigger");
        assertTrue(round(f).bomb().state() instanceof Planting, "the plant itself continues uninterrupted");
    }

    @Test
    void plantingPreparationFollowsTheReceivedSiteRatherThanPlantingAtANearerSite() {
        var f = new Fixture(corridorMap());
        var carrier = f.add(1, Side.T, 1);
        f.add(2, Side.CT, 13);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Plant", "threatAbsence"));
        f.tactical.applyGameplanZoneCall(carrier.id(), B_SITE);
        f.ticks(40);
        assertTrue(f.round.bomb().state() instanceof Planted);
        var planted = (Planted) f.round.bomb().state();
        assertEquals(B_SITE, f.map.cellAt(planted.position().x(), planted.position().y()).zoneId());
    }

    @Test
    void plantingPreparationStagesUntilAReceivedSiteCallReleasesIt() {
        var f = new Fixture(corridorMap());
        var carrier = f.add(1, Side.T, 1);
        f.add(2, Side.CT, 13);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Plant", "threatAbsence"));
        f.tactical.applyGameplanZoneCall(carrier.id(), MID);
        f.ticks(40);
        assertEquals(MID, zoneOf(f.map, carrier));
        assertTrue(f.round.bomb().state() instanceof Carried);
        f.tactical.applyGameplanZoneCall(carrier.id(), B_SITE);
        f.ticks(40);
        assertTrue(f.round.bomb().state() instanceof Planted);
        var planted = (Planted) f.round.bomb().state();
        assertEquals(B_SITE, f.map.cellAt(planted.position().x(), planted.position().y()).zoneId());
    }

    @Test
    void plantSucceedsOnceTheCarrierReachesASite() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 1);
        f.add(2, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, uniformWeights());

        f.ticks(60);

        assertTrue(round(f).bomb().state() instanceof Planted, () -> "expected Planted, was " + round(f).bomb().state());
    }

    @Test
    void pickupBombPrefersATeammateWithBetterCommitment() {
        var f = new Fixture(corridorMap());
        var carrier = f.add(1, Side.T, 1);
        // Nearer to the drop (and the lower player ID, so it's evaluated first within a
        // tick - see below) than its teammate below: real designated fetcher.
        var fetcher = f.add(2, Side.T, 4); // in MID, well within pathing range of the drop at T_SPAWN
        f.add(3, Side.T, 5); // also in MID, near the fetcher - gives it real team commitment
        f.add(4, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("PickupBomb", "teamCommitment"));

        // Dropped before anyone's first-ever decision, and fetcher (the nearer one) has
        // the lower player ID: TacticalAi evaluates and moves players in ascending-ID
        // order within a tick (roadmap 1.1's fixed consumption order), so fetcher's own
        // PickupBomb-vs-Push decision is scored *before* its teammate has moved at all -
        // teamCommitment reads real, undisturbed adjacency. Getting this order backwards
        // (nearer teammate evaluated *second*) would have it read post-movement state
        // instead: the first-evaluated player already relocated toward whichever
        // Push(A)/Push(B) won its own, separately-noised tie (see TacticalAi's F3 class
        // doc), possibly right out of the zone, zeroing teamCommitment for real before
        // PickupBomb ever gets a fair, non-floored score to win with.
        round(f).reportDeath(carrier.id());
        assertTrue(round(f).bomb().state() instanceof Dropped, "carrier's death should drop the bomb");

        f.ticks(60);

        assertFalse(round(f).bomb().state() instanceof Dropped,
                () -> "expected the well-commitmented fetcher to grab the dropped bomb, bomb is " + round(f).bomb().state());
        assertTrue(fetcher.alive());
    }

    @Test
    void defuseWinsWhenTheSiteReadsClearButLosesWhenAThreatBeliefExists() {
        AiWeights weights = headToHead("Defuse", "threatAbsence", "Hold", "healthConfidence");

        // The planter is removed via the round's own API (not combat) before TacticalAi
        // ever ticks, so no sight/sound between planter and defuser can contaminate the
        // defuser's belief state - the "clear" case needs to be genuinely clear, not
        // clear-except-for-the-visible-enemy-standing-right-there.
        var clear = new Fixture(corridorMap());
        var clearPlanter = clear.add(1, Side.T, 6);
        var clearDefuser = clear.add(2, Side.CT, 8);
        clear.start(1, 0.01, A_SITE, B_SITE, 3, 3, weights);
        round(clear).startPlant(clearPlanter.id());
        for (int i = 0; i < 3; i++) round(clear).advanceOneTick();
        round(clear).reportDeath(clearPlanter.id());
        clear.ticks(1);

        assertTrue(tactical(clear).currentActionFor(clearDefuser.id()) instanceof Defuse,
                () -> "expected Defuse on a genuinely clear site, was " + tactical(clear).currentActionFor(clearDefuser.id()));

        var threatened = new Fixture(corridorMap());
        var threatenedPlanter = threatened.add(1, Side.T, 6);
        var enemyMarker = threatened.add(2, Side.T, 13); // isolated - only its id is used, an enemy from the CT defuser's perspective
        var threatenedDefuser = threatened.add(3, Side.CT, 8);
        threatened.start(1, 0.01, A_SITE, B_SITE, 3, 3, weights);
        round(threatened).startPlant(threatenedPlanter.id());
        for (int i = 0; i < 3; i++) round(threatened).advanceOneTick();
        round(threatened).reportDeath(threatenedPlanter.id());
        int now = threatened.sim.currentTick();
        threatened.sim.beliefStateOf(threatenedDefuser.id())
                .update(new EnemyBelief(enemyMarker.id(), A_SITE, now, 1.0, InfoSource.SIGHT));
        threatened.ticks(1);

        assertFalse(tactical(threatened).currentActionFor(threatenedDefuser.id()) instanceof Defuse,
                () -> "a believed threat at the site should make holding win over an immediate defuse, was "
                        + tactical(threatened).currentActionFor(threatenedDefuser.id()));
    }

    /** Teammates approaching a multi-cell site receive different stopping cells in fixed ID order. */
    @Test void zoneDestinationsSeparateTeammatesWithoutChangingTheirAssignedZone() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13);
        var a = f.add(2, Side.T, 1);
        var b = f.add(3, Side.T, 2);
        f.add(4, Side.CT, 13);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Push", "distanceConfidence"));
        f.ticks(12);
        assertEquals(A_SITE, zoneOf(f.map,a));
        assertEquals(A_SITE, zoneOf(f.map,b));
        assertNotEquals(a.mover().position(),b.mover().position());
        assertFalse(a.mover().isMoving());
        assertFalse(b.mover().isMoving());
    }

    /** If all site cells are occupied, soft destination reservations must not prohibit reaching the site. */
    @Test void fullyOccupiedZoneStillAllowsAnApproach() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13);
        var incoming = f.add(2, Side.T, 1);
        f.add(3, Side.T, 6); f.add(4, Side.T, 7); f.add(5, Side.T, 8);
        f.add(6, Side.CT, 13);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Push", "distanceConfidence"));
        f.ticks(12);
        assertEquals(A_SITE,zoneOf(f.map,incoming));
        assertFalse(incoming.mover().isMoving());
    }

    /** A disconnected unoccupied island may not steal the destination from a reachable occupied site. */
    @Test void unreachableFreeZoneCellsDoNotBlockTheOccupiedReachableEntrance() {
        var map = GridMapLoader.load("""
                {"mapId":"split_zone","cellSize":32,"width":14,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["......#.....#."],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","#":null,"O":"OFF_MAP"},
                "zones":["TTTAAA#AMBBB#O"]}
                """);
        var f = new Fixture(map);
        f.add(1, Side.T, 13);
        var incoming = f.add(2, Side.T, 0);
        f.add(3, Side.T, 3); f.add(4, Side.T, 4); f.add(5, Side.T, 5);
        f.add(6, Side.CT, 13);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Push", "distanceConfidence"));
        f.ticks(12);
        assertEquals(A_SITE,zoneOf(f.map,incoming));
        assertTrue(incoming.mover().position().x()<6*32);
        assertFalse(incoming.mover().isMoving());
    }

    @Test
    void fallbackWinsWhenCriticallyHurt() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13); // isolated filler - the (unused) bomb carrier, so Plant never preempts Fallback
        var t = f.add(2, Side.T, 1); // T_SPAWN
        f.add(3, Side.CT, 13); // isolated filler
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Fallback", "healthUrgency"));

        f.ticks(4); // still walking through MID toward a site; previousZone is now T_SPAWN
        assertEquals(MID, zoneOf(f.map, t));

        round(f).applyDamage(t.id(), 90); // 10 health left - critically hurt
        f.ticks(10); // strong trigger fires next tick; plenty of time to fully retreat

        assertEquals(T_SPAWN, zoneOf(f.map, t), "retreats exactly one zone back, not all the way to spawn and beyond");
        assertTrue(tactical(f).currentActionFor(t.id()) instanceof Fallback);
    }

    @Test
    void tradeWinsWithAFreshDeathInfoBelief() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13); // isolated filler - the (unused) bomb carrier, so Plant never competes with Trade
        var survivor = f.add(2, Side.T, 1);
        var enemyZoneMarker = f.add(3, Side.CT, 13); // isolated - only its id is used, kept invisible
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("Trade", "beliefMatch"));
        f.ticks(1);

        int now = f.sim.currentTick();
        f.sim.beliefStateOf(survivor.id()).update(new EnemyBelief(enemyZoneMarker.id(), B_SITE, now, 1.0, InfoSource.DEATH_INFO));

        f.ticks(1);
        assertTrue(tactical(f).currentActionFor(survivor.id()) instanceof Trade, "picks up the trade over its default push");
        f.ticks(30);
        assertEquals(B_SITE, zoneOf(f.map, survivor), "ends up at the believed killer's zone");
    }

    /** Trade's beliefMatch weighted against distanceConfidence, and Push against its own
     *  distanceConfidence alone - roadmap F5's own DoD, "two players with identical
     *  Attributes but different Disposition behave visibly differently": same map,
     *  weights and belief, only {@code independence} differs. */
    private static AiWeights tradeVsPushWeights() {
        Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
        for (String action : ConsiderationRegistry.actionNames()) {
            Map<String, Double> perConsideration = new LinkedHashMap<>();
            for (Consideration c : ConsiderationRegistry.considerationsFor(action)) {
                double w = switch (action + ":" + c.name()) {
                    case "Trade:beliefMatch", "Trade:distanceConfidence", "Push:distanceConfidence" -> 1.0;
                    default -> 0.0;
                };
                perConsideration.put(c.name(), w);
            }
            weights.put(action, perConsideration);
        }
        return new AiWeights("test-disposition", weights);
    }

    /** LOW_NOISE keeps F3's decision noise minimal so the disposition-driven score gap
     *  (roughly 0.06, well above LOW_NOISE's σ ≈ 0.008) survives regardless of noise draw. */
    private static Player lowNoiseSurvivor(GridMap map, int x, Disposition disposition) {
        return new Player(new PlayerId(2), Side.T, new Mover(map, map.cellCenter(new GridPosition(x, 0)), 320), LOW_NOISE, disposition);
    }

    @Test
    void independenceBiasesTradeVsPushOnTheFirstDecision() {
        var weights = tradeVsPushWeights();

        var solo = new Fixture(corridorMap());
        solo.add(1, Side.T, 13); // isolated filler - the (unused) bomb carrier
        var soloSurvivor = solo.addRaw(lowNoiseSurvivor(solo.map, 4, new Disposition(0, 1.0, 0)));
        var soloMarker = solo.add(3, Side.CT, 13); // isolated - only its id is used
        solo.start(42, 0.01, A_SITE, B_SITE, 5, 5, weights);
        solo.sim.beliefStateOf(soloSurvivor.id()).update(new EnemyBelief(soloMarker.id(), B_SITE, 0, 1.0, InfoSource.DEATH_INFO));
        solo.ticks(1);
        assertTrue(tactical(solo).currentActionFor(soloSurvivor.id()) instanceof Push,
                () -> "solo-leaning (independence=+1) should skip the trade, was " + tactical(solo).currentActionFor(soloSurvivor.id()));

        var grouped = new Fixture(corridorMap());
        grouped.add(1, Side.T, 13);
        var groupedSurvivor = grouped.addRaw(lowNoiseSurvivor(grouped.map, 4, new Disposition(0, -1.0, 0)));
        var groupedMarker = grouped.add(3, Side.CT, 13);
        grouped.start(42, 0.01, A_SITE, B_SITE, 5, 5, weights);
        grouped.sim.beliefStateOf(groupedSurvivor.id()).update(new EnemyBelief(groupedMarker.id(), B_SITE, 0, 1.0, InfoSource.DEATH_INFO));
        grouped.ticks(1);
        assertTrue(tactical(grouped).currentActionFor(groupedSurvivor.id()) instanceof Trade,
                () -> "grouped-leaning (independence=-1) should take the trade, was " + tactical(grouped).currentActionFor(groupedSurvivor.id()));
    }

    @Test
    void rotateRelabelsOnlyWhenTheWinningSiteActuallyChanges() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13); // isolated filler - the (unused) bomb carrier, so Plant never competes with Push
        var t1 = f.add(2, Side.T, 1);
        var t2 = f.add(3, Side.T, 1);
        f.add(4, Side.CT, 13); // isolated filler
        // A small distanceConfidence weight alongside teamBalance's dominant one: at
        // tick 0 teamBalance is genuinely tied (nobody committed to either site yet), and
        // since F3 an exact tie is a per-candidate noise coin flip, not an enumeration-
        // order default (see TacticalAi's F3 class doc) - both players start closer to
        // A_SITE than B_SITE, so this breaks that initial tie deterministically without
        // touching the later teamBalance-driven switch this test actually exercises.
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5,
                weightsFavoringWithTiebreak("Push", "teamBalance", "Push", "distanceConfidence", 0.3));

        f.ticks(1);
        assertTrue(tactical(f).currentActionFor(t1.id()) instanceof Push, "first-ever choice is never a relabel");

        f.ticks(15); // both travel to A (nearer to spawn - see the distanceConfidence tiebreak above)
        assertEquals(A_SITE, zoneOf(f.map, t1));
        assertEquals(A_SITE, zoneOf(f.map, t2));

        f.ticks(20); // past the commit window - t1 re-evaluates first and now sees t2 already at A
        assertTrue(tactical(f).currentActionFor(t1.id()) instanceof Rotate,
                "same Push/Hold executor, but now labeled Rotate since the winning site changed from last time");
    }

    @Test
    void peekWinsWithNoInformationAndReturnsToTheSite() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.T, 13); // isolated filler - just needs to exist as the (unused) bomb carrier
        var ct = f.add(2, Side.CT, 6); // starts at A_SITE
        // A small distanceConfidence weight on Hold: once the peek's own commit window
        // elapses while ct is still off-site (mid hold/return), Peek isn't a candidate
        // (candidatesFor only offers it while atASite) and Hold(A)/Hold(B) both floor at
        // MIN_FACTOR - an exact tie F3 now breaks per-candidate by noise rather than
        // enumeration order (see TacticalAi's F3 class doc). ct is always nearer A_SITE
        // (where it started and is returning to) than B_SITE during that window, so this
        // breaks the tie deterministically without touching Peek's own dominant score.
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5,
                weightsFavoringWithTiebreak("Peek", "informationUrgency", "Hold", "distanceConfidence", 0.3));

        f.ticks(1); // already at the site, no belief about anyone - Peek should win
        assertTrue(tactical(f).currentActionFor(ct.id()) instanceof Peek);
        assertNotEquals(A_SITE, zoneOf(f.map, ct), "left the site to peek into a neighboring zone");

        f.ticks(TacticalAi.PEEK_HOLD_TICKS + 20);

        assertEquals(A_SITE, zoneOf(f.map, ct), "returns to the site once the peek's hold time elapses");
    }

    private static RoundState round(Fixture f) {
        return f.round;
    }

    private static TacticalAi tactical(Fixture f) {
        return f.tactical;
    }

    private static List<UtilityThrown> utilityThrownEvents(Fixture f) {
        return f.engine.state().eventStream().events().stream()
                .filter(UtilityThrown.class::isInstance).map(UtilityThrown.class::cast).toList();
    }

    // ---- Roadmap H4: utility joins the scored candidate pool -------------------------

    @Test
    void aLonelyOutnumberedAnchorThrowsSmokeToBuyTime() {
        var f = new Fixture(corridorMap());
        var anchor = f.add(1, Side.CT, 6); // holding A_SITE alone
        f.add(2, Side.T, 1);
        f.add(3, Side.T, 1);
        f.add(4, Side.T, 1);
        // Near-harmless damage - this test is about the throw decision, not the fight.
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("ThrowSmoke", "pressure"));

        f.ticks(10);

        List<UtilityThrown> thrown = utilityThrownEvents(f).stream()
                .filter(event -> event.thrower().equals(anchor.id()) && event.kind() == UtilityKind.SMOKE).toList();
        assertEquals(1, thrown.size());
        assertEquals(anchor.id(), thrown.get(0).thrower());
        assertEquals(UtilityKind.SMOKE, thrown.get(0).kind());
    }

    @Test
    void anEvenMatchupNeverThrowsSmokeJustForPressure() {
        var f = new Fixture(corridorMap());
        f.add(1, Side.CT, 6);
        f.add(2, Side.T, 1);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("ThrowSmoke", "pressure"));

        f.ticks(10);

        assertTrue(utilityThrownEvents(f).isEmpty(), "1v1 has zero pressure - nothing to buy time against");
    }

    @Test
    void groupingAloneDoesNotJustifyAnImmediateFlash() {
        var f = new Fixture(corridorMap());
        var lead = f.add(1, Side.T, 1); // T_SPAWN, backed up by two teammates in the same zone
        f.add(2, Side.T, 1);
        f.add(3, Side.T, 1);
        f.add(4, Side.CT, 13); // isolated filler - a round with no living opponent ends instantly
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, uniformWeights());

        assertEquals(T_SPAWN, zoneOf(f.map, lead), "still approaching, not yet on a site");
        f.ticks(5);

        List<UtilityThrown> thrown = utilityThrownEvents(f);
        assertTrue(thrown.stream().noneMatch(event -> event.kind() == UtilityKind.FLASH),
                "grouping without a usable threat must not cause spawn flash dumping");
    }

    @Test
    void aKnownThreatCanJustifyAFlashBeforeReachingTheSite() {
        var f = new Fixture(corridorMap());
        var lead = f.add(1, Side.T, 3);
        f.add(2, Side.T, 3);
        f.add(3, Side.T, 3);
        for (int id = 4; id <= 6; id++) f.add(id, Side.CT, 11);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("ThrowFlash", "teamCommitment"));
        for (int id = 4; id <= 6; id++) f.sim.beliefStateOf(lead.id()).update(
                new EnemyBelief(new PlayerId(id), B_SITE, 0, 1, InfoSource.SOUND));
        f.ticks(1);
        assertTrue(utilityThrownEvents(f).stream().anyMatch(event -> event.thrower().equals(lead.id())
                && event.kind() == UtilityKind.FLASH));
        assertNotEquals(A_SITE, zoneOf(f.map, lead));
    }

    @Test
    void hiddenEnemyPositionsCannotChangeAThrowGivenTheSameKnowledge() {
        List<List<UtilityThrown>> outcomes = new ArrayList<>();
        for (int hiddenX : new int[]{10, 13}) {
            var f = new Fixture(corridorMap());
            var lead = f.add(1, Side.T, 3);
            f.add(2, Side.T, 3);
            f.add(3, Side.T, 3);
            for (int id = 4; id <= 6; id++) f.add(id, Side.CT, hiddenX);
            f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("ThrowFlash", "teamCommitment"));
            for (int id = 4; id <= 6; id++) f.sim.beliefStateOf(lead.id()).update(
                    new EnemyBelief(new PlayerId(id), B_SITE, 0, 1, InfoSource.COMM));
            // Evaluate the driver before perception/combat can legitimately reveal the mutation.
            f.tactical.advanceOneTick(f.round);
            outcomes.add(utilityThrownEvents(f).stream().filter(event -> event.thrower().equals(lead.id())).toList());
        }
        assertFalse(outcomes.get(0).isEmpty());
        assertEquals(outcomes.get(0), outcomes.get(1));
    }

    @Test
    void utilityIsNeverThrownTwiceInOneRound() {
        var f = new Fixture(corridorMap());
        var anchor = f.add(1, Side.CT, 6);
        f.add(2, Side.T, 1);
        f.add(3, Side.T, 1);
        f.add(4, Side.T, 1);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("ThrowSmoke", "pressure"));

        f.ticks(200);

        long smokeThrowsByAnchor = utilityThrownEvents(f).stream()
                .filter(e -> e.thrower().equals(anchor.id()) && e.kind() == UtilityKind.SMOKE).count();
        assertEquals(1, smokeThrowsByAnchor, "SMOKES_PER_ROUND is 1 - eligibility must never offer a second one");
    }

    @Test
    void throwingDoesNotStallTheNextDecisionForThirtyTicks() {
        var f = new Fixture(corridorMap());
        var anchor = f.add(1, Side.CT, 6);
        f.add(2, Side.T, 1);
        f.add(3, Side.T, 1);
        f.add(4, Side.T, 1);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("ThrowSmoke", "pressure"));

        for (int i = 0; i < 100 && utilityThrownEvents(f).isEmpty() && !round(f).isOver(); i++) {
            f.ticks(1);
        }
        assertFalse(utilityThrownEvents(f).isEmpty(), "should have thrown well within a normal decision cycle");

        f.ticks(1);
        TacticalAction next = tactical(f).currentActionFor(anchor.id());
        assertNotNull(next, "the tick right after throwing must already show a fresh decision, not a stale null commitment");
        assertFalse(next instanceof ThrowSmoke, "smokesRemaining is now 0 - it can't still be the consumed throw");
    }

    @Test
    void aPlayerWhoDiesWithUnusedUtilityCausesNoCrash() {
        var f = new Fixture(corridorMap());
        var anchor = f.add(1, Side.CT, 6); // eligible for ThrowSmoke, never gets to use it
        f.add(2, Side.T, 1);
        f.add(3, Side.T, 1);
        f.add(4, Side.T, 1);
        f.start(42, 0.01, A_SITE, B_SITE, 5, 5, weightsFavoring("ThrowSmoke", "pressure"));

        round(f).applyDamage(anchor.id(), Player.FULL_HEALTH); // dead before any decision cycle runs

        f.ticks(50); // must not throw an exception with a dead, still-"eligible" player in the roster

        assertFalse(anchor.alive());
        assertTrue(utilityThrownEvents(f).stream().noneMatch(e -> e.thrower().equals(anchor.id())),
                "a dead player's untouched smokesRemaining must never turn into an actual throw");
    }
    @Test void zeroPressureActualAiProducesIdenticalEventsAndRemainingRngAcrossComposure() {
        String hash = null; Double next = null;
        for (int composure : new int[]{0,50,100}) {
            var f = new Fixture(corridorMap());
            var attributes = new Attributes(50,50,50,50,50,50,50,50,50,composure);
            f.addRaw(new Player(new PlayerId(1),Side.T,
                    new Mover(f.map,f.map.cellCenter(new GridPosition(1,0)),320),attributes));
            f.addRaw(new Player(new PlayerId(2),Side.CT,
                    new Mover(f.map,f.map.cellCenter(new GridPosition(13,0)),320),attributes));
            f.start(909,0.01,A_SITE,B_SITE,5,5,uniformWeights());
            f.ticks(100);
            assertEquals(0, TacticalAi.decisionPressureOf(f.players.get(0),f.round));
            String actual = f.engine.state().eventStream().contentHash();
            double random = f.engine.state().rng().nextDouble();
            if (hash != null) { assertEquals(hash,actual); assertEquals(next.doubleValue(),random); }
            hash=actual; next=random;
        }
    }

    @Test void realScoreNoiseUsesMatchImportanceWithoutAddingARandomDraw() {
        int changed=0;
        for(int seed=910;seed<926;seed++) {
            String first=null; Double next=null;
            for(int composure:new int[]{0,100}) {
                var f=new Fixture(corridorMap());
                var attributes=new Attributes(50,50,50,50,50,50,50,50,50,composure);
                f.addRaw(new Player(new PlayerId(1),Side.T,
                        new Mover(f.map,f.map.cellCenter(new GridPosition(1,0)),320),attributes));
                f.addRaw(new Player(new PlayerId(2),Side.CT,
                        new Mover(f.map,f.map.cellCenter(new GridPosition(13,0)),320),attributes));
                f.start(seed,.01,A_SITE,B_SITE,5,5,uniformWeights(),
                        new RoundPressureContext(15,15,3,3,4,true));
                assertEquals(0,TacticalAi.pressureOf(f.players.get(0),f.round));
                assertTrue(TacticalAi.decisionPressureOf(f.players.get(0),f.round) > .7);
                f.ticks(1);
                String actual=f.players.stream().map(p -> f.tactical.currentActionFor(p.id())).toList().toString();
                double random=f.engine.state().rng().nextDouble();
                if(first != null) {
                    if(!first.equals(actual)) changed++;
                    assertEquals(next.doubleValue(),random);
                }
                first=actual; next=random;
            }
        }
        assertTrue(changed>0,"Composure must reach actual decisions, not only the exposed formula");
    }

}
