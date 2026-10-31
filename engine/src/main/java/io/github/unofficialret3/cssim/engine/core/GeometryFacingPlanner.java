package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.map.analysis.Approach;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import java.util.*;

/**
 * Package-private geometry and attention policy used only by the production facing
 * decorator (roadmap §2.1-E).
 *
 * <p><b>Candidates.</b> A bounded set of gaze anchors per observer cell: the nearest
 * local visibility boundary (corner) per angular bin, plus the static atlas's directional
 * {@link Approach} anchors ({@link SpatialAtlas#approaches}) — the same approach features
 * position evaluation scores — inside {@link #HORIZON_CELLS}. Candidates are static and
 * cached per cell; they are ranked per situation, never stored as one best direction.
 *
 * <p><b>Identity.</b> An attention anchor is a stable world-cell ID (row-major, equal to
 * {@link SpatialAtlas#cellId}), not an observer-relative bin. A retained anchor survives
 * the observer changing cells while its static geometry stays valid (in range and
 * statically visible from the new cell) and is then protected by the switch margin;
 * the dwell lock and its strong-evidence interrupt keep their pre-§2.1-E scope (the cell
 * the anchor was selected from). The interrupt reads a belief's strength along its most
 * plausible route, not its shared route evidence (see {@link Choice}). Observation credit
 * is kept per anchor across cells.
 *
 * <p><b>Information.</b> Inputs are static geometry, the player's own committed route
 * (its mover's remaining path — the route policy's actual output), coarse tactical zone
 * intent, decayed beliefs, previous-tick facings and the player's permitted {@link
 * HazardKnowledge}. Live dynamic blockers are used only for authoritative observation
 * credit and teammate coverage; smoke preference reads {@code HazardKnowledge} only.
 * No enemy position, no RNG.
 */
final class GeometryFacingPlanner {
    /** Local computation horizon; it never limits actual detection. */
    static final int HORIZON_CELLS = 18;
    private static final int ANGULAR_BINS = 24;
    /** Prevents stationary players from oscillating between similarly useful approaches.
     * As before §2.1-E, the dwell lock protects an anchor only while the observer stays in
     * the cell it was selected from; after moving, a retained anchor keeps its identity
     * but is protected by {@link #SWITCH_MARGIN} alone. (Measured before adoption: keeping
     * the lock across movement blocked newly better angles for moving players and raised
     * active-map back-turn kills; see docs/j/spatial-2-1/task-5-facing/.) */
    static final int MIN_DWELL_TICKS = 12;
    private static final double SWITCH_MARGIN = 0.20;
    /** Threshold on a candidate's belief <em>strength</em> (not its shared, scored evidence)
     * above which the best candidate may interrupt the dwell lock; see {@link Choice}. */
    private static final double STRONG_EVIDENCE = 0.70;
    /** Placeholder discount (roadmap FACING-prework.md §8) for a candidate the player
     * <em>knows</em> is hidden behind smoke rather than static geometry — bigger than
     * {@link #TEAMMATE_COVERAGE_BONUS} because "I cannot see this" is a harder fact than
     * "someone else might be watching it," but still small enough that strong belief
     * evidence for that approach can outweigh it. Since §2.1-E it reads only the player's
     * permitted {@link HazardKnowledge}, never live smoke the player has not observed. */
    private static final double SMOKE_DISCOUNT = 0.35;
    private static final double TEAMMATE_COVERAGE_BONUS = 0.30;
    /** Observation older than this no longer lowers an anchor's "unchecked" term. */
    private static final int UNCHECKED_HORIZON_TICKS = 100;
    /** Per-player observation memory size above which saturated entries are pruned. */
    private static final int OBSERVATION_MEMORY_LIMIT = 64;
    /** Bounded look-ahead into the player's own committed route. */
    static final int ROUTE_PREVIEW_CELLS = 24;
    /** An anchor this close to the observer is no longer an approach worth watching. */
    private static final double MIN_ANCHOR_CELLS = 1.5;
    /** At most this many plausible routes represent one coarse enemy belief. */
    static final int MAX_BELIEF_ROUTES = 3;
    /** Plausible routes closer than this in bearing are one route, not two. */
    private static final double BELIEF_ROUTE_SEPARATION_DEGREES = 45.0;
    /** A route through an anchor is plausible if at most this much (and at least {@link
     * #BELIEF_ROUTE_MIN_SLACK_CELLS}) longer than the shortest, as a fraction of it. */
    private static final double BELIEF_ROUTE_SLACK_FRACTION = 0.25;
    private static final double BELIEF_ROUTE_MIN_SLACK_CELLS = 4.0;
    private static final int NO_ANCHOR = -1;

