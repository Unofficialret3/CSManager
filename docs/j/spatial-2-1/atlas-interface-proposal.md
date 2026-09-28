# Task 2 atlas interface proposal

Read-only source/design investigation, 2026-09-27. Controller decides the final interface. No JVM, benchmark or test execution was performed. This proposal follows Task 2 and the design's review clarifications; it does not establish their acceptance.

## Recommended separation

Use one immutable `SpatialAtlas` for authored static geometry and one immutable `SpatialObjectives` for the effective authored/derived objective catalog. They can be exposed through one `SpatialContext`. This avoids rebuilding directional geometry when template zones are installed and prevents derived-zone changes from silently sharing an incorrect objective index.

`GridMap.withDerivedZones` leaves `cellAt(...).zoneId()` unchanged. Derived zones cannot currently be enumerated publicly. Add an immutable accessor `Map<ZoneId, List<GridPosition>> derivedZones()` (or an effective `zoneCells()` catalog) with complete Javadoc. Canonicalization must sort names and row-major cell IDs, deduplicate cells and validate bounds/walkability. Existing `withDerivedZones` currently validates neither bounds nor walkability; atlas loading must reject invalid objective cells with a clear error, and tests should protect this boundary. Do not infer derived zone membership from `cellAt` or `zoneNeighbors`.

Keep the atlas independent of actions, players, role weights and hazards. The action evaluator owns desirability. A cell's walkability, blocksSight and cover flag are separate facts; no directional value is a damage multiplier.

## Suggested signatures

The following are design signatures, not committed implementation code:

```java
// engine.map.analysis
record SpatialIdentity(int schemaVersion, String analyzerVersion,
        String geometryHash, String movementModel, String losModel) {}

final class SpatialAtlas {
    SpatialIdentity identity();
    int cellCount();                      // all walkable cells
    int cellId(GridPosition cell);        // y * width + x; -1 if not walkable
    GridPosition cell(int cellId);        // rejects invalid/nonwalkable ID
    int component(int cellId);
    boolean reachable(int firstId, int secondId);
    CellGeometry geometry(int cellId);    // bounded immutable value/view
    List<Approach> approaches(int cellId);// fixed maximum, stable order
    long retainedBytesUpperBound();
}
record Approach(int anchorId, int angularBin, double rangeCells,
        boolean visibilityBoundary) {}
record CellGeometry(int component, int flags, double clearanceCells,
        int neighborCount, int escapeBranchCount) {}

final class SpatialObjectives {
    String contentHash();
    List<ZoneId> zones();                 // lexical order
    boolean contains(ZoneId zone, int cellId);
    double distanceCells(ZoneId zone, int cellId); // infinity if disconnected
    int firstReachable(ZoneId zone, int component); // stable fallback or -1
}

record DiscoveryQuery(int observerId, ZoneId objective,
        int commitmentId, List<Integer> criticalIds,
        List<Integer> supportAnchors, int requestedLimit) {}
record DiscoveryResult(List<Integer> candidateIds,
        int fallbackId, int inspectedEntries, String fallbackReason) {}

// Discovery uses geometry/index facts; final dynamic scoring is a separate owner.
DiscoveryResult discover(SpatialAtlas atlas, SpatialObjectives objectives,
        DiscoveryQuery query);

SpatialAtlas SpatialAtlasComputer.compute(GridMap authoredMap);
SpatialObjectives SpatialObjectives.compute(GridMap effectiveMap, SpatialAtlas atlas);
String SpatialAtlasJson.encode(SpatialAtlas atlas);
SpatialAtlas SpatialAtlasJson.decode(String json, GridMap expectedMap);
SpatialAtlas SpatialAtlasRepository.resolve(GridMap map, Optional<String> suppliedJson);
```

