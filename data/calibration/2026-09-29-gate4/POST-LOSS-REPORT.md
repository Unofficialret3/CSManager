# Gate 4 post-loss buy state — frozen control

The [analysis protocol](../../../docs/j/gate4-loss/PROTOCOL.md) rechecked all
3,700 frozen control series, with zero aborts or event-signature mismatches.
Every recovered/eligible total exactly reconciles to the original complete-control
report. The previous loser is tracked by persistent team identity across side
switches; the first round of each new map is excluded. This analysis is exploratory:
control outcomes were already inspected before its gear strata were selected.

The [exact report](POST-LOSS-REPORT.json.txt) has SHA-256
`380e8e0e196b77d4d9dbba4f4adfd977f34bb1da7bdb97c79b7ac7ae4339ab36`.
The [3,700 event and post-buy input signatures](POST-LOSS-INPUTS.jsonl.gz) have
SHA-256 `3c09fcb4f4a07aa00605881668dc4d4bbd9be7c792b9d85c783d5c1786f13285`. Source hashes are embedded in the exact report.

Gear counts only the previous losing team’s players who have positive armor and
a rifle/sniper-category primary immediately after the next buy. Recovery means
that same team wins the next round. Pointwise 95% intervals resample complete
matches or BO3 series 2,000 times; rounds are eligible denominators.

| Arm | CT gear 0–1: recovered / eligible [95% CI] | CT gear 2–5 | T gear 0–1 | T gear 2–5 |
| --- | --- | --- | --- | --- |
| map1-bo1 | 2,506/5,037 = 49.75% [48.46%, 51.17%] | 164/284 = 57.75% [52.11%, 63.26%] | 2,072/4,523 = 45.81% [44.25%, 47.37%] | 574/1,311 = 43.78% [41.30%, 46.24%] |
| map2-bo1 | 2,142/4,018 = 53.31% [51.83%, 54.89%] | 119/207 = 57.49% [50.78%, 64.39%] | 1,580/4,656 = 33.93% [32.52%, 35.32%] | 646/1,819 = 35.51% [33.23%, 37.89%] |
| map3-bo1 | 1,728/2,521 = 68.54% [66.71%, 70.26%] | 178/227 = 78.41% [73.36%, 83.22%] | 827/4,172 = 19.82% [18.57%, 21.12%] | 869/4,109 = 21.15% [19.90%, 22.49%] |
| map4-bo1 | 1,923/3,041 = 63.24% [61.65%, 64.89%] | 154/222 = 69.37% [63.56%, 76.00%] | 1,554/5,828 = 26.66% [25.56%, 27.85%] | 408/1,537 = 26.55% [24.35%, 28.86%] |
| map5-bo1 | 1,843/7,621 = 24.18% [23.23%, 25.15%] | 110/353 = 31.16% [25.99%, 36.44%] | 1,463/2,012 = 72.71% [70.86%, 74.58%] | 635/894 = 71.03% [67.98%, 73.95%] |
| map6-bo1 | 2,415/4,636 = 52.09% [50.69%, 53.64%] | 162/291 = 55.67% [49.82%, 60.99%] | 2,117/4,973 = 42.57% [41.13%, 43.94%] | 474/1,042 = 45.49% [42.47%, 48.57%] |
| map7-bo1 | 2,124/4,023 = 52.80% [51.37%, 54.32%] | 162/249 = 65.06% [58.30%, 71.91%] | 1,546/4,429 = 34.91% [33.45%, 36.42%] | 722/2,053 = 35.17% [33.04%, 37.24%] |
| active-bo3 | 2,221/4,186 = 53.06% [51.51%, 54.53%] | 135/220 = 61.36% [55.07%, 67.12%] | 1,615/4,535 = 35.61% [34.21%, 36.98%] | 681/2,047 = 33.27% [31.19%, 35.33%] |

Map5 CT recovery stays low in both gear strata: 24.18% with 0–1 and
31.16% with 2–5 armored-rifle players. The latter group has only 353 eligible
rounds. These cells retain a map-specific adverse result after conditioning
on this coarse buy state; they do not identify a causal equipment effect.
T recovery in the active BO3 cohort is 35.61% versus 33.27% in the same
gear strata, so a universal monotonic win bonus is not supported by these
observational comparisons. Money, survivor carry, side, geometry, tactics and
pressure can affect both gear and recovery.

The machine report also retains mean purchase spend and mean armored-rifle
player count in each cell. No buy policy or balance parameter is promoted,
and the causal buy-recovery investigation remains open.
