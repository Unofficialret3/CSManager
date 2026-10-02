# Gate 4 frozen control report

The untreated control completed on 2026-09-30: seven forced-map BO1 arms of
500 complete matches each and one active-pool arm of 200 complete BO3 series.
The independent reducer reverified every raw event stream, post-buy loadout
file, canonical event signature and spatial sidecar hash before producing
`generated/gate4-control/control-report.json` (SHA-256
`9570bca091daf1e86ff330bdf10cbd463cdc290452f213143ac31a6d27bba023`).
The compact [signature archive](CONTROL-SIGNATURES.jsonl.gz) identifies all
3,700 units. The report embeds the frozen manifest hash and exact analysis
source hashes; the [protocol](CONTROL.md) records jar and content identity.
No partial arm, pilot or treatment outcome enters these estimates.

Each interval below is the report's pointwise 95% bootstrap interval from
2,000 resamples of complete matches or complete BO3 series. It is descriptive
of this simulator and these frozen inputs. Rounds, plants, kills and plan
samples are **denominators, not independent resampling units**. Different BO1
maps and the veto-selected BO3 cohort are not paired treatment comparisons.

| Arm | Rounds | CT wins / rounds [95% interval] | Plants / rounds [95% interval] | Defuses / plants [95% interval] |
| --- | ---: | --- | --- | --- |
| Map1 BO1 | 11,655 | 6,124 / 11,655 = 52.54% [51.60%, 53.45%] | 8,737 / 11,655 = 74.96% [74.13%, 75.77%] | 3,226 / 8,737 = 36.92% [35.86%, 37.97%] |
| Map2 BO1 | 11,200 | 6,823 / 11,200 = 60.92% [59.90%, 62.02%] | 7,993 / 11,200 = 71.37% [70.40%, 72.35%] | 3,622 / 7,993 = 45.31% [44.13%, 46.51%] |
| Map3 BO1 | 11,529 | 8,902 / 11,529 = 77.21% [76.36%, 78.04%] | 9,421 / 11,529 = 81.72% [81.02%, 82.44%] | 6,836 / 9,421 = 72.56% [71.54%, 73.59%] |
| Map4 BO1 | 11,128 | 7,822 / 11,128 = 70.29% [69.45%, 71.18%] | 3,886 / 11,128 = 34.92% [34.00%, 35.83%] | 1,669 / 3,886 = 42.95% [41.33%, 44.66%] |
| Map5 BO1 | 11,380 | 2,903 / 11,380 = 25.51% [24.75%, 26.30%] | 10,123 / 11,380 = 88.95% [88.35%, 89.53%] | 1,703 / 10,123 = 16.82% [16.14%, 17.49%] |
| Map6 BO1 | 11,442 | 6,326 / 11,442 = 55.29% [54.35%, 56.25%] | 4,318 / 11,442 = 37.74% [36.81%, 38.65%] | 1,324 / 4,318 = 30.66% [29.25%, 32.15%] |
| Map7 BO1 | 11,254 | 6,863 / 11,254 = 60.98% [60.00%, 62.01%] | 7,661 / 11,254 = 68.07% [67.13%, 68.90%] | 3,671 / 7,661 = 47.92% [46.72%, 49.07%] |
| Active BO3 | 11,495 | 6,979 / 11,495 = 60.71% [59.64%, 61.75%] | 8,595 / 11,495 = 74.77% [73.89%, 75.58%] | 4,099 / 8,595 = 47.69% [46.43%, 48.97%] |

The [retake metric](METRICS.md) asks, among exploded rounds with at least two
CTs alive at plant, whether any surviving CT is **ever observed within six
bomb cells** over the full post-plant. It does not label the team's intent.

| Arm | No CT within six / eligible explosions [95% interval] | All CTs alive at plant dead by last sample / no-six | Early no-approach, then within six |
| --- | --- | ---: | ---: |
| Map1 BO1 | 1,737 / 5,483 = 31.68% [30.29%, 32.96%] | 1,695 / 1,737 | 571 |
| Map2 BO1 | 89 / 4,371 = 2.04% [1.64%, 2.44%] | 83 / 89 | 1,736 |
| Map3 BO1 | 220 / 2,581 = 8.52% [7.47%, 9.62%] | 201 / 220 | 376 |
| Map4 BO1 | 1,281 / 1,874 = 68.36% [66.12%, 70.41%] | 1,264 / 1,281 | 203 |
| Map5 BO1 | 648 / 8,220 = 7.88% [7.30%, 8.45%] | 645 / 648 | 1,812 |
| Map6 BO1 | 1,871 / 2,763 = 67.72% [65.72%, 69.53%] | 1,857 / 1,871 | 521 |
| Map7 BO1 | 384 / 3,175 = 12.09% [10.87%, 13.36%] | 348 / 384 | 255 |
| Active BO3 | 762 / 4,487 = 16.98% [15.93%, 18.14%] | 737 / 762 | 994 |

Map4 and Map6 are the largest **conditional** no-six cells. Their denominator
excludes no-plant rounds and explosions with fewer than two CTs alive at
plant. Map4 also has a low plant rate; Map5 has the lowest CT win/defuse
rates despite a much lower no-six rate. Those observations rule out a single
pooled retake statistic as a diagnosis. Most no-six cases end with all
eligible defenders dead; the [exact selected traces](TRACE-REVIEW.md) show
both delayed successful rotations and deaths in transit. The control does
not yet separate action choice, route exposure, timing and combat as causes.

Other fully reported cells in the machine report include map/gear, opening
time, round duration, regulation/OT and map-point pressure, side-assigned
purchase spending and armored rifle/sniper count, loss recovery, survival,
firearm trade rate, enemy firearm damage, flash exposure events and smoke/
flash throws. All-ten armored rifle/sniper rounds remain uncommon: 561/11,495
in active BO3 and 464–933 rounds in each forced-map arm. Cached-plan detour
means range from 1.0038 (Map6) to 1.0141 (Map1), with complete-match/series
bootstrap intervals in the machine report. A low cached-plan detour does not
prove safe movement or good destination selection. The first-contact mean is
17.82 s on Map4 versus 25–26 s on Maps1–3, a map-specific adverse cell for
subsequent trace investigation.

The professional CS2 reference comparison stays `N/A (cohort unmatched)`:
only 37 of 9,932 regulation non-opening BO3 rounds have all-ten armored
rifle/sniper support, and the custom maps differ from Mirage. The later
[physical survivor-equipment replay](EQUIPMENT-REPORT.md) supplies end-round
inventory, and [post-loss buy-state analysis](POST-LOSS-REPORT.md) separates
recovery by the previous loser's current side and gear. Armor at impact,
effective smoke occlusion, distinct useful
flash throws, dynamic visibility, effective crossfire and exposed stopping
time remain unobserved. No parameter is promoted and no Gate 4 behavioral
criterion is accepted by this control report alone. The next causal work is
map-specific action/route trace analysis, followed by predeclared paired
candidate and held-out tests under the [Gate 4 plan](../../../docs/superpowers/plans/2026-09-29-gate4-behavioral-acceptance.md).