The repository is a bounded, synchronized deterministic cache owner, not match state. Cache keys include canonical geometry and analyzer identity; objectives additionally use their own effective-zone hash. A cache hit/miss/eviction cannot change results. Store immutable values only, exclude cached contexts from equality of decisions, and cap total retained bytes, not just map count. A process-local 32-MiB cap for active atlas/index payloads is practical only after conservative retained-size accounting; transient decoded JSON and caller-held values also contribute to peak RSS. Explicitly account for values held by loaded pools after eviction. Avoid duplicate analysis per parallel worker by populating at pool load before simulation.

## Geometry identity and replay

Canonical geometry digest includes width, height, cell size, and every row-major cell's walkable/blocksSight/cover/authored-zone facts. Exclude pool alias and source filename. Use explicit canonical JSON or length-prefixed UTF-8 fields, not ambiguous colon concatenation. Geometry hash equality must survive authored `untitled` to pool `MapN` remapping. Effective derived-zone digest includes sorted zone names and deduplicated sorted cell IDs separately.

`RoundContent.hash` currently includes cell strings and map ID but omits derived-zone mappings. Append an explicit spatial reconstruction identity (schema/analyzer/movement/LOS), canonical geometry digest and effective-zone digest. This pins identical deterministic reconstruction without loading artifacts inside replay hashing. `FullMatchManifest` already calls `RoundContent.hash`; round ReplayWriter/ReplayLoader do likewise. Therefore one content-contract change covers both paths. Tests must change a derived-zone coordinate while keeping authored cells/plans unchanged and assert rejection. Preserve map-ID checks for actual replay identity even though atlas caching ignores aliases.

A loaded artifact must be byte-for-byte equivalent in decisions to reconstruction under its declared algorithm version. Supplied missing-required-field/unknown-version/wrong-hash/out-of-range/duplicate-ID/nonfinite-data artifacts fail, rather than silently falling back. Validate component labels, exact coverage, bounded arrays, legal anchors and scalar bounds. Canonical payload checksum detects accidental corruption; it does not by itself establish that externally authored feature values are correct. Resolve whether production artifacts are trusted build outputs or require semantic recomputation. Deterministic reconstruction is the explicit missing-custom-map path, not an error recovery for supplied corrupt data. Active Map1–Map7 should load supplied packaged artifacts in MatchInputs before warm timing; install task must package them.

## Storage and generation

Use grid-index IDs for stable world anchors, plus `int[width*height]` dense-index mapping with -1 for nonwalkable and packed per-walkable-cell arrays. Avoid one object per cell per direction. Component/flags/range/anchor arrays and flat offset tables give linear storage. Diagnostic records may be materialized only for bounded queries.

1. Enumerate every walkable cell row-major, including unzoned, disconnected and sight-blocking walkable cells. Flood components using `Pathfinder.walkableNeighbors`; component IDs are the minimum row-major member ID. Record isolated and sight-blocking flags.
2. Compute clearance by distance to nonwalkable geometry/bounds. Distinguish immediate movement degree from useful escape connectivity: raw eight-neighbor count is not eight independent exits. Use cardinal sectors/branches plus short bounded floods after excluding the immediate approach; label this explicitly as a local escape approximation, with fixtures distinguishing a room/dead-end/corridor/junction. Do not call it global vertex connectivity.
3. Compute directional opportunities with a fixed, versioned integer stencil (for example 16 sectors, fixed radii through 24 cells). Candidate endpoints must be walkable and tested with authoritative `LineOfSight.isVisible` and `StaticSightBlocker`. Include visible boundaries where neighboring walkable cells become occluded. Retain a fixed maximum per sector/observer with stable distance/ID ties. A strict finite stencil is linear in cell count; it can miss narrow openings. Record sample support and compare sampled shortlists against exact local queries offline. Enrich the stencil or boundary anchors if misses fail acceptance; do not claim rays cover every possible visible approach.
4. Use endpoint-aware authoritative LOS: a sight-blocking walkable observer or target is not automatically invisible. Bresenham diagonal flank tests still apply. Never replace LOS with a simplistic ray-length formula or conflate movement-connected with visible.
5. Compute multi-source Dijkstra fields from useful authored objectives/spawns with `TravelTimeComputer` neighbor semantics. Store distance in cell-length units, not seconds hardcoded to player speed. Effective derived zones receive bounded additional fields/indexes during content loading; alternatively serialize their separately stamped objective artifact. Avoid a distance field for each individual cell. Arbitrarily many custom derived zones need an explicit size bound/lazy bounded cache, with deterministic rebuild.
6. Construct spatial tiles and objective/component member lists, sorted feature extrema and approach-boundary representatives. Store component-aware fallback lookup. No all-pairs routes/visibility. Serialized unreachable distances use null/sentinel, never invalid JSON Infinity.

