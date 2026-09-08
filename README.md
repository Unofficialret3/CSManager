# CSManager
a try to build a better game for me which fixes things that annoy me

## B6/B7 debug viewer

Run `./gradlew :viewer:run` (Java 25 and a graphical desktop required).
The bundled `arena_01` opens paused with ten labelled patrol points.

- **Play / Pause** controls playback; **Step** pauses and advances exactly one 100 ms tick.
- **Speed** changes playback cadence from 0.25× to 8×; **Reset** returns to tick zero.
- Zone colors match the legend. Dark cells are walls; hatched cells block sight but remain walkable.
- **Visible targets** shows cone-filtered grid visibility. Select **p0–p9** to see that observer's outgoing lines and visible-player list.

This is a fixed-route spatial demo using the engine's A*, movement, tick events and
LOS utilities — a scripted patrol, not a real `RoundSimulator` round. Vision here means
sight cone plus unobstructed grid LOS, without a distance limit. The engine itself now
has real sound and belief state (`engine.perception`, roadmap E1/E2), but this demo
doesn't consume them — wiring a live round's belief state into a viewer ("Ground Truth"
vs. "what p3 believes") is E5, not yet built. The demo adapter lives in `viewer`, ready
to be replaced by player-event consumption later. No frames are saved, and playback
controls never change the engine timestep.

Run `./gradlew build` for the headless tests and distribution build. For a desktop
smoke check: Step once (tick 1), Play then Pause (tick stays fixed), change speed and
resume, select an observer, toggle visible targets and cones, and Reset (tick 0 and initial positions).

`./gradlew :viewer:desktopSmokeCheck` opens a temporary window and automatically
checks Play/Pause/Step, a speed change, and Reset. Run it on a graphical desktop;
it is deliberately separate from the headless build.

B7 adds a **Field of view** slider (30–180°, default 90°) and a **Sight cones**
toggle. White markers show facing; the scripted gaze turns every 40 ticks independently
of movement. Select one observer to inspect its cone and visible-target list. Cone
wedges are shortened angle guides, not sight range or wall-clipped visibility areas.
Targets behind the observer are unseen even through open space. Awareness and surprise
exist in the real engine pipeline now (C3's reaction-time model, E1/E2's belief state)
but not in this scripted demo; AI look targets and turn timing belong to F1.


## Batch statistics and sweeps (D1–D4)

Open the visual workbench with `./gradlew :viewer:batchRun`. It starts idle with a
batch size of 10; adjust **Rounds / point**, choose inputs and press **Run**.
It includes win-rate confidence curves, duration histograms, player stats and CSV export.

For the CLI: `./gradlew :batch:run --args='--n 10 --seed 42 --out generated/rounds.csv'`.
One sample is one independent 5v5 round; full matches remain Block J.
See [batch/README.md](batch/README.md) for roster formats, sweeps, precise metric
definitions and current simulation limits. Use `--demo` for the original C5 text log.