    /** One static, procedurally-derived gaze anchor that can be watched from an observer cell.
     * @param target             the anchor cell
     * @param anchorId           its stable world-cell ID ({@code y * width + x})
     * @param angularBin         its observer-relative bin, used only for stable ordering/ties
     * @param visibilityBoundary whether it borders walkable cells hidden from the observer
     * @param distanceCells      straight-line distance from the observer, in cells */
    record Candidate(GridPosition target, int anchorId, int angularBin, boolean visibilityBoundary, double distanceCells) { }

    /** Mutable per-player attention is bounded and discarded with the round. */
    private static final class Attention {
        private int anchorId = NO_ANCHOR;
        private int selectedTick = Integer.MIN_VALUE / 2;
        /** The observer cell the anchor was selected from; the dwell lock applies only there. */
        private GridPosition selectedCell;
        /** Anchor ID → last tick it was actually observed; pruned once saturated. */
        private final Map<Integer, Integer> lastObserved = new LinkedHashMap<>();
        // Route-preview cache: recomputed only when the observer cell or route changes.
        private GridPosition previewObserver;
        private GridPosition previewNext;
        private int previewRemaining = -1;
        private GridPosition previewCorner;
        // Latest decision, kept as immutable references and packaged only when read.
        private int decisionTick = -1;
        private String decision = "";
        private Choice chosen;
        private String intentSource = "none";
        private int candidateCount;
        private HazardKnowledge knowledge = HazardKnowledge.NONE;
    }

    /** One coarse belief's bounded plausible approach routes; shares sum to one, so the
     * belief's total evidence never exceeds its confidence however many anchors align. */
    private record BeliefRoutes(PlayerId enemy, ZoneId zone, double confidence, double[] bearings, double[] shares) { }

    /** Scored choice keeps its components for diagnostics. {@code evidence} is the shared,
     * scored term: {@code confidence * share * alignment}, so one belief's total never exceeds
     * its confidence. {@code strength} is what the dwell interrupt reads: {@code confidence *
     * (share / largest share) * alignment} — the belief's own strength along this route,
     * relative to its most plausible route rather than divided among its routes. It is a
     * gate on the already-ranked best candidate, never added to any score, so it cannot
     * count a belief twice; without it, splitting a belief over two or more separated routes
     * (each share at most 1/1.5) would put the interrupt permanently out of reach. */
    private record Choice(Candidate candidate, double score, double evidence, double strength, double geometry,
                          double intent, double unchecked, double covered, double turnCost, double smokeDiscount,
                          BeliefRoutes evidenceFrom, int evidenceRoute) { }

    /** Dijkstra entry has an explicit stable order; stale entries are discarded. */
    private record RouteNode(int x, int y, double distance) { }

    private final GridMap map;
    private final StaticSightBlocker staticBlocker;
    private final List<SightBlocker> staticOnly;
    private SpatialAtlas atlas;
    private final Map<GridPosition, List<Candidate>> candidateCache = new LinkedHashMap<>();
    private final Map<ZoneId, double[][]> routeDistanceCache = new LinkedHashMap<>();
    private final Map<PlayerId, Attention> attention = new LinkedHashMap<>();

    /** Internal planner is constructed once for one round and immutable map. */
    GeometryFacingPlanner(GridMap map, List<Player> players) {
        this.map = map;
        staticBlocker = new StaticSightBlocker(map);
        staticOnly = List.of(staticBlocker);
        for (Player player : players) attention.put(player.id(), new Attention());
    }

