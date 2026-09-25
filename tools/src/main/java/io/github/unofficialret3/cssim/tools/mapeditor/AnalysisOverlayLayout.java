package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure, JavaFX-free drawable primitives derived from a {@link MapAnalysis}
 * (roadmap gate 2, §6) — {@link AnalysisOverlayRenderer} paints exactly these,
 * nothing else, keeping every "does the analyzer's output look right" question
 * unit-testable without a running UI.
 *
 * @param tHeatCells       T travel time, normalized to {@code [0,1]} (0 = fastest
 *                         reachable cell, 1 = slowest finite cell); unreachable
 *                         cells are omitted, not zero-filled
 * @param ctHeatCells      same, for CT travel time
 * @param entryOutlines    every site entry, both sides
 * @param controlPoint     the map's control point, if any
 * @param rotationPathCells the CT rotation path
 * @param contactLines     first-contact timing lines
 * @param eligibilityRows  every template's eligibility result, unchanged
 */
public record AnalysisOverlayLayout(
        List<HeatCell> tHeatCells,
        List<HeatCell> ctHeatCells,
        List<EntryOutline> entryOutlines,
        Optional<ZoneId> controlPoint,
        List<GridPosition> rotationPathCells,
        List<ContactLine> contactLines,
        List<TemplateEligibility> eligibilityRows) {

    public AnalysisOverlayLayout {
        tHeatCells = List.copyOf(Objects.requireNonNull(tHeatCells, "tHeatCells"));
        ctHeatCells = List.copyOf(Objects.requireNonNull(ctHeatCells, "ctHeatCells"));
        entryOutlines = List.copyOf(Objects.requireNonNull(entryOutlines, "entryOutlines"));
        Objects.requireNonNull(controlPoint, "controlPoint");
        rotationPathCells = List.copyOf(Objects.requireNonNull(rotationPathCells, "rotationPathCells"));
        contactLines = List.copyOf(Objects.requireNonNull(contactLines, "contactLines"));
        eligibilityRows = List.copyOf(Objects.requireNonNull(eligibilityRows, "eligibilityRows"));
    }

    /** One heatmap cell, normalized travel-time intensity in {@code [0,1]}. */
    public record HeatCell(GridPosition position, double intensity) {
    }

    /** One entry's outline, with a stable per-(site,side) color index so repeated
     *  renders of the same analysis always color the same entry the same way.
     *  {@code holdPosition} is the doorway further back in the corridor — see
     *  {@link io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry#holdPosition()}. */
    public record EntryOutline(ZoneId site, Side side, int colorIndex, List<GridPosition> cells,
            GridPosition stagingPoint, GridPosition holdPosition) {

        /**
         * Validates this outline.
         *
         * @throws NullPointerException if any argument, or any element of {@code
         *                              cells}, is null
         */
        public EntryOutline {
            Objects.requireNonNull(site, "site");
            Objects.requireNonNull(side, "side");
            cells = List.copyOf(Objects.requireNonNull(cells, "cells"));
            Objects.requireNonNull(stagingPoint, "stagingPoint");
            Objects.requireNonNull(holdPosition, "holdPosition");
        }
    }

    /** One first-contact line, with its tick label. */
    public record ContactLine(GridPosition tCell, GridPosition ctCell, int tick) {
    }

    /**
     * Builds a layout from an analysis.
     *
     * @param analysis the analysis to lay out
     * @return the derived drawable primitives
     * @throws NullPointerException if {@code analysis} is null
     */
    public static AnalysisOverlayLayout from(MapAnalysis analysis) {
        Objects.requireNonNull(analysis, "analysis");
        return new AnalysisOverlayLayout(
                heatCells(analysis.tTravelTime()),
                heatCells(analysis.ctTravelTime()),
                entryOutlines(analysis.tEntries(), analysis.ctEntries()),
                analysis.controlPoint(),
                analysis.ctRotationPathCells(),
                analysis.contactPoints().stream()
                        .map(c -> new ContactLine(c.tCell(), c.ctCell(), c.tick())).toList(),
                analysis.eligibility());
    }

    private static List<HeatCell> heatCells(TravelTimeField field) {
        double max = 0.0;
        for (double[] row : field.ticks()) {
            for (double v : row) {
                if (Double.isFinite(v)) max = Math.max(max, v);
            }
        }
        List<HeatCell> result = new ArrayList<>();
        for (int y = 0; y < field.height(); y++) {
            for (int x = 0; x < field.width(); x++) {
                double v = field.at(new GridPosition(x, y));
                if (Double.isFinite(v)) {
                    result.add(new HeatCell(new GridPosition(x, y), max == 0.0 ? 0.0 : v / max));
                }
            }
        }
        return result;
    }

    private static List<EntryOutline> entryOutlines(List<SiteEntry> tEntries, List<SiteEntry> ctEntries) {
        List<EntryOutline> result = new ArrayList<>();
        addIndexed(result, tEntries);
        addIndexed(result, ctEntries);
        return result;
    }

    private static void addIndexed(List<EntryOutline> result, List<SiteEntry> entries) {
        int index = 0;
        for (SiteEntry e : entries) {
            result.add(new EntryOutline(e.site(), e.side(), index, e.cells(), e.stagingPoint(), e.holdPosition()));
            index++;
        }
    }
}
