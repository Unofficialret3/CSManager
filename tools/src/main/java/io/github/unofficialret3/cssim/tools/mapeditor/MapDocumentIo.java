package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts between {@link MapDocument} and the B1 map JSON format
 * ({@code engine.map.GridMapLoader}'s schema) — the only place editor code reads or
 * writes that file format directly. Every {@link #toJson}/{@link #save} round-trips its
 * own output through the real {@link GridMapLoader} before returning, so the editor can
 * never produce a file the engine itself would reject.
 */
public final class MapDocumentIo {

    private MapDocumentIo() {
    }

    /**
     * Loads a document from a map JSON file, preserving its exact legend/zoneLegend
     * characters and their file order.
     *
     * @param path the JSON file to read
     * @return the loaded document
     * @throws UncheckedIOException     if the file can't be read
     * @throws IllegalArgumentException if the JSON is malformed or violates the B1 map
     *                                  format
     */
    public static MapDocument load(Path path) {
        try {
            return parse(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("failed to read map file: " + path, e);
        }
    }

    /**
     * Parses a document from map JSON text, preserving its exact legend/zoneLegend
     * characters and their source order. Cell-type display names aren't part of the B1
     * schema (only the engine-relevant walkable/blocksSight/cover flags are), so loaded
     * cell types get a synthesized name — the three B1 convention characters get their
     * usual names, anything else gets a generic placeholder the user can rename freely.
     *
     * @param json the map's JSON text
     * @return the parsed document
     * @throws IllegalArgumentException if the JSON is malformed or violates the B1 map
     *                                  format
     */
    @SuppressWarnings("unchecked")
    public static MapDocument parse(String json) {
        Object root = JsonParser.parse(json);
        if (!(root instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("map JSON must be an object");
        }
        String mapId = stringField(map, "mapId");
        int cellSize = intField(map, "cellSize");
        int width = intField(map, "width");
        int height = intField(map, "height");

        Map<String, Map<String, Object>> legend = (Map<String, Map<String, Object>>) requiredField(map, "legend");
        Map<String, String> zoneLegend = (Map<String, String>) requiredField(map, "zoneLegend");
        List<String> cellRows = (List<String>) requiredField(map, "cells");
        List<String> zoneRows = (List<String>) requiredField(map, "zones");

        requireRowCount(cellRows, height, "cells");
        requireRowCount(zoneRows, height, "zones");
        for (int y = 0; y < height; y++) {
            requireRowLength(cellRows.get(y), width, "cells", y);
            requireRowLength(zoneRows.get(y), width, "zones", y);
        }

        LinkedHashMap<Character, CellType> cellTypes = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Object>> entry : legend.entrySet()) {
            char symbol = singleChar(entry.getKey(), "legend key");
            Map<String, Object> def = entry.getValue();
            boolean walkable = booleanField(def, "walkable");
            boolean blocksSight = booleanField(def, "blocksSight");
            boolean cover = def.containsKey("cover") && booleanField(def, "cover");
            cellTypes.put(symbol, new CellType(symbol, defaultCellName(symbol), walkable, blocksSight, cover));
        }
        LinkedHashMap<Character, ZoneType> zoneTypes = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : zoneLegend.entrySet()) {
            char symbol = singleChar(entry.getKey(), "zoneLegend key");
            zoneTypes.put(symbol, new ZoneType(symbol, entry.getValue()));
        }

        char[][] cellGrid = new char[height][width];
        char[][] zoneGrid = new char[height][width];
        for (int y = 0; y < height; y++) {
            String cellRow = cellRows.get(y);
            String zoneRow = zoneRows.get(y);
            for (int x = 0; x < width; x++) {
                char cellSymbol = cellRow.charAt(x);
                char zoneSymbol = zoneRow.charAt(x);
                if (!cellTypes.containsKey(cellSymbol)) {
                    throw new IllegalArgumentException(
                            "unknown legend character '" + cellSymbol + "' at (" + x + ", " + y + ")");
                }
                if (!zoneTypes.containsKey(zoneSymbol)) {
                    throw new IllegalArgumentException(
                            "unknown zoneLegend character '" + zoneSymbol + "' at (" + x + ", " + y + ")");
                }
                cellGrid[y][x] = cellSymbol;
                zoneGrid[y][x] = zoneSymbol;
            }
        }
        return new MapDocument(mapId, cellSize, cellTypes, zoneTypes, cellGrid, zoneGrid);
    }

    /**
     * Serializes a document to map JSON text and validates it against the real
     * {@link GridMapLoader} before returning.
     *
     * @param document the document to serialize
     * @return B1-format JSON text
     * @throws IllegalArgumentException if the rendered JSON doesn't validate — should
     *                                  not happen for a document built purely through
     *                                  {@link MapDocument}'s own API, since it never
     *                                  allows an unregistered legend character onto the
     *                                  grid; this is a defensive backstop, not a path
     *                                  normal editing can reach
     */
    public static String toJson(MapDocument document) {
        String json = render(document);
        GridMapLoader.load(json); // self-check: never hand back JSON the engine would reject
        return json;
    }

    /**
     * Same validation as {@link #toJson}, but returns the loaded {@link GridMap} instead
     * of the JSON text — for callers (the map editor's completeness check) that need to
     * query the actual map geometry, not just confirm that it parses.
     *
     * @param document the document to render and load
     * @return the document's content as a real, validated {@link GridMap}
     * @throws IllegalArgumentException if the rendered JSON doesn't validate (see
     *                                  {@link #toJson})
     */
    public static GridMap toGridMap(MapDocument document) {
        return GridMapLoader.load(toJson(document));
    }

    /**
     * Writes a document to a map JSON file, validated the same way as {@link #toJson}.
     *
     * @param document the document to save
     * @param path     where to write it
     * @throws IllegalArgumentException if the document doesn't validate (see
     *                                  {@link #toJson})
     * @throws UncheckedIOException     if the file can't be written
     */
    public static void save(MapDocument document, Path path) {
        String json = toJson(document);
        try {
            Files.writeString(path, json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("failed to write map file: " + path, e);
        }
    }

    private static String render(MapDocument document) {
        StringBuilder out = new StringBuilder();
        out.append("{\n");
        out.append("  \"mapId\": ").append(quote(document.mapId())).append(",\n");
        out.append("  \"cellSize\": ").append(document.cellSize()).append(",\n");
        out.append("  \"width\": ").append(document.width()).append(",\n");
        out.append("  \"height\": ").append(document.height()).append(",\n");
        out.append("  \"legend\": {\n");
        appendLegend(out, document.cellTypes());
        out.append("  },\n");
        out.append("  \"cells\": [\n");
        appendRows(out, document.rawCellGrid(), document.width(), document.height());
        out.append("  ],\n");
        out.append("  \"zoneLegend\": {\n");
        appendZoneLegend(out, document.zoneTypes());
        out.append("  },\n");
        out.append("  \"zones\": [\n");
        appendRows(out, document.rawZoneGrid(), document.width(), document.height());
        out.append("  ]\n");
        out.append("}\n");
        return out.toString();
    }

    private static void appendLegend(StringBuilder out, List<CellType> cellTypes) {
        for (int i = 0; i < cellTypes.size(); i++) {
            CellType type = cellTypes.get(i);
            out.append("    ").append(quote(String.valueOf(type.symbol()))).append(": { ");
            out.append("\"walkable\": ").append(type.walkable()).append(", ");
            out.append("\"blocksSight\": ").append(type.blocksSight());
            if (type.cover()) {
                out.append(", \"cover\": true");
            }
            out.append(" }");
            out.append(i < cellTypes.size() - 1 ? ",\n" : "\n");
        }
    }

    private static void appendZoneLegend(StringBuilder out, List<ZoneType> zoneTypes) {
        for (int i = 0; i < zoneTypes.size(); i++) {
            ZoneType type = zoneTypes.get(i);
            out.append("    ").append(quote(String.valueOf(type.symbol()))).append(": ");
            out.append(type.zoneName() == null ? "null" : quote(type.zoneName()));
            out.append(i < zoneTypes.size() - 1 ? ",\n" : "\n");
        }
    }

    private static void appendRows(StringBuilder out, char[][] grid, int width, int height) {
        for (int y = 0; y < height; y++) {
            out.append("    ").append(quote(new String(grid[y], 0, width)));
            out.append(y < height - 1 ? ",\n" : "\n");
        }
    }

    private static String quote(String value) {
        StringBuilder escaped = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\n' -> escaped.append("\\n");
                default -> escaped.append(c);
            }
        }
        return escaped.append('"').toString();
    }

    private static String defaultCellName(char symbol) {
        return switch (symbol) {
            case '.' -> "Open";
            case '#' -> "Wall";
            case 'o' -> "Cover";
            default -> "Custom (" + symbol + ")";
        };
    }

    private static char singleChar(String key, String field) {
        if (key.length() != 1) {
            throw new IllegalArgumentException(field + " must be exactly one character: '" + key + "'");
        }
        return key.charAt(0);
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

    private static void requireRowCount(List<String> rows, int expected, String field) {
        if (rows.size() != expected) {
            throw new IllegalArgumentException(
                    field + " must have exactly " + expected + " rows, has " + rows.size());
        }
    }

    private static void requireRowLength(String row, int expected, String field, int y) {
        if (row.length() != expected) {
            throw new IllegalArgumentException(
                    field + " row " + y + " has length " + row.length() + ", expected " + expected);
        }
    }
}
