# CSManager
a try to build a better game for me which fixes things that annoy me

## Live round debugger

Run `./gradlew :viewer:run` (Java 25 and a graphical desktop required).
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
There is no inventory or weapon switching.
The display reports that actual weapon; primary + pistol slots and active-weapon changes
need a separate engine feature. The headless engine also supports [fixed-side economic rounds](docs/j/J-04-review.md).
Full regulation matches and series remain later roadmap work.
Team lists are part of live viewing only; the batch workbench is unchanged.

Combat progresses over simulation time: players can move out of sight, retain wounds,
and join fights before a teammate dies. Each player has one target and one shared
weapon cooldown. Death cancels pending fire; there is no preselected duel winner or
instant trade chain. Direct fire needs sight at the time of the hit. Movement/geometry
updates every 100 ms, with firing ordered analytically within that interval. Smoke
spam and intelligent retreat/turning decisions remain H and F1 respectively.

Live and batch execution share `RoundSimulator.advanceOneTick()`. No replay frames
are stored, and playback speed never changes simulation time or RNG consumption.
Headless parity tests compare complete live and batch event hashes on both bundled maps.

Run `./gradlew test` for regression tests, or `./gradlew :viewer:desktopSmokeCheck`
to open a temporary window and verify rosters, Play/Pause/Step, speed, Reset, and the
belief perspective toggle, plus both combat demonstrations.
Use `-PviewerSnapshot=/tmp/combat-viewer.png` with that task to capture the support view.

## Batch statistics and sweeps (D1–D4)

Open the visual workbench with `./gradlew :viewer:batchRun`. It starts idle with a
batch size of 10; adjust **Rounds / point**, choose inputs and press **Run**.
It includes win-rate confidence curves, duration histograms, player stats and CSV export.

For the CLI: `./gradlew :batch:run --args='--n 10 --seed 42 --out generated/rounds.csv'`.
One sample is one independent 5v5 round; full matches remain Block J.
See [batch/README.md](batch/README.md) for roster formats, sweeps, precise metric
definitions and current simulation limits. Use `--demo` for the original C5 text log.
