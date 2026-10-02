# Gate 4 complete untreated-control impact report

All 3,700 complete control series were replayed with the read-only impact observer. Original event, Java-statistics and replay signatures match exactly. The reducer independently joined every firearm impact to its ordered damage event and reconciled pre-impact armor against post-buy inventory and prior impacts. Frozen runtime, source and content identities passed.

Machine report SHA-256: `a1835a68eb2d9ac4c00a14cca0b8e8a7b6b95152064135e4fc9436e72574912b`. [Exact report](IMPACT-REPORT.json.txt), [3,700 input signatures](IMPACT-SIGNATURES.jsonl.gz) (SHA-256 `4bfa31a5c8c65db280b034c796a93562745f971ba333a390fae1b2d319cfa905`), and [runtime/source snapshot](IMPACT-RUNTIME.json.txt). Raw sidecars remain in `generated/gate4-impact-control/`.

Each table cell retains numerator/denominator, value and pointwise 95% interval. Intervals use 2,000 whole-match/BO3-series resamples. Opening side means victim side. Fire-first openings are excluded from firearm opening denominators. Armor damage is a descriptive expected-impact quantum; it is neither a discrete CS2 bullet count nor an isolated causal armor effect.

## active-bo3

Complete series: 200; rounds: 11495; rounds without death: 0. Unplayed registered maps: Map4, Map5, Map6, Map7.

### Map1 (200/200 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 801 / 2664 | 0.300676 [0.282286, 0.318148] |
| CT | `openingWithVisibleSupport` | 670 / 2664 | 0.251502 [0.234808, 0.269202] |
| CT | `knownArmorImpactFraction` | 47057 / 47057 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 258552.27061875543 / 8058 | 32.086407 [31.781324, 32.350114] |
| CT | `unarmoredHealthDamagePerImpact` | 1430487.0387588048 / 38999 | 36.680095 [36.575937, 36.787644] |
| CT | `armorConsumedPerKnownImpact` | 16316 / 47057 | 0.346728 [0.321502, 0.373644] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 1377 / 1879 | 0.732837 [0.714515, 0.751181] |
| T | `openingWithVisibleSupport` | 1522 / 1879 | 0.810005 [0.793344, 0.825991] |
| T | `knownArmorImpactFraction` | 52793 / 52793 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 648820.0111394922 / 23293 | 27.854721 [27.514188, 28.182644] |
| T | `unarmoredHealthDamagePerImpact` | 1070139.0552405515 / 29500 | 36.275900 [36.179967, 36.374964] |
| T | `armorConsumedPerKnownImpact` | 135273 / 52793 | 2.562328 [2.500410, 2.623397] |
| T | Fire-first excluded openings | 0 | — |

### Map2 (200/200 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 2351 / 3243 | 0.724946 [0.709226, 0.740019] |
| CT | `openingWithVisibleSupport` | 873 / 3243 | 0.269195 [0.253928, 0.282996] |
| CT | `knownArmorImpactFraction` | 41485 / 41485 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 262412.48512593284 / 8086 | 32.452694 [32.199952, 32.677867] |
| CT | `unarmoredHealthDamagePerImpact` | 1229925.6635674825 / 33399 | 36.825224 [36.716078, 36.934162] |
| CT | `armorConsumedPerKnownImpact` | 14167 / 41485 | 0.341497 [0.317495, 0.366209] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 1173 / 1241 | 0.945205 [0.932806, 0.957851] |
| T | `openingWithVisibleSupport` | 1018 / 1241 | 0.820306 [0.798347, 0.842023] |
| T | `knownArmorImpactFraction` | 54101 / 54101 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 631209.6364452569 / 22371 | 28.215531 [27.890309, 28.527399] |
| T | `unarmoredHealthDamagePerImpact` | 1171704.3970127914 / 31730 | 36.927337 [36.807644, 37.050798] |
| T | `armorConsumedPerKnownImpact` | 127522 / 54101 | 2.357110 [2.287658, 2.425876] |
| T | Fire-first excluded openings | 0 | — |

