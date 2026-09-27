package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.TacticalAction;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * An immutable, bounded, read-only diagnostic view of one player's spatial state at one
 * tick (roadmap 2.1 §A). Produced on demand by {@link Engine#spatialSnapshots()} — never
 * retained per tick by the engine itself, never consulted by decision code, and never a
 * source of RNG consumption. {@link SpatialDiagnostics#text(SpatialSnapshot)} and a
 * viewer overlay are its only intended consumers.
 *
 * <p>Since §2.1-C, {@link #candidates()} and {@link #review()} carry the player's most
 * recent spatial destination review exactly as it was computed and cached alongside the
 * real decision (candidates, normalized score terms, evidence, rejection/switch labels,
 * route-query counters and any objective-deadline override). Reading them never
 * rescores. Both stay empty for a player who has not yet had a spatial review.
 *
 * @param tick                   the tick this snapshot was read at
 * @param player                 the observed player's identity
 * @param side                   the observed player's side
 * @param alive                  whether the player is alive at this tick
 * @param position               the player's current continuous position
 * @param action                 the currently committed tactical action, absent before
 *                                one has been chosen
 * @param destination            the mover's current path destination, absent if not moving
 * @param route                  the mover's remaining route, oldest-first, bounded to
 *                                {@link #MAX_ROUTE_CELLS} entries — a preview, not
 *                                necessarily the whole remaining path
 * @param remainingWaypointCount the mover's actual full remaining waypoint count, which
 *                                may exceed {@code route.size()} when the route is
 *                                truncated by the bound above
 * @param facingDegrees          current facing, clockwise degrees from east
 * @param attentionZone          the action's coarse tactical zone intent, if any
 * @param attentionAnchor        the geometry-based facing planner's currently retained
 *                                approach anchor cell, if one has been selected yet
 * @param candidates             the latest spatial review's scored destination candidates,
 *                                best-first, bounded to {@link #MAX_CANDIDATES} entries;
 *                                empty before the player's first spatial review
 * @param review                 the latest spatial review's summary, absent before the
 *                                player's first spatial review
 */
public record SpatialSnapshot(
        int tick,
        PlayerId player,
        Side side,
        boolean alive,
        Position position,
        Optional<TacticalAction> action,
        Optional<GridPosition> destination,
        List<GridPosition> route,
        int remainingWaypointCount,
        double facingDegrees,
        Optional<ZoneId> attentionZone,
        Optional<GridPosition> attentionAnchor,
        List<Candidate> candidates,
        Optional<Review> review) {

    /** Creates a snapshot without a spatial review summary — the pre-§2.1-C shape, kept
     *  so producers with nothing to review (and older callers) stay source-compatible.
     * @param tick                   see the record components
     * @param player                 see the record components
     * @param side                   see the record components
     * @param alive                  see the record components
     * @param position               see the record components
     * @param action                 see the record components
     * @param destination            see the record components
     * @param route                  see the record components
     * @param remainingWaypointCount see the record components
     * @param facingDegrees          see the record components
     * @param attentionZone          see the record components
     * @param attentionAnchor        see the record components
     * @param candidates             see the record components
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if a bounded collection exceeds its declared limit
     */
    public SpatialSnapshot(int tick, PlayerId player, Side side, boolean alive, Position position,
            Optional<TacticalAction> action, Optional<GridPosition> destination, List<GridPosition> route,
            int remainingWaypointCount, double facingDegrees, Optional<ZoneId> attentionZone,
            Optional<GridPosition> attentionAnchor, List<Candidate> candidates) {
        this(tick, player, side, alive, position, action, destination, route, remainingWaypointCount, facingDegrees,
                attentionZone, attentionAnchor, candidates, Optional.empty());
    }

    /** Upper bound on {@link #route()}'s retained preview length. */
    public static final int MAX_ROUTE_CELLS = 128;
    /** Upper bound on {@link #candidates()}'s retained size. */
    public static final int MAX_CANDIDATES = 32;
    /** Upper bound on a {@link Candidate}'s combined score-term and evidence entries. */
    public static final int MAX_DETAILS = 16;

    /** Validates and defensively copies this snapshot's collections.
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if a bounded collection exceeds its declared limit
     */
    public SpatialSnapshot {
        Objects.requireNonNull(player, "player"); Objects.requireNonNull(side, "side");
        Objects.requireNonNull(position, "position"); Objects.requireNonNull(action, "action");
        Objects.requireNonNull(destination, "destination"); Objects.requireNonNull(route, "route");
        Objects.requireNonNull(attentionZone, "attentionZone"); Objects.requireNonNull(attentionAnchor, "attentionAnchor");
        Objects.requireNonNull(candidates, "candidates"); Objects.requireNonNull(review, "review");
        if (route.size() > MAX_ROUTE_CELLS) throw new IllegalArgumentException("route exceeds MAX_ROUTE_CELLS");
        if (candidates.size() > MAX_CANDIDATES) throw new IllegalArgumentException("candidates exceeds MAX_CANDIDATES");
        route = List.copyOf(route);
        candidates = List.copyOf(candidates);
    }

    /** One considered destination candidate with its score components and evidence,
     * bounded and immutable so a future scorer cannot leak unbounded per-tick detail.
     * @param position the candidate destination cell
     * @param score    the candidate's total normalized score
     * @param terms    named score components contributing to {@code score}, bounded to
     *                 {@link #MAX_DETAILS}
     * @param evidence short evidence labels behind this candidate's evaluation, bounded
     *                 to {@link #MAX_DETAILS}
     * @param label    a short rejection/switch reason, or blank when not applicable
     */
    public record Candidate(GridPosition position, double score, List<ScoreTerm> terms, List<String> evidence, String label) {
        /** Validates and defensively copies this candidate's collections.
         * @throws NullPointerException if any argument is null
         * @throws IllegalArgumentException if {@code score} is not finite, or either
         *         collection exceeds {@link #MAX_DETAILS}
         */
        public Candidate {
            Objects.requireNonNull(position, "position"); Objects.requireNonNull(terms, "terms");
            Objects.requireNonNull(evidence, "evidence"); Objects.requireNonNull(label, "label");
            if (!Double.isFinite(score)) throw new IllegalArgumentException("score must be finite");
            if (terms.size() > MAX_DETAILS) throw new IllegalArgumentException("terms exceeds MAX_DETAILS");
            if (evidence.size() > MAX_DETAILS) throw new IllegalArgumentException("evidence exceeds MAX_DETAILS");
            terms = List.copyOf(terms);
            evidence = List.copyOf(evidence);
        }
    }

    /** Immutable summary of one spatial destination review (roadmap §2.1-C), cached when
     * the real decision was made — never recomputed on read.
     * @param tick                the tick the review ran
     * @param key                 the reviewed commitment key: profile, zone and public
     *                            objective version (planted bomb cell or {@code -1})
     * @param selected            the committed destination, absent if the review stopped
     *                            without a legal routed destination
     * @param decision            the commitment decision/switch reason (e.g. {@code
     *                            "new"}, {@code "kept:within-margin"}, {@code
     *                            "switched:margin-exceeded"}, {@code "fallback:first-reachable"})
     * @param routeQueries        detailed A* route queries spent by this player's review
     *                            tick, at most four in total including the fallback
     * @param refusedRouteQueries route queries refused because that budget was exhausted
     * @param inspectedEntries    bounded discovery index entries inspected (at most 128)
     * @param candidateCount      candidates scored (at most {@link #MAX_CANDIDATES})
     * @param fallbackReason      discovery's fallback reason, blank when not needed
     * @param threat              the permitted-information threat reference label used
     *                            by directional terms (e.g. {@code "static:enemy-spawn"})
     * @param objectiveOverride   the objective-deadline override trace from the action
     *                            review this tick, recorded separately from ordinary
     *                            scores, or blank when none applied
     */
    public record Review(int tick, String key, Optional<GridPosition> selected, String decision, int routeQueries,
            int refusedRouteQueries, int inspectedEntries, int candidateCount, String fallbackReason, String threat,
            String objectiveOverride) {
        /** Validates this summary.
         * @throws NullPointerException if any reference argument is null
         * @throws IllegalArgumentException if a counter is negative or {@code
         *         candidateCount} exceeds {@link #MAX_CANDIDATES}
         */
        public Review {
            Objects.requireNonNull(key, "key"); Objects.requireNonNull(selected, "selected");
            Objects.requireNonNull(decision, "decision"); Objects.requireNonNull(fallbackReason, "fallbackReason");
            Objects.requireNonNull(threat, "threat"); Objects.requireNonNull(objectiveOverride, "objectiveOverride");
            if (routeQueries < 0 || refusedRouteQueries < 0 || inspectedEntries < 0 || candidateCount < 0)
                throw new IllegalArgumentException("counters must be nonnegative");
            if (candidateCount > MAX_CANDIDATES) throw new IllegalArgumentException("candidateCount exceeds MAX_CANDIDATES");
        }
    }

    /** One named, finite score component contributing to a {@link Candidate}'s total.
     * @param label short component name
     * @param value the component's signed contribution
     */
    public record ScoreTerm(String label, double value) {
        /** Validates this term.
         * @throws NullPointerException if {@code label} is null
         * @throws IllegalArgumentException if {@code value} is not finite
         */
        public ScoreTerm {
            Objects.requireNonNull(label, "label");
            if (!Double.isFinite(value)) throw new IllegalArgumentException("value must be finite");
        }
    }
}
