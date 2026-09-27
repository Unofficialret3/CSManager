/# Gate 2: Organic Tactical Library Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give Map1–Map7 a full T/CT tactical library (gate 2 of `docs/j/THROUGH-J-COMPLETION.md`) without hand-authoring per-map content: a map analyzer derives routes/entries/timing from geometry, generic templates turn that into real `GameplanPlan`s, and a scored, personality-driven IGL makes the mid-round decision the engine currently can't (including after death).

**Architecture:** `engine.map.analysis` computes a stamped, once-per-map `MapAnalysis` (travel times, site entries, control point, contact timing) purely from `GridMap` geometry. `engine.tactics` templates reference that analysis instead of hardcoded zone names; a `TemplateInstantiator` turns them into ordinary `GameplanPlan`s — T's "Default" is one merged plan whose mid-round options (split-A/B, push-A/B) are `TransitionKind.CALLER_ISSUED` transitions already scaffolded but unused in production content; each CT setup is its own small plan with its own rotate/retake/save follow-ups. A new `engine.igl.MidRoundCaller` scores those `CALLER_ISSUED` options (reusing the existing `CallPredicate` hierarchy for eligibility) using a new `patience` trait alongside `IglProfile`'s existing fields, and keeps deciding after the IGL's death via a small, targeted relay/delivery relaxation.

**Tech Stack:** Java 21 records/sealed interfaces (existing `engine` conventions), zero new dependencies in `engine`; JavaFX for the `tools` editor view (already a `tools` dependency); the project's own hand-rolled JSON codec style (`TacticsJson`/`GameplanLoader`), not a library.

**Spec:** `docs/superpowers/specs/2026-09-25-gate2-organic-tactics-design.md`

## Global Constraints

- **Determinism (`CLAUDE.md`):** exactly one `Rng` per match; no `HashMap`/`HashSet` in decision-relevant code (use `ArrayList`/`LinkedHashMap`/sorted); no `System.currentTimeMillis()`/`nanoTime()` in `engine`; no parallelism inside a match; RNG consumed in a fixed, documented order every tick.
- **Module boundary:** `engine` stays dependency-free; `engine.map.analysis` is pure Java with zero new dependencies.
- **Protected areas:** changes inside `combat/`, `perception/`, `ai/` need explicit go-ahead — already given in-conversation for this plan's `perception/Comms.java` and `ai/GameplanPhaseExecutor.java` changes (Phases 4–5 below); do not extend that go-ahead to any other file in those packages.
- **Documentation (`CLAUDE.md`):** every new public class/method/record component gets full Javadoc (`@param`/`@return`/`@throws` as applicable); package-private members get at least a one-line reason comment.
- **No neural network / reinforcement learning** anywhere in this plan; parameter tuning is gate 4's job, behind the explicit knob set this plan builds but does not use to change shipped content (Phase 6, Task 31 is a labeled pilot only).
- **Eligibility is a hard gate, never faked:** a template ineligible on a map/site produces no instance, with a recorded reason — never a degraded or reused-elsewhere instance.
- **Reuse over duplication:** the existing `CallPredicate` sealed hierarchy (`OwnSurvivorCount`, `EnemyConfidenceInZoneAtLeast`, `EstimatedResistanceAtMost`, `AllOf`/`AnyOf`) is reused for CALLER_ISSUED eligibility gates — do not invent parallel predicate types for checks these already express.

## Review Focus

