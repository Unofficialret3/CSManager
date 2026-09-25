package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Finds the visible openings around a position and weighs each by how early a T
 * could arrive there (roadmap gate 2, §2.6) — computed for editor visualization
 * only in this gate; not consumed by facing (design doc §0's scope boundary).
 */
public final class ApproachLaneComputer {

    private ApproachLaneComputer() {
    }

    /**
     * Computes {@code towardPosition}'s approach lanes.
     *
     * @param map            the map to check walkability/line of sight against
     * @param towardPosition the position to find lanes toward
     * @param tField         T-side travel time, used to weight each lane
     * @return this position's lanes, sorted by earliest T arrival ascending (the
     *         lane that matters most first); a walkable neighbor unreachable from
     *         T spawn is excluded, not included with an infinite weight
     * @throws NullPointerException      if any argument is null
     * @throws IndexOutOfBoundsException if {@code towardPosition} is outside the
     *                                   map's bounds
     */
    public static List<ApproachLane> compute(GridMap map, GridPosition towardPosition, TravelTimeField tField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(towardPosition, "towardPosition");
        Objects.requireNonNull(tField, "tField");
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        List<ApproachLane> result = new ArrayList<>();
        for (Pathfinder.Neighbor neighbor : Pathfinder.walkableNeighbors(map, towardPosition)) {
            GridPosition opening = neighbor.position();
            double arrival = tField.at(opening);
            if (!Double.isFinite(arrival)) continue;
            if (!LineOfSight.isVisible(towardPosition, opening, blockers)) continue;
            result.add(new ApproachLane(towardPosition, opening, arrival));
        }
        result.sort(Comparator.comparingDouble(ApproachLane::earliestTArrivalTicks)
                .thenComparingInt(l -> l.opening().y()).thenComparingInt(l -> l.opening().x()));
        return result;
    }
}