### Map3 (107/200 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 266 / 700 | 0.380000 [0.338196, 0.418487] |
| CT | `openingWithVisibleSupport` | 262 / 700 | 0.374286 [0.340136, 0.409884] |
| CT | `knownArmorImpactFraction` | 20294 / 20294 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 222162.54014563115 / 6603 | 33.645697 [33.495918, 33.776336] |
| CT | `unarmoredHealthDamagePerImpact` | 508952.53934129333 / 13691 | 37.174241 [36.995565, 37.358930] |
| CT | `armorConsumedPerKnownImpact` | 5523 / 20294 | 0.272149 [0.240410, 0.303136] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 1051 / 1768 | 0.594457 [0.568700, 0.619104] |
| T | `openingWithVisibleSupport` | 690 / 1768 | 0.390271 [0.369255, 0.411331] |
| T | `knownArmorImpactFraction` | 31747 / 31747 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 470045.89910364005 / 15793 | 29.762927 [29.396695, 30.115378] |
| T | `unarmoredHealthDamagePerImpact` | 593787.6792944572 / 15954 | 37.218734 [37.051216, 37.389469] |
| T | `armorConsumedPerKnownImpact` | 78547 / 31747 | 2.474155 [2.405557, 2.535066] |
| T | Fire-first excluded openings | 0 | — |

## map1-bo1

Complete series: 500; rounds: 11655; rounds without death: 0. Unplayed registered maps: Map2, Map3, Map4, Map5, Map6, Map7.

### Map1 (500/500 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 2037 / 6929 | 0.293982 [0.283482, 0.304560] |
| CT | `openingWithVisibleSupport` | 1671 / 6929 | 0.241160 [0.231557, 0.251183] |
| CT | `knownArmorImpactFraction` | 120776 / 120776 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 703276.779133703 / 21952 | 32.037025 [31.864390, 32.197514] |
| CT | `unarmoredHealthDamagePerImpact` | 3609717.201949171 / 98824 | 36.526726 [36.463635, 36.592943] |
| CT | `armorConsumedPerKnownImpact` | 43442 / 120776 | 0.359691 [0.342967, 0.376611] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 3426 / 4726 | 0.724926 [0.711914, 0.737858] |
| T | `openingWithVisibleSupport` | 3807 / 4726 | 0.805544 [0.793838, 0.816616] |
| T | `knownArmorImpactFraction` | 136015 / 136015 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 1682303.8570316776 / 60581 | 27.769496 [27.540156, 27.990106] |
| T | `unarmoredHealthDamagePerImpact` | 2730605.972675417 / 75434 | 36.198610 [36.138752, 36.258554] |
| T | `armorConsumedPerKnownImpact` | 349030 / 136015 | 2.566114 [2.522937, 2.608964] |
| T | Fire-first excluded openings | 0 | — |

## map2-bo1

Complete series: 500; rounds: 11200; rounds without death: 0. Unplayed registered maps: Map1, Map3, Map4, Map5, Map6, Map7.

### Map2 (500/500 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 5696 / 8048 | 0.707753 [0.697451, 0.717613] |
| CT | `openingWithVisibleSupport` | 1936 / 8048 | 0.240557 [0.231373, 0.249600] |
| CT | `knownArmorImpactFraction` | 103735 / 103735 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 681649.7163459219 / 20950 | 32.536979 [32.398121, 32.673713] |
| CT | `unarmoredHealthDamagePerImpact` | 3051784.563106862 / 82785 | 36.863980 [36.788723, 36.943037] |
| CT | `armorConsumedPerKnownImpact` | 36030 / 103735 | 0.347327 [0.331603, 0.363628] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 2997 / 3152 | 0.950825 [0.942712, 0.958844] |
| T | `openingWithVisibleSupport` | 2547 / 3152 | 0.808058 [0.793893, 0.822571] |
| T | `knownArmorImpactFraction` | 134678 / 134678 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 1582225.7667434025 / 55378 | 28.571378 [28.381304, 28.743276] |
| T | `unarmoredHealthDamagePerImpact` | 2939498.0351556926 / 79300 | 37.068071 [36.993113, 37.144747] |
| T | `armorConsumedPerKnownImpact` | 307838 / 134678 | 2.285733 [2.243786, 2.330096] |
| T | Fire-first excluded openings | 0 | — |

