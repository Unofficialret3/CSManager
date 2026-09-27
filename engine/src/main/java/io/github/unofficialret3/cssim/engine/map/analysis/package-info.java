/**
 * Derives per-map routing, timing and tactic-eligibility facts from a {@link
 * io.github.unofficialret3.cssim.engine.map.GridMap}'s own geometry (roadmap gate
 * 2, docs/superpowers/specs/2026-09-25-gate2-organic-tactics-design.md) — pure Java,
 * zero dependencies, computed once per map and never inside a match (see {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson} for the
 * stamped-file contract that enforces this). {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas} and {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.SpatialObjectives} (roadmap
 * §2.1-B) extend this with an exhaustive walkable-cell atlas — stable row-major IDs,
 * connectivity components, bounded directional approaches and objective travel
 * fields — shared read-only across rounds/matches via {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository}.
 */
package io.github.unofficialret3.cssim.engine.map.analysis;
