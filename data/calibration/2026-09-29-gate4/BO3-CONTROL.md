# Gate 4 complete active BO3 control arm

This is the verified **untreated 200-series active-pool BO3 arm**, seeds
`4204200000`–`4204200199`, on the [frozen control](CONTROL.md). It is not the
seven-map forced-BO1 control report or a professional-map fit. The independent
Python reducer rechecked all 200 raw event streams, post-buy snapshots and
same-seed spatial sidecars against the frozen event signatures and SHA-256
ledger. The full ignored report is
`generated/gate4-control/active-bo3/arm-report.json`, SHA-256
`9b4f6c0e47c996cca85bcb4e63886a53f9e29caaad3d4ec19e34dead70f18c03`.
It includes the exact analysis-source hashes, each played map and gear cell,
whole-series pointwise 95% bootstrap intervals and descriptive public J-09
pressure cells.

The automatic BO3 veto played only Map1–Map3: 4,543 rounds on Map1, 4,484
on Map2 and 2,468 on Map3. Defuses among planted rounds were 1,251/3,400,
1,436/3,169 and 1,412/2,026 respectively. Map4–Map7 require the separately
predeclared forced-map BO1 arms; the BO3 pooled rate cannot stand in for them.

| Active BO3 observation | Numerator / denominator | Estimate [whole-series 95% interval] |
| --- | ---: | ---: |
| CT round wins | 6,979 / 11,495 | 60.71% [59.64%, 61.75%] |
| Plants | 8,595 / 11,495 | 74.77% [73.89%, 75.58%] |
| Defuses given a plant | 4,099 / 8,595 | 47.69% [46.43%, 48.97%] |
| All-ten armored rifle/sniper post-buy rounds | 561 / 11,495 | 4.88% [3.82%, 5.96%] |
| Explosion with at least two CTs alive at plant and none ever observed within six bomb cells | 762 / 4,487 | 16.98% [15.93%, 18.14%] |
| Round duration | 701,914.5 seconds / 11,495 rounds | 61.06 s [60.57 s, 61.56 s] |

The last retake denominator is **exploded** rounds with at least two CTs
alive at plant. It is not all plants, all rounds, or a count of CTs stationary
at the wrong site. In 737 of the 762 no-six cases, every CT alive at plant
was dead by the last sampled tick; in the other 25 at least one CT remained
alive. Another 994 exploded rounds had no two-cell approach in the first ten
seconds but did have a CT within six cells later. The first-window
`no_approach` label therefore cannot be read as a full-round wrong-site hold.
The [selected exact-hash traces](TRACE-REVIEW.md) include a late successful
retake and defenders dying in transit; population-level cause attribution
still requires map-specific and action/route analysis.

The arm contains 549 overtime rounds (143 at a stage map point, 406 otherwise),
measured from public J-09 round headers. It has 561 all-ten gear rounds across
all lifecycle contexts, but only 37 regulation non-opening rounds satisfy the
[capability-matched CS2 filter](CONTROL.md). The active custom maps differ
from Mirage, so the reference verdict remains `N/A (cohort unmatched)`.
The report's exposed flash events are not distinct useful throws; effective
smoke visibility, survivor equipment, impact armor and opening-victim
visibility remain unobserved. These gaps and the other seven control arms
remain open in the [acceptance ledger](ACCEPTANCE.md).
