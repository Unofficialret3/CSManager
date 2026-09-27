package io.github.unofficialret3.cssim.engine.map.analysis;

import java.util.List;
import java.util.Objects;

/**
 * The bounded result of one {@link SpatialDiscovery#discover} call (roadmap §2.1-B).
 *
 * @param candidateIds    the discovered candidate world cell IDs, in priority order:
 *                        preserved commitment and critical targets first, then
 *                        indexed shortlist entries; at most {@value
 *                        SpatialDiscovery#MAX_CANDIDATES}
 * @param fallbackId      a component-aware, always-reachable-when-one-exists fallback
 *                        world cell ID (see {@link SpatialObjectives#firstReachable}),
 *                        or {@code -1} if the objective has no reachable cell in the
 *                        observer's component
 * @param inspectedEntries how many indexed entries this call inspected while filling
 *                         the shortlist, at most {@value SpatialDiscovery#MAX_INSPECTED}
 * @param fallbackReason   a short, stable diagnostic reason string, non-blank exactly
 *                         when the shortlist needed the fallback (e.g. {@code
 *                         "shortlist-empty"}); blank otherwise
 */
public record DiscoveryResult(List<Integer> candidateIds, int fallbackId, int inspectedEntries, String fallbackReason) {

    /**
     * Validates and defensively copies this result.
     *
     * @throws NullPointerException     if {@code candidateIds} (or an element), or
     *                                   {@code fallbackReason}, is null
     * @throws IllegalArgumentException if {@code candidateIds} has more than {@value
     *                                   SpatialDiscovery#MAX_CANDIDATES} entries, or
     *                                   {@code inspectedEntries} is outside {@code
     *                                   [0, }{@value SpatialDiscovery#MAX_INSPECTED}{@code ]}
     */
    public DiscoveryResult {
        candidateIds = List.copyOf(Objects.requireNonNull(candidateIds, "candidateIds"));
        Objects.requireNonNull(fallbackReason, "fallbackReason");
        if (candidateIds.size() > SpatialDiscovery.MAX_CANDIDATES) {
            throw new IllegalArgumentException("candidateIds exceeds the bounded candidate limit");
        }
        if (inspectedEntries < 0 || inspectedEntries > SpatialDiscovery.MAX_INSPECTED) {
            throw new IllegalArgumentException("inspectedEntries out of the bounded inspection limit");
        }
    }
}