Conservative example: 22,000 total active walkable cells × (roughly 32 scalar bytes + 16 directions × 16 bytes) is around 6.1 MiB before objective fields/indexes/Java headers. This is arithmetic only; actual full object accounting and generation timings remain required. A 16-sector × radius stencil may be several million authoritative ray checks; the 120-second generation cap must be measured, not asserted.

## Candidate limit and regret: what can be promised

An index can satisfy the 32-candidate work bound without scoring every map cell at runtime. Suggested deterministic quotas: preserve current legal commitment and critical objective targets first; add reachable nearby/tile representatives, objective/component static-feature extrema, visible approach/hold anchors, and candidates near a few permitted teammate support anchors. Deduplicate, then fill unused slots from stable indexed lists. All candidates share the observer's connected component and pass cheap legality tests. Cap entries inspected as well as candidates returned (e.g. a declared 128 index entries); otherwise filtering may conceal an all-cell scan. Reserve one slot for `firstReachable` fallback when no useful shortlist candidate survives. A full zone remains reachable even when every cell is softly reserved.

An arbitrary dynamic scorer cannot have a universal 0.10 regret guarantee from a static top-32 index: a teammate, threat or deadline can make an omitted cell uniquely optimal. Neither reservoir sampling nor static top-feature lists prove the guarantee. The design only declares this limit for controlled and fixed active-map sampled queries. Meet it empirically against an offline exhaustive evaluator using the actual normalized score span, preserve every miss, and improve candidate discovery if it fails. This remains Task 3 evidence because the score is not yet defined. Task 2 can independently verify reachability completeness and critical-target retention and compare exact LOS discovery against its geometric stencil.

A stronger score-dependent branch-and-bound index could use per-tile min/max feature bounds and distance bounds to prune; but arbitrary LOS/support terms make useful upper bounds difficult, and worst-case work is unbounded without a cap. Do not quietly introduce it as proof of 32 candidates. Use it only with explicit bounded node visits and fall back to the same empirical regret acceptance.

The phrase 'zero missed legal objective-critical targets' needs a bounded definition: the planted bomb cell, pickup cell, dedicated interaction target and any explicitly required approach target fit the budget; every legal planting cell cannot all be mandatory when a site contains more than 32 cells. Preserve the exact interaction target where one exists, and define a legal representative for a plant-zone objective. If a caller supplies more mandatory IDs than the remaining budget, reject the query contract or report its unsupported status; never silently drop critical targets.

Detailed A* is owned by the later review budget, not discovery. Component-aware fallback requires zero A* searches during scanning; at most four detailed routes total are then shared across destination and route selection, including direct/risk alternatives and reserved fallback. Atlas objective distances are optimistic/static travel facts; exact feasibility/deadline testing still uses the actual continuous start and final route.

## Narrow implementation order

Implement and test identity/coverage/components/codec first, with custom malformed/derived-zone fixtures. Next add directional features/objective indexes and generator. Integrate pool loading/replay identity and conservative byte accounting. Generate seven artifacts once baseline quiet period ends, then run exact-query/coverage/serialization/cache equivalence tests and independent review. Leave candidate regret assertions for the real Task 3 scorer; a synthetic scorer must not substitute for it.