- **A map with no real control point** (e.g. two sites connected only by site-adjacent corridors, no shared hub): heavy-mid must be absent, not silently anchored on the largest zone regardless of relevance (Phase 1, Task 5).
- **A site with exactly one CT-side entry:** retake-A/B must be ineligible on that site, not instantiated with a single-angle "retake" that can never be the multi-angle tactic it claims to be (Phase 1, Task 4; Phase 3, Task 19/20).
- **A stamped analysis file going stale** (map edited, analysis not regenerated): match/batch loading must fail loudly on the hash mismatch, never silently simulate against outdated routes (Phase 1, Task 9).
- **A dead IGL's mid-round call must never see through a live teammate's eyes:** moving an enemy that nobody can currently see must not change what a dead IGL calls — only delivered reports and pre-death beliefs may move the decision (Phase 5, Task 27's leakage test).
- **The scored caller must not oscillate:** two options scoring within noise of each other on consecutive ticks must not flip the call back and forth — the margin-over-keep-current rule plus `MIN_PHASE_DURATION_TICKS` must actually prevent this in a repeated-evaluation test, not just in a single-tick unit test (Phase 4, Task 25's hysteresis test).

---

## Phase 1 — Map analyzer and derived zone layer

Everything downstream (templates, editor view, mid-round eligibility) reads `MapAnalysis`. This phase has no dependency on later phases and is independently testable end to end: given a map, it produces a validated, stamped analysis file.

### Task 1: `GridMap` derived-zone support

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/GridMap.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/GridMapDerivedZoneTest.java`

**Interfaces:**
- Produces: `GridMap.withDerivedZones(Map<ZoneId, List<GridPosition>> derivedZones) -> GridMap` (public); `walkableCellsInZone(ZoneId)`/`zoneCenter(ZoneId)` transparently resolve derived IDs first, falling back to the existing cell scan for authored IDs.

Derived regions (entries, staging points, the control point) must be addressable as `ZoneId`s — the same type `GameplanSlot.zoneObjective()` and `ZoneObjective.zone()` already use — without colliding with authored per-cell labels. `GridMap` stays immutable; `withDerivedZones` returns a new instance sharing the existing `cells`/`zoneAdjacency` and adding a derived-zone lookup table. `engine.map.analysis` is a *separate* package from `engine.map`, so it cannot reach a package-private constructor — this method must be `public`.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class GridMapDerivedZoneTest {

    private static GridMap fourByFourAllWalkable() {
        Cell[][] cells = new Cell[4][4];
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                cells[y][x] = new Cell(true, false, null, false);
            }
        }
        return GridMapLoader.loadForTesting(new MapId("derived-zone-test"), 32, 4, 4, cells);
    }

    @Test
    void derivedZoneResolvesWalkableCellsWithoutTouchingAuthoredCells() {
        GridMap base = fourByFourAllWalkable();
        GridPosition a = new GridPosition(0, 0);
        GridPosition b = new GridPosition(1, 0);
        ZoneId derived = new ZoneId("__derived:TEST_ENTRY");
        GridMap withDerived = base.withDerivedZones(Map.of(derived, List.of(a, b)));

        assertEquals(List.of(a, b), withDerived.walkableCellsInZone(derived));
        // The base map is untouched - the same lookup on it finds nothing.
        assertTrue(base.walkableCellsInZone(derived).isEmpty());
        // Authored-zone-style lookups on the derived map still work unchanged.
        assertTrue(withDerived.walkableCellsInZone(new ZoneId("A_SITE")).isEmpty());
    }

    @Test
    void zoneCenterWorksForADerivedZone() {
        GridMap base = fourByFourAllWalkable();
        ZoneId derived = new ZoneId("__derived:TEST_ENTRY");
        GridMap withDerived = base.withDerivedZones(
                Map.of(derived, List.of(new GridPosition(0, 0), new GridPosition(1, 0))));
        Position center = withDerived.zoneCenter(derived);
        assertEquals(32.0, center.x(), 0.001); // midpoint of two adjacent 32-unit cells
        assertEquals(16.0, center.y(), 0.001);
    }

    @Test
    void derivedZoneIdCollidingWithAnAuthoredZoneIsRejected() {
        Cell[][] cells = new Cell[1][1];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        GridMap base = GridMapLoader.loadForTesting(new MapId("collision-test"), 32, 1, 1, cells);
        assertThrows(IllegalArgumentException.class, () ->
                base.withDerivedZones(Map.of(new ZoneId("A_SITE"), List.of(new GridPosition(0, 0)))));
    }
}
```

`GridMapLoader.loadForTesting(...)` does not exist yet either — add it as a package-private test seam on `GridMapLoader` (same package, `engine.map`) that skips file parsing and directly calls `GridMap`'s package-private constructor, since no test-only public map-building API currently exists and every other `GridMap` in the codebase comes from real map JSON.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.GridMapDerivedZoneTest"`
Expected: compile failure (`withDerivedZones`, `loadForTesting` don't exist yet).

- [ ] **Step 3: Add the test seam to `GridMapLoader`**

Add near the top of `GridMapLoader`'s class body:

```java
/** Test-only seam: builds a {@link GridMap} directly from cells, skipping JSON
 *  parsing — every other construction path validates real map content, which
 *  this deliberately bypasses for small synthetic test grids. */
static GridMap loadForTesting(MapId mapId, int cellSize, int width, int height, Cell[][] cells) {
    return new GridMap(mapId, cellSize, width, height, cells);
}
```

- [ ] **Step 4: Implement `withDerivedZones` and derived-aware lookups on `GridMap`**

Add a field and the two changed/new methods:

```java
private final Map<ZoneId, List<GridPosition>> derivedZones;
```

Initialize it to `Map.of()` in the existing package-private constructor (last line before the field assignments finish), then add:

```java
/**
 * Returns a copy of this map with additional zones resolvable through {@link
 * #walkableCellsInZone(ZoneId)}/{@link #zoneCenter(ZoneId)}, without changing any
 * cell's own authored {@link Cell#zoneId()} — used for {@code
 * engine.map.analysis}'s computed entries, staging points and control point, which
 * live outside {@code engine.map} and so need a public construction path (roadmap
 * gate 2). The original map is unmodified; this map's cells and zone adjacency are
 * shared with it.
 *
 * @param derivedZones additional zone id to walkable-cell-list mappings
 * @return a new map with both this map's authored zones and {@code derivedZones}
 *         resolvable
 * @throws NullPointerException     if {@code derivedZones}, or any key/value/list
 *                                   element within it, is null
 * @throws IllegalArgumentException if any key in {@code derivedZones} is already an
 *                                   authored zone id on this map (found on any cell),
 *                                   or already a derived zone id on this map
 */
public GridMap withDerivedZones(Map<ZoneId, List<GridPosition>> derivedZones) {
    Objects.requireNonNull(derivedZones, "derivedZones");
    Map<ZoneId, List<GridPosition>> merged = new LinkedHashMap<>(this.derivedZones);
    for (Map.Entry<ZoneId, List<GridPosition>> entry : derivedZones.entrySet()) {
        ZoneId id = Objects.requireNonNull(entry.getKey(), "derivedZones key");
        List<GridPosition> cells = List.copyOf(Objects.requireNonNull(entry.getValue(), "derivedZones value"));
        cells.forEach(c -> Objects.requireNonNull(c, "derivedZones cell"));
        if (!walkableCellsInZoneAuthoredOnly(id).isEmpty()) {
            throw new IllegalArgumentException("derived zone id collides with an authored zone: " + id);
        }
        if (merged.containsKey(id)) {
            throw new IllegalArgumentException("derived zone id already registered: " + id);
        }
        merged.put(id, cells);
    }
    GridMap copy = new GridMap(mapId, cellSize, width, height, cells);
    copy.derivedZones.putAll(merged); // see step note below on making the field mutable-once, or use a private all-args constructor instead
    return copy;
}
```

The sketch above reassigns a `final` field after construction, which does not compile — replace it with a second, private, all-args constructor that takes `derivedZones` directly instead of trying to mutate after the fact:

```java
private GridMap(MapId mapId, int cellSize, int width, int height, Cell[][] cells,
        Map<ZoneId, List<ZoneId>> zoneAdjacency, Map<ZoneId, List<GridPosition>> derivedZones) {
    this.mapId = mapId;
    this.cellSize = cellSize;
    this.width = width;
    this.height = height;
    this.cells = cells;
    this.zoneAdjacency = zoneAdjacency;
    this.derivedZones = derivedZones;
}
```

and have the existing package-private constructor delegate to it with `Map.of()` for `derivedZones` (keeping `computeZoneAdjacency` called exactly once, from the original constructor). `withDerivedZones` then builds `merged` as above and calls this private constructor with `this.cells`/`this.zoneAdjacency` shared and `Map.copyOf(merged)`.

Add the authored-only helper (used only internally, for the collision check — the existing scan logic factored out):

```java
private List<GridPosition> walkableCellsInZoneAuthoredOnly(ZoneId zoneId) {
    List<GridPosition> matches = new ArrayList<>();
    for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
            Cell cell = cellAt(x, y);
            if (cell.walkable() && zoneId.equals(cell.zoneId())) {
                matches.add(new GridPosition(x, y));
            }
        }
    }
    return matches;
}
```

Change `walkableCellsInZone` to check derived zones first:

```java
public List<GridPosition> walkableCellsInZone(ZoneId zoneId) {
    Objects.requireNonNull(zoneId, "zoneId");
    List<GridPosition> derived = derivedZones.get(zoneId);
    if (derived != null) {
        return derived;
    }
    return walkableCellsInZoneAuthoredOnly(zoneId);
}
```

`zoneCenter(ZoneId)` needs no change — it already calls `walkableCellsInZone`. `zoneNeighbors(ZoneId)` is left as-is (returns `List.of()` for an unknown/derived id via `getOrDefault`) — derived zones are deliberately not part of `zoneAdjacency`; document this with a one-line Javadoc addition on `zoneNeighbors` noting derived zones never appear in its result.

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.GridMapDerivedZoneTest"`
Expected: PASS (all three tests).

- [ ] **Step 6: Run the full existing map test suite to confirm no regression**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.*"`
Expected: PASS, same count as before this change plus the three new tests.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/GridMap.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/map/GridMapLoader.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/GridMapDerivedZoneTest.java
git commit -m "Add derived-zone support to GridMap for gate 2's map analyzer"
```

### Task 2: `MapAnalysis` data types

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/TravelTimeField.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/SiteEntry.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ContactPoint.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ApproachLane.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/TemplateEligibility.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalysis.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/package-info.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalysisTest.java`

**Interfaces:**
- Consumes: `GridPosition`, `ZoneId`, `Side` (`engine.core.Side`), `MapId`.
- Produces: every record below, used by Tasks 3–10 and by Phase 2/3's editor and instantiator work.

Pure data — no algorithm here, just the shapes the rest of Phase 1 fills in. Keeping this as its own task means every later algorithm task starts from a compiling, reviewable data model.

- [ ] **Step 1: Write the failing construction/validation tests**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MapAnalysisTest {

    private static final GridPosition P0 = new GridPosition(0, 0);
    private static final GridPosition P1 = new GridPosition(1, 0);

    @Test
    void siteEntryRejectsEmptyCells() {
        assertThrows(IllegalArgumentException.class, () ->
                new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_ENTRY_0"),
                        List.of(), P0));
    }

    @Test
    void siteEntryRejectsStagingPointOutsideCells() {
        assertThrows(IllegalArgumentException.class, () ->
                new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_ENTRY_0"),
                        List.of(P0), P1));
    }

    @Test
    void contactPointRejectsNegativeTicks() {
        assertThrows(IllegalArgumentException.class, () ->
                new ContactPoint(P0, P1, -1));
    }

    @Test
    void mapAnalysisRejectsMismatchedMapId() {
        var analyzed = new MapId("Map1");
        assertThrows(IllegalArgumentException.class, () -> new MapAnalysis(
                analyzed, 1, new TravelTimeField(1, 1, new double[][]{{0.0}}),
                new TravelTimeField(1, 1, new double[][]{{0.0}}),
                List.of(), List.of(), Optional.empty(), List.of(), List.of(), List.of()));
    }

    @Test
    void travelTimeFieldAtValidatesBounds() {
        TravelTimeField field = new TravelTimeField(2, 2, new double[][]{{0.0, 1.0}, {1.0, 2.0}});
        assertEquals(2.0, field.at(new GridPosition(1, 1)));
        assertThrows(IndexOutOfBoundsException.class, () -> field.at(new GridPosition(2, 0)));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisTest"`
Expected: compile failure (package/types don't exist).

- [ ] **Step 3: Write `package-info.java`**

```java
/**
 * Derives per-map routing, timing and tactic-eligibility facts from a {@link
 * io.github.unofficialret3.cssim.engine.map.GridMap}'s own geometry (roadmap gate
 * 2, docs/superpowers/specs/2026-09-25-gate2-organic-tactics-design.md) — pure Java,
 * zero dependencies, computed once per map and never inside a match (see {@link
 * io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson} for the
 * stamped-file contract that enforces this).
 */
package io.github.unofficialret3.cssim.engine.map.analysis;
```

- [ ] **Step 4: Write `TravelTimeField`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.Objects;

/**
 * The fastest travel time from one side's spawn to every walkable cell on a map, in
 * ticks at {@code Mover}'s standard movement speed (roadmap gate 2, §2.1) — the
 * shared building block behind entries, contact timing and mid-round eligibility.
 * {@link Double#POSITIVE_INFINITY} marks a cell unreachable from that spawn.
 *
 * @param width  the source map's width, in cells
 * @param height the source map's height, in cells
 * @param ticks  travel time in ticks, indexed {@code [y][x]}; not copied, caller
 *               must not retain a mutable reference to it
 */
public record TravelTimeField(int width, int height, double[][] ticks) {

    /**
     * Validates the field's shape.
     *
     * @throws NullPointerException     if {@code ticks} is null
     * @throws IllegalArgumentException if {@code width}/{@code height} is not
     *                                  positive, or {@code ticks}'s shape doesn't
     *                                  match {@code height}/{@code width}
     */
    public TravelTimeField {
        Objects.requireNonNull(ticks, "ticks");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width/height must be positive");
        }
        if (ticks.length != height) {
            throw new IllegalArgumentException("ticks.length must equal height");
        }
        for (double[] row : ticks) {
            if (row.length != width) {
                throw new IllegalArgumentException("every ticks row must have length width");
            }
        }
    }

    /**
     * Returns the travel time to a cell.
     *
     * @param position the cell to look up
     * @return ticks to reach {@code position}, or {@link Double#POSITIVE_INFINITY}
     *         if unreachable
     * @throws NullPointerException      if {@code position} is null
     * @throws IndexOutOfBoundsException if {@code position} is outside this field's
     *                                   bounds
     */
    public double at(GridPosition position) {
        Objects.requireNonNull(position, "position");
        if (position.x() < 0 || position.x() >= width || position.y() < 0 || position.y() >= height) {
            throw new IndexOutOfBoundsException(position + " is outside " + width + "x" + height);
        }
        return ticks[position.y()][position.x()];
    }
}
```

- [ ] **Step 5: Write `SiteEntry`, `ContactPoint`, `ApproachLane`, `TemplateEligibility`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;

/**
 * One disjoint approach into a site, from one side (roadmap gate 2, §2.2) — a
 * connected component of that site's frontier, reachable predominantly via {@code
 * side}'s travel-time field.
 *
 * @param site         the site this entry leads into
 * @param side         which side this entry is computed for — {@link Side#T}
 *                     entries and {@link Side#CT} entries are independent sets, and
 *                     retake eligibility (roadmap gate 2, §1) only ever counts
 *                     {@link Side#CT} entries
 * @param derivedZoneId this entry's addressable {@link ZoneId}, registered via
 *                      {@link io.github.unofficialret3.cssim.engine.map.GridMap#withDerivedZones}
 * @param cells        this entry's frontier cells (non-empty)
 * @param stagingPoint the frontier cell with the lowest travel time to reach without
 *                     entering the site — the natural last stop before peeking in;
 *                     must be one of {@code cells}
 */
public record SiteEntry(ZoneId site, Side side, ZoneId derivedZoneId, List<GridPosition> cells,
        GridPosition stagingPoint) {

    /**
     * Validates this entry.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  cells}, is null
     * @throws IllegalArgumentException if {@code cells} is empty, or {@code
     *                                  stagingPoint} is not one of {@code cells}
     */
    public SiteEntry {
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(derivedZoneId, "derivedZoneId");
        cells = List.copyOf(Objects.requireNonNull(cells, "cells"));
        Objects.requireNonNull(stagingPoint, "stagingPoint");
        if (cells.isEmpty()) {
            throw new IllegalArgumentException("cells must not be empty");
        }
        if (!cells.contains(stagingPoint)) {
            throw new IllegalArgumentException("stagingPoint must be one of cells");
        }
    }

    /** This entry's choke width — how many frontier cells it spans; a narrower
     *  entry is a tighter chokepoint. Used by retake-angle-separation checks. */
    public int chokeWidth() {
        return cells.size();
    }
}
```

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.Objects;

/**
 * The earliest tick a T-reachable cell and a CT-reachable cell could see each other
 * (roadmap gate 2, §2.5) — {@code max(tArrival, ctArrival)} minimized over every
 * line-of-sight-connected pair the analyzer considered, not merely where two routes
 * geometrically cross.
 *
 * @param tCell  the T-side cell of this contact pair
 * @param ctCell the CT-side cell of this contact pair
 * @param tick   the earliest tick either side could actually be looking at the
 *               other here
 */
public record ContactPoint(GridPosition tCell, GridPosition ctCell, int tick) {

    /**
     * Validates this contact point.
     *
     * @throws NullPointerException     if {@code tCell} or {@code ctCell} is null
     * @throws IllegalArgumentException if {@code tick} is negative
     */
    public ContactPoint {
        Objects.requireNonNull(tCell, "tCell");
        Objects.requireNonNull(ctCell, "ctCell");
        if (tick < 0) {
            throw new IllegalArgumentException("tick must be nonnegative, was " + tick);
        }
    }
}
```

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

import java.util.Objects;

/**
 * One visible opening on a route toward a position, weighted by how early a T
 * could arrive through it (roadmap gate 2, §2.6) — computed and exposed for
 * visualization only in gate 2; not consumed by facing (see the design doc's §0
 * scope boundary and {@code FACING-prework.md} §1 step 7).
 *
 * @param towardPosition the position this lane leads toward
 * @param opening        the visible opening cell
 * @param earliestTArrivalTicks how early a T could arrive at {@code opening},
 *                              in ticks; lower means this lane matters more
 */
public record ApproachLane(GridPosition towardPosition, GridPosition opening, double earliestTArrivalTicks) {

    /**
     * Validates this lane.
     *
     * @throws NullPointerException     if {@code towardPosition} or {@code opening}
     *                                  is null
     * @throws IllegalArgumentException if {@code earliestTArrivalTicks} is negative
     *                                  or not finite
     */
    public ApproachLane {
        Objects.requireNonNull(towardPosition, "towardPosition");
        Objects.requireNonNull(opening, "opening");
        if (!Double.isFinite(earliestTArrivalTicks) || earliestTArrivalTicks < 0) {
            throw new IllegalArgumentException("earliestTArrivalTicks must be finite and nonnegative");
        }
    }
}
```

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import java.util.Objects;
import java.util.Optional;

/**
 * Whether one tactic template is eligible on one map/site, and why not when it
 * isn't (roadmap gate 2, §1/§2.7) — a hard gate, never silently defaulted; the map
 * editor's eligibility layer and the template instantiator both read this directly
 * rather than re-deriving eligibility themselves.
 *
 * @param templateId the template this eligibility result is for
 * @param site       the site this result is for, empty for a template that isn't
 *                   per-site (e.g. Default, heavy mid)
 * @param eligible   whether the template can be instantiated here
 * @param reason     a short human-readable reason, always present — the positive
 *                   reason when eligible (e.g. "2 disjoint CT entries"), the
 *                   blocking reason when not (e.g. "single CT entry via B_LONG")
 */
public record TemplateEligibility(String templateId, Optional<String> site, boolean eligible, String reason) {

    /**
     * Validates this result.
     *
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code templateId} or {@code reason} is
     *                                  blank
     */
    public TemplateEligibility {
        Objects.requireNonNull(templateId, "templateId");
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(reason, "reason");
        if (templateId.isBlank()) {
            throw new IllegalArgumentException("templateId must not be blank");
        }
        if (reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
    }
}
```

- [ ] **Step 6: Write `MapAnalysis`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Every derived fact this map's tactical content needs (roadmap gate 2, §2) — the
 * output of {@link MapAnalyzer#analyze}, and the only thing the template
 * instantiator and the editor's Analysis view read; never mutated after creation.
 *
 * @param mapId              the map this analysis is for
 * @param analyzerVersion    the {@link MapAnalyzer} version that produced this —
 *                           part of {@link MapAnalysisJson}'s staleness stamp
 * @param tTravelTime        travel time from {@code T_SPAWN}'s walkable cells
 * @param ctTravelTime       travel time from {@code CT_SPAWN}'s walkable cells
 * @param tEntries           every site's T-side entries, across both sites
 * @param ctEntries          every site's CT-side entries, across both sites
 * @param controlPoint       the map's control point zone, if the map has one strong
 *                           enough to clear the analyzer's threshold (roadmap gate
 *                           2, §2.3) — empty means "no control point," not a
 *                           fallback guess
 * @param ctRotationPathCells the CT-walkable path between the two sites' staging
 *                            regions that avoids both sites' interiors
 * @param contactPoints      first-contact timing points (roadmap gate 2, §2.5)
 * @param eligibility        every template's eligibility result on this map
 */
public record MapAnalysis(
        MapId mapId,
        int analyzerVersion,
        TravelTimeField tTravelTime,
        TravelTimeField ctTravelTime,
        List<SiteEntry> tEntries,
        List<SiteEntry> ctEntries,
        Optional<ZoneId> controlPoint,
        List<GridPosition> ctRotationPathCells,
        List<ContactPoint> contactPoints,
        List<TemplateEligibility> eligibility) {

    /**
     * Validates and defensively copies this analysis.
     *
     * @throws NullPointerException     if any argument, or any list element, is null
     * @throws IllegalArgumentException if {@code analyzerVersion} is negative, or
     *                                  any {@link SiteEntry} in {@code tEntries}
     *                                  has {@code side() != Side.T} (respectively
     *                                  {@code ctEntries}/{@code Side.CT})
     */
    public MapAnalysis {
        Objects.requireNonNull(mapId, "mapId");
        if (analyzerVersion < 0) {
            throw new IllegalArgumentException("analyzerVersion must be nonnegative");
        }
        Objects.requireNonNull(tTravelTime, "tTravelTime");
        Objects.requireNonNull(ctTravelTime, "ctTravelTime");
        tEntries = List.copyOf(Objects.requireNonNull(tEntries, "tEntries"));
        ctEntries = List.copyOf(Objects.requireNonNull(ctEntries, "ctEntries"));
        Objects.requireNonNull(controlPoint, "controlPoint");
        ctRotationPathCells = List.copyOf(Objects.requireNonNull(ctRotationPathCells, "ctRotationPathCells"));
        contactPoints = List.copyOf(Objects.requireNonNull(contactPoints, "contactPoints"));
        eligibility = List.copyOf(Objects.requireNonNull(eligibility, "eligibility"));
        for (SiteEntry entry : tEntries) {
            if (entry.side() != io.github.unofficialret3.cssim.engine.core.Side.T) {
                throw new IllegalArgumentException("tEntries contains a non-T entry: " + entry);
            }
        }
        for (SiteEntry entry : ctEntries) {
            if (entry.side() != io.github.unofficialret3.cssim.engine.core.Side.CT) {
                throw new IllegalArgumentException("ctEntries contains a non-CT entry: " + entry);
            }
        }
    }

    /** Returns {@code site}'s entries for {@code side}, in analysis order. */
    public List<SiteEntry> entriesFor(io.github.unofficialret3.cssim.engine.core.Side side, ZoneId site) {
        List<SiteEntry> source = side == io.github.unofficialret3.cssim.engine.core.Side.T ? tEntries : ctEntries;
        return source.stream().filter(e -> e.site().equals(site)).toList();
    }
}
```

Note: `mismatchedMapId` in the test above isn't actually checked by this constructor (there's no second map-id-bearing field to compare against) — replace that test with a simpler one asserting the constructor accepts consistent input and rejects a negative `analyzerVersion`, since there is nothing else to cross-validate at this layer:

```java
@Test
void mapAnalysisRejectsNegativeAnalyzerVersion() {
    assertThrows(IllegalArgumentException.class, () -> new MapAnalysis(
            new MapId("Map1"), -1, new TravelTimeField(1, 1, new double[][]{{0.0}}),
            new TravelTimeField(1, 1, new double[][]{{0.0}}),
            List.of(), List.of(), Optional.empty(), List.of(), List.of(), List.of()));
}
```

- [ ] **Step 7: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisTest"`
Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalysisTest.java
git commit -m "Add MapAnalysis data types for gate 2's map analyzer"
```

### Task 3: Travel-time fields (multi-source Dijkstra)

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/Pathfinder.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/TravelTimeComputer.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/PathfinderNeighborsTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/TravelTimeComputerTest.java`

**Interfaces:**
- Consumes: `GridMap`, `ZoneId`, `GridPosition`.
- Produces: `Pathfinder.Neighbor(GridPosition position, double stepCost)` record and `Pathfinder.walkableNeighbors(GridMap, GridPosition) -> List<Neighbor>` (public, reused instead of duplicating `Pathfinder`'s own 8-directional/corner-cutting logic); `TravelTimeComputer.compute(GridMap map, ZoneId spawnZone) -> TravelTimeField`.

`Pathfinder` already has exactly the neighbor-expansion logic (fixed 8-direction order, corner-cutting prevention) this needs; exposing it avoids re-implementing — and risking a subtly different — walkability rule in a second place.

- [ ] **Step 1: Write the failing `Pathfinder.walkableNeighbors` test**

```java
package io.github.unofficialret3.cssim.engine.map;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PathfinderNeighborsTest {

    @Test
    void neighborsExcludeACornerCutThroughTwoWalls() {
        // 3x3, walkable everywhere except (1,0) and (0,1) - the diagonal from
        // (0,0) to (1,1) would cut between those two walls.
        Cell[][] cells = new Cell[3][3];
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) cells[y][x] = new Cell(true, false, null, false);
        cells[0][1] = new Cell(false, true, null, false);
        cells[1][0] = new Cell(false, true, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("corner-cut-test"), 32, 3, 3, cells);

        var neighbors = Pathfinder.walkableNeighbors(map, new GridPosition(0, 0));
        assertTrue(neighbors.stream().noneMatch(n -> n.position().equals(new GridPosition(1, 1))));
    }

    @Test
    void neighborsIncludeOrthogonalAndOpenDiagonalWithExpectedCosts() {
        Cell[][] cells = new Cell[3][3];
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) cells[y][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("open-neighbors-test"), 32, 3, 3, cells);

        var neighbors = Pathfinder.walkableNeighbors(map, new GridPosition(1, 1));
        assertEquals(8, neighbors.size());
        var east = neighbors.stream().filter(n -> n.position().equals(new GridPosition(2, 1))).findFirst().orElseThrow();
        assertEquals(1.0, east.stepCost(), 0.0001);
        var southeast = neighbors.stream().filter(n -> n.position().equals(new GridPosition(2, 2))).findFirst().orElseThrow();
        assertEquals(Math.sqrt(2.0), southeast.stepCost(), 0.0001);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.PathfinderNeighborsTest"`
Expected: compile failure (`Neighbor`/`walkableNeighbors` don't exist).

- [ ] **Step 3: Add `Pathfinder.Neighbor` and `walkableNeighbors`**

Add to `Pathfinder.java`, reusing the existing private `DIRECTIONS`/`canCutCorner`/cost constants unchanged:

```java
/**
 * One walkable step from a cell (roadmap gate 2, §2.1) — {@link #walkableNeighbors}'s
 * result element, shared by {@link #findPath} internally and by {@code
 * engine.map.analysis}'s travel-time computation.
 *
 * @param position the neighboring cell
 * @param stepCost the cost of moving there — {@link #DIAGONAL_COST} or {@link
 *                 #ORTHOGONAL_COST}, with no hazard extra cost applied
 */
public record Neighbor(GridPosition position, double stepCost) {
}

/**
 * Returns every walkable cell directly reachable from {@code from} in one step, in
 * {@link #DIRECTIONS}' fixed order, applying the same corner-cutting prevention
 * {@link #findPath} uses.
 *
 * @param map  the map to query
 * @param from the cell to expand from
 * @return this cell's walkable neighbors, in fixed direction order
 * @throws IndexOutOfBoundsException if {@code from} is outside the map's bounds
 */
public static List<Neighbor> walkableNeighbors(GridMap map, GridPosition from) {
    List<Neighbor> result = new ArrayList<>();
    for (int[] direction : DIRECTIONS) {
        int nx = from.x() + direction[0];
        int ny = from.y() + direction[1];
        if (nx < 0 || nx >= map.width() || ny < 0 || ny >= map.height()) {
            continue;
        }
        if (!map.cellAt(nx, ny).walkable()) {
            continue;
        }
        boolean diagonal = direction[0] != 0 && direction[1] != 0;
        if (diagonal && !canCutCorner(map, from.x(), from.y(), direction)) {
            continue;
        }
        result.add(new Neighbor(new GridPosition(nx, ny), diagonal ? DIAGONAL_COST : ORTHOGONAL_COST));
    }
    return result;
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.PathfinderNeighborsTest"`
Expected: PASS.

- [ ] **Step 5: Write the failing `TravelTimeComputer` test**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TravelTimeComputerTest {

    @Test
    void spawnCellsHaveZeroTravelTimeAndDistanceGrowsAwayFromSpawn() {
        // 1x5 corridor, all walkable, T_SPAWN at x=0.
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) {
            cells[0][x] = new Cell(true, false, x == 0 ? new ZoneId("T_SPAWN") : null, false);
        }
        GridMap map = GridMapLoader.loadForTesting(new MapId("corridor-test"), 32, 5, 1, cells);

        TravelTimeField field = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        assertEquals(0.0, field.at(new GridPosition(0, 0)), 0.0001);
        assertEquals(4.0, field.at(new GridPosition(4, 0)), 0.0001); // 4 orthogonal steps
    }

    @Test
    void unreachableCellIsInfinite() {
        // Two 1x1 rooms separated by a wall - nothing connects them.
        Cell[][] cells = new Cell[1][3];
        cells[0][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[0][1] = new Cell(false, true, null, false);
        cells[0][2] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("blocked-test"), 32, 3, 1, cells);

        TravelTimeField field = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        assertEquals(Double.POSITIVE_INFINITY, field.at(new GridPosition(2, 0)));
    }

    @Test
    void emptySpawnZoneThrows() {
        Cell[][] cells = new Cell[1][1];
        cells[0][0] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("no-spawn-test"), 32, 1, 1, cells);

        assertThrows(IllegalArgumentException.class, () -> TravelTimeComputer.compute(map, new ZoneId("T_SPAWN")));
    }
}
```

- [ ] **Step 6: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeComputerTest"`
Expected: compile failure.

- [ ] **Step 7: Implement `TravelTimeComputer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * Multi-source Dijkstra from a spawn zone's walkable cells to every reachable cell
 * on a map (roadmap gate 2, §2.1), using {@link Pathfinder}'s own step costs and
 * corner-cutting rule via {@link Pathfinder#walkableNeighbors}. Deterministic: the
 * priority queue's tie-break is an explicit (distance, y, x) order, matching {@link
 * Pathfinder}'s own determinism discipline (CLAUDE.md 1.1).
 */
public final class TravelTimeComputer {

    private TravelTimeComputer() {
    }

    private record Node(int x, int y, double distance) {
    }

    private static final Comparator<Node> NODE_ORDER = Comparator.comparingDouble(Node::distance)
            .thenComparingInt(Node::y)
            .thenComparingInt(Node::x);

    /**
     * Computes travel time from every walkable cell in {@code spawnZone} to every
     * reachable cell on {@code map}.
     *
     * @param map       the map to compute over
     * @param spawnZone the source zone — every walkable cell in it starts at
     *                  distance 0
     * @return the resulting field, {@link Double#POSITIVE_INFINITY} for any cell
     *         not reachable from {@code spawnZone}
     * @throws NullPointerException     if {@code map} or {@code spawnZone} is null
     * @throws IllegalArgumentException if {@code spawnZone} has no walkable cells
     *                                  on {@code map}
     */
    public static TravelTimeField compute(GridMap map, ZoneId spawnZone) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(spawnZone, "spawnZone");
        List<GridPosition> sources = map.walkableCellsInZone(spawnZone);
        if (sources.isEmpty()) {
            throw new IllegalArgumentException("spawnZone has no walkable cells: " + spawnZone);
        }
        int width = map.width();
        int height = map.height();
        double[][] distance = new double[height][width];
        for (double[] row : distance) {
            Arrays.fill(row, Double.POSITIVE_INFINITY);
        }
        boolean[][] settled = new boolean[height][width];
        PriorityQueue<Node> open = new PriorityQueue<>(NODE_ORDER);
        for (GridPosition source : sources) {
            distance[source.y()][source.x()] = 0.0;
            open.add(new Node(source.x(), source.y(), 0.0));
        }
        while (!open.isEmpty()) {
            Node current = open.poll();
            if (settled[current.y()][current.x()]) {
                continue;
            }
            settled[current.y()][current.x()] = true;
            for (Pathfinder.Neighbor neighbor : Pathfinder.walkableNeighbors(map, new GridPosition(current.x(), current.y()))) {
                int nx = neighbor.position().x();
                int ny = neighbor.position().y();
                if (settled[ny][nx]) {
                    continue;
                }
                double tentative = current.distance() + neighbor.stepCost();
                if (tentative < distance[ny][nx]) {
                    distance[ny][nx] = tentative;
                    open.add(new Node(nx, ny, tentative));
                }
            }
        }
        return new TravelTimeField(width, height, distance);
    }
}
```

- [ ] **Step 8: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeComputerTest"`
Expected: PASS.

- [ ] **Step 9: Run the full `engine.map` test suite to confirm no regression**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.*"`
Expected: PASS.

- [ ] **Step 10: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/Pathfinder.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/TravelTimeComputer.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/PathfinderNeighborsTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/TravelTimeComputerTest.java
git commit -m "Add travel-time field computation for gate 2's map analyzer"
```

### Task 4: Site entries and staging points (both sides)

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/SiteEntryComputer.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/SiteEntryComputerTest.java`

**Interfaces:**
- Consumes: `GridMap`, `ZoneId`, `Side`, `TravelTimeField` (Task 2/3).
- Produces: `SiteEntryComputer.compute(GridMap map, ZoneId site, Side side, TravelTimeField sideTravelTime) -> List<SiteEntry>`.

A site's frontier is every walkable non-site cell 4-directionally adjacent to a site cell. Entries are that frontier's connected components, **restricted to cells reachable by `side`** (this is what makes T entries and CT entries independent sets — a back door only CTs can reach produces no T entry) — clustering by frontier-to-frontier adjacency alone, never by a distance metric, so entries are decided purely by the map's own topology (design doc §2.2). This is the piece the "single-CT-choke site" retake-eligibility rule and the "two disjoint entries" split/heavy-mid rules both depend on.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SiteEntryComputerTest {

    /** 7x1 corridor: T_SPAWN(0) - open(1) - A_SITE(2,3) - open(4) - open(5) -
     *  T_SPAWN row continues... actually needs two DISTINCT corridors, built as a
     *  small T-shape grid below. */
    private static GridMap twoDisjointEntriesMap() {
        // 5x3 grid. Row 1 (middle) is a horizontal corridor with A_SITE at (2,1).
        // Row 0 has an opening into (2,1) from above at x=2; row 2 has an opening
        // into (2,1) from below at x=2. The middle row's x=1 and x=3 are walls, so
        // the only ways into the site are straight down from (2,0) and straight up
        // from (2,2) - two disjoint entries.
        Cell[][] cells = new Cell[3][5];
        for (Cell[] row : cells) {
            for (int x = 0; x < 5; x++) {
                row[x] = new Cell(false, true, null, false);
            }
        }
        cells[0][2] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][2] = new Cell(true, false, null, false);
        return GridMapLoader.loadForTesting(new MapId("two-entries-test"), 32, 5, 3, cells);
    }

    @Test
    void twoDisjointCorridorsProduceTwoEntries() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField);

        assertEquals(2, entries.size());
        assertTrue(entries.stream().allMatch(e -> e.site().equals(new ZoneId("A_SITE"))));
        assertTrue(entries.stream().allMatch(e -> e.side() == Side.T));
        // One entry via (2,0), the other via (2,2) - each a single-cell frontier.
        assertTrue(entries.stream().anyMatch(e -> e.cells().equals(List.of(new GridPosition(2, 0)))));
        assertTrue(entries.stream().anyMatch(e -> e.cells().equals(List.of(new GridPosition(2, 2)))));
    }

    @Test
    void singleWideOpeningProducesOneEntry() {
        // 3x2 grid: row 0 is T_SPAWN across all 3 columns, row 1 is A_SITE across
        // all 3 columns - one wide, fully-connected frontier, not three entries.
        Cell[][] cells = new Cell[2][3];
        for (int x = 0; x < 3; x++) {
            cells[0][x] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
            cells[1][x] = new Cell(true, false, new ZoneId("A_SITE"), false);
        }
        GridMap map = GridMapLoader.loadForTesting(new MapId("wide-opening-test"), 32, 3, 2, cells);
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField);

        assertEquals(1, entries.size());
        assertEquals(3, entries.get(0).chokeWidth());
    }

    @Test
    void stagingPointIsTheLowestTravelTimeCellInTheEntry() {
        GridMap map = twoDisjointEntriesMap();
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.T, tField);
        SiteEntry viaSpawnSide = entries.stream()
                .filter(e -> e.cells().contains(new GridPosition(2, 0))).findFirst().orElseThrow();

        // Only one candidate cell in this entry, so it must be the staging point.
        assertEquals(new GridPosition(2, 0), viaSpawnSide.stagingPoint());
    }

    @Test
    void aBackDoorUnreachableFromOneSideProducesNoEntryForThatSide() {
        GridMap map = twoDisjointEntriesMap();
        // CT_SPAWN doesn't exist on this map, so a CT travel-time field where every
        // frontier cell is unreachable simulates "this side can't get here."
        TravelTimeField allUnreachable = new TravelTimeField(5, 3, new double[3][5]);
        for (double[] row : allUnreachable.ticks()) java.util.Arrays.fill(row, Double.POSITIVE_INFINITY);

        List<SiteEntry> entries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.CT, allUnreachable);

        assertTrue(entries.isEmpty());
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.SiteEntryComputerTest"`
Expected: compile failure (`SiteEntryComputer` doesn't exist).

- [ ] **Step 3: Implement `SiteEntryComputer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Derives a site's disjoint approach entries and each one's staging point from map
 * geometry alone (roadmap gate 2, §2.2) — no distance metric, no authored hints:
 * two frontier cells belong to the same entry iff a chain of frontier cells,
 * adjacent 4-directionally, connects them.
 */
public final class SiteEntryComputer {

    private SiteEntryComputer() {
    }

    // N, E, S, W - fixed order, matching this analyzer's other deterministic scans.
    private static final int[][] DIRECTIONS_4 = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /**
     * Computes {@code site}'s disjoint entries for {@code side}.
     *
     * @param map           the map to analyze
     * @param site          the site to find entries for
     * @param side          which side's reachability gates entry membership
     * @param sideTravelTime {@code side}'s travel-time field (must be sized for
     *                       {@code map})
     * @return this site's entries for {@code side}, in first-discovered order;
     *         empty if the site has no frontier cell reachable by {@code side}
     * @throws NullPointerException if any argument is null
     */
    public static List<SiteEntry> compute(GridMap map, ZoneId site, Side side, TravelTimeField sideTravelTime) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(sideTravelTime, "sideTravelTime");

        List<GridPosition> siteCells = map.walkableCellsInZone(site);
        Set<GridPosition> siteCellSet = new LinkedHashSet<>(siteCells);
        Set<GridPosition> reachableFrontier = new LinkedHashSet<>();
        for (GridPosition siteCell : siteCells) {
            for (int[] direction : DIRECTIONS_4) {
                int nx = siteCell.x() + direction[0];
                int ny = siteCell.y() + direction[1];
                if (nx < 0 || nx >= map.width() || ny < 0 || ny >= map.height()) {
                    continue;
                }
                GridPosition candidate = new GridPosition(nx, ny);
                if (siteCellSet.contains(candidate) || !map.cellAt(nx, ny).walkable()) {
                    continue;
                }
                if (Double.isFinite(sideTravelTime.at(candidate))) {
                    reachableFrontier.add(candidate);
                }
            }
        }

        boolean[][] visited = new boolean[map.height()][map.width()];
        List<SiteEntry> result = new ArrayList<>();
        int index = 0;
        for (GridPosition seed : reachableFrontier) {
            if (visited[seed.y()][seed.x()]) {
                continue;
            }
            List<GridPosition> component = new ArrayList<>();
            ArrayDeque<GridPosition> queue = new ArrayDeque<>();
            queue.add(seed);
            visited[seed.y()][seed.x()] = true;
            while (!queue.isEmpty()) {
                GridPosition current = queue.poll();
                component.add(current);
                for (int[] direction : DIRECTIONS_4) {
                    GridPosition neighbor = new GridPosition(current.x() + direction[0], current.y() + direction[1]);
                    if (neighbor.x() < 0 || neighbor.x() >= map.width()
                            || neighbor.y() < 0 || neighbor.y() >= map.height()) {
                        continue;
                    }
                    if (visited[neighbor.y()][neighbor.x()] || !reachableFrontier.contains(neighbor)) {
                        continue;
                    }
                    visited[neighbor.y()][neighbor.x()] = true;
                    queue.add(neighbor);
                }
            }
            GridPosition staging = component.get(0);
            for (GridPosition cell : component) {
                if (sideTravelTime.at(cell) < sideTravelTime.at(staging)) {
                    staging = cell;
                }
            }
            ZoneId derivedId = new ZoneId("__derived:" + site.value() + "_" + side + "_ENTRY_" + index);
            result.add(new SiteEntry(site, side, derivedId, component, staging));
            index++;
        }
        return result;
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.SiteEntryComputerTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/SiteEntryComputer.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/SiteEntryComputerTest.java
git commit -m "Add site entry/staging-point derivation for gate 2's map analyzer"
```

### Task 5: Control point and CT rotation path

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ControlPointComputer.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/RotationPathComputer.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/ControlPointComputerTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/RotationPathComputerTest.java`

**Interfaces:**
- Consumes: `GridMap`, `ZoneId`, `TravelTimeField`, `SiteEntry` (Tasks 2–4); `TravelTimeComputer.compute` (Task 3) reused generically — a "travel time field" from a site works identically to one from a spawn, since both are just Dijkstra from a source zone.
- Produces: `ControlPointComputer.compute(GridMap map, TravelTimeField tSpawnField, TravelTimeField ctSpawnField, TravelTimeField aSiteField, TravelTimeField bSiteField) -> Optional<ZoneId>`; `RotationPathComputer.compute(GridMap map, ZoneId aSite, ZoneId bSite, List<SiteEntry> ctEntriesForA, List<SiteEntry> ctEntriesForB) -> List<GridPosition>`.

A zone counts toward being the control point only if it sits on a **shortest path** for a source→site pair — "on a route," not merely "near the middle." A cell `z` is on some shortest path from source `S` to site `D` iff `sourceField.at(z) + destinationField.at(z)` equals the shortest `S`→`D` distance (both fields being ordinary Dijkstra distance fields — a "distance field from a site" is computed by feeding the site's own zone into the same `TravelTimeComputer.compute` used for spawns, since Dijkstra doesn't care that its source happens to be a site).

- [ ] **Step 1: Write the failing `ControlPointComputer` tests**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ControlPointComputerTest {

    /** 5x1 corridor: T_SPAWN(0) - MID(1,2,3) - CT_SPAWN(4). A_SITE and B_SITE are
     *  both off a branch from MID in a 5x3 grid so every T/CT-to-site route must
     *  cross MID. */
    private static GridMap corridorWithMidHub() {
        Cell[][] cells = new Cell[3][5];
        for (Cell[] row : cells) for (int x = 0; x < 5; x++) row[x] = new Cell(false, true, null, false);
        cells[1][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][1] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][3] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][4] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        cells[0][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][2] = new Cell(true, false, new ZoneId("B_SITE"), false);
        return GridMapLoader.loadForTesting(new MapId("mid-hub-test"), 32, 5, 3, cells);
    }

    @Test
    void aHubOnEveryRouteIsTheControlPoint() {
        GridMap map = corridorWithMidHub();
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN"));
        TravelTimeField aField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));
        TravelTimeField bField = TravelTimeComputer.compute(map, new ZoneId("B_SITE"));

        Optional<ZoneId> controlPoint = ControlPointComputer.compute(map, tField, ctField, aField, bField);

        assertEquals(Optional.of(new ZoneId("MID")), controlPoint);
    }

    @Test
    void noZoneOnEnoughRoutesMeansNoControlPoint() {
        // Two fully separate corridors, T-to-A and CT-to-B, sharing no zone at all -
        // no candidate zone lies on more than one of the four canonical routes.
        Cell[][] cells = new Cell[3][3];
        for (Cell[] row : cells) for (int x = 0; x < 3; x++) row[x] = new Cell(false, true, null, false);
        cells[0][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[0][1] = new Cell(true, false, new ZoneId("A_SHORT"), false);
        cells[0][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][0] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        cells[2][1] = new Cell(true, false, new ZoneId("B_SHORT"), false);
        cells[2][2] = new Cell(true, false, new ZoneId("B_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("no-hub-test"), 32, 3, 3, cells);
        TravelTimeField tField = TravelTimeComputer.compute(map, new ZoneId("T_SPAWN"));
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN"));
        TravelTimeField aField = TravelTimeComputer.compute(map, new ZoneId("A_SITE"));
        TravelTimeField bField = TravelTimeComputer.compute(map, new ZoneId("B_SITE"));

        assertEquals(Optional.empty(), ControlPointComputer.compute(map, tField, ctField, aField, bField));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.ControlPointComputerTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `ControlPointComputer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the map's control point — the non-site, non-spawn zone that sits on the
 * most of the four canonical T-to-A/T-to-B/CT-to-A/CT-to-B shortest routes (roadmap
 * gate 2, §2.3). Below {@link #ROUTE_THRESHOLD} routes, there is explicitly no
 * control point — never a fallback guess at the largest zone.
 */
public final class ControlPointComputer {

    /** A candidate must sit on at least this many of the four canonical routes to
     *  count as a real control point (3 of 4 — "on nearly everyone's way," not
     *  merely on one team's way to one site). Unsourced placeholder, tunable in
     *  gate 4 alongside the rest of this package's thresholds. */
    static final int ROUTE_THRESHOLD = 3;
    private static final double EPSILON = 1e-6;

    private ControlPointComputer() {
    }

    /**
     * Finds the map's control point, if it has one.
     *
     * @param map      the map to analyze
     * @param tField   travel time from {@code T_SPAWN}
     * @param ctField  travel time from {@code CT_SPAWN}
     * @param aField   travel time from {@code A_SITE}
     * @param bField   travel time from {@code B_SITE}
     * @return the control point zone, or {@link Optional#empty()} if no zone
     *         reaches {@link #ROUTE_THRESHOLD}
     * @throws NullPointerException if any argument is null
     */
    public static Optional<ZoneId> compute(GridMap map, TravelTimeField tField, TravelTimeField ctField,
            TravelTimeField aField, TravelTimeField bField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(tField, "tField");
        Objects.requireNonNull(ctField, "ctField");
        Objects.requireNonNull(aField, "aField");
        Objects.requireNonNull(bField, "bField");

        double tToA = shortestDistance(map, tField, aField);
        double tToB = shortestDistance(map, tField, bField);
        double ctToA = shortestDistance(map, ctField, aField);
        double ctToB = shortestDistance(map, ctField, bField);

        Set<String> excluded = Set.of("T_SPAWN", "CT_SPAWN", "A_SITE", "B_SITE");
        Set<ZoneId> candidates = new LinkedHashSet<>();
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                var cell = map.cellAt(x, y);
                if (cell.walkable() && cell.zoneId() != null && !excluded.contains(cell.zoneId().value())) {
                    candidates.add(cell.zoneId());
                }
            }
        }

        ZoneId best = null;
        int bestCount = 0;
        for (ZoneId candidate : candidates) {
            List<GridPosition> cells = map.walkableCellsInZone(candidate);
            int count = 0;
            if (onRoute(cells, tField, aField, tToA)) count++;
            if (onRoute(cells, tField, bField, tToB)) count++;
            if (onRoute(cells, ctField, aField, ctToA)) count++;
            if (onRoute(cells, ctField, bField, ctToB)) count++;
            if (count > bestCount) {
                best = candidate;
                bestCount = count;
            }
        }
        return bestCount >= ROUTE_THRESHOLD ? Optional.of(best) : Optional.empty();
    }

    private static double shortestDistance(GridMap map, TravelTimeField from, TravelTimeField to) {
        double best = Double.POSITIVE_INFINITY;
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                GridPosition cell = new GridPosition(x, y);
                double viaHere = from.at(cell) + to.at(cell);
                if (viaHere < best) {
                    best = viaHere;
                }
            }
        }
        return best;
    }

    private static boolean onRoute(List<GridPosition> zoneCells, TravelTimeField from, TravelTimeField to,
            double shortestDistance) {
        for (GridPosition cell : zoneCells) {
            if (from.at(cell) + to.at(cell) <= shortestDistance + EPSILON) {
                return true;
            }
        }
        return false;
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.ControlPointComputerTest"`
Expected: PASS.

- [ ] **Step 5: Write the failing `RotationPathComputer` test**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RotationPathComputerTest {

    @Test
    void rotationPathConnectsTheTwoSitesWithoutEnteringEither() {
        // 5x1 corridor: A_SITE(0) - open(1,2,3) - B_SITE(4).
        Cell[][] cells = new Cell[1][5];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[0][1] = new Cell(true, false, null, false);
        cells[0][2] = new Cell(true, false, null, false);
        cells[0][3] = new Cell(true, false, null, false);
        cells[0][4] = new Cell(true, false, new ZoneId("B_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("rotation-test"), 32, 5, 1, cells);
        TravelTimeField ctField = TravelTimeComputer.compute(map, new ZoneId("A_SITE")); // stand-in source
        List<SiteEntry> aEntries = SiteEntryComputer.compute(map, new ZoneId("A_SITE"), Side.CT, ctField);
        List<SiteEntry> bEntries = SiteEntryComputer.compute(map, new ZoneId("B_SITE"), Side.CT,
                TravelTimeComputer.compute(map, new ZoneId("B_SITE")));

        List<GridPosition> path = RotationPathComputer.compute(map, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                aEntries, bEntries);

        assertFalse(path.isEmpty());
        assertEquals(new GridPosition(1, 0), path.get(0));
        assertEquals(new GridPosition(3, 0), path.get(path.size() - 1));
        assertTrue(path.stream().noneMatch(p -> p.equals(new GridPosition(0, 0)) || p.equals(new GridPosition(4, 0))));
    }

    @Test
    void noCtEntriesOnEitherSiteYieldsAnEmptyPath() {
        Cell[][] cells = new Cell[1][1];
        cells[0][0] = new Cell(true, false, new ZoneId("A_SITE"), false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("empty-rotation-test"), 32, 1, 1, cells);
        List<GridPosition> path = RotationPathComputer.compute(map, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                List.of(), List.of());
        assertTrue(path.isEmpty());
    }
}
```

- [ ] **Step 6: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.RotationPathComputerTest"`
Expected: compile failure.

- [ ] **Step 7: Implement `RotationPathComputer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.PathHazard;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Finds the CT rotation path between two sites' staging regions (roadmap gate 2,
 * §2.4) — the path a CT actually takes site-to-site, not through either site's own
 * interior. Interior cells aren't hard-excluded (the map has no notion of "cannot
 * enter this cell for this specific search"); instead they carry a large {@link
 * PathHazard} cost, the same avoid-but-don't-forbid mechanism roadmap H3 already
 * uses for fire.
 */
public final class RotationPathComputer {

    /** Large enough that any detour around a site is cheaper than cutting through
     *  it, on every bundled map's scale. Unsourced placeholder. */
    private static final double SITE_AVOIDANCE_COST = 10_000.0;

    private RotationPathComputer() {
    }

    /**
     * Computes the rotation path between {@code aSite} and {@code bSite}, from the
     * CT entry closest (by its own travel time) to each site.
     *
     * @param map          the map to search
     * @param aSite        the first site
     * @param bSite        the second site
     * @param ctEntriesForA {@code aSite}'s CT-side entries (from {@link
     *                      SiteEntryComputer#compute})
     * @param ctEntriesForB {@code bSite}'s CT-side entries
     * @return the path between the two sites' nearest CT staging points, excluding
     *         both endpoints' sites' own interiors from consideration; empty if
     *         either site has no CT entries, or no path exists
     * @throws NullPointerException if any argument is null
     */
    public static List<GridPosition> compute(GridMap map, ZoneId aSite, ZoneId bSite,
            List<SiteEntry> ctEntriesForA, List<SiteEntry> ctEntriesForB) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(aSite, "aSite");
        Objects.requireNonNull(bSite, "bSite");
        Objects.requireNonNull(ctEntriesForA, "ctEntriesForA");
        Objects.requireNonNull(ctEntriesForB, "ctEntriesForB");
        if (ctEntriesForA.isEmpty() || ctEntriesForB.isEmpty()) {
            return List.of();
        }

        Set<GridPosition> aSiteCells = Set.copyOf(map.walkableCellsInZone(aSite));
        Set<GridPosition> bSiteCells = Set.copyOf(map.walkableCellsInZone(bSite));
        PathHazard avoidBothSites = cell -> (aSiteCells.contains(cell) || bSiteCells.contains(cell))
                ? SITE_AVOIDANCE_COST : 0.0;

        GridPosition fromA = ctEntriesForA.get(0).stagingPoint();
        GridPosition fromB = ctEntriesForB.get(0).stagingPoint();
        return Pathfinder.findPath(map, fromA, fromB, List.of(avoidBothSites)).orElse(List.of());
    }
}
```

- [ ] **Step 8: Run test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.RotationPathComputerTest"`
Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ControlPointComputer.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/RotationPathComputer.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/ControlPointComputerTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/RotationPathComputerTest.java
git commit -m "Add control point and CT rotation path derivation for gate 2's map analyzer"
```

### Task 6: First-contact timing points

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ContactPointComputer.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/ContactPointComputerTest.java`

**Interfaces:**
- Consumes: `GridMap`, `SiteEntry` (T and CT lists), `TravelTimeField`, `LineOfSight`/`StaticSightBlocker` (existing).
- Produces: `ContactPointComputer.compute(GridMap map, List<SiteEntry> tEntries, List<SiteEntry> ctEntries, TravelTimeField tField, TravelTimeField ctField) -> List<ContactPoint>`.

Bounded to entry staging points (not all ~3k×3k cell pairs, per the design doc's own cost note, §2.9): every T staging point × every CT staging point with line of sight produces one `ContactPoint`, at `max(tArrival, ctArrival)`. This reuses `LineOfSight.isVisible` and `StaticSightBlocker` exactly as combat/facing already do — no new sight-blocking rule.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContactPointComputerTest {

    @Test
    void visibleStagingPointsProduceAContactPointAtTheLaterArrival() {
        // 5x1 open corridor: T_SPAWN(0) ... A_SITE(4), CT_SPAWN not modeled - just
        // feed synthetic entries/fields directly to isolate this computer.
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("contact-test"), 32, 5, 1, cells);

        GridPosition tStaging = new GridPosition(1, 0);
        GridPosition ctStaging = new GridPosition(3, 0);
        SiteEntry tEntry = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:T0"),
                List.of(tStaging), tStaging);
        SiteEntry ctEntry = new SiteEntry(new ZoneId("A_SITE"), Side.CT, new ZoneId("__derived:CT0"),
                List.of(ctStaging), ctStaging);

        double[][] tTicks = new double[1][5];
        tTicks[0] = new double[]{99, 1.0, 99, 99, 99};
        double[][] ctTicks = new double[1][5];
        ctTicks[0] = new double[]{99, 99, 99, 3.0, 99};
        TravelTimeField tField = new TravelTimeField(5, 1, tTicks);
        TravelTimeField ctField = new TravelTimeField(5, 1, ctTicks);

        List<ContactPoint> points = ContactPointComputer.compute(map, List.of(tEntry), List.of(ctEntry), tField, ctField);

        assertEquals(1, points.size());
        assertEquals(tStaging, points.get(0).tCell());
        assertEquals(ctStaging, points.get(0).ctCell());
        assertEquals(3, points.get(0).tick()); // max(1.0, 3.0) rounded down to whole ticks
    }

    @Test
    void blockedLineOfSightProducesNoContactPoint() {
        // Same corridor, but a wall at x=2 blocks the line between staging points.
        Cell[][] cells = new Cell[1][5];
        for (int x = 0; x < 5; x++) cells[0][x] = new Cell(true, false, null, false);
        cells[0][2] = new Cell(false, true, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("blocked-contact-test"), 32, 5, 1, cells);

        GridPosition tStaging = new GridPosition(1, 0);
        GridPosition ctStaging = new GridPosition(3, 0);
        SiteEntry tEntry = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:T0"),
                List.of(tStaging), tStaging);
        SiteEntry ctEntry = new SiteEntry(new ZoneId("A_SITE"), Side.CT, new ZoneId("__derived:CT0"),
                List.of(ctStaging), ctStaging);
        TravelTimeField field = new TravelTimeField(5, 1, new double[][]{{0, 1, 2, 3, 4}});

        assertTrue(ContactPointComputer.compute(map, List.of(tEntry), List.of(ctEntry), field, field).isEmpty());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.ContactPointComputerTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `ContactPointComputer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Finds first-contact timing points between T and CT staging points (roadmap gate
 * 2, §2.5) — bounded to entries' staging points, not every cell pair, matching the
 * design doc's own cost note (§2.9).
 */
public final class ContactPointComputer {

    private ContactPointComputer() {
    }

    /**
     * Computes every visible T-staging/CT-staging pair's contact timing.
     *
     * @param map     the map to check line of sight against
     * @param tEntries T-side entries across both sites
     * @param ctEntries CT-side entries across both sites
     * @param tField  T-side travel time
     * @param ctField CT-side travel time
     * @return contact points for every line-of-sight-connected, reachable-by-both
     *         staging pair, sorted by tick ascending then by T cell then CT cell
     *         (deterministic tie-break, matching this package's other computers)
     * @throws NullPointerException if any argument, or any list element, is null
     */
    public static List<ContactPoint> compute(GridMap map, List<SiteEntry> tEntries, List<SiteEntry> ctEntries,
            TravelTimeField tField, TravelTimeField ctField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(tEntries, "tEntries");
        Objects.requireNonNull(ctEntries, "ctEntries");
        Objects.requireNonNull(tField, "tField");
        Objects.requireNonNull(ctField, "ctField");
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        List<ContactPoint> result = new ArrayList<>();
        for (SiteEntry tEntry : tEntries) {
            GridPosition tCell = tEntry.stagingPoint();
            double tArrival = tField.at(tCell);
            if (!Double.isFinite(tArrival)) continue;
            for (SiteEntry ctEntry : ctEntries) {
                GridPosition ctCell = ctEntry.stagingPoint();
                double ctArrival = ctField.at(ctCell);
                if (!Double.isFinite(ctArrival)) continue;
                if (!LineOfSight.isVisible(tCell, ctCell, blockers)) continue;
                int tick = (int) Math.floor(Math.max(tArrival, ctArrival));
                result.add(new ContactPoint(tCell, ctCell, tick));
            }
        }
        result.sort(Comparator.comparingInt(ContactPoint::tick)
                .thenComparingInt(p -> p.tCell().y()).thenComparingInt(p -> p.tCell().x())
                .thenComparingInt(p -> p.ctCell().y()).thenComparingInt(p -> p.ctCell().x()));
        return result;
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.ContactPointComputerTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ContactPointComputer.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/ContactPointComputerTest.java
git commit -m "Add first-contact timing point derivation for gate 2's map analyzer"
```

### Task 7: Approach lanes

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ApproachLaneComputer.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/ApproachLaneComputerTest.java`

**Interfaces:**
- Consumes: `GridMap`, `GridPosition`, `TravelTimeField`.
- Produces: `ApproachLaneComputer.compute(GridMap map, GridPosition towardPosition, TravelTimeField tField) -> List<ApproachLane>`.

Computed and stored for editor visualization only in this gate (design doc §0/§2.6) — not wired into `KnowledgeBasedFacing`. A "visible opening" reuses the same idea `LineOfSight` already embodies: from `towardPosition`, an adjacent cell that is walkable and itself has an unobstructed line back to `towardPosition` is an opening; it's weighted by that opening cell's own T travel time (lower means the lane matters more, since a T can be there sooner).

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ApproachLaneComputerTest {

    @Test
    void twoOpeningsProduceTwoLanesWeightedByTArrival() {
        // 3x3 room, open on all sides except corners walled - a stationary player
        // at the center cell has (at least) the 4 orthogonal cells as openings.
        Cell[][] cells = new Cell[3][3];
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) cells[y][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("lanes-test"), 32, 3, 3, cells);
        GridPosition center = new GridPosition(1, 1);

        double[][] ticks = new double[3][3];
        for (double[] row : ticks) java.util.Arrays.fill(row, 5.0);
        ticks[0][1] = 1.0; // the cell directly north of center is much closer to T spawn
        TravelTimeField tField = new TravelTimeField(3, 3, ticks);

        List<ApproachLane> lanes = ApproachLaneComputer.compute(map, center, tField);

        assertFalse(lanes.isEmpty());
        assertTrue(lanes.stream().allMatch(l -> l.towardPosition().equals(center)));
        var north = lanes.stream().filter(l -> l.opening().equals(new GridPosition(1, 0))).findFirst().orElseThrow();
        assertEquals(1.0, north.earliestTArrivalTicks(), 0.0001);
    }

    @Test
    void anUnreachableOpeningIsExcluded() {
        Cell[][] cells = new Cell[1][3];
        for (int x = 0; x < 3; x++) cells[0][x] = new Cell(true, false, null, false);
        GridMap map = GridMapLoader.loadForTesting(new MapId("unreachable-lane-test"), 32, 3, 1, cells);
        TravelTimeField tField = new TravelTimeField(3, 1,
                new double[][]{{Double.POSITIVE_INFINITY, 0.0, Double.POSITIVE_INFINITY}});

        List<ApproachLane> lanes = ApproachLaneComputer.compute(map, new GridPosition(1, 0), tField);

        assertTrue(lanes.stream().noneMatch(l -> l.opening().equals(new GridPosition(0, 0))));
        assertTrue(lanes.stream().noneMatch(l -> l.opening().equals(new GridPosition(2, 0))));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.ApproachLaneComputerTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `ApproachLaneComputer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Finds the visible openings around a position and weighs each by how early a T
 * could arrive there (roadmap gate 2, §2.6) — computed for editor visualization
 * only in this gate; not consumed by facing (design doc §0's scope boundary).
 */
public final class ApproachLaneComputer {

    private ApproachLaneComputer() {
    }

    /**
     * Computes {@code towardPosition}'s approach lanes.
     *
     * @param map            the map to check walkability/line of sight against
     * @param towardPosition the position to find lanes toward
     * @param tField         T-side travel time, used to weight each lane
     * @return this position's lanes, sorted by earliest T arrival ascending (the
     *         lane that matters most first); a walkable neighbor unreachable from
     *         T spawn is excluded, not included with an infinite weight
     * @throws NullPointerException      if any argument is null
     * @throws IndexOutOfBoundsException if {@code towardPosition} is outside the
     *                                   map's bounds
     */
    public static List<ApproachLane> compute(GridMap map, GridPosition towardPosition, TravelTimeField tField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(towardPosition, "towardPosition");
        Objects.requireNonNull(tField, "tField");
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        List<ApproachLane> result = new ArrayList<>();
        for (Pathfinder.Neighbor neighbor : Pathfinder.walkableNeighbors(map, towardPosition)) {
            GridPosition opening = neighbor.position();
            double arrival = tField.at(opening);
            if (!Double.isFinite(arrival)) continue;
            if (!LineOfSight.isVisible(towardPosition, opening, blockers)) continue;
            result.add(new ApproachLane(towardPosition, opening, arrival));
        }
        result.sort(Comparator.comparingDouble(ApproachLane::earliestTArrivalTicks)
                .thenComparingInt(l -> l.opening().y()).thenComparingInt(l -> l.opening().x()));
        return result;
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.ApproachLaneComputerTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/ApproachLaneComputer.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/ApproachLaneComputerTest.java
git commit -m "Add approach-lane derivation for gate 2's map analyzer (visualization only)"
```

### Task 8: Template eligibility and `MapAnalyzer.analyze()` orchestration

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/TemplateEligibilityComputer.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalyzer.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/TemplateEligibilityComputerTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalyzerTest.java`

**Interfaces:**
- Consumes: everything from Tasks 2–7.
- Produces: `TemplateEligibilityComputer.compute(List<SiteEntry> tEntries, List<SiteEntry> ctEntries, Optional<ZoneId> controlPoint) -> List<TemplateEligibility>`; `MapAnalyzer.ANALYZER_VERSION` (public `int` constant) and `MapAnalyzer.analyze(GridMap map) -> MapAnalysis`, the single entry point Phase 2 (editor) and Phase 3 (instantiator) both call.

Seven fixed template ids — the tactic set decided in brainstorming — each with a hardcoded eligibility rule read directly off already-computed entries/control-point data; no template's own JSON needs to declare its `requires` clause redundantly in code and in content. Disjointness between two `SiteEntry`s is already guaranteed by construction (Task 4's connected-components are non-adjacent by definition), so "no shared choke" for split/heavy-mid/retake falls out of `entries.size() >= 2` with no separate adjacency check needed.

- [ ] **Step 1: Write the failing `TemplateEligibilityComputer` tests**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TemplateEligibilityComputerTest {

    private static SiteEntry entry(ZoneId site, Side side, int index) {
        GridPosition cell = new GridPosition(index, 0);
        return new SiteEntry(site, side, new ZoneId("__derived:" + site.value() + "_" + side + "_" + index),
                List.of(cell), cell);
    }

    @Test
    void splitNeedsTwoEntriesHeavyNeedsBothSitesCovered() {
        ZoneId a = new ZoneId("A_SITE");
        ZoneId b = new ZoneId("B_SITE");
        List<SiteEntry> tEntries = List.of(entry(a, Side.T, 0), entry(a, Side.T, 1), entry(b, Side.T, 0));
        List<SiteEntry> ctEntries = List.of(entry(a, Side.CT, 0), entry(b, Side.CT, 0));

        List<TemplateEligibility> results = TemplateEligibilityComputer.compute(tEntries, ctEntries, Optional.empty());

        assertTrue(eligible(results, "t-split", "A_SITE"));
        assertFalse(eligible(results, "t-split", "B_SITE")); // only one T entry
        assertTrue(eligible(results, "ct-heavy", "A_SITE")); // both sites have >=1 CT entry
        assertTrue(eligible(results, "ct-heavy", "B_SITE"));
        assertFalse(eligible(results, "ct-heavy-mid", null)); // no control point
        assertFalse(eligible(results, "ct-retake", "A_SITE")); // only one CT entry on A
    }

    @Test
    void heavyMidNeedsAControlPoint() {
        List<TemplateEligibility> withControlPoint = TemplateEligibilityComputer.compute(
                List.of(), List.of(), Optional.of(new ZoneId("MID")));
        assertTrue(eligible(withControlPoint, "ct-heavy-mid", null));
    }

    @Test
    void everyResultCarriesANonBlankReason() {
        List<TemplateEligibility> results = TemplateEligibilityComputer.compute(List.of(), List.of(), Optional.empty());
        assertFalse(results.isEmpty());
        assertTrue(results.stream().allMatch(r -> !r.reason().isBlank()));
    }

    private static boolean eligible(List<TemplateEligibility> results, String templateId, String site) {
        return results.stream()
                .filter(r -> r.templateId().equals(templateId))
                .filter(r -> site == null ? r.site().isEmpty() : r.site().equals(Optional.of(site)))
                .findFirst().orElseThrow(() -> new AssertionError("no result for " + templateId + "/" + site))
                .eligible();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibilityComputerTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `TemplateEligibilityComputer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Applies gate 2's seven fixed tactic templates' eligibility rules to one map's
 * already-computed entries/control point (roadmap gate 2, §1/§2.7) — a hard gate:
 * an ineligible template/site produces {@code eligible=false} with a stated reason,
 * never a silently degraded instance.
 */
public final class TemplateEligibilityComputer {

    /** T-side template ids that generate one instance per site with at least one
     *  T entry for that site. */
    private static final List<String> T_SINGLE_ENTRY_TEMPLATES = List.of("t-push");
    /** T-side template ids that need at least two disjoint T entries for that site. */
    private static final List<String> T_SPLIT_TEMPLATES = List.of("t-split");

    private TemplateEligibilityComputer() {
    }

    /**
     * Computes every fixed template's eligibility on one map.
     *
     * @param tEntries    every T-side site entry on the map (both sites)
     * @param ctEntries   every CT-side site entry on the map (both sites)
     * @param controlPoint the map's control point, if it has one
     * @return one result per (template, site) combination the template applies to;
     *         a non-per-site template (t-default, ct-heavy-mid) has a result with
     *         an empty site
     * @throws NullPointerException if any argument, or any list element, is null
     */
    public static List<TemplateEligibility> compute(List<SiteEntry> tEntries, List<SiteEntry> ctEntries,
            Optional<ZoneId> controlPoint) {
        Objects.requireNonNull(tEntries, "tEntries");
        Objects.requireNonNull(ctEntries, "ctEntries");
        Objects.requireNonNull(controlPoint, "controlPoint");

        List<ZoneId> sites = distinctSites(tEntries, ctEntries);
        List<TemplateEligibility> result = new ArrayList<>();

        for (ZoneId site : sites) {
            int tCount = countFor(tEntries, site);
            int ctCount = countFor(ctEntries, site);
            int otherCtCount = sites.stream().filter(s -> !s.equals(site)).mapToInt(s -> countFor(ctEntries, s)).sum();

            result.add(perSite("t-push", site, tCount >= 1, tCount >= 1
                    ? tCount + " T entr" + (tCount == 1 ? "y" : "ies")
                    : "no T entry into " + site.value()));
            result.add(perSite("t-split", site, tCount >= 2, tCount >= 2
                    ? tCount + " disjoint T entries" : "only " + tCount + " T entry into " + site.value()));
            result.add(perSite("ct-heavy", site, ctCount >= 1 && otherCtCount >= 1,
                    ctCount >= 1 && otherCtCount >= 1 ? "CT entry here and on the other site"
                            : ctCount < 1 ? "no CT entry into " + site.value() : "no CT entry to anchor the other site"));
            result.add(perSite("ct-explore", site, tCount >= 1, tCount >= 1
                    ? "reachable T-side contact point toward " + site.value()
                    : "no T-side contact point toward " + site.value()));
            result.add(perSite("ct-retake", site, ctCount >= 2, ctCount >= 2
                    ? ctCount + " disjoint CT entries" : "only " + ctCount + " CT entry into " + site.value()));
        }

        result.add(global("t-default", !tEntries.isEmpty(),
                !tEntries.isEmpty() ? "at least one T entry exists" : "no T entry into either site"));
        result.add(global("ct-heavy-mid", controlPoint.isPresent(),
                controlPoint.map(zone -> "control point: " + zone.value()).orElse("no control point")));

        return result;
    }

    private static List<ZoneId> distinctSites(List<SiteEntry> tEntries, List<SiteEntry> ctEntries) {
        java.util.LinkedHashSet<ZoneId> sites = new java.util.LinkedHashSet<>();
        tEntries.forEach(e -> sites.add(e.site()));
        ctEntries.forEach(e -> sites.add(e.site()));
        sites.add(new ZoneId("A_SITE"));
        sites.add(new ZoneId("B_SITE"));
        return List.copyOf(sites);
    }

    private static int countFor(List<SiteEntry> entries, ZoneId site) {
        return (int) entries.stream().filter(e -> e.site().equals(site)).count();
    }

    private static TemplateEligibility perSite(String templateId, ZoneId site, boolean eligible, String reason) {
        return new TemplateEligibility(templateId, Optional.of(site.value()), eligible, reason);
    }

    private static TemplateEligibility global(String templateId, boolean eligible, String reason) {
        return new TemplateEligibility(templateId, Optional.empty(), eligible, reason);
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibilityComputerTest"`
Expected: PASS.

- [ ] **Step 5: Write the failing `MapAnalyzer` orchestration test**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MapAnalyzerTest {

    private static GridMap simpleTwoSiteMap() {
        // 5x3: T_SPAWN(0,1) - MID(1,1)/(2,1)/(3,1) - CT_SPAWN(4,1); A_SITE(2,0);
        // B_SITE(2,2). Mirrors ControlPointComputerTest's hub map.
        Cell[][] cells = new Cell[3][5];
        for (Cell[] row : cells) for (int x = 0; x < 5; x++) row[x] = new Cell(false, true, null, false);
        cells[1][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[1][1] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][2] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][3] = new Cell(true, false, new ZoneId("MID"), false);
        cells[1][4] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        cells[0][2] = new Cell(true, false, new ZoneId("A_SITE"), false);
        cells[2][2] = new Cell(true, false, new ZoneId("B_SITE"), false);
        return GridMapLoader.loadForTesting(new MapId("analyzer-test"), 32, 5, 3, cells);
    }

    @Test
    void analyzeProducesAConsistentAnalysis() {
        GridMap map = simpleTwoSiteMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);

        assertEquals(map.mapId(), analysis.mapId());
        assertEquals(MapAnalyzer.ANALYZER_VERSION, analysis.analyzerVersion());
        assertEquals(java.util.Optional.of(new ZoneId("MID")), analysis.controlPoint());
        assertFalse(analysis.tEntries().isEmpty());
        assertFalse(analysis.ctEntries().isEmpty());
        assertTrue(analysis.eligibility().stream().anyMatch(e -> e.templateId().equals("ct-heavy-mid") && e.eligible()));
    }

    @Test
    void analyzeIsDeterministicAcrossRepeatedRuns() {
        GridMap map = simpleTwoSiteMap();
        MapAnalysis first = MapAnalyzer.analyze(map);
        MapAnalysis second = MapAnalyzer.analyze(map);
        assertEquals(first.tEntries(), second.tEntries());
        assertEquals(first.ctEntries(), second.ctEntries());
        assertEquals(first.controlPoint(), second.controlPoint());
        assertEquals(first.contactPoints(), second.contactPoints());
        assertEquals(first.eligibility(), second.eligibility());
    }
}
```

- [ ] **Step 6: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.MapAnalyzerTest"`
Expected: compile failure.

- [ ] **Step 7: Implement `MapAnalyzer`**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Ties Tasks 3–8 together into the single entry point that turns a {@link GridMap}
 * into a {@link MapAnalysis} (roadmap gate 2, §2) — the only class Phase 2's editor
 * view and Phase 3's template instantiator call directly.
 */
public final class MapAnalyzer {

    /** Bump when any computation in this package changes in a way that could
     *  change its output — {@link MapAnalysisJson} refuses to load a stamped file
     *  whose recorded version doesn't match this one. */
    public static final int ANALYZER_VERSION = 1;

    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");
    private static final ZoneId CT_SPAWN = new ZoneId("CT_SPAWN");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    private MapAnalyzer() {
    }

    /**
     * Analyzes a map.
     *
     * @param map the map to analyze
     * @return the resulting analysis
     * @throws NullPointerException     if {@code map} is null
     * @throws IllegalArgumentException if {@code map} lacks a {@code T_SPAWN} or
     *                                  {@code CT_SPAWN} zone (delegated from {@link
     *                                  TravelTimeComputer#compute})
     */
    public static MapAnalysis analyze(GridMap map) {
        Objects.requireNonNull(map, "map");

        TravelTimeField tField = TravelTimeComputer.compute(map, T_SPAWN);
        TravelTimeField ctField = TravelTimeComputer.compute(map, CT_SPAWN);
        TravelTimeField aField = TravelTimeComputer.compute(map, A_SITE);
        TravelTimeField bField = TravelTimeComputer.compute(map, B_SITE);

        List<io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry> tEntries = new ArrayList<>();
        tEntries.addAll(SiteEntryComputer.compute(map, A_SITE, Side.T, tField));
        tEntries.addAll(SiteEntryComputer.compute(map, B_SITE, Side.T, tField));

        List<io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry> ctEntries = new ArrayList<>();
        ctEntries.addAll(SiteEntryComputer.compute(map, A_SITE, Side.CT, ctField));
        ctEntries.addAll(SiteEntryComputer.compute(map, B_SITE, Side.CT, ctField));

        var controlPoint = ControlPointComputer.compute(map, tField, ctField, aField, bField);

        var rotationPath = RotationPathComputer.compute(map, A_SITE, B_SITE,
                ctEntries.stream().filter(e -> e.site().equals(A_SITE)).toList(),
                ctEntries.stream().filter(e -> e.site().equals(B_SITE)).toList());

        var contactPoints = ContactPointComputer.compute(map, tEntries, ctEntries, tField, ctField);

        var eligibility = TemplateEligibilityComputer.compute(tEntries, ctEntries, controlPoint);

        return new MapAnalysis(map.mapId(), ANALYZER_VERSION, tField, ctField, tEntries, ctEntries,
                controlPoint, rotationPath, contactPoints, eligibility);
    }
}
```

- [ ] **Step 8: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.MapAnalyzerTest"`
Expected: PASS.

- [ ] **Step 9: Run the full `engine.map.analysis` package test suite**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.*"`
Expected: PASS, every test from Tasks 2–8.

- [ ] **Step 10: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/TemplateEligibilityComputer.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalyzer.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/TemplateEligibilityComputerTest.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalyzerTest.java
git commit -m "Wire gate 2's map analyzer into a single MapAnalyzer.analyze() entry point"
```

### Task 9: `MapAnalysisJson` — stamped codec and hash-mismatch enforcement

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalysisJson.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalysisJsonTest.java`

**Interfaces:**
- Consumes: `MapAnalysis` (Task 2), `JsonParser`/`JsonWriter` (existing `engine.data`, already used by `TacticsJson`/`GameplanLoader`).
- Produces: `MapAnalysisJson.writeStamped(MapAnalysis analysis, String sourceMapSha256, Path outputPath)`; `MapAnalysisJson.loadStamped(Path analysisPath, Path sourceMapPath) -> MapAnalysis`; `MapAnalysisJson.sha256(Path file) -> String`.

The stamped contract (design doc §2.10): an analysis file records the analyzer version and the *source map file's* SHA-256 at generation time. Loading recomputes that hash from the live map file and the live `MapAnalyzer.ANALYZER_VERSION`; either mismatching is a hard failure — this is what keeps a match from ever silently running against stale routes.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MapAnalysisJsonTest {

    private static GridMap simpleMap() {
        Cell[][] cells = new Cell[1][2];
        cells[0][0] = new Cell(true, false, new ZoneId("T_SPAWN"), false);
        cells[0][1] = new Cell(true, false, new ZoneId("CT_SPAWN"), false);
        return GridMapLoader.loadForTesting(new MapId("json-test"), 32, 2, 1, cells);
    }

    @Test
    void writeThenLoadRoundTripsTheAnalysis(@TempDir Path dir) throws IOException {
        GridMap map = simpleMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);
        Path mapFile = dir.resolve("json-test.json");
        Files.writeString(mapFile, "irrelevant content for hashing");
        Path analysisFile = dir.resolve("json-test.analysis.json");

        MapAnalysisJson.writeStamped(analysis, MapAnalysisJson.sha256(mapFile), analysisFile);
        MapAnalysis loaded = MapAnalysisJson.loadStamped(analysisFile, mapFile);

        assertEquals(analysis.mapId(), loaded.mapId());
        assertEquals(analysis.analyzerVersion(), loaded.analyzerVersion());
        assertEquals(analysis.controlPoint(), loaded.controlPoint());
        assertEquals(analysis.tEntries(), loaded.tEntries());
        assertEquals(analysis.ctEntries(), loaded.ctEntries());
        assertEquals(analysis.contactPoints(), loaded.contactPoints());
        assertEquals(analysis.eligibility(), loaded.eligibility());
    }

    @Test
    void loadingAfterTheMapFileChangesFailsLoudly(@TempDir Path dir) throws IOException {
        GridMap map = simpleMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);
        Path mapFile = dir.resolve("json-test.json");
        Files.writeString(mapFile, "original content");
        Path analysisFile = dir.resolve("json-test.analysis.json");
        MapAnalysisJson.writeStamped(analysis, MapAnalysisJson.sha256(mapFile), analysisFile);

        Files.writeString(mapFile, "edited content"); // map changed, analysis not regenerated

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> MapAnalysisJson.loadStamped(analysisFile, mapFile));
        assertTrue(error.getMessage().contains("hash"));
    }

    @Test
    void loadingAStaleAnalyzerVersionFailsLoudly(@TempDir Path dir) throws IOException {
        GridMap map = simpleMap();
        MapAnalysis analysis = MapAnalyzer.analyze(map);
        Path mapFile = dir.resolve("json-test.json");
        Files.writeString(mapFile, "content");
        Path analysisFile = dir.resolve("json-test.analysis.json");
        String hash = MapAnalysisJson.sha256(mapFile);
        // A stamped analysis carrying a made-up future version simulates the
        // analyzer having changed since this file was generated.
        MapAnalysis fromFutureVersion = new MapAnalysis(analysis.mapId(), MapAnalyzer.ANALYZER_VERSION + 1,
                analysis.tTravelTime(), analysis.ctTravelTime(), analysis.tEntries(), analysis.ctEntries(),
                analysis.controlPoint(), analysis.ctRotationPathCells(), analysis.contactPoints(), analysis.eligibility());
        MapAnalysisJson.writeStamped(fromFutureVersion, hash, analysisFile);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> MapAnalysisJson.loadStamped(analysisFile, mapFile));
        assertTrue(error.getMessage().contains("version"));
    }

    @Test
    void sha256IsStableForIdenticalContent(@TempDir Path dir) throws IOException {
        Path a = dir.resolve("a.txt");
        Path b = dir.resolve("b.txt");
        Files.writeString(a, "same content");
        Files.writeString(b, "same content");
        assertEquals(MapAnalysisJson.sha256(a), MapAnalysisJson.sha256(b));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJsonTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `MapAnalysisJson`**

Follow `TacticsJson`'s existing hand-rolled codec convention exactly (its own private `obj`/`object`/`list`/`string`/`number`/`integer`/`fields` helpers, duplicated locally rather than shared — matching how `TacticsJson`, `GameplanLoader` and `batch.MatchInputs` each already keep their own copies):

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Stamped file codec for {@link MapAnalysis} (roadmap gate 2, §2.10) — every
 * analysis file records the source map's SHA-256 and the {@link
 * MapAnalyzer#ANALYZER_VERSION} that produced it; {@link #loadStamped} refuses to
 * return an analysis whose stamp doesn't match the live map file and the live
 * analyzer version, so a match can never silently run against stale routes.
 */
public final class MapAnalysisJson {

    private MapAnalysisJson() {
    }

    /**
     * Computes a file's SHA-256, as lowercase hex — the same hash gate 1 recorded
     * by hand for the frozen map pool.
     *
     * @param file the file to hash
     * @return lowercase hex-encoded SHA-256
     * @throws UncheckedIOException if {@code file} cannot be read
     */
    public static String sha256(Path file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(Files.readAllBytes(file));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is a required JDK algorithm", e);
        }
    }

    /**
     * Writes a stamped analysis file.
     *
     * @param analysis       the analysis to write
     * @param sourceMapSha256 the source map file's SHA-256 at generation time (see
     *                        {@link #sha256})
     * @param outputPath     where to write the file
     * @throws NullPointerException if any argument is null
     * @throws UncheckedIOException if the file cannot be written
     */
    public static void writeStamped(MapAnalysis analysis, String sourceMapSha256, Path outputPath) {
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(sourceMapSha256, "sourceMapSha256");
        Objects.requireNonNull(outputPath, "outputPath");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", 1);
        root.put("mapId", analysis.mapId().value());
        root.put("analyzerVersion", analysis.analyzerVersion());
        root.put("sourceMapSha256", sourceMapSha256);
        root.put("tTravelTime", field(analysis.tTravelTime()));
        root.put("ctTravelTime", field(analysis.ctTravelTime()));
        root.put("tEntries", analysis.tEntries().stream().map(MapAnalysisJson::entry).toList());
        root.put("ctEntries", analysis.ctEntries().stream().map(MapAnalysisJson::entry).toList());
        root.put("controlPoint", analysis.controlPoint().map(ZoneId::value).orElse(null));
        root.put("ctRotationPathCells", analysis.ctRotationPathCells().stream().map(MapAnalysisJson::cell).toList());
        root.put("contactPoints", analysis.contactPoints().stream().map(c -> obj(
                "tCell", cell(c.tCell()), "ctCell", cell(c.ctCell()), "tick", c.tick())).toList());
        root.put("eligibility", analysis.eligibility().stream().map(e -> obj(
                "templateId", e.templateId(), "site", e.site().orElse(null),
                "eligible", e.eligible(), "reason", e.reason())).toList());
        try {
            Files.writeString(outputPath, JsonWriter.write(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Loads a stamped analysis, verifying it against the live source map and the
     * live analyzer version.
     *
     * @param analysisPath the stamped analysis file
     * @param sourceMapPath the live source map file it claims to describe
     * @return the loaded analysis
     * @throws NullPointerException  if either argument is null
     * @throws UncheckedIOException  if either file cannot be read
     * @throws IllegalStateException if the recorded source-map hash doesn't match
     *                                {@code sourceMapPath}'s live hash, or the
     *                                recorded analyzer version doesn't match {@link
     *                                MapAnalyzer#ANALYZER_VERSION}
     * @throws IllegalArgumentException if the file's JSON is malformed
     */
    public static MapAnalysis loadStamped(Path analysisPath, Path sourceMapPath) {
        Objects.requireNonNull(analysisPath, "analysisPath");
        Objects.requireNonNull(sourceMapPath, "sourceMapPath");
        String json;
        try {
            json = Files.readString(analysisPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<?, ?> root = object(JsonParser.parse(json));
        if (integer(root, "analyzerVersion") != MapAnalyzer.ANALYZER_VERSION) {
            throw new IllegalStateException("Stale analysis: recorded analyzer version "
                    + integer(root, "analyzerVersion") + " does not match live version "
                    + MapAnalyzer.ANALYZER_VERSION + " for " + analysisPath
                    + " - regenerate this map's analysis file");
        }
        String liveHash = sha256(sourceMapPath);
        String recordedHash = string(root, "sourceMapSha256");
        if (!liveHash.equals(recordedHash)) {
            throw new IllegalStateException("Stale analysis: source map hash " + liveHash
                    + " does not match the analysis file's recorded hash " + recordedHash
                    + " for " + analysisPath + " - regenerate this map's analysis file");
        }
        return decode(root);
    }

    private static MapAnalysis decode(Map<?, ?> root) {
        MapId mapId = new MapId(string(root, "mapId"));
        int analyzerVersion = integer(root, "analyzerVersion");
        TravelTimeField tField = field(object(root.get("tTravelTime")));
        TravelTimeField ctField = field(object(root.get("ctTravelTime")));
        List<SiteEntry> tEntries = list(root, "tEntries").stream().map(e -> entry(object(e), Side.T)).toList();
        List<SiteEntry> ctEntries = list(root, "ctEntries").stream().map(e -> entry(object(e), Side.CT)).toList();
        Optional<ZoneId> controlPoint = root.get("controlPoint") instanceof String s
                ? Optional.of(new ZoneId(s)) : Optional.empty();
        List<GridPosition> rotationPath = list(root, "ctRotationPathCells").stream()
                .map(c -> cell(object(c))).toList();
        List<ContactPoint> contactPoints = list(root, "contactPoints").stream().map(c -> {
            var m = object(c);
            return new ContactPoint(cell(object(m.get("tCell"))), cell(object(m.get("ctCell"))), integer(m, "tick"));
        }).toList();
        List<TemplateEligibility> eligibility = list(root, "eligibility").stream().map(e -> {
            var m = object(e);
            Optional<String> site = m.get("site") instanceof String s ? Optional.of(s) : Optional.empty();
            return new TemplateEligibility(string(m, "templateId"), site,
                    (Boolean) m.get("eligible"), string(m, "reason"));
        }).toList();
        return new MapAnalysis(mapId, analyzerVersion, tField, ctField, tEntries, ctEntries,
                controlPoint, rotationPath, contactPoints, eligibility);
    }

    private static Map<String, Object> field(TravelTimeField f) {
        List<List<Double>> rows = new ArrayList<>();
        for (double[] row : f.ticks()) {
            List<Double> encoded = new ArrayList<>();
            for (double v : row) {
                encoded.add(Double.isInfinite(v) ? null : v);
            }
            rows.add(encoded);
        }
        return obj("width", f.width(), "height", f.height(), "ticks", rows);
    }

    private static TravelTimeField field(Map<?, ?> m) {
        int width = integer(m, "width");
        int height = integer(m, "height");
        List<?> rows = list(m, "ticks");
        double[][] ticks = new double[height][width];
        for (int y = 0; y < height; y++) {
            List<?> row = (List<?>) rows.get(y);
            for (int x = 0; x < width; x++) {
                Object v = row.get(x);
                ticks[y][x] = v == null ? Double.POSITIVE_INFINITY : ((Number) v).doubleValue();
            }
        }
        return new TravelTimeField(width, height, ticks);
    }

    private static Map<String, Object> entry(SiteEntry e) {
        return obj("site", e.site().value(), "side", e.side().name(), "derivedZoneId", e.derivedZoneId().value(),
                "cells", e.cells().stream().map(MapAnalysisJson::cell).toList(), "stagingPoint", cell(e.stagingPoint()));
    }

    private static SiteEntry entry(Map<?, ?> m, Side expectedSide) {
        Side side = Side.valueOf(string(m, "side"));
        if (side != expectedSide) {
            throw new IllegalArgumentException("entry side " + side + " does not match expected " + expectedSide);
        }
        List<GridPosition> cells = list(m, "cells").stream().map(c -> cell(object(c))).toList();
        return new SiteEntry(new ZoneId(string(m, "site")), side, new ZoneId(string(m, "derivedZoneId")),
                cells, cell(object(m.get("stagingPoint"))));
    }

    private static Map<String, Object> cell(GridPosition p) {
        return obj("x", p.x(), "y", p.y());
    }

    private static GridPosition cell(Map<?, ?> m) {
        return new GridPosition(integer(m, "x"), integer(m, "y"));
    }

    private static Map<String, Object> obj(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }

    private static Map<?, ?> object(Object v) {
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("Expected object");
        return m;
    }

    private static List<?> list(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof List<?> l)) throw new IllegalArgumentException("Expected array: " + key);
        return l;
    }

    private static String string(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof String s)) throw new IllegalArgumentException("Expected string: " + key);
        return s;
    }

    private static int integer(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || n.doubleValue() != (int) n.doubleValue()) {
            throw new IllegalArgumentException("Expected integer: " + key);
        }
        return n.intValue();
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJsonTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalysisJson.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/MapAnalysisJsonTest.java
git commit -m "Add stamped MapAnalysis file codec with hash/version enforcement"
```

### Task 10: Regeneration CLI, real Map1–Map7 analyses, and a production-scale determinism check

**Files:**
- Create: `tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/RegenerateAnalysisCli.java`
- Modify: `tools/build.gradle.kts`
- Test: `tools/src/test/java/io/github/unofficialret3/cssim/tools/mapeditor/RegenerateAnalysisCliTest.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/Map1To7AnalysisRegressionTest.java`
- Create (generated, committed as content): `data/maps/analysis/Map1.analysis.json` … `Map7.analysis.json`

**Interfaces:**
- Consumes: `MapAnalyzer.analyze`, `MapAnalysisJson.writeStamped`/`sha256` (Tasks 8–9), `GridMapLoader.load(String json)` (existing).
- Produces: `RegenerateAnalysisCli.main(String[] args)` (`args[0]` = maps directory, `args[1]` = output analysis directory); the seven committed analysis files gate 2's later phases depend on.

`engine` stays free of file-path/CLI concerns (matching how `data/` orchestration already lives in `batch`/`tools`, never in `engine`), so this CLI lives in `tools`, which already depends on `engine`.

- [ ] **Step 1: Write the failing `RegenerateAnalysisCli` test**

```java
package io.github.unofficialret3.cssim.tools.mapeditor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class RegenerateAnalysisCliTest {

    @Test
    void regeneratesAStampedAnalysisFileForEveryMapJsonInTheDirectory(@TempDir Path tempDir) throws IOException {
        Path mapsDir = tempDir.resolve("maps");
        Path analysisDir = tempDir.resolve("analysis");
        Files.createDirectories(mapsDir);

        String mapJson = """
                {"mapId":"cli-test","cellSize":32,"width":2,"height":1,
                 "legend":{".":{"walkable":true,"blocksSight":false}},
                 "cells":[".."],
                 "zoneLegend":{"T":"T_SPAWN","X":"CT_SPAWN",".":null},
                 "zones":["TX"]}
                """;
        Files.writeString(mapsDir.resolve("cli-test.json"), mapJson);

        RegenerateAnalysisCli.main(new String[]{mapsDir.toString(), analysisDir.toString()});

        Path analysisFile = analysisDir.resolve("cli-test.analysis.json");
        assertTrue(Files.exists(analysisFile));
        // Re-loading through the stamped loader must succeed against the same map file.
        var loaded = io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson.loadStamped(
                analysisFile, mapsDir.resolve("cli-test.json"));
        assertEquals("cli-test", loaded.mapId().value());
    }
}
```

Adjust the embedded `mapJson`'s exact field names/shape to match `GridMapLoader.load`'s real schema once this step is implemented (read `data/maps/Map1.json` and `GridMapLoader.java`'s own parsing code to confirm — the shape above is inferred from the `data/maps/*.json` files already inspected during brainstorming and may need small corrections, e.g. `cells` rows possibly needing to match `width`).

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :tools:test --tests "io.github.unofficialret3.cssim.tools.mapeditor.RegenerateAnalysisCliTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `RegenerateAnalysisCli`**

```java
package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalyzer;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Regenerates every map's stamped {@link MapAnalysis} file (roadmap gate 2, §2.10) —
 * the same computation the map editor's Analysis view runs live, run here in batch
 * for CI/content-freeze convenience via the {@code tools} module's {@code
 * regenerateMapAnalysis} Gradle task.
 */
public final class RegenerateAnalysisCli {

    private RegenerateAnalysisCli() {
    }

    /**
     * Regenerates every {@code *.json} map file in {@code args[0]} into a stamped
     * analysis file in {@code args[1]}.
     *
     * @param args {@code [mapsDirectory, outputAnalysisDirectory]}
     * @throws IllegalArgumentException if {@code args} doesn't have exactly two elements
     */
    public static void main(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: RegenerateAnalysisCli <mapsDir> <outputAnalysisDir>");
        }
        Path mapsDir = Path.of(args[0]);
        Path outputDir = Path.of(args[1]);
        try {
            Files.createDirectories(outputDir);
            try (Stream<Path> files = Files.list(mapsDir)) {
                for (Path mapFile : files.filter(p -> p.toString().endsWith(".json")).sorted(Comparator.naturalOrder()).toList()) {
                    String json = Files.readString(mapFile);
                    GridMap map = GridMapLoader.load(json);
                    MapAnalysis analysis = MapAnalyzer.analyze(map);
                    String baseName = mapFile.getFileName().toString().replaceAll("\\.json$", "");
                    Path outputFile = outputDir.resolve(baseName + ".analysis.json");
                    MapAnalysisJson.writeStamped(analysis, MapAnalysisJson.sha256(mapFile), outputFile);
                    System.out.println("Wrote " + outputFile);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
```

Check `GridMapLoader.load(String)`'s exact public signature while implementing this step (it is used the same way at `batch/src/main/java/.../MatchInputs.java` via `GridMapLoader.load(JsonWriter.write(remapped))`) and adjust if the real signature differs from the sketch above.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :tools:test --tests "io.github.unofficialret3.cssim.tools.mapeditor.RegenerateAnalysisCliTest"`
Expected: PASS.

- [ ] **Step 5: Register the Gradle task**

Add to `tools/build.gradle.kts`, alongside the existing `desktopSmokeCheck` task registration:

```kotlin
tasks.register<JavaExec>("regenerateMapAnalysis") {
    dependsOn(tasks.classes)
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.tools.mapeditor.RegenerateAnalysisCli")
    args(
        rootProject.layout.projectDirectory.dir("data/maps").asFile.absolutePath,
        rootProject.layout.projectDirectory.dir("data/maps/analysis").asFile.absolutePath
    )
}
```

- [ ] **Step 6: Generate the real Map1–Map7 analyses**

Run: `./gradlew :tools:regenerateMapAnalysis`
Expected: seven files written under `data/maps/analysis/`, one console line per file. Inspect a couple by hand (e.g. `Map1.analysis.json`'s `eligibility` array) to sanity-check: Map1 (which already has authored tactics and known geometry) should show `ct-heavy-mid` eligible only if it has a real control point, `ct-retake` eligible per site only where ≥2 CT entries exist, matching what gate 1's human review already established about these maps' layouts.

- [ ] **Step 7: Write the production-scale regression/determinism test**

```java
package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Regression coverage against the real, committed Map1-Map7 content and their
 *  stamped analyses (roadmap gate 2, §9 build order step 1's final check) - the
 *  small synthetic maps in Tasks 2-8's own tests exercise each algorithm in
 *  isolation; this exercises the whole pipeline at real map scale (~2.5k-4k
 *  walkable cells) and against real zone-naming diversity across all seven maps. */
class Map1To7AnalysisRegressionTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));

    @ParameterizedTest
    @ValueSource(strings = {"Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7"})
    void realMapAnalysisIsDeterministicAndMatchesItsStampedFile(String mapName) throws IOException {
        Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
        Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
        GridMap map = GridMapLoader.load(Files.readString(mapFile));

        MapAnalysis first = MapAnalyzer.analyze(map);
        MapAnalysis second = MapAnalyzer.analyze(map);
        assertEquals(first.tEntries(), second.tEntries(), mapName + ": tEntries not deterministic");
        assertEquals(first.ctEntries(), second.ctEntries(), mapName + ": ctEntries not deterministic");
        assertEquals(first.eligibility(), second.eligibility(), mapName + ": eligibility not deterministic");

        MapAnalysis stamped = MapAnalysisJson.loadStamped(analysisFile, mapFile);
        assertEquals(first.eligibility(), stamped.eligibility(),
                mapName + ": committed analysis file is stale - rerun :tools:regenerateMapAnalysis");
    }
}
```

This test reads `cssim.dataDir` the same way `tools/build.gradle.kts` already configures it for `:tools:test` (`tasks.test { systemProperty("cssim.dataDir", ...) }`); add the identical `systemProperty` wiring to `engine/build.gradle.kts`'s `tasks.test` block if `engine`'s tests don't already have it (check first — several existing `engine` tests already load bundled `data/` content, so this may already be configured).

- [ ] **Step 8: Run the regression test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.analysis.Map1To7AnalysisRegressionTest"`
Expected: PASS for all seven parameterized cases.

- [ ] **Step 9: Run the full Phase 1 test suite one more time**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.map.*" :tools:test --tests "io.github.unofficialret3.cssim.tools.mapeditor.RegenerateAnalysisCliTest"`
Expected: PASS, full Phase 1 green.

- [ ] **Step 10: Commit**

```bash
git add tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/RegenerateAnalysisCli.java \
        tools/src/test/java/io/github/unofficialret3/cssim/tools/mapeditor/RegenerateAnalysisCliTest.java \
        tools/build.gradle.kts \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/map/analysis/Map1To7AnalysisRegressionTest.java \
        engine/build.gradle.kts \
        data/maps/analysis/
git commit -m "Generate and freeze stamped MapAnalysis files for Map1-Map7"
```

**Phase 1 complete.** Everything downstream reads `MapAnalysis` via `MapAnalyzer.analyze` or the stamped files under `data/maps/analysis/` — no later phase needs to touch `engine.map.analysis`'s internals again except to extend the algorithms in gate 4.

---

## Phase 2 — Editor Analysis view

Build order step 2 (design doc §9): a **human checkpoint**. The user reviews the analyzer's reading of all seven maps before any template is built on top of it (Phase 3). Split into a pure, unit-testable layout task and a thin JavaFX wiring task, since the paint code itself is only verifiable through the existing `desktopSmokeCheck`/manual review, not a headless unit test.

### Task 11: `AnalysisOverlayLayout` — pure geometry, no JavaFX

**Files:**
- Create: `tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/AnalysisOverlayLayout.java`
- Test: `tools/src/test/java/io/github/unofficialret3/cssim/tools/mapeditor/AnalysisOverlayLayoutTest.java`

**Interfaces:**
- Consumes: `MapAnalysis` (Phase 1, Task 2).
- Produces: `AnalysisOverlayLayout` record with pre-computed drawable primitives — `List<HeatCell>` (T and CT, each a `GridPosition` plus a normalized `[0,1]` intensity), `List<EntryOutline>` (site, side, an index-based color key, its cells), `Optional<ZoneId> controlPoint`, `List<GridPosition> rotationPath`, `List<ContactLine>` (two cells plus a tick label), `List<LaneArrow>` (for a given "toward" position), `List<TemplateEligibilityRow>` — everything `AnalysisOverlayRenderer` (Task 12) needs to paint without touching `MapAnalysis` fields directly.

Keeping this pure and JavaFX-free means every "does the analyzer's output look right" question the editor needs to answer is unit-testable without a running UI.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisOverlayLayoutTest {

    private static MapAnalysis minimalAnalysis() {
        var entry = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_0"),
                List.of(new GridPosition(1, 0)), new GridPosition(1, 0));
        var tField = new TravelTimeField(2, 1, new double[][]{{0.0, 1.0}});
        var ctField = new TravelTimeField(2, 1, new double[][]{{1.0, 0.0}});
        return new MapAnalysis(new io.github.unofficialret3.cssim.engine.map.MapId("layout-test"), MapAnalyzer.ANALYZER_VERSION,
                tField, ctField, List.of(entry), List.of(), Optional.empty(), List.of(), List.of(),
                List.of(new TemplateEligibility("t-push", Optional.of("A_SITE"), true, "1 T entry")));
    }

    @Test
    void heatCellsCoverEveryFiniteTravelTimeCellNormalizedToUnitRange() {
        AnalysisOverlayLayout layout = AnalysisOverlayLayout.from(minimalAnalysis());
        assertEquals(2, layout.tHeatCells().size());
        assertTrue(layout.tHeatCells().stream().anyMatch(h -> h.position().equals(new GridPosition(0, 0)) && h.intensity() == 0.0));
        assertTrue(layout.tHeatCells().stream().anyMatch(h -> h.position().equals(new GridPosition(1, 0)) && h.intensity() == 1.0));
    }

    @Test
    void entryOutlinesCarryASiteAndIndexForConsistentColoring() {
        AnalysisOverlayLayout layout = AnalysisOverlayLayout.from(minimalAnalysis());
        assertEquals(1, layout.entryOutlines().size());
        assertEquals(new ZoneId("A_SITE"), layout.entryOutlines().get(0).site());
        assertEquals(Side.T, layout.entryOutlines().get(0).side());
        assertEquals(0, layout.entryOutlines().get(0).colorIndex());
    }

    @Test
    void eligibilityRowsPassThroughUnchanged() {
        AnalysisOverlayLayout layout = AnalysisOverlayLayout.from(minimalAnalysis());
        assertEquals(1, layout.eligibilityRows().size());
        assertEquals("t-push", layout.eligibilityRows().get(0).templateId());
        assertTrue(layout.eligibilityRows().get(0).eligible());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :tools:test --tests "io.github.unofficialret3.cssim.tools.mapeditor.AnalysisOverlayLayoutTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `AnalysisOverlayLayout`**

```java
package io.github.unofficialret3.cssim.tools.mapeditor;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure, JavaFX-free drawable primitives derived from a {@link MapAnalysis}
 * (roadmap gate 2, §6) — {@link AnalysisOverlayRenderer} paints exactly these,
 * nothing else, keeping every "does the analyzer's output look right" question
 * unit-testable without a running UI.
 *
 * @param tHeatCells       T travel time, normalized to {@code [0,1]} (0 = fastest
 *                         reachable cell, 1 = slowest finite cell); unreachable
 *                         cells are omitted, not zero-filled
 * @param ctHeatCells      same, for CT travel time
 * @param entryOutlines    every site entry, both sides
 * @param controlPoint     the map's control point, if any
 * @param rotationPathCells the CT rotation path
 * @param contactLines     first-contact timing lines
 * @param eligibilityRows  every template's eligibility result, unchanged
 */
public record AnalysisOverlayLayout(
        List<HeatCell> tHeatCells,
        List<HeatCell> ctHeatCells,
        List<EntryOutline> entryOutlines,
        Optional<ZoneId> controlPoint,
        List<GridPosition> rotationPathCells,
        List<ContactLine> contactLines,
        List<TemplateEligibility> eligibilityRows) {

    public AnalysisOverlayLayout {
        tHeatCells = List.copyOf(Objects.requireNonNull(tHeatCells, "tHeatCells"));
        ctHeatCells = List.copyOf(Objects.requireNonNull(ctHeatCells, "ctHeatCells"));
        entryOutlines = List.copyOf(Objects.requireNonNull(entryOutlines, "entryOutlines"));
        Objects.requireNonNull(controlPoint, "controlPoint");
        rotationPathCells = List.copyOf(Objects.requireNonNull(rotationPathCells, "rotationPathCells"));
        contactLines = List.copyOf(Objects.requireNonNull(contactLines, "contactLines"));
        eligibilityRows = List.copyOf(Objects.requireNonNull(eligibilityRows, "eligibilityRows"));
    }

    /** One heatmap cell, normalized travel-time intensity in {@code [0,1]}. */
    public record HeatCell(GridPosition position, double intensity) {
    }

    /** One entry's outline, with a stable per-(site,side) color index so repeated
     *  renders of the same analysis always color the same entry the same way. */
    public record EntryOutline(ZoneId site, Side side, int colorIndex, List<GridPosition> cells, GridPosition stagingPoint) {
    }

    /** One first-contact line, with its tick label. */
    public record ContactLine(GridPosition tCell, GridPosition ctCell, int tick) {
    }

    /**
     * Builds a layout from an analysis.
     *
     * @param analysis the analysis to lay out
     * @return the derived drawable primitives
     * @throws NullPointerException if {@code analysis} is null
     */
    public static AnalysisOverlayLayout from(MapAnalysis analysis) {
        Objects.requireNonNull(analysis, "analysis");
        return new AnalysisOverlayLayout(
                heatCells(analysis.tTravelTime()),
                heatCells(analysis.ctTravelTime()),
                entryOutlines(analysis.tEntries(), analysis.ctEntries()),
                analysis.controlPoint(),
                analysis.ctRotationPathCells(),
                analysis.contactPoints().stream()
                        .map(c -> new ContactLine(c.tCell(), c.ctCell(), c.tick())).toList(),
                analysis.eligibility());
    }

    private static List<HeatCell> heatCells(TravelTimeField field) {
        double max = 0.0;
        for (double[] row : field.ticks()) {
            for (double v : row) {
                if (Double.isFinite(v)) max = Math.max(max, v);
            }
        }
        List<HeatCell> result = new ArrayList<>();
        for (int y = 0; y < field.height(); y++) {
            for (int x = 0; x < field.width(); x++) {
                double v = field.at(new GridPosition(x, y));
                if (Double.isFinite(v)) {
                    result.add(new HeatCell(new GridPosition(x, y), max == 0.0 ? 0.0 : v / max));
                }
            }
        }
        return result;
    }

    private static List<EntryOutline> entryOutlines(List<SiteEntry> tEntries, List<SiteEntry> ctEntries) {
        List<EntryOutline> result = new ArrayList<>();
        addIndexed(result, tEntries);
        addIndexed(result, ctEntries);
        return result;
    }

    private static void addIndexed(List<EntryOutline> result, List<SiteEntry> entries) {
        int index = 0;
        for (SiteEntry e : entries) {
            result.add(new EntryOutline(e.site(), e.side(), index, e.cells(), e.stagingPoint()));
            index++;
        }
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :tools:test --tests "io.github.unofficialret3.cssim.tools.mapeditor.AnalysisOverlayLayoutTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/AnalysisOverlayLayout.java \
        tools/src/test/java/io/github/unofficialret3/cssim/tools/mapeditor/AnalysisOverlayLayoutTest.java
git commit -m "Add pure drawable layout for the map editor's Analysis view"
```

### Task 12: Wire the Analysis view into `MapEditorApp`

**Files:**
- Read first: `tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/MapEditorApp.java` (~1,150 lines — read its existing canvas/panel/toggle wiring before adding to it; do not guess at its structure)
- Create: `tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/AnalysisOverlayRenderer.java`
- Modify: `tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/MapEditorApp.java`
- Modify: `tools/src/test/java/io/github/unofficialret3/cssim/tools/mapeditor/MapEditorSmokeCheck.java` (if this is a JUnit test class — confirm by reading it; if it is instead a manual/CLI smoke entry point matching the `desktopSmokeCheck` Gradle task, extend it there instead)

**Interfaces:**
- Consumes: `AnalysisOverlayLayout` (Task 11), `MapAnalyzer.analyze` (Phase 1, Task 8), `MapAnalysisJson.writeStamped`/`sha256` (Phase 1, Task 9).
- Produces: toggleable layers in the editor (T/CT heatmap, entries, control point, rotation path, contact lines, eligibility table) computed live from the currently-open map; a "Save analysis" action.

This task is deliberately scoped to *integration*, not new algorithm work — `AnalysisOverlayLayout.from` and `MapAnalyzer.analyze` already do all the real computation. The new work here is: (a) a thin JavaFX `AnalysisOverlayRenderer.paint(GraphicsContext gc, AnalysisOverlayLayout layout, int cellSize, Set<Layer> visibleLayers)` method per layer, painted only when its toggle is on; (b) wiring that into whatever panel/canvas/toolbar structure `MapEditorApp` already uses for its existing layers (zones, cells) — read the file first to match its existing conventions (how it recomputes on map edits, how it adds toolbar toggles, how/where it triggers a repaint) rather than inventing a parallel structure.

- [ ] **Step 1: Read `MapEditorApp.java` and note its existing patterns**

Before writing any code, identify: how the current zone/cell layers are painted (what `GraphicsContext` calls, what triggers a repaint), how an existing toggle button is wired (to answer "how does a new 'show T heatmap' checkbox reach the paint code"), and where map-loaded/map-edited events are handled (to know when to recompute `MapAnalyzer.analyze` — recomputing on every keystroke would be wasteful if edits are frequent; recomputing on "map loaded" and on an explicit "Recompute analysis" action, not on every micro-edit, is the reasonable default unless the existing file already debounces edit events for its other live-computed layers).

- [ ] **Step 2: Implement `AnalysisOverlayRenderer`**

```java
package io.github.unofficialret3.cssim.tools.mapeditor;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Paints an {@link AnalysisOverlayLayout} onto an existing map canvas (roadmap gate
 * 2, §6) — pure JavaFX painting, no computation; {@link AnalysisOverlayLayout#from}
 * already did that. Verified through {@code MapEditorSmokeCheck}/manual review, not
 * a headless unit test, matching how {@code MapEditorApp}'s other paint code is
 * already verified.
 */
public final class AnalysisOverlayRenderer {

    /** One toggleable overlay layer. */
    public enum Layer { T_HEATMAP, CT_HEATMAP, ENTRIES, CONTROL_POINT, ROTATION_PATH, CONTACT_POINTS, ELIGIBILITY }

    private AnalysisOverlayRenderer() {
    }

    /**
     * Paints every layer in {@code visibleLayers}.
     *
     * @param gc            the canvas to paint onto
     * @param layout        the drawable primitives to paint
     * @param cellSize      pixel size of one grid cell at the canvas's current zoom
     * @param visibleLayers which layers to paint this call
     * @throws NullPointerException if any argument is null
     */
    public static void paint(GraphicsContext gc, AnalysisOverlayLayout layout, double cellSize, Set<Layer> visibleLayers) {
        Objects.requireNonNull(gc, "gc");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(visibleLayers, "visibleLayers");
        if (visibleLayers.contains(Layer.T_HEATMAP)) paintHeat(gc, layout.tHeatCells(), cellSize, Color.CYAN);
        if (visibleLayers.contains(Layer.CT_HEATMAP)) paintHeat(gc, layout.ctHeatCells(), cellSize, Color.ORANGE);
        if (visibleLayers.contains(Layer.ENTRIES)) paintEntries(gc, layout.entryOutlines(), cellSize);
        if (visibleLayers.contains(Layer.CONTROL_POINT)) {
            gc.setFill(layout.controlPoint().isPresent() ? Color.LIME : Color.GRAY);
        }
        if (visibleLayers.contains(Layer.ROTATION_PATH)) paintPath(gc, layout.rotationPathCells(), cellSize);
        if (visibleLayers.contains(Layer.CONTACT_POINTS)) paintContacts(gc, layout.contactLines(), cellSize);
    }

    private static void paintHeat(GraphicsContext gc, java.util.List<AnalysisOverlayLayout.HeatCell> cells,
            double cellSize, Color base) {
        for (var cell : cells) {
            gc.setFill(base.deriveColor(0, 1, 1, 0.15 + 0.55 * (1 - cell.intensity())));
            gc.fillRect(cell.position().x() * cellSize, cell.position().y() * cellSize, cellSize, cellSize);
        }
    }

    private static final Color[] ENTRY_COLORS = {Color.RED, Color.BLUE, Color.GREEN, Color.MAGENTA, Color.YELLOW};

    private static void paintEntries(GraphicsContext gc, java.util.List<AnalysisOverlayLayout.EntryOutline> entries,
            double cellSize) {
        for (var entry : entries) {
            gc.setStroke(ENTRY_COLORS[entry.colorIndex() % ENTRY_COLORS.length]);
            gc.setLineWidth(2);
            for (var cell : entry.cells()) {
                gc.strokeRect(cell.x() * cellSize, cell.y() * cellSize, cellSize, cellSize);
            }
            gc.setFill(ENTRY_COLORS[entry.colorIndex() % ENTRY_COLORS.length]);
            gc.fillOval(entry.stagingPoint().x() * cellSize + cellSize * 0.25,
                    entry.stagingPoint().y() * cellSize + cellSize * 0.25, cellSize * 0.5, cellSize * 0.5);
        }
    }

    private static void paintPath(GraphicsContext gc, java.util.List<io.github.unofficialret3.cssim.engine.map.GridPosition> cells,
            double cellSize) {
        gc.setStroke(Color.PURPLE);
        gc.setLineWidth(3);
        for (var cell : cells) {
            gc.strokeOval(cell.x() * cellSize + cellSize * 0.35, cell.y() * cellSize + cellSize * 0.35,
                    cellSize * 0.3, cellSize * 0.3);
        }
    }

    private static void paintContacts(GraphicsContext gc, java.util.List<AnalysisOverlayLayout.ContactLine> lines,
            double cellSize) {
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(1);
        gc.setFont(Font.font(10));
        for (var line : lines) {
            double x1 = line.tCell().x() * cellSize + cellSize / 2, y1 = line.tCell().y() * cellSize + cellSize / 2;
            double x2 = line.ctCell().x() * cellSize + cellSize / 2, y2 = line.ctCell().y() * cellSize + cellSize / 2;
            gc.strokeLine(x1, y1, x2, y2);
            gc.fillText(line.tick() + "t", (x1 + x2) / 2, (y1 + y2) / 2);
        }
    }
}
```

- [ ] **Step 3: Wire toggles and live recomputation into `MapEditorApp`**

Using the patterns found in Step 1: add an `AnalysisOverlayLayout.Layer`-per-checkbox toolbar section (or reuse whatever existing toggle-list widget the file already has for its other layers); on "map loaded" and an explicit "Recompute analysis" button, call `MapAnalyzer.analyze(currentMap())` and cache the result as `AnalysisOverlayLayout.from(...)`; in the existing paint routine, after the existing layers paint, call `AnalysisOverlayRenderer.paint(gc, cachedLayout, cellSize, selectedLayers)`. Add a "Save analysis" button that calls `MapAnalysisJson.writeStamped(cachedAnalysis, MapAnalysisJson.sha256(currentMapFilePath()), analysisOutputPath())`, using whatever existing "current file path" accessor `MapEditorApp`/`MapDocument` already exposes for its own save action.

Also add the template-eligibility table (`Layer.ELIGIBILITY`'s rows: `layout.eligibilityRows()`, each a `templateId`/`site`/`eligible`/`reason`) as a simple JavaFX `TableView` or `ListView` panel, reusing whatever side-panel pattern the file already has for other inspector-style read-outs, if one exists — otherwise a minimal new `TableView<TemplateEligibility>` is acceptable as new, isolated UI.

- [ ] **Step 4: Manual verification**

Run: `./gradlew :tools:run`
Expected: the editor launches; opening each of Map1–Map7 and toggling every layer shows sensible output (heatmaps darkest near each spawn, entries outlined distinctly per site, the control point indicator matching what `data/maps/analysis/MapN.analysis.json` recorded in Task 10). This is the build order's human checkpoint — do not proceed to Phase 3 until the user has reviewed all seven maps' analyzer output through this view.

- [ ] **Step 5: Run the desktop smoke check**

Run: `./gradlew :tools:desktopSmokeCheck`
Expected: passes, confirming the editor still launches headlessly-safe with the new panel wired in.

- [ ] **Step 6: Commit**

```bash
git add tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/AnalysisOverlayRenderer.java \
        tools/src/main/java/io/github/unofficialret3/cssim/tools/mapeditor/MapEditorApp.java
git commit -m "Add the map editor's Analysis view (heatmaps, entries, eligibility)"
```

**Phase 2 complete — human checkpoint.** Do not start Phase 3 until the user has reviewed the analyzer's output for all seven maps in the editor and confirmed it looks right (design doc §9 build order, step 2).

---

## Phase 3 — Templates and instantiator

**Refinement over the spec, made concrete here (writing-plans' own job — see "File Structure" in the skill: this is where decomposition decisions get locked in):** the spec's §3.1 described `followUps` as references to "other templates' phases," implying cross-plan jumps. `GameplanPlan` validates that every `PhaseTransition.targetPhaseId()` names a phase *of the same plan* (`GameplanPlan.java`'s compact constructor), so a cross-plan reference can't be a `PhaseTransition` at all. Investigating the existing scaffolding turned up a better fit already sitting unused in production content: `TransitionKind.CALLER_ISSUED` and the whole `CallPredicate` sealed hierarchy (`OwnSurvivorCount`, `EnemyConfidenceInZoneAtLeast`, `EstimatedResistanceAtMost`, `AllOf`/`AnyOf`) exist for exactly "the IGL decides among eligible options," but no bundled tactic uses `CALLER_ISSUED` today. This plan instead builds:

- **T's Default** as *one* `GameplanPlan` whose `gather` phase has `CALLER_ISSUED` transitions to split-A/split-B's stage phases and push-A/push-B's execute phases, each gated by a reused `CallPredicate` (eligibility) and chosen among by the new `MidRoundCaller` (Phase 4). 7 phases total (`gather` + 2×split + 2×push) — well under `GameplanPlan.MAX_PHASES = 8`, so that constant is untouched.
- **T's Push-A/B and Split-A/B**, and **every CT setup** (heavy-A/B, heavy-mid, explore-A/B, retake-A/B), as their own small standalone `GameplanPlan`s — chosen directly at round start when the IGL doesn't pick Default, each with its *own* small `CALLER_ISSUED` follow-ups (rotate, stack, retake-if-planted-here, save) self-contained in 2–4 phases. This also matches real CS better: a committed CT read produces rotations/retakes within that read, not a jump to a completely different starting setup.

This reuses the executor, `Call` delivery, `TeammateReady`/`UtilityEffectReady` readiness and `GameplanPlan`'s own validation completely unchanged, exactly as the spec's §3.2 promised — it just resolves the "cross-plan reference" problem the spec left open by not needing cross-plan references at all.

### Task 13: Template schema types

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanTemplate.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplatePhase.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateSlotGroup.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateUtility.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateTransition.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplatePredicate.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateZoneRef.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanTemplateTest.java`

**Interfaces:**
- Consumes: `Side`, `TacticArchetype`, `UtilityKind` (existing), `CallPredicate`/`TransitionKind` (existing, reused for eligibility — see the refinement note above).
- Produces: the template type hierarchy Task 14 (JSON codec) and Task 15 (instantiator) both build on.

`TemplateZoneRef` is a small, closed vocabulary — deliberately not a general expression language (design doc §3.1) — of exactly the analyzer concepts templates need to reference: the site itself, the other site, a numbered entry, an entry's staging point, the nearest CT approach, the control point, or a spawn.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanTemplateTest {

    private static TemplatePhase simplePhase(String id) {
        return new TemplatePhase(id, List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())),
                List.of());
    }

    @Test
    void slotGroupSizesMustSumToFive() {
        var badPhase = new TemplatePhase("execute",
                List.of(new TemplateSlotGroup(3, new TemplateZoneRef.Site(), Optional.empty())), List.of());
        assertThrows(IllegalArgumentException.class, () -> new GameplanTemplate(
                "t-push", Side.T, true, Set.of(TacticArchetype.RUSH), List.of(badPhase), "execute"));
    }

    @Test
    void validTemplateConstructs() {
        var template = new GameplanTemplate("t-push", Side.T, true, Set.of(TacticArchetype.RUSH),
                List.of(simplePhase("execute")), "execute");
        assertEquals("t-push", template.id());
        assertTrue(template.perSite());
    }

    @Test
    void utilityMustHaveAZoneRefTarget() {
        var utility = new TemplateUtility(UtilityKind.SMOKE, new TemplateZoneRef.CtApproach());
        assertEquals(UtilityKind.SMOKE, utility.kind());
    }

    @Test
    void entryRefRejectsNegativeIndex() {
        assertThrows(IllegalArgumentException.class, () -> new TemplateZoneRef.Entry(-1));
    }

    @Test
    void spawnRefCarriesASide() {
        var ref = new TemplateZoneRef.Spawn(Side.CT);
        assertEquals(Side.CT, ref.side());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.GameplanTemplateTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `TemplateZoneRef`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.Objects;

/**
 * A small, closed vocabulary of analyzer concepts a template's slot/utility target
 * can reference (roadmap gate 2, §3.1) — deliberately not a general expression
 * language, so {@code TemplateInstantiator} stays a short, auditable switch.
 */
public sealed interface TemplateZoneRef
        permits TemplateZoneRef.Site, TemplateZoneRef.OtherSite, TemplateZoneRef.Entry,
        TemplateZoneRef.Staging, TemplateZoneRef.CtApproach, TemplateZoneRef.ControlPoint, TemplateZoneRef.Spawn {

    /** This template's own site parameter (only valid on a {@code perSite} template). */
    record Site() implements TemplateZoneRef {
    }

    /** The site that is not this template's own site parameter. */
    record OtherSite() implements TemplateZoneRef {
    }

    /** The {@code index}-th entry (0-based) into this template's own site, on this
     *  template's own side.
     *
     *  @param index the entry's position in {@code MapAnalysis.entriesFor(side, site)}
     */
    record Entry(int index) implements TemplateZoneRef {
        /** @throws IllegalArgumentException if {@code index} is negative */
        public Entry {
            if (index < 0) throw new IllegalArgumentException("index must be nonnegative, was " + index);
        }
    }

    /** The {@code entryIndex}-th entry's staging point, as a single-cell zone.
     *
     *  @param entryIndex the entry's position in {@code MapAnalysis.entriesFor(side, site)}
     */
    record Staging(int entryIndex) implements TemplateZoneRef {
        /** @throws IllegalArgumentException if {@code entryIndex} is negative */
        public Staging {
            if (entryIndex < 0) throw new IllegalArgumentException("entryIndex must be nonnegative, was " + entryIndex);
        }
    }

    /** This template's own site's primary (index-0) CT entry — used to target
     *  utility at the CT approach into the site, regardless of this template's
     *  own side. */
    record CtApproach() implements TemplateZoneRef {
    }

    /** The map's control point (only resolvable when {@code MapAnalysis.controlPoint()}
     *  is present — a template referencing this must be gated ineligible otherwise). */
    record ControlPoint() implements TemplateZoneRef {
    }

    /** A side's spawn zone.
     *
     *  @param side the spawning side
     */
    record Spawn(Side side) implements TemplateZoneRef {
        /** @throws NullPointerException if {@code side} is null */
        public Spawn {
            Objects.requireNonNull(side, "side");
        }
    }
}
```

- [ ] **Step 4: Implement `TemplateUtility`, `TemplateSlotGroup`, `TemplateTransition`, `TemplatePhase`, `GameplanTemplate`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.UtilityKind;

import java.util.Objects;

/**
 * A template slot group's requested utility (roadmap gate 2, §3.1) — the template
 * counterpart of {@link UtilityObjective}, with a {@link TemplateZoneRef} target
 * instead of a literal {@link io.github.unofficialret3.cssim.engine.map.ZoneId}.
 *
 * @param kind   the utility kind to throw
 * @param target where to throw it
 */
public record TemplateUtility(UtilityKind kind, TemplateZoneRef target) {

    /** @throws NullPointerException if either argument is null */
    public TemplateUtility {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(target, "target");
    }
}
```

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;
import java.util.Optional;

/**
 * One group of players within a {@link TemplatePhase}, all moving to the same
 * target (roadmap gate 2, §3.1) — expands into that many {@link GameplanSlot}s at
 * instantiation time.
 *
 * @param size     how many of the five slots this group covers
 * @param target   where this group goes
 * @param utility  this group's requested utility, if any — applied to every slot
 *                 in the group identically (a group never splits its utility
 *                 request across its own members)
 */
public record TemplateSlotGroup(int size, TemplateZoneRef target, Optional<TemplateUtility> utility) {

    /**
     * Validates this group.
     *
     * @throws NullPointerException     if {@code target} or {@code utility} is null
     * @throws IllegalArgumentException if {@code size} is not in {@code [1, 5]}
     */
    public TemplateSlotGroup {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(utility, "utility");
        if (size < 1 || size > 5) {
            throw new IllegalArgumentException("size must be in [1, 5], was " + size);
        }
    }
}
```

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.Objects;

/**
 * One of a {@link TemplatePhase}'s outgoing edges (roadmap gate 2, §3.1/§4) — the
 * template counterpart of {@link PhaseTransition}, referencing a target phase by id
 * within the *instantiated* plan (for a {@code PRE_AGREED} transition, always a
 * phase of the same template; for a {@code CALLER_ISSUED} one on Default, one of
 * the other embedded tactics' first phase — see {@code TemplateInstantiator}).
 *
 * @param targetPhaseId the destination phase's id
 * @param kind          {@link TransitionKind#PRE_AGREED} or {@link TransitionKind#CALLER_ISSUED}
 * @param predicate     this transition's eligibility gate — a {@link
 *                      TemplatePredicate}, not a literal {@link CallPredicate}
 *                      directly: a predicate like "enemy confidence at the *other*
 *                      site" can't be a concrete {@code CallPredicate} until the
 *                      template is instantiated for a specific site
 */
public record TemplateTransition(String targetPhaseId, TransitionKind kind, TemplatePredicate predicate) {

    /**
     * Validates this transition.
     *
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code targetPhaseId} is blank
     */
    public TemplateTransition {
        Objects.requireNonNull(targetPhaseId, "targetPhaseId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(predicate, "predicate");
        if (targetPhaseId.isBlank()) {
            throw new IllegalArgumentException("targetPhaseId must not be blank");
        }
    }
}
```

- [ ] **Step 3a: Implement `TemplatePredicate`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * The template counterpart of {@link CallPredicate} (roadmap gate 2, §3.1/§4): the
 * site-independent cases wrap a literal {@link CallPredicate} directly (used
 * as-is, unresolved); the site-dependent cases carry {@link TemplateZoneRef}s
 * instead of literal {@link io.github.unofficialret3.cssim.engine.map.ZoneId}s,
 * resolved against a specific site only at instantiation time (see {@code
 * TemplateInstantiator#resolvePredicate}).
 */
public sealed interface TemplatePredicate
        permits TemplatePredicate.Literal, TemplatePredicate.EnemyConfidenceAtLeast,
        TemplatePredicate.ResistanceAtMost, TemplatePredicate.BombPlantedAt,
        TemplatePredicate.AllOf, TemplatePredicate.AnyOf {

    /** Wraps a {@link CallPredicate} that needs no zone resolution (e.g. {@link
     *  OwnSurvivorCount}, {@link ElapsedRoundTicksAtLeast}, {@link BombStateIs},
     *  {@link TeammateReady}, {@link UtilityEffectReady}). */
    record Literal(CallPredicate predicate) implements TemplatePredicate {
        /** @throws NullPointerException if {@code predicate} is null */
        public Literal {
            Objects.requireNonNull(predicate, "predicate");
        }
    }

    /** Template counterpart of {@link EnemyConfidenceInZoneAtLeast}. */
    record EnemyConfidenceAtLeast(TemplateZoneRef zone, double threshold) implements TemplatePredicate {
        /** @throws NullPointerException if {@code zone} is null */
        public EnemyConfidenceAtLeast {
            Objects.requireNonNull(zone, "zone");
        }
    }

    /** Template counterpart of {@link EstimatedResistanceAtMost}. */
    record ResistanceAtMost(TemplateZoneRef zone, List<TemplateZoneRef> alternatives, ResistanceLevel level)
            implements TemplatePredicate {
        /** @throws NullPointerException if any argument, or any element of {@code
         *          alternatives}, is null */
        public ResistanceAtMost {
            Objects.requireNonNull(zone, "zone");
            alternatives = List.copyOf(Objects.requireNonNull(alternatives, "alternatives"));
            Objects.requireNonNull(level, "level");
        }
    }

    /** Template counterpart of {@link BombPlantedInZone}. */
    record BombPlantedAt(TemplateZoneRef zone) implements TemplatePredicate {
        /** @throws NullPointerException if {@code zone} is null */
        public BombPlantedAt {
            Objects.requireNonNull(zone, "zone");
        }
    }

    /** Template counterpart of {@link AllOf} — 2-4 children, same bound. */
    record AllOf(List<TemplatePredicate> children) implements TemplatePredicate {
        /** @throws IllegalArgumentException if {@code children} does not contain 2-4 entries */
        public AllOf {
            children = List.copyOf(Objects.requireNonNull(children, "children"));
            if (children.size() < 2 || children.size() > 4) {
                throw new IllegalArgumentException("AllOf needs 2-4 predicates, got " + children.size());
            }
        }
    }

    /** Template counterpart of {@link AnyOf} — 2-4 children, same bound. */
    record AnyOf(List<TemplatePredicate> children) implements TemplatePredicate {
        /** @throws IllegalArgumentException if {@code children} does not contain 2-4 entries */
        public AnyOf {
            children = List.copyOf(Objects.requireNonNull(children, "children"));
            if (children.size() < 2 || children.size() > 4) {
                throw new IllegalArgumentException("AnyOf needs 2-4 predicates, got " + children.size());
            }
        }
    }
}
```

```java
package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * One phase of a {@link GameplanTemplate} (roadmap gate 2, §3.1) — the template
 * counterpart of {@link GameplanPhase}: slot groups summing to five players instead
 * of five literal {@link GameplanSlot}s, and {@link TemplateTransition}s instead of
 * {@link PhaseTransition}s.
 *
 * @param id          this phase's identifier, unique within its template
 * @param slotGroups  this phase's slot groups; sizes must sum to exactly five
 * @param transitions this phase's outgoing edges, in authored order
 */
public record TemplatePhase(String id, List<TemplateSlotGroup> slotGroups, List<TemplateTransition> transitions) {

    /**
     * Validates this phase.
     *
     * @throws NullPointerException     if any argument, or any list element, is null
     * @throws IllegalArgumentException if {@code id} is blank, or {@code
     *                                  slotGroups}' sizes don't sum to exactly five
     */
    public TemplatePhase {
        Objects.requireNonNull(id, "id");
        slotGroups = List.copyOf(Objects.requireNonNull(slotGroups, "slotGroups"));
        transitions = List.copyOf(Objects.requireNonNull(transitions, "transitions"));
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        int total = slotGroups.stream().mapToInt(TemplateSlotGroup::size).sum();
        if (total != 5) {
            throw new IllegalArgumentException("slotGroups must sum to exactly five slots, got " + total);
        }
    }
}
```

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A map-agnostic tactic, written once and instantiated per map/site by {@code
 * TemplateInstantiator} against a {@code MapAnalysis} (roadmap gate 2, §3.1) — the
 * source content for gate 2's seven fixed tactics (t-push, t-split, t-default,
 * ct-heavy, ct-heavy-mid, ct-explore, ct-retake).
 *
 * @param id          stable template identifier (e.g. {@code "t-push"})
 * @param side        the side this template is for
 * @param perSite     whether this template instantiates once per eligible site
 *                     ({@code A_SITE}/{@code B_SITE}) or once globally
 * @param tags        this template's style tags
 * @param phases      this template's phases
 * @param startPhaseId the phase a round starts in when this template is chosen
 *                     directly (not reached via another template's follow-up)
 */
public record GameplanTemplate(String id, Side side, boolean perSite, Set<TacticArchetype> tags,
        List<TemplatePhase> phases, String startPhaseId) {

    /**
     * Validates this template.
     *
     * @throws NullPointerException     if any argument, or any list/set element, is null
     * @throws IllegalArgumentException if {@code id} or {@code startPhaseId} is
     *                                  blank, {@code phases} is empty, two phases
     *                                  share an id, or {@code startPhaseId}/any
     *                                  transition target references an unknown
     *                                  phase of this same template (a {@code
     *                                  CALLER_ISSUED} transition's target phase is
     *                                  exempt — it may belong to another template
     *                                  the instantiator merges in, per Task 17)
     */
    public GameplanTemplate {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(side, "side");
        tags = Set.copyOf(Objects.requireNonNull(tags, "tags"));
        phases = List.copyOf(Objects.requireNonNull(phases, "phases"));
        Objects.requireNonNull(startPhaseId, "startPhaseId");
        if (id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        if (startPhaseId.isBlank()) throw new IllegalArgumentException("startPhaseId must not be blank");
        if (phases.isEmpty()) throw new IllegalArgumentException("phases must not be empty");
        List<String> phaseIds = phases.stream().map(TemplatePhase::id).toList();
        for (int i = 0; i < phaseIds.size(); i++) {
            if (phaseIds.indexOf(phaseIds.get(i)) != i) {
                throw new IllegalArgumentException("Duplicate phase id: " + phaseIds.get(i));
            }
        }
        if (!phaseIds.contains(startPhaseId)) {
            throw new IllegalArgumentException("startPhaseId " + startPhaseId + " references no phase");
        }
        for (TemplatePhase phase : phases) {
            for (TemplateTransition transition : phase.transitions()) {
                if (transition.kind() == TransitionKind.PRE_AGREED && !phaseIds.contains(transition.targetPhaseId())) {
                    throw new IllegalArgumentException("Phase " + phase.id()
                            + " has a PRE_AGREED transition to unknown phase " + transition.targetPhaseId());
                }
            }
        }
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.GameplanTemplateTest"`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/GameplanTemplate.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplatePhase.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateSlotGroup.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateUtility.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateTransition.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateZoneRef.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/GameplanTemplateTest.java
git commit -m "Add gate 2's map-agnostic tactic template schema"
```

### Task 14: `TemplateJson` codec

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticsJson.java` (widen predicate methods)
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateJson.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplateJsonTest.java`

**Interfaces:**
- Consumes: `GameplanTemplate` and friends (Task 13), `JsonParser`/`JsonWriter` (existing).
- Produces: `TemplateJson.load(Path path) -> GameplanTemplate`; `TemplateJson.decode(Object json) -> GameplanTemplate` (mirrors `GameplanLoader.load`'s two-overload shape).

Reuses `TacticsJson`'s existing predicate encode/decode switch rather than duplicating the whole `CallPredicate` JSON shape a second time — that switch is exhaustive over a sealed type, so if Task 16 adds a new predicate case later, both this codec and `TacticsJson`'s own compile-time exhaustiveness check catch a missed case automatically.

- [ ] **Step 1: Widen `TacticsJson`'s predicate methods to package-private**

In `TacticsJson.java`, change:

```java
private static Map<String,Object> predicate(CallPredicate p) {
```

to

```java
static Map<String,Object> predicate(CallPredicate p) {
```

and

```java
private static CallPredicate predicate(Map<?,?> p,int depth) {
```

to

```java
static CallPredicate predicate(Map<?,?> p,int depth) {
```

Both stay non-`public` — package-private is exactly what `TemplateJson`, in the same `engine.tactics` package, needs.

- [ ] **Step 2: Write the failing `TemplateJson` tests**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TemplateJsonTest {

    private static final String PUSH_TEMPLATE_JSON = """
            {
              "schemaVersion": 1,
              "id": "t-push",
              "side": "T",
              "perSite": true,
              "tags": ["RUSH", "FAST_TEMPO"],
              "startPhaseId": "execute",
              "phases": [
                {
                  "id": "execute",
                  "slotGroups": [
                    { "size": 5, "target": { "kind": "site" },
                      "utility": { "kind": "FLASH", "target": { "kind": "entry", "index": 0 } } }
                  ],
                  "transitions": []
                }
              ]
            }
            """;

    @Test
    void decodesASimpleSinglePhaseTemplate() {
        GameplanTemplate template = TemplateJson.decode(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(PUSH_TEMPLATE_JSON));
        assertEquals("t-push", template.id());
        assertEquals(Side.T, template.side());
        assertTrue(template.perSite());
        assertEquals(1, template.phases().size());
        TemplateSlotGroup group = template.phases().get(0).slotGroups().get(0);
        assertEquals(5, group.size());
        assertInstanceOf(TemplateZoneRef.Site.class, group.target());
        assertTrue(group.utility().isPresent());
        assertInstanceOf(TemplateZoneRef.Entry.class, group.utility().get().target());
        assertEquals(0, ((TemplateZoneRef.Entry) group.utility().get().target()).index());
    }

    private static final String DEFAULT_WITH_CALLER_ISSUED_JSON = """
            {
              "schemaVersion": 1,
              "id": "t-default",
              "side": "T",
              "perSite": false,
              "tags": ["DEFAULT", "SLOW_TEMPO"],
              "startPhaseId": "gather",
              "phases": [
                {
                  "id": "gather",
                  "slotGroups": [ { "size": 5, "target": { "kind": "spawn", "side": "T" } } ],
                  "transitions": [
                    { "target": "push-a-execute", "kind": "CALLER_ISSUED",
                      "predicate": { "type": "survivors", "comparison": "AT_LEAST", "threshold": 3 } }
                  ]
                }
              ]
            }
            """;

    @Test
    void decodesACallerIssuedTransitionToAnUnknownPhaseId() {
        // "push-a-execute" is not a phase of THIS template - allowed, since Task 17
        // resolves CALLER_ISSUED targets against the merged plan, not this template alone.
        GameplanTemplate template = TemplateJson.decode(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(DEFAULT_WITH_CALLER_ISSUED_JSON));
        TemplateTransition transition = template.phases().get(0).transitions().get(0);
        assertEquals("push-a-execute", transition.targetPhaseId());
        assertEquals(TransitionKind.CALLER_ISSUED, transition.kind());
        assertInstanceOf(TemplatePredicate.Literal.class, transition.predicate());
        assertInstanceOf(OwnSurvivorCount.class, ((TemplatePredicate.Literal) transition.predicate()).predicate());
    }

    private static final String RETAKE_WITH_ZONE_REF_PREDICATE_JSON = """
            {
              "schemaVersion": 1,
              "id": "ct-retake",
              "side": "CT",
              "perSite": true,
              "tags": ["RETAKE_ORIENTED"],
              "startPhaseId": "light-hold",
              "phases": [
                {
                  "id": "light-hold",
                  "slotGroups": [ { "size": 5, "target": { "kind": "staging", "entryIndex": 0 } } ],
                  "transitions": [
                    { "target": "retake-execute", "kind": "CALLER_ISSUED",
                      "predicate": { "type": "bombPlantedAt", "zone": { "kind": "site" } } }
                  ]
                },
                { "id": "retake-execute",
                  "slotGroups": [ { "size": 5, "target": { "kind": "site" } } ], "transitions": [] }
              ]
            }
            """;

    @Test
    void decodesAZoneRefPredicate() {
        GameplanTemplate template = TemplateJson.decode(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(RETAKE_WITH_ZONE_REF_PREDICATE_JSON));
        TemplateTransition transition = template.phases().get(0).transitions().get(0);
        assertInstanceOf(TemplatePredicate.BombPlantedAt.class, transition.predicate());
        assertInstanceOf(TemplateZoneRef.Site.class, ((TemplatePredicate.BombPlantedAt) transition.predicate()).zone());
    }
}
```

- [ ] **Step 3: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplateJsonTest"`
Expected: compile failure.

- [ ] **Step 4: Implement `TemplateJson`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Loads gate 2's map-agnostic {@link GameplanTemplate} JSON (roadmap gate 2, §3.1),
 * mirroring {@code GameplanLoader}'s exact schema conventions (unknown fields
 * rejected). Unlike {@code GameplanLoader}, this performs no map-relative
 * validation — a template has no map yet; {@code TemplateInstantiator} (Task 15)
 * validates the *result* of resolving it against one.
 */
public final class TemplateJson {

    private TemplateJson() {
    }

    /**
     * Loads a UTF-8 template from an explicit path.
     *
     * @param path JSON data file
     * @return the decoded template
     * @throws NullPointerException     if {@code path} is null
     * @throws UncheckedIOException     if the file cannot be read
     * @throws IllegalArgumentException if the JSON or template schema is invalid
     */
    public static GameplanTemplate load(Path path) {
        try {
            return decode(JsonParser.parse(Files.readString(path)));
        } catch (IOException e) {
            throw new UncheckedIOException("failed to read template file: " + path, e);
        }
    }

    /**
     * Decodes a template from already-parsed JSON.
     *
     * @param value parsed JSON (from {@link JsonParser#parse})
     * @return the decoded template
     * @throws IllegalArgumentException for malformed content, an unsupported
     *                                  schema version, or an unknown field/enum value
     */
    public static GameplanTemplate decode(Object value) {
        Map<?, ?> root = object(value);
        fields(root, "schemaVersion", "id", "side", "perSite", "tags", "startPhaseId", "phases");
        if (integer(root, "schemaVersion") != 1) {
            throw new IllegalArgumentException("Unsupported template schemaVersion");
        }
        Side side = Side.valueOf(string(root, "side"));
        Set<TacticArchetype> tags = new LinkedHashSet<>();
        for (Object tag : list(root, "tags")) {
            tags.add(TacticArchetype.valueOf((String) tag));
        }
        List<TemplatePhase> phases = new ArrayList<>();
        for (Object rawPhase : list(root, "phases")) {
            phases.add(phase(object(rawPhase)));
        }
        return new GameplanTemplate(string(root, "id"), side, bool(root, "perSite"), tags, phases,
                string(root, "startPhaseId"));
    }

    private static TemplatePhase phase(Map<?, ?> value) {
        fields(value, "id", "slotGroups", "transitions");
        List<TemplateSlotGroup> groups = new ArrayList<>();
        for (Object raw : list(value, "slotGroups")) {
            groups.add(slotGroup(object(raw)));
        }
        List<TemplateTransition> transitions = new ArrayList<>();
        for (Object raw : list(value, "transitions")) {
            transitions.add(transition(object(raw)));
        }
        return new TemplatePhase(string(value, "id"), groups, transitions);
    }

    private static TemplateSlotGroup slotGroup(Map<?, ?> value) {
        fields(value, "size", "target", "utility");
        int size = integer(value, "size");
        TemplateZoneRef target = zoneRef(object(value.get("target")));
        Optional<TemplateUtility> utility = value.containsKey("utility")
                ? Optional.of(utility(object(value.get("utility")))) : Optional.empty();
        return new TemplateSlotGroup(size, target, utility);
    }

    private static TemplateUtility utility(Map<?, ?> value) {
        fields(value, "kind", "target");
        UtilityKind kind = UtilityKind.valueOf(string(value, "kind"));
        if (kind == UtilityKind.MOLOTOV) {
            throw new IllegalArgumentException("Molotov utility targets are not supported yet");
        }
        return new TemplateUtility(kind, zoneRef(object(value.get("target"))));
    }

    private static TemplateTransition transition(Map<?, ?> value) {
        fields(value, "target", "kind", "predicate");
        return new TemplateTransition(string(value, "target"), TransitionKind.valueOf(string(value, "kind")),
                templatePredicate(object(value.get("predicate")), 0));
    }

    /** The site-independent predicate types decode straight through {@link
     *  TacticsJson}'s existing switch, wrapped in {@link TemplatePredicate.Literal};
     *  the zone-ref-bearing ones ({@code bombPlantedAt}, {@code enemyConfidence},
     *  {@code resistance}) and their {@code all}/{@code any} combinators are
     *  template-specific and decoded here instead. */
    private static TemplatePredicate templatePredicate(Map<?, ?> value, int depth) {
        if (depth > 4) {
            throw new IllegalArgumentException("Predicate nesting exceeds four levels");
        }
        String type = string(value, "type");
        return switch (type) {
            case "bombPlantedAt" -> {
                fields(value, "type", "zone");
                yield new TemplatePredicate.BombPlantedAt(zoneRef(object(value.get("zone"))));
            }
            case "enemyConfidence" -> {
                fields(value, "type", "zone", "threshold");
                yield new TemplatePredicate.EnemyConfidenceAtLeast(zoneRef(object(value.get("zone"))),
                        ((Number) value.get("threshold")).doubleValue());
            }
            case "resistance" -> {
                fields(value, "type", "zone", "alternatives", "level");
                yield new TemplatePredicate.ResistanceAtMost(zoneRef(object(value.get("zone"))),
                        list(value, "alternatives").stream().map(z -> zoneRef(object(z))).toList(),
                        ResistanceLevel.valueOf(string(value, "level")));
            }
            case "all", "any" -> {
                fields(value, "type", "children");
                var children = list(value, "children").stream()
                        .map(c -> templatePredicate(object(c), depth + 1)).toList();
                yield type.equals("all") ? new TemplatePredicate.AllOf(children) : new TemplatePredicate.AnyOf(children);
            }
            default -> new TemplatePredicate.Literal(TacticsJson.predicate(value, depth));
        };
    }

    private static TemplateZoneRef zoneRef(Map<?, ?> value) {
        String kind = string(value, "kind");
        return switch (kind) {
            case "site" -> { fields(value, "kind"); yield new TemplateZoneRef.Site(); }
            case "otherSite" -> { fields(value, "kind"); yield new TemplateZoneRef.OtherSite(); }
            case "entry" -> { fields(value, "kind", "index"); yield new TemplateZoneRef.Entry(integer(value, "index")); }
            case "staging" -> { fields(value, "kind", "entryIndex"); yield new TemplateZoneRef.Staging(integer(value, "entryIndex")); }
            case "ctApproach" -> { fields(value, "kind"); yield new TemplateZoneRef.CtApproach(); }
            case "controlPoint" -> { fields(value, "kind"); yield new TemplateZoneRef.ControlPoint(); }
            case "spawn" -> { fields(value, "kind", "side"); yield new TemplateZoneRef.Spawn(Side.valueOf(string(value, "side"))); }
            default -> throw new IllegalArgumentException("Unknown zone ref kind: " + kind);
        };
    }

    private static Map<?, ?> object(Object v) {
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("Expected object");
        return m;
    }

    private static List<?> list(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof List<?> l)) throw new IllegalArgumentException("Expected array: " + key);
        return l;
    }

    private static String string(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof String s)) throw new IllegalArgumentException("Expected string: " + key);
        return s;
    }

    private static boolean bool(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Boolean b)) throw new IllegalArgumentException("Expected boolean: " + key);
        return b;
    }

    private static int integer(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || n.doubleValue() != (int) n.doubleValue()) {
            throw new IllegalArgumentException("Expected integer: " + key);
        }
        return n.intValue();
    }

    private static void fields(Map<?, ?> v, String... keys) {
        for (var k : v.keySet()) {
            if (!List.of(keys).contains(k)) {
                throw new IllegalArgumentException("Unknown field: " + k);
            }
        }
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplateJsonTest"`
Expected: PASS.

- [ ] **Step 6: Run the full `engine.tactics` test suite to confirm the `TacticsJson` widening didn't break anything**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.*"`
Expected: PASS, same count as before plus new tests.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticsJson.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateJson.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplateJsonTest.java
git commit -m "Add TemplateJson codec, reusing TacticsJson's predicate encoding"
```

### Task 15: `TemplateInstantiator` — reference resolution and standalone instantiation

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiator.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiatorTest.java`

**Interfaces:**
- Consumes: `GameplanTemplate` and friends (Task 13), `MapAnalysis`/`SiteEntry` (Phase 1, Task 2), `SiteCommitmentTracker.A_SITE`/`B_SITE` (existing, reused).
- Produces: `TemplateInstantiator.buildDerivedZoneMap(MapAnalysis analysis) -> Map<ZoneId, List<GridPosition>>`; `TemplateInstantiator.resolve(TemplateZoneRef ref, Side templateSide, Optional<ZoneId> site, MapAnalysis analysis) -> ZoneId`; `TemplateInstantiator.instantiateStandalone(GameplanTemplate template, MapAnalysis analysis, Optional<ZoneId> site, MapId mapId, String revision) -> GameplanPlan`.

Every `GameplanTemplate` other than `t-default` is fully self-contained — its own `CALLER_ISSUED` follow-ups (rotate, stack, retake, save) target phases of the *same* template, exactly like its `PRE_AGREED` ones. `GameplanPlan`'s own compact constructor already validates every transition target against the plan's own phase ids, so `instantiateStandalone` needs no special-case rejection for `t-default` (whose `CALLER_ISSUED` targets are genuinely foreign) — attempting to standalone-instantiate it fails naturally, for the right reason, through that existing validation. Only entry staging points need a *new* derived zone (a single-cell zone per entry); everything else (`Site`/`OtherSite`/`Entry`/`ControlPoint`/`Spawn`) resolves to a `ZoneId` `MapAnalysis` already carries.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TemplateInstantiatorTest {

    private static MapAnalysis analysisWithOneEntryPerSite() {
        var tEntryA = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_0"),
                List.of(new GridPosition(0, 0)), new GridPosition(0, 0));
        var ctEntryA = new SiteEntry(new ZoneId("A_SITE"), Side.CT, new ZoneId("__derived:A_SITE_CT_0"),
                List.of(new GridPosition(1, 0)), new GridPosition(1, 0));
        var field = new TravelTimeField(2, 1, new double[][]{{0.0, 1.0}});
        return new MapAnalysis(new MapId("instantiator-test"), MapAnalyzer.ANALYZER_VERSION, field, field,
                List.of(tEntryA), List.of(ctEntryA), Optional.empty(), List.of(), List.of(),
                List.of(new TemplateEligibility("t-push", Optional.of("A_SITE"), true, "1 T entry")));
    }

    @Test
    void buildDerivedZoneMapRegistersEveryEntryAndItsStagingPoint() {
        var analysis = analysisWithOneEntryPerSite();
        var derived = TemplateInstantiator.buildDerivedZoneMap(analysis);

        assertEquals(List.of(new GridPosition(0, 0)), derived.get(new ZoneId("__derived:A_SITE_T_0")));
        assertEquals(List.of(new GridPosition(0, 0)), derived.get(new ZoneId("__derived:A_SITE_T_0_STAGING")));
        assertEquals(List.of(new GridPosition(1, 0)), derived.get(new ZoneId("__derived:A_SITE_CT_0")));
    }

    @Test
    void resolveHandlesEveryRefKind() {
        var analysis = analysisWithOneEntryPerSite();
        ZoneId aSite = new ZoneId("A_SITE");

        assertEquals(aSite, TemplateInstantiator.resolve(new TemplateZoneRef.Site(), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("B_SITE"), TemplateInstantiator.resolve(new TemplateZoneRef.OtherSite(), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("__derived:A_SITE_T_0"),
                TemplateInstantiator.resolve(new TemplateZoneRef.Entry(0), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("__derived:A_SITE_T_0_STAGING"),
                TemplateInstantiator.resolve(new TemplateZoneRef.Staging(0), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("__derived:A_SITE_CT_0_STAGING"),
                TemplateInstantiator.resolve(new TemplateZoneRef.CtApproach(), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("T_SPAWN"),
                TemplateInstantiator.resolve(new TemplateZoneRef.Spawn(Side.T), Side.T, Optional.empty(), analysis));
    }

    @Test
    void resolveControlPointThrowsWhenAbsent() {
        var analysis = analysisWithOneEntryPerSite();
        assertThrows(IllegalStateException.class, () ->
                TemplateInstantiator.resolve(new TemplateZoneRef.ControlPoint(), Side.CT, Optional.empty(), analysis));
    }

    @Test
    void instantiateStandaloneBuildsAValidPlan() {
        var analysis = analysisWithOneEntryPerSite();
        var template = new GameplanTemplate("t-push", Side.T, true, Set.of(TacticArchetype.RUSH),
                List.of(new TemplatePhase("execute",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "execute");

        GameplanPlan plan = TemplateInstantiator.instantiateStandalone(template, analysis, Optional.of(new ZoneId("A_SITE")),
                new MapId("instantiator-test"), "gate2-v1");

        assertEquals(Side.T, plan.side());
        assertEquals(new MapId("instantiator-test"), plan.mapId());
        assertEquals(5, plan.phases().get(0).definition().slots().size());
        assertTrue(plan.phases().get(0).definition().slots().stream()
                .allMatch(s -> s.zoneObjective().equals(new ZoneId("A_SITE"))));
    }

    @Test
    void instantiatingAnIneligibleTemplateThrows() {
        var analysis = analysisWithOneEntryPerSite(); // no eligibility entry for t-split/B_SITE
        var template = new GameplanTemplate("t-split", Side.T, true, Set.of(TacticArchetype.SPLIT),
                List.of(new TemplatePhase("execute",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "execute");

        assertThrows(IllegalStateException.class, () -> TemplateInstantiator.instantiateStandalone(
                template, analysis, Optional.of(new ZoneId("B_SITE")), new MapId("instantiator-test"), "gate2-v1"));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplateInstantiatorTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `TemplateInstantiator`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Turns a map-agnostic {@link GameplanTemplate} into a real {@link GameplanPlan}
 * against one map's {@link MapAnalysis} (roadmap gate 2, §3.2) — a pure function:
 * the same template and analysis always produce byte-identical output.
 */
public final class TemplateInstantiator {

    private TemplateInstantiator() {
    }

    /**
     * Builds every derived zone a template on this map could reference: each
     * entry's own zone (already named by the analyzer) plus a new single-cell
     * staging zone per entry.
     *
     * @param analysis the analysis to derive zones from
     * @return zone id to walkable-cell-list map, ready for {@link
     *         io.github.unofficialret3.cssim.engine.map.GridMap#withDerivedZones}
     * @throws NullPointerException if {@code analysis} is null
     */
    public static Map<ZoneId, List<GridPosition>> buildDerivedZoneMap(MapAnalysis analysis) {
        Objects.requireNonNull(analysis, "analysis");
        Map<ZoneId, List<GridPosition>> result = new LinkedHashMap<>();
        for (SiteEntry entry : analysis.tEntries()) registerEntry(result, entry);
        for (SiteEntry entry : analysis.ctEntries()) registerEntry(result, entry);
        return result;
    }

    private static void registerEntry(Map<ZoneId, List<GridPosition>> result, SiteEntry entry) {
        result.put(entry.derivedZoneId(), entry.cells());
        result.put(stagingZoneId(entry), List.of(entry.stagingPoint()));
    }

    private static ZoneId stagingZoneId(SiteEntry entry) {
        return new ZoneId(entry.derivedZoneId().value() + "_STAGING");
    }

    /**
     * Resolves a template zone reference to a concrete zone id.
     *
     * @param ref          the reference to resolve
     * @param templateSide the referencing template's own side (used for {@code
     *                     Entry}/{@code Staging}; irrelevant for the rest)
     * @param site         the site being instantiated for, if any
     * @param analysis     the analysis to resolve against
     * @return the resolved zone id
     * @throws NullPointerException  if {@code ref} or {@code analysis} is null
     * @throws IllegalStateException if {@code site} is required but absent, an
     *                               {@code Entry}/{@code Staging} index is out of
     *                               range, {@code CtApproach} has no CT entry for
     *                               this site, or {@code ControlPoint} has no
     *                               control point on this map
     */
    public static ZoneId resolve(TemplateZoneRef ref, Side templateSide, Optional<ZoneId> site, MapAnalysis analysis) {
        Objects.requireNonNull(ref, "ref");
        Objects.requireNonNull(analysis, "analysis");
        return switch (ref) {
            case TemplateZoneRef.Site ignored -> requireSite(site);
            case TemplateZoneRef.OtherSite ignored -> otherSite(requireSite(site));
            case TemplateZoneRef.Entry e -> entryAt(analysis, templateSide, requireSite(site), e.index()).derivedZoneId();
            case TemplateZoneRef.Staging s -> stagingZoneId(entryAt(analysis, templateSide, requireSite(site), s.entryIndex()));
            case TemplateZoneRef.CtApproach ignored -> stagingZoneId(entryAt(analysis, Side.CT, requireSite(site), 0));
            case TemplateZoneRef.ControlPoint ignored -> analysis.controlPoint()
                    .orElseThrow(() -> new IllegalStateException("No control point on this map"));
            case TemplateZoneRef.Spawn s -> new ZoneId(s.side() + "_SPAWN");
        };
    }

    private static ZoneId requireSite(Optional<ZoneId> site) {
        return site.orElseThrow(() -> new IllegalStateException("This reference needs a site, but none was given"));
    }

    private static ZoneId otherSite(ZoneId site) {
        return site.equals(SiteCommitmentTracker.A_SITE) ? SiteCommitmentTracker.B_SITE : SiteCommitmentTracker.A_SITE;
    }

    private static SiteEntry entryAt(MapAnalysis analysis, Side side, ZoneId site, int index) {
        List<SiteEntry> entries = analysis.entriesFor(side, site);
        if (index >= entries.size()) {
            throw new IllegalStateException("Entry index " + index + " out of range for " + site + "/" + side
                    + " (" + entries.size() + " entries)");
        }
        return entries.get(index);
    }

    /**
     * Instantiates a self-contained template (every template except {@code
     * t-default}) into a real plan.
     *
     * @param template the template to instantiate
     * @param analysis the map's analysis
     * @param site     the site to instantiate for; must be present iff {@code
     *                 template.perSite()}
     * @param mapId    the plan's map id
     * @param revision the plan's content revision
     * @return the instantiated plan
     * @throws NullPointerException     if any argument except {@code site} is null
     * @throws IllegalArgumentException if {@code site.isPresent() != template.perSite()}
     * @throws IllegalStateException    if {@code analysis.eligibility()} marks this
     *                                  (template, site) combination ineligible, or a
     *                                  reference inside the template fails to
     *                                  resolve (see {@link #resolve})
     */
    public static GameplanPlan instantiateStandalone(GameplanTemplate template, MapAnalysis analysis,
            Optional<ZoneId> site, MapId mapId, String revision) {
        Objects.requireNonNull(template, "template");
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(revision, "revision");
        if (site.isPresent() != template.perSite()) {
            throw new IllegalArgumentException("site presence " + site.isPresent()
                    + " does not match template.perSite() " + template.perSite());
        }
        checkEligible(template, analysis, site);

        List<GameplanPhase> phases = new ArrayList<>();
        for (TemplatePhase templatePhase : template.phases()) {
            List<GameplanSlot> slots = new ArrayList<>();
            for (TemplateSlotGroup group : templatePhase.slotGroups()) {
                ZoneId target = resolve(group.target(), template.side(), site, analysis);
                Optional<UtilityObjective> utility = group.utility()
                        .map(u -> new UtilityObjective(u.kind(), resolve(u.target(), template.side(), site, analysis)));
                for (int i = 0; i < group.size(); i++) {
                    slots.add(new GameplanSlot("", target, utility));
                }
            }
            List<PhaseTransition> transitions = new ArrayList<>();
            for (TemplateTransition t : templatePhase.transitions()) {
                transitions.add(new PhaseTransition(t.targetPhaseId(), t.predicate(), t.kind()));
            }
            String definitionId = template.id() + "-" + templatePhase.id();
            GameplanDefinition definition = new GameplanDefinition(definitionId, revision, mapId, template.side(),
                    definitionId, template.tags(), slots);
            phases.add(new GameplanPhase(templatePhase.id(), definition, transitions));
        }
        String planId = site.map(s -> template.id() + "-" + s.value()).orElse(template.id());
        return new GameplanPlan(planId, revision, mapId, template.side(), planId, phases, template.startPhaseId());
    }

    private static void checkEligible(GameplanTemplate template, MapAnalysis analysis, Optional<ZoneId> site) {
        Optional<String> siteValue = site.map(ZoneId::value);
        boolean eligible = analysis.eligibility().stream()
                .filter(e -> e.templateId().equals(template.id()) && e.site().equals(siteValue))
                .findFirst()
                .map(io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibility::eligible)
                .orElse(false);
        if (!eligible) {
            throw new IllegalStateException("Template " + template.id() + (site.isPresent() ? "/" + site.get() : "")
                    + " is not eligible on this map - check MapAnalysis.eligibility() before instantiating");
        }
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplateInstantiatorTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiator.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiatorTest.java
git commit -m "Add TemplateInstantiator: reference resolution and standalone instantiation"
```

### Task 16: `BombPlantedInZone` predicate and `RestrictedRoundView.plantedSite`

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/RestrictedRoundView.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/CallPredicate.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/BombPlantedInZone.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticsJson.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java` (`buildView`)
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/BombPlantedInZoneTest.java`

**Interfaces:**
- Consumes: `core.Planted.site()` (existing — `Planted` already carries the bomb site's `ZoneId`), `RestrictedRoundView` (existing).
- Produces: `RestrictedRoundView.plantedSite() -> Optional<ZoneId>` (new record component, additive via a backward-compatible overload constructor); `BombPlantedInZone(ZoneId zone) implements CallPredicate`.

CT's retake-A/B templates (Task 18) need "fire only once the bomb is planted *at this specific site*" — `BombStateIs(PLANTED)` (existing) only knows the bomb is planted *somewhere*, not where; `core.Planted` already carries the site, `RestrictedRoundView` just never threaded it through. `ai/GameplanPhaseExecutor` is a protected-area file; this change is inside the gate 2 IGL work already given explicit go-ahead for in this conversation — do not extend that go-ahead to any other change in `ai/`.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BombPlantedInZoneTest {

    private static RestrictedRoundView viewWithPlantedSite(Optional<ZoneId> plantedSite) {
        return new RestrictedRoundView(Side.CT, 100, 50.0, BombStateSummary.PLANTED,
                List.of(), List.of(), List.of(), List.of(), 100, plantedSite);
    }

    @Test
    void trueWhenPlantedInTheCheckedZone() {
        var predicate = new BombPlantedInZone(new ZoneId("A_SITE"));
        var view = viewWithPlantedSite(Optional.of(new ZoneId("A_SITE")));
        assertEquals(TriState.TRUE, predicate.evaluate(view, null));
    }

    @Test
    void falseWhenPlantedElsewhere() {
        var predicate = new BombPlantedInZone(new ZoneId("A_SITE"));
        var view = viewWithPlantedSite(Optional.of(new ZoneId("B_SITE")));
        assertEquals(TriState.FALSE, predicate.evaluate(view, null));
    }

    @Test
    void falseWhenNotPlantedAtAll() {
        var predicate = new BombPlantedInZone(new ZoneId("A_SITE"));
        var view = viewWithPlantedSite(Optional.empty());
        assertEquals(TriState.FALSE, predicate.evaluate(view, null));
    }

    @Test
    void restrictedRoundViewDefaultsPlantedSiteToEmptyForBackwardCompatibility() {
        var view = new RestrictedRoundView(Side.T, 0, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());
        assertEquals(Optional.empty(), view.plantedSite());
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.BombPlantedInZoneTest"`
Expected: compile failure.

- [ ] **Step 3: Extend `RestrictedRoundView`**

Add `Optional<ZoneId> plantedSite` as the record's last component, adjust the compact constructor to `Objects.requireNonNull` and validate it, and add a new all-but-`plantedSite` overload that defaults it to `Optional.empty()` so every existing caller (predicates' own tests, `TacticsJson`, `GameplanPhaseExecutor`) keeps compiling unchanged until Step 5 updates the one production builder:

```java
public record RestrictedRoundView(Side side, int roundTick, double observerGameSense,
        BombStateSummary bombState, List<TeammateStatus> teammateStatuses, List<EnemyBelief> enemyBeliefs,
        List<UtilityReadiness> utilityReadiness,
        List<io.github.unofficialret3.cssim.engine.perception.EnemyUtilityBelief> enemyUtility, int globalTick,
        Optional<ZoneId> plantedSite) {

    public RestrictedRoundView(Side side, int roundTick, double observerGameSense,
            BombStateSummary bombState, List<TeammateStatus> teammateStatuses,
            List<EnemyBelief> enemyBeliefs, List<UtilityReadiness> utilityReadiness,
            List<io.github.unofficialret3.cssim.engine.perception.EnemyUtilityBelief> enemyUtility, int globalTick) {
        this(side, roundTick, observerGameSense, bombState, teammateStatuses, enemyBeliefs,
                utilityReadiness, enemyUtility, globalTick, Optional.empty());
    }
    // existing shorter overloads unchanged, still delegating up the chain to this one
    // with plantedSite defaulted - do not touch their own bodies beyond adding the
    // extra Optional.empty() argument at whichever existing this(...) call they make.

    public RestrictedRoundView {
        utilityReadiness = List.copyOf(utilityReadiness);
        enemyUtility = List.copyOf(enemyUtility);
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(bombState, "bombState");
        teammateStatuses = List.copyOf(Objects.requireNonNull(teammateStatuses, "teammateStatuses"));
        enemyBeliefs = List.copyOf(Objects.requireNonNull(enemyBeliefs, "enemyBeliefs"));
        Objects.requireNonNull(plantedSite, "plantedSite");
        if (roundTick < 0 || globalTick < roundTick) {
            throw new IllegalArgumentException("roundTick must be nonnegative, was " + roundTick);
        }
        if (!Double.isFinite(observerGameSense) || observerGameSense < 0 || observerGameSense > 100) {
            throw new IllegalArgumentException("observerGameSense must be in [0, 100], was " + observerGameSense);
        }
    }
}
```

Read the file first to apply this precisely — the exact existing overload chain was captured during brainstorming but re-verify field order/existing overload bodies before editing, since this is an additive change to a widely-constructed record and must not silently reorder existing positional arguments at any call site.

- [ ] **Step 4: Implement `BombPlantedInZone` and add it to `CallPredicate`'s `permits`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * True when the bomb is planted specifically in {@code zone} (roadmap gate 2, §5)
 * — {@link BombStateIs} alone only knows {@code PLANTED} happened somewhere;
 * {@code core.Planted} already carries the site, this predicate is what exposes it
 * to tactic content, for CT retake's "fire only once planted at this specific site."
 *
 * @param zone the site to check
 */
public record BombPlantedInZone(ZoneId zone) implements CallPredicate {

    /** @throws NullPointerException if {@code zone} is null */
    public BombPlantedInZone {
        Objects.requireNonNull(zone, "zone");
    }

    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return view.plantedSite().map(zone::equals).orElse(false) ? TriState.TRUE : TriState.FALSE;
    }
}
```

In `CallPredicate.java`, add `BombPlantedInZone` to the `permits` clause. This is a compile-time-enforced exhaustive sealed interface: adding it here makes every existing `switch (predicate)` over `CallPredicate` (in particular `TacticsJson`'s `predicate(CallPredicate)` encoder) fail to compile until it handles the new case — that failure is the correctness guarantee, not a bug to work around.

- [ ] **Step 5: Fix the resulting compile error in `TacticsJson`**

Add to `TacticsJson`'s `predicate(CallPredicate p)` switch:

```java
case BombPlantedInZone x -> obj("type","bombPlantedInZone","zone",x.zone().value());
```

and to `predicate(Map<?,?> p, int depth)`'s switch:

```java
case "bombPlantedInZone" -> { fields(p,"type","zone"); yield new BombPlantedInZone(new ZoneId(string(p,"zone"))); }
```

- [ ] **Step 6: Wire `plantedSite` into `GameplanPhaseExecutor.buildView`**

Find `buildView`'s `bombState` computation (`BombStateSummary bombState = summarize(round.bomb().state());`) and add, right after it:

```java
Optional<ZoneId> plantedSite = round.bomb().state() instanceof io.github.unofficialret3.cssim.engine.core.Planted planted
        ? Optional.of(planted.site()) : Optional.empty();
```

then pass `plantedSite` as the new final argument to the `RestrictedRoundView` constructor call at the end of `buildView`. Confirm `round.bomb()`'s exact accessor name against `RoundState.java` while implementing this step (it was seen as `round.bomb().state()` during brainstorming's `summarize(round.bomb().state())` read) rather than assuming.

- [ ] **Step 7: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.BombPlantedInZoneTest"`
Expected: PASS.

- [ ] **Step 8: Run the full existing `ai`/`tactics` test suites to confirm no regression from the `RestrictedRoundView`/`CallPredicate` changes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.ai.*" --tests "io.github.unofficialret3.cssim.engine.tactics.*"`
Expected: PASS, full existing count plus new tests — this is the widest-blast-radius change so far in this plan (`RestrictedRoundView` is constructed by many existing predicate tests), so a full green run here matters more than usual.

- [ ] **Step 9: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/RestrictedRoundView.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/CallPredicate.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/BombPlantedInZone.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticsJson.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/BombPlantedInZoneTest.java
git commit -m "Add BombPlantedInZone predicate and RestrictedRoundView.plantedSite for CT retake"
```

### Task 17: `TemplateInstantiator` — merged Default plan

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiator.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiatorDefaultTest.java`

**Interfaces:**
- Consumes: `GameplanTemplate` ×3 (default, push, split), `MapAnalysis`.
- Produces: `TemplateInstantiator.instantiateDefault(GameplanTemplate defaultTemplate, GameplanTemplate pushTemplate, GameplanTemplate splitTemplate, MapAnalysis analysis, MapId mapId, String revision) -> GameplanPlan`.

Default's `gather` phase's `CALLER_ISSUED` transitions reference push/split's merged-in phases by a **fixed naming convention**: instantiating template `X` for site `S` inside a merge names each of `X`'s phases `X.id() + "-" + siteLetter(S) + "-" + phase.id()` (e.g. `t-push`'s `execute` phase for `A_SITE` becomes `t-push-a-execute`). `t-default.json` (Task 18) must target exactly these strings. A site/tactic combination that isn't eligible on a given map is simply **not merged in**, and any of Default's own transitions that targeted it are **dropped**, not left dangling — the same "eligibility is a hard gate, reasons recorded, never faked" rule the analyzer already applies, now applied at instantiation time too.

- [ ] **Step 1: Write the failing tests**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TemplateInstantiatorDefaultTest {

    private static GameplanTemplate defaultTemplate() {
        return new GameplanTemplate("t-default", Side.T, false, Set.of(TacticArchetype.DEFAULT),
                List.of(new TemplatePhase("gather",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Spawn(Side.T), Optional.empty())),
                        List.of(
                                new TemplateTransition("t-push-a-execute", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1))),
                                new TemplateTransition("t-push-b-execute", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1)))))),
                "gather");
    }

    private static GameplanTemplate pushTemplate() {
        return new GameplanTemplate("t-push", Side.T, true, Set.of(TacticArchetype.RUSH),
                List.of(new TemplatePhase("execute",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "execute");
    }

    private static GameplanTemplate splitTemplate() {
        return new GameplanTemplate("t-split", Side.T, true, Set.of(TacticArchetype.SPLIT),
                List.of(new TemplatePhase("stage",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Staging(0), Optional.empty())),
                        List.of(new TemplateTransition("execute", TransitionKind.PRE_AGREED,
                                new TemplatePredicate.Literal(new ElapsedRoundTicksAtLeast(1))))),
                        new TemplatePhase("execute",
                                List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "stage");
    }

    private static MapAnalysis analysisWhereOnlyASiteHasTwoTEntries() {
        var tEntryA0 = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_0"),
                List.of(new GridPosition(0, 0)), new GridPosition(0, 0));
        var tEntryA1 = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_1"),
                List.of(new GridPosition(1, 0)), new GridPosition(1, 0));
        var tEntryB0 = new SiteEntry(new ZoneId("B_SITE"), Side.T, new ZoneId("__derived:B_SITE_T_0"),
                List.of(new GridPosition(2, 0)), new GridPosition(2, 0));
        var field = new TravelTimeField(3, 1, new double[][]{{0.0, 1.0, 2.0}});
        return new MapAnalysis(new MapId("default-test"), MapAnalyzer.ANALYZER_VERSION, field, field,
                List.of(tEntryA0, tEntryA1, tEntryB0), List.of(), Optional.empty(), List.of(), List.of(),
                List.of(
                        new TemplateEligibility("t-push", Optional.of("A_SITE"), true, "2 T entries"),
                        new TemplateEligibility("t-push", Optional.of("B_SITE"), true, "1 T entry"),
                        new TemplateEligibility("t-split", Optional.of("A_SITE"), true, "2 T entries"),
                        new TemplateEligibility("t-split", Optional.of("B_SITE"), false, "only 1 T entry"),
                        new TemplateEligibility("t-default", Optional.empty(), true, "at least one T entry")));
    }

    @Test
    void mergesEveryEligibleFollowUpAndPrefixesItsPhaseIds() {
        var analysis = analysisWhereOnlyASiteHasTwoTEntries();
        GameplanPlan plan = TemplateInstantiator.instantiateDefault(defaultTemplate(), pushTemplate(), splitTemplate(),
                analysis, new MapId("default-test"), "gate2-v1");

        List<String> phaseIds = plan.phases().stream().map(GameplanPhase::id).toList();
        assertTrue(phaseIds.contains("gather"));
        assertTrue(phaseIds.contains("t-push-a-execute"));
        assertTrue(phaseIds.contains("t-push-b-execute"));
        assertTrue(phaseIds.contains("t-split-a-stage"));
        assertTrue(phaseIds.contains("t-split-a-execute"));
        // t-split is ineligible on B_SITE - never merged in.
        assertFalse(phaseIds.contains("t-split-b-stage"));
    }

    @Test
    void dropsGathersDanglingTransitionsForIneligibleFollowUps() {
        // Rebuild a default template that ALSO references t-split-b-stage, which
        // this map's analysis marks ineligible - it must be dropped, not left
        // dangling (which GameplanPlan's own constructor would otherwise reject).
        var defaultWithSplitB = new GameplanTemplate("t-default", Side.T, false, Set.of(TacticArchetype.DEFAULT),
                List.of(new TemplatePhase("gather",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Spawn(Side.T), Optional.empty())),
                        List.of(
                                new TemplateTransition("t-push-a-execute", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1))),
                                new TemplateTransition("t-split-b-stage", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1)))))),
                "gather");
        var analysis = analysisWhereOnlyASiteHasTwoTEntries();

        GameplanPlan plan = TemplateInstantiator.instantiateDefault(defaultWithSplitB, pushTemplate(), splitTemplate(),
                analysis, new MapId("default-test"), "gate2-v1");

        var gather = plan.phases().stream().filter(p -> p.id().equals("gather")).findFirst().orElseThrow();
        assertEquals(1, gather.transitions().size());
        assertEquals("t-push-a-execute", gather.transitions().get(0).targetPhaseId());
        // GameplanPlan's own constructor already proves there's no dangling reference,
        // since it would have thrown IllegalArgumentException otherwise.
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplateInstantiatorDefaultTest"`
Expected: compile failure.

- [ ] **Step 3: Refactor `instantiateStandalone` to share a phase-building helper, then add `instantiateDefault`**

In `TemplateInstantiator.java`, extract the phase-building loop already written in Task 15 into a private helper taking a phase-id prefix, and have `instantiateStandalone` call it with an empty prefix:

```java
private static List<GameplanPhase> instantiatePhases(GameplanTemplate template, MapAnalysis analysis,
        Optional<ZoneId> site, String phaseIdPrefix, String revision, MapId mapId) {
    List<GameplanPhase> phases = new ArrayList<>();
    for (TemplatePhase templatePhase : template.phases()) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (TemplateSlotGroup group : templatePhase.slotGroups()) {
            ZoneId target = resolve(group.target(), template.side(), site, analysis);
            Optional<UtilityObjective> utility = group.utility()
                    .map(u -> new UtilityObjective(u.kind(), resolve(u.target(), template.side(), site, analysis)));
            for (int i = 0; i < group.size(); i++) {
                slots.add(new GameplanSlot("", target, utility));
            }
        }
        List<PhaseTransition> transitions = new ArrayList<>();
        for (TemplateTransition t : templatePhase.transitions()) {
            String prefixedTarget = phaseIdPrefix.isEmpty() ? t.targetPhaseId() : phaseIdPrefix + t.targetPhaseId();
            CallPredicate resolvedPredicate = resolvePredicate(t.predicate(), template.side(), site, analysis);
            transitions.add(new PhaseTransition(prefixedTarget, resolvedPredicate, t.kind()));
        }
        String phaseId = phaseIdPrefix + templatePhase.id();
        String definitionId = template.id() + "-" + templatePhase.id() + site.map(s -> "-" + s.value()).orElse("");
        GameplanDefinition definition = new GameplanDefinition(definitionId, revision, mapId, template.side(),
                definitionId, template.tags(), slots);
        phases.add(new GameplanPhase(phaseId, definition, transitions));
    }
    return phases;
}

/**
 * Resolves a {@link TemplatePredicate} into a concrete {@link CallPredicate} — the
 * predicate counterpart of {@link #resolve(TemplateZoneRef, Side, Optional,
 * MapAnalysis)}, needed for exactly the same reason: a predicate referencing "the
 * other site" isn't concrete until instantiated for a specific site.
 *
 * @param predicate    the template predicate to resolve
 * @param templateSide the referencing template's own side
 * @param site         the site being instantiated for, if any
 * @param analysis     the analysis to resolve zone references against
 * @return the resolved, concrete predicate
 * @throws NullPointerException  if {@code predicate} or {@code analysis} is null
 * @throws IllegalStateException if a contained {@link TemplateZoneRef} fails to
 *                                resolve (see {@link #resolve})
 */
static CallPredicate resolvePredicate(TemplatePredicate predicate, Side templateSide, Optional<ZoneId> site,
        MapAnalysis analysis) {
    Objects.requireNonNull(predicate, "predicate");
    Objects.requireNonNull(analysis, "analysis");
    return switch (predicate) {
        case TemplatePredicate.Literal l -> l.predicate();
        case TemplatePredicate.EnemyConfidenceAtLeast e ->
                new EnemyConfidenceInZoneAtLeast(resolve(e.zone(), templateSide, site, analysis), e.threshold());
        case TemplatePredicate.ResistanceAtMost r -> new EstimatedResistanceAtMost(
                resolve(r.zone(), templateSide, site, analysis),
                r.alternatives().stream().map(z -> resolve(z, templateSide, site, analysis)).toList(), r.level());
        case TemplatePredicate.BombPlantedAt b -> new BombPlantedInZone(resolve(b.zone(), templateSide, site, analysis));
        case TemplatePredicate.AllOf a -> new AllOf(a.children().stream()
                .map(c -> resolvePredicate(c, templateSide, site, analysis)).toList());
        case TemplatePredicate.AnyOf a -> new AnyOf(a.children().stream()
                .map(c -> resolvePredicate(c, templateSide, site, analysis)).toList());
    };
}
```

Update `instantiateStandalone`'s body to call `instantiatePhases(template, analysis, site, "", revision, mapId)` in place of its own inline loop, keeping the rest (the `perSite`/eligibility checks and the final `new GameplanPlan(...)` call) unchanged. Rename the existing `checkEligible` to delegate to a new boolean `isEligible`:

```java
private static boolean isEligible(GameplanTemplate template, MapAnalysis analysis, Optional<ZoneId> site) {
    Optional<String> siteValue = site.map(ZoneId::value);
    return analysis.eligibility().stream()
            .filter(e -> e.templateId().equals(template.id()) && e.site().equals(siteValue))
            .findFirst()
            .map(io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibility::eligible)
            .orElse(false);
}

private static void checkEligible(GameplanTemplate template, MapAnalysis analysis, Optional<ZoneId> site) {
    if (!isEligible(template, analysis, site)) {
        throw new IllegalStateException("Template " + template.id() + (site.isPresent() ? "/" + site.get() : "")
                + " is not eligible on this map - check MapAnalysis.eligibility() before instantiating");
    }
}
```

Then add:

```java
/**
 * Instantiates T's Default plan: its own {@code gather} phase merged with every
 * eligible push/split follow-up's phases, linked by {@code CALLER_ISSUED}
 * transitions the new {@code MidRoundCaller} (Phase 4) will score among (roadmap
 * gate 2, §3/§9's refinement note — see this plan's Phase 3 introduction).
 *
 * @param defaultTemplate the {@code t-default} template (must not be {@code perSite})
 * @param pushTemplate    the {@code t-push} template (must be {@code perSite})
 * @param splitTemplate   the {@code t-split} template (must be {@code perSite})
 * @param analysis        the map's analysis
 * @param mapId           the plan's map id
 * @param revision        the plan's content revision
 * @return the merged plan; a push/split instance ineligible on this map (per
 *         {@code analysis.eligibility()}) is neither instantiated nor left as a
 *         dangling transition target in {@code gather}
 * @throws NullPointerException     if any argument is null
 * @throws IllegalArgumentException if {@code defaultTemplate.perSite()} is true
 * @throws IllegalStateException    if {@code t-default} itself is ineligible on
 *                                   this map
 */
public static GameplanPlan instantiateDefault(GameplanTemplate defaultTemplate, GameplanTemplate pushTemplate,
        GameplanTemplate splitTemplate, MapAnalysis analysis, MapId mapId, String revision) {
    Objects.requireNonNull(defaultTemplate, "defaultTemplate");
    Objects.requireNonNull(pushTemplate, "pushTemplate");
    Objects.requireNonNull(splitTemplate, "splitTemplate");
    Objects.requireNonNull(analysis, "analysis");
    Objects.requireNonNull(mapId, "mapId");
    Objects.requireNonNull(revision, "revision");
    if (defaultTemplate.perSite()) {
        throw new IllegalArgumentException("defaultTemplate must not be perSite");
    }
    checkEligible(defaultTemplate, analysis, Optional.empty());

    List<GameplanPhase> mergedPhases = new ArrayList<>();
    java.util.Set<String> mergedPhaseIds = new java.util.LinkedHashSet<>();
    for (ZoneId site : List.of(SiteCommitmentTracker.A_SITE, SiteCommitmentTracker.B_SITE)) {
        String letter = site.equals(SiteCommitmentTracker.A_SITE) ? "a" : "b";
        for (GameplanTemplate followUp : List.of(pushTemplate, splitTemplate)) {
            if (isEligible(followUp, analysis, site)) {
                var phases = instantiatePhases(followUp, analysis, Optional.of(site),
                        followUp.id() + "-" + letter + "-", revision, mapId);
                mergedPhases.addAll(phases);
                phases.forEach(p -> mergedPhaseIds.add(p.id()));
            }
        }
    }

    List<GameplanPhase> gatherPhases = instantiatePhases(defaultTemplate, analysis, Optional.empty(), "", revision, mapId);
    java.util.Set<String> gatherPhaseIds = gatherPhases.stream().map(GameplanPhase::id)
            .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    List<GameplanPhase> filteredGatherPhases = gatherPhases.stream()
            .map(phase -> new GameplanPhase(phase.id(), phase.definition(),
                    phase.transitions().stream()
                            .filter(t -> mergedPhaseIds.contains(t.targetPhaseId())
                                    || gatherPhaseIds.contains(t.targetPhaseId()))
                            .toList()))
            .toList();

    List<GameplanPhase> allPhases = new ArrayList<>(filteredGatherPhases);
    allPhases.addAll(mergedPhases);
    return new GameplanPlan(defaultTemplate.id(), revision, mapId, defaultTemplate.side(), defaultTemplate.id(),
            allPhases, defaultTemplate.startPhaseId());
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplateInstantiatorDefaultTest"`
Expected: PASS.

- [ ] **Step 5: Re-run Task 15's `TemplateInstantiatorTest` to confirm the refactor didn't change standalone behavior**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplateInstantiatorTest"`
Expected: PASS, unchanged.

- [ ] **Step 6: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiator.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiatorDefaultTest.java
git commit -m "Add TemplateInstantiator.instantiateDefault: merge push/split into one Default plan"
```

### Task 18: The seven template JSON files

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateZoneRef.java` (three more ref kinds, discovered while authoring real content)
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiator.java` (`buildDerivedZoneMap`, `resolve`)
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateJson.java` (`zoneRef` decoder's three new cases)
- Create: `data/tactics/templates/t-push.json`
- Create: `data/tactics/templates/t-split.json`
- Create: `data/tactics/templates/t-default.json`
- Create: `data/tactics/templates/ct-heavy.json`
- Create: `data/tactics/templates/ct-heavy-mid.json`
- Create: `data/tactics/templates/ct-explore.json`
- Create: `data/tactics/templates/ct-retake.json`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/BundledTemplatesLoadTest.java`

**Interfaces:**
- Consumes: `TemplateJson.load` (Task 14).
- Produces: the seven files Phase 6's pool loader reads by id.

Authoring the real content surfaced three more zone-ref needs no earlier task anticipated, each solving a concrete, real gap (not speculative future-proofing):
- **`ControlPointOrRotationMidpoint`** — the user's own requirement ("one towards mid/rotation... there isn't always a place called mid") for `ct-heavy`'s third slot; falls back from the control point, to the rotation path's midpoint, to `CT_SPAWN`, so it always resolves on every map `ct-heavy` is eligible on (control point presence is *not* part of `ct-heavy`'s eligibility rule).
- **`LiteralZone(String)`** — `ct-heavy-mid` is not `perSite`, so it has no `site` parameter to build `Site`/`OtherSite` from, yet it must anchor one player on each real site by name.
- **`OpposingEntry(int)`** — `ct-explore` (a CT template) sends players into "T territory," i.e. a **T-side** contact point toward the site, which `Entry`/`Staging` can't express since they always resolve against the referencing template's own side.

- [ ] **Step 1: Extend `TemplateZoneRef`**

Add to the `permits` clause and the interface body:

```java
/** The control point if the map has one; otherwise the CT rotation path's
 *  midpoint cell if a rotation path exists; otherwise {@code CT_SPAWN}. Used
 *  where geometry the referencing template's own eligibility doesn't guarantee
 *  (e.g. a control point) needs a well-defined fallback instead of failing. */
record ControlPointOrRotationMidpoint() implements TemplateZoneRef {
}

/** A literal, already-concrete zone id (e.g. {@code "A_SITE"}) — the escape hatch
 *  for a non-{@code perSite} template that still needs to name a specific site
 *  directly, since it has no {@code site} parameter to build {@link Site}/{@link
 *  OtherSite} from.
 *
 *  @param zoneId the literal zone id
 */
record LiteralZone(String zoneId) implements TemplateZoneRef {
    /** @throws IllegalArgumentException if {@code zoneId} is blank */
    LiteralZone {
        if (zoneId == null || zoneId.isBlank()) throw new IllegalArgumentException("zoneId must not be blank");
    }
}

/** The {@code index}-th entry into this template's own site, on the *opposite*
 *  side from the referencing template's own side — e.g. a CT template's group
 *  moving into a T-side contact point ("explore into T territory").
 *
 *  @param index the entry's position in {@code MapAnalysis.entriesFor(otherSide, site)}
 */
record OpposingEntry(int index) implements TemplateZoneRef {
    /** @throws IllegalArgumentException if {@code index} is negative */
    OpposingEntry {
        if (index < 0) throw new IllegalArgumentException("index must be nonnegative, was " + index);
    }
}
```

- [ ] **Step 2: Extend `TemplateInstantiator.buildDerivedZoneMap` and `resolve`**

In `buildDerivedZoneMap`, after registering every entry, also register the rotation midpoint if a rotation path exists:

```java
if (!analysis.ctRotationPathCells().isEmpty()) {
    GridPosition midpoint = analysis.ctRotationPathCells().get(analysis.ctRotationPathCells().size() / 2);
    result.put(new ZoneId("__derived:ROTATION_MIDPOINT"), List.of(midpoint));
}
```

In `resolve`'s switch, add:

```java
case TemplateZoneRef.ControlPointOrRotationMidpoint ignored -> analysis.controlPoint()
        .orElseGet(() -> analysis.ctRotationPathCells().isEmpty()
                ? new ZoneId("CT_SPAWN")
                : new ZoneId("__derived:ROTATION_MIDPOINT"));
case TemplateZoneRef.LiteralZone z -> new ZoneId(z.zoneId());
case TemplateZoneRef.OpposingEntry e -> entryAt(analysis, opposite(templateSide), requireSite(site), e.index()).derivedZoneId();
```

and add the small `opposite` helper:

```java
private static Side opposite(Side side) {
    return side == Side.T ? Side.CT : Side.T;
}
```

Add matching cases to `TemplateJson.zoneRef`'s decoder switch (Task 14): `"controlPointOrRotationMidpoint"` → no extra fields; `"literalZone"` → `{"kind","zoneId"}`; `"opposingEntry"` → `{"kind","index"}`.

- [ ] **Step 3: Write the failing bundled-templates test**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BundledTemplatesLoadTest {

    private static final Path TEMPLATES_DIR =
            Path.of(System.getProperty("cssim.dataDir", "../data"), "tactics", "templates");

    @ParameterizedTest
    @ValueSource(strings = {"t-push", "t-split", "t-default", "ct-heavy", "ct-heavy-mid", "ct-explore", "ct-retake"})
    void everyBundledTemplateLoads(String id) {
        GameplanTemplate template = TemplateJson.load(TEMPLATES_DIR.resolve(id + ".json"));
        assertEquals(id, template.id());
    }

    @Test
    void perSiteFlagsMatchTheTacticSetDecision() {
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("t-push.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("t-split.json")).perSite());
        assertFalse(TemplateJson.load(TEMPLATES_DIR.resolve("t-default.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("ct-heavy.json")).perSite());
        assertFalse(TemplateJson.load(TEMPLATES_DIR.resolve("ct-heavy-mid.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("ct-explore.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("ct-retake.json")).perSite());
    }
}
```

- [ ] **Step 4: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.BundledTemplatesLoadTest"`
Expected: FAIL (files don't exist yet — `TemplateJson.load` throws `UncheckedIOException`).

- [ ] **Step 5: Write `t-push.json`**

```json
{
  "schemaVersion": 1,
  "id": "t-push",
  "side": "T",
  "perSite": true,
  "tags": ["RUSH", "FAST_TEMPO"],
  "startPhaseId": "execute",
  "phases": [
    {
      "id": "execute",
      "slotGroups": [
        {
          "size": 5,
          "target": { "kind": "site" },
          "utility": { "kind": "FLASH", "target": { "kind": "entry", "index": 0 } }
        }
      ],
      "transitions": []
    }
  ]
}
```

No readiness wait — flash is thrown on the way (`PreferActionRule`'s existing mechanism, unaffected by this template), matching "push through enemy util, no waiting."

- [ ] **Step 6: Write `t-split.json`**

```json
{
  "schemaVersion": 1,
  "id": "t-split",
  "side": "T",
  "perSite": true,
  "tags": ["SPLIT", "EXECUTE"],
  "startPhaseId": "stage",
  "phases": [
    {
      "id": "stage",
      "slotGroups": [
        { "size": 3, "target": { "kind": "staging", "entryIndex": 0 } },
        {
          "size": 2, "target": { "kind": "staging", "entryIndex": 1 },
          "utility": { "kind": "SMOKE", "target": { "kind": "ctApproach" } }
        }
      ],
      "transitions": [
        { "target": "execute", "kind": "PRE_AGREED",
          "predicate": { "type": "all", "children": [
            { "type": "teammate", "slot": 0 }, { "type": "teammate", "slot": 3 } ] } },
        { "target": "execute", "kind": "PRE_AGREED",
          "predicate": { "type": "elapsed", "ticks": 150 } }
      ]
    },
    {
      "id": "execute",
      "slotGroups": [
        {
          "size": 3, "target": { "kind": "site" },
          "utility": { "kind": "FLASH", "target": { "kind": "entry", "index": 0 } }
        },
        { "size": 2, "target": { "kind": "site" } }
      ],
      "transitions": []
    }
  ]
}
```

`{"type":"teammate","slot":N}` decodes to `TeammateReady(N)` through `TacticsJson`'s existing switch (reused verbatim via `TemplatePredicate.Literal`'s fallback case); slots 0 and 3 are each group's first member — a representative-readiness check, not literal wait-for-all-five, matching the design doc's "wait for both groups" at a workable granularity. The elapsed fallback is the unconditional deadline `IGL-prework.md` §7.4 requires for every readiness wait. Commit happens **into the site** for both groups (`{"kind":"site"}`) — the entry choice only shaped which route each group staged behind; routing itself is implicit via the staging→site path, not a separate "go through this corridor" instruction.

- [ ] **Step 7: Write `t-default.json`**

```json
{
  "schemaVersion": 1,
  "id": "t-default",
  "side": "T",
  "perSite": false,
  "tags": ["DEFAULT", "SLOW_TEMPO"],
  "startPhaseId": "gather",
  "phases": [
    {
      "id": "gather",
      "slotGroups": [ { "size": 5, "target": { "kind": "spawn", "side": "T" } } ],
      "transitions": [
        { "target": "t-push-a-execute", "kind": "CALLER_ISSUED",
          "predicate": { "type": "survivors", "comparison": "AT_LEAST", "threshold": 3 } },
        { "target": "t-push-b-execute", "kind": "CALLER_ISSUED",
          "predicate": { "type": "survivors", "comparison": "AT_LEAST", "threshold": 3 } },
        { "target": "t-split-a-stage", "kind": "CALLER_ISSUED",
          "predicate": { "type": "survivors", "comparison": "AT_LEAST", "threshold": 3 } },
        { "target": "t-split-b-stage", "kind": "CALLER_ISSUED",
          "predicate": { "type": "survivors", "comparison": "AT_LEAST", "threshold": 3 } }
      ]
    }
  ]
}
```

The target phase ids are written out in full against `TemplateInstantiator.instantiateDefault`'s fixed naming convention (`{templateId}-{siteLetter}-{phaseId}`, Task 17): `t-push-a-execute` is `t-push`'s `execute` phase instantiated for `A_SITE`; `t-split-b-stage` is `t-split`'s `stage` phase for `B_SITE`. All four transitions share the same basic viability gate (`OwnSurvivorCount >= 3`) — the actual **choice** among the eligible, viable options is `MidRoundCaller`'s job (Phase 4), not this predicate's. **Known v1 simplification, disclosed, not hidden:** `gather`'s own slot content is a plain `T_SPAWN` hold rather than map-control positions, because `ControlPoint`/entry references aren't guaranteed resolvable on every map `t-default` is eligible on (its own eligibility only requires *a* T entry, not a control point) — richer gather positioning is deferred to gate 4 polish.

- [ ] **Step 8: Write `ct-heavy.json`**

```json
{
  "schemaVersion": 1,
  "id": "ct-heavy",
  "side": "CT",
  "perSite": true,
  "tags": ["SLOW_TEMPO"],
  "startPhaseId": "hold",
  "phases": [
    {
      "id": "hold",
      "slotGroups": [
        { "size": 3, "target": { "kind": "site" } },
        { "size": 1, "target": { "kind": "controlPointOrRotationMidpoint" } },
        { "size": 1, "target": { "kind": "otherSite" } }
      ],
      "transitions": [
        { "target": "rotate", "kind": "CALLER_ISSUED",
          "predicate": { "type": "enemyConfidence", "zone": { "kind": "otherSite" }, "threshold": 0.5 } }
      ]
    },
    { "id": "rotate", "slotGroups": [ { "size": 5, "target": { "kind": "otherSite" } } ], "transitions": [] }
  ]
}
```

Directly implements "3 at one site, one towards mid/rotation, one on the other site" plus its rotate-on-evidence follow-up — the `enemyConfidence` predicate is `TemplateJson`'s new zone-ref-bearing case (Step 2), resolving `otherSite` to the real site only at instantiation.

- [ ] **Step 9: Write `ct-heavy-mid.json`**

```json
{
  "schemaVersion": 1,
  "id": "ct-heavy-mid",
  "side": "CT",
  "perSite": false,
  "tags": ["MID_CONTROL", "SLOW_TEMPO"],
  "startPhaseId": "hold",
  "phases": [
    {
      "id": "hold",
      "slotGroups": [
        { "size": 3, "target": { "kind": "controlPoint" } },
        { "size": 1, "target": { "kind": "literalZone", "zoneId": "A_SITE" } },
        { "size": 1, "target": { "kind": "literalZone", "zoneId": "B_SITE" } }
      ],
      "transitions": [
        { "target": "rotate-a", "kind": "CALLER_ISSUED",
          "predicate": { "type": "enemyConfidence", "zone": { "kind": "literalZone", "zoneId": "A_SITE" }, "threshold": 0.5 } },
        { "target": "rotate-b", "kind": "CALLER_ISSUED",
          "predicate": { "type": "enemyConfidence", "zone": { "kind": "literalZone", "zoneId": "B_SITE" }, "threshold": 0.5 } }
      ]
    },
    { "id": "rotate-a", "slotGroups": [ { "size": 5, "target": { "kind": "literalZone", "zoneId": "A_SITE" } } ], "transitions": [] },
    { "id": "rotate-b", "slotGroups": [ { "size": 5, "target": { "kind": "literalZone", "zoneId": "B_SITE" } } ], "transitions": [] }
  ]
}
```

Only ever generated on a map where `MapAnalysis.controlPoint()` is present (`TemplateEligibilityComputer`'s `ct-heavy-mid` rule) — `{"kind":"controlPoint"}` here is always safe.

- [ ] **Step 10: Write `ct-explore.json`**

```json
{
  "schemaVersion": 1,
  "id": "ct-explore",
  "side": "CT",
  "perSite": true,
  "tags": ["CONTACT_PLAY"],
  "startPhaseId": "explore",
  "phases": [
    {
      "id": "explore",
      "slotGroups": [
        { "size": 3, "target": { "kind": "opposingEntry", "index": 0 } },
        { "size": 2, "target": { "kind": "otherSite" } }
      ],
      "transitions": [
        { "target": "fallback", "kind": "PRE_AGREED", "predicate": { "type": "elapsed", "ticks": 300 } }
      ]
    },
    {
      "id": "fallback",
      "slotGroups": [ { "size": 3, "target": { "kind": "site" } }, { "size": 2, "target": { "kind": "otherSite" } } ],
      "transitions": []
    }
  ]
}
```

The 3-player group pushes to a real **T-side** contact point (`opposingEntry`, since this is a CT template) toward this site, gathering information; a scripted (`PRE_AGREED`, not an IGL judgment call) fallback brings them back to anchor the site after a fixed window. **Known v1 simplification:** the "with or without utility" variation from the brainstorm isn't two separate template variants yet — this one has no utility attached; a `ct-explore-utility` sibling is a reasonable gate 4 addition, not built here.

- [ ] **Step 11: Write `ct-retake.json`**

```json
{
  "schemaVersion": 1,
  "id": "ct-retake",
  "side": "CT",
  "perSite": true,
  "tags": ["RETAKE_ORIENTED"],
  "startPhaseId": "light-hold",
  "phases": [
    {
      "id": "light-hold",
      "slotGroups": [
        { "size": 3, "target": { "kind": "staging", "entryIndex": 0 } },
        { "size": 2, "target": { "kind": "staging", "entryIndex": 1 } }
      ],
      "transitions": [
        { "target": "retake-execute", "kind": "CALLER_ISSUED",
          "predicate": { "type": "bombPlantedAt", "zone": { "kind": "site" } } },
        { "target": "rotate-away", "kind": "CALLER_ISSUED",
          "predicate": { "type": "bombPlantedAt", "zone": { "kind": "otherSite" } } }
      ]
    },
    {
      "id": "retake-execute",
      "slotGroups": [
        {
          "size": 3, "target": { "kind": "site" },
          "utility": { "kind": "FLASH", "target": { "kind": "entry", "index": 0 } }
        },
        { "size": 2, "target": { "kind": "site" } }
      ],
      "transitions": []
    },
    { "id": "rotate-away", "slotGroups": [ { "size": 5, "target": { "kind": "otherSite" } } ], "transitions": [] }
  ]
}
```

Staged at two disjoint entries (only ever eligible where `MapAnalysis` found ≥2 — Task 8's `ct-retake` eligibility rule), converging into the site together once `BombPlantedInZone` (Task 16) confirms the plant is here; `rotate-away` is the honest, disclosed "we guessed wrong" case, gated by the same predicate checking the *other* site instead — reachability-in-time is not separately modeled in v1 and is exactly the kind of adverse-outcome case Phase 6's coverage batches (Task 30) report on honestly rather than hide.

- [ ] **Step 12: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.BundledTemplatesLoadTest"`
Expected: PASS.

- [ ] **Step 13: Run the full `engine.tactics` suite**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.*"`
Expected: PASS.

- [ ] **Step 14: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateZoneRef.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateInstantiator.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplateJson.java \
        data/tactics/templates/ \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/BundledTemplatesLoadTest.java
git commit -m "Author gate 2's seven map-agnostic tactic templates"
```

### Task 19: Instantiate and validate every template against Map1–Map7

**Files:**
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/Map1To7TemplateInstantiationTest.java`

**Interfaces:**
- Consumes: everything from Phase 1 (real `MapAnalysis` per map) and this phase (`TemplateInstantiator`, the seven bundled templates).
- Produces: no new production code — this task is gate 2's own exit evidence ("every generated plan passes the existing real-loader/phase-plan validation," per `THROUGH-J-COMPLETION.md` gate 2) applied to the real content, plus a printed per-map eligibility matrix for human review.

Every eligible (template, site) combination on every one of the seven real, frozen maps must instantiate into a `GameplanPlan` that (a) the `GameplanPlan`/`GameplanDefinition`/`GameplanSlot` constructors themselves already validate structurally, and (b) has every slot's zone actually walkable and reachable from that side's spawn on the **derived-zone-augmented** map — the same reachability property `GameplanLoader.zone()` enforces for hand-authored plans, just checked here directly since the instantiator's output was never routed through that loader.

- [ ] **Step 1: Write the test**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson;
import io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class Map1To7TemplateInstantiationTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));
    private static final List<String> PER_SITE_TEMPLATE_IDS =
            List.of("t-push", "t-split", "ct-heavy", "ct-explore", "ct-retake");
    private static final List<String> GLOBAL_TEMPLATE_IDS = List.of("ct-heavy-mid");

    @ParameterizedTest
    @ValueSource(strings = {"Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7"})
    void everyEligibleTemplateInstantiatesIntoAWalkableReachablePlan(String mapName) throws IOException {
        Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
        Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
        GridMap baseMap = GridMapLoader.load(Files.readString(mapFile));
        MapAnalysis analysis = MapAnalysisJson.loadStamped(analysisFile, mapFile);
        GridMap augmentedMap = baseMap.withDerivedZones(TemplateInstantiator.buildDerivedZoneMap(analysis));

        StringBuilder matrix = new StringBuilder(mapName).append(":\n");
        int instantiated = 0;

        for (TemplateEligibility e : analysis.eligibility()) {
            matrix.append("  ").append(e.templateId()).append(e.site().map(s -> "/" + s).orElse(""))
                    .append(": ").append(e.eligible() ? "eligible" : "ineligible (" + e.reason() + ")").append('\n');
            if (!e.eligible()) continue;
            String templateFile = e.templateId() + ".json";
            GameplanTemplate template = TemplateJson.load(DATA_DIR.resolve("tactics/templates/" + templateFile));
            Optional<ZoneId> site = e.site().map(ZoneId::new);

            GameplanPlan plan = TemplateInstantiator.instantiateStandalone(template, analysis, site,
                    baseMap.mapId(), "gate2-v1");
            assertPlanIsWalkableAndReachable(plan, augmentedMap, mapName + "/" + e.templateId() + e.site().orElse(""));
            instantiated++;
        }
        System.out.println(matrix);
        assertTrue(instantiated > 0, mapName + ": no eligible per-site/global template instantiated at all");
    }

    @Test
    void tDefaultMergesCleanlyOnEveryMap() throws IOException {
        for (String mapName : List.of("Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7")) {
            Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
            Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
            GridMap baseMap = GridMapLoader.load(Files.readString(mapFile));
            MapAnalysis analysis = MapAnalysisJson.loadStamped(analysisFile, mapFile);
            GridMap augmentedMap = baseMap.withDerivedZones(TemplateInstantiator.buildDerivedZoneMap(analysis));

            GameplanTemplate defaultTemplate = TemplateJson.load(DATA_DIR.resolve("tactics/templates/t-default.json"));
            GameplanTemplate pushTemplate = TemplateJson.load(DATA_DIR.resolve("tactics/templates/t-push.json"));
            GameplanTemplate splitTemplate = TemplateJson.load(DATA_DIR.resolve("tactics/templates/t-split.json"));

            GameplanPlan plan = TemplateInstantiator.instantiateDefault(defaultTemplate, pushTemplate, splitTemplate,
                    analysis, baseMap.mapId(), "gate2-v1");
            assertPlanIsWalkableAndReachable(plan, augmentedMap, mapName + "/t-default");
            assertTrue(plan.phases().stream().filter(p -> p.id().equals("gather")).findFirst().orElseThrow()
                    .transitions().size() > 0, mapName + ": Default has zero mid-round options - check t-push/t-split eligibility");
        }
    }

    private static void assertPlanIsWalkableAndReachable(GameplanPlan plan, GridMap map, String label) {
        ZoneId spawn = new ZoneId(plan.side() + "_SPAWN");
        List<GridPosition> spawnCells = map.walkableCellsInZone(spawn);
        for (GameplanPhase phase : plan.phases()) {
            for (GameplanSlot slot : phase.definition().slots()) {
                List<GridPosition> cells = map.walkableCellsInZone(slot.zoneObjective());
                assertFalse(cells.isEmpty(), label + ": phase " + phase.id() + " targets an empty zone " + slot.zoneObjective());
                boolean reachable = spawnCells.stream().anyMatch(spawnCell ->
                        cells.stream().anyMatch(target -> Pathfinder.findPath(map, spawnCell, target).isPresent()));
                assertTrue(reachable, label + ": phase " + phase.id() + "'s zone " + slot.zoneObjective()
                        + " is not reachable from " + spawn);
            }
        }
    }
}
```

- [ ] **Step 2: Run the test**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.Map1To7TemplateInstantiationTest"`
Expected: PASS for all seven maps. Read the printed eligibility matrix for each map — this is exactly gate 2's per-map eligibility report; sanity-check it against the editor's Analysis view from Phase 2 (same underlying `MapAnalysis`, so they must agree) and against Map1's known geometry (which gate 1 already human-reviewed).

- [ ] **Step 3: Commit**

```bash
git add engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/Map1To7TemplateInstantiationTest.java
git commit -m "Validate every template instantiates walkably/reachably on Map1-Map7"
```

**Phase 3 complete.** Every template is authored once, instantiates correctly on real content, and Default's mid-round options are real, per-map, per-site follow-ups gated by real eligibility. Nothing yet *decides* among Default's options — that's Phase 4.

---

## Phase 4 — `patience` trait and the scored mid-round caller

This is the protected-`ai/`-area work already given explicit go-ahead in conversation. Before writing code, re-read `ai/GameplanPhaseExecutor.java`'s current `advancePhaseGraph`/`issueCall`/`buildView` (captured during brainstorming and re-verified in Phase 3, Task 16) to confirm nothing else in the file changed since.

### Task 20: `IglProfile.patience`

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/IglProfile.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticsJson.java` (`encode`/`decode`)
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/IglProfileTest.java` (add cases; existing ones untouched)

**Interfaces:**
- Produces: `IglProfile.patience() -> double` (`[0,1]`, new 4th record component).

**A grep across the repo found 42 existing `new IglProfile(...)` call sites across 14 files** (10 in `IglProfileTest`, 10 in `TeamPlanEvaluatorTest`, 7 in `viewer`'s `LiveRoundTest`, and one each in several `batch`/`engine.core` tests and `IglAcceptance`/`IglLearningAcceptance`). Rather than touching all 42, this follows the exact pattern `RestrictedRoundView` already used twice (`globalTick`, then `plantedSite` in Phase 3's Task 16): the **new 4-arg constructor becomes canonical**, and the **existing 3-arg shape survives as a backward-compatible overload** defaulting `patience` to a neutral `0.5` — every one of the 42 sites keeps compiling unchanged.

- [ ] **Step 1: Write the failing tests**

```java
// added to the existing IglProfileTest.java, alongside its current cases
@Test
void patienceDefaultsToNeutralOnTheThreeArgConstructor() {
    IglProfile profile = new IglProfile(List.of(), 0.0, 0.0);
    assertEquals(0.5, profile.patience());
}

@Test
void fourArgConstructorSetsPatienceExplicitly() {
    IglProfile profile = new IglProfile(List.of(), 0.0, 0.0, 0.9);
    assertEquals(0.9, profile.patience());
}

@Test
void patienceOutOfRangeThrows() {
    assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0.0, 0.0, 1.5));
    assertThrows(IllegalArgumentException.class, () -> new IglProfile(List.of(), 0.0, 0.0, -0.1));
}

@Test
void neutralHasMidRangePatience() {
    assertEquals(0.5, IglProfile.NEUTRAL.patience());
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.IglProfileTest"`
Expected: compile failure (`patience()` doesn't exist; 4-arg constructor doesn't exist).

- [ ] **Step 3: Implement**

```java
public record IglProfile(List<TacticArchetype> tagPreferenceOrder, double riskTolerance, double adaptability,
        double patience) {

    public static final IglProfile NEUTRAL = new IglProfile(List.of(), 0.0, 0.0, 0.5);

    /**
     * Backward-compatible overload defaulting {@code patience} to neutral (0.5) —
     * every call site written before gate 2 keeps compiling unchanged.
     *
     * @param tagPreferenceOrder tie-breaking taste among viable options
     * @param riskTolerance      {@code [-1, 1]}
     * @param adaptability       {@code [0, 1]}
     */
    public IglProfile(List<TacticArchetype> tagPreferenceOrder, double riskTolerance, double adaptability) {
        this(tagPreferenceOrder, riskTolerance, adaptability, 0.5);
    }

    /**
     * Validates and defensively copies a profile.
     *
     * @throws NullPointerException     if {@code tagPreferenceOrder} is null
     * @throws IllegalArgumentException if {@code tagPreferenceOrder} contains a
     *                                  duplicate, or any numeric field is out of range
     */
    public IglProfile {
        tagPreferenceOrder = List.copyOf(Objects.requireNonNull(tagPreferenceOrder, "tagPreferenceOrder"));
        for (int i = 0; i < tagPreferenceOrder.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (tagPreferenceOrder.get(i) == tagPreferenceOrder.get(j)) {
                    throw new IllegalArgumentException("Duplicate tag in tagPreferenceOrder: " + tagPreferenceOrder.get(i));
                }
            }
        }
        requireRange("riskTolerance", riskTolerance, -1, 1);
        requireRange("adaptability", adaptability, 0, 1);
        requireRange("patience", patience, 0, 1);
    }

    private static void requireRange(String name, double value, double min, double max) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be in [" + min + ", " + max + "], was " + value);
        }
    }
}
```

Add a Javadoc `@param patience` entry: "how long this IGL is willing to keep defaulting before forcing a call — separate from {@code riskTolerance}, which governs how much evidence is needed to commit, not how long they're willing to wait for it (roadmap gate 2, §4.3/§4.5)."

- [ ] **Step 4: Update `TacticsJson` encode/decode**

In `encode`, add `"patience",p.patience()` to the `profiles.add(obj(...))` call. In `decode`'s profile-parsing loop, read it optionally so old saved content without the field still decodes:

```java
var patience = p.containsKey("patience") ? number(p,"patience") : IglProfile.NEUTRAL.patience();
```

and pass `patience` as the 4th constructor argument in place of the current 3-arg call. Update `TacticsJson`'s own `fields(p,"side","tags","risk","adaptability")` call for the decode path to allow the optional `"patience"` key too (its small `fields` helper currently rejects unknown keys — widen the allowed set, don't require the key).

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.IglProfileTest"`
Expected: PASS.

- [ ] **Step 6: Run the full existing `igl`/`tactics` suites to confirm all 42 pre-existing call sites still compile and pass unchanged**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.*" --tests "io.github.unofficialret3.cssim.engine.tactics.*" :batch:test :viewer:test`
Expected: PASS, unchanged counts plus the four new cases.

- [ ] **Step 7: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/IglProfile.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TacticsJson.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/IglProfileTest.java
git commit -m "Add IglProfile.patience, backward-compatible with all existing call sites"
```

### Task 21: `MidRoundWeights` and `MidRoundCaller`

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/MidRoundWeights.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/MidRoundWeightsLoader.java`
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/MidRoundCaller.java`
- Create: `data/ai/igl-caller-weights.json`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java` (widen `maxDecayedConfidenceInZone` to `public`)
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/MidRoundCallerTest.java`

**Interfaces:**
- Consumes: `RestrictedRoundView`, `GameplanDefinition`, `PhaseTransition`, `IglProfile` (existing, extended in Task 20), `EnemyConfidenceInZoneAtLeast.maxDecayedConfidenceInZone` (widened here), `Rng` (existing).
- Produces: `MidRoundCaller.CandidateOption(PhaseTransition transition, GameplanDefinition targetDefinition)`; `MidRoundCaller.Decision(Optional<PhaseTransition> chosen, Optional<String> newLeadingOptionId)`; `MidRoundCaller.choose(RestrictedRoundView view, List<CandidateOption> eligibleOptions, IglProfile profile, int ticksInPhase, Optional<String> previousLeadingOptionId, Rng rng, MidRoundWeights weights) -> Decision`.

**A candidate needs to know which site it's about** (for the evidence-based scoring, §4.3) but a bare `PhaseTransition` only carries a target phase id string. Rather than inventing a new metadata channel, this reads it off the **target phase's own `GameplanDefinition`** — already sitting in the plan the executor has (`GameplanPhase.definition().slots()`'s zone objectives), since a push/split/heavy/retake execute phase's slots target the site (or a derived zone whose id embeds the site's name, e.g. `__derived:A_SITE_T_0_STAGING`) either way. `CandidateOption` pairs the transition with that definition so `MidRoundCaller` never has to parse a phase id string.

- [ ] **Step 1: Widen `EnemyConfidenceInZoneAtLeast.maxDecayedConfidenceInZone`**

Change its modifier from package-private `static` to `public static` — `MidRoundCaller` is in `engine.igl`, a different package from `engine.tactics`, and reusing this existing evidence-aggregation helper is strictly better than re-implementing the same small loop a second time (the same reuse argument already applied to `TacticsJson`'s predicate methods in Task 14).

- [ ] **Step 2: Write the failing `MidRoundWeights`/`MidRoundCaller` tests**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MidRoundCallerTest {

    private static final MidRoundWeights WEIGHTS = MidRoundWeights.DEFAULT;

    private static GameplanDefinition definitionTargeting(String id, ZoneId zone, TacticArchetype... tags) {
        List<GameplanSlot> slots = List.of(
                new GameplanSlot("", zone, Optional.empty()), new GameplanSlot("", zone, Optional.empty()),
                new GameplanSlot("", zone, Optional.empty()), new GameplanSlot("", zone, Optional.empty()),
                new GameplanSlot("", zone, Optional.empty()));
        return new GameplanDefinition(id, "gate2-v1", new MapId("caller-test"), Side.T, id, Set.of(tags), slots);
    }

    private static MidRoundCaller.CandidateOption candidate(String targetPhaseId, ZoneId zone) {
        var transition = new PhaseTransition(targetPhaseId, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1),
                TransitionKind.CALLER_ISSUED);
        return new MidRoundCaller.CandidateOption(transition, definitionTargeting(targetPhaseId, zone));
    }

    private static RestrictedRoundView viewWithBeliefAt(ZoneId zone, double confidence, int tick) {
        var belief = new EnemyBelief(new PlayerId(99), zone, tick, confidence, InfoSource.SIGHT);
        return new RestrictedRoundView(Side.T, tick, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of(belief));
    }

    @Test
    void strongEvidenceAtOneSiteBeatsNoEvidenceAtTheOther() {
        var frag = candidate("t-split-a-stage", new ZoneId("A_SITE")); // no evidence here
        var known = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = viewWithBeliefAt(new ZoneId("B_SITE"), 0.05, 200); // B looks weak/cleared

        var decision = MidRoundCaller.choose(view, List.of(frag, known), IglProfile.NEUTRAL, 200,
                Optional.empty(), new Rng(1), WEIGHTS);

        assertTrue(decision.chosen().isPresent());
        assertEquals("t-push-b-execute", decision.chosen().get().targetPhaseId());
    }

    @Test
    void nothingBeatsKeepCurrentEarlyInThePhaseWithLowEvidenceEitherWay() {
        var a = candidate("t-push-a-execute", new ZoneId("A_SITE"));
        var b = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = new RestrictedRoundView(Side.T, 0, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        var decision = MidRoundCaller.choose(view, List.of(a, b), IglProfile.NEUTRAL, 5,
                Optional.empty(), new Rng(1), WEIGHTS);

        assertTrue(decision.chosen().isEmpty());
    }

    @Test
    void aCallEventuallyBecomesForcedAsTicksInPhaseGrowsEvenWithNoEvidence() {
        var a = candidate("t-push-a-execute", new ZoneId("A_SITE"));
        var b = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = new RestrictedRoundView(Side.T, 2000, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        var decision = MidRoundCaller.choose(view, List.of(a, b), IglProfile.NEUTRAL, 2000,
                Optional.empty(), new Rng(1), WEIGHTS);

        assertTrue(decision.chosen().isPresent());
    }

    @Test
    void lowAdaptabilityFavorsThePreviouslyLeadingOption() {
        var a = candidate("t-push-a-execute", new ZoneId("A_SITE"));
        var b = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = new RestrictedRoundView(Side.T, 500, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());
        var stubborn = new IglProfile(List.of(), 0.0, 0.0, 0.5); // adaptability 0.0 - maximally sticky

        var decision = MidRoundCaller.choose(view, List.of(a, b), stubborn, 500,
                Optional.of("t-push-a-execute"), new Rng(7), WEIGHTS);

        assertEquals(Optional.of("t-push-a-execute"), decision.newLeadingOptionId());
    }

    @Test
    void emptyCandidatesReturnsNoDecision() {
        var view = new RestrictedRoundView(Side.T, 0, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());
        var decision = MidRoundCaller.choose(view, List.of(), IglProfile.NEUTRAL, 0, Optional.empty(), new Rng(1), WEIGHTS);
        assertTrue(decision.chosen().isEmpty());
        assertTrue(decision.newLeadingOptionId().isEmpty());
    }
}
```

- [ ] **Step 3: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.MidRoundCallerTest"`
Expected: compile failure.

- [ ] **Step 4: Implement `MidRoundWeights`**

```java
package io.github.unofficialret3.cssim.engine.igl;

/**
 * {@link MidRoundCaller}'s scoring coefficients (roadmap gate 2, §4.8) — the
 * explicit, named knob set gate 4's tuning harness adjusts; every magnitude here
 * is an unsourced placeholder pending that calibration, matching this codebase's
 * existing convention for untuned constants throughout {@code ai}/{@code igl}.
 *
 * @param marginToCall            how much a candidate must beat "keep current" by
 *                                to actually be called
 * @param keepCurrentBaseMagnitude "keep current"'s score at the very start of a
 *                                 phase, before patience decay
 * @param minForcedCallTicks      the forced-call ceiling at {@code patience == 0}
 * @param maxForcedCallTicks      the forced-call ceiling at {@code patience == 1}
 * @param uncertaintyPenaltyMagnitude penalty for a candidate with literally zero
 *                                    evidence, scaled by {@code riskTolerance}
 * @param tagBonusMagnitude       bonus for a candidate whose target tags include
 *                                the IGL's top-ranked preferred tag
 * @param stickyBonusMagnitude    bonus for the previously-leading candidate,
 *                                scaled by {@code (1 - adaptability)}
 * @param noiseMagnitude          half-width of the per-candidate uniform noise term
 */
public record MidRoundWeights(double marginToCall, double keepCurrentBaseMagnitude, int minForcedCallTicks,
        int maxForcedCallTicks, double uncertaintyPenaltyMagnitude, double tagBonusMagnitude,
        double stickyBonusMagnitude, double noiseMagnitude) {

    /** Bundled defaults, loaded from {@code data/ai/igl-caller-weights.json} at
     *  class-init time via {@link MidRoundWeightsLoader}. */
    public static final MidRoundWeights DEFAULT = MidRoundWeightsLoader.loadBundled();

    /**
     * Validates this weight set.
     *
     * @throws IllegalArgumentException if any magnitude is negative, non-finite,
     *                                  or {@code minForcedCallTicks > maxForcedCallTicks}
     */
    public MidRoundWeights {
        requireNonNegative("marginToCall", marginToCall);
        requireNonNegative("keepCurrentBaseMagnitude", keepCurrentBaseMagnitude);
        if (minForcedCallTicks < 0 || maxForcedCallTicks < minForcedCallTicks) {
            throw new IllegalArgumentException("requires 0 <= minForcedCallTicks <= maxForcedCallTicks");
        }
        requireNonNegative("uncertaintyPenaltyMagnitude", uncertaintyPenaltyMagnitude);
        requireNonNegative("tagBonusMagnitude", tagBonusMagnitude);
        requireNonNegative("stickyBonusMagnitude", stickyBonusMagnitude);
        requireNonNegative("noiseMagnitude", noiseMagnitude);
    }

    private static void requireNonNegative(String name, double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be finite and nonnegative, was " + value);
        }
    }
}
```

- [ ] **Step 5: Implement `MidRoundWeightsLoader` and the bundled JSON**

```json
{
  "schemaVersion": 1,
  "marginToCall": 0.1,
  "keepCurrentBaseMagnitude": 0.6,
  "minForcedCallTicks": 300,
  "maxForcedCallTicks": 900,
  "uncertaintyPenaltyMagnitude": 0.3,
  "tagBonusMagnitude": 0.15,
  "stickyBonusMagnitude": 0.2,
  "noiseMagnitude": 0.1
}
```

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Loads {@link MidRoundWeights} from bundled or external JSON, mirroring the
 *  hand-rolled codec convention {@code TacticsJson}/{@code GameplanLoader} already use. */
public final class MidRoundWeightsLoader {

    private MidRoundWeightsLoader() {
    }

    /** Loads the bundled default weights from {@code data/ai/igl-caller-weights.json}. */
    public static MidRoundWeights loadBundled() {
        try (InputStream stream = MidRoundWeightsLoader.class.getResourceAsStream("/ai/igl-caller-weights.json")) {
            if (stream == null) throw new IllegalStateException("Missing bundled resource: /ai/igl-caller-weights.json");
            return decode(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Decodes weights from JSON text.
     *
     * @param json the JSON document
     * @return the decoded weights
     * @throws IllegalArgumentException for malformed content or an unsupported schema version
     */
    public static MidRoundWeights decode(String json) {
        Map<?, ?> root = object(JsonParser.parse(json));
        fields(root, "schemaVersion", "marginToCall", "keepCurrentBaseMagnitude", "minForcedCallTicks",
                "maxForcedCallTicks", "uncertaintyPenaltyMagnitude", "tagBonusMagnitude", "stickyBonusMagnitude",
                "noiseMagnitude");
        if (!Objects_equals(root.get("schemaVersion"), 1.0)) {
            throw new IllegalArgumentException("Unsupported igl-caller-weights schema");
        }
        return new MidRoundWeights(number(root, "marginToCall"), number(root, "keepCurrentBaseMagnitude"),
                (int) number(root, "minForcedCallTicks"), (int) number(root, "maxForcedCallTicks"),
                number(root, "uncertaintyPenaltyMagnitude"), number(root, "tagBonusMagnitude"),
                number(root, "stickyBonusMagnitude"), number(root, "noiseMagnitude"));
    }

    private static boolean Objects_equals(Object a, Object b) {
        return java.util.Objects.equals(a, b);
    }

    private static Map<?, ?> object(Object v) {
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("Expected object");
        return m;
    }

    private static double number(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || !Double.isFinite(n.doubleValue())) {
            throw new IllegalArgumentException("Expected number: " + key);
        }
        return n.doubleValue();
    }

    private static void fields(Map<?, ?> v, String... keys) {
        for (var k : v.keySet()) {
            if (!List.of(keys).contains(k)) {
                throw new IllegalArgumentException("Unknown field: " + k);
            }
        }
    }
}
```

Place `igl-caller-weights.json` in the `engine` module's bundled resources directory (the same one `AiWeightsLoader`'s bundled default is read from — confirm the exact resource root while implementing this step) so `getResourceAsStream("/ai/igl-caller-weights.json")` resolves; the `data/ai/igl-caller-weights.json` copy referenced in this task's Files list is the source-of-truth authored copy, wired into the build the same way other bundled `data/` content already is (check `engine/build.gradle.kts`'s existing resource-copy configuration for the established pattern rather than inventing a new one).

- [ ] **Step 6: Implement `MidRoundCaller`**

```java
package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.PhaseTransition;
import io.github.unofficialret3.cssim.engine.tactics.RestrictedRoundView;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Scores a phase's eligible {@code CALLER_ISSUED} follow-ups and picks one, or
 * none (roadmap gate 2, §4) — the judgment {@code GameplanPhaseExecutor} previously
 * had no way to make; eligibility (which options are even legal) stays the
 * existing {@link io.github.unofficialret3.cssim.engine.tactics.CallPredicate}
 * hierarchy's job, evaluated by the caller (Task 22) before this class ever sees
 * a candidate.
 */
public final class MidRoundCaller {

    private MidRoundCaller() {
    }

    /** One eligible follow-up: its transition, and the {@link GameplanDefinition}
     *  its target phase resolves to — read for site/tag evidence, never mutated. */
    public record CandidateOption(PhaseTransition transition, GameplanDefinition targetDefinition) {
        public CandidateOption {
            Objects.requireNonNull(transition, "transition");
            Objects.requireNonNull(targetDefinition, "targetDefinition");
        }
    }

    /**
     * @param chosen             the option to call, if any beat "keep current"
     * @param newLeadingOptionId the best-scoring candidate's target phase id this
     *                           evaluation, if any candidates existed — callers
     *                           track this across ticks and feed it back as {@code
     *                           previousLeadingOptionId} for the sticky-bonus term
     */
    public record Decision(Optional<PhaseTransition> chosen, Optional<String> newLeadingOptionId) {
    }

    /**
     * Scores every eligible option and decides whether to call one.
     *
     * @param view                   the deciding IGL's restricted view
     * @param eligibleOptions        this phase's {@code CALLER_ISSUED} options whose
     *                               predicate already evaluated {@code TRUE}, in the
     *                               phase's authored order (this order is also the
     *                               fixed order this call consumes {@code rng} in)
     * @param profile                the deciding IGL's profile
     * @param ticksInPhase           how long the current phase has been active
     * @param previousLeadingOptionId the prior evaluation's leading candidate's
     *                                target phase id, if any
     * @param rng                    the match's single RNG instance — exactly one
     *                                draw per candidate in {@code eligibleOptions},
     *                                in that list's order
     * @param weights                scoring coefficients
     * @return the decision
     * @throws NullPointerException if any argument is null
     */
    public static Decision choose(RestrictedRoundView view, List<CandidateOption> eligibleOptions, IglProfile profile,
            int ticksInPhase, Optional<String> previousLeadingOptionId, Rng rng, MidRoundWeights weights) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(eligibleOptions, "eligibleOptions");
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(previousLeadingOptionId, "previousLeadingOptionId");
        Objects.requireNonNull(rng, "rng");
        Objects.requireNonNull(weights, "weights");
        if (eligibleOptions.isEmpty()) {
            return new Decision(Optional.empty(), Optional.empty());
        }

        CandidateOption best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (CandidateOption option : eligibleOptions) {
            double score = score(view, option, profile, previousLeadingOptionId, rng, weights);
            if (score > bestScore) {
                bestScore = score;
                best = option;
            }
        }
        double keepScore = keepCurrentScore(profile, ticksInPhase, weights);
        String leadingId = best.transition().targetPhaseId();
        if (bestScore > keepScore + weights.marginToCall()) {
            return new Decision(Optional.of(best.transition()), Optional.of(leadingId));
        }
        return new Decision(Optional.empty(), Optional.of(leadingId));
    }

    private static double score(RestrictedRoundView view, CandidateOption option, IglProfile profile,
            Optional<String> previousLeadingOptionId, Rng rng, MidRoundWeights weights) {
        Optional<ZoneId> site = impliedSite(option.targetDefinition());
        double confidence = site.map(z ->
                io.github.unofficialret3.cssim.engine.tactics.EnemyConfidenceInZoneAtLeast
                        .maxDecayedConfidenceInZone(view, z)).orElse(0.0);
        boolean hasEvidence = confidence > 0.0;
        double siteWeakness = 1.0 - confidence;
        double uncertaintyPenalty = hasEvidence ? 0.0
                : (1.0 - profile.riskTolerance()) / 2.0 * weights.uncertaintyPenaltyMagnitude();
        double tagBonus = topTagMatchBonus(option.targetDefinition().tags(), profile.tagPreferenceOrder(), weights);
        double stickyBonus = previousLeadingOptionId.equals(Optional.of(option.transition().targetPhaseId()))
                ? (1.0 - profile.adaptability()) * weights.stickyBonusMagnitude() : 0.0;
        double noise = (rng.nextDouble() - 0.5) * 2.0 * weights.noiseMagnitude();
        return siteWeakness - uncertaintyPenalty + tagBonus + stickyBonus + noise;
    }

    private static double topTagMatchBonus(java.util.Set<TacticArchetype> targetTags, List<TacticArchetype> preferenceOrder,
            MidRoundWeights weights) {
        for (int rank = 0; rank < preferenceOrder.size(); rank++) {
            if (targetTags.contains(preferenceOrder.get(rank))) {
                return (preferenceOrder.size() - rank) / (double) preferenceOrder.size() * weights.tagBonusMagnitude();
            }
        }
        return 0.0;
    }

    private static double keepCurrentScore(IglProfile profile, int ticksInPhase, MidRoundWeights weights) {
        double forcedCallTicks = weights.minForcedCallTicks()
                + profile.patience() * (weights.maxForcedCallTicks() - weights.minForcedCallTicks());
        double remainingFraction = Math.max(0.0, 1.0 - ticksInPhase / forcedCallTicks);
        return remainingFraction * weights.keepCurrentBaseMagnitude();
    }

    /** A candidate's implied site: the first slot in its target definition whose
     *  zone id is, or is a derived zone name-prefixed by, {@code A_SITE} or {@code
     *  B_SITE} — covers a direct site target (push/execute) and a derived staging
     *  zone (split/stage), both of which this analyzer/instantiator pipeline
     *  always names starting with the real site's own value. */
    private static Optional<ZoneId> impliedSite(GameplanDefinition definition) {
        for (GameplanSlot slot : definition.slots()) {
            String value = slot.zoneObjective().value();
            if (value.equals("A_SITE") || value.startsWith("__derived:A_SITE")) return Optional.of(new ZoneId("A_SITE"));
            if (value.equals("B_SITE") || value.startsWith("__derived:B_SITE")) return Optional.of(new ZoneId("B_SITE"));
        }
        return Optional.empty();
    }
}
```

- [ ] **Step 7: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.igl.MidRoundCallerTest"`
Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/MidRoundWeights.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/MidRoundWeightsLoader.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/igl/MidRoundCaller.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/EnemyConfidenceInZoneAtLeast.java \
        data/ai/igl-caller-weights.json \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/igl/MidRoundCallerTest.java
git commit -m "Add MidRoundWeights/MidRoundCaller: scored mid-round IGL decisions"
```

### Task 22: Wire `MidRoundCaller` into `GameplanPhaseExecutor`

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java` (`rng()` accessor)
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java`
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java` (read first — wire real `IglProfile`s through)
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorMidRoundTest.java`

**Interfaces:**
- Consumes: `MidRoundCaller.choose`, `MidRoundWeights.DEFAULT` (Task 21).
- Produces: `RoundSimulator.rng() -> Rng` (new public accessor); `GameplanPhaseExecutor`'s new 9-arg constructors accepting `Map<Side, IglProfile> iglProfiles` (additive overloads, matching the pattern already used twice in this plan — existing 7-/8-arg call sites keep compiling, defaulting every side to `IglProfile.NEUTRAL`).

`advancePhaseGraph`'s loop changes from "first transition whose predicate is `TRUE` wins" to: evaluate `PRE_AGREED` transitions first, in their existing order, completely unchanged; only if none fire, collect the phase's `CALLER_ISSUED` transitions whose predicate evaluates `TRUE`, resolve each target's `GameplanDefinition`, and ask `MidRoundCaller`. **The old `!iglAlive` skip is removed, not replaced** — `buildView` already builds a correct view for a dead IGL (it only checks `igl != null`, never `isAlive`, a fact confirmed while re-reading this file in Task 16), and the new path's only null-check is "is a designated IGL assigned at all," so a dead IGL naturally keeps calling once Task 24 also lets reports keep reaching them.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.tactics.GameplanPlan;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPhaseExecutorMidRoundTest {

    // Fixture construction mirrors GameplanPhaseExecutorTest's existing setup
    // (same package, same helpers) - read that file first for the exact map/
    // player/RoundState/RoundSimulator scaffolding it already builds, rather than
    // re-deriving it here.

    @Test
    void aDesignatedIglWithNoIglProfileSuppliedDefaultsToNeutralAndStillCompiles() {
        // Construct a GameplanPhaseExecutor via the pre-existing 8-arg constructor
        // (no iglProfiles argument) exactly as GameplanPhaseExecutorTest already
        // does, confirming it still compiles and runs unchanged post-Task-22.
    }

    @Test
    void midRoundCallerIssuesACallWhenEvidenceStronglyFavorsOneOption() {
        // Build a Default-shaped two-phase-graph plan (gather -> two CALLER_ISSUED
        // options, mirroring TemplateInstantiatorDefaultTest's fixtures), attach a
        // RestrictedRoundView-producing belief state strongly favoring one option,
        // advance several ticks past MIN_PHASE_DURATION_TICKS, and assert
        // currentPhaseIdForTesting(side) moved to the favored option's phase id.
    }

    @Test
    void aDeadIglStillIssuesACallFromTeammateReportsOnly() {
        // Kill the designated IGL, advance ticks, and confirm a call still issues
        // once a living teammate's belief (delivered via Task 24's relay change)
        // gives the dead IGL's beliefStateOf(igl) evidence to score with. This test
        // is written here but only fully exercised once Task 24 lands - guard it
        // with the minimal belief injection GameplanPhaseExecutorTest's fixtures
        // already support (direct beliefStateOf(igl).update(...) rather than a
        // full relay pipeline), so it passes standalone in this task too.
    }
}
```

Fill in each test body using `GameplanPhaseExecutorTest`'s existing fixture-construction helpers (read that file first — it already builds a working `RoundSimulator`/`GameplanPhaseExecutor`/two-phase `GameplanPlan` harness this task's tests should extend, not duplicate).

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.ai.GameplanPhaseExecutorMidRoundTest"`
Expected: compile failure or, once fixtures compile, a behavioral failure (the executor doesn't yet call `MidRoundCaller`).

- [ ] **Step 3: Add `RoundSimulator.rng()`**

```java
/**
 * Returns this round's single RNG instance — the same one every other
 * roadmap-1.1-compliant draw in this round uses, in whatever fixed order each
 * caller documents for its own draws.
 *
 * @return the round's RNG
 */
public Rng rng() {
    return engine.state().rng();
}
```

- [ ] **Step 4: Add the `iglProfiles`-accepting constructor overloads to `GameplanPhaseExecutor`**

Add a field `private final Map<Side, IglProfile> iglProfiles;`, a field `private final Map<Side, String> previousLeadingOptionId = new LinkedHashMap<>();`, and two new constructors mirroring the existing 7-/8-arg ones but with an added `Map<Side, IglProfile> iglProfiles` parameter as the new final argument; have the **existing** 7-/8-arg constructors delegate to these new ones with `Map.of()`. Add a small accessor:

```java
private IglProfile iglProfileFor(Side side) {
    return iglProfiles.getOrDefault(side, IglProfile.NEUTRAL);
}
```

- [ ] **Step 5: Restructure `advancePhaseGraph`**

Replace the existing loop body (from `PlayerId igl = designatedIgls.get(side);` through the end of the `for (PhaseTransition transition : ...)` loop) with:

```java
PlayerId igl = designatedIgls.get(side);
if (igl == null) return;
RestrictedRoundView view = buildView(side, igl, round, now);
GameplanAssignment assignment = new GameplanAssignment(phase.definition(), orderedPlayersBySide.get(side));

for (PhaseTransition transition : phase.transitions()) {
    if (transition.kind() != TransitionKind.PRE_AGREED) continue;
    if (transition.predicate().evaluate(view, assignment) == TriState.TRUE) {
        issueCall(side, transition.targetPhaseId(), assignment, now, igl);
        return;
    }
}

List<MidRoundCaller.CandidateOption> eligible = new ArrayList<>();
for (PhaseTransition transition : phase.transitions()) {
    if (transition.kind() != TransitionKind.CALLER_ISSUED) continue;
    if (transition.predicate().evaluate(view, assignment) != TriState.TRUE) continue;
    GameplanPhase target = phaseByIdOrNull(plans.get(side), transition.targetPhaseId());
    if (target == null) continue; // Default's own merge already dropped ineligible
                                   // targets (Phase 3, Task 17) - this guard only
                                   // matters for hand-authored content that isn't
                                   // as careful.
    eligible.add(new MidRoundCaller.CandidateOption(transition, target.definition()));
}
if (eligible.isEmpty()) return;
int ticksInPhase = now - enteredPhaseTick.get(side);
var decision = MidRoundCaller.choose(view, eligible, iglProfileFor(side), ticksInPhase,
        Optional.ofNullable(previousLeadingOptionId.get(side)), simulator.rng(), MidRoundWeights.DEFAULT);
decision.newLeadingOptionId().ifPresent(id -> previousLeadingOptionId.put(side, id));
decision.chosen().ifPresent(transition -> issueCall(side, transition.targetPhaseId(), assignment, now, igl));
```

Note the **fixed RNG consumption order**: `MidRoundCaller` draws once per candidate in `eligible`'s order, and `advanceOneTick` already iterates `plans.entrySet()` in a fixed (constructor-insertion, `LinkedHashMap`) T-then-CT order every tick — so this evaluation's RNG draws land at a fixed, documented point in that per-tick sequence, satisfying `CLAUDE.md`'s determinism rule.

Remove the now-dead `isAlive`/`iglAlive` local variable and its only call site; leave the `isAlive(PlayerId)` private method itself in place (still potentially useful, and removing it is out of scope for this task).

- [ ] **Step 6: Import `MidRoundCaller`, `MidRoundWeights`, `IglProfile` into `GameplanPhaseExecutor`**

Add the three new imports alongside the existing `io.github.unofficialret3.cssim.engine.igl.*`-style imports already present in the file (it already imports from `perception`; adding `igl` imports is the same kind of existing cross-package dependency, not a new one).

- [ ] **Step 7: Read `Engine.java` around its existing `GameplanPhaseExecutor` construction and wire real `IglProfile`s through**

Locate the call site (near the existing `igls.put(team, p.id())` logic at `Engine.java:932` seen during brainstorming) and identify where that same round's `IglProfile`s are available — most likely through the same `RoundTactics`/tactics-selection object this file already threads through to reach `plans`/`designatedIgls`. Pass a `Map<Side, IglProfile>` built the same way `igls` itself is (per-side lookup), using the new 9-/10-arg constructor from Step 4. If no `IglProfile` is available at this call site yet for some path (e.g. a round with no selected tactics), passing `Map.of()` there is correct and matches the existing default.

- [ ] **Step 8: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.ai.GameplanPhaseExecutorMidRoundTest"`
Expected: PASS.

- [ ] **Step 9: Run the full existing `ai` test suite**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.ai.*"`
Expected: PASS, unchanged existing counts plus new tests — this confirms the loop restructuring didn't change `PRE_AGREED`-only plans' behavior (every hand-authored `Map1-*.json`/diagnostic-pool plan has no `CALLER_ISSUED` transitions today, so their behavior must be byte-identical).

- [ ] **Step 10: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutor.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/GameplanPhaseExecutorMidRoundTest.java
git commit -m "Wire MidRoundCaller into GameplanPhaseExecutor; drop the dead-IGL CALLER_ISSUED skip"
```

### Task 23: Scenario tests and the before/after batch comparison

**Files:**
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/MidRoundCallerScenarioTest.java`
- No production code changes — this task is verification only, per this project's established rigor for `ai/` changes (batch before/after with root-cause tracing, findings surfaced to the user rather than decided alone).

**Interfaces:**
- Consumes: everything from Tasks 20–22 plus the existing diagnostic pool/batch runner (`batch.Main`, the `diagnostic-v1.json` pool `MatchInputs.DIAGNOSTIC_POOL` already selects).

- [ ] **Step 1: Write full-round scenario tests, using isolated filler entities**

Following this project's established scenario-test discipline (isolated filler entities so nothing outside the mechanism under test can influence the result), extend `GameplanPhaseExecutorTest`'s fixture style with four cases:

```java
@Test
void aFragAtOneSiteAndSoundsAtTheOtherLeadsToASplitOnTheQuieterSite() {
    // Belief state: a confirmed-strong sighting at A_SITE (high decayed confidence),
    // nothing at B_SITE. Advance past MIN_PHASE_DURATION_TICKS from Default's gather
    // phase. Assert the plan moved into the B-site follow-up's first phase.
}

@Test
void lowAdaptabilityKeepsThePreviouslyLeadingOptionAcrossReevaluations() {
    // Same setup as MidRoundCallerTest's unit-level sticky-bonus case, but driven
    // through real repeated advanceOneTick calls across several evaluation cycles
    // with evidence that mildly shifts between ticks - assert the low-adaptability
    // IGL's eventual call matches whichever option led first, not the option that
    // led on the very last tick before the call fired.
}

@Test
void aNearTieBetweenTwoOptionsKeepsCurrentRatherThanCallingEither() {
    // Symmetric evidence (equal confidence at both sites, or none at all) with a
    // fixed Rng seed chosen so neither noise draw pushes either candidate past
    // margin - assert currentPhaseIdForTesting(side) is unchanged after several
    // evaluation cycles.
}

@Test
void repeatedEvaluationDoesNotOscillateBetweenTwoCloseOptions() {
    // Evidence that puts two candidates within noiseMagnitude of each other every
    // tick - advance MANY ticks (well past several evaluation cycles) and assert
    // the plan changes phase AT MOST ONCE - no flip-flopping between two calls.
    // This is the Review Focus section's named risk; do not skip it.
}
```

- [ ] **Step 2: Run the scenario tests**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.ai.MidRoundCallerScenarioTest"`
Expected: PASS.

- [ ] **Step 3: Run the before/after batch comparison**

This is an `ai/` behavior change, so it needs this project's established verification rigor, not just green unit tests.

Run (before — on the commit immediately preceding Task 20's first commit, e.g. via `git stash` or a second worktree):
`./gradlew :batch:run --args="--config diagnostic --series 20"` (confirm the exact CLI flags against `batch.Main`'s current usage text before running — the diagnostic pool's existing 20-series baseline from `THROUGH-J-COMPLETION.md`'s "Current baseline" section is the reference point).

Run (after, on this task's own commit): the same command.

Compare: **every diagnostic-pool round's hash is expected to change** — the new per-candidate `Rng` draw (Task 22, Step 5) shifts the RNG sequence for any round whose plan actually has `CALLER_ISSUED` transitions being evaluated. The diagnostic pool's own hand-authored plans have none (confirmed in Task 22's own Step 9 regression run), so **diagnostic-pool hashes should be unaffected** — if they change, that is a real finding, not expected noise, and needs root-cause tracing before this task is considered done.

- [ ] **Step 4: Surface findings**

If the before/after comparison shows anything unexpected (diagnostic-pool hashes changing, a crash, an illegal state), trace it to root cause and surface it to the user via `AskUserQuestion` rather than silently patching around it — per this project's established rule that `ai/`-adjacent changes get this level of scrutiny before being called done.

- [ ] **Step 5: Commit**

```bash
git add engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/MidRoundCallerScenarioTest.java
git commit -m "Add mid-round caller scenario tests; before/after batch confirms diagnostic pool unaffected"
```

**Phase 4 complete.** T's Default and every CT setup's own follow-ups are now decided by a scored, personality-driven judgment instead of nothing at all. Phase 5 makes that judgment continue past the IGL's death.

---

## Phase 5 — Dead IGL keeps calling

This is the `perception/`-area change already given explicit go-ahead in conversation, logged as the product decision `IGL-prework.md` §7.3 explicitly deferred. `Player.isDesignatedIgl()` (`core/Player.java`) already exists as a per-player flag, set once at round construction and unchanged for the round (`IGL-prework.md` §7.3: "next round the designated player returns" — no mid-round redesignation) — this is the stable identity check every change in this phase uses; no new plumbing from `ai/GameplanPhaseExecutor`'s own `designatedIgls` map is needed.

### Task 24: Relax delivery to a dead designated IGL

**Files:**
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java` (`relaySight`, `deliverPendingComms`)
- Modify: `engine/src/main/java/io/github/unofficialret3/cssim/engine/perception/Comms.java` (`relay`)
- Modify: `DECISIONS.md`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/perception/CommsTest.java` (add cases; existing ones untouched)
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/RoundSimulatorCommsTest.java` (or the existing file already covering `relaySight`/`deliverPendingComms` — locate it first rather than assuming a new file is needed)

**Interfaces:**
- No new public methods — this narrows an existing exclusion in three places, each doing exactly one job: a dead **non-IGL** teammate still never receives anything (unchanged); a dead **designated IGL** now does.

Three edit points, all guarding the same property: **only the designated IGL survives death for delivery purposes, and only for reports — never for anything a dead player couldn't otherwise perceive.**

- [ ] **Step 1: Write the failing `Comms` tests**

```java
// added to the existing CommsTest.java
@Test
void aDeadNonIglTeammateStillNeverReceivesARelay() {
    // sender alive, teammate dead and NOT designated IGL - relay() must add
    // nothing to the queue for that teammate (existing behavior, must stay true).
}

@Test
void aDeadDesignatedIglStillReceivesARelay() {
    // sender alive, teammate dead AND designated IGL (Player constructed with
    // isDesignatedIgl=true, alive=false) - relay() must queue a PendingComm for
    // them, with the same delay/confidence-discount math as a living recipient.
}
```

Locate `CommsTest.java`'s existing `Player` construction helper (it already builds fixture `Player`s for its current cases) and reuse it, passing `isDesignatedIgl`/alive as needed for each new case — do not hand-roll a second `Player` construction path.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.perception.CommsTest"`
Expected: the new "dead designated IGL still receives" case fails (current code drops it); the "dead non-IGL" case already passes (confirms it as a locked-in regression guard, not new behavior).

- [ ] **Step 3: Relax `Comms.relay`'s recipient check**

Change:

```java
for (Player teammate : teammates) {
    if (!teammate.alive() || teammate.id().equals(sender.id())) {
        continue;
    }
```

to:

```java
for (Player teammate : teammates) {
    boolean deadAndNotDesignatedIgl = !teammate.alive() && !teammate.isDesignatedIgl();
    if (deadAndNotDesignatedIgl || teammate.id().equals(sender.id())) {
        continue;
    }
```

Update the method's class-level Javadoc (currently documents "excluding dead players and sender") to instead say "excluding dead non-designated-IGL players and the sender" — and add a short note on why: a dead designated IGL keeps receiving relayed reports (roadmap gate 2, §5; `IGL-prework.md` §7.3's deferred product decision, made here).

- [ ] **Step 4: Run the `Comms` tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.perception.CommsTest"`
Expected: PASS.

- [ ] **Step 5: Find and extend the existing test coverage for `RoundSimulator.relaySight`/`deliverPendingComms`**

Search for existing tests exercising these two methods (likely in a `RoundSimulator`-focused test file under `engine/src/test/java/io/github/unofficialret3/cssim/engine/core/`, possibly named around "comms" or "relay" or "belief") and add two cases there, matching that file's existing fixture style:

```java
// aDeadDesignatedIglStillGetsRelayedSightingsDelivered():
//   two teammates, one dies and IS the designated IGL; the other, still alive,
//   sees an enemy; advance ticks past Comms.CALLOUT_DELAY_TICKS; assert
//   simulator.beliefStateOf(deadIgl.id()).allBeliefs() now contains the relayed
//   EnemyBelief with InfoSource.COMM.
//
// aDeadNonIglTeammateNeverGetsAnythingDelivered():
//   same setup but the dead teammate is NOT the designated IGL; assert their
//   belief state gains nothing from the relay.
```

- [ ] **Step 6: Relax `RoundSimulator.relaySight`'s recipient filter**

Change:

```java
Comms.relay(pendingComms, observer, ordered.stream().filter(p -> p.alive() && p.side() == observer.side()).toList(), target.id(), zone,
        Perception.SIGHT_CONFIDENCE, engine.state().rng(), engine.state().tickIndex());
```

to:

```java
Comms.relay(pendingComms, observer,
        ordered.stream().filter(p -> p.side() == observer.side() && (p.alive() || p.isDesignatedIgl())).toList(),
        target.id(), zone, Perception.SIGHT_CONFIDENCE, engine.state().rng(), engine.state().tickIndex());
```

`Comms.relay`'s own internal check (Step 3) still correctly drops a dead non-IGL teammate even though this list now includes them by side alone — this widening is deliberately permissive at the call site and precise at the recipient check, not the other way around, so the "who can receive at all" rule lives in exactly one place (`Comms.relay`).

- [ ] **Step 7: Relax `RoundSimulator.deliverPendingComms`'s alive check**

Change:

```java
if (playerById(comm.recipient()).alive()) {
    beliefs.get(comm.recipient())
            .update(new EnemyBelief(comm.enemyId(), comm.zone(), tick, comm.confidence(), InfoSource.COMM));
}
```

to:

```java
Player recipient = playerById(comm.recipient());
if (recipient.alive() || recipient.isDesignatedIgl()) {
    beliefs.get(comm.recipient())
            .update(new EnemyBelief(comm.enemyId(), comm.zone(), tick, comm.confidence(), InfoSource.COMM));
}
```

- [ ] **Step 8: Run the new and existing `RoundSimulator` tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.core.*"`
Expected: PASS, existing counts plus the two new cases — confirming a dead **non**-IGL teammate's behavior is completely unchanged (the regression guard from Step 5's second case).

- [ ] **Step 9: Record the product decision in `DECISIONS.md`**

Add an entry (matching this file's existing style — read a nearby recent entry first for exact heading/format conventions) stating: gate 2 resolves `IGL-prework.md` §7.3's deferred "dead IGL calling" question by keeping the designated IGL's belief state alive for delivery purposes only (own beliefs at death keep decaying; living teammates' relayed reports keep arriving with the same delay/drop math as any other delivery); explicitly no spectator vision — no new read path into live `RoundState`/other players' perception was added, only an existing delivery filter narrowed. Cross-reference `docs/superpowers/specs/2026-09-25-gate2-organic-tactics-design.md` §5.

- [ ] **Step 10: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/perception/Comms.java \
        DECISIONS.md \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/perception/CommsTest.java
# plus whichever existing core test file Step 5 extended
git commit -m "Let a dead designated IGL keep receiving relayed reports (IGL-prework 7.3)"
```

### Task 25: Dead-IGL leakage test and the before/after batch comparison

**Files:**
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/DeadIglMidRoundCallTest.java`
- No production code changes.

**Interfaces:**
- Consumes: Task 22's `GameplanPhaseExecutor` wiring, Task 24's relay/delivery changes.

This is this plan's named Review Focus risk: **a dead IGL's call must never move because of an enemy nobody can currently see.**

- [ ] **Step 1: Write the leakage test**

```java
@Test
void movingAnEnemyNobodyCanSeeDoesNotChangeTheDeadIglsCall() {
    // Build a round where the designated IGL is dead, with a fixed pre-death
    // belief state (say, weak/no evidence at either site) and no living
    // teammate ever relays anything new. Run the MidRoundCaller decision twice:
    // once with a live enemy positioned at A_SITE, once with the same enemy
    // moved to B_SITE - in both runs, no teammate perceives or relays this
    // enemy at all (kept out of every living player's sight/sound radius).
    // Assert the resulting Decision (chosen option, or none) is IDENTICAL
    // between the two runs - the dead IGL's own RestrictedRoundView must be
    // byte-for-byte the same regardless of where the unseen enemy stands.
}

@Test
void aDeadIglCallsFromDeliveredTeammateReportsOnly() {
    // Kill the designated IGL early with pre-death beliefs cleared/neutral.
    // Have a living teammate directly see a strong, unambiguous read at one
    // site and let it relay (Task 24's path). Advance past the relay delay and
    // past MIN_PHASE_DURATION_TICKS. Assert the dead IGL's team still issues a
    // call, and that it favors the reported site - proving the whole pipeline
    // (dead recipient -> relay -> belief update -> RestrictedRoundView ->
    // MidRoundCaller) works end to end, not just each piece in isolation.
}
```

- [ ] **Step 2: Run tests to verify they pass**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.ai.DeadIglMidRoundCallTest"`
Expected: PASS. If the leakage test fails, the bug is almost certainly a stray read of live `RoundState`/`Player` positions somewhere in `buildView` or `MidRoundCaller` bypassing `RestrictedRoundView`'s belief-only contract — trace it there first, per `IGL-prework.md` §7.2's "forbidden reads impossible through its API" requirement.

- [ ] **Step 3: Run the before/after batch comparison for this phase's own change**

Same procedure as Task 23, Step 3 — before this phase's commits vs. after. **Expected diagnostic-pool impact: none** — the diagnostic pool's rounds don't exercise `CALLER_ISSUED` transitions or dead-IGL delivery paths any differently than before (this phase only widens *who* can receive an existing delivery, never adds a new delivery event), so hashes should match exactly unless a round in the diagnostic pool happens to have its designated IGL die, in which case a hash change is expected and should be traced to confirm it's *only* the newly-delivered comms, not an unrelated side effect.

- [ ] **Step 4: Surface findings**

Same rule as Task 23 — any unexpected hash movement or crash gets root-caused and surfaced to the user via `AskUserQuestion`, not silently patched.

- [ ] **Step 5: Commit**

```bash
git add engine/src/test/java/io/github/unofficialret3/cssim/engine/ai/DeadIglMidRoundCallTest.java
git commit -m "Add dead-IGL leakage and end-to-end mid-round call tests"
```

**Phase 5 complete.** A dead IGL's team keeps making real, evidence-based mid-round decisions instead of freezing on the round-start plan. Phase 6 makes all of this reachable from an actual match.

---

## Phase 6 — Pool switch, coverage batches, pilot tooling

### Task 26: `TemplatePoolAssembler` — every eligible template, instantiated for one map

**Files:**
- Create: `engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplatePoolAssembler.java`
- Test: `engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplatePoolAssemblerTest.java`

**Interfaces:**
- Consumes: `TemplateJson.load`, `TemplateInstantiator.instantiateStandalone`/`instantiateDefault`/`buildDerivedZoneMap` (Phase 3), `MapAnalysis` (Phase 1).
- Produces: `TemplatePoolAssembler.CATALOG` (the fixed seven template ids, each tagged with its side/`perSite`ness); `TemplatePoolAssembler.instantiateAll(MapAnalysis analysis, MapId mapId, String revision, Path templatesDir) -> List<GameplanPlan>`.

One reusable place for "every eligible template, instantiated as a round-start-selectable plan for this map" — needed by `batch.MatchInputs` (Task 27) and by any future consumer (the viewer, gate 4's tuning harness) without re-deriving the fixed template catalog each time.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TemplatePoolAssemblerTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));

    @Test
    void assemblesAtLeastOneTAndOneCtPlanForEveryRealMap() throws IOException {
        Path templatesDir = DATA_DIR.resolve("tactics/templates");
        for (String mapName : List.of("Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7")) {
            Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
            Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
            MapAnalysis analysis = MapAnalysisJson.loadStamped(analysisFile, mapFile);

            List<GameplanPlan> plans = TemplatePoolAssembler.instantiateAll(analysis, new MapId(mapName), "gate2-v1", templatesDir);

            assertTrue(plans.stream().anyMatch(p -> p.side() == Side.T), mapName + ": no T plan assembled");
            assertTrue(plans.stream().anyMatch(p -> p.side() == Side.CT), mapName + ": no CT plan assembled");
            assertTrue(plans.stream().anyMatch(p -> p.id().equals("t-default")), mapName + ": Default missing");
            // No duplicate plan ids within one map's assembled pool.
            assertEquals(plans.size(), plans.stream().map(GameplanPlan::id).distinct().count());
        }
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplatePoolAssemblerTest"`
Expected: compile failure.

- [ ] **Step 3: Implement `TemplatePoolAssembler`**

```java
package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Instantiates every eligible one of gate 2's fixed seven templates as a
 * round-start-selectable {@link GameplanPlan} for one map (roadmap gate 2, §7) —
 * the single place that knows the full template catalog, reused by {@code
 * batch.MatchInputs}' template-sourced pool entries and any future consumer.
 */
public final class TemplatePoolAssembler {

    /** One catalog entry: a template's id and whether it's per-site. */
    private record CatalogEntry(String templateId, boolean perSite) {
    }

    /** The fixed seven templates this plan's brainstorm decided on (roadmap gate 2, §1).
     *  {@code t-default} is handled separately ({@link TemplateInstantiator#instantiateDefault}),
     *  since it isn't a standalone instantiation. */
    private static final List<CatalogEntry> STANDALONE_CATALOG = List.of(
            new CatalogEntry("t-push", true), new CatalogEntry("t-split", true),
            new CatalogEntry("ct-heavy", true), new CatalogEntry("ct-heavy-mid", false),
            new CatalogEntry("ct-explore", true), new CatalogEntry("ct-retake", true));

    private TemplatePoolAssembler() {
    }

    /**
     * Instantiates every eligible template for one map.
     *
     * @param analysis    the map's analysis
     * @param mapId       the plans' map id
     * @param revision    the plans' content revision
     * @param templatesDir directory containing the seven bundled template JSON files
     * @return every eligible instantiated plan, T and CT together; always includes
     *         {@code t-default} if {@code t-default} itself is eligible
     * @throws NullPointerException  if any argument is null
     * @throws IllegalStateException if {@code t-default}, {@code t-push} or {@code
     *                                t-split} (needed to build Default) fails to load
     */
    public static List<GameplanPlan> instantiateAll(MapAnalysis analysis, MapId mapId, String revision, Path templatesDir) {
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(templatesDir, "templatesDir");

        List<GameplanPlan> result = new ArrayList<>();
        for (CatalogEntry entry : STANDALONE_CATALOG) {
            GameplanTemplate template = TemplateJson.load(templatesDir.resolve(entry.templateId() + ".json"));
            if (entry.perSite()) {
                for (ZoneId site : List.of(SiteCommitmentTracker.A_SITE, SiteCommitmentTracker.B_SITE)) {
                    if (isEligible(analysis, entry.templateId(), Optional.of(site.value()))) {
                        result.add(TemplateInstantiator.instantiateStandalone(template, analysis, Optional.of(site),
                                mapId, revision));
                    }
                }
            } else if (isEligible(analysis, entry.templateId(), Optional.empty())) {
                result.add(TemplateInstantiator.instantiateStandalone(template, analysis, Optional.empty(), mapId, revision));
            }
        }
        if (isEligible(analysis, "t-default", Optional.empty())) {
            GameplanTemplate defaultTemplate = TemplateJson.load(templatesDir.resolve("t-default.json"));
            GameplanTemplate pushTemplate = TemplateJson.load(templatesDir.resolve("t-push.json"));
            GameplanTemplate splitTemplate = TemplateJson.load(templatesDir.resolve("t-split.json"));
            result.add(TemplateInstantiator.instantiateDefault(defaultTemplate, pushTemplate, splitTemplate,
                    analysis, mapId, revision));
        }
        return result;
    }

    private static boolean isEligible(MapAnalysis analysis, String templateId, Optional<String> site) {
        return analysis.eligibility().stream()
                .anyMatch(e -> e.templateId().equals(templateId) && e.site().equals(site) && e.eligible());
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :engine:test --tests "io.github.unofficialret3.cssim.engine.tactics.TemplatePoolAssemblerTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/TemplatePoolAssembler.java \
        engine/src/test/java/io/github/unofficialret3/cssim/engine/tactics/TemplatePoolAssemblerTest.java
git commit -m "Add TemplatePoolAssembler: every eligible template instantiated for one map"
```

### Task 27: `MatchInputs` `tacticsSource: templates` support, and switching the active pool

**Files:**
- Read first: `batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchInputs.java` (already read in full during brainstorming — re-verify nothing changed)
- Modify: `batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchInputs.java`
- Modify: `data/match-pools/active-v1.json`
- Test: `batch/src/test/java/io/github/unofficialret3/cssim/batch/MatchInputsTemplatesPoolTest.java`

**Interfaces:**
- Consumes: `TemplatePoolAssembler.instantiateAll` (Task 26), `MapAnalysisJson.loadStamped` (Phase 1, Task 9), `TemplateInstantiator.buildDerivedZoneMap` (Phase 3, Task 15).
- Produces: a `"tacticsSource": {"kind": "templates"}` map-entry option, alongside the existing explicit `"tactics": [...]` list, in every `data/match-pools/*.json` file's per-map entries.

`MatchInputs.load`'s existing per-map loop (`fields(entry,"id","map","tactics")`, hard-requiring `"tactics"` as a `List`) needs to accept **either** the existing explicit list **or** the new template-sourced option — never both, never neither — and, for the template path, use the **derived-zone-augmented** map (not the plain remapped one) as the round's actual map, since instantiated slots target derived staging/entry zones that only exist on the augmented map.

- [ ] **Step 1: Write the failing test**

```java
package io.github.unofficialret3.cssim.batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MatchInputsTemplatesPoolTest {

    @Test
    void aPoolEntryWithTacticsSourceTemplatesLoadsAndValidates(@TempDir Path dir) throws IOException {
        // Build a minimal pool config pointing its single map slot's tactics at
        // {"kind":"templates"} instead of an explicit list, reusing one of the
        // bundled real maps (e.g. Map1.json, whose stamped analysis already exists
        // from Phase 1's Task 10) plus the bundled templates directory. Load it via
        // MatchInputs.load(path, 1) and assert the resulting FullMatchSetup's map
        // pool round has a non-empty RoundTactics with plans for both sides.
        //
        // Concretely: this reuses the same seven-slot pool schema MatchInputs.load
        // already requires (see MatchInputs.java's own "Veto requires seven
        // explicit map slots" check) - copy active-v1.json's existing structure,
        // replacing one slot's "tactics" list with "tacticsSource":{"kind":"templates"}.
    }

    @Test
    void tacticsSourceAndExplicitTacticsTogetherIsRejected(@TempDir Path dir) throws IOException {
        // A map entry with BOTH "tactics" and "tacticsSource" present must fail
        // MatchInputs.load with IllegalArgumentException (ambiguous configuration).
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :batch:test --tests "io.github.unofficialret3.cssim.batch.MatchInputsTemplatesPoolTest"`
Expected: compile failure or a behavioral failure once fixtures compile.

- [ ] **Step 3: Widen `MatchInputs.load`'s per-map field validation and branch on the tactics source**

Change:

```java
var entry=object(item); fields(entry,"id","map","tactics");
var mapData=object(JsonParser.parse(read(resolve(location,text(entry,"map")),bundled)));
String original=text(mapData,"mapId"), alias=text(entry,"id");
var remapped=remap(mapData,original,alias);
var map=GridMapLoader.load(JsonWriter.write(remapped));
if(!(entry.get("tactics") instanceof List<?> tacticPaths)) throw new IllegalArgumentException("Expected tactics list");
var plans=new ArrayList<Object>();
for(Object file:tacticPaths) {
    if(!(file instanceof String filename) || filename.isBlank())throw new IllegalArgumentException("Tactic paths must be strings");
    Object graph=JsonParser.parse(read(resolve(location,filename),bundled));
    if(!text(object(graph),"mapId").equals(original)) throw new IllegalArgumentException("Tactic targets another map");
    plans.add(remap(graph,original,alias));
}
var decoded=TacticsJson.decode(Map.of("plans",plans,"profiles",List.of()),map,roles);
var round=new Scenario(a,b,map,weapons,"ak_47",Side.T,weights,List.of(),decoded.plans()).toRoundSetup();
round.tactics().validate(round); MapReadiness.inspect(round); pool.add(round);
```

to (both fields optional individually, exactly one of the two required):

```java
var entry=object(item);
boolean hasTactics = entry.containsKey("tactics");
boolean hasTacticsSource = entry.containsKey("tacticsSource");
if (hasTactics == hasTacticsSource) {
    throw new IllegalArgumentException("Map entry must have exactly one of \"tactics\" or \"tacticsSource\"");
}
fields(entry, hasTactics ? new String[]{"id","map","tactics"} : new String[]{"id","map","tacticsSource"});
var mapDataRaw=object(JsonParser.parse(read(resolve(location,text(entry,"map")),bundled)));
String original=text(mapDataRaw,"mapId"), alias=text(entry,"id");
var remapped=remap(mapDataRaw,original,alias);
var baseMap=GridMapLoader.load(JsonWriter.write(remapped));

List<io.github.unofficialret3.cssim.engine.tactics.GameplanPlan> instantiatedPlans;
var map = baseMap;
if (hasTactics) {
    if(!(entry.get("tactics") instanceof List<?> tacticPaths)) throw new IllegalArgumentException("Expected tactics list");
    var plans=new ArrayList<Object>();
    for(Object file:tacticPaths) {
        if(!(file instanceof String filename) || filename.isBlank())throw new IllegalArgumentException("Tactic paths must be strings");
        Object graph=JsonParser.parse(read(resolve(location,filename),bundled));
        if(!text(object(graph),"mapId").equals(original)) throw new IllegalArgumentException("Tactic targets another map");
        plans.add(remap(graph,original,alias));
    }
    instantiatedPlans = TacticsJson.decode(Map.of("plans",plans,"profiles",List.of()),map,roles).plans();
} else {
    var tacticsSource = object(entry.get("tacticsSource"));
    fields(tacticsSource, "kind");
    if (!"templates".equals(tacticsSource.get("kind"))) {
        throw new IllegalArgumentException("Unsupported tacticsSource.kind: " + tacticsSource.get("kind"));
    }
    Path mapFilePath = java.nio.file.Path.of(resolve(location, text(entry, "map")));
    Path analysisFilePath = mapFilePath.resolveSibling("analysis").resolve(alias.equals(original) ? original + ".analysis.json" : original + ".analysis.json");
    var analysis = io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson.loadStamped(analysisFilePath, mapFilePath);
    map = baseMap.withDerivedZones(io.github.unofficialret3.cssim.engine.tactics.TemplateInstantiator.buildDerivedZoneMap(analysis));
    Path templatesDir = java.nio.file.Path.of(resolve(location, "tactics/templates")); // confirm this relative path against the real active-v1.json's own location during implementation
    instantiatedPlans = io.github.unofficialret3.cssim.engine.tactics.TemplatePoolAssembler.instantiateAll(
            analysis, map.mapId(), "gate2-v1", templatesDir);
}
var decoded = new io.github.unofficialret3.cssim.engine.tactics.RoundTactics(instantiatedPlans, Map.of(), Optional.empty(), roles);
for (var plan : instantiatedPlans) {
    io.github.unofficialret3.cssim.engine.tactics.RoundTactics.validateCoordination(plan);
}
var round=new Scenario(a,b,map,weapons,"ak_47",Side.T,weights,List.of(),decoded.plans()).toRoundSetup();
round.tactics().validate(round); MapReadiness.inspect(round); pool.add(round);
```

**Before finalizing this step**, confirm two things the sketch above leaves open, since they depend on exact bundled-resource path conventions this task's author must verify rather than assume: (a) whether `resolve(location, ...)`'s existing relative-path convention also works correctly for **bundled** (`bundled=true`, classpath-resource) pools, since `MapAnalysisJson.loadStamped` and `TemplateJson.load` both take a `java.nio.file.Path`, not a classpath resource stream — the active pool is loaded as a bundled resource (`location` starting with `/match-pools/active-v1.json`), so the analysis/template files may need to be read via `MatchInputs`' own existing `read(path, bundled)` helper and passed as in-memory strings/streams instead, mirroring how map/tactics content is already read in the `hasTactics` branch, rather than opened as filesystem `Path`s directly; (b) whether `RoundTactics.validateCoordination` is `public` (confirmed usable from `batch`) or needs widening (it was called from `TacticsJson`, same `engine.tactics` package — check its modifier before assuming `batch` can call it, and widen to `public` if not, matching this plan's established pattern for cross-package reuse).

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :batch:test --tests "io.github.unofficialret3.cssim.batch.MatchInputsTemplatesPoolTest"`
Expected: PASS.

- [ ] **Step 5: Run the full existing `batch` test suite to confirm the explicit-`"tactics"` path (diagnostic pool, any other existing pool file) is unaffected**

Run: `./gradlew :batch:test`
Expected: PASS, unchanged existing counts plus new tests.

- [ ] **Step 6: Switch `data/match-pools/active-v1.json` to `tacticsSource: templates`**

Replace each of the seven map entries' `"tactics": [...]` (Map1's six-file list, Maps 2–7's empty lists) with `"tacticsSource": {"kind": "templates"}`. Update the pool's own `"name"` field, which currently reads `"Active pool — Map1–Map7 (map/tactic review pending)"` — that review is now closed (gate 1, commit `f1b2fee`) and the tactics are no longer hand-authored, so rename it to reflect gate 2's actual state, e.g. `"Active pool — Map1–Map7 (templated tactics)"`.

- [ ] **Step 7: Run a real load of the switched active pool**

Run: `./gradlew :batch:run --args="--config active --series 1"` (confirm exact CLI usage against `batch.Main` first)
Expected: loads without error, all seven maps produce a valid `RoundSetup` with non-empty `RoundTactics` for both sides.

- [ ] **Step 8: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchInputs.java \
        engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/RoundTactics.java \
        data/match-pools/active-v1.json \
        batch/src/test/java/io/github/unofficialret3/cssim/batch/MatchInputsTemplatesPoolTest.java
git commit -m "Switch the active Map1-Map7 pool to templated tactics"
```

### Task 28: Per-map/site/side coverage batches

**Files:**
- Read first: `batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchExport.java` (its written series output format — plant/defuse events, which `GameplanPlan` id a round selected — is the data source this task reports against; do not invent a parallel reporting mechanism if this already records what's needed)
- Create: `batch/src/main/java/io/github/unofficialret3/cssim/batch/TacticCoverageReport.java` (or extend an existing reporting class, if Step 1's reading finds one already close to this shape)
- Test/output: a real batch run's artifacts, reviewed by hand plus an automated coverage assertion

**Interfaces:**
- Consumes: `batch match --config active` output (`MatchExport`'s per-series artifacts).
- Produces: gate 2's own stated exit evidence — "readable round logs plus actual playback for each map/site/side," and "plans that load but never plant or release utility are not sufficient coverage" (`THROUGH-J-COMPLETION.md` gate 2).

- [ ] **Step 1: Read `MatchExport.java` and identify how to attribute a round to the `GameplanPlan` id(s) each side used**

Every round's tactic selection is already recorded somewhere in the event stream (`TacticEvent.Kind.SELECTED` at minimum, per `core/TacticEvent.java`'s existing `Kind` enum seen during brainstorming) or in `MatchExport`'s own summary/replay output. Confirm which, before writing any reporting code.

- [ ] **Step 2: Run a real coverage batch**

Run: `./gradlew :batch:run --args="match --config active --best-of 3 --n 200 --seed 1 --out build/gate2-coverage"` (confirm the exact working command against `MatchCli`'s own `--help` text first; 200 series is a starting budget, not a fixed requirement — increase it if the first pass leaves a map/site/side combination unobserved).

- [ ] **Step 3: Build and run `TacticCoverageReport`**

Write a small report (batch-module, reusing `MatchExport`'s output format from Step 1) that, per map, tabulates: every plan id that was ever selected; for each T plan, whether it ever reached a plant; for each CT plan (including retake), whether it ever reached a defuse or successfully prevented a plant; for `t-default`, which follow-up calls were actually issued (`CALL_ISSUED`/`CALL_DELIVERED` `TacticEvent`s, already emitted unchanged by `issueCall`/`deliverPendingCalls`) and their rough distribution across personalities if multiple `IglProfile`s were exercised.

- [ ] **Step 4: Verify coverage and apply the retake gate**

For every map, confirm every template the map's `MapAnalysis.eligibility()` marked eligible was actually selected at least once across the batch (if not, the batch budget from Step 2 was too small — increase `--n` and rerun, don't just report a gap). For every retake-eligible map/site, confirm at least one round reached `retake-execute` and, separately, tally successful defuses among those.

**Apply the retake gate from the design doc §1/§8**: if **zero** retakes succeed across **every** map/site where retake is eligible, that blocks gate 2 — surface it to the user via `AskUserQuestion` with the coverage numbers, rather than deciding unilaterally whether to proceed. Anything short of a total failure (some retakes succeed, even if the rate looks low relative to the known ~2/467 diagnostic-pool defuse rate) is expected and stays gate 4's root-cause work, not this task's.

- [ ] **Step 5: Human review checkpoint**

Play back at least one round per map/site/side combination in the viewer (or via replay), confirming readable tactic behavior — this is gate 2's "actual playback for each map/site/side" exit evidence. Record which combinations were reviewed.

- [ ] **Step 6: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/TacticCoverageReport.java
git commit -m "Add tactic coverage reporting and run it against the templated active pool"
```

### Task 29: Tuning harness and payoff-matrix generator — labeled pilot only

**Files:**
- Create: `batch/src/main/java/io/github/unofficialret3/cssim/batch/TacticTuningHarness.java`
- Create: `batch/src/main/java/io/github/unofficialret3/cssim/batch/PayoffMatrixGenerator.java`

**Interfaces:**
- Consumes: `MidRoundWeights` (Phase 4's explicit knob set), the template parameters' analysis-derived defaults (Phase 3, `TemplateSlotGroup`/timings), `batch match` outcomes.
- Produces: a labeled pilot run only — **its results are not promoted into shipped content by this task**. This is the design doc §8/§9's explicit scope boundary: the harness and generator get *built* in gate 2, so gate 4 doesn't start from zero, but gate 4's own pre-declared, frozen-content protocol is what actually authorizes using their output.

- [ ] **Step 1: Implement a minimal parameter sweep over `MidRoundWeights`**

A small CLI/class that runs `batch match` across a handful of `MidRoundWeights` variants (e.g. different `marginToCall`/`minForcedCallTicks` values) and reports win-rate/plant-rate deltas per variant, reusing `batch.Main`'s existing `--sweep`-style comparison plumbing (Step 1: read how `--sweep`/`--compare-a` already work in `Main.java` before building a parallel mechanism).

- [ ] **Step 2: Implement a T-tactic × CT-setup payoff-matrix generator**

For one map, run enough series with each T round-start choice forced against each CT round-start choice (reusing whatever existing "force a specific tactic" test seam `ScenarioGameplanRecommendationTest`/similar already use — read it first) and tabulate win rate per (T tactic, CT setup) cell.

- [ ] **Step 3: Run both once, on one map, as an explicitly labeled pilot**

Run: `./gradlew :batch:run --args="..."` (finalized command depends on Steps 1–2's actual CLI shape). Label the output directory/report clearly (e.g. `build/gate2-tuning-pilot/`) and do **not** copy any of its numbers into `data/ai/igl-caller-weights.json`, any template's `parameters` defaults, or any other shipped content — that promotion is gate 4's job, under gate 4's own frozen-content/pre-declared protocol, not this task's.

- [ ] **Step 4: Commit**

```bash
git add batch/src/main/java/io/github/unofficialret3/cssim/batch/TacticTuningHarness.java \
        batch/src/main/java/io/github/unofficialret3/cssim/batch/PayoffMatrixGenerator.java
git commit -m "Add gate 4's tuning harness and payoff-matrix generator (pilot only, not promoted)"
```

### Task 30: Close gate 2 in `THROUGH-J-COMPLETION.md`

**Files:**
- Modify: `docs/j/THROUGH-J-COMPLETION.md`

**Interfaces:**
- None — documentation only, matching the style already established when gate 1 was closed (commit `f1b2fee`).

- [ ] **Step 1: Update gate 2's checkboxes and exit evidence**

Check off gate 2's four bullets (author map-specific T/CT plans; provide actual T executes for both sites; check dead-caller/interrupted-slot/utility-readiness fallbacks; observe authored plans on the active maps), each with a one-line evidence pointer: the analyzer/template/instantiator commits (Phases 1–3), the coverage batch and its retake-gate result (Task 28), and the human playback review (Task 28, Step 5). Follow gate 1's own closure entry (`f1b2fee`) for exact formatting/tone.

- [ ] **Step 2: Update the "Next work" section**

Gate 2 is closed; gate 3 (rule/effect evidence gates) is next, per the existing "Start with gates 1–2. Then... run gates 3–5" ordering — update the pointer accordingly.

- [ ] **Step 3: Commit**

```bash
git add docs/j/THROUGH-J-COMPLETION.md
git commit -m "Close gate 2: templated tactical library, scored mid-round IGL, dead-IGL calling"
```

**Phase 6 complete. Gate 2 complete.**