    /** Selects a desired facing without receiving any enemy's hidden live position.
     * {@code liveBlockers} is this tick's real sight state and is used only for judging
     * <em>actual</em> current visibility (observation credit and teammate coverage);
     * {@code knowledge} is the player's permitted hazard knowledge and is the only input
     * to smoke preference. Candidate geometry itself stays static-only and cached. */
    double desiredFacing(Player player, List<Player> players, BeliefState beliefs,
                         Optional<ZoneId> intent, Map<PlayerId, Double> facings,
                         int now, double fallback,
                         List<SightBlocker> liveBlockers, HazardKnowledge knowledge) {
        Position origin = player.mover().position();
        GridPosition observer = map.gridPositionOf(origin);
        List<Candidate> candidates = candidatesFrom(observer);
        if (candidates.isEmpty()) return fallback;
        Attention current = attention.get(player.id());
        boolean dropped = false;
        Candidate retainedCandidate = null;
        if (current.anchorId != NO_ANCHOR) {
            retainedCandidate = retained(current.anchorId, observer, candidates);
            if (retainedCandidate == null) {
                current.anchorId = NO_ANCHOR;
                dropped = true;
            }
        }
        if (!player.isFullyBlind(now)) {
            SightCone cone = new SightCone(facings.get(player.id()), 90);
            for (Candidate candidate : candidates) credit(current, cone, origin, candidate, liveBlockers, now);
            if (retainedCandidate != null && !candidates.contains(retainedCandidate))
                credit(current, cone, origin, retainedCandidate, liveBlockers, now);
        }
        forgetSaturatedObservations(current, now);

        Optional<Double> routeBearing = routePreviewBearing(player, observer, origin, current);
        Optional<Double> intentBearing = routeBearing.isPresent() ? routeBearing
                : intent.flatMap(zone -> routeBearing(observer, zone));
        String intentSource = routeBearing.isPresent() ? "route" : intentBearing.isPresent() ? "zone" : "none";
        List<BeliefRoutes> evidence = beliefRoutes(player, players, beliefs, observer, origin, candidates, now);
        List<SightBlocker> preference = knowledge.smokes().isEmpty() ? null : knowledge.preferenceBlockers(staticBlocker);

        Choice best = null;
        for (Candidate candidate : candidates) {
            Choice choice = score(player, players, evidence, intentBearing, facings, observer, candidate, current, now,
                    liveBlockers, preference);
            if (best == null || choice.score() > best.score() + 1e-12
                    || Math.abs(choice.score() - best.score()) <= 1e-12 && precedes(candidate, best.candidate()))
                best = choice;
        }
        Choice retained = retainedCandidate == null ? null
                : score(player, players, evidence, intentBearing, facings, observer, retainedCandidate, current, now,
                        liveBlockers, preference);
        boolean dwell = retained != null && now - current.selectedTick < MIN_DWELL_TICKS
                && observer.equals(current.selectedCell);
        boolean keep = retained != null && (dwell && best.strength() < STRONG_EVIDENCE
                || best.score() < retained.score() + SWITCH_MARGIN);
        Choice chosen = keep ? retained : best;
        String decision;
        if (keep) {
            decision = dwell && best.score() >= retained.score() + SWITCH_MARGIN ? "kept:dwell" : "kept:within-margin";
        } else if (retained != null) {
            decision = dwell ? "switched:strong-evidence" : "switched:margin-exceeded";
        } else {
            decision = dropped ? "switched:anchor-invalid" : "new";
        }
        if (!keep) {
            current.anchorId = chosen.candidate().anchorId();
            current.selectedTick = now;
            current.selectedCell = observer;
        }
        current.decisionTick = now;
        current.decision = decision;
        current.chosen = chosen;
        current.intentSource = intentSource;
        current.candidateCount = candidates.size();
        current.knowledge = knowledge;
        return bearing(origin, map.cellCenter(chosen.candidate().target()));
    }

    /** Stable order for exact score ties: angular bin, then anchor ID. */
    private static boolean precedes(Candidate a, Candidate b) {
        return a.angularBin() < b.angularBin() || a.angularBin() == b.angularBin() && a.anchorId() < b.anchorId();
    }

    /** Actual cone/LOS observation against the authoritative live blockers. */
    private void credit(Attention current, SightCone cone, Position origin, Candidate candidate,
                        List<SightBlocker> liveBlockers, int now) {
        if (cone.isVisible(map, origin, map.cellCenter(candidate.target()), liveBlockers))
            current.lastObserved.put(candidate.anchorId(), now);
    }

