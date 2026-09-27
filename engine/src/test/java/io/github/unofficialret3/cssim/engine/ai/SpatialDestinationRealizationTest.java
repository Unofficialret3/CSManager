package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-C integration: TacticalAi realizes already-chosen actions through the
 * shared destination contract, keeps the Gaussian action selector's RNG consumption
 * unchanged, and applies the deterministic urgent-defuse deadline rule.
 */
class SpatialDestinationRealizationTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    /** The two-entrance site of {@link SpatialEvaluatorTest#twoDoorMap()}, plus a small
     *  B site in the top corridor and an isolated filler cell (12,0). */
    static GridMap retakeMap(boolean narrowSite) {
        String row = narrowSite ? "#...#..#..###" : "#...#.....###";
        return GridMapLoader.load("""
            {"mapId":"retake_fixture","cellSize":32,"width":13,"height":9,
            "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
            "cells":["############.",
                     "#..........##",
                     "#...######.##",
                     "#...#......##",
                     "%s",
                     "#.........###",
                     "%s",
                     "#...#.....###",
                     "#############"],
            "zoneLegend":{"T":"T_SPAWN","A":"A_SITE","B":"B_SITE","C":"CT_SPAWN","O":"OFF_MAP","#":null,".":null},
            "zones":["############O",
                     "#TTT.BBBB..##",
                     "#TTT######.##",
                     "#TTT#AAAAA.##",
                     "#TTT#AAAAA###",
                     "#TTT.AAAAA###",
                     "#TTT#AAAAA###",
                     "#TTT#AAAAC###",
                     "#############"]}
            """.formatted(row, row));
    }

    private static AiWeights weights(Map<String, String> favored) {
        Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
        for (String action : ConsiderationRegistry.actionNames()) {
            Map<String, Double> per = new LinkedHashMap<>();
            for (Consideration c : ConsiderationRegistry.considerationsFor(action)) {
                per.put(c.name(), c.name().equals(favored.get(action)) ? 1.0 : 0.0);
            }
            weights.put(action, per);
        }
        return new AiWeights("test-spatial", weights);
    }

    private static final class Fixture {
        final GridMap map;
        final List<Player> players = new ArrayList<>();
        TacticalAi tactical;
        RoundState round;
        RoundSimulator sim;
        Engine engine;

        Fixture(GridMap map) {
            this.map = map;
        }

        Player add(int id, Side side, int x, int y) {
            Player p = new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, y)), 320), STEADY);
            players.add(p);
            return p;
        }

        void start(long seed, int plantTicks, int defuseTicks, int fuseTicks, AiWeights weights) {
            start(seed, plantTicks, defuseTicks, fuseTicks, weights, Map.of());
        }

        void start(long seed, int plantTicks, int defuseTicks, int fuseTicks, AiWeights weights,
                Map<PlayerId, RoleAssignment> roles) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 0.01, 1, 1, 1, 600);
            engine = new Engine(new MatchSetup(map.mapId()), seed);
            tactical = new TacticalAi(map, players, A_SITE, B_SITE, weights, engine.state().rng(), roles);
            round = new RoundState(new RoundRules(1000, plantTicks, defuseTicks, fuseTicks, List.of(A_SITE, B_SITE)), map,
                    players, players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, tactical);
            tactical.attachSimulator(sim);
        }

        void ticks(int count) {
            for (int i = 0; i < count && !round.isOver(); i++) sim.advanceOneTick();
        }

        GridPosition cellOf(Player p) {
            return map.gridPositionOf(p.mover().position());
        }

        /** Plants with the round's own legal API, then removes the planter before the AI
         *  ever ticks, so no perception of the planter contaminates the defender. */
        void plantAndRemovePlanter(Player planter, int plantTicks) {
            round.startPlant(planter.id());
            for (int i = 0; i < plantTicks; i++) round.advanceOneTick();
            assertInstanceOf(Planted.class, round.bomb().state());
            round.reportDeath(planter.id());
        }
    }

    /** Being anywhere in the zone is no longer completion: the Hold player walks past the
     *  zone edge it enters at and settles on its committed, scored cell. */
    @Test
    void holdWalksPastTheZoneEdgeAndSettlesOnItsSelectedCell() {
        var f = new Fixture(retakeMap(false));
        f.add(1, Side.T, 12, 0); // isolated filler carrier
        var ct = f.add(2, Side.CT, 9, 7);
        f.start(42, 5, 5, 400, weights(Map.of("Hold", "distanceConfidence")));
        f.ticks(30);
        assertEquals(A_SITE, f.map.cellAt(f.cellOf(ct).x(), f.cellOf(ct).y()).zoneId());
        assertFalse(ct.mover().isMoving());
        assertNotEquals(new GridPosition(9, 6), f.cellOf(ct), "the old nearest-edge stop");
        var review = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        assertEquals(f.cellOf(ct), review.selected().orElseThrow(), "completion is the selected cell");
        assertTrue(review.key().startsWith("HOLD|A_SITE|"));
        assertFalse(f.tactical.spatialCandidatesFor(ct.id()).isEmpty());
        assertEquals("selected", f.tactical.spatialCandidatesFor(ct.id()).stream()
                .filter(c -> c.position().equals(f.cellOf(ct))).findFirst().orElseThrow().label());
    }

    /** Review Finding 2 (map-control positioning): the shared destination contract is not
     * site-specific. A CT given a received Hold call to a non-site catalog zone
     * (T_SPAWN — a multi-cell zone with no dedicated objective) is realized through the
     * same {@link SpatialProfile#HOLD} profile as a site Hold, with real, multi-candidate
     * scoring — not a stub or a bare "arrived in zone" fallback. This is "map-control
     * positioning" (roadmap {@code THROUGH-J-COMPLETION.md} §2.1-C): the generic
     * HOLD/PUSH profile already covers any catalog zone, so there is no separate
     * mechanism to add — only this coverage gap to close. */
    @Test
    void holdRealizesMapControlPositioningInANonSiteZone() {
        var f = new Fixture(retakeMap(false));
        ZoneId tSpawn = new ZoneId("T_SPAWN");
        f.add(1, Side.T, 12, 0); // isolated filler keeps the T side alive
        var ct = f.add(2, Side.CT, 9, 7); // starts on A_SITE, far from T_SPAWN
        f.start(17, 5, 5, 400, weights(Map.of("Hold", "distanceConfidence")));
        f.tactical.applyGameplanZoneCall(ct.id(), tSpawn);
        f.ticks(90);

        assertEquals(tSpawn, f.map.cellAt(f.cellOf(ct).x(), f.cellOf(ct).y()).zoneId(),
                "walked all the way to the received non-site zone");
        assertFalse(ct.mover().isMoving());
        assertEquals(new Hold(tSpawn), f.tactical.currentActionFor(ct.id()));

        var review = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        assertTrue(review.key().startsWith("HOLD|T_SPAWN|"), review.key());
        assertEquals(f.cellOf(ct), review.selected().orElseThrow(), "completion is the selected cell");

        var candidates = f.tactical.spatialCandidatesFor(ct.id());
        assertFalse(candidates.isEmpty());
        assertTrue(candidates.size() > 1, "a real multi-cell zone scores more than one candidate, not a stub");
        assertEquals("selected", candidates.stream().filter(c -> c.position().equals(f.cellOf(ct))).findFirst()
                .orElseThrow().label());
        // Real scoring, not a degenerate all-zero fallback: at least one term is nonzero.
        assertTrue(candidates.get(0).terms().stream().anyMatch(t -> t.value() != 0.0));
    }

    /** Equal inputs across ordinary reviews keep the commitment (switch margin), instead of
     *  re-deciding or oscillating every 30 ticks. */
    @Test
    void unchangedStateKeepsTheCommitmentAcrossOrdinaryReviews() {
        var f = new Fixture(retakeMap(false));
        f.add(1, Side.T, 12, 0);
        var ct = f.add(2, Side.CT, 9, 7);
        f.start(42, 5, 5, 400, weights(Map.of("Hold", "distanceConfidence")));
        f.ticks(31);
        GridPosition settled = f.cellOf(ct);
        for (int review = 0; review < 4; review++) {
            f.ticks(30);
            assertEquals(settled, f.cellOf(ct));
            String decision = f.tactical.spatialReviewFor(ct.id()).orElseThrow().decision();
            assertTrue(decision.startsWith("kept:"), () -> "expected a kept commitment, was " + decision);
        }
    }

    /** The binding retake contract: a CT starting in a retake Hold, whose ordinary
     *  Gaussian scoring always prefers Hold over Defuse, still completes a feasible defuse
     *  — via the deterministic deadline override at an existing review — and Hold first
     *  realizes as spatial retake positioning rather than silently defusing. */
    @Test
    void retakeHoldCompletesAFeasibleDefuseBeforeTheDeadline() {
        var f = new Fixture(retakeMap(false));
        var planter = f.add(1, Side.T, 6, 5);
        var ct = f.add(2, Side.CT, 9, 7);
        f.add(3, Side.T, 12, 0); // isolated filler keeps the T side alive
        f.start(7, 3, 20, 400, weights(Map.of("Hold", "healthConfidence")));
        f.plantAndRemovePlanter(planter, 3);

        f.ticks(1);
        assertInstanceOf(Hold.class, f.tactical.currentActionFor(ct.id()), "starts in a retake Hold");
        assertTrue(f.tactical.spatialReviewFor(ct.id()).orElseThrow().key().startsWith("RETAKE|A_SITE|"));

        int fuseAtOverride = -1;
        while (!f.round.isOver()) {
            f.ticks(1);
            if (fuseAtOverride < 0 && f.tactical.currentActionFor(ct.id()) instanceof Defuse
                    && f.round.bomb().state() instanceof Planted planted) {
                fuseAtOverride = planted.fuseTicksRemaining();
                assertTrue(f.tactical.objectiveOverrideFor(ct.id()).startsWith("urgent-defuse over Hold"),
                        f.tactical.objectiveOverrideFor(ct.id()));
            }
        }
        assertEquals(RoundEndReason.BOMB_DEFUSED, f.round.outcome().reason());
        assertTrue(fuseAtOverride > 20, "the override leaves a feasible margin, was " + fuseAtOverride);
        assertTrue(fuseAtOverride <= 20 + 10 + 1 + TacticalAi.COMMIT_TICKS + TacticalAi.DEFUSE_SAFETY_MARGIN_TICKS,
                "the override waits for the last safe review window, was " + fuseAtOverride);
    }

    /** A received zone goal elsewhere (a gameplan call to B with its forbid/prefer rules)
     *  cannot veto the urgent transition: the CT still completes the feasible defuse. */
    @Test
    void aReceivedGoalElsewhereCannotVetoTheUrgentDefuse() {
        var f = new Fixture(retakeMap(false));
        var planter = f.add(1, Side.T, 6, 5);
        var ct = f.add(2, Side.CT, 9, 7);
        f.add(3, Side.T, 12, 0);
        f.start(7, 3, 20, 400, weights(Map.of("Hold", "healthConfidence")));
        f.tactical.applyGameplanZoneCall(ct.id(), B_SITE);
        f.plantAndRemovePlanter(planter, 3);
        f.ticks(1);
        assertEquals(new Hold(B_SITE), f.tactical.currentActionFor(ct.id()), "follows the received call at first");
        boolean overridden = false;
        while (!f.round.isOver()) {
            f.ticks(1);
            overridden |= f.tactical.objectiveOverrideFor(ct.id()).startsWith("urgent-defuse");
        }
        assertTrue(overridden);
        assertEquals(RoundEndReason.BOMB_DEFUSED, f.round.outcome().reason());
    }

    /** Strict form of the no-veto rule: a role/call rule that removes the Defuse candidate
     *  itself (a ForbidRule on Defuse; a NEUTRAL disposition makes its disobey chance
     *  exactly zero, so Defuse never survives filtering) still cannot veto the urgent
     *  transition, because the override reads the pre-rule legal list. Combined with a
     *  received call elsewhere, the CT still completes the feasible defuse. */
    @Test
    void aRuleThatFiltersOutDefuseCannotVetoTheUrgentDefuse() {
        var f = new Fixture(retakeMap(false));
        var planter = f.add(1, Side.T, 6, 5);
        var ct = f.add(2, Side.CT, 9, 7);
        f.add(3, Side.T, 12, 0);
        var noDefuse = new Role("NoDefuse", List.of(new ForbidRule("Defuse",
                Disposition.DispositionAxis.AGGRESSION, false)));
        f.start(7, 3, 20, 400, weights(Map.of("Hold", "healthConfidence")),
                Map.of(ct.id(), new RoleAssignment(noDefuse, java.util.Optional.empty())));
        f.tactical.applyGameplanZoneCall(ct.id(), B_SITE);
        f.plantAndRemovePlanter(planter, 3);
        f.ticks(1);
        assertEquals(new Hold(B_SITE), f.tactical.currentActionFor(ct.id()), "follows the received call at first");
        boolean overridden = false;
        while (!f.round.isOver()) {
            f.ticks(1);
            overridden |= f.tactical.objectiveOverrideFor(ct.id()).startsWith("urgent-defuse");
        }
        assertTrue(overridden, "the deadline override must fire even though the rule removed Defuse");
        assertEquals(RoundEndReason.BOMB_DEFUSED, f.round.outcome().reason());
    }

    /** An impossible deadline is reported in diagnostics, not forced. */
    @Test
    void anImpossibleDefuseDeadlineIsReportedNotForced() {
        var f = new Fixture(retakeMap(false));
        var planter = f.add(1, Side.T, 6, 5);
        var ct = f.add(2, Side.CT, 9, 7);
        f.add(3, Side.T, 12, 0);
        f.start(7, 3, 200, 150, weights(Map.of("Hold", "healthConfidence")));
        f.plantAndRemovePlanter(planter, 3);
        f.ticks(1);
        assertInstanceOf(Hold.class, f.tactical.currentActionFor(ct.id()));
        assertTrue(f.tactical.objectiveOverrideFor(ct.id()).startsWith("defuse-deadline-infeasible"),
                f.tactical.objectiveOverrideFor(ct.id()));
        assertEquals(f.tactical.objectiveOverrideFor(ct.id()),
                f.tactical.spatialReviewFor(ct.id()).orElseThrow().objectiveOverride(), "traced in diagnostics");
    }

    /** The override is not a score term and consumes no randomness: an urgent and a
     *  non-urgent fuse produce different actions from the same review with identical
     *  remaining RNG state. */
    @Test
    void theDeadlineOverrideDrawsNoRandomness() {
        List<Object> actions = new ArrayList<>();
        List<Double> nextDraws = new ArrayList<>();
        for (int fuse : new int[]{400, 40}) {
            var f = new Fixture(retakeMap(false));
            var planter = f.add(1, Side.T, 6, 5);
            var ct = f.add(2, Side.CT, 9, 7);
            f.add(3, Side.T, 12, 0);
            f.start(11, 3, 20, fuse, weights(Map.of("Hold", "healthConfidence")));
            f.plantAndRemovePlanter(planter, 3);
            f.ticks(1);
            actions.add(f.tactical.currentActionFor(ct.id()).getClass());
            nextDraws.add(f.engine.state().rng().nextDouble());
        }
        assertEquals(List.of(Hold.class, Defuse.class), actions);
        assertEquals(nextDraws.get(0), nextDraws.get(1), "no extra or missing Gaussian draw");
    }

    /** The uncontested-defuse rule (Map3-BO1 seed 210102 regression): with the bomb
     *  planted, plenty of fuse left and no enemy alive (a public count), a CT whose
     *  ordinary scoring prefers its retake Hold still starts the defuse at its very next
     *  review instead of holding until the deadline window. The planter is the only T,
     *  removed right after planting, so the T side is empty from the first AI tick. */
    @Test
    void anUncontestedCtDefusesAtOnceInsteadOfHoldingUntilTheDeadline() {
        var f = new Fixture(retakeMap(false));
        var planter = f.add(1, Side.T, 6, 5);
        var ct = f.add(2, Side.CT, 9, 7);
        f.start(7, 3, 20, 400, weights(Map.of("Hold", "healthConfidence")));
        f.plantAndRemovePlanter(planter, 3);
        assertTrue(f.round.livingPlayers(Side.T).isEmpty(), "no enemy left to contest the defuse");

        f.ticks(1);
        assertInstanceOf(Defuse.class, f.tactical.currentActionFor(ct.id()), "no reason left to hold");
        assertTrue(f.tactical.objectiveOverrideFor(ct.id()).startsWith("uncontested-defuse over Hold"),
                f.tactical.objectiveOverrideFor(ct.id()));
        int ticks = 1;
        while (!f.round.isOver()) {
            f.ticks(1);
            ticks++;
        }
        assertEquals(RoundEndReason.BOMB_DEFUSED, f.round.outcome().reason());
        // Walk to the bomb (a few cells), the 20-tick defuse, and a start tick: nowhere
        // near the 400-tick fuse or its deadline window.
        assertTrue(ticks <= 45, "defused within the post-plant reaction window, took " + ticks);
    }

    /** The uncontested rule only fires while Defuse is a legal candidate: once a teammate
     *  is defusing, a second CT has no Defuse candidate and keeps its ordinary action. */
    @Test
    void anUncontestedCtDoesNotContestATeammatesDefuse() {
        var f = new Fixture(retakeMap(false));
        var planter = f.add(1, Side.T, 6, 5);
        var defuser = f.add(2, Side.CT, 6, 5);
        var other = f.add(3, Side.CT, 9, 3);
        f.start(7, 3, 200, 400, weights(Map.of("Hold", "healthConfidence")));
        f.plantAndRemovePlanter(planter, 3);
        f.round.startDefuse(defuser.id());
        assertInstanceOf(Defusing.class, f.round.bomb().state());

        f.ticks(1);
        assertInstanceOf(Hold.class, f.tactical.currentActionFor(other.id()));
        assertEquals("", f.tactical.objectiveOverrideFor(other.id()));
    }

    /** The uncontested rule shares the deadline rule's feasibility gate and draws no
     *  randomness: with no enemy alive, a feasible fuse forces Defuse while an infeasible
     *  one is traced and not forced, from the same review with identical RNG state. */
    @Test
    void theUncontestedDefuseIsGatedByFeasibilityAndDrawsNoRandomness() {
        List<Object> actions = new ArrayList<>();
        List<String> overrides = new ArrayList<>();
        List<Double> nextDraws = new ArrayList<>();
        for (int fuse : new int[]{400, 150}) {
            var f = new Fixture(retakeMap(false));
            var planter = f.add(1, Side.T, 6, 5);
            var ct = f.add(2, Side.CT, 9, 7);
            f.start(11, 3, 200, fuse, weights(Map.of("Hold", "healthConfidence")));
            f.plantAndRemovePlanter(planter, 3);
            f.ticks(1);
            actions.add(f.tactical.currentActionFor(ct.id()).getClass());
            overrides.add(f.tactical.objectiveOverrideFor(ct.id()));
            nextDraws.add(f.engine.state().rng().nextDouble());
        }
        assertEquals(List.of(Defuse.class, Hold.class), actions);
        assertTrue(overrides.get(0).startsWith("uncontested-defuse over Hold"), overrides.get(0));
        assertTrue(overrides.get(1).startsWith("defuse-deadline-infeasible"), overrides.get(1));
        assertEquals(nextDraws.get(0), nextDraws.get(1), "no extra or missing Gaussian draw");
    }

    /** Scoring more or fewer spatial candidates never multiplies action noise: a site
     *  with 25 cells and one with 15 cells give the same RNG state after the review. */
    @Test
    void spatialCandidateCountDoesNotChangeActionNoiseConsumption() {
        List<Integer> scoredCounts = new ArrayList<>();
        List<Double> nextDraws = new ArrayList<>();
        for (boolean narrow : new boolean[]{false, true}) {
            var f = new Fixture(retakeMap(narrow));
            f.add(1, Side.T, 12, 0);
            var ct = f.add(2, Side.CT, 9, 7);
            f.start(99, 5, 5, 400, weights(Map.of("Hold", "distanceConfidence")));
            f.ticks(1);
            scoredCounts.add(f.tactical.spatialReviewFor(ct.id()).orElseThrow().candidateCount());
            nextDraws.add(f.engine.state().rng().nextDouble());
        }
        assertNotEquals(scoredCounts.get(0), scoredCounts.get(1), "the fixtures really differ in candidate count");
        assertEquals(nextDraws.get(0), nextDraws.get(1));
    }

    /** Post-plant bomb defense is plant-cell-aware: Ts at the bomb site take positions
     *  that see the planted cell from a distance instead of stacking on it. */
    @Test
    void tBombDefenseWatchesThePlantedCellFromUsefulRange() {
        var f = new Fixture(retakeMap(false));
        var planter = f.add(1, Side.T, 6, 5);
        var second = f.add(3, Side.T, 2, 5);
        f.add(2, Side.CT, 12, 0); // isolated filler keeps the round alive
        f.start(5, 3, 20, 400, weights(Map.of("Push", "distanceConfidence")));
        f.round.startPlant(planter.id());
        for (int i = 0; i < 3; i++) f.round.advanceOneTick();
        var bomb = ((Planted) f.round.bomb().state()).position();
        f.ticks(40);
        var blockers = List.<SightBlocker>of(new StaticSightBlocker(f.map));
        for (Player t : List.of(planter, second)) {
            assertInstanceOf(ZoneObjective.class, f.tactical.currentActionFor(t.id()));
            assertTrue(f.tactical.spatialReviewFor(t.id()).orElseThrow().key().startsWith("BOMB_DEFENSE|A_SITE|"));
            GridPosition at = f.cellOf(t);
            assertTrue(LineOfSight.isVisible(at, bomb, blockers), () -> t.id() + " must see the bomb from " + at);
            assertTrue(SpatialEvaluator.octile(at, bomb) >= 2, () -> t.id() + " must not sit on the bomb: " + at);
        }
        assertNotEquals(f.cellOf(planter), f.cellOf(second));
    }

    /** A real active map: the per-player per-tick four-A* aggregate budget holds for a
     *  whole round, reviews stay within discovery bounds, and the round is deterministic. */
    @Test
    void aRealMapRoundRespectsTheRouteBudgetAndDiscoveryBoundsDeterministically() throws Exception {
        String firstHash = null;
        for (int repeat = 0; repeat < 2; repeat++) {
            Path data = Path.of(System.getProperty("cssim.dataDir"));
            GridMap map = GridMapLoader.load(data.resolve("maps/Map1.json"));
            AiWeights aiWeights = AiWeightsLoader.load(data.resolve("ai_weights.json"));
            List<RoundSetup.PlayerSetup> setups = new ArrayList<>();
            var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
            var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
            for (int slot = 0; slot < 5; slot++) {
                setups.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 1), Side.T, map.cellCenter(tSpawns.get(slot)),
                        Attributes.AVERAGE, Disposition.NEUTRAL));
                setups.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 6), Side.CT, map.cellCenter(ctSpawns.get(slot)),
                        Attributes.AVERAGE, Disposition.NEUTRAL));
            }
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
            var assembly = StandardRound.assemble(new RoundSetup(map, weapon, setups, Map.of(), aiWeights), 2101L);
            var simulator = new RoundSimulator(assembly.engine(), assembly.round(), assembly.map(),
                    List.of(new StaticSightBlocker(map)), assembly.weapon(), assembly.look());
            assembly.look().attachSimulator(simulator);
            assembly.tactical().attachSimulator(simulator);
            int reviews = 0;
            int plans = 0;
            for (int tick = 0; tick < 3000 && !assembly.round().isOver(); tick++) {
                simulator.advanceOneTick();
                int reviewTick = assembly.engine().state().tickIndex() - 1;
                for (Player p : assembly.round().players()) {
                    var review = assembly.tactical().spatialReviewFor(p.id());
                    if (review.isPresent() && review.get().tick() == reviewTick) {
                        reviews++;
                        assertTrue(review.get().routeQueries() <= RouteBudget.MAX_ROUTE_QUERIES);
                        assertEquals(0, review.get().refusedRouteQueries(), "the shared budget never had to refuse");
                        assertTrue(review.get().inspectedEntries() <= 128);
                        assertTrue(review.get().candidateCount() <= 32);
                    }
                    // Roadmap §2.1-D: every route plan spends at most its direct + risk-aware
                    // pair from the same budget and is never refused.
                    var plan = assembly.tactical().routePlanFor(p.id());
                    if (plan.isPresent() && plan.get().tick() == reviewTick) {
                        plans++;
                        assertTrue(plan.get().queries() <= 2, plan.get().toString());
                        assertNotEquals("budget-refused", plan.get().status(), plan.get().toString());
                    }
                }
            }
            assertTrue(reviews > 10, "real spatial reviews happened: " + reviews);
            assertTrue(plans > 10, "real route plans happened: " + plans);
            assertTrue(assembly.tactical().maxRouteQueriesObserved() <= RouteBudget.MAX_ROUTE_QUERIES);
            assertTrue(assembly.tactical().maxRouteQueriesObserved() >= 1);
            String hash = assembly.engine().state().eventStream().contentHash();
            if (firstHash != null) assertEquals(firstHash, hash, "same seed, same round");
            firstHash = hash;
        }
    }

    /** Keeping one Reposition candidate: present exactly when another reachable zone cell
     *  exists, and its target is a real change of position. */
    @Test
    void repositionStaysOneCandidateWithARealAlternativeCell() {
        var f = new Fixture(retakeMap(false));
        f.add(1, Side.T, 12, 0);
        var ct = f.add(2, Side.CT, 5, 3); // site corner: cells at least 3 away exist
        f.start(3, 5, 5, 400, weights(Map.of("Hold", "distanceConfidence")));
        var candidates = f.tactical.candidatesForTesting(ct);
        var repositions = candidates.stream().filter(Reposition.class::isInstance).map(Reposition.class::cast).toList();
        assertEquals(1, repositions.size());
        assertTrue(SpatialEvaluator.octile(f.cellOf(ct), repositions.get(0).cell()) >= TacticalAi.REPOSITION_MIN_CELLS);
        assertEquals(A_SITE, f.map.cellAt(repositions.get(0).cell().x(), repositions.get(0).cell().y()).zoneId());
    }

    /** Diagnostics are cached with the decision: repeated reads return the same immutable
     *  data, and a run that reads them every tick ends with exactly the event stream and
     *  RNG state of a run that never reads them. */
    @Test
    void readingSpatialDiagnosticsNeverRescoresOrDraws() {
        List<String> hashes = new ArrayList<>();
        List<Double> nextDraws = new ArrayList<>();
        for (boolean observe : new boolean[]{false, true}) {
            var f = new Fixture(retakeMap(false));
            f.add(1, Side.T, 1, 5);
            var ct = f.add(2, Side.CT, 9, 7);
            f.add(3, Side.CT, 9, 5);
            f.start(42, 5, 5, 400, weights(Map.of("Hold", "distanceConfidence", "Push", "distanceConfidence")));
            for (int tick = 0; tick < 120 && !f.round.isOver(); tick++) {
                f.ticks(1);
                if (observe) {
                    var candidates = f.tactical.spatialCandidatesFor(ct.id());
                    var review = f.tactical.spatialReviewFor(ct.id());
                    assertSame(candidates, f.tactical.spatialCandidatesFor(ct.id()));
                    assertEquals(review, f.tactical.spatialReviewFor(ct.id()));
                    assertThrows(UnsupportedOperationException.class, () -> candidates.clear());
                }
            }
            hashes.add(f.engine.state().eventStream().contentHash());
            nextDraws.add(f.engine.state().rng().nextDouble());
        }
        assertEquals(hashes.get(0), hashes.get(1));
        assertEquals(nextDraws.get(0), nextDraws.get(1));
    }
}
