package io.github.unofficialret3.cssim.engine.map;

/** Builds small, fully-open-except-walls test maps from ASCII rows, for unit tests. */
final class TestMaps {

    private TestMaps() {
    }

    /**
     * Builds a map from ASCII rows using {@code '.'} for walkable/open and {@code '#'}
     * for wall cells. Every cell gets the same (unused) zone, since these maps are only
     * for exercising pathfinding/movement geometry.
     *
     * @param rows one string per row, each the same length
     * @return the loaded map, with {@code cellSize} 32 and {@code mapId} {@code "test"}
     */
    static GridMap openMap(String... rows) {
        int height = rows.length;
        int width = rows[0].length();

        StringBuilder cellsJson = new StringBuilder("[");
        for (int i = 0; i < rows.length; i++) {
            cellsJson.append('"').append(rows[i]).append('"');
            if (i < rows.length - 1) {
                cellsJson.append(',');
            }
        }
        cellsJson.append(']');
        String zonesJson = cellsJson.toString().replace('#', '.');

        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": %d,
                  "height": %d,
                  "legend": {
                    ".": { "walkable": true,  "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": %s,
                  "zoneLegend": { ".": null },
                  "zones": %s
                }
                """.formatted(width, height, cellsJson, zonesJson);
        return GridMapLoader.load(json);
    }
}