    /** Bounds observation memory: saturated entries score exactly like absent ones. */
    private static void forgetSaturatedObservations(Attention current, int now) {
        if (current.lastObserved.size() <= OBSERVATION_MEMORY_LIMIT) return;
        current.lastObserved.values().removeIf(tick -> now - tick >= UNCHECKED_HORIZON_TICKS);
    }

    /** The retained anchor as a candidate from {@code observer}, or null if its static
     * geometry no longer makes it a valid approach from here. */
    private Candidate retained(int anchorId, GridPosition observer, List<Candidate> candidates) {
        for (Candidate candidate : candidates) if (candidate.anchorId() == anchorId) return candidate;
        GridPosition cell = new GridPosition(anchorId % map.width(), anchorId / map.width());
        double distance = distance(observer, cell);
        if (distance < MIN_ANCHOR_CELLS || distance > SpatialAtlasComputer.APPROACH_MAX_RANGE_CELLS
                || !LineOfSight.isVisible(observer, cell, staticOnly)) return null;
        boolean corner = false;
        for (int[] delta : CARDINAL) {
            int x = cell.x() + delta[0], y = cell.y() + delta[1];
            if (x < 0 || x >= map.width() || y < 0 || y >= map.height() || !map.cellAt(x, y).walkable()) continue;
            if (!LineOfSight.isVisible(observer, new GridPosition(x, y), staticOnly)) { corner = true; break; }
        }
        return candidate(observer, cell, corner);
    }

    /** Separately logged terms are exposed through {@link #attentionSnapshot}. */
    private Choice score(Player player, List<Player> players, List<BeliefRoutes> evidenceRoutes,
                         Optional<Double> intentBearing, Map<PlayerId, Double> facings,
                         GridPosition observer, Candidate candidate, Attention current, int now,
                         List<SightBlocker> liveBlockers, List<SightBlocker> preference) {
        Position origin = player.mover().position();
        double bearing = bearing(origin, map.cellCenter(candidate.target()));
        double evidence = 0.0, strength = 0.0;
        BeliefRoutes from = null;
        int route = -1;
        for (BeliefRoutes belief : evidenceRoutes) {
            double largest = 0.0;
            for (double share : belief.shares()) largest = Math.max(largest, share);
            for (int i = 0; i < belief.bearings().length; i++) {
                double aligned = belief.confidence() * alignment(bearing, belief.bearings()[i]);
                double support = aligned * belief.shares()[i];
                if (support > evidence) { evidence = support; from = belief; route = i; }
                strength = Math.max(strength, aligned * belief.shares()[i] / largest);
            }
        }
        double geometry = (candidate.visibilityBoundary() ? 0.55 : 0.25)
                + 0.20 * Math.min(1.0, candidate.distanceCells() / HORIZON_CELLS);
        double intent = intentBearing.map(value -> 0.75 * alignment(bearing, value)).orElse(0.0);
        double covered = teammateCovers(player, players, candidate, facings, liveBlockers, now)
                ? TEAMMATE_COVERAGE_BONUS : 0.0;
        double turnCost = 0.15 * angularDistance(facings.get(player.id()), bearing) / 180.0;
        boolean smoked = preference != null && smoked(observer, candidate.target(), preference);
        Integer observed = current.lastObserved.get(candidate.anchorId());
        double unchecked = smoked ? 0.0 : observed == null ? 0.15
                : 0.15 * Math.min(1.0, (now - observed) / (double) UNCHECKED_HORIZON_TICKS);
        double smokeDiscount = smoked ? SMOKE_DISCOUNT : 0.0;
        return new Choice(candidate, geometry + 1.75 * evidence + intent + unchecked
                - covered - turnCost - smokeDiscount, evidence, strength, geometry, intent, unchecked, covered,
                turnCost, smokeDiscount, from, route);
    }

    /** {@code target} is visible under static geometry alone but not under {@code
     * blockers} (static geometry plus the smokes being asked about) — i.e. hidden behind
     * smoke rather than a wall (roadmap FACING-prework.md §8). Scoring passes only the
     * player's permitted {@link HazardKnowledge#preferenceBlockers}; this helper itself
     * is agnostic. Ignores facing/FOV entirely, same as candidate generation. */
    private boolean smoked(GridPosition observer, GridPosition target, List<SightBlocker> blockers) {
        return LineOfSight.isVisible(observer, target, staticOnly)
                && !LineOfSight.isVisible(observer, target, blockers);
    }

