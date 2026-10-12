package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Internal controlled geometry verifies resolution without introducing hidden player data. */
class MapKnowledgeUtilityTest {
    @Test void legacyFixtureHasAnEarlierLowerPositiveCandidateInTheSameBucket() {
        var map = map(List.of("....."), List.of("ZZZZZ"));
        var origin = new GridPosition(2, 0);
        var threats = List.of(new UtilityPlanner.Threat(new GridPosition(4, 0), .1));
        // Flash range is 1600 units; the last-grenade factor is 0.8.
        assertEquals(.096, UtilityPlanner.value(map, origin, threats, List.of(), blockers(map), UtilityKind.FLASH), 1e-12);
        var legacy = legacy(map, origin, threats, List.of(), List.of(), Optional.empty());
        assertEquals(new GridPosition(4, 0), legacy.target());
        assertEquals(.08, legacy.value(), 1e-12);
    }

    @Test void coarseRankingKeepsFirstPositiveTieAndOriginalUnroundedScore() {
        var map = map(List.of("....."), List.of("ZZZZZ"));
        var origin = new GridPosition(2, 0);
        var threats = List.of(new UtilityPlanner.Threat(new GridPosition(4, 0), .1));
        var low = plan(map, origin, threats, List.of(), List.of(), Optional.empty(), 0);
        assertEquals(origin, low.target());
        assertEquals(.0768, low.value(), 1e-12);
        assertEquals(legacy(map, origin, threats, List.of(), List.of(), Optional.empty()), plan(map, origin, threats, List.of(), List.of(), Optional.empty(), 50));
        assertEquals(new GridPosition(4, 0), plan(map, origin, threats, List.of(), List.of(), Optional.empty(), 49).target());
    }

    @Test void refinementFindsRequestedNeighbourAbsentFromTheLegacyStencil() {
        var map = map(List.of("....."), List.of("ZRZZZ"));
        var origin = new GridPosition(2, 0);
        var threats = List.of(new UtilityPlanner.Threat(new GridPosition(0, 0), .1), new UtilityPlanner.Threat(new GridPosition(4, 0), .1));
        var request = Optional.of(new ZoneId("R"));
        var legacy = legacy(map, origin, threats, List.of(), List.of(), request);
        assertEquals(origin, legacy.target());
        assertEquals(.1536, legacy.value(), 1e-12);
        var high = plan(map, origin, threats, List.of(), List.of(), request, 100);
        assertEquals(new GridPosition(1, 0), high.target());
        assertEquals(.2304, high.value(), 1e-12);
        assertTrue(high.value() > legacy.value());
    }

    @Test void refinementEvaluationBudgetAndFloorThresholdsAreBounded() {
        var map = map(List.of("...", "...", "..."), List.of("ZZZ", "ZZZ", "ZZZ"));
        var origin = new GridPosition(1, 1);
        for (double[] row : new double[][]{{50, 1}, {56.249, 1}, {56.25, 2}, {74.999, 4}, {75, 5}, {100, 9}}) {
            var threats = new CountingThreats(new UtilityPlanner.Threat(origin, 1));
            assertEquals(origin, plan(map, origin, threats, List.of(), List.of(), Optional.empty(), row[0]).target());
            assertEquals((int) row[1], threats.iterations - 1, "one iteration builds legacy candidates; each remaining iteration scores one cell");
        }
    }

    @Test void orderedOffsetsAndStrictTiesDoNotDriftTheLegacyAnchor() {
        var map = map(List.of("...", "...", "..."), List.of("RRR", "RZR", "RRR"));
        var origin = new GridPosition(1, 1);
        var threats = List.of(new UtilityPlanner.Threat(origin, .1));
        var request = Optional.of(new ZoneId("R"));
        assertEquals(origin, plan(map, origin, threats, List.of(), List.of(), request, 56.249).target());
        assertEquals(new GridPosition(0, 0), plan(map, origin, threats, List.of(), List.of(), request, 56.25).target());
        assertEquals(new GridPosition(1, 0), plan(map, origin, threats, List.of(), List.of(), request, 75).target());
        assertEquals(new GridPosition(1, 0), plan(map, origin, threats, List.of(), List.of(), request, 100).target());
    }

