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
 * <p>Candidate/score-detail fields are legitimately empty until later §2.1 slices (C–E)
 * wire in real position/route scoring; this slice only exposes what is genuinely
 * computed today (committed action, route, facing, attention anchor).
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
 * @param candidates             considered destination candidates with score components,
 *                                bounded to {@link #MAX_CANDIDATES} entries; empty until a
 *                                later slice populates real candidate scoring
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
        List<Candidate> candidates) {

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
        Objects.requireNonNull(candidates, "candidates");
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
