# Gate 4 match-level metric dictionary

[`gate4_match_metrics.py`](../../../tools/refstats/gate4_match_metrics.py)
first invokes the independent `full_match.verify` check on each J-series
export. It then reads raw ordered events and `round-loadouts.json`; Java
summary metrics are never calculation inputs. The verifier's own reconstructed
per-round player rows, already reconciled against the Java summary, supply
survival, firearm damage and the shared five-second firearm-trade definition.
A completed series is one
independent uncertainty unit. The report resamples complete series with a
fixed analysis seed, and leaves a one-series interval undefined. Per-map
intervals resample only series that played that map. Gear strata count players
with armor and a rifle/sniper **after buy**, at `RoundStart`: 0–1, 2–5,
6–9 and 10. The count is not a purchase-intent label. No claim of Mirage
geometry or professional full-buy equivalence follows from a gear stratum.

| Output | Numerator / observation | Denominator | Source and limit |
| --- | --- | --- | --- |
| `plantRate` | Rounds with `BombPlanted` | Completed rounds | Event; does not infer plant opportunity. |
| `defuseGivenPlant` | Planted rounds ending `BOMB_DEFUSED` | Planted rounds | Zero plants → `null`, never a zero rate. Does not measure whether a defuse was feasible. |
| `ctWinRate`, `tWinRate` | Rounds won by side | Completed rounds | `RoundEnded`; side/team mapping from round context. |
| `durationMeanSeconds` | Sum of start-to-completion seconds | Completed rounds | Lifecycle ticks at 10 Hz; not a live-combat-only interval. |
| `overtimeRoundRate` | Rounds beyond both regulation halves | Completed rounds | Regulation half length from recorded match header. |
| `fullBuyProxyRate` | Rounds with all 10 armored rifle/sniper players | Completed rounds | Exact post-buy snapshots, including saved gear. |
| `lossRecoveryRate` | A team winning immediately after losing the previous round on that map | Rounds after the first completed round of each map | Persistent team identity, independent of halftime side switches. |
| `purchaseSpendMean`, `purchaseEventsPerRound` | Signed PURCHASE ledger debits / count | Completed rounds | Ledger entry round context; purchases may include gifts. |
| `tPurchaseSpendMean`, `ctPurchaseSpendMean` | Side-assigned PURCHASE debits | Completed rounds | Purchase team joined to that round's side assignment, including halftime switches. |
| `tArmoredRiflePlayersMean`, `ctArmoredRiflePlayersMean` | Side-assigned armored rifle/sniper count after buy | Completed rounds | Snapshot players joined to stable roster team and current round side. |
| `flashThrowsPerRound`, `smokeThrowsPerRound` | `UtilityThrown` rows by kind | Completed rounds | Raw throws, not usefulness. |
| `enemyFlashExposureEventsPerRound` | `PlayerBlinded` rows where thrower and victim are on opposing roster teams | Completed rounds | Exposure events, not distinct useful throws or visible seconds. |
| `openingMeanSeconds` | Time from round start to first `Kill` or `FireKill` | Rounds with a recorded death | No-death timeout has an unavailable opening, not a zero-second contact. |
| `survivalRate` | Players alive after the completed round | Ten player-rounds per round | Independently reduced firearm/fire deaths; not survivor equipment. |
| `tradedDeathRate` | Players whose firearm death was avenged by a teammate's firearm kill within 50 ticks | All player deaths | Shared `full_match.py` definition; fire kills cannot create a trade. |
| `enemyGunDamagePerPlayerRound` | Enemy firearm health damage, excluding friendly and fire damage | Ten player-rounds per round | Independently reduced `Damage` events; armor at impact is not exposed. |

Every aggregate retains its numerator and denominator. `ci95` uses 2,000
whole-series bootstrap draws by default; it is `null` with fewer than two
eligible series or no observed denominator. These are descriptive pointwise
intervals, not a family-wise guarantee or a gate verdict. Aborted series fail
closed and remain available in their raw evidence directory.

The round facts deliberately contain `null` for `distinctUsefulFlashThrows`,
`effectiveSmokeOcclusion`, `survivorEquipment`, `armorAtImpact` and exact
`pressureContext`. The event stream does not uniquely associate a blind
victim with a throw ID, expose effective smoke visibility, record end-round
inventory or per-impact armor, or serialize J-09's numeric pressure context.
`scoreBefore` and `isOvertime` are public-score observations, not the exact
decision-pressure value. The later read-only spatial observer must preserve
these distinctions and cannot fill them with guessed zeroes.

The pilot's 43/112 defuses, 2/150 all-ten gear rounds and 37 utility throws
are sanity checks of the reducer against the [pilot report](PILOT.md). They
are not treatment outcomes or a calibrated behavior verdict.

## Read-only spatial sidecar

[`Gate4SpatialCapture.java`](../../../batch/src/main/java/io/github/unofficialret3/cssim/batch/Gate4SpatialCapture.java)
records version-1 per-tick player snapshots from the engine's existing
read-only API. It writes `mapIndex`, `roundIndex`, `tick`, player, side,
alive state, position, facing, active action, destination, bomb cell,
the cached route-plan tick/kind/cost and route query count. One round header
records the selected map's cell size and exact public score/pressure context.
It does not call `Pathfinder`, rescore, or consume RNG. The fixed-seed Java
test compares events, statistics and replay text against an unobserved run.

