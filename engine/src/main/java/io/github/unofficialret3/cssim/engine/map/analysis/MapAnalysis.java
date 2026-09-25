package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Every derived fact this map's tactical content needs (roadmap gate 2, §2) — the
 * output of {@link MapAnalyzer#analyze}, and the only thing the template
 * instantiator and the editor's Analysis view read; never mutated after creation.
 *
 * @param mapId              the map this analysis is for
 * @param analyzerVersion    the {@link MapAnalyzer} version that produced this —
 *                           part of {@link MapAnalysisJson}'s staleness stamp
 * @param tTravelTime        travel time from {@code T_SPAWN}'s walkable cells
 * @param ctTravelTime       travel time from {@code CT_SPAWN}'s walkable cells
 * @param tEntries           every site's T-side entries, across both sites
 * @param ctEntries          every site's CT-side entries, across both sites
 * @param controlPoint       the map's control point zone, if the map has one strong
 *                           enough to clear the analyzer's threshold (roadmap gate
 *                           2, §2.3) — empty means "no control point," not a
 *                           fallback guess
 * @param ctRotationPathCells the CT-walkable path between the two sites' staging
 *                            regions that avoids both sites' interiors
 * @param contactPoints      first-contact timing points (roadmap gate 2, §2.5)
 * @param eligibility        every template's eligibility result on this map
 */
public record MapAnalysis(
        MapId mapId,
        int analyzerVersion,
        TravelTimeField tTravelTime,
        TravelTimeField ctTravelTime,
        List<SiteEntry> tEntries,
        List<SiteEntry> ctEntries,
        Optional<ZoneId> controlPoint,
        List<GridPosition> ctRotationPathCells,
        List<ContactPoint> contactPoints,
        List<TemplateEligibility> eligibility) {

    /**
     * Validates and defensively copies this analysis.
     *
     * @throws NullPointerException     if any argument, or any list element, is null
     * @throws IllegalArgumentException if {@code analyzerVersion} is negative, or
     *                                  any {@link SiteEntry} in {@code tEntries}
     *                                  has {@code side() != Side.T} (respectively
     *                                  {@code ctEntries}/{@code Side.CT})
     */
    public MapAnalysis {
        Objects.requireNonNull(mapId, "mapId");
        if (analyzerVersion < 0) {
            throw new IllegalArgumentException("analyzerVersion must be nonnegative");
        }
        Objects.requireNonNull(tTravelTime, "tTravelTime");
        Objects.requireNonNull(ctTravelTime, "ctTravelTime");
        tEntries = List.copyOf(Objects.requireNonNull(tEntries, "tEntries"));
        ctEntries = List.copyOf(Objects.requireNonNull(ctEntries, "ctEntries"));
        Objects.requireNonNull(controlPoint, "controlPoint");
        ctRotationPathCells = List.copyOf(Objects.requireNonNull(ctRotationPathCells, "ctRotationPathCells"));
        contactPoints = List.copyOf(Objects.requireNonNull(contactPoints, "contactPoints"));
        eligibility = List.copyOf(Objects.requireNonNull(eligibility, "eligibility"));
        for (SiteEntry entry : tEntries) {
            if (entry.side() != Side.T) {
                throw new IllegalArgumentException("tEntries contains a non-T entry: " + entry);
            }
        }
        for (SiteEntry entry : ctEntries) {
            if (entry.side() != Side.CT) {
                throw new IllegalArgumentException("ctEntries contains a non-CT entry: " + entry);
            }
        }
    }

    /**
     * Returns {@code site}'s entries for {@code side}, in analysis order.
     *
     * @param side the side (T or CT)
     * @param site the site zone ID to filter by
     * @return all entries for this site and side, in analysis order
     */
    public List<SiteEntry> entriesFor(Side side, ZoneId site) {
        List<SiteEntry> source = side == Side.T ? tEntries : ctEntries;
        return source.stream().filter(e -> e.site().equals(site)).toList();
    }
}
