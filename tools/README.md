# tools

Map editor, analysis scripts. See `roadmap.md` Teil 2 and Block J6.

`refstats/` is roadmap D6's reference-statistics pipeline (demo extraction, the single
metric implementation shared with `batch`, and the Level A duel-model fit). Specified in
[refstats/README.md](refstats/README.md), not yet implemented.

The map editor (J6, editor half only — see `roadmap.md`'s J6 note and `DECISIONS.md`)
is `MapEditorApp` (JavaFX): `./gradlew :tools:run`. It paints B1 map JSON's
`cells`/`zones` grids by hand, with an optional reference-image underlay (a sketch, a
hand-drawn layout, loose inspiration) for original map design — the target is our own
maps, not recreations of official CS maps (`DECISIONS.md`). Every save round-trips
through the real `engine.map.GridMapLoader`, so it can never write a file the engine
would reject.
