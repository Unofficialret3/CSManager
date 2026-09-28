package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-E facing-integration behavior: corner approach along the actual route,
 * retreat-facing, attention anchors that persist across movement while geometrically
 * valid, strong-evidence interrupts, hidden-information (unseen hazard) invariance and
 * shared-angle coverage. Scenarios run the real {@link KnowledgeBasedFacing} inside a
 * real {@link RoundSimulator}; only movement is scripted.
 */
class FacingAttentionTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);
    /** Half a cell per tick: an observer changes cell every other tick. */
    private static final double WALK = 160.0;

    /**
     * A room with west/north/east exits, plus a sealed pocket (row 11) where an enemy can
     * stand without any line of sight or footstep contact with the room.
     */
    private static GridMap room() {
        return GridMapLoader.load("""
                {"mapId":"room","cellSize":32,"width":15,"height":13,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["#######.#######",
                         "#.............#",
                         "#.............#",
                         "#.............#",
                         "#.............#",
                         "...............",
                         "#.............#",
                         "#.............#",
                         "#.............#",
                         "#.............#",
                         "###############",
                         "#.....#########",
                         "###############"],
                "zoneLegend":{"N":"NORTH","W":"WEST","E":"EAST","R":"ROOM","P":"POCKET","#":null},
                "zones":["#######N#######",
                         "#RRRRRRRRRRRRR#",
                         "#RRRRRRRRRRRRR#",
                         "#RRRRRRRRRRRRR#",
                         "#RRRRRRRRRRRRR#",
                         "WRRRRRRRRRRRRRE",
                         "#RRRRRRRRRRRRR#",
                         "#RRRRRRRRRRRRR#",
                         "#RRRRRRRRRRRRR#",
                         "#RRRRRRRRRRRRR#",
                         "###############",
                         "#PPPPP#########",
                         "###############"]}
                """);
    }

    /** Scripted movement: every living player follows whatever path the test gave its mover. */
    private static final class Scripted implements RoundDriver {
        private final List<Player> players;
        private final Map<PlayerId, ZoneId> zones = new LinkedHashMap<>();
        Scripted(List<Player> players) { this.players = players; }
        @Override public void advanceOneTick(RoundState round) {
            for (Player player : players) if (player.alive()) player.mover().advanceOneTick();
        }
        @Override public double facingDegrees(PlayerId id) { return 0.0; }
        @Override public Optional<ZoneId> attentionZone(PlayerId id) { return Optional.ofNullable(zones.get(id)); }
    }

    private static final class Fixture {
        final GridMap map;
        final List<Player> players = new ArrayList<>();
        final Scripted movement = new Scripted(players);
        KnowledgeBasedFacing facing;
        RoundSimulator sim;

        Fixture(GridMap map) { this.map = map; }

        Player add(int id, Side side, int x, int y, double speed) {
            var p = new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, y)), speed), STEADY);
            players.add(p);
            return p;
        }

        void start() {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 5, 1, 1, 1, 600);
            facing = new KnowledgeBasedFacing(movement, map, players);
            var engine = new Engine(new MatchSetup(map.mapId()), 42);
            var round = new RoundState(new RoundRules(3000, 32, 100, 400, List.of()), map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, facing);
            facing.attachSimulator(sim);
        }

        void tick() { sim.advanceOneTick(); }
        double facing(Player p) { return facing.facingDegrees(p.id()); }
        Optional<GridPosition> anchor(Player p) { return facing.attentionAnchor(p.id()); }
        void report(Player observer, PlayerId enemy, String zone, double confidence) {
            sim.beliefStateOf(observer.id()).update(new EnemyBelief(enemy, new ZoneId(zone), sim.currentTick(),
                    confidence, InfoSource.COMM));
        }
    }

    private static List<GridPosition> row(int y, int fromX, int toX) {
        List<GridPosition> path = new ArrayList<>();
        int step = toX >= fromX ? 1 : -1;
        for (int x = fromX; x != toX + step; x += step) path.add(new GridPosition(x, y));
        return path;
    }

    private static double diff(double a, double b) {
        double d = (a - b) % 360.0;
        if (d < -180) d += 360;
        if (d > 180) d -= 360;
        return Math.abs(d);
    }

    // ---- persistent anchors -------------------------------------------------------------

    @Test void attentionAnchorPersistsAcrossMovementWhileGeometricallyValid() {
        // The observer walks east through the room with a moderate report of the enemy at
        // the NORTH exit. Its attention settles on an anchor at the exit and must keep that
        // same world cell as it changes cells — attention identity is the anchor, not the
        // observer's current cell or angular bin — rather than re-picking a neighbouring
        // cell of the same opening every step.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 2, 7, WALK);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        f.report(t, enemy.id(), "NORTH", 0.6);
        t.mover().followPath(row(7, 2, 12));
        for (int i = 0; i < 6; i++) f.tick(); // turn in and settle
        GridPosition first = f.anchor(t).orElseThrow();
        GridPosition startCell = f.map.gridPositionOf(t.mover().position());
        for (int i = 0; i < 10; i++) {
            f.tick();
            assertEquals(first, f.anchor(t).orElseThrow(), "anchor kept while moving at tick " + i);
        }
        assertTrue(f.map.gridPositionOf(t.mover().position()).x() - startCell.x() >= 4,
                "the observer really moved several cells");
    }

    @Test void aRetainedAnchorSurvivesACellChangeWithinTheSwitchMargin() {
        // Diagnostic view of the same contract: on ticks where the observer changed cell,
        // the stored decision says the retained anchor was kept (or a better one won by the
        // margin); it is never silently re-picked because the cell changed.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 2, 7, WALK);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        f.report(t, enemy.id(), "NORTH", 0.6);
        t.mover().followPath(row(7, 2, 12));
        int keptAfterMove = 0;
        GridPosition previousCell = f.map.gridPositionOf(t.mover().position());
        for (int i = 0; i < 20; i++) {
            f.tick();
            GridPosition cell = f.map.gridPositionOf(t.mover().position());
            var decision = f.facing.attentionSnapshot(t.id()).orElseThrow().decision();
            if (!cell.equals(previousCell) && i > 0) {
                assertNotEquals("new", decision, "a cell change alone never discards the anchor");
                if (decision.startsWith("kept")) keptAfterMove++;
            }
            previousCell = cell;
        }
        assertTrue(keptAfterMove >= 3, "the anchor was kept across several cell changes: " + keptAfterMove);
    }

    @Test void anchorIsDroppedOnceMovementHidesIt() {
        // The observer walks from inside the room up into the one-cell north exit. From
        // there most of the room is statically hidden, so the anchor it retained inside the
        // room stops being geometrically valid: the planner must record an explicit
        // "switched:anchor-invalid" decision and re-pick, and at no tick may the retained
        // anchor be one that is statically hidden from the observer's current cell.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 7, 3, WALK);
        f.add(2, Side.CT, 3, 11, 0);
        f.start();
        List<GridPosition> path = new ArrayList<>(List.of(new GridPosition(7, 3), new GridPosition(7, 2),
                new GridPosition(7, 1), new GridPosition(7, 0)));
        t.mover().followPath(path);
        List<String> decisions = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            f.tick();
            GridPosition here = f.map.gridPositionOf(t.mover().position());
            GridPosition anchor = f.anchor(t).orElseThrow();
            decisions.add(f.facing.attentionSnapshot(t.id()).orElseThrow().decision());
            assertTrue(LineOfSight.isVisible(here, anchor, List.of(new StaticSightBlocker(f.map))),
                    "a retained anchor is always statically visible from the current cell (tick " + i + ")");
        }
        assertTrue(decisions.contains("switched:anchor-invalid"),
                "moving into the exit invalidated the retained anchor at least once: " + decisions);
    }

    // ---- route-aware attention: corner approach and retreat ---------------------------

    @Test void movingPlayerAimsAlongItsActualRouteNotTheCoarseZoneProjection() {
        // Coarse zone intent names WEST (behind the walker), but the committed route leaves
        // through the EAST exit. Attention follows the actual route preview, not a
        // shortest-path projection of the zone.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 3, 5, WALK / 4);
        f.add(2, Side.CT, 3, 11, 0);
        f.start();
        f.movement.zones.put(t.id(), new ZoneId("WEST"));
        t.mover().followPath(row(5, 3, 14));
        for (int i = 0; i < 8; i++) f.tick();
        assertTrue(diff(f.facing(t), 0.0) <= 60.0, "faces the route's side (east), was " + f.facing(t));
    }

    /** A three-wide corridor running east that bends south, with a hidden side room to the
     * north-west behind the walker (a competing corner). */
    private static GridMap bend() {
        return GridMapLoader.load("""
                {"mapId":"bend","cellSize":32,"width":14,"height":12,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["#....#########",
                         "#....#########",
                         "##.###########",
                         "#............#",
                         "#............#",
                         "#............#",
                         "#########...##",
                         "#########...##",
                         "#########...##",
                         "#########...##",
                         "###.......####",
                         "##############"],
                "zoneLegend":{"Z":"ZONE","S":"SIDE","#":null},
                "zones":["#SSSS#########",
                         "#SSSS#########",
                         "##S###########",
                         "#ZZZZZZZZZZZZ#",
                         "#ZZZZZZZZZZZZ#",
                         "#ZZZZZZZZZZZZ#",
                         "#########ZZZ##",
                         "#########ZZZ##",
                         "#########ZZZ##",
                         "#########ZZZ##",
                         "###ZZZZZZZ####",
                         "##############"]}
                """);
    }

    @Test void cornerApproachPreAimsTheRoutesNextCorner() {
        // Walking east along the corridor toward the bend: the route's next corner (its last
        // statically visible waypoint before it turns south out of sight) gets attention
        // before arrival — even though the coarse zone intent (SIDE, the side room behind)
        // would project attention back toward the side-room passage.
        var f = new Fixture(bend());
        var t = f.add(1, Side.T, 3, 4, WALK / 4);
        f.add(2, Side.CT, 5, 10, 0);
        f.start();
        f.movement.zones.put(t.id(), new ZoneId("SIDE"));
        List<GridPosition> path = new ArrayList<>(row(4, 3, 10));
        for (int y = 5; y <= 9; y++) path.add(new GridPosition(10, y));
        t.mover().followPath(path);
        for (int i = 0; i < 12; i++) f.tick();
        GridPosition here = f.map.gridPositionOf(t.mover().position());
        GridPosition corner = null;
        for (GridPosition waypoint : t.mover().remainingRoute(32)) {
            if (waypoint.equals(here)) continue;
            if (!LineOfSight.isVisible(here, waypoint, List.of(new StaticSightBlocker(f.map)))) break;
            corner = waypoint;
        }
        Position c = f.map.cellCenter(corner), p = t.mover().position();
        double toCorner = Math.toDegrees(Math.atan2(c.y() - p.y(), c.x() - p.x()));
        assertTrue(diff(f.facing(t), toCorner) <= 30.0,
                "pre-aims the route's next corner " + corner + " at bearing " + toCorner + ", was " + f.facing(t));
    }

    @Test void retreatingPlayerKeepsFacingTheReportedThreat() {
        // Falling back west while a strong report puts the enemy behind (EAST): attention
        // stays on the threat side instead of turning to face the retreat route.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 10, 5, WALK / 2);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        f.report(t, enemy.id(), "EAST", 0.9);
        t.mover().followPath(row(5, 10, 2));
        for (int i = 0; i < 20; i++) {
            f.tick();
            if (i >= 6) assertTrue(diff(f.facing(t), 0.0) <= 45.0, "still facing the threat at tick " + i
                    + ", was " + f.facing(t));
        }
    }

    @Test void aStrongReportRedirectsAMovingObserverPromptly() {
        // Behavioral check for a walker: one tick after a strong NORTH report its anchor is
        // on the north exit. The walker changes cell every other tick and the dwell lock only
        // applies in the selection cell, so this switch may come from SWITCH_MARGIN rather
        // than the strong-evidence interrupt; the interrupt itself is pinned by the
        // stationary *InterruptsDwellForAStationaryObserver tests below.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 3, 7, WALK);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        t.mover().followPath(row(7, 3, 12));
        f.tick();
        f.tick();
        f.report(t, enemy.id(), "NORTH", 0.95);
        f.tick();
        GridPosition here = f.map.gridPositionOf(t.mover().position());
        GridPosition anchor = f.anchor(t).orElseThrow();
        double toAnchor = Math.toDegrees(Math.atan2(anchor.y() - here.y(), anchor.x() - here.x()));
        double toExit = Math.toDegrees(Math.atan2(0 - here.y(), 7 - here.x()));
        assertTrue(diff(toAnchor, toExit) <= 30.0, "a strong fresh report interrupts dwell immediately: anchor "
                + anchor + " from " + here);
    }

    /** {@link #twoDoors} plus a single south door into a BOTTOM zone, so a first belief can
     * pin attention to the south before a report moves it north. */
    private static GridMap twoDoorsAndSouth(boolean eastDoorOpen) {
        String doors = eastDoorOpen ? "#.#######.#" : "#.#########";
        return GridMapLoader.load("""
                {"mapId":"doors-south","cellSize":32,"width":11,"height":10,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["...........","%s","#.........#","#.........#","#.........#","#.........#","#.........#","#.........#","#####.#####","..........."],
                "zoneLegend":{"T":"TOP","R":"ROOM","B":"BOTTOM","#":null},
                "zones":["TTTTTTTTTTT","#R#######R#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","#####R#####","BBBBBBBBBBB"]}
                """.formatted(doors));
    }

    /** A stationary observer settles on the south door (BOTTOM belief) at tick 0; at tick 1,
     * still inside the dwell window and in the same cell, the same enemy is reported at TOP
     * with {@code confidence}. Returns the tick-1 attention snapshot and the route shares. */
    private static DwellReport dwellThenReport(boolean eastDoorOpen, double confidence) {
        GridMap map = twoDoorsAndSouth(eastDoorOpen);
        GridPosition observer = new GridPosition(5, 5);
        var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(observer), 0), STEADY);
        var enemy = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(new GridPosition(5, 9)), 0), STEADY);
        List<Player> players = List.of(player, enemy);
        var beliefs = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
        beliefs.update(new EnemyBelief(enemy.id(), new ZoneId("BOTTOM"), 0, 0.9, InfoSource.COMM));
        List<SightBlocker> clear = List.of(new StaticSightBlocker(map));
        var planner = new GeometryFacingPlanner(map, players);
        double first = planner.desiredFacing(player, players, beliefs, Optional.empty(),
                Map.of(player.id(), 90.0, enemy.id(), 0.0), 0, 90.0, clear, HazardKnowledge.NONE);
        GridPosition south = planner.attentionAnchor(player.id()).orElseThrow();
        assertTrue(south.y() > observer.y(), "tick 0 attention is on the south side: " + south);
        beliefs.update(new EnemyBelief(enemy.id(), new ZoneId("TOP"), 1, confidence, InfoSource.COMM));
        double[] shares = planner.beliefRouteSharesForTest(player, players, beliefs, 1).get(0);
        planner.desiredFacing(player, players, beliefs, Optional.empty(),
                Map.of(player.id(), first, enemy.id(), 0.0), 1, first, clear, HazardKnowledge.NONE);
        assertTrue(1 < GeometryFacingPlanner.MIN_DWELL_TICKS, "tick 1 is inside the dwell window");
        return new DwellReport(planner.attentionSnapshot(player.id()).orElseThrow(), shares, south);
    }

    /** Tick-1 outcome of {@link #dwellThenReport}: decision snapshot, TOP route shares, tick-0 anchor. */
    private record DwellReport(SpatialSnapshot.Attention snapshot, double[] shares, GridPosition south) { }

    @Test void strongMultiRouteEvidenceInterruptsDwellForAStationaryObserver() {
        // The observer never moves, so the dwell lock is genuinely active on tick 1 and a
        // switch can only come from the strong-evidence interrupt, not from SWITCH_MARGIN
        // alone. The 0.95 TOP report is split over two symmetric doors (share 0.5 each), so
        // the shared, scored evidence stays below STRONG_EVIDENCE — the interrupt must still
        // fire, because it measures the belief's own strength along its most plausible route.
        DwellReport result = dwellThenReport(true, 0.95);
        var snapshot = result.snapshot();
        double[] shares = result.shares();
        assertEquals(2, shares.length, "two separated plausible routes");
        assertTrue(snapshot.evidence() < 0.70, "shared evidence alone is below the threshold: " + snapshot.evidence());
        assertEquals("switched:strong-evidence", snapshot.decision());
        assertTrue(snapshot.anchor().y() <= 2, "attention moved to a north door: " + snapshot.anchor());
    }

    @Test void strongSingleRouteEvidenceInterruptsDwellForAStationaryObserver() {
        DwellReport result = dwellThenReport(false, 0.95);
        var snapshot = result.snapshot();
        assertEquals(1, result.shares().length, "a single plausible route");
        assertEquals("switched:strong-evidence", snapshot.decision());
        assertTrue(snapshot.anchor().y() <= 2, "attention moved to the north door: " + snapshot.anchor());
    }

    @Test void weakEvidenceDoesNotInterruptDwellForAStationaryObserver() {
        // Control: the same better-by-the-margin approach, but from a 0.5 report — below
        // STRONG_EVIDENCE even unshared — so the dwell lock holds the south anchor.
        for (boolean both : new boolean[]{true, false}) {
            DwellReport result = dwellThenReport(both, 0.5);
            var snapshot = result.snapshot();
            assertEquals("kept:dwell", snapshot.decision(), "both doors open=" + both);
            assertEquals(result.south(), snapshot.anchor(), "the south anchor is held while dwell lasts");
        }
    }

    // ---- hidden-information invariance --------------------------------------------------

    /** Runs the observer for {@code ticks}, optionally letting the sealed enemy throw a
     * smoke behind the observer, and returns the observer's facing per tick up to (not
     * including) the first tick at which that smoke's center entered its prior-facing
     * cone with static LOS — i.e. while the smoke was genuinely unseen. */
    private static List<Double> unseenSmokeRun(boolean throwSmoke, int ticks, int[] seenAt) {
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 10, 5, 0);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        GridPosition smokeCell = new GridPosition(3, 5);
        if (throwSmoke) f.sim.throwSmoke(enemy.id(), smokeCell);
        List<Double> facings = new ArrayList<>();
        seenAt[0] = ticks;
        for (int i = 0; i < ticks; i++) {
            // Once the smoke has bloomed, a teammate-style report puts the enemy WEST —
            // behind the observer and behind the (still unseen) smoke.
            if (i == 25) f.report(t, enemy.id(), "WEST", 0.9);
            double prior = f.facing(t);
            if (new SightCone(prior, 90).isVisible(f.map, t.mover().position(), f.map.cellCenter(smokeCell),
                    List.of(new StaticSightBlocker(f.map)))) { seenAt[0] = i; break; }
            f.tick();
            facings.add(f.facing(t));
        }
        return facings;
    }

    @Test void anUnseenEnemySmokeCannotChangeFacing() {
        int[] seenWith = new int[1], seenWithout = new int[1];
        List<Double> with = unseenSmokeRun(true, 150, seenWith);
        List<Double> without = unseenSmokeRun(false, 150, seenWithout);
        int n = Math.min(with.size(), without.size());
        assertTrue(n > 25, "the smoke stayed unseen past the report: " + n + " with=" + with + " without=" + without);
        assertEquals(without.subList(0, n), with.subList(0, n),
                "equal permitted information must give identical facing while the smoke is unseen");
    }

    @Test void anUnseenSmokeChangesNoCandidateScore() {
        // Planner level, every candidate: with equal permitted knowledge (none), a live smoke
        // behind the observer — outside its prior cone, so never observed — must not move
        // any score, even for angles whose rays it physically blocks.
        GridMap map = room();
        var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(10, 5)), 0), STEADY);
        var enemy = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(new GridPosition(3, 11)), 0), STEADY);
        var beliefs = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
        beliefs.update(new EnemyBelief(enemy.id(), new ZoneId("WEST"), 0, 0.9, InfoSource.COMM));
        var smoke = new io.github.unofficialret3.cssim.engine.utility.SmokeCloud(new GridPosition(3, 5), 0, 0, 100, 4.5);
        Map<PlayerId, Double> facings = Map.of(player.id(), 0.0, enemy.id(), 0.0);
        List<SightBlocker> clear = List.of(new StaticSightBlocker(map));
        List<SightBlocker> smoked = List.of(new StaticSightBlocker(map), smoke);
        var without = new GeometryFacingPlanner(map, List.of(player, enemy))
                .scoresForTest(player, List.of(player, enemy), beliefs, facings, 0, clear, HazardKnowledge.NONE);
        var with = new GeometryFacingPlanner(map, List.of(player, enemy))
                .scoresForTest(player, List.of(player, enemy), beliefs, facings, 0, smoked, HazardKnowledge.NONE);
        assertEquals(without, with);
        GeometryFacingPlanner probe = new GeometryFacingPlanner(map, List.of(player, enemy));
        assertTrue(probe.candidatesFrom(new GridPosition(10, 5)).stream().anyMatch(c ->
                        probe.smokedForTest(new GridPosition(10, 5), c.target(), smoked)),
                "the smoke really blocks some candidate's ray, so the invariance is not vacuous");
    }

    @Test void anUnseenSmokeOnTheChosenApproachCannotChangeTheDecision() {
        // Decision level, with a positive control. One coarse belief splits over two
        // symmetric doors; the observer faces away (south), so neither door is in its prior
        // cone. A live smoke is then placed on exactly the anchor chosen without it. With
        // equal permitted knowledge (none) the decision must not move; given the same smoke
        // as permitted knowledge, it does — so a preference path reading live blockers would
        // be caught here, not only at the per-candidate score level.
        GridMap map = twoDoors(true);
        var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(5, 6)), 0), STEADY);
        var enemy = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(new GridPosition(5, 0)), 0), STEADY);
        var beliefs = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
        beliefs.update(new EnemyBelief(enemy.id(), new ZoneId("TOP"), 0, 0.8, InfoSource.COMM));
        Map<PlayerId, Double> facings = Map.of(player.id(), 90.0, enemy.id(), 0.0);
        List<SightBlocker> clear = List.of(new StaticSightBlocker(map));
        var plain = new GeometryFacingPlanner(map, List.of(player, enemy));
        double chosen = plain.desiredFacing(player, List.of(player, enemy), beliefs, Optional.empty(), facings, 0, 90.0,
                clear, HazardKnowledge.NONE);
        GridPosition anchor = plain.attentionAnchor(player.id()).orElseThrow();
        GridPosition observer = new GridPosition(5, 6);
        var smoke = new io.github.unofficialret3.cssim.engine.utility.SmokeCloud(anchor, 0, 0, 100, 1.5);
        List<SightBlocker> live = List.of(new StaticSightBlocker(map), smoke);
        assertTrue(plain.smokedForTest(observer, anchor, live), "the live smoke really hides the chosen anchor");
        assertFalse(new SightCone(90.0, 90).contains(player.mover().position(), map.cellCenter(anchor)),
                "the chosen anchor is outside the prior cone, so the smoke is genuinely unseen");

        double unseen = new GeometryFacingPlanner(map, List.of(player, enemy)).desiredFacing(player,
                List.of(player, enemy), beliefs, Optional.empty(), facings, 0, 90.0, live, HazardKnowledge.NONE);
        assertEquals(chosen, unseen, 1e-12, "an unseen live smoke must not change the attention decision");

        var known = new HazardKnowledge(List.of(new HazardKnowledge.KnownSmoke(0, HazardKnowledge.Source.OBSERVED,
                anchor, 1.5, 0, 0, 30)));
        double permitted = new GeometryFacingPlanner(map, List.of(player, enemy)).desiredFacing(player,
                List.of(player, enemy), beliefs, Optional.empty(), facings, 0, 90.0, live, known);
        assertTrue(Math.abs(permitted - chosen) > 1.0,
                "positive control: the same smoke as permitted knowledge does move the decision (" + chosen + " vs "
                        + permitted + ")");
    }

    @Test void anUnseenEnemyMolotovCannotChangeFacing() {
        // Fire preference is disabled behind its capability gate: even a burning approach
        // must not change facing, seen or unseen.
        List<List<Double>> runs = new ArrayList<>();
        for (boolean fire : new boolean[]{false, true}) {
            var f = new Fixture(room());
            var t = f.add(1, Side.T, 10, 5, 0);
            var enemy = f.add(2, Side.CT, 3, 11, 0);
            f.start();
            if (fire) f.sim.throwMolotov(enemy.id(), new GridPosition(0, 5));
            List<Double> facings = new ArrayList<>();
            for (int i = 0; i < 120; i++) {
                if (i == 25) f.report(t, enemy.id(), "WEST", 0.9);
                f.tick();
                facings.add(f.facing(t));
            }
            runs.add(facings);
        }
        assertEquals(runs.get(0), runs.get(1));
    }

    // ---- shared-angle coverage ------------------------------------------------------------

    @Test void twoTeammatesNeverBothAbandonTheReportedApproach() {
        // Both teammates hold the room with a strong report of the enemy at the north exit.
        // Pre-turn teammate coverage may send one of them elsewhere, but never both: the
        // reported approach stays inside at least one real cone once they have turned.
        var f = new Fixture(room());
        var a = f.add(1, Side.T, 6, 8, 0);
        var b = f.add(3, Side.T, 8, 8, 0);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        Position exit = f.map.cellCenter(new GridPosition(7, 0));
        for (int i = 0; i < 120; i++) {
            if (i % 20 == 0) { f.report(a, enemy.id(), "NORTH", 0.9); f.report(b, enemy.id(), "NORTH", 0.9); }
            f.tick();
            if (i < 10) continue;
            boolean covered = new SightCone(f.facing(a), 90).contains(a.mover().position(), exit)
                    || new SightCone(f.facing(b), 90).contains(b.mover().position(), exit);
            assertTrue(covered, "the reported approach is watched at tick " + i
                    + " (a=" + f.facing(a) + ", b=" + f.facing(b) + ")");
        }
    }
    // ---- permitted hazard knowledge vs authoritative blockers -------------------------------

    @Test void ownTeamSmokeIsKnownAtOnceAndEnemySmokeOnlyOnceObserved() {
        // Observer faces east; one own-team smoke and one enemy smoke both bloom WEST, behind.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 10, 5, 0);
        var mate = f.add(3, Side.T, 12, 8, 0);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        f.sim.throwSmoke(mate.id(), new GridPosition(3, 2));
        f.sim.throwSmoke(enemy.id(), new GridPosition(3, 8));
        for (int i = 0; i < 25; i++) f.tick();
        var known = f.facing.hazardKnowledge(t.id()).smokes();
        assertTrue(known.stream().anyMatch(k -> k.source() == HazardKnowledge.Source.OWN_TEAM
                && k.center().equals(new GridPosition(3, 2))), "own-team smoke is known without observation: " + known);
        boolean enemySeen = new SightCone(f.facing(t), 90).contains(t.mover().position(),
                f.map.cellCenter(new GridPosition(3, 8)));
        assertEquals(enemySeen, known.stream().anyMatch(k -> k.source() == HazardKnowledge.Source.OBSERVED),
                "enemy smoke known only if it was actually in view: " + known);
    }

    @Test void enemySmokeInViewIsObservedButStillBlocksRealSightWhateverIsKnown() {
        // The enemy smoke sits between observer and a visible-geometry target inside the
        // observer's cone: it becomes observed knowledge, and the physical cloud keeps
        // blocking the actual detection path (canSee) exactly as before.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 2, 5, 0);
        var enemy = f.add(2, Side.CT, 12, 5, 0);
        var thrower = f.add(4, Side.CT, 3, 11, 0);
        f.start();
        f.sim.throwSmoke(thrower.id(), new GridPosition(7, 5));
        assertTrue(f.sim.canSee(t.id(), enemy.id()), "before the smoke blooms the enemy is in plain sight");
        for (int i = 0; i < 22; i++) f.tick();
        assertFalse(f.sim.canSee(t.id(), enemy.id()), "the physical smoke blocks real sight");
        assertTrue(f.facing.hazardKnowledge(t.id()).smokes().stream()
                .anyMatch(k -> k.source() == HazardKnowledge.Source.OBSERVED), "and, being in view, it is observed");
    }

    @Test void observationCreditUsesLiveBlockersWhileSmokePreferenceUsesOnlyKnowledge() {
        // Planner-level split: a live smoke in the cone withholds observation credit
        // (authoritative), but with no permitted knowledge of it no smoke discount applies.
        GridMap map = room();
        var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(2, 5)), 0), STEADY);
        var planner = new GeometryFacingPlanner(map, List.of(player));
        var smoke = new io.github.unofficialret3.cssim.engine.utility.SmokeCloud(new GridPosition(7, 5), 0, 0, 100, 2.0);
        List<SightBlocker> live = List.of(new StaticSightBlocker(map), smoke);
        var beliefs = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
        planner.desiredFacing(player, List.of(player), beliefs, Optional.empty(), Map.of(player.id(), 0.0), 0, 0.0,
                live, HazardKnowledge.NONE);
        GridPosition far = new GridPosition(14, 5);
        assertNull(planner.lastObservedForTest(player.id(), far), "no credit for a cell actually hidden by smoke");
        assertEquals(0.0, planner.attentionSnapshot(player.id()).orElseThrow().terms().stream()
                .filter(term -> term.label().equals("smoke")).findFirst().orElseThrow().value(), 0.0);
        var known = new HazardKnowledge(List.of(new HazardKnowledge.KnownSmoke(0, HazardKnowledge.Source.OBSERVED,
                new GridPosition(7, 5), 2.0, 0, 0, 30)));
        assertTrue(planner.smokedForTest(new GridPosition(2, 5), far, known.preferenceBlockers(new StaticSightBlocker(map))),
                "the same angle counts as smoked once the smoke is permitted knowledge");
    }

    @Test void aFullyBlindPlayerGainsNoSmokeKnowledge() {
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 2, 5, 0);
        var thrower = f.add(4, Side.CT, 3, 11, 0);
        f.start();
        f.sim.throwSmoke(thrower.id(), new GridPosition(7, 5));
        t.applyFlash(0, 60, 0);
        for (int i = 0; i < 40; i++) {
            f.tick();
            if (t.isFullyBlind(f.sim.currentTick())) assertTrue(f.facing.hazardKnowledge(t.id()).smokes().isEmpty(),
                    "blind at tick " + i + ": no observation credit for utility either");
        }
    }

    @Test void observedEnemySmokeKnowledgeExpiresAfterItsDeclaredRetention() {
        // Seen while facing east (a strong EAST report), then the observer turns away for
        // good (repeated strong WEST reports): the knowledge lapses OBSERVED_SMOKE_RETENTION_TICKS after its last
        // sighting, although the physical cloud is still active.
        var f = new Fixture(room());
        var t = f.add(1, Side.T, 7, 5, 0);
        var enemy = f.add(2, Side.CT, 3, 11, 0);
        f.start();
        f.sim.throwSmoke(enemy.id(), new GridPosition(13, 5));
        int lastSeen = -1;
        for (int i = 0; i < 100; i++) {
            if (i == 0) f.report(t, enemy.id(), "EAST", 1.0);
            if (i >= 30 && i % 10 == 0) f.report(t, enemy.id(), "WEST", 1.0);
            f.tick();
            for (var k : f.facing.hazardKnowledge(t.id()).smokes()) {
                assertEquals(HazardKnowledge.Source.OBSERVED, k.source());
                int refreshed = f.sim.currentTick() - 1; // knowledge is rebuilt inside the tick just advanced
                assertTrue(refreshed < k.expiresTick(), "never retained past its expiry");
                assertEquals(HazardKnowledge.OBSERVED_SMOKE_RETENTION_TICKS, k.expiresTick() - k.lastConfirmedTick());
                lastSeen = Math.max(lastSeen, k.lastConfirmedTick());
            }
        }
        assertTrue(lastSeen >= 0, "the smoke was observed while in view");
        assertTrue(f.sim.currentTick() - 1 - lastSeen >= HazardKnowledge.OBSERVED_SMOKE_RETENTION_TICKS,
                "the observer really looked away long enough");
        assertTrue(f.facing.hazardKnowledge(t.id()).smokes().isEmpty(), "knowledge lapsed after its retention");
        assertFalse(f.sim.activeTeamSmokes(Side.CT).isEmpty(), "while the physical cloud is still active");
    }

    /** Wraps the facing driver so a test can read the shared hazard snapshot exactly where
     *  a wrapped movement driver (route policy) reads it: inside the driver phase, before
     *  facing runs. Records every tick's own-team read. */
    private static final class DriverPhaseProbe implements RoundDriver {
        private final RoundDriver inner;
        private final PlayerId observer;
        private final Side observerSide;
        RoundSimulator sim;
        final Map<Integer, List<HazardKnowledge.KnownSmoke>> ownRead = new LinkedHashMap<>();
        final Map<Integer, List<Integer>> physicalOwnIds = new LinkedHashMap<>();
        DriverPhaseProbe(RoundDriver inner, PlayerId observer, Side observerSide) {
            this.inner = inner;
            this.observer = observer;
            this.observerSide = observerSide;
        }
        @Override public void advanceOneTick(RoundState round) {
            ownRead.put(sim.currentTick(), sim.hazardKnowledgeOf(observer).ownTeam());
            physicalOwnIds.put(sim.currentTick(), sim.activeTeamSmokes(observerSide).stream().map(TeamSmoke::throwId).toList());
            inner.advanceOneTick(round);
        }
        @Override public double facingDegrees(PlayerId id) { return inner.facingDegrees(id); }
        @Override public Optional<ZoneId> attentionZone(PlayerId id) { return inner.attentionZone(id); }
    }

    /** Hazard-knowledge unification (spatial design "Review clarifications"): the own-team
     *  entries a movement driver reads during the driver phase are the very same objects
     *  facing's completed snapshot holds after the tick — one computation, not two copies —
     *  and there is no lag: the first driver phase after a smoke blooms already knows it,
     *  exactly when the physical own-team list first reports it. Enemy smoke observed
     *  through facing is added to that same snapshot, never to the own-team view. */
    @Test void ownTeamHazardKnowledgeIsOneSnapshotSharedByTheDriverPhaseAndFacing() {
        GridMap map = room();
        List<Player> players = new ArrayList<>();
        var t = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(2, 5)), 0), STEADY);
        var mate = new Player(new PlayerId(3), Side.T, new Mover(map, map.cellCenter(new GridPosition(12, 8)), 0), STEADY);
        var thrower = new Player(new PlayerId(4), Side.CT, new Mover(map, map.cellCenter(new GridPosition(3, 11)), 0), STEADY);
        players.add(t);
        players.add(mate);
        players.add(thrower);
        var facing = new KnowledgeBasedFacing(new Scripted(players), map, players);
        var probe = new DriverPhaseProbe(facing, t.id(), Side.T);
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 5, 1, 1, 1, 600);
        var engine = new Engine(new MatchSetup(map.mapId()), 42);
        var round = new RoundState(new RoundRules(3000, 32, 100, 400, List.of()), map, players, t.id());
        var sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, probe);
        probe.sim = sim;
        facing.attachSimulator(sim);
        sim.throwSmoke(mate.id(), new GridPosition(12, 2));   // own team: known outright, wherever it is
        sim.throwSmoke(thrower.id(), new GridPosition(7, 5)); // enemy, in the observer's view: observed
        int bloom = -1;
        for (int i = 0; i < 40; i++) {
            sim.advanceOneTick();
            int driverTick = sim.currentTick() - 1;
            List<HazardKnowledge.KnownSmoke> read = probe.ownRead.get(driverTick);
            List<HazardKnowledge.KnownSmoke> completedOwn = facing.hazardKnowledge(t.id()).ownTeam();
            assertSame(sim.hazardKnowledgeOf(t.id()), facing.hazardKnowledge(t.id()), "facing exposes the shared snapshot");
            assertEquals(read.size(), completedOwn.size(), "tick " + driverTick);
            for (int k = 0; k < read.size(); k++)
                assertSame(read.get(k), completedOwn.get(k), "own-team entry computed once, tick " + driverTick);
            assertEquals(probe.physicalOwnIds.get(driverTick), read.stream().map(HazardKnowledge.KnownSmoke::throwId).toList(),
                    "same-tick: the driver phase knows exactly the own smokes active right now, tick " + driverTick);
            assertTrue(read.stream().allMatch(k -> k.source() == HazardKnowledge.Source.OWN_TEAM));
            if (bloom < 0 && !read.isEmpty()) bloom = driverTick;
        }
        assertTrue(bloom > 0, "the own smoke bloomed within the window");
        assertTrue(facing.hazardKnowledge(t.id()).smokes().stream()
                .anyMatch(k -> k.source() == HazardKnowledge.Source.OBSERVED), "the enemy smoke was observed");
        assertTrue(facing.hazardKnowledge(t.id()).ownTeam().stream().allMatch(k -> k.throwId() == 0),
                "observed enemy knowledge never enters the own-team view");
        assertThrows(IllegalArgumentException.class, () -> sim.recordObservedHazards(t.id(),
                sim.hazardKnowledgeOf(t.id()).ownTeam()), "facing can only contribute observed entries");
    }

    // ---- bounded belief evidence over plausible routes -------------------------------------

    /** A room whose TOP zone is reached through two symmetric doors (or one, when closed). */
    private static GridMap twoDoors(boolean eastDoorOpen) {
        String doors = eastDoorOpen ? "#.#######.#" : "#.#########";
        return GridMapLoader.load("""
                {"mapId":"doors","cellSize":32,"width":11,"height":9,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["...........","%s","#.........#","#.........#","#.........#","#.........#","#.........#","#.........#","###########"],
                "zoneLegend":{"T":"TOP","R":"ROOM","#":null},
                "zones":["TTTTTTTTTTT","#R#######R#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","#RRRRRRRRR#","###########"]}
                """.formatted(doors));
    }

    @Test void oneCoarseBeliefIsSplitOverPlausibleRoutesWithoutDuplicatingEvidence() {
        for (boolean both : new boolean[]{true, false}) {
            GridMap map = twoDoors(both);
            var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(5, 6)), 0), STEADY);
            var enemy = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(new GridPosition(5, 0)), 0), STEADY);
            var beliefs = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
            beliefs.update(new EnemyBelief(enemy.id(), new ZoneId("TOP"), 0, 0.8, InfoSource.COMM));
            var planner = new GeometryFacingPlanner(map, List.of(player, enemy));
            List<double[]> shares = planner.beliefRouteSharesForTest(player, List.of(player, enemy), beliefs, 0);
            assertEquals(1, shares.size(), "one belief, one bounded route set");
            double total = 0;
            for (double share : shares.get(0)) total += share;
            assertEquals(1.0, total, 1e-9, "a belief's route shares sum to one");
            assertTrue(shares.get(0).length <= GeometryFacingPlanner.MAX_BELIEF_ROUTES);
            double max = planner.evidenceForTest(player, List.of(player, enemy), beliefs, 0).stream()
                    .mapToDouble(Double::doubleValue).max().orElseThrow();
            if (both) {
                assertEquals(2, shares.get(0).length, "two symmetric doors are two plausible routes");
                assertEquals(0.5, shares.get(0)[0], 1e-9);
                assertTrue(max <= 0.8 * 0.5 + 1e-9, "no candidate receives the whole belief: " + max);
            } else {
                assertArrayEquals(new double[]{1.0}, shares.get(0), 1e-9, "a single route carries the whole belief");
                assertTrue(max <= 0.8 + 1e-9 && max > 0.7, "single route: full (bounded) support " + max);
            }
        }
    }

    // ---- identity and diagnostics ------------------------------------------------------------

    @Test void anchorIdsAreStableAtlasCellIdsIncludingAtlasApproaches() {
        GridMap map = room();
        var atlas = io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository.ACTIVE.resolve(map, Optional.empty());
        var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(3, 5)), 0), STEADY);
        var planner = new GeometryFacingPlanner(map, List.of(player));
        var candidates = planner.candidatesFrom(new GridPosition(3, 5));
        for (var candidate : candidates) assertEquals(atlas.cellId(candidate.target()), candidate.anchorId());
        int shared = 0;
        for (var approach : atlas.approaches(atlas.cellId(new GridPosition(3, 5))))
            if (candidates.stream().anyMatch(c -> c.anchorId() == approach.anchorId())) shared++;
        assertTrue(shared > 0, "static atlas approaches are part of the ranked anchor set");
        assertTrue(candidates.size() <= 24 + io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer.APPROACH_SECTORS,
                "bounded anchor set");
    }

    @Test void readingAttentionDiagnosticsNeverChangesFacing() {
        List<List<Double>> runs = new ArrayList<>();
        for (boolean read : new boolean[]{false, true}) {
            var f = new Fixture(room());
            var t = f.add(1, Side.T, 3, 5, WALK);
            var enemy = f.add(2, Side.CT, 3, 11, 0);
            f.start();
            t.mover().followPath(row(5, 3, 13));
            List<Double> facings = new ArrayList<>();
            for (int i = 0; i < 60; i++) {
                if (i == 10) f.report(t, enemy.id(), "NORTH", 0.8);
                f.tick();
                if (read) {
                    var snapshot = f.facing.attentionSnapshot(t.id()).orElseThrow();
                    assertTrue(snapshot.terms().size() <= SpatialSnapshot.MAX_DETAILS);
                    assertFalse(snapshot.decision().isBlank());
                    f.facing.hazardKnowledge(t.id());
                }
                facings.add(f.facing(t));
            }
            facings.add(f.sim.rng().nextDouble());
            runs.add(facings);
        }
        assertEquals(runs.get(0), runs.get(1), "diagnostic reads neither change facing nor consume RNG");
    }
}
