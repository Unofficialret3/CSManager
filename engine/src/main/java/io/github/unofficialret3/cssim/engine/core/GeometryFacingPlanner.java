package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import java.util.*;

/** Package-private geometry and attention policy used only by the production facing decorator. */
final class GeometryFacingPlanner {
    /** Local computation horizon; it never limits actual detection. */
    static final int HORIZON_CELLS = 18;
    private static final int ANGULAR_BINS = 24;
    /** Prevents stationary players from oscillating between similarly useful approaches. */
    static final int MIN_DWELL_TICKS = 12;
    private static final double SWITCH_MARGIN = 0.20;
    private static final double STRONG_EVIDENCE = 0.70;
    /** Placeholder discount (roadmap FACING-prework.md §8) for a candidate currently
     * hidden behind live smoke rather than static geometry — bigger than {@link
     * #TEAMMATE_COVERAGE_BONUS} because "I actually cannot see this" is a harder fact
     * than "someone else might be watching it," but still small enough that strong
     * belief evidence for that approach can outweigh it. */
    private static final double SMOKE_DISCOUNT = 0.35;
    /** Placeholder discount (roadmap FACING-prework.md §8) for a candidate whose
     * approach currently burns — real players rarely walk through active fire, so it's
     * a softer, purely-relevance discount, not a visibility one (molotov never blocks
     * sight; see {@code MolotovFire}'s own Javadoc). */
    private static final double FIRE_DISCOUNT = 0.20;
    private static final double TEAMMATE_COVERAGE_BONUS = 0.30;

    /** One static, procedurally-derived area that can be watched from an observer cell. */
    record Candidate(GridPosition target, int angularBin, boolean visibilityBoundary, double distanceCells) { }
    /** Mutable per-player attention is bounded and discarded with the round. */
    private static final class Attention {
        private GridPosition observerCell;
        private GridPosition target;
        private int selectedTick = Integer.MIN_VALUE / 2;
        private final Map<GridPosition, Integer> lastObserved = new LinkedHashMap<>();
    }
    /** Scored choice keeps evidence separate so strong reports can interrupt dwell. */
    private record Choice(Candidate candidate, double score, double evidence) { }
    /** Dijkstra entry has an explicit stable order; stale entries are discarded. */
    private record RouteNode(int x, int y, double distance) { }

    private final GridMap map;
    private final StaticSightBlocker staticBlocker;
    private final Map<GridPosition, List<Candidate>> candidateCache = new LinkedHashMap<>();
    private final Map<ZoneId, double[][]> routeDistanceCache = new LinkedHashMap<>();
    private final Map<PlayerId, Attention> attention = new LinkedHashMap<>();

    /** Internal planner is constructed once for one round and immutable map. */
    GeometryFacingPlanner(GridMap map, List<Player> players) {
        this.map = map;
        staticBlocker = new StaticSightBlocker(map);
        for (Player player : players) attention.put(player.id(), new Attention());
    }

    /** Selects a desired facing without receiving any enemy's hidden live position.
     * {@code liveBlockers} and {@code activeHazards} are this tick's real dynamic
     * state (roadmap FACING-prework.md §8: smoke and molotov) — {@code liveBlockers}
     * is only used for judging *actual* current visibility (observation credit,
     * teammate coverage, smoke deprioritization), never for candidate geometry itself,
     * which stays static-only and cached (roadmap §9). */
    double desiredFacing(Player player, List<Player> players, BeliefState beliefs,
                         Optional<ZoneId> intent, Map<PlayerId, Double> facings,
                         int now, double fallback,
                         List<SightBlocker> liveBlockers, List<PathHazard> activeHazards) {
        Position origin = player.mover().position();
        GridPosition observer = map.gridPositionOf(origin);
        List<Candidate> candidates = candidatesFrom(observer);
        if (candidates.isEmpty()) return fallback;
        Attention current = attention.get(player.id());
        if (!player.isFullyBlind(now)) {
            for (Candidate candidate : candidates) {
                Position target = map.cellCenter(candidate.target());
                if (new SightCone(facings.get(player.id()), 90).isVisible(
                        map, origin, target, liveBlockers)) current.lastObserved.put(candidate.target(), now);
            }
        }
        Optional<Double> intentBearing = intent.flatMap(zone -> routeBearing(observer, zone));
        Choice best = null;
        for (Candidate candidate : candidates) {
            Choice choice = score(player, players, beliefs, intentBearing, facings, observer, candidate, current, now,
                    liveBlockers, activeHazards);
            if (best == null || choice.score() > best.score() + 1e-12
                    || Math.abs(choice.score() - best.score()) <= 1e-12
                    && candidate.angularBin() < best.candidate().angularBin()) best = choice;
        }
        if (!observer.equals(current.observerCell)) {
            current.observerCell = observer;
            current.target = null;
            current.lastObserved.clear();
        }
        Choice retained = current.target == null ? null : candidates.stream()
                .filter(candidate -> candidate.target().equals(current.target)).findFirst()
                .map(candidate -> score(player, players, beliefs, intentBearing, facings, observer, candidate, current, now,
                        liveBlockers, activeHazards))
                .orElse(null);
        boolean dwell = retained != null && now - current.selectedTick < MIN_DWELL_TICKS;
        boolean keep = retained != null && (dwell && best.evidence() < STRONG_EVIDENCE
                || best.score() < retained.score() + SWITCH_MARGIN);
        Choice chosen = keep ? retained : best;
        if (!keep) {
            current.target = chosen.candidate().target();
            current.selectedTick = now;
        }
        return bearing(origin, map.cellCenter(chosen.candidate().target()));
    }

