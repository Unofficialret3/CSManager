package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Ties Tasks 3–8 together into the single entry point that turns a {@link GridMap}
 * into a {@link MapAnalysis} (roadmap gate 2, §2) — the only class Phase 2's editor
 * view and Phase 3's template instantiator call directly.
 */
public final class MapAnalyzer {

    /** Bump when any computation in this package changes in a way that could
     *  change its output — {@link MapAnalysisJson} refuses to load a stamped file
     *  whose recorded version doesn't match this one. */
    public static final int ANALYZER_VERSION = 6;

    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");
    private static final ZoneId CT_SPAWN = new ZoneId("CT_SPAWN");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    private MapAnalyzer() {
    }

    /**
     * Analyzes a map.
     *
     * @param map the map to analyze
     * @return the resulting analysis
     * @throws NullPointerException     if {@code map} is null
     * @throws IllegalArgumentException if {@code map} lacks a {@code T_SPAWN} or
     *                                  {@code CT_SPAWN} zone (delegated from {@link
     *                                  TravelTimeComputer#compute})
     */
    public static MapAnalysis analyze(GridMap map) {
        Objects.requireNonNull(map, "map");

        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);
        TravelTimeField ctField = TravelTimeComputer.compute(map, CT_SPAWN);
        TravelTimeField aField = TravelTimeComputer.compute(map, A_SITE);
        TravelTimeField bField = TravelTimeComputer.compute(map, B_SITE);

        List<io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry> tEntries = new ArrayList<>();
        tEntries.addAll(SiteEntryComputer.compute(map, A_SITE, Side.T, tField, aField));
        tEntries.addAll(SiteEntryComputer.compute(map, B_SITE, Side.T, tField, bField));

        List<io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry> ctEntries = new ArrayList<>();
        ctEntries.addAll(SiteEntryComputer.compute(map, A_SITE, Side.CT, ctField, aField));
        ctEntries.addAll(SiteEntryComputer.compute(map, B_SITE, Side.CT, ctField, bField));

        var controlPoint = ControlPointComputer.compute(map, tField, ctField, aField, bField);

        var rotationPath = RotationPathComputer.compute(map, A_SITE, B_SITE,
                ctEntries.stream().filter(e -> e.site().equals(A_SITE)).toList(),
                ctEntries.stream().filter(e -> e.site().equals(B_SITE)).toList());

        var contactPoints = ContactPointComputer.compute(map, tEntries, ctEntries, tField, ctField);

        var eligibility = TemplateEligibilityComputer.compute(tEntries, ctEntries, controlPoint);

        return new MapAnalysis(map.mapId(), ANALYZER_VERSION, tField, ctField, tEntries, ctEntries,
                controlPoint, rotationPath, contactPoints, eligibility);
    }
}