## map3-bo1

Complete series: 500; rounds: 11529; rounds without death: 0. Unplayed registered maps: Map1, Map2, Map4, Map5, Map6, Map7.

### Map3 (500/500 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 1219 / 3176 | 0.383816 [0.366180, 0.401372] |
| CT | `openingWithVisibleSupport` | 1286 / 3176 | 0.404912 [0.387561, 0.422279] |
| CT | `knownArmorImpactFraction` | 94688 / 94688 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 1056873.809166315 / 31319 | 33.745452 [33.669545, 33.816570] |
| CT | `unarmoredHealthDamagePerImpact` | 2344800.9512713486 / 63369 | 37.002335 [36.913239, 37.084324] |
| CT | `armorConsumedPerKnownImpact` | 23395 / 94688 | 0.247075 [0.232741, 0.261321] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 4795 / 8353 | 0.574045 [0.563413, 0.584793] |
| T | `openingWithVisibleSupport` | 3400 / 8353 | 0.407039 [0.396926, 0.417572] |
| T | `knownArmorImpactFraction` | 149260 / 149260 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 2265039.470222578 / 75600 | 29.960840 [29.766865, 30.139514] |
| T | `unarmoredHealthDamagePerImpact` | 2739242.1951645464 / 73660 | 37.187649 [37.096076, 37.275307] |
| T | `armorConsumedPerKnownImpact` | 368261 / 149260 | 2.467245 [2.428584, 2.506659] |
| T | Fire-first excluded openings | 0 | — |

## map4-bo1

Complete series: 500; rounds: 11128; rounds without death: 0. Unplayed registered maps: Map1, Map2, Map3, Map5, Map6, Map7.

### Map4 (500/500 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 2191 / 3744 | 0.585203 [0.569259, 0.601887] |
| CT | `openingWithVisibleSupport` | 626 / 3744 | 0.167201 [0.154059, 0.179784] |
| CT | `knownArmorImpactFraction` | 105082 / 105082 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 712495.513116648 / 21596 | 32.992013 [32.854053, 33.123373] |
| CT | `unarmoredHealthDamagePerImpact` | 3068283.8422014923 / 83486 | 36.752076 [36.683932, 36.822683] |
| CT | `armorConsumedPerKnownImpact` | 29428 / 105082 | 0.280048 [0.265672, 0.294513] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 6929 / 7384 | 0.938380 [0.932634, 0.944145] |
| T | `openingWithVisibleSupport` | 7049 / 7384 | 0.954632 [0.949878, 0.959391] |
| T | `knownArmorImpactFraction` | 142912 / 142912 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 1302470.745470422 / 45840 | 28.413411 [28.133351, 28.693574] |
| T | `unarmoredHealthDamagePerImpact` | 3507038.2345866943 / 97072 | 36.128217 [36.071371, 36.185210] |
| T | `armorConsumedPerKnownImpact` | 245065 / 142912 | 1.714797 [1.665551, 1.763247] |
| T | Fire-first excluded openings | 0 | — |

## map5-bo1

Complete series: 500; rounds: 11380; rounds without death: 0. Unplayed registered maps: Map1, Map2, Map3, Map4, Map6, Map7.

### Map5 (500/500 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 3063 / 8647 | 0.354227 [0.344515, 0.364130] |
| CT | `openingWithVisibleSupport` | 294 / 8647 | 0.034000 [0.030345, 0.037921] |
| CT | `knownArmorImpactFraction` | 136405 / 136405 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 420161.1897839099 / 13143 | 31.968439 [31.695624, 32.174942] |
| CT | `unarmoredHealthDamagePerImpact` | 4609069.9646096565 / 123262 | 37.392465 [37.324198, 37.459582] |
| CT | `armorConsumedPerKnownImpact` | 30608 / 136405 | 0.224391 [0.205853, 0.245166] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 2341 / 2733 | 0.856568 [0.844483, 0.870096] |
| T | `openingWithVisibleSupport` | 2188 / 2733 | 0.800585 [0.785139, 0.815068] |
| T | `knownArmorImpactFraction` | 95386 / 95386 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 1838194.6533669068 / 59349 | 30.972631 [30.820397, 31.122833] |
| T | `unarmoredHealthDamagePerImpact` | 1392869.578146965 / 36037 | 38.651097 [38.512855, 38.796889] |
| T | `armorConsumedPerKnownImpact` | 274044 / 95386 | 2.873000 [2.838804, 2.908062] |
| T | Fire-first excluded openings | 0 | — |