    /** Separately logged terms can be exposed later without changing the policy. */
    private Choice score(Player player, List<Player> players, BeliefState beliefs,
                         Optional<Double> intentBearing, Map<PlayerId, Double> facings,
                         GridPosition observer, Candidate candidate, Attention current, int now,
                         List<SightBlocker> liveBlockers, List<PathHazard> activeHazards) {
        Position origin = player.mover().position();
        double bearing = bearing(origin, map.cellCenter(candidate.target()));
        double evidence = evidenceFor(player, players, beliefs, observer, bearing, now);
        double geometry = (candidate.visibilityBoundary() ? 0.55 : 0.25)
                + 0.20 * Math.min(1.0, candidate.distanceCells() / HORIZON_CELLS);
        double intent = intentBearing.map(value -> 0.75 * alignment(bearing, value)).orElse(0.0);
        double covered = teammateCovers(player, players, candidate, facings, liveBlockers, now)
                ? TEAMMATE_COVERAGE_BONUS : 0.0;
        double turnCost = 0.15 * angularDistance(facings.get(player.id()), bearing) / 180.0;
        boolean smoked = smoked(observer, candidate.target(), liveBlockers);
        Integer observed = current.lastObserved.get(candidate.target());
        double unchecked = smoked ? 0.0 : observed == null ? 0.15 : 0.15 * Math.min(1.0, (now - observed) / 100.0);
        double smokeDiscount = smoked ? SMOKE_DISCOUNT : 0.0;
        double fireDiscount = burning(candidate.target(), activeHazards) ? FIRE_DISCOUNT : 0.0;
        return new Choice(candidate, geometry + 1.75 * evidence + intent + unchecked
                - covered - turnCost - smokeDiscount - fireDiscount, evidence);
    }

    /** A candidate's own cell currently costs extra to path through (roadmap H3):
     * treated as a relevance discount, never as blocked sight — molotov isn't a
     * {@link SightBlocker} and this must not touch any visibility computation. */
    private static boolean burning(GridPosition cell, List<PathHazard> activeHazards) {
        for (PathHazard hazard : activeHazards) {
            if (hazard.extraCost(cell) > 0) return true;
        }
        return false;
    }

    /** {@code target} is visible under static geometry alone but not under
     * {@code liveBlockers} — i.e. hidden behind live smoke rather than a wall
     * (roadmap FACING-prework.md §8). Ignores facing/FOV entirely, same as candidate
     * generation itself: this is a property of the candidate, not of which way the
     * player currently looks. */
    private boolean smoked(GridPosition observer, GridPosition target, List<SightBlocker> liveBlockers) {
        return LineOfSight.isVisible(observer, target, List.of(staticBlocker))
                && !LineOfSight.isVisible(observer, target, liveBlockers);
    }

    /** One enemy belief contributes once, by route alignment, never once per opening. */
    private double evidenceFor(Player player, List<Player> players, BeliefState beliefs,
                               GridPosition observer, double candidateBearing, int now) {
        double strongest = 0.0;
        for (Player enemy : players) {
            if (enemy.side() == player.side()) continue;
            EnemyBelief belief = beliefs.beliefAbout(enemy.id()).orElse(null);
            if (belief == null) continue;
            double confidence = BeliefState.decayedConfidence(belief, now, player.attributes().gameSense());
            Optional<Double> route = routeBearing(observer, belief.lastKnownZone());
            if (route.isPresent()) strongest = Math.max(strongest,
                    confidence * alignment(candidateBearing, route.get()));
        }
        return strongest;
    }