    /**
     * Distributes each coarse enemy belief over at most {@link #MAX_BELIEF_ROUTES}
     * plausible approach routes. A candidate anchor lies on a plausible route from the
     * believed zone when walking zone→anchor→observer is at most a bounded slack longer
     * than the shortest static route; corner (visibility-boundary) anchors are preferred,
     * since that is where an enemy walking in from unseen space appears, and open anchors
     * are used only when no corner qualifies. Anchors closer in bearing than {@link
     * #BELIEF_ROUTE_SEPARATION_DEGREES} to an already chosen route are the same route.
     * Route shares are normalized to one, so one belief never counts more than once and
     * a shortest path is not treated as certainty. Falls back to the single shortest-path
     * direction when no candidate anchor lies on a plausible route. Beliefs are read in
     * stable roster order; hidden enemy positions are never consulted.
     */
    private List<BeliefRoutes> beliefRoutes(Player player, List<Player> players, BeliefState beliefs,
                                            GridPosition observer, Position origin, List<Candidate> candidates, int now) {
        List<BeliefRoutes> result = new ArrayList<>();
        for (Player enemy : players) {
            if (enemy.side() == player.side()) continue;
            EnemyBelief belief = beliefs.beliefAbout(enemy.id()).orElse(null);
            if (belief == null) continue;
            double confidence = BeliefState.decayedConfidence(belief, now, player.attributes().gameSense());
            if (!(confidence > 0)) continue;
            double[][] distances = routeDistanceCache.computeIfAbsent(belief.lastKnownZone(), this::buildDistanceField);
            double shortest = distances[observer.y()][observer.x()];
            if (!Double.isFinite(shortest) || shortest == 0) continue;
            double slack = Math.max(BELIEF_ROUTE_MIN_SLACK_CELLS, BELIEF_ROUTE_SLACK_FRACTION * shortest);
            List<Candidate> plausible = new ArrayList<>();
            List<Double> weights = new ArrayList<>();
            // An enemy walking in from an unseen zone first appears at a visibility boundary,
            // so corners are the route anchors; open anchors only when no corner qualifies.
            for (boolean cornersOnly : new boolean[]{true, false}) {
                for (Candidate candidate : candidates) {
                    if (cornersOnly && !candidate.visibilityBoundary()) continue;
                    double viaAnchor = distances[candidate.target().y()][candidate.target().x()];
                    if (!Double.isFinite(viaAnchor) || viaAnchor >= shortest) continue;
                    double excess = Math.max(0.0, viaAnchor + candidate.distanceCells() - shortest);
                    if (excess > slack) continue;
                    plausible.add(candidate);
                    weights.add(1.0 - 0.5 * excess / slack);
                }
                if (!plausible.isEmpty()) break;
            }
            double[] bearings = new double[MAX_BELIEF_ROUTES];
            double[] raw = new double[MAX_BELIEF_ROUTES];
            int count = 0;
            boolean[] taken = new boolean[plausible.size()];
            while (count < MAX_BELIEF_ROUTES) {
                int pick = -1;
                for (int i = 0; i < plausible.size(); i++) {
                    if (taken[i]) continue;
                    if (pick < 0 || weights.get(i) > weights.get(pick) + 1e-12
                            || Math.abs(weights.get(i) - weights.get(pick)) <= 1e-12
                            && plausible.get(i).anchorId() < plausible.get(pick).anchorId()) pick = i;
                }
                if (pick < 0) break;
                taken[pick] = true;
                double pickBearing = bearing(origin, map.cellCenter(plausible.get(pick).target()));
                boolean separate = true;
                for (int k = 0; k < count; k++)
                    if (angularDistance(bearings[k], pickBearing) < BELIEF_ROUTE_SEPARATION_DEGREES) { separate = false; break; }
                if (!separate) continue;
                bearings[count] = pickBearing;
                raw[count] = weights.get(pick);
                count++;
            }
            if (count == 0) {
                Optional<Double> shortestBearing = routeBearing(observer, belief.lastKnownZone());
                if (shortestBearing.isEmpty()) continue;
                bearings[0] = shortestBearing.get();
                raw[0] = 1.0;
                count = 1;
            }
            double total = 0.0;
            for (int k = 0; k < count; k++) total += raw[k];
            double[] shares = new double[count];
            for (int k = 0; k < count; k++) shares[k] = raw[k] / total;
            result.add(new BeliefRoutes(enemy.id(), belief.lastKnownZone(), confidence,
                    Arrays.copyOf(bearings, count), shares));
        }
        return result;
    }

