# CLAUDE.md

CS Match Engine — a deterministic, headless CS-style match simulator plus a manager
game built on top of it. This file is the short, operational rulebook. The full
architecture, module design, backlog, and rationale live in **`roadmap.md`** — read it
before any non-trivial change, especially before touching `engine/`.

## Determinism — non-negotiable

The engine is a pure function `(MatchSetup, Seed) → EventStream`. Same seed ⇒
byte-identical result, on Windows and on Mac. These rules are never broken:

- **Exactly one RNG instance per match**, passed through explicitly. Never
  `Math.random()`, never `ThreadLocalRandom`, never a static `Random` field.
- The RNG is consumed in a **fixed order per tick** (e.g. always players 0…9
  ascending). Changing consumption order shifts the entire downstream stream.
- **No `HashMap`/`HashSet` in decision-relevant code.** Iteration order is not
  guaranteed stable. Use `ArrayList`, `LinkedHashMap`, or sort explicitly.
- **No `System.currentTimeMillis()` / `nanoTime()` inside `engine`.** Time is
  exclusively `tickIndex` (fixed timestep, `TICK_MS = 100`).
- **No parallelism inside a single match.** Parallelize across matches only,
  in the batch runner (`parallelStream` over seeds).

A replay is `Seed + MatchSetup` (soon `Seed + MatchSetup + input sequence`, once
human/IGL decisions at `DecisionPoint`s are recorded — see roadmap.md 1.9) — never
stored frames.

## Module boundary — enforced by Gradle, not discipline

`engine` must never gain a `project(...)` dependency on anything else — it must stay
pure Java with zero dependencies (check each module's `build.gradle.kts` for the
current dependency graph). If a change to `engine/build.gradle.kts` adds one, that
change is wrong.

Within `engine`, changes to `combat/`, `perception/`, and `ai/` should only be made
with explicit go-ahead — that's where the emergent behavior of the simulation lives,
and it needs to stay debuggable by a human who holds the whole model in their head.

## Engine output

The engine emits a typed `EventStream` (see `engine.core.Event`'s `permits` list for
the current set). It never renders anything and knows nothing about a renderer.
Live / Fast-Forward / Instant are not engine features — they're just how fast a
consumer drains the stream.

## Spatial AI

- `data/maps/analysis/spatial/*.spatial.json` are generated, geometry-stamped artifacts.
  After any change to a map in `data/maps` or to `SpatialAtlasComputer`, regenerate them
  with `./gradlew :tools:regenerateSpatialAtlas`. A stale supplied artifact is rejected at
  load, never silently recomputed. Frozen Map1–Map7 content must not change without
  re-review (hashes in `docs/j/THROUGH-J-COMPLETION.md`).
- Spatial diagnostics (`Engine.spatialSnapshots()`, the viewer overlay) are read-only
  observers: they must never consume RNG, trigger rescoring or change a decision. All
  route searches go through the shared four-query `RouteBudget`; do not add a second
  budget or call `Pathfinder` from `TacticalAi` directly.

## Documentation

Every public class, method, and record component gets a Javadoc comment. For methods:
document what it does, `@param` for every parameter, `@return` for non-void methods,
`@throws` for any exception a caller could reasonably hit (including unchecked ones
worth knowing about, e.g. `IllegalArgumentException` from a bounds check). Package-
private/internal members get at least a one-line comment explaining why they're
restricted (see `MatchState.advanceTick()` for the pattern).

## Stack

- `data/` — JSON (maps, weapons, rosters, AI weights)
- `persistence/` — SQLite savegames (`sqlite-jdbc`); the only module with a JDBC dependency

## Source of truth

Active work is **Roadmap 2 — Manager / K+** as of 2026-10-10. Read
`roadmap2manager.md` for the manager backlog and current order. `roadmap.md` retains
engine architecture and determinism requirements. Gate 6 human acceptance remains
outstanding in `docs/j/THROUGH-J-COMPLETION.md`; the phase transition is not its sign-off.
Supporting documentation is indexed in `docs/README.md`.

`roadmap.md` is authoritative for architecture, module structure, the attribute
model, the backlog, and all Definition-of-Done criteria. When in doubt, it wins over
this file.

`DECISIONS.md` logs the *why* behind project-specific choices the roadmap leaves open
(build tooling, package layout, naming) — check it before re-litigating something that
looks arbitrary at first glance.