    /** Previous-facing snapshot prevents same-tick coordination leaks. A fully blind
     * teammate (roadmap H2) provides no real coverage, same as blind self gets no
     * observation credit above. */
    private boolean teammateCovers(Player player, List<Player> players, Candidate candidate,
                                   Map<PlayerId, Double> facings, List<SightBlocker> liveBlockers, int now) {
        Position target = map.cellCenter(candidate.target());
        for (Player teammate : players) {
            if (teammate == player || !teammate.alive() || teammate.side() != player.side()) continue;
            if (teammate.isFullyBlind(now)) continue;
            if (new SightCone(facings.get(teammate.id()), 90).isVisible(
                    map, teammate.mover().position(), target, liveBlockers)) return true;
        }
        return false;
    }

    /** Returns the currently retained approach anchor cell without rescoring — a
     * read-only diagnostic accessor (roadmap 2.1 §A) consulted only by {@link
     * KnowledgeBasedFacing#attentionAnchor(PlayerId)}. May be empty even for a player
     * with candidates, if no facing review has committed one yet.
     * @param id round player
     * @return the retained attention target cell, if one has been selected
     */
    Optional<GridPosition> attentionAnchor(PlayerId id) {
        Attention current = attention.get(id);
        return current == null ? Optional.empty() : Optional.ofNullable(current.target);
    }

    /** Returns cached static candidates in stable angular order. */
    List<Candidate> candidatesFrom(GridPosition observer) {
        return candidateCache.computeIfAbsent(observer, this::generateCandidates);
    }

    private List<Candidate> generateCandidates(GridPosition observer) {
        boolean[][] visible = new boolean[map.height()][map.width()];
        List<GridPosition> visibleWalkable = new ArrayList<>();
        int minX = Math.max(0, observer.x() - HORIZON_CELLS), maxX = Math.min(map.width() - 1, observer.x() + HORIZON_CELLS);
        int minY = Math.max(0, observer.y() - HORIZON_CELLS), maxY = Math.min(map.height() - 1, observer.y() + HORIZON_CELLS);
        for (int y = minY; y <= maxY; y++) for (int x = minX; x <= maxX; x++) {
            if (!map.cellAt(x, y).walkable()) continue;
            GridPosition cell = new GridPosition(x, y);
            if (distance(observer, cell) > HORIZON_CELLS) continue;
            if (LineOfSight.isVisible(observer, cell, List.of(staticBlocker))) {
                visible[y][x] = true;
                if (!cell.equals(observer)) visibleWalkable.add(cell);
            }
        }
        Map<Integer, Candidate> byBin = new LinkedHashMap<>();
        int[][] cardinal = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (GridPosition cell : visibleWalkable) {
            boolean boundary = false;
            for (int[] delta : cardinal) {
                int x = cell.x() + delta[0], y = cell.y() + delta[1];
                if (x < minX || x > maxX || y < minY || y > maxY) continue;
                if (map.cellAt(x, y).walkable() && !visible[y][x]) { boundary = true; break; }
            }
            if (boundary) putPreferred(byBin, candidate(observer, cell, true));
        }
        for (GridPosition cell : visibleWalkable) putPreferred(byBin, candidate(observer, cell, false));
        return byBin.values().stream().sorted(Comparator.comparingInt(Candidate::angularBin)).toList();
    }

    /** Boundary beats broad; choose nearest corner or farthest broad sample in one bin. */
    private static void putPreferred(Map<Integer, Candidate> byBin, Candidate candidate) {
        Candidate old = byBin.get(candidate.angularBin());
        if (old == null || candidate.visibilityBoundary() && !old.visibilityBoundary()
                || candidate.visibilityBoundary() == old.visibilityBoundary()
                && (candidate.visibilityBoundary() ? candidate.distanceCells() < old.distanceCells()
                : candidate.distanceCells() > old.distanceCells())) byBin.put(candidate.angularBin(), candidate);
    }

    private static Candidate candidate(GridPosition observer, GridPosition target, boolean boundary) {
        double angle = Math.toDegrees(Math.atan2(target.y() - observer.y(), target.x() - observer.x()));
        int bin = Math.floorMod((int)Math.floor((normalize(angle) + 180.0) / (360.0 / ANGULAR_BINS)), ANGULAR_BINS);
        return new Candidate(target, bin, boundary, distance(observer, target));
    }

    /** Reverse distance fields project zone evidence without repeated per-player A* searches. */
    private Optional<Double> routeBearing(GridPosition from, ZoneId zone) {
        double[][] distances = routeDistanceCache.computeIfAbsent(zone, this::buildDistanceField);
        if (!Double.isFinite(distances[from.y()][from.x()]) || distances[from.y()][from.x()] == 0) return Optional.empty();
        GridPosition current = from;
        for (int step = 0; step < 3; step++) {
            GridPosition next = lowerNeighbor(current, distances);
            if (next == null) break;
            current = next;
        }
        return current.equals(from) ? Optional.empty()
                : Optional.of(bearing(map.cellCenter(from), map.cellCenter(current)));
    }

