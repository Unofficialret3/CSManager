# Task 1 baseline failure traces

Captured from the already-frozen baseline replays under `docs/j/spatial-2-1/baseline/`
(seeds 210100–210107, source HEAD `9f78e2a`, see `baseline-source-content.json`), using
a temporary read-only scan (not committed — `SpatialDiagnostics.text()`/`Engine
.spatialSnapshots()` applied to paced replay playback, no engine behavior touched) to
locate real, reproducible examples of the gaps §2.1 exists to close. Every trace below
cites its replay file, tick and player IDs so it can be reproduced by replaying the same
file and calling `engine.spatialSnapshots()` at the cited tick. These are honestly
*before* examples — later §2.1 slices (C–E) are expected to change or fix them, not this
task, which only adds the read-only diagnostic accessors used to observe them.

## 1. No post-plant repositioning (retake/post-plant gap)

- **Replay:** `docs/j/spatial-2-1/baseline/Map1-BO1.replay.json` (seed 210100, Map1)
- **Round:** round index 1 (second round of the BO1)
- **Plant:** tick 814, site `B_SITE`, planter player 1 (T)
- **Round end:** tick 1214, `RoundOutcome[winner=T, reason=BOMB_EXPLODED]`
- **Players:** CT players 6, 7, 8 (all `Hold[zone=B_SITE]`)

At tick 819 (5 ticks after the plant) players 6/7/8 are at positions `(784,528)`,
`(784,464)`, `(784,496)` respectively, all still `Hold[zone=B_SITE]`. At tick 864 (45
ticks / 4.5s after the plant) **all three are at the exact same positions and facings**
— `SpatialSnapshot.route()` is empty and `destination()` is `none` for all three the
whole time. None of them attempted to retake a covered angle, fall back, or otherwise
react to the live plant; the round was lost to the bomb timer without any CT movement
at all after the plant. This is the concrete, reproducible shape of the documented gap
in `docs/j/THROUGH-J-COMPLETION.md` §2 ("CT retake positioning is functionally present
but qualitatively poor") — here it's not even a positioning problem, it's a total
absence of a post-plant reaction for players already on-site when the plant lands.
Reproduce: `MatchSession.replay(...)`, advance tick-by-tick, call
`engine.spatialSnapshots()` at ticks 819 and 864 and diff players 6/7/8.

## 2. Poor facing — killed with a direct 180° back turn

- **Replay:** `docs/j/spatial-2-1/baseline/Map5-BO1.replay.json` (seed 210104, Map5)
- **Round:** round index 18
- **Kill:** tick 12670, killer player 9 (T), victim player 5 (CT), not a trade
- **Snapshot:** tick 12671 (one tick after the kill)

Victim (player 5) is at `Position[x=3280.0, y=2000.0]`, `action=Hold[zone=A_SITE]`,
`facingDegrees=0.0` (due east). Killer (player 9) is at `Position[x=3152.0,
y=2000.0]` — due **west** of the victim, same y. The bearing from victim to killer is
exactly 180°, i.e. the victim was facing directly *away* from the killer at the moment
of death, with no belief/attention update ever turning them toward the approaching
threat. `KnowledgeBasedFacing`'s target-tracking only engages once a target is actually
seen (`combatStatusOf`/`canSee`); here the geometry-based fallback facing never turned
this Hold player toward the correct approach in time. Reproduce: replay the file,
advance to tick 12670–12671, read `spatialSnapshots()` for players 5 and 9 and compute
the bearing between their positions vs. player 5's `facingDegrees()`.

(This was the single largest facing/kill-bearing mismatch found across a sweep of all
eight baseline replays' recorded kills — several other kills also show an exact 180°
mismatch, e.g. `Map7-BO1.replay.json` round 27 tick 18350 killer=1/victim=6 and round 13
tick 9212 killer=6/victim=4, and `Map3-BO1.replay.json` round 19 tick 14050
killer=3/victim=6 — this is a repeated pattern, not a one-off.)

## 3. Route selection has no exposure/risk awareness yet (pre-Task-D baseline)

- **Replay:** `docs/j/spatial-2-1/baseline/Map1-BO1.replay.json` (seed 210100, Map1)
- **Round:** round index 0
- **Plant:** tick 204, site `A_SITE`
- **Snapshot:** tick 254, players 6 and 7 (CT), `action=Rotate[zone=A_SITE]`

Both players' `route()` (bounded to `SpatialSnapshot.MAX_ROUTE_CELLS`) shows an
~85-waypoint path from B_SITE toward A_SITE that crosses open connector geometry
(e.g. player 6's route runs straight along `y=28`/`y=29` for over a dozen cells before
turning). `candidates()` is empty (as documented — this slice doesn't populate
candidate scoring yet) and the route itself is the plain shortest A* path: today's
route policy has no notion of directional exposure, corridor risk or a safer/longer
alternative — exactly the gap roadmap 2.1 §D ("Route policy and execution") exists to
close. Reproduce: replay the file, advance to tick 254, read `spatialSnapshots()` for
players 6/7 and inspect `route()`.

## 4. Exposed/no-reservation retreat under live combat pressure

- **Replay:** `docs/j/spatial-2-1/baseline/Map4-BO1.replay.json` (seed 210103, Map4)
- **Round:** round index 2
- **Plant:** tick 1281, site `B_SITE`
- **Snapshot:** tick 1286 (5 ticks after plant)

By tick 1286, four of five CT players (6, 8, 9, 10) are already dead and the sole
survivor (player 7, `Hold[zone=A_SITE]`) is mid-route away from the fight
(`destination=GridPosition[x=73,y=44]`), while two of the dead players' last committed
actions were `Trade[zone=A_B_CON]` and `Fallback[zone=CT_SPAWN]` — a `Fallback` route of
37 waypoints planned from deep in B_SITE call the whole way back to CT spawn, i.e. the
"safe" destination was the farthest possible point rather than a nearer covered
position, and the player died en route. This is the same underlying gap as trace 3
(destination/route selection has no exposure- or distance-aware alternative yet, and no
teammate/support scoring), observed here on a losing elimination round rather than a
clean post-plant scenario. Reproduce: replay the file, advance to tick 1281–1286, read
`spatialSnapshots()` for all ten players.

## Notes on method

- All four traces are drawn from the untouched baseline replays already frozen before
  this task's diagnostic accessors existed; nothing about engine behavior was changed to
  produce them — only observed via the same replay+advance API every other consumer
  uses, with `Engine.spatialSnapshots()`/`SpatialDiagnostics.text()` reading state that
  was already there.
- No cherry-picking beyond choosing which real, reproducible ticks to cite: trace 2's
  angle-mismatch search swept every recorded `Kill` event across all eight baseline
  replays (989 kills total) and reports the worst case plus three corroborating repeats.
- These are not exhaustive — a full behavioral acceptance sweep belongs to §2.1-F, not
  this task.
