# CSManager
a try to build a better game for me which fixes things that annoy me

## Live round debugger

Run `./gradlew :viewer:run` (Java 25 and a graphical desktop required).
The bundled `arena_01` opens paused at tick zero in a real 5v5 round.

- **Play / Pause**, **Step**, **Speed** (0.25–8×), and **Reset** control live playback.
  Completion pauses automatically; Reset replays the same setup and seed.
- **Load round** accepts a bundled map ID (`arena_01`, `control_01`) or JSON path and a seed.
- CT and T lists show every player's roster name, in-hand weapon, HP and death status.
  Select a row or observer to inspect the player's zone and directional sightlines.
  Dead players remain as crosses at their death positions, without facing or vision markers.
- Pan the map and use **Map zoom** for larger maps. Dark cells are walls;
  hatched walkable cells block sight. Facing and 90° cones follow the actual round AI.
  Cone wedges are short angular guides, not range limits or wall-clipped visibility.
- The event log shows damage, kills, trades, plants and the outcome in emission order.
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
The current simulator uses one shared AK-47 for everyone, without inventory or switching.
The display reports that actual weapon; primary + pistol slots and active-weapon changes
need a separate engine feature. Full matches and economy remain later roadmap work.
Team lists are part of live viewing only; the batch workbench is unchanged.

Live and batch execution share `RoundSimulator.advanceOneTick()`. No replay frames
are stored, and playback speed never changes simulation time or RNG consumption.
Headless parity tests compare complete live and batch event hashes on both bundled maps.

Run `./gradlew test` for regression tests, or `./gradlew :viewer:desktopSmokeCheck`
to open a temporary window and verify rosters, Play/Pause/Step, speed, Reset, and the
belief perspective toggle.

## Batch statistics and sweeps (D1–D4)

Open the visual workbench with `./gradlew :viewer:batchRun`. It starts idle with a
batch size of 10; adjust **Rounds / point**, choose inputs and press **Run**.
It includes win-rate confidence curves, duration histograms, player stats and CSV export.

For the CLI: `./gradlew :batch:run --args='--n 10 --seed 42 --out generated/rounds.csv'`.
One sample is one independent 5v5 round; full matches remain Block J.
See [batch/README.md](batch/README.md) for roster formats, sweeps, precise metric
definitions and current simulation limits. Use `--demo` for the original C5 text log.
