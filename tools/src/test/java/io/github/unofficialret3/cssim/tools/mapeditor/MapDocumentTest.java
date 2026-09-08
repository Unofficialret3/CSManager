package io.github.unofficialret3.cssim.tools.mapeditor;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapDocumentTest {

    @Test
    void newDocumentIsAllOpenAndUnzonedWithTheB1DefaultPalette() {
        MapDocument doc = new MapDocument("test", 32, 4, 3);
        assertEquals(3, doc.cellTypes().size());
        // NONE plus the four zones batch.Scenario requires by name (T_SPAWN, CT_SPAWN,
        // A_SITE, B_SITE) - pre-seeded so a map author never has to type them by hand.
        assertEquals(5, doc.zoneTypes().size());
        assertTrue(doc.zoneTypes().containsAll(
                List.of(ZoneType.NONE, ZoneType.T_SPAWN, ZoneType.CT_SPAWN, ZoneType.A_SITE, ZoneType.B_SITE)));
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 4; x++) {
                assertEquals('.', doc.cellAt(x, y));
                assertEquals('.', doc.zoneAt(x, y));
            }
        }
    }

    @Test
    void paintCellChangesOneCharacter() {
        MapDocument doc = new MapDocument("test", 32, 3, 3);
        doc.beginStroke();
        doc.paintCell(1, 1, '#');
        assertEquals('#', doc.cellAt(1, 1));
        assertEquals('.', doc.cellAt(0, 0));
    }

    @Test
    void paintCellRejectsAnUnknownSymbol() {
        MapDocument doc = new MapDocument("test", 32, 3, 3);
        doc.beginStroke();
        assertThrows(IllegalArgumentException.class, () -> doc.paintCell(0, 0, 'Z'));
    }

    @Test
    void paintCellRejectsOutOfBoundsCoordinates() {
        MapDocument doc = new MapDocument("test", 32, 3, 3);
        doc.beginStroke();
        assertThrows(IndexOutOfBoundsException.class, () -> doc.paintCell(3, 0, '#'));
        assertThrows(IndexOutOfBoundsException.class, () -> doc.paintCell(0, -1, '#'));
    }

    @Test
    void fillCellRectClampsToTheGridAndPaintsEveryCellInside() {
        MapDocument doc = new MapDocument("test", 32, 5, 5);
        doc.fillCellRect(-10, 1, 2, 10, '#'); // clamps to x:[0,2], y:[1,4]
        for (int y = 1; y <= 4; y++) {
            for (int x = 0; x <= 2; x++) {
                assertEquals('#', doc.cellAt(x, y));
            }
        }
        assertEquals('.', doc.cellAt(0, 0)); // row 0 untouched
        assertEquals('.', doc.cellAt(3, 2)); // column 3 untouched
    }

    @Test
    void undoRevertsAStrokeAndRedoReappliesIt() {
        MapDocument doc = new MapDocument("test", 32, 3, 3);
        assertFalse(doc.canUndo());
        doc.beginStroke();
        doc.paintCell(0, 0, '#');
        assertTrue(doc.canUndo());
        assertEquals('#', doc.cellAt(0, 0));

        assertTrue(doc.undo());
        assertEquals('.', doc.cellAt(0, 0));
        assertFalse(doc.canUndo());
        assertTrue(doc.canRedo());

        assertTrue(doc.redo());
        assertEquals('#', doc.cellAt(0, 0));
        assertFalse(doc.canRedo());
    }

    @Test
    void undoWithNothingToRevertReturnsFalse() {
        MapDocument doc = new MapDocument("test", 32, 3, 3);
        assertFalse(doc.undo());
    }

    @Test
    void newPaintAfterUndoClearsTheRedoStack() {
        MapDocument doc = new MapDocument("test", 32, 3, 3);
        doc.beginStroke();
        doc.paintCell(0, 0, '#');
        doc.undo();
        assertTrue(doc.canRedo());

        doc.beginStroke();
        doc.paintCell(1, 1, 'o');
        assertFalse(doc.canRedo());
    }

    @Test
    void resizeKeepsExistingContentAnchoredTopLeftAndFillsNewArea() {
        MapDocument doc = new MapDocument("test", 32, 2, 2);
        doc.beginStroke();
        doc.paintCell(1, 1, '#');
        doc.resize(3, 3, 'o', '.');
        assertEquals(3, doc.width());
        assertEquals(3, doc.height());
        assertEquals('#', doc.cellAt(1, 1)); // preserved
        assertEquals('o', doc.cellAt(2, 2)); // newly exposed, filled
        assertEquals('o', doc.cellAt(0, 2));
    }

    @Test
    void resizeIsOneUndoStep() {
        MapDocument doc = new MapDocument("test", 32, 2, 2);
        doc.resize(4, 4, '.', '.');
        assertEquals(4, doc.width());
        assertTrue(doc.undo());
        assertEquals(2, doc.width());
        assertEquals(2, doc.height());
    }

    @Test
    void addCellTypeAssignsAnUnusedSymbolAndItBecomesPaintable() {
        MapDocument doc = new MapDocument("test", 32, 2, 2);
        char symbol = doc.addCellType("Water", true, false, false);
        assertFalse(doc.cellType(symbol).blocksSight());
        doc.beginStroke();
        doc.paintCell(0, 0, symbol);
        assertEquals(symbol, doc.cellAt(0, 0));
    }

    @Test
    void removeCellTypeRejectsATypeStillPaintedOnTheGrid() {
        MapDocument doc = new MapDocument("test", 32, 2, 2);
        doc.beginStroke();
        doc.paintCell(0, 0, '#');
        assertThrows(IllegalStateException.class, () -> doc.removeCellType('#'));
    }

    @Test
    void removeCellTypeSucceedsOnceUnused() {
        MapDocument doc = new MapDocument("test", 32, 2, 2);
        doc.removeCellType('o'); // never painted on a fresh document
        assertThrows(IllegalArgumentException.class, () -> doc.cellType('o'));
    }

    @Test
    void addZoneTypeAndRemoveZoneTypeFollowTheSameRules() {
        MapDocument doc = new MapDocument("test", 32, 2, 2);
        char symbol = doc.addZoneType("A_SITE");
        assertEquals("A_SITE", doc.zoneType(symbol).zoneName());
        doc.beginStroke();
        doc.paintZone(0, 0, symbol);
        assertThrows(IllegalStateException.class, () -> doc.removeZoneType(symbol));
        doc.beginStroke();
        doc.paintZone(0, 0, '.');
        doc.removeZoneType(symbol);
        assertThrows(IllegalArgumentException.class, () -> doc.zoneType(symbol));
    }
}