    @Test void zeroOpportunityAndNoBeliefsNeverAcquirePositiveUtilityOrRefinement() {
        var map = map(List.of("...", "...", "..."), List.of("RRR", "RZR", "RRR"));
        var origin = new GridPosition(1, 1);
        for (double knowledge : new double[]{0, 50, 75, 100}) {
            for (var kind : List.of(UtilityKind.SMOKE, UtilityKind.FLASH)) {
                var zero = new CountingThreats(new UtilityPlanner.Threat(origin, 0));
                var result = UtilityPlanner.plan(map, origin, zero, List.of(), blockers(map), List.of(), Side.T, kind, 1, 0, Optional.of(new ZoneId("R")), knowledge);
                assertEquals(new UtilityPlanner.Plan(origin, 0), result);
                assertEquals(2, zero.iterations);
                assertEquals(new UtilityPlanner.Plan(origin, 0), UtilityPlanner.plan(map, origin, List.of(), List.of(), blockers(map), List.of(), Side.T, kind, 1, 0, Optional.of(new ZoneId("R")), knowledge));
            }
        }
    }

    @Test void refinementReusesReservationFriendlyInventoryAndRequestedZoneScore() {
        var map = map(List.of("....."), List.of("ZRZZZ"));
        var origin = new GridPosition(2, 0);
        var threats = List.of(new UtilityPlanner.Threat(new GridPosition(0, 0), .1), new UtilityPlanner.Threat(new GridPosition(4, 0), .1));
        var allies = List.of(new UtilityPlanner.Ally(map.cellCenter(origin), 0, false));
        var target = new GridPosition(1, 0);
        var reservations = List.of(new UtilityPlanner.Reservation(Side.T, UtilityKind.FLASH, target, 10));
        var result = plan(map, origin, threats, allies, reservations, Optional.of(new ZoneId("R")), 100);
        assertEquals(target, result.target());
        // Target is behind the ally (no friendly exposure), exactly overlaps its reservation,
        // then saves the last grenade and applies the requested-zone multiplier.
        assertEquals(.04608, result.value(), 1e-12);
        var expired = plan(map, origin, threats, allies, List.of(new UtilityPlanner.Reservation(Side.T, UtilityKind.FLASH, target, 0)), Optional.of(new ZoneId("R")), 100);
        assertEquals(.2304, expired.value(), 1e-12);
        var friendly = plan(map, origin, threats, List.of(new UtilityPlanner.Ally(map.cellCenter(origin), 180, false),
                new UtilityPlanner.Ally(map.cellCenter(origin), 0, false)), List.of(), Optional.of(new ZoneId("R")), 100);
        assertEquals(target, friendly.target());
        assertEquals(.11636363636363636, friendly.value(), 1e-12);
    }

    @Test void smokeRefinementAlsoReusesRequestedZoneAndMovingFriendlyCosts() {
        var map = map(List.of("....."), List.of("ZRZZZ"));
        var origin = new GridPosition(2, 0);
        var threats = List.of(new UtilityPlanner.Threat(new GridPosition(4, 0), .1));
        for (boolean moving : new boolean[]{false, true}) {
            var allies = List.of(new UtilityPlanner.Ally(map.cellCenter(new GridPosition(0, 0)), 0, moving));
            var neutral = UtilityPlanner.plan(map, origin, threats, allies, blockers(map), List.of(), Side.T, UtilityKind.SMOKE, 1, 0, Optional.of(new ZoneId("R")), 50);
            var high = UtilityPlanner.plan(map, origin, threats, allies, blockers(map), List.of(), Side.T, UtilityKind.SMOKE, 1, 0, Optional.of(new ZoneId("R")), 100);
            assertEquals(origin, neutral.target());
            assertEquals(new GridPosition(1, 0), high.target());
            assertEquals(moving ? .2181818181818182 : .24, high.value(), 1e-12);
        }
    }