## map6-bo1

Complete series: 500; rounds: 11442; rounds without death: 0. Unplayed registered maps: Map1, Map2, Map3, Map4, Map5, Map7.

### Map6 (500/500 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 1490 / 5771 | 0.258187 [0.245828, 0.271113] |
| CT | `openingWithVisibleSupport` | 1009 / 5771 | 0.174840 [0.164568, 0.184902] |
| CT | `knownArmorImpactFraction` | 125710 / 125710 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 560790.6585658728 / 17619 | 31.828745 [31.608190, 32.033642] |
| CT | `unarmoredHealthDamagePerImpact` | 3898394.206794088 / 108091 | 36.065854 [36.008291, 36.119469] |
| CT | `armorConsumedPerKnownImpact` | 37416 / 125710 | 0.297637 [0.280969, 0.313260] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 4905 / 5671 | 0.864927 [0.855829, 0.874797] |
| T | `openingWithVisibleSupport` | 3894 / 5671 | 0.686651 [0.674090, 0.699324] |
| T | `knownArmorImpactFraction` | 138187 / 138187 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 1322109.4547456435 / 48017 | 27.534195 [27.260577, 27.786724] |
| T | `unarmoredHealthDamagePerImpact` | 3243321.6783169745 / 90170 | 35.968966 [35.907868, 36.031796] |
| T | `armorConsumedPerKnownImpact` | 271003 / 138187 | 1.961132 [1.921623, 2.000147] |
| T | Fire-first excluded openings | 0 | — |

## map7-bo1

Complete series: 500; rounds: 11254; rounds without death: 0. Unplayed registered maps: Map1, Map2, Map3, Map4, Map5, Map6.

### Map7 (500/500 series played)

| Victim side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- |
| CT | `openingVictimSeesShooter` | 2749 / 5043 | 0.545112 [0.531356, 0.559719] |
| CT | `openingWithVisibleSupport` | 1015 / 5043 | 0.201269 [0.190002, 0.211647] |
| CT | `knownArmorImpactFraction` | 118663 / 118663 | 1.000000 [1.000000, 1.000000] |
| CT | `armoredHealthDamagePerImpact` | 695720.4369857687 / 21189 | 32.834038 [32.711942, 32.944887] |
| CT | `unarmoredHealthDamagePerImpact` | 3595788.0595432254 / 97474 | 36.889715 [36.823686, 36.955082] |
| CT | `armorConsumedPerKnownImpact` | 30662 / 118663 | 0.258396 [0.243402, 0.273092] |
| CT | Fire-first excluded openings | 0 | — |
| T | `openingVictimSeesShooter` | 3089 / 6211 | 0.497343 [0.484498, 0.510201] |
| T | `openingWithVisibleSupport` | 4695 / 6211 | 0.755917 [0.744060, 0.767038] |
| T | `knownArmorImpactFraction` | 133762 / 133762 | 1.000000 [1.000000, 1.000000] |
| T | `armoredHealthDamagePerImpact` | 1682692.727788998 / 59170 | 28.438275 [28.215228, 28.660963] |
| T | `unarmoredHealthDamagePerImpact` | 2740341.1574365054 / 74592 | 36.737735 [36.668446, 36.805574] |
| T | `armorConsumedPerKnownImpact` | 324811 / 133762 | 2.428276 [2.387532, 2.467752] |
| T | Fire-first excluded openings | 0 | — |

These observations close the untreated-control armor-at-impact and firearm opening visibility/support measurement gaps. They do not establish policy improvement, useful flash throws, smoke occlusion, exposed stopping, bomb coverage, role legibility or full Gate 4 acceptance. BO3 per-map intervals retain complete series including series that did not play the map.
