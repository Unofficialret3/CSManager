# Data

`maps/arena_01.json` is the synthetic grid map (B1/B2).
`maps/control_01.json` is J6's control map: a 31x31, exactly 180-degree point-symmetric
map (T_SPAWN<->CT_SPAWN, A_SITE<->B_SITE, UPPER_LINK<->LOWER_LINK,
LEFT_LINK<->RIGHT_LINK, MID self-symmetric), used to catch team-label/spawn artifacts —
a T/CT winrate gap on it can only come from code, never from geometry. Not a play map
(that's the real, hand-designed map targeting real-CS scale, see roadmap.md/DECISIONS.md
2026-09-08). Symmetry is enforced by construction and re-verified against the real
loaded `GridMap` in `engine`'s `ControlMapTest`; design rationale in `DECISIONS.md`.
`weapons.json` is C2's initial 28-firearm snapshot. Sources, confidence limits,
grenade follow-ups and damage conventions are documented in [weapon-sources.md](weapon-sources.md).

## Weapon schema version 1

Load from an explicit path with `WeaponCatalogLoader.load(path)` or from JSON text
with `WeaponCatalogLoader.load(json)`. The result is immutable and preserves source
order. `catalog.require("ak_47")` returns a definition or throws for an unknown ID.
The loader performs no simulation and installs no global registry.

The root contains integer `schemaVersion` (1), nonblank `revision`, nonempty
`weapons`, and optional annotation-only `metadata`. Unknown root/weapon fields,
duplicate JSON keys or weapon IDs, missing fields, invalid enums, wrong types,
fractional prices and non-finite/out-of-range values fail immediately.

Each weapon has these required fields:

| Field | Meaning / validation |
|---|---|
| `id` | Stable lowercase `[a-z][a-z0-9_]*` identifier |
| `name` | Nonblank display name |
| `category` | `PISTOL`, `SMG`, `RIFLE` or `SNIPER` |
| `purchaseSides` | Nonempty, distinct `T`/`CT` array; buying restriction only |
| `price` | Nonnegative 32-bit integer game dollars |
| `baseDamage` | Positive finite damage per bullet before modifiers |
| `armorPenetration` | Fraction retained against sufficient armor, [0, 1] |
| `rangeModifier` | Fraction retained per 500 game units, (0, 1] |
| `headshotMultiplier` | Positive finite multiplier, specific to the weapon |
| `roundsPerMinute` | Positive finite nominal default-mode rate |

`schemaVersion` describes file structure; `revision` identifies this content snapshot.
Update the revision when values change. The snapshot is a community baseline, not
an assertion that every number is verified against the latest CS2 build.

Grenade effect curves, shot resolution and inventory/economy rules are deliberately
left to their roadmap blocks. See the source notes before promoting a grenade
estimate into simulation data.


## D1 team rosters

`rosters/team_a.json` and `rosters/team_b.json` contain five named players each,
with the seven implemented attributes at 50 (E3 added `communication`). Each accepts finite fractional values
in [0,100], including 0.01 and 99.9. Edit them or pass other JSON files via
`--a` and `--b`. The batch module loads roster data; fresh engine Players are built
for every independent round. Schema and examples: [batch documentation](../batch/README.md).

## D6 reference data

`reference/` holds roadmap D6's comparability contract and the target distributions
extracted from real Counter-Strike demos. Start with
[reference/README.md](reference/README.md) — it governs which real-CS number may be
compared to which simulated number, under which filter, and from which block on.
`reference/targets.v*.json` are immutable and versioned; `.dem` files and bulk parsed
events stay out of the repository (see that file's acquisition section).
