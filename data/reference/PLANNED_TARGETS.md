# Planned target rows for `targets.v1.json`

Companion to `README.md`. This is the extraction worklist: every row the D6 extractor
should produce on its single pass over the demo set. Rows outside their gate are still
extracted — they cost nothing once the parser is running, and they are the input to G2
("attributes without a measurable effect: delete them or build the missing mechanic")
and to H5/J's later recalibrations.

`sim ref` names the corresponding quantity in `tools/refstats/metrics.py`. An empty
`sim ref` means the simulation cannot produce it at all (README §4.3); the row is
extracted and parked.

---

## Level A — function-level, gate C3, actionable now

These are compared against `DuelModel`'s closed-form functions, not against a batch run,
so §2's missing mechanics cannot contaminate them. Filter for all rows: exclude warmup
and knife rounds, exclude utility and team damage, one weapon at a time.

**Shape rows — identifiable without any attribute-scale assumption** (within-player
variation only; see README §3):

| id | metric | conditioned on | fits |
|---|---|---|---|
| `hit_rate_by_distance` | landed hits ÷ shots fired | player × weapon × distance bucket (0–250, 250–500, 500–750, 750–1000, 1000–1250 units) | `DISTANCE_MAX_FACTOR`, `DISTANCE_SATURATION_UNITS` in `missChance` |
| `hit_rate_by_movement` | landed hits ÷ shots fired | player × weapon × movement state (standing / just stopped / walking / running, derived from velocity) | the movement ladder in `missChance` — **decide first which of the two ladders is fixed by fiat** (README §3) |
| `damage_per_hit_by_distance` | mean `dmg_health` per landed body hit | weapon × distance bucket × victim armour | validates `rangeModifier` falloff and `armorPenetration` — both are *weapon data*, so a mismatch is a C2 data bug, not a curve to tune |
| `interval_between_hits` | seconds between successive landed hits, same attacker on same victim | weapon × distance bucket | `effectiveIntervalMs` = raw interval ÷ hit chance; cross-checks the `hit_rate_*` fit independently |

**Level rows — need one documented anchor assumption** about where a tier-1 pro sits on
the 0–100 `aim` scale. State the anchor in `definitionNotes`; Q revisits it.

| id | metric | conditioned on | fits |
|---|---|---|---|
| `hit_rate_level` | overall landed hits ÷ shots fired at reference distance | weapon | `MISS_CHANCE_BASE`, `MISS_CHANCE_SKILL_REDUCTION` |
| `headshot_share` | headshots ÷ landed hits | weapon × distance bucket | `HEADSHOT_CHANCE_BASE/SCALE/EXPONENT`. Expect a systematic per-weapon residual — the model's headshot chance has no weapon term (README §3) |
| `hitgroup_mix` | distribution over head / chest / stomach / arms / legs | weapon | not modelled at all. Extracted as evidence for whether a hit-region mechanic is worth building |

**Not a target, but required:** `duel_distance` (distance at the killing hit, per weapon)
defines the buckets every row above is conditioned on, and becomes a T4 target at J6.

## T1 — gate F (real AI) + E (belief state)

| id | metric | conditioned on | sim ref |
|---|---|---|---|
| `trade_rate_2s` / `_3s` / `_5s` | share of deaths avenged within the window | side | `trade_rate_5s` |
| `opening_duel_time` | seconds from round start to the round's first kill | side | `opening_duel_time` |
| `opening_rate` | rounds with any opening kill ÷ all rounds | — | `opening_rate` |
| `opening_winrate` | share of opening duels won by T; no-kill rounds excluded | — | `opening_winrate` |
| `opening_to_round_win` | P(round win \| won the opening duel) | side | `opening_conversion` |
| `multikill_mix` | distribution over 1k/2k/3k/4k/5k rounds per player | — | `multikill_mix` |
| `kast` | KAST with the project's 20-damage assist threshold and 5 s trade window | side | `kast` |
| `survival_rate` | share of player-rounds survived | side | `survival_rate` |
| `deaths_per_round` | distribution of deaths per round | side | `deaths_per_round` |

## T2 — gate H (utility)

| id | metric | sim ref |
|---|---|---|
| `utility_damage_share` | share of total damage dealt by grenades | — |
| `flash_assisted_kill_share` | share of kills where the victim was flashed | — |
| `nades_thrown_per_round` | by type, by side | — |
| `smoke_time_in_round` | when in the round smokes land | — |

## T3 — gate J (economy + full match)

| id | metric | sim ref |
|---|---|---|
| `adr_gun` | ADR excluding utility and team damage, capped at remaining HP | `adr_gun` |
| `round_win_rate_by_side` | per map | `winrate_by_side` |
| `round_duration` | histogram, split by end reason | `round_duration` |
| `plant_rate` | completed plants ÷ T rounds | `plant_rate` |
| `plant_time` | seconds from round start to plant | `plant_time` |
| `defuse_rate` | share of planted rounds defused | `defuse_rate` |
| `end_reason_mix` | elimination / time / bomb / defuse | `end_reason_mix` |
| `clutch_rate_1vX` | by X | — |
| `winrate_by_buy_matchup` | full vs full, full vs eco, force vs full | — |

## T4 — gate J6 (real map)

| id | metric |
|---|---|
| `kill_position_density` | 2-D histogram over map coordinates, by side |
| `rotation_time` | seconds between leaving one site zone and arriving at the other |
| `site_split` | share of executes going A vs B |
| `first_contact_zone` | where the round's first contact happens |

## T5 — gate Q (attribute fitting)

Per-player statlines used as the objective function, not as balance targets: `adr_gun`,
`kast`, `opening_winrate`, `awp_kills_per_round`, `clutch_rate`, `trade_participation`,
one row per player, with per-player `n`.

---

## Extraction-order note

One pass over the demo set produces all of the above. Do not split this into "extract
Level A now, the rest later" — the demo set is the expensive part, and a second pull
months later lands on a different patch and a different meta, which silently breaks
comparability between rows in the same target file.
