package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.utility.FlashBang;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Internal deterministic local planner; accepts knowledge snapshots, never enemy players. */
final class UtilityPlanner {
    /** Internal uncertain contact sample; mass sums to the decayed zone belief. */
    record Threat(GridPosition cell, double mass) { }
    /** Internal own-team observation; movement is an execution-intent proxy until Block I. */
    record Ally(Position position, double facing, boolean moving) { }
    /** Internal own-team throw commitment, including flight and estimated effect window. */
    record Reservation(Side side, UtilityKind kind, GridPosition target, int untilTick) { }
    /** Internal selected feasible target and resource value, before preference/noise. */
    record Plan(GridPosition target, double value) { }

    /** Unsourced placeholder, pending Block D6/G3 calibration, matching this file's
     * existing constants' status (roadmap I, §4.4): a gameplan's requested utility
     * zone multiplies an already-positive local opportunity; it can never turn a
     * zero-opportunity target positive. */
    private static final double REQUESTED_ZONE_BONUS_MULTIPLIER = 1.5;

    private UtilityPlanner() { }

    /** Bounded geometry search; stable ring order breaks ties without extra RNG draws.
     *
     * @param requestedZone a gameplan's requested utility zone (roadmap I, §4.4), if
     *                      any — multiplies an already-positive candidate's value
     *                      toward that zone; never raises a zero-opportunity target
     */
    static Plan plan(GridMap map, GridPosition origin, List<Threat> threats, List<Ally> allies,
                     List<SightBlocker> blockers, List<Reservation> reservations, Side side,
                     UtilityKind kind, int remaining, int now, Optional<ZoneId> requestedZone) {
        return plan(map, origin, threats, allies, blockers, reservations, side, kind,
                remaining, now, requestedZone, 50);
    }

