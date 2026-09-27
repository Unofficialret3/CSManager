package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A bounded, synchronized, deterministic cache for {@link SpatialAtlas}/{@link
 * SpatialObjectives} (roadmap §2.1-B) — not match state: a cache hit, miss or
 * eviction can change how much work {@link #resolve} does, never what it returns.
 * Cache keys are canonical geometry/analyzer/objective identity, so a hit is valid
 * independent of the map's pool alias.
 *
 * A supplied artifact is validated by {@link SpatialAtlasJson#decode} and either
 * accepted as-is or rejected outright — this repository never falls back to silent
 * reconstruction for a supplied-but-invalid artifact. Reconstruction ({@link
 * SpatialAtlasComputer#compute}) is used only when no artifact is supplied at all
 * (the documented missing-custom-map path), and is itself fully deterministic, so a
 * miss followed by a rebuild is guaranteed to equal any other rebuild of the same
 * geometry.
 *
 * Retained bytes are tracked via {@link SpatialAtlas#retainedBytesUpperBound()} (a
 * conservative estimate, not serialized size) and capped at {@link
 * #DEFAULT_MAX_RETAINED_BYTES} for {@link #ACTIVE}; eviction is least-recently-used,
 * which is deterministic given a deterministic access sequence and — per this class's
 * own contract — never observable in a resolved atlas's content, only in whether a
 * later call recomputes.
 */
public final class SpatialAtlasRepository {

    /** The default cap this class enforces for {@link #ACTIVE}: roadmap §2.1-B's
     *  32-MiB active-map retained-size budget. */
    public static final long DEFAULT_MAX_RETAINED_BYTES = 32L * 1024 * 1024;

    /** The process-wide repository instances (Map1-Map7 and any custom map) resolve
     *  through during a match, so immutable atlases/objectives are shared rather than
     *  recomputed per round or per parallel batch worker. */
    public static final SpatialAtlasRepository ACTIVE = new SpatialAtlasRepository(DEFAULT_MAX_RETAINED_BYTES);

    private final long maxRetainedBytes;
    private final LinkedHashMap<String, SpatialAtlas> atlasCache;
    private final Map<String, Long> atlasBytes;
    private final LinkedHashMap<String, SpatialObjectives> objectivesCache;
    private final Map<String, Long> objectivesBytes;
    private long retainedAtlasBytes;
    private long retainedObjectivesBytes;

    /**
     * Creates a repository with a custom retained-byte cap — package-private, for
     * tests exercising eviction without waiting for 32 MiB of real content.
     *
     * @param maxRetainedBytes the retained-byte cap
     */
    SpatialAtlasRepository(long maxRetainedBytes) {
        this.maxRetainedBytes = maxRetainedBytes;
        this.atlasCache = new LinkedHashMap<>(16, 0.75f, true);
        this.atlasBytes = new LinkedHashMap<>();
        this.objectivesCache = new LinkedHashMap<>(16, 0.75f, true);
        this.objectivesBytes = new LinkedHashMap<>();
    }

    /**
     * Resolves an atlas for a map: a supplied artifact is strictly validated and used
     * as-is, or — if none is supplied — deterministically reconstructed. Either way,
     * the result is cached by canonical geometry/analyzer identity for reuse.
     *
     * @param map          the live map to resolve an atlas for
     * @param suppliedJson a packaged artifact's JSON text, if one exists for this map;
     *                     {@link Optional#empty()} for the documented missing-custom-map
     *                     reconstruction path
     * @return the resolved, validated atlas
     * @throws NullPointerException     if either argument is null
     * @throws IllegalArgumentException if {@code suppliedJson} is present but fails
     *                                   {@link SpatialAtlasJson#decode}'s validation —
     *                                   never silently recomputed in that case
     */
    public synchronized SpatialAtlas resolve(GridMap map, Optional<String> suppliedJson) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(suppliedJson, "suppliedJson");
        String geometryHash = SpatialGeometryDigest.canonicalGeometryHash(map);
        String key = geometryHash + "|" + SpatialAtlasComputer.ANALYZER_VERSION;
        SpatialAtlas cached = atlasCache.get(key);
        if (cached != null) {
            return cached;
        }
        SpatialAtlas atlas = suppliedJson.isPresent()
                ? SpatialAtlasJson.decode(suppliedJson.get(), map)
                : SpatialAtlasComputer.compute(map);
        long bytes = atlas.retainedBytesUpperBound();
        atlasCache.put(key, atlas);
        atlasBytes.put(key, bytes);
        retainedAtlasBytes += bytes;
        evictAtlasesIfNeeded();
        return atlas;
    }

    /**
     * Resolves the effective objectives catalog for a map and its atlas, cached by
     * geometry/objective identity so installing the same derived zones twice reuses
     * one computation.
     *
     * @param effectiveMap the map, with any derived zones already installed
     * @param atlas        the map's atlas, from {@link #resolve}
     * @return the resolved objectives catalog
     * @throws NullPointerException     if either argument is null
     * @throws IllegalArgumentException if delegated from {@link SpatialObjectives#compute}
     */
    public synchronized SpatialObjectives resolveObjectives(GridMap effectiveMap, SpatialAtlas atlas) {
        Objects.requireNonNull(effectiveMap, "effectiveMap");
        Objects.requireNonNull(atlas, "atlas");
        String key = atlas.identity().geometryHash() + "|" + SpatialGeometryDigest.effectiveZoneDigest(effectiveMap);
        SpatialObjectives cached = objectivesCache.get(key);
        if (cached != null) {
            return cached;
        }
        SpatialObjectives objectives = SpatialObjectives.compute(effectiveMap, atlas);
        long bytes = objectives.retainedBytesUpperBound();
        objectivesCache.put(key, objectives);
        objectivesBytes.put(key, bytes);
        retainedObjectivesBytes += bytes;
        evictObjectivesIfNeeded();
        return objectives;
    }

    /**
     * Returns the conservative total retained bytes this repository currently
     * accounts for across every cached atlas and objectives catalog — used by
     * tests/measurement to compare against {@link #DEFAULT_MAX_RETAINED_BYTES}.
     *
     * @return the total retained bytes
     */
    public synchronized long retainedBytes() {
        return retainedAtlasBytes + retainedObjectivesBytes;
    }

    /**
     * Returns how many atlases this repository currently retains — used by eviction
     * tests to observe the bound taking effect.
     *
     * @return the resident atlas count
     */
    public synchronized int residentAtlasCount() {
        return atlasCache.size();
    }

    private void evictAtlasesIfNeeded() {
        var iterator = atlasCache.entrySet().iterator();
        while (totalRetainedBytes() > maxRetainedBytes && iterator.hasNext()) {
            var eldest = iterator.next();
            iterator.remove();
            Long bytes = atlasBytes.remove(eldest.getKey());
            if (bytes != null) {
                retainedAtlasBytes -= bytes;
            }
        }
    }

    private void evictObjectivesIfNeeded() {
        var iterator = objectivesCache.entrySet().iterator();
        while (totalRetainedBytes() > maxRetainedBytes && iterator.hasNext()) {
            var eldest = iterator.next();
            iterator.remove();
            Long bytes = objectivesBytes.remove(eldest.getKey());
            if (bytes != null) {
                retainedObjectivesBytes -= bytes;
            }
        }
    }

    private long totalRetainedBytes() {
        return retainedAtlasBytes + retainedObjectivesBytes;
    }
}