    /** Computes shortest static walking distance from every cell to any cell in one zone. */
    private double[][] buildDistanceField(ZoneId zone) {
        double[][] distances = new double[map.height()][map.width()];
        for (double[] row : distances) Arrays.fill(row, Double.POSITIVE_INFINITY);
        PriorityQueue<RouteNode> open = new PriorityQueue<>(Comparator.comparingDouble(RouteNode::distance)
                .thenComparingInt(RouteNode::y).thenComparingInt(RouteNode::x));
        for (GridPosition cell : map.walkableCellsInZone(zone)) {
            distances[cell.y()][cell.x()] = 0;
            open.add(new RouteNode(cell.x(), cell.y(), 0));
        }
        while (!open.isEmpty()) {
            RouteNode node = open.poll();
            if (node.distance() != distances[node.y()][node.x()]) continue;
            for (int[] delta : DIRECTIONS) {
                int x = node.x() + delta[0], y = node.y() + delta[1];
                if (!legalStep(node.x(), node.y(), x, y)) continue;
                double next = node.distance() + (delta[0] == 0 || delta[1] == 0 ? 1 : Math.sqrt(2));
                if (next < distances[y][x]) {
                    distances[y][x] = next;
                    open.add(new RouteNode(x, y, next));
                }
            }
        }
        return distances;
    }

    private static final int[][] DIRECTIONS = {
            {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}
    };

    /** Stable steepest descent retains all zone cells as equal destinations. */
    private GridPosition lowerNeighbor(GridPosition from, double[][] distances) {
        GridPosition best = null;
        double bestDistance = distances[from.y()][from.x()];
        for (int[] delta : DIRECTIONS) {
            int x = from.x() + delta[0], y = from.y() + delta[1];
            if (!legalStep(from.x(), from.y(), x, y)) continue;
            double candidate = distances[y][x];
            if (candidate < bestDistance - 1e-12 || Math.abs(candidate - bestDistance) <= 1e-12
                    && best != null && (y < best.y() || y == best.y() && x < best.x())) {
                bestDistance = candidate;
                best = new GridPosition(x, y);
            }
        }
        return best;
    }

    private boolean legalStep(int fromX, int fromY, int toX, int toY) {
        if (toX < 0 || toX >= map.width() || toY < 0 || toY >= map.height()
                || !map.cellAt(toX, toY).walkable()) return false;
        int dx = toX - fromX, dy = toY - fromY;
        return dx == 0 || dy == 0 || map.cellAt(fromX + dx, fromY).walkable()
                && map.cellAt(fromX, fromY + dy).walkable();
    }

    private static double alignment(double a, double b) { return Math.max(0.0, Math.cos(Math.toRadians(angularDistance(a, b)))); }
    private static double angularDistance(double a, double b) { return Math.abs(normalize(a - b)); }
    private static double distance(GridPosition a, GridPosition b) { return Math.hypot(a.x() - b.x(), a.y() - b.y()); }
    private static double bearing(Position from, Position to) { return Math.toDegrees(Math.atan2(to.y() - from.y(), to.x() - from.x())); }
    private static double normalize(double degrees) {
        double result = degrees % 360.0;
        if (result <= -180.0) result += 360.0;
        if (result > 180.0) result -= 360.0;
        return result;
    }

    // ---- Test-only hooks --------------------------------------------------------------
    // Package-private: only GeometryFacingPlannerTest/KnowledgeBasedFacingTest use these,
    // to check the H8 hazard-awareness terms directly rather than reverse-engineering them
    // from a chosen bearing, same reasoning as RoundSimulator's own test-only hooks.

    /** @return whether {@code target} is currently smoked from {@code observer}, as {@link #score} sees it */
    boolean smokedForTest(GridPosition observer, GridPosition target, List<SightBlocker> liveBlockers) {
        return smoked(observer, target, liveBlockers);
    }

    /** @return whether {@code target} currently burns, as {@link #score} sees it */
    static boolean burningForTest(GridPosition target, List<PathHazard> activeHazards) {
        return burning(target, activeHazards);
    }

    /** @return the tick {@code candidateTarget} was last actually observed by {@code playerId}, or {@code null} */
    Integer lastObservedForTest(PlayerId playerId, GridPosition candidateTarget) {
        return attention.get(playerId).lastObserved.get(candidateTarget);
    }
}