    @Test void refinementRejectsWallsUnwalkableUnzonedAndOutOfBoundsNeighbours() {
        for (var map : List.of(
                map(List.of("...", ".#.", "..."), List.of("ZZZ", "ZZR", "ZZZ")),
                map(List.of("...", "..#", "..."), List.of("ZZZ", "ZZR", "ZZZ")),
                map(List.of("...", "...", "..."), List.of("ZZZ", "ZZ_", "ZZZ")))) {
            var origin = new GridPosition(0, 0);
            var threats = List.of(new UtilityPlanner.Threat(new GridPosition(2, 0), .1));
            var neutral = legacy(map, origin, threats, List.of(), List.of(), Optional.of(new ZoneId("R")));
            assertEquals(new GridPosition(2, 0), neutral.target());
            assertEquals(neutral, plan(map, origin, threats, List.of(), List.of(), Optional.of(new ZoneId("R")), 100));
        }
        var edge = map(List.of("."), List.of("Z"));
        var only = new GridPosition(0, 0);
        var threats = new CountingThreats(new UtilityPlanner.Threat(only, .1));
        var result = plan(edge, only, threats, List.of(), List.of(), Optional.empty(), 100);
        assertEquals(only, result.target());
        assertEquals(.08, result.value(), 1e-12);
        assertEquals(2, threats.iterations);
    }

    @Test void addedTargetsStayWithinTwentyCellsWithoutFilteringLegacyDiagonalTargets() {
        var map = map(List.of(".".repeat(45)), List.of("Z".repeat(45)));
        var origin = new GridPosition(20, 0);
        var threats = List.of(new UtilityPlanner.Threat(new GridPosition(41, 0), .1));
        assertEquals(new GridPosition(40, 0), plan(map, origin, threats, List.of(), List.of(), Optional.empty(), 100).target());
        var wide = map(Collections.nCopies(45, ".".repeat(45)), Collections.nCopies(45, "Z".repeat(45)));
        var diagonal = new GridPosition(40, 40);
        assertEquals(diagonal, plan(wide, new GridPosition(20, 20), List.of(new UtilityPlanner.Threat(diagonal, .1)), List.of(), List.of(), Optional.empty(), 100).target());
    }

    @Test void tacticalForwardingKeepsSmokeFlashOrderAndDoesNotReadHiddenEnemyPositions() {
        var low = tactical(0, 0);
        var neutral = tactical(50, 0);
        var hiddenMoved = tactical(0, 3);
        assertEquals(List.of(ThrowSmoke.class, ThrowFlash.class), low.stream().map(Object::getClass).toList());
        assertEquals(List.of(ThrowSmoke.class, ThrowFlash.class), neutral.stream().map(Object::getClass).toList());
        assertEquals(low, hiddenMoved);
        assertNotEquals(((ThrowFlash) low.get(1)).target(), ((ThrowFlash) neutral.get(1)).target());
    }

