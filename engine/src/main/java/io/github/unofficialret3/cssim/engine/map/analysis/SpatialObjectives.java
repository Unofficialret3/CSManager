package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * The effective authored+derived objective zone catalog for one map, plus each zone's
 * travel-distance field (roadmap §2.1-B) — kept as its own immutable value, separate
 * from {@link SpatialAtlas}'s pure static geometry, so installing a template's derived
 * zones (staging points, holds) never forces recomputing directional geometry, and a
 * derived-zone change can never silently share an atlas's stale objective index.
 *
 * Distances are multi-source Dijkstra fields reusing {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeComputer}'s exact
 * neighbor/step-cost semantics (the same rule {@link SpatialAtlas}'s connectivity
 * assumes) — in cell-length step-cost units, not seconds hardcoded to a movement
 * speed. This class computes one field per effective zone; it never builds an
 * all-pairs cell x cell route or visibility matrix.
 */
public final class SpatialObjectives {

    private final String contentHash;
    private final List<ZoneId> zones;
    private final Map<ZoneId, TravelTimeField> fields;
    private final Map<ZoneId, Set<Integer>> memberCellIds;
    // zone -> component root world id -> [best reachable cellId], used by
    // firstReachable's stable fallback lookup.
    private final Map<ZoneId, Map<Integer, int[]>> bestByComponent;

    private SpatialObjectives(String contentHash, List<ZoneId> zones, Map<ZoneId, TravelTimeField> fields,
            Map<ZoneId, Set<Integer>> memberCellIds, Map<ZoneId, Map<Integer, int[]>> bestByComponent) {
        this.contentHash = contentHash;
        this.zones = zones;
        this.fields = fields;
        this.memberCellIds = memberCellIds;
        this.bestByComponent = bestByComponent;
    }

    /**
     * Computes the effective objective catalog for a map: every authored zone found on
     * any cell, plus every derived zone registered via {@link
     * GridMap#withDerivedZones}, in lexical zone-name order.
     *
     * @param effectiveMap the map, with any derived zones already installed
     * @param atlas        the map's atlas — used only for component-aware fallback
     *                     grouping, never for a full cell x situation policy table
     * @return the resulting objectives catalog
     * @throws NullPointerException     if either argument is null
     * @throws IllegalArgumentException if {@code atlas}'s geometry hash does not match
     *                                   {@code effectiveMap}'s canonical geometry hash
     */
    public static SpatialObjectives compute(GridMap effectiveMap, SpatialAtlas atlas) {
        Objects.requireNonNull(effectiveMap, "effectiveMap");
        Objects.requireNonNull(atlas, "atlas");
        String liveGeometryHash = SpatialGeometryDigest.canonicalGeometryHash(effectiveMap);
        if (!atlas.identity().geometryHash().equals(liveGeometryHash)) {
            throw new IllegalArgumentException("Atlas geometry hash does not match the effective map");
        }

        TreeSet<String> zoneNames = new TreeSet<>();
        for (int y = 0; y < effectiveMap.height(); y++) {
            for (int x = 0; x < effectiveMap.width(); x++) {
                ZoneId zoneId = effectiveMap.cellAt(x, y).zoneId();
                if (zoneId != null) {
                    zoneNames.add(zoneId.value());
                }
            }
        }
        for (ZoneId derived : effectiveMap.derivedZones().keySet()) {
            zoneNames.add(derived.value());
        }

        List<ZoneId> zones = new ArrayList<>();
        Map<ZoneId, TravelTimeField> fields = new LinkedHashMap<>();
        Map<ZoneId, Set<Integer>> memberCellIds = new LinkedHashMap<>();
        Map<ZoneId, Map<Integer, int[]>> bestByComponent = new LinkedHashMap<>();
        int width = effectiveMap.width();
        for (String name : zoneNames) {
            ZoneId zoneId = new ZoneId(name);
            zones.add(zoneId);
            List<GridPosition> cells = effectiveMap.walkableCellsInZone(zoneId);
            Set<Integer> ids = new LinkedHashSet<>();
            for (GridPosition cell : cells) {
                ids.add(cell.y() * width + cell.x());
            }
            memberCellIds.put(zoneId, ids);
            if (cells.isEmpty()) {
                fields.put(zoneId, null);
                bestByComponent.put(zoneId, Map.of());
                continue;
            }
            TravelTimeField field = TravelTimeComputer.compute(effectiveMap, cells, cell -> 0.0);
            fields.put(zoneId, field);
            bestByComponent.put(zoneId, computeFallbackByComponent(atlas, field, width, effectiveMap.height()));
        }

        String digest = SpatialGeometryDigest.sha256Hex(
                atlas.identity().geometryHash() + "|" + SpatialGeometryDigest.effectiveZoneDigest(effectiveMap));
        return new SpatialObjectives(digest, List.copyOf(zones), fields, memberCellIds, bestByComponent);
    }

