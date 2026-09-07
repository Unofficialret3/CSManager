# Data

`maps/arena_01.json` is the synthetic grid map (B1/B2).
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
