package io.github.unofficialret3.cssim.engine.map;

import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Loads a {@link GridMap} from JSON in the format defined by roadmap Block B1: a
 * {@code cells} grid (walkability/sight-blocking via a character {@code legend}) and a
 * parallel {@code zones} grid (named zones via a {@code zoneLegend}), both exactly
 * {@code width} x {@code height} as declared. See {@code data/maps/arena_01.json} for a
 * worked example (B2).
 */
public final class GridMapLoader {

    private GridMapLoader() {
    }

    /**
     * Test-only seam: builds a {@link GridMap} directly from cells, skipping JSON
     * parsing — every other construction path validates real map content, which
     * this deliberately bypasses for small synthetic test grids. Public to support
     * tests across packages (e.g., {@code engine.map.analysis}).
     *
     * @param mapId    this map's identifier
     * @param cellSize the size of one cell, in game units
     * @param width    the grid's width, in cells
     * @param height   the grid's height, in cells
     * @param cells    the grid's cells, indexed {@code [y][x]}
     * @return the created {@code GridMap}
     */
    public static GridMap loadForTesting(MapId mapId, int cellSize, int width, int height, Cell[][] cells) {
        return new GridMap(mapId, cellSize, width, height, cells);
    }

    /**
     * Loads a map from a JSON file.
     *
     * @param path the JSON file to read
     * @return the loaded map
     * @throws UncheckedIOException     if the file can't be read
     * @throws IllegalArgumentException if the JSON is malformed or violates the map
     *                                   format (wrong row/column counts, unknown legend
     *                                   character, wrong field type, ...)
     */
    public static GridMap load(Path path) {
        String json;
        try {
            json = Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException("failed to read map file: " + path, e);
        }
        return load(json);
    }

    /**
     * Loads a map from a JSON string.
     *
     * @param json the map's JSON text
     * @return the loaded map
     * @throws IllegalArgumentException if the JSON is malformed or violates the map
     *                                   format (wrong row/column counts, unknown legend
     *                                   character, wrong field type, ...)
     */
    @SuppressWarnings("unchecked")
    public static GridMap load(String json) {
        Object root = JsonParser.parse(json);
        if (!(root instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("map JSON must be an object");
        }

        MapId mapId = new MapId(stringField(map, "mapId"));
        int cellSize = intField(map, "cellSize");
        int width = intField(map, "width");
        int height = intField(map, "height");

        Map<String, Map<String, Object>> legend = (Map<String, Map<String, Object>>) requiredField(map, "legend");
        Map<String, String> zoneLegend = (Map<String, String>) requiredField(map, "zoneLegend");
        List<String> cellRows = (List<String>) requiredField(map, "cells");
        List<String> zoneRows = (List<String>) requiredField(map, "zones");

        requireRowCount(cellRows, height, "cells");
        requireRowCount(zoneRows, height, "zones");

        Cell[][] cells = new Cell[height][width];
        for (int y = 0; y < height; y++) {
            String cellRow = cellRows.get(y);
            String zoneRow = zoneRows.get(y);
            requireRowLength(cellRow, width, "cells", y);
            requireRowLength(zoneRow, width, "zones", y);

            for (int x = 0; x < width; x++) {
                cells[y][x] = parseCell(legend, zoneLegend, cellRow.charAt(x), zoneRow.charAt(x), x, y);
            }
        }

        return new GridMap(mapId, cellSize, width, height, cells);
    }

    private static Cell parseCell(
            Map<String, Map<String, Object>> legend,
            Map<String, String> zoneLegend,
            char cellChar,
            char zoneChar,
            int x,
            int y) {
        Map<String, Object> cellDef = legend.get(String.valueOf(cellChar));
        if (cellDef == null) {
            throw new IllegalArgumentException("unknown legend character '" + cellChar + "' at (" + x + ", " + y + ")");
        }
        if (!zoneLegend.containsKey(String.valueOf(zoneChar))) {
            throw new IllegalArgumentException(
                    "unknown zoneLegend character '" + zoneChar + "' at (" + x + ", " + y + ")");
        }

        boolean walkable = booleanField(cellDef, "walkable");
        boolean blocksSight = booleanField(cellDef, "blocksSight");
        boolean cover = cellDef.containsKey("cover") && booleanField(cellDef, "cover");
        String zoneName = zoneLegend.get(String.valueOf(zoneChar));
        ZoneId zoneId = zoneName == null ? null : new ZoneId(zoneName);

        return new Cell(walkable, blocksSight, zoneId, cover);
    }

    private static void requireRowCount(List<String> rows, int expected, String field) {
        if (rows.size() != expected) {
            throw new IllegalArgumentException(field + " must have exactly " + expected + " rows, has " + rows.size());
        }
    }

    private static void requireRowLength(String row, int expected, String field, int y) {
        if (row.length() != expected) {
            throw new IllegalArgumentException(
                    field + " row " + y + " has length " + row.length() + ", expected " + expected);
        }
    }

    private static Object requiredField(Map<?, ?> map, String key) {
        if (!map.containsKey(key)) {
            throw new IllegalArgumentException("missing required field '" + key + "'");
        }
        return map.get(key);
    }

    private static String stringField(Map<?, ?> map, String key) {
        Object value = requiredField(map, key);
        if (!(value instanceof String s)) {
            throw new IllegalArgumentException("field '" + key + "' must be a string");
        }
        return s;
    }

    private static int intField(Map<?, ?> map, String key) {
        Object value = requiredField(map, key);
        if (!(value instanceof Double d)) {
            throw new IllegalArgumentException("field '" + key + "' must be a number");
        }
        return d.intValue();
    }

    private static boolean booleanField(Map<?, ?> map, String key) {
        Object value = requiredField(map, key);
        if (!(value instanceof Boolean b)) {
            throw new IllegalArgumentException("field '" + key + "' must be a boolean");
        }
        return b;
    }
}