    /**
     * The bearing of the player's own committed route's next corner: the farthest
     * waypoint, within {@link #ROUTE_PREVIEW_CELLS} and {@link #HORIZON_CELLS}, up to which
     * the whole remaining route stays statically visible from the observer — where the
     * route turns out of sight. Reads the mover's actual remaining path (the route policy's
     * committed output); plans nothing. Empty when the player is not following a route.
     */
    private Optional<Double> routePreviewBearing(Player player, GridPosition observer, Position origin,
                                                 Attention current) {
        Mover mover = player.mover();
        int remaining = mover.remainingWaypointCount();
        if (remaining == 0) return Optional.empty();
        GridPosition next = mover.remainingRoute(1).get(0);
        if (!observer.equals(current.previewObserver) || !next.equals(current.previewNext)
                || remaining != current.previewRemaining) {
            current.previewObserver = observer;
            current.previewNext = next;
            current.previewRemaining = remaining;
            GridPosition corner = null;
            for (GridPosition waypoint : mover.remainingRoute(ROUTE_PREVIEW_CELLS)) {
                if (waypoint.equals(observer)) continue;
                if (distance(observer, waypoint) > HORIZON_CELLS
                        || !LineOfSight.isVisible(observer, waypoint, staticOnly)) break;
                corner = waypoint;
            }
            current.previewCorner = corner == null && !next.equals(observer) ? next : corner;
        }
        return current.previewCorner == null ? Optional.empty()
                : Optional.of(bearing(origin, map.cellCenter(current.previewCorner)));
    }

