package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.PathHazard;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.analysis.Approach;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Roadmap §2.1-D route policy: turns one movement request (from, to, permitted threat
 * reference, objective deadline) into a committed <em>direct</em> or <em>risk-aware</em>
 * corridor, with a cost breakdown, a next-corner preview and the reason it was chosen.
 *
 * <p><b>Cost model.</b> Route cost is time plus nonnegative permitted-information risk.
 * Time is {@link io.github.unofficialret3.cssim.engine.map.Pathfinder}'s own 1/√2 step
 * cost. Risk is a per-cell {@link PathHazard} extra cost — the existing, previously
 * unused hazard seam — equal to {@link #RISK_COST_PER_CELL} times the cell's static
 * directional exposure in {@code [0, 1]}. Every term is finite and nonnegative by
 * construction ({@link RiskField} validates it), so Pathfinder's octile heuristic,
 * which never exceeds the time cost alone, stays admissible <em>and</em> consistent:
 * adding a nonnegative amount to every edge can only raise true remaining cost. The
 * fixed neighbor order and (f, y, x) tie-break are untouched, so ties stay stable.
 *
 * <p><b>Exposure.</b> A cell's exposure uses exactly the "threatward sector" definition
 * of {@link SpatialEvaluator}'s cover term: an atlas {@link Approach} whose anchor is at
 * least {@link SpatialEvaluator#DIRECTION_DELTA_CELLS} nearer the threat reference than
 * the cell and whose sightline is at least {@link SpatialEvaluator#MIN_SECTOR_RANGE}
 * long. Each such sector adds {@code min(1, range / RISK_RANGE_NORM_CELLS)}; the sum is
 * divided by {@link #RISK_SECTOR_NORM} and capped at 1. Inputs are static geometry and
 * the caller's permitted threat reference only (public bomb, own decayed belief, static
 * enemy spawn) — never an enemy position, intention or unobserved hazard.
 *
 * <p><b>Corridors.</b> {@link #plan} spends at most two queries of the caller's shared
 * {@link RouteBudget}: a direct (time-only) query — or a direct path the caller already
 * searched this tick, which then costs nothing — and, only when that direct corridor is
 * actually exposed, long enough to matter and budget remains, one risk-aware query. The
 * risk-aware corridor is adopted only when it differs, stays within {@link
 * #MAX_DETOUR_FACTOR}/{@link #MAX_DETOUR_SLACK_CELLS} of the direct length, removes at
 * least {@link #MIN_RISK_REDUCTION} of risk and still meets the objective deadline;
 * otherwise the direct corridor is selected with an explicit reason. There is no
 * randomness and no variety detour: equal inputs give the identical plan.
 *
 * <p><b>Hazards.</b> Dynamic hazards are deliberately absent. Fire is the only engine
 * {@link PathHazard} today and fire-route preference stays disabled because its
 * conditional capability gate has not passed (THROUGH-J-COMPLETION "Conditional
 * capabilities": molotov AI needs fire parity first; {@code GameplanLoader} and
 * {@code TemplateJson} reject molotov objectives and no AI code throws one). Smoke is a
 * sight blocker, not a path cost; observer-scoped hazard knowledge is Task 5's snapshot.
 * Physical fire still damages whoever walks through it — only the preference is off.
 *
 * <p>Package-private: owned by {@link TacticalAi}, one instance per round driver; its
 * plans surface through {@code SpatialSnapshot.RoutePlan} diagnostics.
 */
final class RoutePolicy {

    /** Extra A* cost of entering a fully exposed cell, in step-cost (cell) units: a
     *  fully exposed step costs at most twice a covered one. Placeholder. */
    static final double RISK_COST_PER_CELL = 1.0;
    /** Sightline length (cells) at which one threatward sector's exposure saturates. */
    static final double RISK_RANGE_NORM_CELLS = 12.0;
    /** Saturated threatward sectors at which a cell counts as fully exposed: one long
     *  sightline toward the threat (a straight lane looking at it) is half exposure. */
    static final double RISK_SECTOR_NORM = 2.0;
    /** A risk-aware corridor longer than this factor times the direct corridor's length
     *  (plus {@link #MAX_DETOUR_SLACK_CELLS}) is not a meaningful alternative. */
    static final double MAX_DETOUR_FACTOR = 1.5;
    /** Absolute slack for {@link #MAX_DETOUR_FACTOR}, so short routes may still bend. */
    static final double MAX_DETOUR_SLACK_CELLS = 4.0;
    /** Minimum risk (declared cost units, i.e. about one fully exposed cell) a risk-aware
     *  corridor must remove before it replaces the direct one. */
    static final double MIN_RISK_REDUCTION = 1.0;
    /** Direct corridors of at most this many steps are never re-searched for risk. */
    static final int SHORT_ROUTE_STEPS = 3;
    /** Bounded per-policy cache of risk fields, one per threat reference key. */
    static final int RISK_FIELD_CACHE_LIMIT = 16;

    /** Which corridor a plan follows. */
    enum Kind {
        /** The time-only shortest corridor. */
        DIRECT("direct"),
        /** The time-plus-exposure corridor. */
        RISK_AWARE("risk-aware");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        /** @return the diagnostic label */
        String label() {
            return label;
        }
    }

    /** Outcome class of one plan. */
    enum Status {
        /** A path was found and selected. */
        ROUTED,
        /** The direct query ran and no walkable path exists. */
        NO_ROUTE,
        /** The shared budget refused the direct query; nothing was searched. */
        BUDGET_REFUSED
    }

    /**
     * An objective deadline on travel: the most ticks this movement may take before the
     * objective (defuse/plant) can no longer complete in time, or {@link #NONE}.
     *
     * @param availableTicks maximum allowed travel ticks; {@link Integer#MAX_VALUE} for none
     * @param label          short diagnostic description of the deadline's source
     */
    record Deadline(int availableTicks, String label) {
        /** No objective deadline applies. */
        static final Deadline NONE = new Deadline(Integer.MAX_VALUE, "none");

        Deadline {
            Objects.requireNonNull(label, "label");
        }

        /** @return whether a real deadline applies */
        boolean present() {
            return availableTicks != Integer.MAX_VALUE;
        }
    }

    /**
     * One corridor's cost breakdown.
     *
     * @param cells       path length in cell (time) units
     * @param risk        summed risk extra cost of every entered cell, declared units
     * @param travelTicks continuous-position travel ticks at the player's speed
     */
    record Cost(double cells, double risk, int travelTicks) {
        /** @return the A* objective value: time plus risk */
        double total() {
            return cells + risk;
        }
    }

    /**
     * One route plan.
     *
     * @param status     whether a path was selected, and if not why
     * @param path       the selected path (from inclusive to destination inclusive),
     *                   empty unless {@code status} is {@link Status#ROUTED}
     * @param kind       the selected corridor kind ({@link Kind#DIRECT} when not routed)
     * @param reason     why this corridor was selected (or why none was)
     * @param threat     the permitted threat reference label the risk used
     * @param threatKey  the threat reference's identity key, for route invalidation
     * @param deadline   the objective deadline the plan was checked against
     * @param direct     the direct corridor's cost, null when not searched
     * @param riskAware  the risk-aware corridor's cost, null when not searched
     * @param queries    route queries this plan spent from the shared budget
     * @param nextCorner the first turn of the selected path (its destination when
     *                   straight), empty when not routed
     */
    record Plan(Status status, List<GridPosition> path, Kind kind, String reason, String threat, String threatKey,
            Deadline deadline, Cost direct, Cost riskAware, int queries, Optional<GridPosition> nextCorner) {
        Plan {
            path = List.copyOf(path);
        }

        /** @return whether a path was selected */
        boolean routed() {
            return status == Status.ROUTED;
        }

        /** @return the selected corridor's cost, or null when not routed */
        Cost selected() {
            return !routed() ? null : kind == Kind.RISK_AWARE ? riskAware : direct;
        }

        /** @return whether the selected corridor meets the objective deadline (vacuously
         *          true without one) */
        boolean deadlineMet() {
            Cost selected = selected();
            return selected == null || !deadline.present() || selected.travelTicks() <= deadline.availableTicks();
        }
    }

    private final GridMap map;
    private final SpatialAtlas atlas;
    private final SpatialEvaluator evaluator;
    private final LinkedHashMap<String, RiskField> fields = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, RiskField> eldest) {
            return size() > RISK_FIELD_CACHE_LIMIT;
        }
    };

    /**
     * Creates a policy over one map's atlas, sharing the destination evaluator's threat
     * geometry.
     *
     * @param map       the effective map
     * @param evaluator the round's spatial evaluator (atlas, objectives, threat distance)
     */
    RoutePolicy(GridMap map, SpatialEvaluator evaluator) {
        this.map = Objects.requireNonNull(map, "map");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
        this.atlas = evaluator.atlas();
    }

    /**
     * A static per-cell exposure field against one threat reference, doubling as the
     * risk-aware query's {@link PathHazard}. Immutable after construction; every value
     * is validated finite and in {@code [0, 1]}, so extra costs are finite and
     * nonnegative (admissibility precondition).
     */
    static final class RiskField implements PathHazard {
        private final int width;
        private final double[] exposureByWorldId;

        private RiskField(int width, double[] exposureByWorldId) {
            for (double value : exposureByWorldId) {
                if (!(value >= 0 && value <= 1)) {
                    throw new IllegalStateException("exposure must be finite and within [0, 1]: " + value);
                }
            }
            this.width = width;
            this.exposureByWorldId = exposureByWorldId;
        }

        /** @param cell a grid cell
         *  @return the cell's exposure in {@code [0, 1]} (0 for a non-walkable cell) */
        double exposure(GridPosition cell) {
            int id = cell.y() * width + cell.x();
            return id >= 0 && id < exposureByWorldId.length ? exposureByWorldId[id] : 0;
        }

        /** {@inheritDoc}
         * @param cell the cell being entered
         * @return {@link #RISK_COST_PER_CELL} times the cell's exposure — finite, nonnegative */
        @Override
        public double extraCost(GridPosition cell) {
            return RISK_COST_PER_CELL * exposure(cell);
        }
    }

    /**
     * Returns (building once per threat key, then caching) the exposure field for a
     * permitted threat reference. Without a reference every cell has zero exposure.
     *
     * @param threat the permitted threat reference
     * @return the immutable risk field
     */
    RiskField riskField(SpatialEvaluator.ThreatRef threat) {
        String key = threat.key();
        RiskField cached = fields.get(key);
        if (cached != null) {
            return cached;
        }
        int width = atlas.width();
        double[] exposure = new double[width * atlas.height()];
        if (threat.present()) {
            for (int y = 0; y < atlas.height(); y++) {
                for (int x = 0; x < width; x++) {
                    int id = atlas.cellId(new GridPosition(x, y));
                    if (id >= 0) {
                        exposure[id] = exposureOf(id, threat);
                    }
                }
            }
        }
        RiskField built = new RiskField(width, exposure);
        fields.put(key, built);
        return built;
    }

    /** One cell's exposure: summed saturating threatward sightlines, normalized and capped. */
    private double exposureOf(int id, SpatialEvaluator.ThreatRef threat) {
        double own = evaluator.threatDistance(threat, id);
        if (!Double.isFinite(own)) {
            return 0;
        }
        double sum = 0;
        for (Approach approach : atlas.approaches(id)) {
            if (approach.rangeCells() < SpatialEvaluator.MIN_SECTOR_RANGE) {
                continue;
            }
            double anchor = evaluator.threatDistance(threat, approach.anchorId());
            if (Double.isFinite(anchor) && anchor < own - SpatialEvaluator.DIRECTION_DELTA_CELLS) {
                sum += Math.min(1, approach.rangeCells() / RISK_RANGE_NORM_CELLS);
            }
        }
        return Math.min(1, sum / RISK_SECTOR_NORM);
    }

    /**
     * Plans one movement: the direct corridor first (or {@code knownDirect}, a direct
     * path the caller already searched from {@code from} to {@code to} this tick), then
     * at most one risk-aware query, choosing between them as described in the class
     * documentation. Draws no randomness and spends at most two of {@code budget}'s
     * queries.
     *
     * @param budget        the player's shared per-tick route budget
     * @param from          the start cell (the player's current cell)
     * @param fromPosition  the player's continuous position, for travel ticks
     * @param unitsPerTick  the player's movement speed in world units per tick
     * @param to            the destination cell
     * @param threat        the permitted threat reference for exposure
     * @param deadline      the objective deadline, or {@link Deadline#NONE}
     * @param knownDirect   an already-searched direct path from {@code from} to {@code
     *                      to}, or null
     * @return the plan (never null)
     */
    Plan plan(RouteBudget budget, GridPosition from, Position fromPosition, double unitsPerTick, GridPosition to,
            SpatialEvaluator.ThreatRef threat, Deadline deadline, List<GridPosition> knownDirect) {
        int before = budget.used();
        List<GridPosition> direct;
        if (knownDirect != null && !knownDirect.isEmpty() && knownDirect.get(0).equals(from)
                && knownDirect.get(knownDirect.size() - 1).equals(to)) {
            direct = knownDirect;
        } else {
            RouteBudget.Result result = budget.query(map, from, to, List.of());
            if (result.path().isEmpty()) {
                Status status = result.refused() ? Status.BUDGET_REFUSED : Status.NO_ROUTE;
                return new Plan(status, List.of(), Kind.DIRECT,
                        result.refused() ? "stopped:route-budget-refused" : "stopped:no-route",
                        threat.label(), threat.key(), deadline, null, null, budget.used() - before, Optional.empty());
            }
            direct = result.path().get();
        }
        RiskField field = riskField(threat);
        Cost directCost = cost(direct, field, fromPosition, unitsPerTick);
        Cost riskCost = null;
        List<GridPosition> selected = direct;
        Kind kind = Kind.DIRECT;
        String reason;
        if (!threat.present()) {
            reason = "direct:no-threat-reference";
        } else if (directCost.risk() <= 0) {
            reason = "direct:unexposed";
        } else if (direct.size() - 1 <= SHORT_ROUTE_STEPS) {
            reason = "direct:short-route";
        } else if (budget.remaining() <= 0) {
            reason = "direct:budget";
        } else {
            RouteBudget.Result result = budget.query(map, from, to, List.of(field));
            if (result.path().isEmpty()) {
                // Unreachable in practice (the direct path proves connectivity and the
                // budget had room); kept explicit rather than silently assumed.
                reason = result.refused() ? "direct:risk-query-refused" : "direct:risk-query-empty";
            } else {
                List<GridPosition> riskPath = result.path().get();
                riskCost = cost(riskPath, field, fromPosition, unitsPerTick);
                reason = choose(directCost, riskCost, riskPath.equals(direct), deadline);
                if (reason.startsWith("risk-aware")) {
                    selected = riskPath;
                    kind = Kind.RISK_AWARE;
                }
            }
        }
        if (deadline.present() && kind == Kind.DIRECT && directCost.travelTicks() > deadline.availableTicks()) {
            reason = reason + ";deadline-infeasible";
        }
        return new Plan(Status.ROUTED, selected, kind, reason, threat.label(), threat.key(), deadline, directCost,
                riskCost, budget.used() - before, nextCorner(selected));
    }

    /**
     * The corridor selection rule, isolated as a pure function so every branch is
     * testable: the risk-aware corridor wins only if it is a different path, a bounded
     * detour ({@link #MAX_DETOUR_FACTOR}/{@link #MAX_DETOUR_SLACK_CELLS}), removes at
     * least {@link #MIN_RISK_REDUCTION} of risk and meets the deadline. Checked in that
     * fixed order, so the reported reason is deterministic.
     *
     * @param direct   the direct corridor's cost
     * @param risk     the risk-aware corridor's cost
     * @param samePath whether both searches returned the identical path
     * @param deadline the objective deadline
     * @return {@code "risk-aware:safer"}, or the {@code "direct:..."} reason it lost
     */
    static String choose(Cost direct, Cost risk, boolean samePath, Deadline deadline) {
        if (samePath) {
            return "direct:same-corridor";
        }
        if (risk.cells() > MAX_DETOUR_FACTOR * direct.cells() + MAX_DETOUR_SLACK_CELLS) {
            return "direct:detour-cap";
        }
        if (direct.risk() - risk.risk() < MIN_RISK_REDUCTION) {
            return "direct:marginal-risk-reduction";
        }
        if (deadline.present() && risk.travelTicks() > deadline.availableTicks()) {
            return "direct:deadline";
        }
        return "risk-aware:safer";
    }

    /**
     * Costs one path: its length in cells, its summed risk extra cost over every entered
     * cell (the start cell is not entered), and continuous-position travel ticks from
     * {@code fromPosition} through every waypoint's cell center — the same travel
     * measure the urgent-defuse deadline check uses.
     *
     * @param path         the path, start inclusive
     * @param field        the risk field
     * @param fromPosition the mover's continuous position
     * @param unitsPerTick world units per tick
     * @return the cost breakdown
     */
    Cost cost(List<GridPosition> path, RiskField field, Position fromPosition, double unitsPerTick) {
        double cells = 0;
        double risk = 0;
        for (int i = 1; i < path.size(); i++) {
            cells += SpatialEvaluator.octile(path.get(i - 1), path.get(i));
            risk += field.extraCost(path.get(i));
        }
        return new Cost(cells, risk, travelTicks(map, path, fromPosition, unitsPerTick));
    }

    /**
     * Continuous-position travel ticks along a path: from {@code fromPosition} through
     * every waypoint's cell center, at {@code unitsPerTick}, rounded up.
     *
     * @param map          the map, for cell centers
     * @param path         the waypoints, in order
     * @param fromPosition the mover's current continuous position
     * @param unitsPerTick world units per tick
     * @return the travel ticks ({@code Integer.MAX_VALUE / 4} for a non-positive speed)
     */
    static int travelTicks(GridMap map, List<GridPosition> path, Position fromPosition, double unitsPerTick) {
        double units = 0;
        Position previous = fromPosition;
        for (GridPosition step : path) {
            Position center = map.cellCenter(step);
            units += StrictMath.hypot(center.x() - previous.x(), center.y() - previous.y());
            previous = center;
        }
        return unitsPerTick > 0 ? (int) Math.ceil(units / unitsPerTick - 1e-9) : Integer.MAX_VALUE / 4;
    }

    /**
     * The next-corner preview of a path: its first waypoint after which the step
     * direction changes, or its destination when the path is straight.
     *
     * @param path the path, start inclusive
     * @return the first turn, the destination for a straight path, empty for an empty path
     */
    static Optional<GridPosition> nextCorner(List<GridPosition> path) {
        if (path.isEmpty()) {
            return Optional.empty();
        }
        for (int i = 1; i + 1 < path.size(); i++) {
            int dx1 = path.get(i).x() - path.get(i - 1).x();
            int dy1 = path.get(i).y() - path.get(i - 1).y();
            int dx2 = path.get(i + 1).x() - path.get(i).x();
            int dy2 = path.get(i + 1).y() - path.get(i).y();
            if (dx1 != dx2 || dy1 != dy2) {
                return Optional.of(path.get(i));
            }
        }
        return Optional.of(path.get(path.size() - 1));
    }
}