    private static Map<Integer, int[]> computeFallbackByComponent(SpatialAtlas atlas, TravelTimeField field,
            int width, int height) {
        Map<Integer, int[]> best = new LinkedHashMap<>();
        Map<Integer, double[]> bestDistance = new LinkedHashMap<>();
        Map<Integer, Integer> bestCell = new LinkedHashMap<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int worldId = y * width + x;
                if (atlas.cellId(new GridPosition(x, y)) != worldId) {
                    continue;
                }
                double distance = field.at(new GridPosition(x, y));
                if (Double.isInfinite(distance)) {
                    continue;
                }
                int component = atlas.component(worldId);
                double[] currentBest = bestDistance.get(component);
                if (currentBest == null || distance < currentBest[0]
                        || (distance == currentBest[0] && worldId < bestCell.get(component))) {
                    bestDistance.put(component, new double[]{distance});
                    bestCell.put(component, worldId);
                }
            }
        }
        for (Map.Entry<Integer, Integer> entry : bestCell.entrySet()) {
            best.put(entry.getKey(), new int[]{entry.getValue()});
        }
        return best;
    }

    /**
     * Returns a replay-stable digest of this effective objective catalog, combining
     * the atlas's geometry hash with the effective derived-zone digest — changes
     * whenever a derived zone's membership changes, even if every authored cell and
     * plan stays byte-identical.
     *
     * @return the content hash
     */
    public String contentHash() {
        return contentHash;
    }

    /**
     * Returns a conservative upper bound on the heap bytes this objectives catalog
     * retains: one dense {@code width * height} distance field per effective zone,
     * plus member-ID and component-fallback index overhead. Used by {@link
     * SpatialAtlasRepository} so its 32-MiB cap accounts for objective indexes too,
     * not only atlas geometry (roadmap §2.1-B review clarification).
     *
     * @return the estimated retained byte count
     */
    public long retainedBytesUpperBound() {
        long bytes = 64;
        for (Map.Entry<ZoneId, TravelTimeField> entry : fields.entrySet()) {
            TravelTimeField field = entry.getValue();
            if (field != null) {
                bytes += 32 + (long) field.width() * field.height() * 8;
            }
            bytes += 32 + (long) memberCellIds.getOrDefault(entry.getKey(), Set.of()).size() * 16;
            bytes += 32 + (long) bestByComponent.getOrDefault(entry.getKey(), Map.of()).size() * 24;
        }
        return bytes;
    }

    /**
     * Returns every effective zone (authored + derived) in lexical name order.
     *
     * @return the zone catalog
     */
    public List<ZoneId> zones() {
        return zones;
    }

    /**
     * Returns whether a cell belongs to a zone.
     *
     * @param zone   the zone to check
     * @param cellId a world cell ID
     * @return true if the cell is a walkable member of the zone
     * @throws IllegalArgumentException if {@code zone} is not part of this catalog
     */
    public boolean contains(ZoneId zone, int cellId) {
        java.util.Set<Integer> ids = memberCellIds.get(zone);
        if (ids == null) {
            throw new IllegalArgumentException("Unknown zone: " + zone);
        }
        return ids.contains(cellId);
    }

    /**
     * Returns a cell's travel distance to a zone.
     *
     * @param zone   the destination zone
     * @param cellId a world cell ID
     * @return the distance in cell-length step-cost units, or {@link
     *         Double#POSITIVE_INFINITY} if disconnected or the zone has no walkable cells
     * @throws IllegalArgumentException if {@code zone} is not part of this catalog
     */
    public double distanceCells(ZoneId zone, int cellId) {
        TravelTimeField field = fields.get(zone);
        if (field == null && !fields.containsKey(zone)) {
            throw new IllegalArgumentException("Unknown zone: " + zone);
        }
        if (field == null) {
            return Double.POSITIVE_INFINITY;
        }
        int width = field.width();
        return field.at(new GridPosition(cellId % width, cellId / width));
    }

    /**
     * Returns a stable, deterministic reachable representative of a zone within a
     * connectivity component — the nearest zone member by distance, tie-broken by the
     * lowest world cell ID — without running an A* search. Used as discovery's bounded
     * fallback when a candidate shortlist yields nothing legal.
     *
     * @param zone      the destination zone
     * @param component the observer's connectivity component (a {@link
     *                  SpatialAtlas#component} value)
     * @return the fallback cell's world ID, or {@code -1} if the zone has no reachable
     *         cell in that component
     * @throws IllegalArgumentException if {@code zone} is not part of this catalog
     */
    public int firstReachable(ZoneId zone, int component) {
        Map<Integer, int[]> byComponent = bestByComponent.get(zone);
        if (byComponent == null) {
            throw new IllegalArgumentException("Unknown zone: " + zone);
        }
        int[] entry = byComponent.get(component);
        return entry == null ? -1 : entry[0];
    }

    /**
     * Returns a zone's walkable member cells as world cell IDs, in ascending order —
     * the bounded "indexed entries" {@link SpatialDiscovery} inspects.
     *
     * @param zone the zone to look up
     * @return sorted member world cell IDs
     * @throws IllegalArgumentException if {@code zone} is not part of this catalog
     */
    public List<Integer> memberCellIdsSorted(ZoneId zone) {
        java.util.Set<Integer> ids = memberCellIds.get(zone);
        if (ids == null) {
            throw new IllegalArgumentException("Unknown zone: " + zone);
        }
        return ids.stream().sorted().toList();
    }
}
