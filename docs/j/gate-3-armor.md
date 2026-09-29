# Gate 3 armor evidence — 2026-09-29

## Result and scope

The local CS2 demo archive supplies **primary observations of actual damage and armor
state**, and those observations support the broad coverage behavior and a bounded
sanity check of the simulator's expected-damage approximation. The project owner
accepted this evidence together with the recent online results below as sufficient
for the **revised Gate 3 armor scope**. Professional match demos are not a controlled experiment:
weapon mode, armor/helmet, hitgroup, impact distance and intervening surfaces were
not assigned by us, and nonfatal `player_hurt` events lack a trusted penetration flag.
The demo header's `patch_version` is recorded, but we have not independently tied it
to a Valve release/build or extracted that build's weapon data. The simulator's
weapon catalog is a community snapshot, not game vdata. No engine constants were
changed from this evidence.

This note addresses the armor item of [THROUGH-J §3](THROUGH-J-COMPLETION.md#3-close-remaining-ruleeffect-evidence-gates-d6hj) and the
retained limit in [J-04 review](J-04-review.md#retained-limits). It does not attest to
smoke, flash, facing, or line-of-sight effects.

## Source, reproduction and event semantics

Run from the repository root:

```sh
python3 -m tools.refstats.armor_evidence > /tmp/gate3-armor-evidence.json
PYTHONPYCACHEPREFIX=/tmp/csmanager-pycache python3 -m py_compile tools/refstats/armor_evidence.py
```

The reducer reads the 40 content-addressed archives in
`generated/reference/telemetry-v1/`, verifies each `events/player_hurt.csv` against
its archive manifest SHA-256, then selects non-warmup, non-freeze, enemy firearm hits.
It excludes same-victim/same-tick multiple impacts, because cross-event order is
ambiguous. It requires the event's armor before/after delta to equal `dmg_armor`;
health before/after must differ by `dmg_health` or `dmg_health + 1` (integer event
quantization). Fatal hits are excluded from the damage comparison because health
is capped at zero. Euclidean event positions approximate impact distance; they
cannot identify a wall hit. All reported hits are observations, not independent
experimental replicates; rounds and players cluster within the 40 demos.

In the inspected archive for `natus-vincere-vs-falcons-m3-anubis-p1.dem`, the demo
SHA-256 is `08da09b0b8286ccfaa79d960626ae1758af0199d8c5f36f512537d738a76f443`,
the header reports patch `14165` (all 40 archives report this value), parser
version is `demoparser2 0.42.0`, and the
archived `player_hurt.csv` SHA-256 is
`f30d6fd72a632d64bd6cbfbe37f3123efae587501b10df145887062bf5fc3d54`.
These hashes identify the exact local bytes; `archive.json` contains each other
demo's source and table hash. The event's `user_health` and `user_armor_value` are
interpreted as pre-hit values; `health` and `armor` as post-hit values. This is an
**inference validated against the event deltas**, not a parser schema guarantee.
Across 16,618 selected hits, 16,561 have a unique victim/tick; in every such row
the armor delta equals `dmg_armor`, and the health delta is either `dmg_health`
(12,888 rows) or one larger (3,673 rows). A separate tick-state spot check below
corroborates the interpretation. It also shows why helmet at the *same* event tick
can mislead after death: player state has already reset. Use the prior tick for
helmet attribution, and do not silently infer it from `armor > 0`.

## Coverage and depletion observations

Of the 11,183 isolated nonfatal firearm hits, the following counts have armor
before the hit. These count outcomes, not controlled causal effects.

| Hitgroup | Armored hits | Armor loss > 0 | Example implication |
| --- | ---: | ---: | --- |
| Chest | 5,577 | 5,395 | Body armor commonly consumes armor points. |
| Stomach | 1,576 | 1,530 | Stomach commonly consumes armor points. |
| Head | 854 | 752 | Head outcome depends on helmet and other conditions. |
| Left + right leg | 583 | 0 | Leg hits did not consume armor in this cohort. |

For a helmet cross-check, the inspected Anubis demo has two hits on the same player
in different rounds. At tick 22,451, `player_hurt` row 60 is an M4A1 head hit:
health 100→10, armor 100→81, `dmg_health=90`, `dmg_armor=19`; the player's
`player_ticks.csv` at tick 22,450 reports `has_helmet=True`. At tick 122,729,
row 316 is a Glock head hit: health 100→4, armor stays 100, `dmg_health=96`,
`dmg_armor=0`; tick 122,728 reports `has_helmet=False`. These prove that both
patterns occurred in the game recording. Different weapons, rounds and combat
conditions prevent an exact helmet effect estimate from this pair. For depletion,
the same demo's row 60 independently reports a 19-point armor decrease and the
matching 100→81 state transition. The reducer verifies every isolated event's
`dmg_armor` against that before/after transition.

## Penetration and approximation check

The check below retains isolated, nonfatal chest hits within 250 positional units,
with either at least 90 armor before impact or none. Median health and armor damage
are per hit. The unarmored arm is small; it is a descriptive comparator, not a
matched control. No headshot average is inferred from these chest-only rows.

| Weapon in demo | Armor ≥90: n, median HP / armor | Armor 0: n, median HP | Catalog-model MAE, HP / armor; armor within ±1 |
| --- | ---: | ---: | ---: |
| AK-47 | 108, 27 / 4 | 11, 35 | 1.886 / 1.213; 99/108 |
| Glock | 19, 13 / 7 | 3, 28 | 0.998 / 1.368; 18/19 |
| P2000 (`hkp2000`) | 7, 16 / 8 | 6, 33 | 0.605 / 1.000; 7/7 |

The model columns use [the frozen community catalog](../../data/weapons.json):
`raw = baseDamage × rangeModifier^(distance/500)`, armored health
`= raw × armorPenetration`, armor spent `= ceil((raw − armored health)/2)`.
`ak47`, `glock`, and `hkp2000` map to catalog IDs `ak_47`, `glock_18`, and
`p2000`. The Java implementation instead blends expected head/body contribution
before applying the same finite-armor cap and cost
([DuelModel.expectedArmorHit](../../engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/DuelModel.java));
the table checks the body-only component against observed chest hits. The errors
include game integer rounding, distance uncertainty, any unobserved wall hits,
weapon-content differences and mode differences. They are neither a fitted error
estimate nor proof of the CS2 armor algorithm. Importantly, chest observations
cannot validate the simulator's headshot probability or its expected mixture;
that needs a predeclared hitgroup distribution and comparable loadouts.

The model is plausible at the scale of these selected body hits, but this is not
enough to assert exact CS2 coverage, penetration, depletion, or rounding. In
particular, the 0.5 armor cost per prevented health point remains a simulator
policy, even when selected observations happen to be close.

## Owner decision and optional exact-evidence work

The project owner first chose to retain controlled exact-CS2 evidence on 2026-09-29,
then superseded that choice after review of the recent online results; see
[DECISIONS.md](../../DECISIONS.md). The owner accepts the observed coverage and
depletion patterns, selected simulator comparison, and independent reported damage
results as sufficient for this manager-game gate. The expected-hit policy remains a
declared approximation, not a claim of exact per-shot CS2 equivalence. The controlled
protocol below is retained for possible future accuracy work, not Gate 3 sign-off.

To establish exact CS2 armor behavior in future work, record a controlled CS2 session on an
identified game build with fixed weapon/mode, distance, victim health 100, armor
quantity, helmet state and impact hitgroup. Repeat single hits with no intervening
surface for unarmored, kevlar-only and helmet states; include legs, depleted armor
states and sequential hits until armor reaches zero. Capture demo plus event rows
and pre/post player state, verify weapon data from that build, then predeclare the
allowed health/armor rounding tolerance before comparing simulator output.

The capture matrix should include at least one pistol, an intermediate-penetration
rifle and a high-penetration rifle/sniper; for each, record clear single impacts to
head, chest, stomach and leg at a fixed near distance. Repeat head and chest impacts
with armor 0, full kevlar without helmet, and full armor with helmet. Add a second
distance to establish falloff, armor at 1 and a mid value to test finite depletion,
and a sequential-hit run through zero armor. Repeat each fixed condition enough to
confirm identical event values; do not pool unlike weapons, hitgroups or surfaces.
For every trial retain the raw demo, map/build and weapon-data hashes, pre-hit health,
armor and helmet state, impact coordinates/distance, and the event's post-hit health,
armor, `dmg_health` and `dmg_armor`. Reconcile integer game-event transitions exactly
before evaluating the simulator's expected-hit approximation. Report approximation
residuals by condition; no numeric fit tolerance is accepted in advance of the
controlled source data and an explicit review of those residuals.

The configured Steam library on this development Mac has no Counter-Strike install.
Any future controlled capture would need a system with CS2 and its game build,
demo, event table and player-state evidence. It is not required for the revised
Gate 3 armor checkbox in THROUGH-J.

## Recent online source audit (2026-09-29)

[Memorin's July 2026 original damage analysis](https://memorin.app/mechanics/bullet-damage)
reports 29 of 30 recorded bullet-damage events reproduced exactly, including its
armored events, on a recording labeled protocol 14166. It reports health damage
scaled by half the weapon armor ratio and armor points lost as the floor of half
the prevented damage. It includes one helmeted headshot result. This is useful
independent evidence for the full-armor arithmetic, but the page does not expose
its 30 event rows or demo bytes for our own reconciliation. It does not present
the controlled armor-at-1, sequential-depletion, or matched helmet trials required
above. Its penetration limitation concerns bullet paths through surfaces; it does
not prove the armor-damage behavior for those paths.

A [live `CCSWeaponBaseVData` dump labeled build 14183](https://github.com/scros22/cs2-universal-offsets/blob/main/include/weapons/weapons.json)
lists, for example, AK-47 `armor_ratio=1.55`, base damage 36 and range modifier
0.98. This is a parameter extraction by the repository author, not an observed
damage experiment, and it is a different build from the Memorin recording and
our local protocol-14165 archive. It cannot by itself establish the rounding or
finite-armor rule.

[Valve's February 25, 2026 update](https://www.counter-strike.net/newsentry/526495084411093117?l=german)
added `OnModifyPlayerDamage`, invoked after damage properties are calculated and
before health and armor change, and added hitgroup to damage event data. This is
a promising instrument for the proposed controlled capture on a CS2 install;
the announcement is API documentation, not a measured armor result. The owner's
revised evidence threshold accepts the local audit together with these reported
results while retaining the limitations above.
