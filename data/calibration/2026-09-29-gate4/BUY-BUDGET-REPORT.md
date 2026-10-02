# Verified rifle/armor budget tradeoffs — complete untreated control

All 3,700 frozen control series passed independent event/statistic/loadout verification, exact original replay identity and original-content matching. This is an exploratory explanation of buy-state exposure; it is not a treatment or accepted policy. [Protocol](../../../docs/j/gate4-buy/PROTOCOL.md), [machine report](BUY-BUDGET-REPORT.json.txt), and [exact input ledger](BUY-BUDGET-INPUTS.jsonl.gz).

A qualifying case is the first self-paid rifle purchase whose original cash could buy the cheapest legal rifle plus the $1,000 full armor/helmet package, whose chosen rifle leaves less than $1,000, and whose exact post-buy armor is zero. The denominator is all retained first self-paid rifle purchases. Prior payer spending, first gifted purchases and final-primary mismatches are excluded; carried upgrades and prior received gifts remain eligible. Mode is not inferred. Whole-match/series uncertainty uses 2,000 resamples.

| Arm | Buyer side | Qualifying / eligible rifle buys | Fraction [95% interval] | All eligible unarmored buys |
| --- | --- | ---: | --- | ---: |
| map1-bo1 | CT | 25,071 / 46,529 | 53.88% [52.90, 54.83] | 36,820 |
| map1-bo1 | T | 19,019 / 50,883 | 37.38% [36.54, 38.23] | 28,360 |
| map2-bo1 | CT | 24,992 / 45,029 | 55.50% [54.60, 56.47] | 34,147 |
| map2-bo1 | T | 20,447 / 48,773 | 41.92% [41.07, 42.80] | 28,665 |
| map3-bo1 | CT | 24,298 / 47,850 | 50.78% [49.58, 51.95] | 29,256 |
| map3-bo1 | T | 19,499 / 50,613 | 38.53% [37.49, 39.54] | 24,793 |
| map4-bo1 | CT | 27,248 / 44,602 | 61.09% [59.76, 62.36] | 33,646 |
| map4-bo1 | T | 23,029 / 47,818 | 48.16% [46.95, 49.35] | 32,666 |
| map5-bo1 | CT | 31,390 / 49,137 | 63.88% [62.88, 64.88] | 44,254 |
| map5-bo1 | T | 12,264 / 50,588 | 24.24% [23.60, 24.91] | 16,900 |
| map6-bo1 | CT | 27,275 / 44,883 | 60.77% [59.58, 61.88] | 37,645 |
| map6-bo1 | T | 20,823 / 47,246 | 44.07% [43.04, 45.11] | 30,860 |
| map7-bo1 | CT | 26,231 / 44,207 | 59.34% [58.13, 60.58] | 34,781 |
| map7-bo1 | T | 19,509 / 48,045 | 40.61% [39.62, 41.59] | 26,764 |
| active-bo3 | CT | 25,000 / 46,255 | 54.05% [53.19, 54.88] | 34,591 |
| active-bo3 | T | 19,838 / 50,082 | 39.61% [38.81, 40.40] | 27,934 |

The Map5 CT case rate is highest among the forced maps. One exact case is seed `4204104000`, round 1, player 6: $4,200 before AUG, $900 afterward, no post-buy armor; a FAMAS plus the full package costs $2,950. This proves a budget choice, not that weaker rifle firepower plus protection would increase wins or defuses. The [C2 comparison card](candidates/2026-10-02-ct-affordable-armor.md) preserves that tradeoff and requires resolved survival and defuse gains before promotion. No treatment has run.

Active BO3 map cells below retain all 200 complete series, including empty units for a map. No-play cells remain N/A. The same series can contribute to several map cells; maps are not independent units.

| BO3 map | Series playing map | Side | Qualifying / eligible | Fraction [95% interval] |
| --- | ---: | --- | ---: | --- |
| Map1 | 200 | CT | 9,941 / 18,137 | 54.81% [53.37, 56.17] |
| Map1 | 200 | T | 7,537 / 19,750 | 38.16% [36.85, 39.48] |
| Map2 | 200 | CT | 10,055 / 17,914 | 56.13% [54.64, 57.50] |
| Map2 | 200 | T | 8,076 / 19,489 | 41.44% [40.00, 42.95] |
| Map3 | 107 | CT | 5,004 / 10,204 | 49.04% [47.16, 50.89] |
| Map3 | 107 | T | 4,225 / 10,843 | 38.97% [37.28, 40.66] |
| Map4 | 0 | CT | 0 / 0 | N/A |
| Map4 | 0 | T | 0 / 0 | N/A |
| Map5 | 0 | CT | 0 / 0 | N/A |
| Map5 | 0 | T | 0 / 0 | N/A |
| Map6 | 0 | CT | 0 / 0 | N/A |
| Map6 | 0 | T | 0 / 0 | N/A |
| Map7 | 0 | CT | 0 / 0 | N/A |
| Map7 | 0 | T | 0 / 0 | N/A |

Fresh review found and fixed original-control content binding and narrowed the exclusion wording. Seven focused tests and the full 120-test Python suite passed (one existing optional-dependency skip). The standalone pipeline pilot also passed exact Map1/BO3 event/replay verification. No production engine behavior, frozen map/atlas, catalog, buy policy or CS2 evidence was changed.

Raw reductions are retained at `generated/gate4-buy-budget-control/`. The [additional input reconciliation](BUY-BUDGET-INPUT-RECONCILIATION.json.txt)
also binds every post-buy file to the previously retained post-loss ledger and
all canonical Java statistics to original control signatures. Exact hashes:

- Machine report: `834ec0d5eab63056505016e449526f2676df5f90d8da99e2fb3a2c7f3fe16d50`.
- 3,700-row input ledger: `e0e626962e3ff4c618e16332162994f8b2c8b08058864d7eca433cb780c7fce7`.

This closes a buy-budget measurement question for untreated control. It does not close Gate 4 behavioral acceptance, the attribute/style sweeps, useful-utility measurement, pathfinding calibration or held-out confirmation.
