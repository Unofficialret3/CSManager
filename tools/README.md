# tools

Map editor, analysis scripts. See `roadmap.md` Teil 2 and Block J6.

`refstats/` is roadmap D6's reference-statistics pipeline (demo extraction, the single
metric implementation shared with `batch`, and the Level A duel-model fit). Specified in
[refstats/README.md](refstats/README.md), not yet implemented.

The map editor (J6, editor half only — see `roadmap.md`'s J6 note and `DECISIONS.md`)
is `MapEditorApp` (JavaFX): `./gradlew :tools:run`. It paints B1 map JSON's
`cells`/`zones` grids by hand (freehand or rectangle fill, with undo/redo), with an
optional reference-image underlay (a sketch, a hand-drawn layout, loose inspiration) for
original map design — the target is our own maps, not recreations of official CS maps
(`DECISIONS.md`). Every save round-trips through the real `engine.map.GridMapLoader`,
so it can never write a file the engine would reject. Width/height aren't fixed at
creation: **Edit > Resize Canvas…** grows or shrinks the grid in place (one undo step),
anchoring existing content at the top-left and filling newly exposed cells/zones with
whatever you pick — useful for growing a map towards the real-CS-scale target
(~125×125 cells, see `roadmap.md`/`DECISIONS.md`'s size-decision entry) without
restarting from a fixed size guessed at "New…" time.

A symmetry toolbar row (mirror ↔ / mirror ↕ / point 180°) mirrors every paint
automatically, plus a "Symmetry Pairs…" dialog to say which zone mirrors to which (e.g.
`T_SPAWN`↔`CT_SPAWN`, `A_SITE`↔`B_SITE`) — built for J6's control map
(`data/maps/control_01.json`), where geometry must be exactly symmetric so a measured
T/CT winrate gap can only come from code, never the map. Purely an editing aid; it
doesn't touch the B1 JSON format.