[`gate4_spatial_metrics.py`](../../../tools/refstats/gate4_spatial_metrics.py)
classifies a planted round only when at least two CTs are alive at the first
observed planted tick. During the next 100 ticks (10 seconds), a CT reducing
straight-line distance to the bomb by at least two map cells counts as
`approached`; a CT already within two cells is `already_close`. When all
eligible CTs die after some movement but before this threshold, the label is
`died_en_route`. A full 100-tick window with no qualifying movement and no
death is `no_approach`. Death without proven approach, an incomplete window,
fewer than two CTs, and no observed plant have separate labels. The distance
heuristic does not establish visibility, navigable path, call quality or
objective intent. The cached-plan detour is the mean ratio of risk-aware to
direct plan cells, deduplicated by player/plan tick/kind/destination; it is
not realized path length. Opening-victim visibility, effective bomb coverage
and exposed stopping time remain `null` because this public snapshot does not
provide the dynamic visibility needed to establish them.
The reducer also reports whether any living CT was observed within six cells
of the bomb in the first 10 seconds and at any sampled post-plant tick. These
fields can be joined to independently verified explosion outcomes to revisit
the prior 11-round finding; they are not an explosion denominator by themselves.
The report's exploded-round breakdown also separates an early `no_approach`
label followed by later arrival, explosions with no CT ever observed within
six cells where all CTs alive at plant died, and those where a CT remained
alive at the last sampled tick. The sidecar retains the full post-plant maximum
distance reduction and final living-CT count. A no-six result with a surviving
CT still does not prove an intentionally retained wrong-site call.
The reported no-six explosion rate uses explosions with at least two CTs
alive at plant as its denominator and resamples entire matches or BO3 series
for its 95% interval; it does not treat planted rounds in one series as
independent trials.
The final report repeats that retake rate, classifications and cached-plan
detour for each played active map. A map interval resamples only the complete
series that played that map. The detour mean weights each round's cached-plan
ratio by its distinct plan sample count; it is still a plan-cost proxy, not
realized travel distance or exposed stopping time. Its pointwise 95% interval
also resamples complete series, with analysis seed `20260930`; empty-plan
series stay in the resampling unit and contribute no numerator or denominator.

The report joins the sidecar's exact public J-09 pressure header to the verified
event round. It counts rounds, CT wins, plants, defuses and mean `importance`
in four mutually exclusive cells: regulation/OT × either side at map point or
neither. An OT mismatch between the two streams fails verification. These are
descriptive observed contexts, not causal Composure effects or uncertainty
intervals. The match-only `pressureContext: null` remains honest when no
spatial sidecar is present. Tournament stakes and experience terms remain
unmodeled by J-09.

## Additive CT action-zone diagnostic

After the frozen control, the same read-only capture gained `actionZone` for
public `ZoneObjective` actions such as `Hold`; other actions record `null`.
This is an additive field in a separately replayed diagnostic sidecar. The
original 3,700 frozen sidecars lack it and remain unchanged. Every new
diagnostic replay must match its frozen canonical event hash, and the
[action-zone reducer](../../../tools/refstats/gate4_action_zone_metrics.py)
rejects a sidecar without the field.

For a planted round with at least two CTs alive at the first planted tick,
`allOffsiteAtPlantRate` counts rounds in which **every** such CT initially
selected `Hold` at a zone other than the planted site. A connector/staging
zone may still be a valid retake route; this field does not call it a wrong
decision. `siteHoldTenRate` counts rounds with any initially living CT
selecting `Hold` at the planted site within 100 ticks. The same flag is
reported separately among no-six explosions and defuses. Those are
descriptive outcome strata, not causal effects. The no-six denominator is
explosions with at least two CTs alive at plant, matching the original
control. Death samples cannot count as within-six approach. All pointwise
intervals resample complete matches with a fixed analysis seed.

## Post-loss buy-state subdivision

The [post-loss buy-state protocol](../../../docs/j/gate4-loss/PROTOCOL.md)
adds an observational subdivision of `lossRecoveryRate`, reported in
[POST-LOSS-REPORT.md](POST-LOSS-REPORT.md). It identifies the previous
loser by persistent team identity, joins that team's next-round side and
post-buy equipment, and resets at each new map. Its 0–1 versus 2–5
armored-rifle counts cover only that five-player team. All eligible and
recovered totals reconcile to the original control report. Intervals
resample complete series, retaining units with empty cells.

## Separate physical survivor-equipment observer

The [end-round capture protocol](../../../docs/j/gate4-equipment/PROTOCOL.md)
adds one physical `Loadout` row per player at each completed round's final
tick. It is a separate exact-hash replay of the frozen control and does not
rewrite the match-only round facts' `survivorEquipment: null`. The
[verified full-control report](EQUIPMENT-REPORT.md) and [machine report](EQUIPMENT-REPORT.json.txt)
now give physical survivor equipment by map, side and post-buy armored-rifle
stratum. `survivalRate` uses five player-rounds per side per round;
`armoredGivenSurvival`, `rifleSniperGivenSurvival` and
`kitGivenSurvival` divide by living players at round end. Remaining armor
units, smoke and flash counts are also divided by living players; a zero
survivor denominator is `null`, never zero. Primary weapon category joins to
the independently exported post-buy snapshot only after verifying the
physical primary ID is unchanged. Every sidecar's event hash, round groups,
SHA-256 and per-player survival totals are checked against frozen control
evidence. All intervals resample complete matches or BO3 series with analysis
seed `20261001` and 2,000 draws.

This observer measures inventory at round end, not armor at impact or the
causal value of a saved item. Remaining grenades are not effective utility.
The match-only output's `armorAtImpact`, `effectiveSmokeOcclusion` and
`distinctUsefulFlashThrows` continue to be unavailable.


The [complete impact report](IMPACT-REPORT.md) now retains exact armor-at-impact and firearm opening visibility/support for all 3,700 untouched control series, including separate BO3 map/side cells. Earlier match-only null fields remain historical; this separate verified observer supplies these population measurements. Dynamic useful utility and bomb coverage remain open.