    @Test void invalidKnowledgeIsRejectedEvenWithoutThreats() {
        var map = map(List.of("."), List.of("Z"));
        for (double knowledge : new double[]{-.01, 100.01, Double.NaN, Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> plan(map, new GridPosition(0, 0), List.of(), List.of(), List.of(), Optional.empty(), knowledge));
    }

    /** Test geometry is loaded through the real JSON map loader; _ explicitly has no zone. */
    private static GridMap map(List<String> cells, List<String> zones) {
        var json = new LinkedHashMap<String, Object>();
        json.put("mapId", "test"); json.put("cellSize", 32); json.put("width", cells.getFirst().length()); json.put("height", cells.size());
        json.put("legend", Map.of(".", Map.of("walkable", true, "blocksSight", false), "#", Map.of("walkable", false, "blocksSight", true)));
        json.put("cells", cells);
        var legend = new LinkedHashMap<String, Object>(); legend.put("Z", "Z"); legend.put("R", "R"); legend.put("_", null);
        json.put("zoneLegend", legend); json.put("zones", zones);
        return GridMapLoader.load(JsonWriter.write(json));
    }
    /** Existing static geometry remains part of the full opportunity score. */
    private static List<SightBlocker> blockers(GridMap map) { return List.of(new StaticSightBlocker(map)); }
    /** The legacy overload characterizes fixtures independently of knowledge ranking. */
    private static UtilityPlanner.Plan legacy(GridMap map, GridPosition origin, List<UtilityPlanner.Threat> threats, List<UtilityPlanner.Ally> allies, List<UtilityPlanner.Reservation> reservations, Optional<ZoneId> request) {
        return UtilityPlanner.plan(map, origin, threats, allies, blockers(map), reservations, Side.T, UtilityKind.FLASH, 1, 0, request);
    }
    /** The approved signature is exercised directly, without fallback or production test hooks. */
    private static UtilityPlanner.Plan plan(GridMap map, GridPosition origin, List<UtilityPlanner.Threat> threats, List<UtilityPlanner.Ally> allies, List<UtilityPlanner.Reservation> reservations, Optional<ZoneId> request, double knowledge) {
        return UtilityPlanner.plan(map, origin, threats, allies, blockers(map), reservations, Side.T, UtilityKind.FLASH, 1, 0, request, knowledge);
    }
    /** Counts real threat iterations so the bounded search is observable without instrumenting production. */
    private static final class CountingThreats extends AbstractList<UtilityPlanner.Threat> {
        private final UtilityPlanner.Threat threat;
        private int iterations;
        private CountingThreats(UtilityPlanner.Threat threat) { this.threat = threat; }
        @Override public UtilityPlanner.Threat get(int index) { if (index != 0) throw new IndexOutOfBoundsException(); return threat; }
        @Override public int size() { return 1; }
        @Override public Iterator<UtilityPlanner.Threat> iterator() { iterations++; return super.iterator(); }
    }
    /** Hidden enemy positions differ; the permitted zone belief and allied observation remain identical. */
    private static List<TacticalAction> tactical(double knowledge, int hiddenX) {
        var map = map(List.of("....."), List.of("ZZZZR"));
        var subject = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(2, 0)), 200), Attributes.AVERAGE);
        var enemy = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(new GridPosition(hiddenX, 0)), 200), Attributes.AVERAGE);
        var players = List.of(subject, enemy);
        var round = new RoundState(new RoundRules(300, 32, 100, 400, List.of()), map, players, subject.id());
        var driver = new RoundDriver() {
            @Override public void advanceOneTick(RoundState state) { }
            @Override public double facingDegrees(PlayerId id) { return 180; }
        };
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 30, .7, .97, 4, 600);
        var payload = new MapKnowledge(map.mapId(), List.of(new MapKnowledge.Entry(subject.id(), knowledge), new MapKnowledge.Entry(enemy.id(), 50)));
        var simulator = new RoundSimulator(new Engine(new MatchSetup(map.mapId()), 7), round, map, blockers(map), weapon, driver, payload);
        var ai = new TacticalAi(map, players, new ZoneId("Z"), new ZoneId("R"), new AiWeights("test", Map.of()), new Rng(1), Map.of(), Map.of(), Map.of());
        ai.attachSimulator(simulator);
        simulator.beliefStateOf(subject.id()).update(new EnemyBelief(enemy.id(), new ZoneId("R"), 0, .1, InfoSource.SIGHT));
        return ai.utilityCandidatesForTesting(subject, 0);
    }
}
