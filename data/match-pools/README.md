# Full-match pool configurations (schema 1)

`active-v1.json` is the CLI/desktop default: Map1–Map7, in order. These user maps
are selected but unverified; map/geometry/play checks are deferred. Map1 uses its
existing tactics; Maps 2–7 have empty tactic lists pending authoring. Runtime safety
validation still runs when the application loads a pool.

`diagnostic-v1.json` is the explicit regression example (`--config diagnostic`). Its seven unique slot IDs repeat
`control_01` and `Map1` geometry. They exercise veto/series/reset behavior, not map
balance or human acceptance. Original map and tactic files are unchanged.

The root requires exactly these fields:

- `schemaVersion`: 1.
- `name`: nonblank display label.
- `diagnostic`: true permits geometry reuse for regression fixtures.
  False requires seven distinct geometry hashes at load time. In either mode, explicit
  slot IDs name the loaded copies; authored files are not rewritten. This allows the
  editor's default `untitled` ID to be named Map1–Map7 in the active configuration.
- `teamA`, `teamB`: roster JSON paths; persistent IDs are alpha/bravo, players 1–5/6–10.
- `designateFirstIgl`: true assigns the first member if a legacy roster has no IGL.
  It does not replace an explicitly assigned IGL. False preserves roster designation.
- `rules`: economy/veto/project-rating rules JSON.
- `buyPolicy`: automatic buy policy JSON.
- `maps`: exactly seven objects, each containing `id`, `map`, `tactics` (a list of
  phase-plan JSON paths). Tactics must target the original authored map ID.

Paths resolve relative to the pool file, not the shell working directory. The bundled
configuration uses equivalent resource-relative paths. Unknown root/slot fields are
rejected. Weapons, roles and AI weights use bundled catalogs. Format selection is
BO1/3/5 with MR12, MR3 overtime, a 120-round/map and 500,000-tick/series safety limit.

The real loader and tactic validator run before launch. Each side needs at least five
walkable spawn cells; both sites and all required spawn/site cells must be connected.
`batch match --config POOL.json --maps-only --out NEW_DIR` emits route ETA, rotation,
midpoint-avoidance and tactic-objective reports. Successful loading does not imply
human approval or complete tactical coverage: the bundled geometries both lack an
authored T B-site execute. Author/review that content and the full pool separately.

A replay also needs its matching pool content; fingerprints reject changed inputs.
Use the same configuration when loading in the CLI or desktop. See
[batch usage](../../batch/README.md) and [J-10 review](../../docs/j/J-10-review.md).

The selection of Map1–Map7 is not map or tactical acceptance. Remaining work through
J is consolidated in [THROUGH-J-COMPLETION.md](../../docs/j/THROUGH-J-COMPLETION.md).
The diagnostic pool remains pinned in acceptance/CI tools and tests; their historical
hashes do not validate the active maps. Desktop regression launch:
`./gradlew :viewer:matchRun -PmatchPool=diagnostic`.
