/**
 * Derives per-map routing, timing and tactic-eligibility facts from a {@link
 * io.github.unofficialret3.cssim.engine.map.GridMap}'s own geometry (roadmap gate
 * 2, docs/superpowers/specs/2026-09-25-gate2-organic-tactics-design.md) — pure Java,
 * zero dependencies, computed once per map and never inside a match (see {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson} for the
 * stamped-file contract that enforces this).
 */
package io.github.unofficialret3.cssim.engine.map.analysis;