    /** Internal bounded resolution changes only target ranking, using frozen map knowledge.
     * @param knowledge finite map knowledge in [0, 100]; 50 preserves the legacy search
     * @throws IllegalArgumentException if knowledge is nonfinite or outside [0, 100]
     */
    static Plan plan(GridMap map, GridPosition origin, List<Threat> threats, List<Ally> allies,
                     List<SightBlocker> blockers, List<Reservation> reservations, Side side,
                     UtilityKind kind, int remaining, int now, Optional<ZoneId> requestedZone,
                     double knowledge) {
        if (!Double.isFinite(knowledge) || knowledge < 0 || knowledge > 100) {
            throw new IllegalArgumentException("Map knowledge must be finite and in [0, 100]");
        }
        if (threats.isEmpty()) return new Plan(origin, 0);
        List<GridPosition> candidates = new ArrayList<>();
        add(map, candidates, origin);
        for (int radius : new int[]{2, 5, 10, 20}) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx != 0 || dy != 0) add(map, candidates,
                            new GridPosition(origin.x() + dx * radius, origin.y() + dy * radius));
                }
            }
        }
        // Belief samples make narrow passages available even when the radial stencil misses them.
        for (Threat threat : threats) {
            if (distance(origin, threat.cell()) <= 20) add(map, candidates, threat.cell());
        }
        Plan best = new Plan(origin, 0);
        double bestRank = -1;
        List<SightBlocker> staticGeometry = List.of(new StaticSightBlocker(map));
        for (GridPosition target : candidates) {
            // Conservative direct throws only: no invented wall-crossing trajectories.
            if (!LineOfSight.isVisible(origin, target, staticGeometry)) continue;
            double value = completeValue(map, target, threats, allies, blockers, reservations,
                    side, kind, remaining, now, requestedZone);
            if (knowledge < 50) {
                if (value <= 0) continue;
                double quantum = (50 - knowledge) / 500;
                double rank = Math.floor(value / quantum) * quantum;
                if (rank > bestRank) {
                    best = new Plan(target, value);
                    bestRank = rank;
                }
            } else if (value > best.value()) best = new Plan(target, value);
        }
        if (knowledge <= 50 || best.value() == 0) return best;
        // The anchor is the legacy winner, even when an earlier offset improves its score.
        GridPosition anchor = best.target();
        int count = (int) Math.floor(8 * (knowledge - 50) / 50);
        int[][] offsets = {{-1, -1}, {0, -1}, {1, -1}, {-1, 0}, {1, 0}, {-1, 1}, {0, 1}, {1, 1}};
        for (int index = 0; index < count; index++) {
            GridPosition target = new GridPosition(anchor.x() + offsets[index][0], anchor.y() + offsets[index][1]);
            if (distance(origin, target) > 20) continue;
            int previousSize = candidates.size();
            add(map, candidates, target);
            if (candidates.size() == previousSize || !LineOfSight.isVisible(origin, target, staticGeometry)) continue;
            double value = completeValue(map, target, threats, allies, blockers, reservations,
                    side, kind, remaining, now, requestedZone);
            if (value > best.value()) best = new Plan(target, value);
        }
        return best;
    }

    /** Internal complete score preserves legacy arithmetic order for both search resolutions. */
    private static double completeValue(GridMap map, GridPosition target, List<Threat> threats,
                                        List<Ally> allies, List<SightBlocker> blockers,
                                        List<Reservation> reservations, Side side, UtilityKind kind,
                                        int remaining, int now, Optional<ZoneId> requestedZone) {
        double value = value(map, target, threats, allies, blockers, kind);
        for (Reservation reservation : reservations) {
            if (reservation.side() == side && reservation.kind() == kind && reservation.untilTick() > now) {
                double radius = kind == UtilityKind.SMOKE ? SmokeCloud.RADIUS_CELLS * 2
                        : FlashBang.MAX_EFFECTIVE_RANGE_UNITS / map.cellSize();
                double overlap = Math.max(0, 1 - distance(target, reservation.target()) / radius);
                value /= 1 + 4 * overlap;
            }
        }
        // Saving the last grenade has value, but never makes a useful throw ineligible.
        value *= remaining / (remaining + 0.25);
        if (requestedZone.isPresent()
                && requestedZone.get().equals(map.cellAt(target.x(), target.y()).zoneId())) {
            value *= REQUESTED_ZONE_BONUS_MULTIPLIER;
        }
        return value;
    }

    /** Scores expected exposure or blocked threat lines against friendly costs. */
    static double value(GridMap map, GridPosition target, List<Threat> threats,
                        List<Ally> allies, List<SightBlocker> blockers, UtilityKind kind) {
        double benefit = 0;
        double friendlyCost = 0;
        Position point = map.cellCenter(target);
        if (kind == UtilityKind.FLASH) {
            for (Threat threat : threats) {
                if (LineOfSight.isVisible(threat.cell(), target, blockers)) {
                    // Unknown enemy facing: uniform 90-degree cone prior, never actual orientation.
                    benefit += threat.mass() * 0.25 * intensity(map, threat.cell(), target);
                }
            }
            for (Ally ally : allies) {
                if (new SightCone(ally.facing(), 90).isVisible(map, ally.position(), point, blockers)) {
                    friendlyCost += intensity(map, map.gridPositionOf(ally.position()), target);
                }
            }
        } else {
            SmokeCloud proposed = new SmokeCloud(target, 0, 0, 1, SmokeCloud.RADIUS_CELLS);
            List<SightBlocker> withSmoke = new ArrayList<>(blockers);
            withSmoke.add(proposed);
            for (Threat threat : threats) {
                for (Ally ally : allies) {
                    GridPosition cell = map.gridPositionOf(ally.position());
                    if (LineOfSight.isVisible(cell, threat.cell(), blockers)
                            && !LineOfSight.isVisible(cell, threat.cell(), withSmoke)) {
                        benefit += threat.mass() / Math.max(1, allies.size());
                        // A moving teammate may need this same line to advance or take a duel.
                        if (ally.moving()) friendlyCost += threat.mass() / Math.max(1, allies.size());
                    }
                }
            }
        }
        // One credible, close enemy in the unknown 90-degree cone saturates flash
        // opportunity. Safety is applied afterward, so a crowd cannot erase friendly cost.
        double opportunity = Math.min(1, (kind == UtilityKind.FLASH ? 4 : 2) * benefit);
        return opportunity / (1 + friendlyCost);
    }

    /** Internal exposure estimate reuses the effect radius; no fitted grenade constants. */
    private static double intensity(GridMap map, GridPosition from, GridPosition to) {
        return Math.max(0, 1 - distance(from, to) * map.cellSize() / FlashBang.MAX_EFFECTIVE_RANGE_UNITS);
    }

    /** Internal canonical geometry distance. */
    private static double distance(GridPosition a, GridPosition b) {
        return StrictMath.hypot(a.x() - b.x(), a.y() - b.y());
    }

    /** Internal feasibility and deterministic deduplication; no authored areas. */
    private static void add(GridMap map, List<GridPosition> cells, GridPosition cell) {
        if (cell.x() >= 0 && cell.y() >= 0 && cell.x() < map.width() && cell.y() < map.height()
                && map.cellAt(cell.x(), cell.y()).walkable()
                && map.cellAt(cell.x(), cell.y()).zoneId() != null && !cells.contains(cell)) cells.add(cell);
    }
}
