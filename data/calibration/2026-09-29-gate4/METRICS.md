# Gate 4 match-level metric dictionary

[`gate4_match_metrics.py`](../../../tools/refstats/gate4_match_metrics.py)
first invokes the independent `full_match.verify` check on each J-series
export. It then reads raw ordered events and `round-loadouts.json`; Java
summary metrics are never calculation inputs. A completed series is one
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
| `flashThrowsPerRound`, `smokeThrowsPerRound` | `UtilityThrown` rows by kind | Completed rounds | Raw throws, not usefulness. |
| `enemyFlashExposureEventsPerRound` | `PlayerBlinded` rows where thrower and victim are on opposing roster teams | Completed rounds | Exposure events, not distinct useful throws or visible seconds. |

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