    /** Previous-facing snapshot prevents same-tick coordination leaks. A fully blind
     * teammate (roadmap H2) provides no real coverage, same as blind self gets no
     * observation credit above. Live blockers here model the teammate's own actual
     * observation (authoritative, like observation credit), not a preference input. */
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
        return current == null || current.anchorId == NO_ANCHOR ? Optional.empty()
                : Optional.of(new GridPosition(current.anchorId % map.width(), current.anchorId / map.width()));
    }

    /** Packages the latest attention decision's stored components into an immutable
     * diagnostic snapshot, without rescoring or RNG — consulted only by {@link
     * KnowledgeBasedFacing#attentionSnapshot(PlayerId)}.
     * @param id round player
     * @return the latest decision, absent before the player's first geometry review
     */
    Optional<SpatialSnapshot.Attention> attentionSnapshot(PlayerId id) {
        Attention current = attention.get(id);
        if (current == null || current.chosen == null) return Optional.empty();
        Choice chosen = current.chosen;
        List<SpatialSnapshot.ScoreTerm> terms = List.of(
                new SpatialSnapshot.ScoreTerm("geometry", chosen.geometry()),
                new SpatialSnapshot.ScoreTerm("evidence", 1.75 * chosen.evidence()),
                new SpatialSnapshot.ScoreTerm("intent", chosen.intent()),
                new SpatialSnapshot.ScoreTerm("unchecked", chosen.unchecked()),
                new SpatialSnapshot.ScoreTerm("teammate", -chosen.covered()),
                new SpatialSnapshot.ScoreTerm("turn", -chosen.turnCost()),
                new SpatialSnapshot.ScoreTerm("smoke", -chosen.smokeDiscount()));
        List<String> evidence = new ArrayList<>();
        BeliefRoutes from = chosen.evidenceFrom();
        if (from != null) {
            evidence.add(String.format(Locale.ROOT, "belief:%d@%s conf=%.2f share=%.2f routes=%d",
                    from.enemy().value(), from.zone().value(), from.confidence(), from.shares()[chosen.evidenceRoute()],
                    from.shares().length));
            evidence.add(String.format(Locale.ROOT, "strength=%.2f", chosen.strength()));
        }
        List<String> hazards = new ArrayList<>();
        for (HazardKnowledge.KnownSmoke smoke : current.knowledge.smokes()) {
            if (hazards.size() == SpatialSnapshot.MAX_DETAILS) break;
            hazards.add("smoke#" + smoke.throwId() + " " + smoke.source() + " at=" + smoke.center()
                    + " since=" + smoke.sinceTick() + " until=" + smoke.expiresTick());
        }
        Candidate candidate = chosen.candidate();
        return Optional.of(new SpatialSnapshot.Attention(current.decisionTick, candidate.anchorId(), candidate.target(),
                current.decision, chosen.score(), chosen.evidence(), current.intentSource, current.candidateCount,
                terms, evidence, hazards));
    }

    /** Drops the static-geometry memo caches (candidates per observer cell, zone distance
     * fields) once the round is over. Package-private: only {@link
     * KnowledgeBasedFacing#releaseRoundCaches()} calls it. Both caches are pure functions of
     * the immutable map and atlas, so any later lookup recomputes identical values; attention
     * state and the stored decision diagnostics are kept. Memory only: an ended round stays
     * reachable from its engine, and after the match that pins these caches for as long as
     * the finished session lives. */
    void releaseCaches() {
        candidateCache.clear();
        routeDistanceCache.clear();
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
            if (LineOfSight.isVisible(observer, cell, staticOnly)) {
                visible[y][x] = true;
                if (!cell.equals(observer)) visibleWalkable.add(cell);
            }
        }
        Map<Integer, Candidate> byBin = new LinkedHashMap<>();
        for (GridPosition cell : visibleWalkable) {
            if (isBoundary(cell, visible, minX, maxX, minY, maxY)) putNearestBoundary(byBin, candidate(observer, cell, true));
        }
        List<Candidate> result = new ArrayList<>(byBin.values());
        Set<Integer> present = new LinkedHashSet<>();
        for (Candidate candidate : result) present.add(candidate.anchorId());
        SpatialAtlas atlas = atlas();
        int observerId = atlas.cellId(observer);
        if (observerId >= 0) {
            for (Approach approach : atlas.approaches(observerId)) {
                GridPosition anchor = atlas.cell(approach.anchorId());
                double distance = distance(observer, anchor);
                if (distance < MIN_ANCHOR_CELLS || distance > HORIZON_CELLS || !present.add(approach.anchorId())) continue;
                result.add(candidate(observer, anchor, visible[anchor.y()][anchor.x()]
                        && isBoundary(anchor, visible, minX, maxX, minY, maxY)));
            }
        }
        result.sort(Comparator.comparingInt(Candidate::angularBin).thenComparingInt(Candidate::anchorId));
        return List.copyOf(result);
    }

    /** A visible walkable cell with a walkable, statically hidden cardinal neighbor. */
    private boolean isBoundary(GridPosition cell, boolean[][] visible, int minX, int maxX, int minY, int maxY) {
        for (int[] delta : CARDINAL) {
            int x = cell.x() + delta[0], y = cell.y() + delta[1];
            if (x < minX || x > maxX || y < minY || y > maxY) continue;
            if (map.cellAt(x, y).walkable() && !visible[y][x]) return true;
        }
        return false;
    }

    /** The round's static atlas, resolved lazily through the shared bounded repository
     * (the same immutable instance position evaluation uses for this geometry). */
    private SpatialAtlas atlas() {
        if (atlas == null) atlas = SpatialAtlasRepository.ACTIVE.resolve(map, Optional.empty());
        return atlas;
    }

    /** One boundary candidate per bin: the nearest corner. */
    private static void putNearestBoundary(Map<Integer, Candidate> byBin, Candidate candidate) {
        Candidate old = byBin.get(candidate.angularBin());
        if (old == null || candidate.distanceCells() < old.distanceCells()) byBin.put(candidate.angularBin(), candidate);
    }

    private Candidate candidate(GridPosition observer, GridPosition target, boolean boundary) {
        double angle = Math.toDegrees(StrictMath.atan2(target.y() - observer.y(), target.x() - observer.x()));
        int bin = Math.floorMod((int)Math.floor((normalize(angle) + 180.0) / (360.0 / ANGULAR_BINS)), ANGULAR_BINS);
        return new Candidate(target, target.y() * map.width() + target.x(), bin, boundary, distance(observer, target));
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
    private static final int[][] CARDINAL = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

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

    private static double alignment(double a, double b) { return Math.max(0.0, StrictMath.cos(Math.toRadians(angularDistance(a, b)))); }
    private static double angularDistance(double a, double b) { return Math.abs(normalize(a - b)); }
    private static double distance(GridPosition a, GridPosition b) { return StrictMath.hypot(a.x() - b.x(), a.y() - b.y()); }
    private static double bearing(Position from, Position to) { return Math.toDegrees(StrictMath.atan2(to.y() - from.y(), to.x() - from.x())); }
    private static double normalize(double degrees) {
        double result = degrees % 360.0;
        if (result <= -180.0) result += 360.0;
        if (result > 180.0) result -= 360.0;
        return result;
    }

    // ---- Test-only hooks --------------------------------------------------------------
    // Package-private: only facing tests use these, to check the hazard-awareness and
    // attention terms directly rather than reverse-engineering them from a chosen bearing,
    // same reasoning as RoundSimulator's own test-only hooks.

    /** @return whether {@code target} is smoked from {@code observer} under {@code blockers}, as {@link #score} sees it */
    boolean smokedForTest(GridPosition observer, GridPosition target, List<SightBlocker> blockers) {
        return smoked(observer, target, blockers);
    }

    /** @return the tick {@code candidateTarget} was last actually observed by {@code playerId}, or {@code null} */
    Integer lastObservedForTest(PlayerId playerId, GridPosition candidateTarget) {
        return attention.get(playerId).lastObserved.get(candidateTarget.y() * map.width() + candidateTarget.x());
    }

    /** @return the evidence {@code playerId}'s beliefs give each candidate's bearing from its current cell, in candidate order */
    List<Double> evidenceForTest(Player player, List<Player> players, BeliefState beliefs, int now) {
        GridPosition observer = map.gridPositionOf(player.mover().position());
        List<Candidate> candidates = candidatesFrom(observer);
        List<BeliefRoutes> routes = beliefRoutes(player, players, beliefs, observer, player.mover().position(), candidates, now);
        List<Double> result = new ArrayList<>();
        for (Candidate candidate : candidates) {
            double bearing = bearing(player.mover().position(), map.cellCenter(candidate.target()));
            double evidence = 0.0;
            for (BeliefRoutes belief : routes)
                for (int i = 0; i < belief.bearings().length; i++)
                    evidence = Math.max(evidence, belief.confidence() * belief.shares()[i] * alignment(bearing, belief.bearings()[i]));
            result.add(evidence);
        }
        return result;
    }

    /** @return every candidate's score from the player's current cell exactly as {@link #desiredFacing} would
     *  compute it (without observation credit or any attention update), in candidate order */
    List<Double> scoresForTest(Player player, List<Player> players, BeliefState beliefs, Map<PlayerId, Double> facings,
                               int now, List<SightBlocker> liveBlockers, HazardKnowledge knowledge) {
        GridPosition observer = map.gridPositionOf(player.mover().position());
        List<Candidate> candidates = candidatesFrom(observer);
        Attention current = attention.get(player.id());
        List<BeliefRoutes> evidence = beliefRoutes(player, players, beliefs, observer, player.mover().position(), candidates, now);
        List<SightBlocker> preference = knowledge.smokes().isEmpty() ? null : knowledge.preferenceBlockers(staticBlocker);
        List<Double> result = new ArrayList<>();
        for (Candidate candidate : candidates)
            result.add(score(player, players, evidence, Optional.empty(), facings, observer, candidate, current, now,
                    liveBlockers, preference).score());
        return result;
    }

    /** @return each belief's route-share array for {@code player} at {@code now}, in roster order */
    List<double[]> beliefRouteSharesForTest(Player player, List<Player> players, BeliefState beliefs, int now) {
        GridPosition observer = map.gridPositionOf(player.mover().position());
        List<double[]> result = new ArrayList<>();
        for (BeliefRoutes routes : beliefRoutes(player, players, beliefs, observer, player.mover().position(),
                candidatesFrom(observer), now)) result.add(routes.shares().clone());
        return result;
    }
}
