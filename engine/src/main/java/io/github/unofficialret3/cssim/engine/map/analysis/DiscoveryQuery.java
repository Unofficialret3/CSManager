package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;

/**
 * A bounded candidate-discovery request against a {@link SpatialAtlas}/{@link
 * SpatialObjectives} pair (roadmap §2.1-B) — geometry/index facts only. Final dynamic
 * scoring (role fit, exposure, teammate context) belongs to Task 3's evaluator; this
 * query only asks "which legal, reachable candidates does the static index already
 * know about," bounded so a caller can never accidentally trigger an all-cell scan.
 *
 * @param observerId      the requesting player's current world cell ID
 * @param objective       the destination zone to discover candidates for
 * @param commitmentId    the player's current committed destination's world cell ID,
 *                        or {@code -1} if none — always preserved first when legal
 * @param criticalIds     objective-critical world cell IDs that must be preserved if
 *                        legal (e.g. the exact bomb/pickup interaction cell, or an
 *                        explicit required approach target) — not every cell of a
 *                        planting zone; see roadmap §2.1-B/proposal for this bound
 * @param supportAnchors  permitted teammate support anchor world cell IDs to consider
 *                        filling remaining slots near, in priority order
 * @param requestedLimit  the maximum number of candidates the caller wants, {@code
 *                        <= }{@value SpatialDiscovery#MAX_CANDIDATES}
 */
public record DiscoveryQuery(int observerId, ZoneId objective, int commitmentId, List<Integer> criticalIds,
        List<Integer> supportAnchors, int requestedLimit) {

    /**
     * Validates and defensively copies this query.
     *
     * @throws NullPointerException     if {@code objective}, {@code criticalIds} or
     *                                   {@code supportAnchors} (or an element of
     *                                   either) is null
     * @throws IllegalArgumentException if {@code observerId} is negative, {@code
     *                                   requestedLimit} is not positive, or exceeds
     *                                   {@value SpatialDiscovery#MAX_CANDIDATES}
     */
    public DiscoveryQuery {
        Objects.requireNonNull(objective, "objective");
        criticalIds = List.copyOf(Objects.requireNonNull(criticalIds, "criticalIds"));
        supportAnchors = List.copyOf(Objects.requireNonNull(supportAnchors, "supportAnchors"));
        if (observerId < 0) {
            throw new IllegalArgumentException("observerId must be nonnegative");
        }
        if (requestedLimit <= 0 || requestedLimit > SpatialDiscovery.MAX_CANDIDATES) {
            throw new IllegalArgumentException(
                    "requestedLimit must be in (0, " + SpatialDiscovery.MAX_CANDIDATES + "]");
        }
    }
}
