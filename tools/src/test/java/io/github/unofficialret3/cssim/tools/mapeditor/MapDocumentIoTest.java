package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapDocumentIoTest {

    @Test
    void parseThenToJsonRoundTripsAFreshDocumentByteForByte() {
        MapDocument original = new MapDocument("roundtrip", 32, 3, 2);
        original.beginStroke();
        original.paintCell(1, 0, '#');
        char site = original.addZoneType("A_SITE");
        original.beginStroke();
        original.paintZone(2, 1, site);

        String json = MapDocumentIo.toJson(original);
        MapDocument reloaded = MapDocumentIo.parse(json);

        assertEquals(original.width(), reloaded.width());
        assertEquals(original.height(), reloaded.height());
        assertEquals(original.cellSize(), reloaded.cellSize());
        assertEquals(original.mapId(), reloaded.mapId());
        for (int y = 0; y < original.height(); y++) {
            for (int x = 0; x < original.width(); x++) {
                assertEquals(original.cellAt(x, y), reloaded.cellAt(x, y));
                assertEquals(original.zoneAt(x, y), reloaded.zoneAt(x, y));
            }
        }
        // re-serializing the reload must be byte-identical - no reassigned characters
        assertEquals(json, MapDocumentIo.toJson(reloaded));
    }

    @Test
    void toJsonOutputAlwaysLoadsThroughTheRealGridMapLoader() {
        MapDocument doc = new MapDocument("valid", 32, 4, 4);
        doc.beginStroke();
        doc.paintCell(0, 0, '#');
        String json = MapDocumentIo.toJson(doc);
        GridMap loaded = GridMapLoader.load(json); // throws on any format violation
        assertEquals("valid", loaded.mapId().value());
        assertTrue(loaded.cellAt(0, 0).blocksSight());
    }

    @Test
    void saveThenLoadRoundTripsThroughARealFile(@TempDir Path tempDir) throws IOException {
        MapDocument doc = new MapDocument("saved", 64, 5, 5);
        doc.beginStroke();
        doc.paintCell(2, 2, 'o');
        Path file = tempDir.resolve("saved.json");

        MapDocumentIo.save(doc, file);
        assertTrue(Files.exists(file));

        MapDocument loaded = MapDocumentIo.load(file);
        assertEquals('o', loaded.cellAt(2, 2));
        assertEquals(64, loaded.cellSize());
    }

    @Test
    void parseRejectsAnUnknownLegendCharacterOnTheGrid() {
        String json = """
                {
                  "mapId": "bad", "cellSize": 32, "width": 1, "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["#"],
                  "zoneLegend": { ".": null },
                  "zones": ["."]
                }
                """;
        assertThrows(IllegalArgumentException.class, () -> MapDocumentIo.parse(json));
    }

    @Test
    void parseRejectsAMismatchedRowLength() {
        String json = """
                {
                  "mapId": "bad", "cellSize": 32, "width": 2, "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["."],
                  "zoneLegend": { ".": null },
                  "zones": [".."]
                }
                """;
        assertThrows(IllegalArgumentException.class, () -> MapDocumentIo.parse(json));
    }

    @Test
    void loadOfAMissingFileThrowsUncheckedIOException() {
        assertThrows(UncheckedIOException.class, () -> MapDocumentIo.load(Path.of("does/not/exist.json")));
    }

    @Test
    void realArena01FileRoundTripsThroughTheEditorUnchanged() throws IOException {
        Path path = Path.of(System.getProperty("cssim.dataDir"), "maps", "arena_01.json");
        String originalJson = Files.readString(path);
        GridMap original = GridMapLoader.load(originalJson);

        MapDocument doc = MapDocumentIo.load(path);
        assertEquals(original.width(), doc.width());
        assertEquals(original.height(), doc.height());
        assertEquals(original.cellSize(), doc.cellSize());
        assertEquals(original.mapId().value(), doc.mapId());

        // What the editor would re-save must load back into an identical GridMap -
        // same walkability/sight/cover/zone at every cell - even if the exact JSON
        // text differs from the hand-authored file's own formatting.
        GridMap resaved = GridMapLoader.load(MapDocumentIo.toJson(doc));
        for (int y = 0; y < original.height(); y++) {
            for (int x = 0; x < original.width(); x++) {
                var expected = original.cellAt(x, y);
                var actual = resaved.cellAt(x, y);
                assertEquals(expected.walkable(), actual.walkable(), "walkable at (" + x + "," + y + ")");
                assertEquals(expected.blocksSight(), actual.blocksSight(), "blocksSight at (" + x + "," + y + ")");
                assertEquals(expected.cover(), actual.cover(), "cover at (" + x + "," + y + ")");
                assertEquals(expected.zoneId(), actual.zoneId(), "zoneId at (" + x + "," + y + ")");
            }
        }
    }
}
