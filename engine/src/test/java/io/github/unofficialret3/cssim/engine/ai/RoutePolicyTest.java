package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialObjectives;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-D route policy: time plus nonnegative permitted-information risk, direct
 * versus risk-aware corridors inside the shared four-query budget, objective-deadline
 * fallback, route commitment, information invariance and diagnostics.
 */
class RoutePolicyTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");
    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");
    private static final ZoneId CT_SPAWN = new ZoneId("CT_SPAWN");
    private static final ZoneId POCKET = new ZoneId("POCKET");
    private static final SpatialEvaluator.ThreatRef T_SPAWN_THREAT =
            new SpatialEvaluator.ThreatRef(T_SPAWN, -1, "static:enemy-spawn");
    private static final GridPosition CT_START = new GridPosition(21, 4);
    private static final GridPosition A_TARGET = new GridPosition(5, 4);

    /**
     * Two corridors from CT spawn (east) to A site (west), the threat (T spawn) at the far
     * west. The short northern lane (row 1) is one straight sightline pointing at T spawn;
     * the longer southern weave (rows 3–5) alternates wall stubs so no sightline is long.
     * {@code exposedLane=false} walls the lane off, leaving a single corridor. Sealed
     * one/two-cell pockets hold hidden players: an isolated filler cell (23,0) and pockets
     * P/Q/B on row 7 that nothing can see into or out of. Column 7 beside the site is a
     * small MID zone so the site has a bordering zone to peek into.
     */
    static GridMap corridorMap(boolean exposedLane) {
        String lane = exposedLane ? "#.....................##" : "#..#####################";
        String laneLinks = exposedLane ? "#..#.###############.###" : "#..#####################";
        return GridMapLoader.load("""
            {"mapId":"route_corridors","cellSize":32,"width":24,"height":9,
            "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
            "cells":["#######################.",
                     "%s",
                     "%s",
                     "#..#....#...#...#......#",
                     "#.......#.#.#.#.#.#....#",
                     "#..#......#...#...#....#",
                     "########################",
                     "#..####..######..#######",
                     "########################"],
            "zoneLegend":{"T":"T_SPAWN","A":"A_SITE","B":"B_SITE","C":"CT_SPAWN","O":"OFF_MAP","P":"POCKET","Q":"POCKET_Q","M":"MID","#":null,".":null},
            "zones":["#######################O",
                     "#TT....................#",
                     "#TT#.###############.###",
                     "#TT#AAAM#...#...#...CCC#",
                     "#TT.AAAM#.#.#.#.#.#.CCC#",
                     "#TT#AAAM..#...#...#.CCC#",
                     "########################",
                     "#PP####QQ######BB#######",
                     "########################"]}
            """.formatted(lane, laneLinks));
    }

    private record Setup(GridMap map, SpatialAtlas atlas, RoutePolicy policy) {
    }

    private static Setup setup(GridMap map) {
        SpatialAtlas atlas = SpatialAtlasComputer.compute(map);
        SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);
        return new Setup(map, atlas, new RoutePolicy(map, new SpatialEvaluator(map, atlas, objectives)));
    }

    /** One cell per tick: 320 units/s at 100 ms ticks over 32-unit cells. */
    private static RoutePolicy.Plan plan(Setup s, RouteBudget budget, GridPosition from, GridPosition to,
            SpatialEvaluator.ThreatRef threat, RoutePolicy.Deadline deadline, List<GridPosition> knownDirect) {
        return s.policy().plan(budget, from, s.map().cellCenter(from), 32.0, to, threat, deadline, knownDirect);
    }

    private static RoutePolicy.Plan plan(Setup s, GridPosition from, GridPosition to, RoutePolicy.Deadline deadline) {
        return plan(s, new RouteBudget(), from, to, T_SPAWN_THREAT, deadline, null);
    }

    // ---- Unit level: corridor choice --------------------------------------------------

    /** Longer-safe versus shorter-exposed: the risk-aware weave is four cells longer than
     *  the direct lane but removes most of the exposure, and is selected; the lane is not
     *  used. Two queries (direct + risk-aware) and the declared A* objective is optimal. */
    @Test
    void prefersTheLongerCoveredCorridorOverTheShorterExposedOne() {
        Setup s = setup(corridorMap(true));
        RouteBudget budget = new RouteBudget();
        RoutePolicy.Plan plan = plan(s, budget, CT_START, A_TARGET, T_SPAWN_THREAT, RoutePolicy.Deadline.NONE, null);

        assertEquals(RoutePolicy.Status.ROUTED, plan.status());
        assertEquals(RoutePolicy.Kind.RISK_AWARE, plan.kind(), plan.reason());
        assertEquals("risk-aware:safer", plan.reason());
        assertEquals(2, plan.queries());
        assertEquals(2, budget.used(), "one shared budget, no second counter");
        assertTrue(plan.riskAware().cells() > plan.direct().cells() + 3, "the safe corridor is genuinely longer: "
                + plan.riskAware() + " vs " + plan.direct());
        assertTrue(plan.direct().risk() - plan.riskAware().risk() >= RoutePolicy.MIN_RISK_REDUCTION);
        assertTrue(plan.riskAware().total() <= plan.direct().total() + 1e-9, "A* optimal for time + risk");
        assertTrue(plan.path().stream().noneMatch(c -> c.y() == 1), "never enters the exposed lane: " + plan.path());
        List<GridPosition> direct = Pathfinder.findPath(s.map(), CT_START, A_TARGET).orElseThrow();
        assertTrue(direct.stream().anyMatch(c -> c.y() == 1), "the plain shortest path is the exposed lane");
        assertNotEquals(direct, plan.path(), "the direct corridor was really replaced");
        assertEquals(Optional.of(new GridPosition(20, 3)), plan.nextCorner(), "next-corner preview of the weave");
        assertTrue(plan.deadlineMet());
    }

    /** Single corridor: with the lane walled off, the risk-aware search can only find the
     *  same corridor, so the direct route is kept (no forced detour for variety). */
    @Test
    void aSingleCorridorMapKeepsTheDirectRoute() {
        Setup s = setup(corridorMap(false));
        RoutePolicy.Plan plan = plan(s, CT_START, A_TARGET, RoutePolicy.Deadline.NONE);
        assertEquals(RoutePolicy.Kind.DIRECT, plan.kind());
        assertEquals(Pathfinder.findPath(s.map(), CT_START, A_TARGET).orElseThrow(), plan.path());
        assertTrue(plan.reason().startsWith("direct:"), plan.reason());
        assertTrue(plan.queries() <= 2);
    }

    /** Deadline fallback: when the safer corridor's travel would miss the objective
     *  deadline but the direct one fits, the direct route is selected; a generous deadline
     *  keeps the safer one; an impossible deadline still routes directly and says so. */
    @Test
    void aDeadlineTheSaferCorridorWouldMissSelectsTheDirectRoute() {
        Setup s = setup(corridorMap(true));
        RoutePolicy.Plan loose = plan(s, CT_START, A_TARGET, RoutePolicy.Deadline.NONE);
        int safeTicks = loose.riskAware().travelTicks();
        int directTicks = loose.direct().travelTicks();
        assertTrue(directTicks < safeTicks, directTicks + " vs " + safeTicks);

        RoutePolicy.Plan fits = plan(s, CT_START, A_TARGET, new RoutePolicy.Deadline(safeTicks, "test"));
        assertEquals(RoutePolicy.Kind.RISK_AWARE, fits.kind(), fits.reason());

        RoutePolicy.Plan tight = plan(s, CT_START, A_TARGET, new RoutePolicy.Deadline(safeTicks - 1, "test"));
        assertEquals(RoutePolicy.Kind.DIRECT, tight.kind());
        assertEquals("direct:deadline", tight.reason());
        assertTrue(tight.deadlineMet());
        assertTrue(tight.path().stream().anyMatch(c -> c.y() == 1), "direct lane under urgency");

        RoutePolicy.Plan impossible = plan(s, CT_START, A_TARGET, new RoutePolicy.Deadline(directTicks - 1, "test"));
        assertEquals(RoutePolicy.Kind.DIRECT, impossible.kind());
        assertEquals("direct:deadline;deadline-infeasible", impossible.reason());
        assertFalse(impossible.deadlineMet());
    }

    /** Unreachable target: a sealed pocket cell and a wall cell are "no route" after one
     *  real search; an exhausted budget is a distinct refusal that searched nothing. */
    @Test
    void anUnreachableTargetIsNoRouteAndABudgetRefusalIsKeptDistinct() {
        Setup s = setup(corridorMap(true));
        for (GridPosition target : List.of(new GridPosition(1, 7), new GridPosition(0, 0))) {
            RouteBudget budget = new RouteBudget();
            RoutePolicy.Plan plan = plan(s, budget, CT_START, target, T_SPAWN_THREAT, RoutePolicy.Deadline.NONE, null);
            assertEquals(RoutePolicy.Status.NO_ROUTE, plan.status());
            assertEquals("stopped:no-route", plan.reason());
            assertTrue(plan.path().isEmpty());
            assertEquals(1, plan.queries());
            assertFalse(plan.routed());
        }
        RouteBudget exhausted = new RouteBudget();
        while (exhausted.remaining() > 0) exhausted.findPath(s.map(), CT_START, CT_START);
        RoutePolicy.Plan refused = plan(s, exhausted, CT_START, A_TARGET, T_SPAWN_THREAT, RoutePolicy.Deadline.NONE, null);
        assertEquals(RoutePolicy.Status.BUDGET_REFUSED, refused.status());
        assertEquals("stopped:route-budget-refused", refused.reason());
        assertEquals(0, refused.queries());
        assertEquals(1, exhausted.refused());
    }

    /** With a single query left, the direct corridor is used without a risk search. */
    @Test
    void aSingleRemainingQueryYieldsTheDirectRoute() {
        Setup s = setup(corridorMap(true));
        RouteBudget budget = new RouteBudget();
        while (budget.remaining() > 1) budget.findPath(s.map(), CT_START, CT_START);
        RoutePolicy.Plan plan = plan(s, budget, CT_START, A_TARGET, T_SPAWN_THREAT, RoutePolicy.Deadline.NONE, null);
        assertEquals(RoutePolicy.Kind.DIRECT, plan.kind());
        assertEquals("direct:budget", plan.reason());
        assertEquals(0, budget.refused(), "never asks beyond the shared budget");
        assertEquals(RouteBudget.MAX_ROUTE_QUERIES, budget.used());
    }

    /** An already-searched direct path (the destination review's finalist) is reused for
     *  free; without a threat reference there is nothing to trade time against. */
    @Test
    void anAlreadySearchedDirectPathIsReusedAndNoThreatMeansDirect() {
        Setup s = setup(corridorMap(true));
        List<GridPosition> direct = Pathfinder.findPath(s.map(), CT_START, A_TARGET).orElseThrow();
        RouteBudget budget = new RouteBudget();
        RoutePolicy.Plan reused = plan(s, budget, CT_START, A_TARGET, T_SPAWN_THREAT, RoutePolicy.Deadline.NONE, direct);
        assertEquals(1, reused.queries(), "only the risk-aware query was spent");
        assertEquals(RoutePolicy.Kind.RISK_AWARE, reused.kind());

        RouteBudget none = new RouteBudget();
        RoutePolicy.Plan noThreat = plan(s, none, CT_START, A_TARGET, SpatialEvaluator.ThreatRef.none(),
                RoutePolicy.Deadline.NONE, null);
        assertEquals(RoutePolicy.Kind.DIRECT, noThreat.kind());
        assertEquals("direct:no-threat-reference", noThreat.reason());
        assertEquals(1, none.used());
        assertEquals(0.0, noThreat.direct().risk());
    }

    /** Every corridor bound is checked in a fixed order: identical path, detour cap,
     *  minimum risk reduction, then deadline. */
    @Test
    void theCorridorSelectionRuleChecksEveryBoundInFixedOrder() {
        RoutePolicy.Cost direct = new RoutePolicy.Cost(20, 8, 20);
        RoutePolicy.Deadline none = RoutePolicy.Deadline.NONE;
        assertEquals("direct:same-corridor", RoutePolicy.choose(direct, new RoutePolicy.Cost(24, 1, 24), true, none));
        double cap = RoutePolicy.MAX_DETOUR_FACTOR * 20 + RoutePolicy.MAX_DETOUR_SLACK_CELLS;
        assertEquals("direct:detour-cap", RoutePolicy.choose(direct, new RoutePolicy.Cost(cap + 0.01, 0, 40), false, none));
        assertEquals("risk-aware:safer", RoutePolicy.choose(direct, new RoutePolicy.Cost(cap, 0, 34), false, none));
        assertEquals("direct:marginal-risk-reduction",
                RoutePolicy.choose(direct, new RoutePolicy.Cost(21, 8 - RoutePolicy.MIN_RISK_REDUCTION + 0.01, 21), false, none));
        assertEquals("risk-aware:safer",
                RoutePolicy.choose(direct, new RoutePolicy.Cost(21, 8 - RoutePolicy.MIN_RISK_REDUCTION, 21), false, none));
        assertEquals("direct:deadline", RoutePolicy.choose(direct, new RoutePolicy.Cost(24, 1, 24), false,
                new RoutePolicy.Deadline(23, "test")));
        assertEquals("risk-aware:safer", RoutePolicy.choose(direct, new RoutePolicy.Cost(24, 1, 24), false,
                new RoutePolicy.Deadline(24, "test")));
        // Precedence: a same-path result is reported as such even past the cap and deadline.
        assertEquals("direct:same-corridor", RoutePolicy.choose(direct, new RoutePolicy.Cost(99, 0, 99), true,
                new RoutePolicy.Deadline(0, "test")));
    }

    /** Two identical corridors (rows 1 and 3) between (1,2) and (11,2), nothing else. */
    private static GridMap twinCorridorMap() {
        return GridMapLoader.load("""
            {"mapId":"twin_corridors","cellSize":32,"width":13,"height":5,
            "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
            "cells":["#############",
                     "#...........#",
                     "#.#########.#",
                     "#...........#",
                     "#############"],
            "zoneLegend":{"#":null,".":null},
            "zones":["#############",
                     "#...........#",
                     "#.#########.#",
                     "#...........#",
                     "#############"]}
            """);
    }

    /** Own-team smoke is a route cost: with two otherwise identical corridors and no
     *  threat reference (so static exposure is zero everywhere), an own smoke over the
     *  corridor the direct query picked makes that corridor strictly costlier than the
     *  identical clear one, and the clear one is selected; the same smoke over the other
     *  corridor changes nothing. The term is bounded by {@link
     *  RoutePolicy#OWN_SMOKE_COST_PER_CELL} per entered cell. */
    @Test
    void anOwnTeamSmokeMakesACorridorCostlierThanTheIdenticalClearOne() {
        Setup s = setup(twinCorridorMap());
        GridPosition from = new GridPosition(1, 2), to = new GridPosition(11, 2);
        SpatialEvaluator.ThreatRef none = SpatialEvaluator.ThreatRef.none();
        RoutePolicy.Plan clear = plan(s, new RouteBudget(), from, to, none, RoutePolicy.Deadline.NONE, null);
        assertEquals("direct:no-threat-reference", clear.reason());
        int row = clear.path().get(1).y();
        int otherRow = row == 1 ? 3 : 1;
        assertTrue(row == 1 || row == 3, clear.path().toString());
        List<GridPosition> otherCorridor = new ArrayList<>(clear.path().stream()
                .map(c -> c.y() == row ? new GridPosition(c.x(), otherRow) : c).toList());

        HazardKnowledge.KnownSmoke onRoute = ownSmoke(0, new GridPosition(6, row));
        RoutePolicy.OwnSmokeCover cover = new RoutePolicy.OwnSmokeCover(List.of(onRoute));
        Position start = s.map().cellCenter(from);
        RoutePolicy.Cost smoked = s.policy().cost(clear.path(), List.of(cover), start, 32.0);
        RoutePolicy.Cost clean = s.policy().cost(otherCorridor, List.of(cover), start, 32.0);
        assertEquals(clean.cells(), smoked.cells(), 1e-9, "identical lengths");
        assertEquals(3 * RoutePolicy.OWN_SMOKE_COST_PER_CELL, smoked.risk(), 1e-9, "three covered cells entered");
        assertEquals(0.0, clean.risk());
        assertTrue(smoked.total() > clean.total(), "the smoked corridor is strictly costlier");

        RouteBudget budget = new RouteBudget();
        RoutePolicy.Plan avoided = s.policy().plan(budget, from, start, 32.0, to, none, RoutePolicy.Deadline.NONE, null,
                List.of(onRoute));
        assertEquals(RoutePolicy.Kind.RISK_AWARE, avoided.kind(), avoided.reason());
        assertEquals("risk-aware:safer", avoided.reason());
        assertEquals(2, budget.used(), "same shared budget, direct + risk-aware");
        assertEquals(List.of(0), avoided.ownSmokes());
        assertTrue(avoided.path().stream().noneMatch(onRoute::covers), avoided.path().toString());
        assertTrue(avoided.path().stream().anyMatch(c -> c.y() == otherRow));
        assertEquals(avoided.direct().cells(), avoided.riskAware().cells(), 1e-9, "no detour, just the twin");
        assertEquals(smoked.risk(), avoided.direct().risk(), 1e-9);
        assertEquals(0.0, avoided.riskAware().risk());

        HazardKnowledge.KnownSmoke elsewhere = ownSmoke(1, new GridPosition(6, otherRow));
        RoutePolicy.Plan untouched = s.policy().plan(new RouteBudget(), from, start, 32.0, to, none,
                RoutePolicy.Deadline.NONE, null, List.of(elsewhere));
        assertEquals(clear.path(), untouched.path(), "a smoke off the route changes nothing");
        assertEquals("direct:no-threat-reference", untouched.reason());

        for (int y = 0; y < 5; y++)
            for (int x = 0; x < 13; x++) {
                double c = new RoutePolicy.OwnSmokeCover(List.of(onRoute, onRoute)).extraCost(new GridPosition(x, y));
                assertTrue(c == 0 || c == RoutePolicy.OWN_SMOKE_COST_PER_CELL, "bounded, not additive: " + c);
            }
    }

    /** An own-team hazard-knowledge entry of radius 1.5 cells, active for 100 ticks. */
    private static HazardKnowledge.KnownSmoke ownSmoke(int throwId, GridPosition center) {
        return new HazardKnowledge.KnownSmoke(throwId, HazardKnowledge.Source.OWN_TEAM, center, 1.5, 0, 0, 100);
    }

    // ---- Unit level: A* correctness preserved ------------------------------------------

    /** Diagonal corners: risk-aware routes obey the same no-corner-cutting rule. At the
     *  weave's wall stubs the path turns orthogonally ((11,4)→(11,3)→(10,3)) where a
     *  corner-cutting diagonal (11,4)→(10,3) would be shorter and no riskier. Every step
     *  of every sampled plan is a legal 8-neighbor move, on the fixture and on Map1. */
    @Test
    void riskAwareRoutesNeverCutDiagonalCorners() throws Exception {
        Setup fixture = setup(corridorMap(true));
        RoutePolicy.Plan weave = plan(fixture, CT_START, A_TARGET, RoutePolicy.Deadline.NONE);
        int turn = weave.path().indexOf(new GridPosition(11, 4));
        assertTrue(turn > 0, weave.path().toString());
        assertEquals(new GridPosition(11, 3), weave.path().get(turn + 1), "orthogonal around the (10,4) stub");
        assertLegalSteps(fixture.map(), weave.path());

        GridMap map1 = GridMapLoader.load(Path.of(System.getProperty("cssim.dataDir")).resolve("maps/Map1.json"));
        Setup real = setup(map1);
        List<GridPosition> walkable = new ArrayList<>();
        for (int y = 0; y < map1.height(); y++)
            for (int x = 0; x < map1.width(); x++)
                if (map1.cellAt(x, y).walkable()) walkable.add(new GridPosition(x, y));
        int riskAware = 0;
        for (int i = 0; i < 24; i++) {
            GridPosition from = walkable.get((i * 7919) % walkable.size());
            GridPosition to = walkable.get((i * 104729 + 17) % walkable.size());
            RoutePolicy.Plan plan = plan(real, from, to, RoutePolicy.Deadline.NONE);
            if (!plan.routed()) continue;
            assertLegalSteps(map1, plan.path());
            assertTrue(plan.selected().total() <= plan.direct().total() + 1e-9 || plan.kind() == RoutePolicy.Kind.DIRECT);
            if (plan.kind() == RoutePolicy.Kind.RISK_AWARE) riskAware++;
        }
        assertTrue(riskAware > 0, "real-map sample exercised the risk-aware corridor");
    }

    private static void assertLegalSteps(GridMap map, List<GridPosition> path) {
        for (int i = 1; i < path.size(); i++) {
            GridPosition a = path.get(i - 1), b = path.get(i);
            int dx = b.x() - a.x(), dy = b.y() - a.y();
            assertTrue(Math.abs(dx) <= 1 && Math.abs(dy) <= 1 && (dx != 0 || dy != 0), a + "->" + b);
            assertTrue(map.cellAt(b.x(), b.y()).walkable(), "walkable " + b);
            if (dx != 0 && dy != 0) {
                assertTrue(map.cellAt(a.x() + dx, a.y()).walkable() && map.cellAt(a.x(), a.y() + dy).walkable(),
                        "diagonal " + a + "->" + b + " cuts a corner");
            }
        }
    }

    /** Admissibility precondition on real content: every risk term on every active map,
     *  for both spawn threats and a point threat, is finite, nonnegative and bounded. */
    @Test
    void riskTermsAreFiniteNonnegativeAndBoundedOnEveryActiveMap() throws Exception {
        Path data = Path.of(System.getProperty("cssim.dataDir"));
        for (int m = 1; m <= 7; m++) {
            GridMap map = GridMapLoader.load(data.resolve("maps/Map" + m + ".json"));
            Setup s = setup(map);
            GridPosition someCell = map.walkableCellsInZone(new ZoneId("CT_SPAWN")).get(0);
            for (SpatialEvaluator.ThreatRef threat : List.of(T_SPAWN_THREAT,
                    new SpatialEvaluator.ThreatRef(CT_SPAWN, -1, "static:enemy-spawn"),
                    new SpatialEvaluator.ThreatRef(null, s.atlas().cellId(someCell), "point"))) {
                RoutePolicy.RiskField field = s.policy().riskField(threat);
                double max = 0;
                for (int y = 0; y < map.height(); y++) {
                    for (int x = 0; x < map.width(); x++) {
                        double cost = field.extraCost(new GridPosition(x, y));
                        assertTrue(Double.isFinite(cost) && cost >= 0 && cost <= RoutePolicy.RISK_COST_PER_CELL,
                                "Map" + m + " " + threat.label() + " (" + x + "," + y + ")=" + cost);
                        max = Math.max(max, cost);
                    }
                }
                assertTrue(max > 0, "Map" + m + " " + threat.label() + " has some exposure");
            }
        }
    }

    // ---- Integration: TacticalAi movement through the policy ---------------------------

    private static AiWeights weights(Map<String, String> favored) {
        Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
        for (String action : ConsiderationRegistry.actionNames()) {
            Map<String, Double> per = new LinkedHashMap<>();
            for (Consideration c : ConsiderationRegistry.considerationsFor(action)) {
                per.put(c.name(), c.name().equals(favored.get(action)) ? 1.0 : 0.0);
            }
            weights.put(action, per);
        }
        return new AiWeights("test-route", weights);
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
            return add(id, side, x, y, 320);
        }

        Player add(int id, Side side, int x, int y, double speed) {
            Player p = new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, y)), speed), STEADY);
            players.add(p);
            return p;
        }

        void start(long seed, int defuseTicks, int fuseTicks, AiWeights weights) {
            start(seed, defuseTicks, fuseTicks, weights, Map.of());
        }

        void start(long seed, int defuseTicks, int fuseTicks, AiWeights weights, Map<PlayerId, RoleAssignment> roles) {
            start(seed, defuseTicks, fuseTicks, weights, roles, false);
        }

        /** @param withFacing wrap the tactical driver in the production {@link KnowledgeBasedFacing}
         *                   decorator, so facing's observed hazard knowledge exists too */
        void start(long seed, int defuseTicks, int fuseTicks, AiWeights weights, Map<PlayerId, RoleAssignment> roles,
                boolean withFacing) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 0.01, 1, 1, 1, 600);
            engine = new Engine(new MatchSetup(map.mapId()), seed);
            tactical = new TacticalAi(map, players, A_SITE, B_SITE, weights, engine.state().rng(), roles);
            round = new RoundState(new RoundRules(1000, 3, defuseTicks, fuseTicks, List.of(A_SITE, B_SITE)), map,
                    players, players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            KnowledgeBasedFacing look = withFacing ? new KnowledgeBasedFacing(tactical, map, players) : null;
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon,
                    withFacing ? look : tactical);
            if (withFacing) look.attachSimulator(sim);
            tactical.attachSimulator(sim);
        }

        void ticks(int count) {
            for (int i = 0; i < count && !round.isOver(); i++) sim.advanceOneTick();
        }

        GridPosition cellOf(Player p) {
            return map.gridPositionOf(p.mover().position());
        }

        void plantAndRemovePlanter(Player planter) {
            round.startPlant(planter.id());
            for (int i = 0; i < 3; i++) round.advanceOneTick();
            assertInstanceOf(Planted.class, round.bomb().state());
            round.reportDeath(planter.id());
        }
    }

    /** Hold (zone realization, the shared destination contract) routes through the policy:
     *  the CT walks the covered weave to its selected A-site cell, never the exposed lane,
     *  and the cached plan records corridor, costs, next corner and reason. */
    @Test
    void holdMovementFollowsTheRiskAwareCorridorAndRecordsItsPlan() {
        var f = new Fixture(corridorMap(true));
        f.add(1, Side.T, 23, 0);
        var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
        f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
        f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
        f.ticks(1);
        var plan = f.tactical.routePlanFor(ct.id()).orElseThrow();
        assertEquals("risk-aware", plan.kind(), plan.reason());
        assertTrue(plan.purpose().startsWith("HOLD|A_SITE|"), plan.purpose());
        assertEquals("review", plan.trigger());
        assertEquals("routed", plan.status());
        assertEquals("static:enemy-spawn", plan.threat());
        assertTrue(plan.direct().orElseThrow().cells() < plan.riskAware().orElseThrow().cells());
        assertTrue(plan.direct().orElseThrow().risk() > plan.riskAware().orElseThrow().risk());
        assertTrue(plan.nextCorner().isPresent());
        assertEquals(1, plan.queries(), "the review's direct finalist was reused; only the risk query is new");
        var review = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        assertEquals(2, review.routeQueries(), "finalist + risk-aware, same shared budget");
        assertEquals(0, review.refusedRouteQueries());
        List<GridPosition> visited = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            f.ticks(1);
            visited.add(f.cellOf(ct));
        }
        assertTrue(visited.stream().noneMatch(c -> c.y() == 1), "stayed out of the exposed lane: " + visited);
        assertEquals(review.selected().orElseThrow(), f.cellOf(ct), "arrived at the selected cell");
        assertEquals(A_SITE, f.map.cellAt(f.cellOf(ct).x(), f.cellOf(ct).y()).zoneId());
    }

    /** Dedicated objective movement (Defuse) respects urgency: with fuse to spare the CT
     *  takes the covered weave; when the weave would push the defuse past the fuse, the
     *  direct lane is chosen. Both defuses complete; the urgent-defuse override still owns
     *  the action transition. */
    @Test
    void defuseApproachUsesTheSaferCorridorOnlyWhenTheFuseAllowsIt() {
        Map<Integer, String> kinds = new LinkedHashMap<>();
        for (int fuse : new int[]{65, 56}) {
            var f = new Fixture(corridorMap(true));
            var planter = f.add(1, Side.T, A_TARGET.x(), A_TARGET.y());
            var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
            f.add(3, Side.T, 23, 0);
            f.start(7, 20, fuse, weights(Map.of("Hold", "healthConfidence")));
            f.plantAndRemovePlanter(planter);
            f.ticks(1);
            assertInstanceOf(Defuse.class, f.tactical.currentActionFor(ct.id()));
            assertTrue(f.tactical.objectiveOverrideFor(ct.id()).startsWith("urgent-defuse"));
            var plan = f.tactical.routePlanFor(ct.id()).orElseThrow();
            assertEquals("defuse", plan.purpose());
            assertEquals("public:planted-bomb", plan.threat());
            assertEquals(Optional.of(fuse - 20 - 1 - TacticalAi.DEFUSE_SAFETY_MARGIN_TICKS), plan.deadlineTicks());
            assertEquals(1, plan.queries(), "the deadline check's direct path was reused");
            kinds.put(fuse, plan.kind() + "/" + plan.reason());
            boolean usedLane = false;
            while (!f.round.isOver()) {
                f.ticks(1);
                usedLane |= f.cellOf(ct).y() == 1;
            }
            assertEquals(RoundEndReason.BOMB_DEFUSED, f.round.outcome().reason(), "fuse " + fuse);
            assertEquals(fuse == 56, usedLane, "fuse " + fuse + " lane use");
        }
        assertEquals(Map.of(65, "risk-aware/risk-aware:safer", 56, "direct/direct:deadline"), kinds);
    }

    /** Commitment: a followed route is retained across an ordinary review — the review
     *  keeps the destination, spends no route query and the cached plan is unchanged. */
    @Test
    void aFollowedRouteIsRetainedAcrossOrdinaryReviewsWithoutNewQueries() {
        var f = new Fixture(corridorMap(true));
        f.add(1, Side.T, 23, 0);
        var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y(), 160); // half a cell per tick
        f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
        f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
        f.ticks(1);
        var first = f.tactical.routePlanFor(ct.id()).orElseThrow();
        List<GridPosition> route = ct.mover().remainingRoute(SpatialSnapshot.MAX_ROUTE_CELLS);
        f.ticks(TacticalAi.COMMIT_TICKS);
        var review = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        assertTrue(review.tick() > first.tick(), "an ordinary review ran");
        assertTrue(review.decision().startsWith("kept:"), review.decision());
        assertFalse(review.decision().contains("route-replan"), review.decision());
        assertEquals(0, review.routeQueries(), "no route re-search at a keeping review");
        assertSame(first, f.tactical.routePlanFor(ct.id()).orElseThrow(), "plan retained");
        assertTrue(ct.mover().isMoving());
        List<GridPosition> remaining = ct.mover().remainingRoute(SpatialSnapshot.MAX_ROUTE_CELLS);
        assertEquals(route.subList(route.size() - remaining.size(), route.size()), remaining,
                "still the same committed corridor");
    }

    /** Route-level invalidation: new permitted evidence (a teammate call placing an enemy
     *  somewhere else) changes the threat reference; a review that keeps the destination
     *  replans the route once, and the next review retains the replanned route. */
    @Test
    void aChangedThreatReferenceReplansTheSameDestinationOnce() {
        var f = new Fixture(corridorMap(true));
        var enemy = f.add(1, Side.T, 23, 0);
        var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y(), 80); // a quarter cell per tick
        f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
        f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
        f.ticks(1);
        var first = f.tactical.routePlanFor(ct.id()).orElseThrow();
        assertEquals("static:enemy-spawn", first.threat());
        f.ticks(10);
        int now = f.sim.currentTick();
        f.sim.beliefStateOf(ct.id()).update(new EnemyBelief(enemy.id(), CT_SPAWN, now, 1.0, InfoSource.COMM));
        f.ticks(TacticalAi.COMMIT_TICKS);
        var review = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        var replanned = f.tactical.routePlanFor(ct.id()).orElseThrow();
        assertEquals("belief:CT_SPAWN", replanned.threat());
        assertTrue(review.decision().startsWith("kept:"), review.decision());
        assertTrue(review.decision().endsWith(";route-replan:threat-changed"), review.decision());
        assertEquals("replan:threat-changed", replanned.trigger());
        assertEquals(review.tick(), replanned.tick());
        f.ticks(TacticalAi.COMMIT_TICKS);
        var next = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        assertTrue(next.tick() > review.tick());
        assertFalse(next.decision().contains("route-replan"), "coalesced: " + next.decision());
        assertSame(replanned, f.tactical.routePlanFor(ct.id()).orElseThrow());
    }

    /** Information invariance (hard requirement): with equal permitted information, a
     *  changed hidden enemy position and changed unseen hazards — an enemy molotov burning
     *  on the very corridor the CT will take and an enemy smoke over the lane, all out of
     *  its sight — produce the identical route plan, path and movement.
     *
     *  <p>Variants 3 and 4 exercise the belief branch of the threat reference: the CT holds
     *  the identical COMM belief (enemy 3 in MID, same tick and confidence) while enemy 3
     *  is actually sealed in pocket Q in one world and pocket P in the other — so a route
     *  that filtered, weighted or located beliefs by the believed enemy's real state would
     *  diverge. (Alive-versus-dead is not a valid hidden pair here: a death is public and
     *  {@code RoundSimulator} clears every belief about the victim, so it changes the
     *  permitted information too.) */
    @Test
    void equalPermittedInformationWithChangedHiddenEnemiesAndUnseenHazardsGivesIdenticalRoutes() {
        List<Object> plans = new ArrayList<>();
        List<List<GridPosition>> trajectories = new ArrayList<>();
        ZoneId mid = new ZoneId("MID");
        for (int variant = 0; variant < 5; variant++) {
            var f = new Fixture(corridorMap(true));
            f.add(1, Side.T, 23, 0);
            boolean inP = variant == 1 || variant == 4;
            var hidden = inP ? f.add(3, Side.T, 1, 7) : f.add(3, Side.T, 7, 7); // pocket P or Q
            var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
            f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
            f.tactical.applyGameplanZoneCall(ct.id(), CT_SPAWN);
            if (variant == 2) {
                f.sim.throwMolotov(hidden.id(), new GridPosition(13, 4)); // on the weave
                f.sim.throwSmoke(hidden.id(), new GridPosition(10, 1));   // over the lane
            }
            List<GridPosition> trajectory = new ArrayList<>();
            f.ticks(40);
            if (variant == 2) {
                int flight = io.github.unofficialret3.cssim.engine.utility.GrenadeFlight.ticksBetween(
                        new GridPosition(7, 7), new GridPosition(13, 4));
                assertTrue(flight < 40 && 40 < flight + io.github.unofficialret3.cssim.engine.utility.MolotovFire.ACTIVE_TICKS,
                        "the unseen fire is physically burning on the corridor when the route is planned");
            }
            EnemyBelief call = new EnemyBelief(hidden.id(), mid, f.sim.currentTick(), 1.0, InfoSource.COMM);
            if (variant >= 3) {
                f.sim.beliefStateOf(ct.id()).update(call);
            }
            f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
            for (int i = 0; i < 6; i++) {
                f.ticks(1);
                trajectory.add(f.cellOf(ct));
            }
            var plan = f.tactical.routePlanFor(ct.id()).orElseThrow();
            if (variant < 3) {
                assertTrue(f.sim.beliefStateOf(ct.id()).allBeliefs().isEmpty(), "nothing hidden was perceived");
                assertEquals("risk-aware", plan.kind(), "routes through the (unseen) burning weave");
            } else {
                assertEquals(List.of(call), f.sim.beliefStateOf(ct.id()).allBeliefs(),
                        "only the identical permitted call, nothing hidden perceived");
                assertEquals("belief:MID", plan.threat(), "the belief branch is exercised");
            }
            plans.add(plan);
            plans.add(ct.mover().remainingRoute(SpatialSnapshot.MAX_ROUTE_CELLS));
            trajectories.add(trajectory);
        }
        assertEquals(plans.subList(0, 2), plans.subList(2, 4), "hidden enemy moved");
        assertEquals(plans.subList(0, 2), plans.subList(4, 6), "unseen fire and smoke");
        assertEquals(plans.subList(6, 8), plans.subList(8, 10), "same belief, hidden believed enemy moved");
        assertEquals(trajectories.get(0), trajectories.get(1));
        assertEquals(trajectories.get(0), trajectories.get(2));
        assertEquals(trajectories.get(3), trajectories.get(4));
    }

    /** Own-team smoke reaches routing through TacticalAi, enemy smoke does not. The same
     *  smoke thrown onto the covered weave from sealed pocket Q changes the CT's route only
     *  when a teammate threw it: an enemy's identical, unseen smoke leaves plan, route and
     *  movement identical to the no-smoke world. Rosters are paired per side of the
     *  pocket player so both comparisons differ in exactly the smoke. */
    @Test
    void ownTeamSmokeChangesTheRouteWhileAnIdenticalEnemySmokeDoesNot() {
        GridPosition smokeAt = new GridPosition(13, 5);
        List<List<Object>> worlds = new ArrayList<>();
        for (int variant = 0; variant < 4; variant++) {
            boolean teammate = variant >= 2, smoke = variant % 2 == 1;
            var f = new Fixture(corridorMap(true));
            f.add(1, Side.T, 23, 0);
            var pocket = f.add(3, teammate ? Side.CT : Side.T, 7, 7);
            var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
            f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
            f.tactical.applyGameplanZoneCall(ct.id(), CT_SPAWN);
            if (smoke) {
                f.sim.throwSmoke(pocket.id(), smokeAt);
            }
            f.ticks(40);
            assertEquals(smoke && teammate ? 1 : 0, f.sim.activeTeamSmokes(Side.CT).size(), "variant " + variant);
            f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
            List<GridPosition> trajectory = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                f.ticks(1);
                trajectory.add(f.cellOf(ct));
            }
            assertTrue(f.sim.beliefStateOf(ct.id()).allBeliefs().isEmpty(), "nothing hidden was perceived");
            assertTrue(f.sim.beliefStateOf(ct.id()).utilityBeliefs().isEmpty(), "no enemy utility observed");
            var plan = f.tactical.routePlanFor(ct.id()).orElseThrow();
            worlds.add(List.of(plan, ct.mover().remainingRoute(SpatialSnapshot.MAX_ROUTE_CELLS), trajectory));
        }
        assertEquals(worlds.get(0), worlds.get(1), "an unseen enemy smoke never affects the route");
        var clear = (SpatialSnapshot.RoutePlan) worlds.get(2).get(0);
        var smoked = (SpatialSnapshot.RoutePlan) worlds.get(3).get(0);
        assertEquals("static:enemy-spawn", clear.threat());
        assertEquals("static:enemy-spawn+own-smoke:0", smoked.threat());
        assertNotEquals(worlds.get(2).get(1), worlds.get(3).get(1), "own smoke re-routes: " + clear + " / " + smoked);
        @SuppressWarnings("unchecked")
        List<GridPosition> smokedRoute = (List<GridPosition>) worlds.get(3).get(1);
        TeamSmoke cloud = new TeamSmoke(0, new PlayerId(3), smokeAt,
                io.github.unofficialret3.cssim.engine.utility.SmokeCloud.RADIUS_CELLS, 1);
        @SuppressWarnings("unchecked")
        List<GridPosition> clearRoute = (List<GridPosition>) worlds.get(2).get(1);
        assertTrue(smokedRoute.stream().filter(cloud::covers).count() < clearRoute.stream().filter(cloud::covers).count(),
                "fewer smoked cells: " + clearRoute + " vs " + smokedRoute);
    }

    /** Hazard-knowledge unification keeps route cost own-team-only. With the production
     *  facing decorator in place, an enemy smoke over the CT's own cell is actually observed
     *  (it is in the CT's shared hazard snapshot as {@code OBSERVED}), yet the route never
     *  prices it; a teammate's identical smoke is priced, from the same snapshot's
     *  {@code OWN_TEAM} entry. */
    @Test
    void routeCostReadsOnlyOwnTeamEntriesOfTheSharedHazardSnapshot() {
        for (boolean teammate : new boolean[]{false, true}) {
            var f = new Fixture(corridorMap(true));
            f.add(1, Side.T, 23, 0);
            var pocket = f.add(3, teammate ? Side.CT : Side.T, 7, 7);
            var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
            f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")), Map.of(), true);
            f.tactical.applyGameplanZoneCall(ct.id(), CT_SPAWN);
            f.sim.throwSmoke(pocket.id(), CT_START);
            f.ticks(40);
            var known = f.sim.hazardKnowledgeOf(ct.id());
            assertEquals(1, known.smokes().size(), "teammate=" + teammate + ": " + known);
            assertEquals(teammate ? HazardKnowledge.Source.OWN_TEAM : HazardKnowledge.Source.OBSERVED,
                    known.smokes().get(0).source(), "facing knows the smoke either way");
            f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
            f.ticks(1);
            var plan = f.tactical.routePlanFor(ct.id()).orElseThrow();
            assertEquals(teammate, plan.threat().contains("+own-smoke:0"),
                    "teammate=" + teammate + ": only own-team knowledge is a route term: " + plan.threat());
        }
    }

    /** The route policy's hazard input is typed as permitted knowledge and structurally
     *  own-team-only: an {@code OBSERVED} (enemy) entry is refused outright. */
    @Test
    void routePolicyRefusesObservedEnemySmokeKnowledge() {
        Setup s = setup(twinCorridorMap());
        var observed = new HazardKnowledge.KnownSmoke(0, HazardKnowledge.Source.OBSERVED, new GridPosition(6, 1), 1.5,
                0, 0, 30);
        assertThrows(IllegalArgumentException.class, () -> new RoutePolicy.OwnSmokeCover(List.of(observed)));
        GridPosition from = new GridPosition(1, 2), to = new GridPosition(11, 2);
        assertThrows(IllegalArgumentException.class, () -> s.policy().plan(new RouteBudget(), from,
                s.map().cellCenter(from), 32.0, to, SpatialEvaluator.ThreatRef.none(), RoutePolicy.Deadline.NONE, null,
                List.of(observed)));
    }

    /** The route policy draws no randomness: an exposed-lane map (risk-aware route) and a
     *  single-corridor map (direct route) leave the match RNG in the identical state. */
    @Test
    void routePolicyDrawsNoRandomness() {
        List<String> kinds = new ArrayList<>();
        List<Double> nextDraws = new ArrayList<>();
        for (boolean lane : new boolean[]{true, false}) {
            var f = new Fixture(corridorMap(lane));
            f.add(1, Side.T, 23, 0);
            var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
            f.start(99, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
            f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
            f.ticks(1);
            kinds.add(f.tactical.routePlanFor(ct.id()).orElseThrow().kind());
            nextDraws.add(f.engine.state().rng().nextDouble());
        }
        assertEquals(List.of("risk-aware", "direct"), kinds);
        assertEquals(nextDraws.get(0), nextDraws.get(1));
    }

    /** Task 3 review finding: a destination review that finds no legal routed destination
     *  (a zone sealed off from the player) stops once and retries only at the next
     *  ordinary review — identical invalidations are coalesced, not re-reviewed per tick. */
    @Test
    void aStuckReviewIsCoalescedUntilTheNextOrdinaryReview() {
        var f = new Fixture(corridorMap(true));
        f.add(1, Side.T, 23, 0);
        var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
        f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
        f.tactical.applyGameplanZoneCall(ct.id(), POCKET);
        f.ticks(1);
        var stopped = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        assertEquals("stopped:no-legal-destination", stopped.decision());
        assertTrue(stopped.key().startsWith("HOLD|POCKET|"));
        for (int i = 1; i < TacticalAi.COMMIT_TICKS; i++) {
            f.ticks(1);
            assertEquals(stopped.tick(), f.tactical.spatialReviewFor(ct.id()).orElseThrow().tick(),
                    "no re-review " + i + " ticks later");
        }
        f.ticks(1);
        var retried = f.tactical.spatialReviewFor(ct.id()).orElseThrow();
        assertEquals(stopped.tick() + TacticalAi.COMMIT_TICKS, retried.tick(), "retried at the next ordinary review");
        assertEquals("stopped:no-legal-destination", retried.decision());
        assertFalse(ct.mover().isMoving());
    }

    /** Task 3 review finding: the urgent-defuse deadline check never reports a refused
     *  (budget-exhausted) route query as "no route": it falls back to atlas reachability
     *  and a travel lower bound and marks the check urgent, so a refusal can only ever pull
     *  the override earlier. The normal path (first query of the tick) searches for real. */
    @Test
    void aRefusedDeadlineQueryIsNeverReportedAsInfeasible() {
        var f = new Fixture(corridorMap(true));
        var planter = f.add(1, Side.T, A_TARGET.x(), A_TARGET.y());
        var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
        f.add(3, Side.T, 23, 0);
        f.start(7, 20, 400, weights(Map.of("Hold", "healthConfidence")));
        f.plantAndRemovePlanter(planter);
        String trace = f.tactical.defuseDeadlineWithExhaustedBudgetForTesting(ct, f.round, 500);
        assertTrue(trace.startsWith("feasible=true urgent=true route-budget-refused"), trace);
        f.ticks(1);
        assertEquals("", f.tactical.objectiveOverrideFor(ct.id()), "a real search: feasible, not yet urgent");
        assertInstanceOf(Hold.class, f.tactical.currentActionFor(ct.id()));
    }

    /** Audit (roadmap §2.1-D "audit every tactical movement call"): each dedicated
     *  movement entry point — plant, pickup, reposition, both peek legs, zone realization
     *  and defuse (above) — produces a route-policy plan, i.e. goes through planRoute. */
    @Test
    void everyMovementEntryPointPlansThroughTheRoutePolicy() {
        java.util.LinkedHashSet<String> purposes = new java.util.LinkedHashSet<>();
        // Plant: a lone carrier walks to the nearest site under the round-clock deadline.
        var plant = new Fixture(corridorMap(true));
        var carrier = plant.add(1, Side.T, 9, 4);
        plant.add(2, Side.CT, 23, 0);
        plant.start(3, 20, 400, weights(Map.of("Plant", "threatAbsence")));
        collect(plant, carrier, 40, purposes);
        // Pickup: the carrier dies, the nearest living T fetches the dropped bomb.
        var pickup = new Fixture(corridorMap(true));
        var dead = pickup.add(1, Side.T, 7, 4);
        var fetcher = pickup.add(3, Side.T, CT_START.x(), CT_START.y());
        pickup.add(2, Side.CT, 23, 0);
        pickup.start(3, 20, 400, weights(Map.of("PickupBomb", "distanceConfidence")));
        pickup.round.reportDeath(dead.id());
        collect(pickup, fetcher, 40, purposes);
        // Reposition: a CT settled on A site with only boredom weighted.
        var hold = new Fixture(corridorMap(true));
        hold.add(1, Side.T, 23, 0);
        var holder = hold.add(2, Side.CT, 5, 4);
        hold.start(5, 20, 400, weights(Map.of("Reposition", "boredom")));
        collect(hold, holder, 120, purposes);
        // Peek (outbound review leg and return leg): Hold/Reposition forbidden by role rules
        // (NEUTRAL disposition: disobey chance exactly zero), so the on-site CT peeks.
        var peek = new Fixture(corridorMap(true));
        peek.add(1, Side.T, 23, 0);
        var peeker = peek.add(2, Side.CT, 5, 4);
        var peekOnly = new Role("PeekOnly", List.of(
                new ForbidRule("Hold", Disposition.DispositionAxis.AGGRESSION, false),
                new ForbidRule("Reposition", Disposition.DispositionAxis.AGGRESSION, false)));
        peek.start(5, 20, 400, weights(Map.of("Peek", "informationUrgency")),
                Map.of(peeker.id(), new RoleAssignment(peekOnly, Optional.empty())));
        // Within one commit window: afterwards the peek cooldown would leave this
        // deliberately over-restricted role with no legal candidate at all.
        collect(peek, peeker, TacticalAi.COMMIT_TICKS - 1, purposes);
        for (String expected : List.of("plant/objective/round-clock-plant/Plant", "pickup/objective/none/PickupBomb",
                "reposition/objective/none/Reposition", "PEEK|MID|-1/review/none/Peek", "peek-return/objective/none/Peek",
                "PUSH|A_SITE|-1/review/none/Push")) {
            assertTrue(purposes.contains(expected), expected + " missing from " + purposes);
        }
    }

    private static String actionName(TacticalAction action) {
        return action == null ? "none" : TacticalAi.actionName(action);
    }

    private static void collect(Fixture f, Player p, int ticks, java.util.Set<String> purposes) {
        for (int i = 0; i < ticks && !f.round.isOver(); i++) {
            f.ticks(1);
            f.tactical.routePlanFor(p.id()).ifPresent(plan -> purposes.add(plan.purpose() + "/" + plan.trigger()
                    + "/" + plan.deadlineLabel() + "/" + actionName(f.tactical.currentActionFor(p.id()))));
        }
    }

    /** Route diagnostics are cached with the decision: reading them every tick leaves the
     *  event stream and the next RNG draw identical to a run that never reads them. */
    @Test
    void readingRouteDiagnosticsNeverChangesTheMatch() {
        List<String> hashes = new ArrayList<>();
        List<Double> nextDraws = new ArrayList<>();
        for (boolean observe : new boolean[]{false, true}) {
            var f = new Fixture(corridorMap(true));
            f.add(1, Side.T, 23, 0);
            var ct = f.add(2, Side.CT, CT_START.x(), CT_START.y());
            f.start(42, 20, 400, weights(Map.of("Hold", "distanceConfidence")));
            f.tactical.applyGameplanZoneCall(ct.id(), A_SITE);
            for (int tick = 0; tick < 80; tick++) {
                f.ticks(1);
                if (observe) {
                    int at = tick;
                    var plan = f.tactical.routePlanFor(ct.id());
                    assertEquals(plan, f.tactical.routePlanFor(ct.id()));
                    plan.ifPresent(p -> assertFalse(SpatialDiagnostics.text(new SpatialSnapshot(at, ct.id(), ct.side(),
                            true, ct.mover().position(), Optional.empty(), Optional.empty(), List.of(), 0, 0,
                            Optional.empty(), Optional.empty(), List.of(), Optional.empty(), Optional.of(p))).isBlank()));
                }
            }
            hashes.add(f.engine.state().eventStream().contentHash());
            nextDraws.add(f.engine.state().rng().nextDouble());
        }
        assertEquals(hashes.get(0), hashes.get(1));
        assertEquals(nextDraws.get(0), nextDraws.get(1));
    }
}
