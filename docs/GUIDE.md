# CSManager game and simulator guide

[Project overview](../README.md) · [Documentation index](README.md) · [Decision log](../DECISIONS.md)

Run commands from the repository root with JDK 25. For Windows PowerShell, replace `./gradlew` with `.\gradlew.bat`. The desktop tools require a graphical session.

- [Career mode](#career-mode)
- [Live round debugger](#live-round-debugger)
- [Full matches and series](#full-matches-and-series)
- [Spatial AI diagnostics](#spatial-ai-diagnostics)
- [Full-match verification](#full-match-verification)
- [Batch statistics and sweeps](#batch-statistics-and-sweeps)

## Career mode

* **World:** 50 fixed-name clubs in five tiers; every player has a first name, family name and a
  gamertag drawn from several style families (sharp, mythic, tech, playful, rare name hybrids).
* **Season:** 26 weeks with standard, big and Major tournaments, invitations, group and knockout
  stages. A bracket card on the Dashboard follows the tournament you are in.
* **Matches:** play your series in Control, Watch or Instant mode. The game opens the
  match report at the end of each series (scoreboards, map veto and sides). Past matches are
  clickable from the Dashboard. Set map-veto preferences (always ban, prefer to pick) under
  Club › Map veto; they drive your automatic vetoes.
* **Squad and players:** contracts, free agents, transfers, loans and selling your own players at
  an asking fee. Every player has a profile page (skills, potential, contract, all series with
  statistics, titles) reachable by double-click from squad, transfers, club and reports.
* **Training:** a guided two-step weekly plan (split five slots, then choose each player's focus),
  with current values, load and morale, a last-week summary and a detailed log. Four named coaches
  can be hired; the headquarters training facility improves development.
* **Scouting and potential:** scouting orders narrow the estimate of other players' skills and of
  their potential, which is shown in the transfer lists and the scouting reports.
* **Finances and board:** wages, loans, severance, board goals with cash bonuses, a history
  database and an opponent report.
* **Saves:** SQLite savegames with autosave.

Planning history is in [roadmap2manager.md](../roadmap2manager.md); design history and evidence are
indexed in [docs/README.md](README.md) (including the [UI overhaul](manager/UI-OVERHAUL.md)).

### Start a career

```sh
./gradlew :viewer:managerRun
```

The first window offers saved careers (autosaved to
`~/.cssim/careers.db`) or a new career: pick a world seed and a club. Then play from the
**Dashboard** — it shows what happens next and lets you play your series in **Control** (you decide
veto, side, buy and tactics), **Watch** or **Instant** mode; the **Continue** button in the top bar
always names the next step. Pages: Squad, Training, Transfers, Club (contracts, scouting,
headquarters, map veto), Finances, Competition, Inbox, Player, Reports.

* `./gradlew :viewer:managerRun -PmatchPool=diagnostic` uses the shorter diagnostic match pool (faster series).
* `./gradlew :persistence:run` starts `CareerCli`, which plays a whole career headlessly (`--threads` for parallel series; see the manager README).
* `./gradlew :viewer:uiShots -PuiShotsDir=<folder>` writes a PNG of every manager page (add `-PuiShotsPlay=8` to play real series first).
* Real-window checks: `./gradlew :viewer:largeWorldDesktopSmokeCheck` and `:viewer:managerDesktopSmokeCheck`.
* Full verification: `./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc`.

Module overview and rules: [manager/README.md](../manager/README.md).

### Capture screenshots

The screenshot tools open real JavaFX windows and save PNGs automatically. Run them from the repository root on a graphical desktop with JDK 25.

```sh
./gradlew :viewer:uiShots -PuiShotsProfile
./gradlew :viewer:uiShots -PuiShotsMatch
```

Look in `viewer/build/ui-shots/`. The first run captures the manager pages, plays a series and opens the player profile and [match report](screenshots/series.png). The second captures the match window and map veto. Both use a temporary career with seed 7 and the shorter diagnostic map pool. The commands reuse filenames, so copy any captures you want to keep before repeating a run.

## Live round debugger

Run `./gradlew :viewer:run`.
The bundled `arena_01` opens with an IGL recommendation for each side, then pauses
at tick zero in a real 5v5 round. Suggestions are preselected; choose another plan or
continue. **Auto-accept IGL suggestions** skips subsequent choice dialogs. Full
phase graphs and utility requests execute through the same Engine path as batch and
replay. **Next round** carries observed opponent site tendencies; **Reset** repeats
the initial round without carrying new observations.

- **Play / Pause**, **Step**, **Speed** (0.25–8×), and **Reset** control live playback.
  Completion pauses automatically; Reset replays the same setup and seed.
- Choose **Map** and **Weapon** from dropdowns, then **Load round**. The map menu
  includes every `data/maps/*.json` file (including `Map1`), packaged automatically
  on the next build/run. Weapon choices include the complete catalog and apply to all
  players. **Open map…** adds an external JSON file to the map menu.
  Reset retains the loaded map, weapon and seed.
- Choose **Peek & retreat**, then **Load round**, to watch A1 take damage and back into
  cover. Choose **Support swing** to watch A2 join A1's ongoing fight against B1.
  These are scripted movement demonstrations on `combat_lab`, using the real combat
  scheduler and fixed baseline attributes (Consistency 100). Labs lock the map and
  default to shared Glock-18s; another weapon can be selected for experiments.
  Seed 42 with Glock-18 is the verified demonstration. Returning to Standard round
  restores its previous map/weapon selections.
- CT and T lists appear side by side with every player's name, in-hand weapon, HP,
  death status and combat phase/target.
  Select a row or observer to inspect the player's zone and directional sightlines.
  Dead players remain as crosses at their death positions, without facing or vision markers.
- Pan the map and use **Map zoom** for larger maps. Dark cells are walls;
  hatched walkable cells block sight. Facing and 90° cones follow the actual round AI.
  Cone wedges are short angular guides, not range limits or wall-clipped visibility.
- **Combat (ground truth)** shows a dashed line to each active target: gold for
  reacting, violet for aiming, red for firing cadence. The roster/inspector countdown
  is the time until the next phase boundary or hit. Bright solid lines mark hits from
  the last 200 ms; these are historical traces, not current sightlines.
- The event log shows target acquisition, sight loss, firing, damage, deaths, trades,
  plants and the outcome in emission order. Combat activity includes within-tick time.
- **Player inspector > Perspective** switches between **Ground Truth** (actual
  positions/health) and **Belief** (roadmap E5): pick an observer, then Belief mode
  fades every enemy to a small dim dot at their *true* position and instead draws a
  glowing marker at the zone that observer currently believes each enemy occupies —
  faded by how much the belief has decayed. The inspector panel lists, per enemy, the
  believed zone, source (`SIGHT`/`SOUND`/`DEATH_INFO`/`COMM`), age and confidence, and
  names the actual zone whenever it disagrees with the belief — the concrete "p3
  suspects an enemy on A who has long been on B" case the roadmap names as E5's DoD.
  Teammates and the observer itself always render as ground truth; only enemies are
  subject to belief.

This is a ground-truth debugger with one perception overlay (E5's belief perspective).
Standard viewer rounds default to a shared AK-47; combat labs default to Glock-18s.
Both use the selected catalog weapon for every player after Load round.
This debugger mode has no inventory or weapon switching.
The display reports the shared weapon used in this mode. The headless engine also supports [fixed-side economic rounds](j/J-04-review.md).
Full regulation matches and series are available in the separate full-match window below.
Team lists are part of live viewing only; the batch workbench is unchanged.

Combat progresses over simulation time: players can move out of sight, retain wounds,
and join fights before a teammate dies. Each player has one target and one shared
weapon cooldown. Death cancels pending fire; there is no preselected duel winner or
instant trade chain. Direct fire needs sight at the time of the hit. Movement/geometry
updates every 100 ms, with firing ordered analytically within that interval. See the [engine roadmap](../roadmap.md) for the development history of combat and movement.

Live and batch execution share `RoundSimulator.advanceOneTick()`. No replay frames
are stored, and playback speed never changes simulation time or RNG consumption.
Headless parity tests compare complete live and batch event hashes on both bundled maps.

Run `./gradlew test` for regression tests, or `./gradlew :viewer:desktopSmokeCheck`
to open a temporary window and verify rosters, Play/Pause/Step, speed, Reset, and the
belief perspective toggle, plus both combat demonstrations.
Use `-PviewerSnapshot=/tmp/combat-viewer.png` with that task to capture the [support view](screenshots/support-swing.png).

## Full matches and series

Run `./gradlew :viewer:matchRun`, or select **Open full match** in the round debugger.
Choose BO1/3/5 and seed, then **New match**. You control persistent team A: veto maps,
choose a starting side, edit purchases (including gifts), and select tactics. The other
team uses cached recommendations. **Auto** accepts both teams' defaults; Live, 10×,
Fast and Instant change only how many ticks the consumer drains. Manual choices pause
all speeds. Own money and equipment are visible; the optional omniscient map is labeled
as debug. Completed series display player statistics and the project rating.

**Save replay** works at a pending decision or series completion. **Load replay** and
**Replay this series** reconstruct accepted choices at the selected speed. A saved
prefix stops at its boundary and can be resumed interactively. **Reset** reconstructs
the original setup and seed (or restarts a loaded replay).

The active default pool is **Map1–Map7**. The maps were reviewed and frozen on
2026-09-25 (content hashes are in [THROUGH-J-COMPLETION.md](j/THROUGH-J-COMPLETION.md)),
and each map's T/CT tactics are instantiated from templates against that map's analyzed
geometry. The spatial AI (scored positions, risk-aware routes, route-aware facing)
reached implementation readiness on 2026-09-29. Gate 4 was accepted with limitations
and Gate 5 closed locally on 2026-10-10; Gate 6 human play-feel review remains open.
The historical diagnostic pool remains available with `--config diagnostic` or
`./gradlew :viewer:matchRun -PmatchPool=diagnostic`. Pool configuration is documented in
[data/match-pools/README.md](../data/match-pools/README.md). The complete remaining
[A–J closure checklist](j/THROUGH-J-COMPLETION.md) includes older calibration gates.

```sh
./gradlew :batch:installDist
batch/build/install/batch/bin/batch match --best-of 3 --seed 42 --out generated/series-42
batch/build/install/batch/bin/batch match --replay generated/series-42/series-0001/replay.json --budget 1 --out generated/replay-42
```

Output includes replay, final statistics, economy, rounds, encounter timings and map
readiness diagnostics. See [batch usage](../batch/README.md) and the
[J-10 review and limitations](j/J-10-review.md). Run the real desktop check with
`./gradlew :viewer:matchDesktopSmokeCheck`.

## Spatial AI diagnostics

In the full-match window, tick **Spatial diagnostics (debug)** to see each player's
current action, destination, route preview, facing and attention anchor and, where
available, the scored destination candidates and route/attention explanations. It is
read-only: reading it never changes events, replays or the RNG stream (covered by
tests). It is hidden by default.

Every map has a stamped static atlas under `data/maps/analysis/spatial/*.spatial.json`
(cell connectivity, directional exposure, objective distances). After changing a map in
`data/maps` or the atlas computer, regenerate them with
`./gradlew :tools:regenerateSpatialAtlas`. A supplied artifact whose geometry stamp does
not match its map is rejected at load and never recomputed silently; a custom map
without an artifact is reconstructed deterministically. The performance and memory
protocol and its evidence are in [docs/j/spatial-2-1](j/spatial-2-1/task-6-allocation/README.md);
the checklist and open items are in [THROUGH-J-COMPLETION.md](j/THROUGH-J-COMPLETION.md) §2.1.

## Full-match verification

After `./gradlew :batch:installDist`, run
`python3 -m tools.refstats.run_match_acceptance /tmp/j11-fresh` from the repository root.
This freezes the executable, runs 20 diagnostic BO3s, compares serial/parallel/replay
results and independently reconciles raw events in Python. It leaves authored maps
untouched. [J-11 review](j/J-11-review.md) records the checks and remaining
cross-platform, custom-map and calibration gates.

## Batch statistics and sweeps

Open the visual workbench with `./gradlew :viewer:batchRun`. It starts idle with a
batch size of 10; adjust **Rounds / point**, choose inputs and press **Run**.
It includes win-rate confidence curves, duration histograms, player stats and CSV export.

For the CLI: `./gradlew :batch:run --args='--n 10 --seed 42 --out generated/rounds.csv'`.
One sample in this original mode is one independent 5v5 round; use `match` for full series.
See [batch/README.md](../batch/README.md) for roster formats, sweeps, precise metric
definitions and current simulation limits. Use `--demo` for the original C5 text log.
