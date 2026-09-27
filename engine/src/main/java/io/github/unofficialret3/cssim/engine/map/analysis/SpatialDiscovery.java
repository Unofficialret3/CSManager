package io.github.unofficialret3.cssim.engine.map.analysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Bounded static candidate discovery over a {@link SpatialAtlas}/{@link
 * SpatialObjectives} pair (roadmap §2.1-B) — geometry/index facts only. This class
 * never scores a candidate's tactical desirability; it only surfaces a small, legal,
 * reachable, deterministically ordered shortlist for Task 3's evaluator to score.
 *
 * Bounded by construction: at most {@link #MAX_INSPECTED} indexed entries are ever
 * scanned, and at most {@link #MAX_CANDIDATES} candidates are ever returned, so a
 * caller can never accidentally trigger an all-cell scan by asking for more.
 */
public final class SpatialDiscovery {

    /** The maximum number of candidates any {@link DiscoveryResult} may contain. */
    public static final int MAX_CANDIDATES = 32;

    /** The maximum number of indexed entries any single {@link #discover} call may inspect. */
    public static final int MAX_INSPECTED = 128;

    private SpatialDiscovery() {
    }

    /**
     * Runs one bounded discovery query.
     *
     * @param atlas      the map's static atlas
     * @param objectives the map's effective objective catalog
     * @param query      the bounded request
     * @return the bounded, deterministically ordered result
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code query.observerId()} is not a
     *                                   walkable cell, or the query's mandatory IDs
     *                                   (preserved commitment plus critical IDs)
     *                                   exceed {@code query.requestedLimit()} — the
     *                                   query contract is rejected outright, never
     *                                   silently truncated
     */
    public static DiscoveryResult discover(SpatialAtlas atlas, SpatialObjectives objectives, DiscoveryQuery query) {
        Objects.requireNonNull(atlas, "atlas");
        Objects.requireNonNull(objectives, "objectives");
        Objects.requireNonNull(query, "query");
        if (!atlas.isWalkableCellId(query.observerId())) {
            throw new IllegalArgumentException("observerId is not a walkable cell: " + query.observerId());
        }
        int capacity = Math.min(query.requestedLimit(), MAX_CANDIDATES);
        int mandatoryCount = query.criticalIds().size() + (query.commitmentId() >= 0 ? 1 : 0);
        if (mandatoryCount > capacity) {
            throw new IllegalArgumentException("query requests " + mandatoryCount
                    + " mandatory IDs but capacity is only " + capacity + " - reject rather than silently drop one");
        }

        int observerComponent = atlas.component(query.observerId());
        List<Integer> candidates = new ArrayList<>();
        LinkedHashSet<Integer> seen = new LinkedHashSet<>();

        if (query.commitmentId() >= 0 && isLegal(atlas, query.commitmentId(), observerComponent)) {
            addCandidate(candidates, seen, query.commitmentId());
        }
        for (int criticalId : query.criticalIds()) {
            if (isLegal(atlas, criticalId, observerComponent)) {
                addCandidate(candidates, seen, criticalId);
            }
        }

        int inspected = 0;
        for (int anchor : query.supportAnchors()) {
            if (candidates.size() >= capacity || inspected >= MAX_INSPECTED) {
                break;
            }
            inspected++;
            if (isLegal(atlas, anchor, observerComponent) && !seen.contains(anchor)) {
                addCandidate(candidates, seen, anchor);
            }
        }

        List<Integer> members = objectives.memberCellIdsSorted(query.objective());
        List<Integer> ordered = members.stream()
                .sorted(Comparator.<Integer>comparingDouble(id -> objectives.distanceCells(query.objective(), id))
                        .thenComparingInt(id -> id))
                .toList();
        for (int candidateId : ordered) {
            if (candidates.size() >= capacity || inspected >= MAX_INSPECTED) {
                break;
            }
            inspected++;
            if (isLegal(atlas, candidateId, observerComponent) && !seen.contains(candidateId)) {
                addCandidate(candidates, seen, candidateId);
            }
        }

        int fallbackId = objectives.firstReachable(query.objective(), observerComponent);
        String fallbackReason = "";
        if (candidates.isEmpty()) {
            if (fallbackId >= 0) {
                candidates.add(fallbackId);
                fallbackReason = "shortlist-empty";
            } else {
                fallbackReason = "objective-unreachable";
            }
        }

        return new DiscoveryResult(candidates, fallbackId, inspected, fallbackReason);
    }

    private static boolean isLegal(SpatialAtlas atlas, int cellId, int observerComponent) {
        return atlas.isWalkableCellId(cellId) && atlas.component(cellId) == observerComponent;
    }

    private static void addCandidate(List<Integer> candidates, LinkedHashSet<Integer> seen, int cellId) {
        if (seen.add(cellId)) {
            candidates.add(cellId);
        }
    }
}
