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
 * @param routePlan              the latest route-policy plan (roadmap §2.1-D) for this
 *                                player's movement — direct or risk-aware corridor, cost
 *                                breakdown, next-corner preview and selection reason —
 *                                cached when the real movement decision was made; absent
 *                                before the player's first planned route
 * @param attention              the facing planner's latest attention decision (roadmap
 *                                §2.1-E) — anchor, decision/switch reason, score
 *                                components, evidence and permitted known hazards — as
 *                                stored when the real facing decision was made; absent
 *                                before the player's first geometry-based facing review
 *                                or while a visible combat target overrides it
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
        Optional<Review> review,
        Optional<RoutePlan> routePlan,
        Optional<Attention> attention) {

    /** Creates a snapshot without an attention decision — the §2.1-D shape, kept
     *  source-compatible.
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
     * @param review                 see the record components
     * @param routePlan              see the record components
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if a bounded collection exceeds its declared limit
     */
    public SpatialSnapshot(int tick, PlayerId player, Side side, boolean alive, Position position,
            Optional<TacticalAction> action, Optional<GridPosition> destination, List<GridPosition> route,
            int remainingWaypointCount, double facingDegrees, Optional<ZoneId> attentionZone,
            Optional<GridPosition> attentionAnchor, List<Candidate> candidates, Optional<Review> review,
            Optional<RoutePlan> routePlan) {
        this(tick, player, side, alive, position, action, destination, route, remainingWaypointCount, facingDegrees,
                attentionZone, attentionAnchor, candidates, review, routePlan, Optional.empty());
    }

    /** Creates a snapshot without a route plan — the §2.1-C shape, kept source-compatible.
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
     * @param review                 see the record components
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if a bounded collection exceeds its declared limit
     */
    public SpatialSnapshot(int tick, PlayerId player, Side side, boolean alive, Position position,
            Optional<TacticalAction> action, Optional<GridPosition> destination, List<GridPosition> route,
            int remainingWaypointCount, double facingDegrees, Optional<ZoneId> attentionZone,
            Optional<GridPosition> attentionAnchor, List<Candidate> candidates, Optional<Review> review) {
        this(tick, player, side, alive, position, action, destination, route, remainingWaypointCount, facingDegrees,
                attentionZone, attentionAnchor, candidates, review, Optional.empty(), Optional.empty());
    }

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
                attentionZone, attentionAnchor, candidates, Optional.empty(), Optional.empty(), Optional.empty());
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
        Objects.requireNonNull(routePlan, "routePlan"); Objects.requireNonNull(attention, "attention");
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

    /** One corridor's immutable cost breakdown (roadmap §2.1-D): route cost is time plus
     * nonnegative permitted-information risk.
     * @param cells       path length in cell (time) units
     * @param risk        summed nonnegative exposure extra cost of the entered cells
     * @param travelTicks continuous-position travel ticks at the player's speed
     */
    public record RouteCost(double cells, double risk, int travelTicks) {
        /** Validates this breakdown.
         * @throws IllegalArgumentException if a cost is negative or not finite, or
         *         {@code travelTicks} is negative
         */
        public RouteCost {
            if (!Double.isFinite(cells) || cells < 0 || !Double.isFinite(risk) || risk < 0 || travelTicks < 0)
                throw new IllegalArgumentException("route costs must be finite and nonnegative");
        }
    }

    /** Immutable summary of one route-policy plan (roadmap §2.1-D), cached when the real
     * movement decision was made — never recomputed on read.
     * @param tick          the tick the plan was made
     * @param purpose       which movement entry point asked (e.g. {@code "zone:HOLD|A_SITE|-1"},
     *                      {@code "defuse"}, {@code "peek-out"})
     * @param trigger       why a route was planned now (e.g. {@code "review"}, {@code
     *                      "repath"}, {@code "replan:threat-changed"}, {@code "objective"})
     * @param destination   the planned destination cell
     * @param status        {@code "routed"}, {@code "no-route"} or {@code "budget-refused"}
     * @param kind          the selected corridor, {@code "direct"} or {@code "risk-aware"}
     * @param reason        why that corridor was selected (e.g. {@code "risk-aware:safer"},
     *                      {@code "direct:deadline"}, {@code "direct:detour-cap"})
     * @param threat        the permitted threat reference label the risk was measured against
     * @param deadlineTicks the objective deadline's maximum travel ticks, absent if none
     * @param deadlineLabel the deadline's source, {@code "none"} if none
     * @param direct        the direct corridor's cost, absent if it was not searched
     * @param riskAware     the risk-aware corridor's cost, absent if it was not searched
     * @param queries       route queries this plan spent from the shared four-query budget
     * @param nextCorner    the selected path's first turn (its destination when straight)
     * @param waypointCount the selected path's waypoint count, 0 when not routed
     */
    public record RoutePlan(int tick, String purpose, String trigger, GridPosition destination, String status,
            String kind, String reason, String threat, Optional<Integer> deadlineTicks, String deadlineLabel,
            Optional<RouteCost> direct, Optional<RouteCost> riskAware, int queries, Optional<GridPosition> nextCorner,
            int waypointCount) {
        /** Validates this summary.
         * @throws NullPointerException if any reference argument is null
         * @throws IllegalArgumentException if {@code queries} is negative or exceeds four,
         *         or {@code waypointCount} is negative
         */
        public RoutePlan {
            Objects.requireNonNull(purpose, "purpose"); Objects.requireNonNull(trigger, "trigger");
            Objects.requireNonNull(destination, "destination"); Objects.requireNonNull(status, "status");
            Objects.requireNonNull(kind, "kind"); Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(threat, "threat"); Objects.requireNonNull(deadlineTicks, "deadlineTicks");
            Objects.requireNonNull(deadlineLabel, "deadlineLabel"); Objects.requireNonNull(direct, "direct");
            Objects.requireNonNull(riskAware, "riskAware"); Objects.requireNonNull(nextCorner, "nextCorner");
            if (queries < 0 || queries > 4) throw new IllegalArgumentException("queries must be within [0, 4]");
            if (waypointCount < 0) throw new IllegalArgumentException("waypointCount must be nonnegative");
        }
    }

    /** Immutable summary of one player's latest geometry-based attention decision (roadmap
     * §2.1-E), packaged from components stored when the real facing decision was made —
     * never rescored on read.
     * @param tick           the tick the decision was made
     * @param anchorId       the chosen anchor's stable world-cell ID (row-major)
     * @param anchor         the chosen anchor cell
     * @param decision       the commitment decision/switch reason: {@code "new"}, {@code
     *                       "kept:dwell"}, {@code "kept:within-margin"}, {@code
     *                       "switched:margin-exceeded"}, {@code "switched:strong-evidence"}
     *                       or {@code "switched:anchor-invalid"} (the retained anchor's
     *                       static geometry stopped being valid after movement)
     * @param score          the chosen anchor's total score
     * @param evidence       the chosen anchor's bounded belief evidence, in [0, 1]
     * @param intentSource   which movement intent was used: {@code "route"} (the committed
     *                       route's next corner), {@code "zone"} (coarse zone projection)
     *                       or {@code "none"}
     * @param candidateCount the number of static anchors ranked
     * @param terms          the chosen anchor's named score components, bounded to
     *                       {@link #MAX_DETAILS}
     * @param evidenceLabels the belief behind the chosen anchor's evidence, bounded to
     *                       {@link #MAX_DETAILS}
     * @param knownHazards   the player's permitted known hazards used for preference,
     *                       bounded to {@link #MAX_DETAILS}
     */
    public record Attention(int tick, int anchorId, GridPosition anchor, String decision, double score,
            double evidence, String intentSource, int candidateCount, List<ScoreTerm> terms,
            List<String> evidenceLabels, List<String> knownHazards) {
        /** Validates and defensively copies this summary.
         * @throws NullPointerException if any reference argument is null
         * @throws IllegalArgumentException if {@code anchorId} or {@code candidateCount} is
         *         negative, a number is not finite, or a collection exceeds {@link #MAX_DETAILS}
         */
        public Attention {
            Objects.requireNonNull(anchor, "anchor"); Objects.requireNonNull(decision, "decision");
            Objects.requireNonNull(intentSource, "intentSource"); Objects.requireNonNull(terms, "terms");
            Objects.requireNonNull(evidenceLabels, "evidenceLabels"); Objects.requireNonNull(knownHazards, "knownHazards");
            if (anchorId < 0 || candidateCount < 0) throw new IllegalArgumentException("anchorId/candidateCount must be nonnegative");
            if (!Double.isFinite(score) || !Double.isFinite(evidence)) throw new IllegalArgumentException("score/evidence must be finite");
            if (terms.size() > MAX_DETAILS || evidenceLabels.size() > MAX_DETAILS || knownHazards.size() > MAX_DETAILS)
                throw new IllegalArgumentException("details exceed MAX_DETAILS");
            terms = List.copyOf(terms);
            evidenceLabels = List.copyOf(evidenceLabels);
            knownHazards = List.copyOf(knownHazards);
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
