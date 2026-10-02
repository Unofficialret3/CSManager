# Gate 4 physical survivor equipment — frozen control

The read-only [observer and protocol](../../../docs/j/gate4-equipment/PROTOCOL.md)
replayed all seven 500-match BO1 control arms and the 200-series active BO3
arm: **3,700 complete series, zero aborts or event-hash mismatches**. Every
round produced ten ordered end-round physical loadouts, and each player's
physical alive count matched the frozen, independently reconciled series
survival statistic. The [exact report](EQUIPMENT-REPORT.json.txt) has SHA-256
`318dda5f57694385deae539f6d1115118c63c871aba7844d8906feec1ba2242f`;
the [3,700 exact sidecar signatures](EQUIPMENT-SIGNATURES.jsonl.gz) have
SHA-256 `3eae5250dbb52320ebf1a93f89e56fecb982dcfe917cad34a7557430292d46ac`.
The original complete-control report has SHA-256
`9570bca091daf1e86ff330bdf10cbd463cdc290452f213143ac31a6d27bba023`.
Large raw sidecars remain under `generated/gate4-equipment-control/`.

| Arm | Rounds | CT survival | T survival | CT armored among survivors | T armored among survivors |
| --- | ---: | ---: | ---: | ---: | ---: |
| Map1 BO1 | 11,655 | 29.9% | 30.5% | 18.5% | 43.3% |
| Map2 BO1 | 11,200 | 37.2% | 26.5% | 22.3% | 43.3% |
| Map3 BO1 | 11,529 | 46.9% | 17.7% | 34.6% | 51.5% |
| Map4 BO1 | 11,128 | 37.8% | 19.4% | 21.8% | 34.8% |
| Map5 BO1 | 11,380 | 13.2% | 53.3% | 10.4% | 62.8% |
| Map6 BO1 | 11,442 | 24.7% | 27.0% | 13.4% | 35.7% |
| Map7 BO1 | 11,254 | 27.3% | 29.1% | 18.9% | 45.0% |
| Active BO3 | 11,495 | 36.3% | 26.5% | 23.6% | 44.3% |

Survival is living player-rounds divided by five player-rounds per side per
round; armored equipment counts physical armor **greater than zero at round
end** among those survivors. It is not the post-buy gear snapshot or armor
at the instant of a hit. The report also retains, by side, map and exact
post-buy armored-rifle stratum, surviving rifle/sniper category, kit
ownership, armor quantity and remaining smoke/flash inventory. Its 95%
pointwise intervals resample complete matches or BO3 series 2,000 times;
they do not treat the ten players or rounds in one match as independent.

The adverse Map5 cell is especially clear but descriptive: CTs survive
7,537/56,900 player-rounds, **13.25%** [12.79%, 13.71%], versus T
30,347/56,900, **53.33%** [52.79%, 53.90%]. Among surviving CTs,
787/7,537 retain armor, **10.44%** [8.96%, 12.05%], while 6,577/7,537
retain a rifle/sniper-category primary, **87.26%** [85.89%, 88.63%].
The active BO3 pool has CT survival 20,862/57,475, **36.30%**
[35.57%, 37.05%] and CT armor among survivors 4,916/20,862,
**23.56%** [22.24%, 24.79%]. These quantities confirm that Map5's
survivor imbalance is not explained merely by counting post-buy equipment;
they do not isolate map geometry, buy policy, combat or entry timing as a
cause. Remaining grenades are inventory, not useful utility effects.

This closes the *measurement* gap for physical survivor equipment in the
untreated control. Armor at impact, dynamic effective smoke occlusion,
distinct useful flash throws, exposed stopping time and effective bomb
coverage remain `N/A` until separately verified observers exist. No
professional CS2 fit or Gate 4 behavior acceptance follows from this report.
