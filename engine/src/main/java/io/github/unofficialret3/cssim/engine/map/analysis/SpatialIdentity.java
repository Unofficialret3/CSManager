package io.github.unofficialret3.cssim.engine.map.analysis;

import java.util.Objects;

/**
 * The full identity of one {@link SpatialAtlas} (roadmap §2.1-B): which schema shape
 * produced it, which analyzer algorithm version, which map geometry it describes, and
 * which movement/line-of-sight assumptions its directional and travel features rely
 * on. Two atlases with equal {@code SpatialIdentity} are guaranteed byte-identical in
 * every decision-relevant feature they expose — this is the value replay provenance
 * pins (see {@code engine.replay.RoundContent#hash}) so a loaded artifact can never
 * silently diverge from what deterministic reconstruction would have produced.
 *
 * @param schemaVersion  the {@link SpatialAtlasJson} on-disk schema version
 * @param analyzerVersion the {@link SpatialAtlasComputer} algorithm version that
 *                        produced this atlas's features
 * @param geometryHash    {@link SpatialGeometryDigest#canonicalGeometryHash}'s digest
 *                        of the source map's dimensions and every cell's
 *                        walkable/blocksSight/cover/authored-zone facts — independent
 *                        of the map's pool alias or source filename
 * @param movementModel   an identifier for the neighbor/step-cost rules this atlas's
 *                        connectivity and travel features assume (currently
 *                        {@link SpatialAtlasComputer#MOVEMENT_MODEL})
 * @param losModel        an identifier for the line-of-sight rules this atlas's
 *                        directional approach features were validated against
 *                        (currently {@link SpatialAtlasComputer#LOS_MODEL})
 */
public record SpatialIdentity(
        int schemaVersion, String analyzerVersion, String geometryHash, String movementModel, String losModel) {

    /**
     * Validates that every field is present.
     *
     * @throws NullPointerException     if any string argument is null
     * @throws IllegalArgumentException if {@code schemaVersion} is negative, or any
     *                                   string argument is blank
     */
    public SpatialIdentity {
        Objects.requireNonNull(analyzerVersion, "analyzerVersion");
        Objects.requireNonNull(geometryHash, "geometryHash");
        Objects.requireNonNull(movementModel, "movementModel");
        Objects.requireNonNull(losModel, "losModel");
        if (schemaVersion < 0) {
            throw new IllegalArgumentException("schemaVersion must be nonnegative");
        }
        if (analyzerVersion.isBlank() || geometryHash.isBlank() || movementModel.isBlank() || losModel.isBlank()) {
            throw new IllegalArgumentException("identity fields must not be blank");
        }
    }
}
