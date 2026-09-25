package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MapAnalysisTest {

    private static final GridPosition P0 = new GridPosition(0, 0);
    private static final GridPosition P1 = new GridPosition(1, 0);

    @Test
    void siteEntryRejectsEmptyCells() {
        assertThrows(IllegalArgumentException.class, () ->
                new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_ENTRY_0"),
                        List.of(), P0, P0));
    }

    @Test
    void siteEntryRejectsStagingPointOutsideCells() {
        assertThrows(IllegalArgumentException.class, () ->
                new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_ENTRY_0"),
                        List.of(P0), P1, P0));
    }

    @Test
    void contactPointRejectsNegativeTicks() {
        assertThrows(IllegalArgumentException.class, () ->
                new ContactPoint(P0, P1, -1));
    }

    @Test
    void mapAnalysisRejectsNegativeAnalyzerVersion() {
        assertThrows(IllegalArgumentException.class, () -> new MapAnalysis(
                new MapId("Map1"), -1, new TravelTimeField(1, 1, new double[][]{{0.0}}),
                new TravelTimeField(1, 1, new double[][]{{0.0}}),
                List.of(), List.of(), Optional.empty(), List.of(), List.of(), List.of()));
    }

    @Test
    void travelTimeFieldAtValidatesBounds() {
        TravelTimeField field = new TravelTimeField(2, 2, new double[][]{{0.0, 1.0}, {1.0, 2.0}});
        assertEquals(2.0, field.at(new GridPosition(1, 1)));
        assertThrows(IndexOutOfBoundsException.class, () -> field.at(new GridPosition(2, 0)));
    }
}
