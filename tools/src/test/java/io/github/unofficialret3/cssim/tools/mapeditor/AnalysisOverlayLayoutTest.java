package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisOverlayLayoutTest {

    private static MapAnalysis minimalAnalysis() {
        var entry = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_0"),
                List.of(new GridPosition(1, 0)), new GridPosition(1, 0), new GridPosition(1, 0));
        var tField = new TravelTimeField(2, 1, new double[][]{{0.0, 1.0}});
        var ctField = new TravelTimeField(2, 1, new double[][]{{1.0, 0.0}});
        return new MapAnalysis(new io.github.unofficialret3.cssim.engine.map.MapId("layout-test"), MapAnalyzer.ANALYZER_VERSION,
                tField, ctField, List.of(entry), List.of(), Optional.empty(), List.of(), List.of(),
                List.of(new TemplateEligibility("t-push", Optional.of("A_SITE"), true, "1 T entry")));
    }

    @Test
    void heatCellsCoverEveryFiniteTravelTimeCellNormalizedToUnitRange() {
        AnalysisOverlayLayout layout = AnalysisOverlayLayout.from(minimalAnalysis());
        assertEquals(2, layout.tHeatCells().size());
        assertTrue(layout.tHeatCells().stream().anyMatch(h -> h.position().equals(new GridPosition(0, 0)) && h.intensity() == 0.0));
        assertTrue(layout.tHeatCells().stream().anyMatch(h -> h.position().equals(new GridPosition(1, 0)) && h.intensity() == 1.0));
    }

    @Test
    void entryOutlinesCarryASiteAndIndexForConsistentColoring() {
        AnalysisOverlayLayout layout = AnalysisOverlayLayout.from(minimalAnalysis());
        assertEquals(1, layout.entryOutlines().size());
        assertEquals(new ZoneId("A_SITE"), layout.entryOutlines().get(0).site());
        assertEquals(Side.T, layout.entryOutlines().get(0).side());
        assertEquals(0, layout.entryOutlines().get(0).colorIndex());
    }

    @Test
    void eligibilityRowsPassThroughUnchanged() {
        AnalysisOverlayLayout layout = AnalysisOverlayLayout.from(minimalAnalysis());
        assertEquals(1, layout.eligibilityRows().size());
        assertEquals("t-push", layout.eligibilityRows().get(0).templateId());
        assertTrue(layout.eligibilityRows().get(0).eligible());
    }
}
