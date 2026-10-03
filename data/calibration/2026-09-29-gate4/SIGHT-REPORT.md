# SIGHT complete control report

All 3,700 untouched control units (7 × 500 BO1 + 200 BO3) were captured and independently reconciled against exact event, statistics and replay signatures. Report SHA-256: `b5a4cf05ceada007b3a7ffaec7cdf2079680471fc8e7dbd8bbb6eea0823a64ad`.

[Machine report](SIGHT-REPORT.json.txt); [complete signature inventory](SIGHT-SIGNATURES.json.gz); [frozen runtime](SIGHT-RUNTIME.json.txt). All cells use 2,000 whole-series bootstrap samples, seed 20261002. BO3 map cells retain empty/unplayed series. Values below use the machine metric units; fractions are 0–1, tick quantities are 100 ms sampled intervals.

Directed sight and smoke occlusion are physical observations, not fire eligibility, intentional bomb cover or tactical value. Movement exposure uses sampled alive player ticks; bomb-phase sight uses physical bomb coordinates. Overlapping smoke attribution is not additive.

| Arm | Map cell | Side | Metric | Numerator / denominator | Value [95% CI] |
| --- | --- | --- | --- | --- | --- |
| active-bo3 | all | CT | aliveExposedFraction | 537084 / 24498832 | 0.021923 [0.021664, 0.022189] |
| active-bo3 | all | CT | bombPhasePlayerSightFraction | 768490 / 6510496 | 0.118039 [0.114152, 0.121696] |
| active-bo3 | all | CT | enemySightOccludingSmokeFraction | 36 / 189 | 0.190476 [0.140704, 0.246073] |
| active-bo3 | all | CT | friendlySightOccludingSmokeFraction | 41 / 189 | 0.216931 [0.164773, 0.269663] |
| active-bo3 | all | CT | justStoppedExposedFraction | 10956 / 128484 | 0.085271 [0.083455, 0.087073] |
| active-bo3 | all | CT | smokeOccludedEligibleSightFraction | 18724 / 1055822 | 0.017734 [0.014171, 0.021510] |
| active-bo3 | all | CT | standingExposedFraction | 268622 / 15171781 | 0.017705 [0.017314, 0.018113] |
| active-bo3 | all | T | aliveExposedFraction | 808318 / 25584146 | 0.031594 [0.031200, 0.032003] |
| active-bo3 | all | T | bombPhasePlayerSightFraction | 2915730 / 8327793 | 0.350120 [0.346821, 0.353262] |
| active-bo3 | all | T | enemySightOccludingSmokeFraction | 171 / 383 | 0.446475 [0.395990, 0.496084] |
| active-bo3 | all | T | friendlySightOccludingSmokeFraction | 144 / 383 | 0.375979 [0.329640, 0.420673] |
| active-bo3 | all | T | justStoppedExposedFraction | 17674 / 104334 | 0.169398 [0.166097, 0.172550] |
| active-bo3 | all | T | smokeOccludedEligibleSightFraction | 15074 / 851873 | 0.017695 [0.013180, 0.022484] |
| active-bo3 | all | T | standingExposedFraction | 421179 / 13652916 | 0.030849 [0.030261, 0.031451] |
| active-bo3 | all | CT defuser | defuserSeenByEnemyFraction | 16659 / 325475 | 0.051184 [0.048102, 0.054488] |
| active-bo3 | Map1 | CT | aliveExposedFraction | 235633 / 9199441 | 0.025614 [0.025201, 0.026061] |
| active-bo3 | Map1 | CT | bombPhasePlayerSightFraction | 222031 / 2459404 | 0.090278 [0.086798, 0.093800] |
| active-bo3 | Map1 | CT | enemySightOccludingSmokeFraction | 16 / 107 | 0.149533 [0.082569, 0.212598] |
| active-bo3 | Map1 | CT | friendlySightOccludingSmokeFraction | 16 / 107 | 0.149533 [0.083969, 0.216981] |
| active-bo3 | Map1 | CT | justStoppedExposedFraction | 3560 / 48914 | 0.072781 [0.070273, 0.075255] |
| active-bo3 | Map1 | CT | smokeOccludedEligibleSightFraction | 3455 / 404557 | 0.008540 [0.005163, 0.012209] |
| active-bo3 | Map1 | CT | standingExposedFraction | 114737 / 4666814 | 0.024586 [0.023757, 0.025467] |
| active-bo3 | Map1 | T | aliveExposedFraction | 320929 / 10270827 | 0.031247 [0.030808, 0.031719] |
| active-bo3 | Map1 | T | bombPhasePlayerSightFraction | 1248239 / 3707265 | 0.336701 [0.333153, 0.340095] |
| active-bo3 | Map1 | T | enemySightOccludingSmokeFraction | 42 / 104 | 0.403846 [0.311828, 0.489796] |
| active-bo3 | Map1 | T | friendlySightOccludingSmokeFraction | 28 / 104 | 0.269231 [0.187500, 0.349206] |
| active-bo3 | Map1 | T | justStoppedExposedFraction | 5906 / 41760 | 0.141427 [0.136780, 0.146040] |
| active-bo3 | Map1 | T | smokeOccludedEligibleSightFraction | 1995 / 348277 | 0.005728 [0.003357, 0.008345] |
| active-bo3 | Map1 | T | standingExposedFraction | 175285 / 5698006 | 0.030763 [0.030048, 0.031540] |
| active-bo3 | Map1 | CT defuser | defuserSeenByEnemyFraction | 8633 / 106688 | 0.080918 [0.074465, 0.087540] |
| active-bo3 | Map2 | CT | aliveExposedFraction | 202442 / 9816098 | 0.020623 [0.020268, 0.020961] |
| active-bo3 | Map2 | CT | bombPhasePlayerSightFraction | 231723 / 2567926 | 0.090237 [0.086962, 0.093678] |
| active-bo3 | Map2 | CT | enemySightOccludingSmokeFraction | 20 / 68 | 0.294118 [0.195122, 0.400000] |
| active-bo3 | Map2 | CT | friendlySightOccludingSmokeFraction | 25 / 68 | 0.367647 [0.258065, 0.478873] |
| active-bo3 | Map2 | CT | justStoppedExposedFraction | 4869 / 47217 | 0.103120 [0.099906, 0.106425] |
| active-bo3 | Map2 | CT | smokeOccludedEligibleSightFraction | 5033 / 483167 | 0.010417 [0.006873, 0.014530] |
| active-bo3 | Map2 | CT | standingExposedFraction | 104205 / 6439207 | 0.016183 [0.015726, 0.016655] |
| active-bo3 | Map2 | T | aliveExposedFraction | 366818 / 10179918 | 0.036033 [0.035352, 0.036712] |
| active-bo3 | Map2 | T | bombPhasePlayerSightFraction | 1299053 / 3356056 | 0.387077 [0.381605, 0.392573] |
| active-bo3 | Map2 | T | enemySightOccludingSmokeFraction | 31 / 93 | 0.333333 [0.241379, 0.435644] |
| active-bo3 | Map2 | T | friendlySightOccludingSmokeFraction | 27 / 93 | 0.290323 [0.206897, 0.377358] |
| active-bo3 | Map2 | T | justStoppedExposedFraction | 8152 / 42195 | 0.193198 [0.187488, 0.199005] |
| active-bo3 | Map2 | T | smokeOccludedEligibleSightFraction | 3476 / 352698 | 0.009855 [0.005620, 0.014387] |
| active-bo3 | Map2 | T | standingExposedFraction | 184693 / 5360144 | 0.034457 [0.033302, 0.035619] |
| active-bo3 | Map2 | CT defuser | defuserSeenByEnemyFraction | 7093 / 116575 | 0.060845 [0.056123, 0.065518] |
| active-bo3 | Map3 | CT | aliveExposedFraction | 99009 / 5483293 | 0.018056 [0.017641, 0.018507] |
| active-bo3 | Map3 | CT | bombPhasePlayerSightFraction | 314736 / 1483166 | 0.212206 [0.204931, 0.219809] |
| active-bo3 | Map3 | CT | enemySightOccludingSmokeFraction | 0 / 14 | 0.000000 [0.000000, 0.000000] |
| active-bo3 | Map3 | CT | friendlySightOccludingSmokeFraction | 0 / 14 | 0.000000 [0.000000, 0.000000] |
| active-bo3 | Map3 | CT | justStoppedExposedFraction | 2527 / 32353 | 0.078107 [0.074982, 0.081374] |
| active-bo3 | Map3 | CT | smokeOccludedEligibleSightFraction | 10236 / 168098 | 0.060893 [0.044405, 0.080826] |
| active-bo3 | Map3 | CT | standingExposedFraction | 49680 / 4065760 | 0.012219 [0.011793, 0.012662] |
| active-bo3 | Map3 | T | aliveExposedFraction | 120571 / 5133401 | 0.023488 [0.022850, 0.024127] |
| active-bo3 | Map3 | T | bombPhasePlayerSightFraction | 368438 / 1264472 | 0.291377 [0.282921, 0.299407] |
| active-bo3 | Map3 | T | enemySightOccludingSmokeFraction | 98 / 186 | 0.526882 [0.464455, 0.592593] |
| active-bo3 | Map3 | T | friendlySightOccludingSmokeFraction | 89 / 186 | 0.478495 [0.411043, 0.541237] |
| active-bo3 | Map3 | T | justStoppedExposedFraction | 3616 / 20379 | 0.177438 [0.171236, 0.183259] |
| active-bo3 | Map3 | T | smokeOccludedEligibleSightFraction | 9603 / 150898 | 0.063639 [0.044594, 0.084238] |
| active-bo3 | Map3 | T | standingExposedFraction | 61201 / 2594766 | 0.023586 [0.022398, 0.024828] |
| active-bo3 | Map3 | CT defuser | defuserSeenByEnemyFraction | 933 / 102212 | 0.009128 [0.007686, 0.010738] |
| map1-bo1 | all | CT | aliveExposedFraction | 604384 / 24137455 | 0.025039 [0.024762, 0.025312] |
| map1-bo1 | all | CT | bombPhasePlayerSightFraction | 569431 / 6277163 | 0.090715 [0.088629, 0.092933] |
| map1-bo1 | all | CT | enemySightOccludingSmokeFraction | 30 / 247 | 0.121457 [0.082305, 0.161572] |
| map1-bo1 | all | CT | friendlySightOccludingSmokeFraction | 34 / 247 | 0.137652 [0.094262, 0.179039] |
| map1-bo1 | all | CT | justStoppedExposedFraction | 9201 / 126398 | 0.072794 [0.071230, 0.074488] |
| map1-bo1 | all | CT | smokeOccludedEligibleSightFraction | 9598 / 1038713 | 0.009240 [0.006796, 0.011758] |
| map1-bo1 | all | CT | standingExposedFraction | 289293 / 12464445 | 0.023209 [0.022739, 0.023678] |
| map1-bo1 | all | T | aliveExposedFraction | 818011 / 26803558 | 0.030519 [0.030170, 0.030858] |
| map1-bo1 | all | T | bombPhasePlayerSightFraction | 3165181 / 9441857 | 0.335229 [0.332573, 0.337743] |
| map1-bo1 | all | T | enemySightOccludingSmokeFraction | 118 / 257 | 0.459144 [0.401544, 0.520362] |
| map1-bo1 | all | T | friendlySightOccludingSmokeFraction | 101 / 257 | 0.392996 [0.328125, 0.453875] |
| map1-bo1 | all | T | justStoppedExposedFraction | 15274 / 109317 | 0.139722 [0.136931, 0.142671] |
| map1-bo1 | all | T | smokeOccludedEligibleSightFraction | 8688 / 890521 | 0.009756 [0.007089, 0.012767] |
| map1-bo1 | all | T | standingExposedFraction | 446495 / 15048896 | 0.029670 [0.029110, 0.030270] |
| map1-bo1 | all | CT defuser | defuserSeenByEnemyFraction | 21576 / 275545 | 0.078303 [0.074243, 0.082005] |
| map1-bo1 | Map1 | CT | aliveExposedFraction | 604384 / 24137455 | 0.025039 [0.024762, 0.025312] |
| map1-bo1 | Map1 | CT | bombPhasePlayerSightFraction | 569431 / 6277163 | 0.090715 [0.088629, 0.092933] |
| map1-bo1 | Map1 | CT | enemySightOccludingSmokeFraction | 30 / 247 | 0.121457 [0.082305, 0.161572] |
| map1-bo1 | Map1 | CT | friendlySightOccludingSmokeFraction | 34 / 247 | 0.137652 [0.094262, 0.179039] |
| map1-bo1 | Map1 | CT | justStoppedExposedFraction | 9201 / 126398 | 0.072794 [0.071230, 0.074488] |
| map1-bo1 | Map1 | CT | smokeOccludedEligibleSightFraction | 9598 / 1038713 | 0.009240 [0.006796, 0.011758] |
| map1-bo1 | Map1 | CT | standingExposedFraction | 289293 / 12464445 | 0.023209 [0.022739, 0.023678] |
| map1-bo1 | Map1 | T | aliveExposedFraction | 818011 / 26803558 | 0.030519 [0.030170, 0.030858] |
| map1-bo1 | Map1 | T | bombPhasePlayerSightFraction | 3165181 / 9441857 | 0.335229 [0.332573, 0.337743] |
| map1-bo1 | Map1 | T | enemySightOccludingSmokeFraction | 118 / 257 | 0.459144 [0.401544, 0.520362] |
| map1-bo1 | Map1 | T | friendlySightOccludingSmokeFraction | 101 / 257 | 0.392996 [0.328125, 0.453875] |
| map1-bo1 | Map1 | T | justStoppedExposedFraction | 15274 / 109317 | 0.139722 [0.136931, 0.142671] |
| map1-bo1 | Map1 | T | smokeOccludedEligibleSightFraction | 8688 / 890521 | 0.009756 [0.007089, 0.012767] |
| map1-bo1 | Map1 | T | standingExposedFraction | 446495 / 15048896 | 0.029670 [0.029110, 0.030270] |
| map1-bo1 | Map1 | CT defuser | defuserSeenByEnemyFraction | 21576 / 275545 | 0.078303 [0.074243, 0.082005] |
| map2-bo1 | all | CT | aliveExposedFraction | 504425 / 24603010 | 0.020503 [0.020266, 0.020738] |
| map2-bo1 | all | CT | bombPhasePlayerSightFraction | 587695 / 6476133 | 0.090748 [0.088655, 0.092717] |
| map2-bo1 | all | CT | enemySightOccludingSmokeFraction | 29 / 127 | 0.228346 [0.155738, 0.307087] |
| map2-bo1 | all | CT | friendlySightOccludingSmokeFraction | 42 / 127 | 0.330709 [0.252033, 0.412698] |
| map2-bo1 | all | CT | justStoppedExposedFraction | 11835 / 119139 | 0.099338 [0.097292, 0.101293] |
| map2-bo1 | all | CT | smokeOccludedEligibleSightFraction | 10643 / 1187256 | 0.008964 [0.006613, 0.011563] |
| map2-bo1 | all | CT | standingExposedFraction | 262038 / 16185496 | 0.016190 [0.015906, 0.016494] |
| map2-bo1 | all | T | aliveExposedFraction | 910150 / 25567968 | 0.035597 [0.035180, 0.036012] |
| map2-bo1 | all | T | bombPhasePlayerSightFraction | 3241687 / 8392932 | 0.386240 [0.382496, 0.390105] |
| map2-bo1 | all | T | enemySightOccludingSmokeFraction | 89 / 233 | 0.381974 [0.324201, 0.444915] |
| map2-bo1 | all | T | friendlySightOccludingSmokeFraction | 66 / 233 | 0.283262 [0.229075, 0.339056] |
| map2-bo1 | all | T | justStoppedExposedFraction | 20776 / 104607 | 0.198610 [0.194568, 0.202665] |
| map2-bo1 | all | T | smokeOccludedEligibleSightFraction | 5090 / 866887 | 0.005872 [0.003869, 0.007988] |
| map2-bo1 | all | T | standingExposedFraction | 463446 / 13527860 | 0.034259 [0.033566, 0.034961] |
| map2-bo1 | all | CT defuser | defuserSeenByEnemyFraction | 18088 / 291450 | 0.062062 [0.059106, 0.064996] |
| map2-bo1 | Map2 | CT | aliveExposedFraction | 504425 / 24603010 | 0.020503 [0.020266, 0.020738] |
| map2-bo1 | Map2 | CT | bombPhasePlayerSightFraction | 587695 / 6476133 | 0.090748 [0.088655, 0.092717] |
| map2-bo1 | Map2 | CT | enemySightOccludingSmokeFraction | 29 / 127 | 0.228346 [0.155738, 0.307087] |
| map2-bo1 | Map2 | CT | friendlySightOccludingSmokeFraction | 42 / 127 | 0.330709 [0.252033, 0.412698] |
| map2-bo1 | Map2 | CT | justStoppedExposedFraction | 11835 / 119139 | 0.099338 [0.097292, 0.101293] |
| map2-bo1 | Map2 | CT | smokeOccludedEligibleSightFraction | 10643 / 1187256 | 0.008964 [0.006613, 0.011563] |
| map2-bo1 | Map2 | CT | standingExposedFraction | 262038 / 16185496 | 0.016190 [0.015906, 0.016494] |
| map2-bo1 | Map2 | T | aliveExposedFraction | 910150 / 25567968 | 0.035597 [0.035180, 0.036012] |
| map2-bo1 | Map2 | T | bombPhasePlayerSightFraction | 3241687 / 8392932 | 0.386240 [0.382496, 0.390105] |
| map2-bo1 | Map2 | T | enemySightOccludingSmokeFraction | 89 / 233 | 0.381974 [0.324201, 0.444915] |
| map2-bo1 | Map2 | T | friendlySightOccludingSmokeFraction | 66 / 233 | 0.283262 [0.229075, 0.339056] |
| map2-bo1 | Map2 | T | justStoppedExposedFraction | 20776 / 104607 | 0.198610 [0.194568, 0.202665] |
| map2-bo1 | Map2 | T | smokeOccludedEligibleSightFraction | 5090 / 866887 | 0.005872 [0.003869, 0.007988] |
| map2-bo1 | Map2 | T | standingExposedFraction | 463446 / 13527860 | 0.034259 [0.033566, 0.034961] |
| map2-bo1 | Map2 | CT defuser | defuserSeenByEnemyFraction | 18088 / 291450 | 0.062062 [0.059106, 0.064996] |
| map3-bo1 | all | CT | aliveExposedFraction | 459501 / 25574465 | 0.017967 [0.017742, 0.018196] |
| map3-bo1 | all | CT | bombPhasePlayerSightFraction | 1470350 / 6801840 | 0.216169 [0.212778, 0.219350] |
| map3-bo1 | all | CT | enemySightOccludingSmokeFraction | 19 / 79 | 0.240506 [0.138298, 0.352113] |
| map3-bo1 | all | CT | friendlySightOccludingSmokeFraction | 18 / 79 | 0.227848 [0.134615, 0.338462] |
| map3-bo1 | all | CT | justStoppedExposedFraction | 12012 / 151233 | 0.079427 [0.077952, 0.080928] |
| map3-bo1 | all | CT | smokeOccludedEligibleSightFraction | 52256 / 792919 | 0.065903 [0.058030, 0.073855] |
| map3-bo1 | all | CT | standingExposedFraction | 230666 / 18918833 | 0.012192 [0.011972, 0.012410] |
| map3-bo1 | all | T | aliveExposedFraction | 570010 / 23694175 | 0.024057 [0.023746, 0.024362] |
| map3-bo1 | all | T | bombPhasePlayerSightFraction | 1614688 / 5665970 | 0.284980 [0.280726, 0.289115] |
| map3-bo1 | all | T | enemySightOccludingSmokeFraction | 520 / 962 | 0.540541 [0.509259, 0.571429] |
| map3-bo1 | all | T | friendlySightOccludingSmokeFraction | 446 / 962 | 0.463617 [0.430601, 0.493802] |
| map3-bo1 | all | T | justStoppedExposedFraction | 17071 / 97493 | 0.175100 [0.172128, 0.178081] |
| map3-bo1 | all | T | smokeOccludedEligibleSightFraction | 41817 / 705830 | 0.059245 [0.051751, 0.067094] |
| map3-bo1 | all | T | standingExposedFraction | 292022 / 11816699 | 0.024713 [0.024139, 0.025308] |
| map3-bo1 | all | CT defuser | defuserSeenByEnemyFraction | 3903 / 490180 | 0.007962 [0.007322, 0.008615] |
| map3-bo1 | Map3 | CT | aliveExposedFraction | 459501 / 25574465 | 0.017967 [0.017742, 0.018196] |
| map3-bo1 | Map3 | CT | bombPhasePlayerSightFraction | 1470350 / 6801840 | 0.216169 [0.212778, 0.219350] |
| map3-bo1 | Map3 | CT | enemySightOccludingSmokeFraction | 19 / 79 | 0.240506 [0.138298, 0.352113] |
| map3-bo1 | Map3 | CT | friendlySightOccludingSmokeFraction | 18 / 79 | 0.227848 [0.134615, 0.338462] |
| map3-bo1 | Map3 | CT | justStoppedExposedFraction | 12012 / 151233 | 0.079427 [0.077952, 0.080928] |
| map3-bo1 | Map3 | CT | smokeOccludedEligibleSightFraction | 52256 / 792919 | 0.065903 [0.058030, 0.073855] |
| map3-bo1 | Map3 | CT | standingExposedFraction | 230666 / 18918833 | 0.012192 [0.011972, 0.012410] |
| map3-bo1 | Map3 | T | aliveExposedFraction | 570010 / 23694175 | 0.024057 [0.023746, 0.024362] |
| map3-bo1 | Map3 | T | bombPhasePlayerSightFraction | 1614688 / 5665970 | 0.284980 [0.280726, 0.289115] |
| map3-bo1 | Map3 | T | enemySightOccludingSmokeFraction | 520 / 962 | 0.540541 [0.509259, 0.571429] |
| map3-bo1 | Map3 | T | friendlySightOccludingSmokeFraction | 446 / 962 | 0.463617 [0.430601, 0.493802] |
| map3-bo1 | Map3 | T | justStoppedExposedFraction | 17071 / 97493 | 0.175100 [0.172128, 0.178081] |
| map3-bo1 | Map3 | T | smokeOccludedEligibleSightFraction | 41817 / 705830 | 0.059245 [0.051751, 0.067094] |
| map3-bo1 | Map3 | T | standingExposedFraction | 292022 / 11816699 | 0.024713 [0.024139, 0.025308] |
| map3-bo1 | Map3 | CT defuser | defuserSeenByEnemyFraction | 3903 / 490180 | 0.007962 [0.007322, 0.008615] |
| map4-bo1 | all | CT | aliveExposedFraction | 627015 / 17553597 | 0.035720 [0.035244, 0.036203] |
| map4-bo1 | all | CT | bombPhasePlayerSightFraction | 351694 / 2258348 | 0.155731 [0.150925, 0.160423] |
| map4-bo1 | all | CT | enemySightOccludingSmokeFraction | 26 / 114 | 0.228070 [0.153846, 0.311475] |
| map4-bo1 | all | CT | friendlySightOccludingSmokeFraction | 27 / 114 | 0.236842 [0.160584, 0.318584] |
| map4-bo1 | all | CT | justStoppedExposedFraction | 8736 / 121177 | 0.072093 [0.070381, 0.073796] |
| map4-bo1 | all | CT | smokeOccludedEligibleSightFraction | 13055 / 1364624 | 0.009567 [0.007599, 0.011874] |
| map4-bo1 | all | CT | standingExposedFraction | 424561 / 11163855 | 0.038030 [0.037223, 0.038891] |
| map4-bo1 | all | T | aliveExposedFraction | 1004222 / 18454394 | 0.054416 [0.053714, 0.055217] |
| map4-bo1 | all | T | bombPhasePlayerSightFraction | 1283955 / 3733670 | 0.343886 [0.337878, 0.349758] |
| map4-bo1 | all | T | enemySightOccludingSmokeFraction | 155 / 852 | 0.181925 [0.155604, 0.208229] |
| map4-bo1 | all | T | friendlySightOccludingSmokeFraction | 157 / 852 | 0.184272 [0.156934, 0.210587] |
| map4-bo1 | all | T | justStoppedExposedFraction | 15904 / 104073 | 0.152816 [0.149620, 0.156193] |
| map4-bo1 | all | T | smokeOccludedEligibleSightFraction | 12991 / 1275442 | 0.010185 [0.007604, 0.013145] |
| map4-bo1 | all | T | standingExposedFraction | 282340 / 9476631 | 0.029793 [0.029037, 0.030623] |
| map4-bo1 | all | CT defuser | defuserSeenByEnemyFraction | 2128 / 127272 | 0.016720 [0.014813, 0.018737] |
| map4-bo1 | Map4 | CT | aliveExposedFraction | 627015 / 17553597 | 0.035720 [0.035244, 0.036203] |
| map4-bo1 | Map4 | CT | bombPhasePlayerSightFraction | 351694 / 2258348 | 0.155731 [0.150925, 0.160423] |
| map4-bo1 | Map4 | CT | enemySightOccludingSmokeFraction | 26 / 114 | 0.228070 [0.153846, 0.311475] |
| map4-bo1 | Map4 | CT | friendlySightOccludingSmokeFraction | 27 / 114 | 0.236842 [0.160584, 0.318584] |
| map4-bo1 | Map4 | CT | justStoppedExposedFraction | 8736 / 121177 | 0.072093 [0.070381, 0.073796] |
| map4-bo1 | Map4 | CT | smokeOccludedEligibleSightFraction | 13055 / 1364624 | 0.009567 [0.007599, 0.011874] |
| map4-bo1 | Map4 | CT | standingExposedFraction | 424561 / 11163855 | 0.038030 [0.037223, 0.038891] |
| map4-bo1 | Map4 | T | aliveExposedFraction | 1004222 / 18454394 | 0.054416 [0.053714, 0.055217] |
| map4-bo1 | Map4 | T | bombPhasePlayerSightFraction | 1283955 / 3733670 | 0.343886 [0.337878, 0.349758] |
| map4-bo1 | Map4 | T | enemySightOccludingSmokeFraction | 155 / 852 | 0.181925 [0.155604, 0.208229] |
| map4-bo1 | Map4 | T | friendlySightOccludingSmokeFraction | 157 / 852 | 0.184272 [0.156934, 0.210587] |
| map4-bo1 | Map4 | T | justStoppedExposedFraction | 15904 / 104073 | 0.152816 [0.149620, 0.156193] |
| map4-bo1 | Map4 | T | smokeOccludedEligibleSightFraction | 12991 / 1275442 | 0.010185 [0.007604, 0.013145] |
| map4-bo1 | Map4 | T | standingExposedFraction | 282340 / 9476631 | 0.029793 [0.029037, 0.030623] |
| map4-bo1 | Map4 | CT defuser | defuserSeenByEnemyFraction | 2128 / 127272 | 0.016720 [0.014813, 0.018737] |
| map5-bo1 | all | CT | aliveExposedFraction | 586626 / 21094681 | 0.027809 [0.027503, 0.028127] |
| map5-bo1 | all | CT | bombPhasePlayerSightFraction | 464500 / 6209947 | 0.074799 [0.073058, 0.076552] |
| map5-bo1 | all | CT | enemySightOccludingSmokeFraction | 23 / 137 | 0.167883 [0.104348, 0.232759] |
| map5-bo1 | all | CT | friendlySightOccludingSmokeFraction | 30 / 137 | 0.218978 [0.144068, 0.292683] |
| map5-bo1 | all | CT | justStoppedExposedFraction | 14571 / 157058 | 0.092775 [0.091047, 0.094594] |
| map5-bo1 | all | CT | smokeOccludedEligibleSightFraction | 5923 / 956999 | 0.006189 [0.003928, 0.008788] |
| map5-bo1 | all | CT | standingExposedFraction | 270190 / 11633621 | 0.023225 [0.022707, 0.023749] |
| map5-bo1 | all | T | aliveExposedFraction | 805186 / 29969925 | 0.026866 [0.026538, 0.027194] |
| map5-bo1 | all | T | bombPhasePlayerSightFraction | 5309064 / 14335938 | 0.370333 [0.367641, 0.373006] |
| map5-bo1 | all | T | enemySightOccludingSmokeFraction | 53 / 196 | 0.270408 [0.201005, 0.336364] |
| map5-bo1 | all | T | friendlySightOccludingSmokeFraction | 50 / 196 | 0.255102 [0.189655, 0.318182] |
| map5-bo1 | all | T | justStoppedExposedFraction | 12422 / 160744 | 0.077278 [0.075833, 0.078700] |
| map5-bo1 | all | T | smokeOccludedEligibleSightFraction | 4683 / 1064684 | 0.004398 [0.002789, 0.006232] |
| map5-bo1 | all | T | standingExposedFraction | 532926 / 20032460 | 0.026603 [0.026126, 0.027071] |
| map5-bo1 | all | CT defuser | defuserSeenByEnemyFraction | 16542 / 165068 | 0.100213 [0.095514, 0.105062] |
| map5-bo1 | Map5 | CT | aliveExposedFraction | 586626 / 21094681 | 0.027809 [0.027503, 0.028127] |
| map5-bo1 | Map5 | CT | bombPhasePlayerSightFraction | 464500 / 6209947 | 0.074799 [0.073058, 0.076552] |
| map5-bo1 | Map5 | CT | enemySightOccludingSmokeFraction | 23 / 137 | 0.167883 [0.104348, 0.232759] |
| map5-bo1 | Map5 | CT | friendlySightOccludingSmokeFraction | 30 / 137 | 0.218978 [0.144068, 0.292683] |
| map5-bo1 | Map5 | CT | justStoppedExposedFraction | 14571 / 157058 | 0.092775 [0.091047, 0.094594] |
| map5-bo1 | Map5 | CT | smokeOccludedEligibleSightFraction | 5923 / 956999 | 0.006189 [0.003928, 0.008788] |
| map5-bo1 | Map5 | CT | standingExposedFraction | 270190 / 11633621 | 0.023225 [0.022707, 0.023749] |
| map5-bo1 | Map5 | T | aliveExposedFraction | 805186 / 29969925 | 0.026866 [0.026538, 0.027194] |
| map5-bo1 | Map5 | T | bombPhasePlayerSightFraction | 5309064 / 14335938 | 0.370333 [0.367641, 0.373006] |
| map5-bo1 | Map5 | T | enemySightOccludingSmokeFraction | 53 / 196 | 0.270408 [0.201005, 0.336364] |
| map5-bo1 | Map5 | T | friendlySightOccludingSmokeFraction | 50 / 196 | 0.255102 [0.189655, 0.318182] |
| map5-bo1 | Map5 | T | justStoppedExposedFraction | 12422 / 160744 | 0.077278 [0.075833, 0.078700] |
| map5-bo1 | Map5 | T | smokeOccludedEligibleSightFraction | 4683 / 1064684 | 0.004398 [0.002789, 0.006232] |
| map5-bo1 | Map5 | T | standingExposedFraction | 532926 / 20032460 | 0.026603 [0.026126, 0.027071] |
| map5-bo1 | Map5 | CT defuser | defuserSeenByEnemyFraction | 16542 / 165068 | 0.100213 [0.095514, 0.105062] |
| map6-bo1 | all | CT | aliveExposedFraction | 674901 / 20576146 | 0.032800 [0.032278, 0.033259] |
| map6-bo1 | all | CT | bombPhasePlayerSightFraction | 200459 / 2665231 | 0.075213 [0.072214, 0.078336] |
| map6-bo1 | all | CT | enemySightOccludingSmokeFraction | 9 / 71 | 0.126761 [0.053571, 0.212121] |
| map6-bo1 | all | CT | friendlySightOccludingSmokeFraction | 16 / 71 | 0.225352 [0.135802, 0.323529] |
| map6-bo1 | all | CT | justStoppedExposedFraction | 4787 / 100851 | 0.047466 [0.046171, 0.048744] |
| map6-bo1 | all | CT | smokeOccludedEligibleSightFraction | 8832 / 1023990 | 0.008625 [0.005546, 0.012069] |
| map6-bo1 | all | CT | standingExposedFraction | 410486 / 12961962 | 0.031669 [0.030850, 0.032406] |
| map6-bo1 | all | T | aliveExposedFraction | 726800 / 23047437 | 0.031535 [0.031118, 0.031939] |
| map6-bo1 | all | T | bombPhasePlayerSightFraction | 1308203 / 4968540 | 0.263297 [0.256955, 0.269377] |
| map6-bo1 | all | T | enemySightOccludingSmokeFraction | 57 / 218 | 0.261468 [0.201878, 0.325103] |
| map6-bo1 | all | T | friendlySightOccludingSmokeFraction | 61 / 218 | 0.279817 [0.220513, 0.339844] |
| map6-bo1 | all | T | justStoppedExposedFraction | 28446 / 151830 | 0.187354 [0.183085, 0.191456] |
| map6-bo1 | all | T | smokeOccludedEligibleSightFraction | 6463 / 1020377 | 0.006334 [0.003627, 0.009331] |
| map6-bo1 | all | T | standingExposedFraction | 369280 / 13986928 | 0.026402 [0.025804, 0.026940] |
| map6-bo1 | all | CT defuser | defuserSeenByEnemyFraction | 635 / 105487 | 0.006020 [0.004908, 0.007188] |
| map6-bo1 | Map6 | CT | aliveExposedFraction | 674901 / 20576146 | 0.032800 [0.032278, 0.033259] |
| map6-bo1 | Map6 | CT | bombPhasePlayerSightFraction | 200459 / 2665231 | 0.075213 [0.072214, 0.078336] |
| map6-bo1 | Map6 | CT | enemySightOccludingSmokeFraction | 9 / 71 | 0.126761 [0.053571, 0.212121] |
| map6-bo1 | Map6 | CT | friendlySightOccludingSmokeFraction | 16 / 71 | 0.225352 [0.135802, 0.323529] |
| map6-bo1 | Map6 | CT | justStoppedExposedFraction | 4787 / 100851 | 0.047466 [0.046171, 0.048744] |
| map6-bo1 | Map6 | CT | smokeOccludedEligibleSightFraction | 8832 / 1023990 | 0.008625 [0.005546, 0.012069] |
| map6-bo1 | Map6 | CT | standingExposedFraction | 410486 / 12961962 | 0.031669 [0.030850, 0.032406] |
| map6-bo1 | Map6 | T | aliveExposedFraction | 726800 / 23047437 | 0.031535 [0.031118, 0.031939] |
| map6-bo1 | Map6 | T | bombPhasePlayerSightFraction | 1308203 / 4968540 | 0.263297 [0.256955, 0.269377] |
| map6-bo1 | Map6 | T | enemySightOccludingSmokeFraction | 57 / 218 | 0.261468 [0.201878, 0.325103] |
| map6-bo1 | Map6 | T | friendlySightOccludingSmokeFraction | 61 / 218 | 0.279817 [0.220513, 0.339844] |
| map6-bo1 | Map6 | T | justStoppedExposedFraction | 28446 / 151830 | 0.187354 [0.183085, 0.191456] |
| map6-bo1 | Map6 | T | smokeOccludedEligibleSightFraction | 6463 / 1020377 | 0.006334 [0.003627, 0.009331] |
| map6-bo1 | Map6 | T | standingExposedFraction | 369280 / 13986928 | 0.026402 [0.025804, 0.026940] |
| map6-bo1 | Map6 | CT defuser | defuserSeenByEnemyFraction | 635 / 105487 | 0.006020 [0.004908, 0.007188] |
| map7-bo1 | all | CT | aliveExposedFraction | 576259 / 22787176 | 0.025289 [0.024964, 0.025596] |
| map7-bo1 | all | CT | bombPhasePlayerSightFraction | 669493 / 4917050 | 0.136157 [0.133372, 0.138820] |
| map7-bo1 | all | CT | enemySightOccludingSmokeFraction | 44 / 125 | 0.352000 [0.273438, 0.430894] |
| map7-bo1 | all | CT | friendlySightOccludingSmokeFraction | 47 / 125 | 0.376000 [0.295238, 0.457627] |
| map7-bo1 | all | CT | justStoppedExposedFraction | 8912 / 245206 | 0.036345 [0.035430, 0.037309] |
| map7-bo1 | all | CT | smokeOccludedEligibleSightFraction | 22225 / 1090346 | 0.020383 [0.016395, 0.024510] |
| map7-bo1 | all | CT | standingExposedFraction | 270483 / 11958521 | 0.022618 [0.022131, 0.023123] |
| map7-bo1 | all | T | aliveExposedFraction | 861221 / 25273517 | 0.034076 [0.033693, 0.034465] |
| map7-bo1 | all | T | bombPhasePlayerSightFraction | 2494278 / 7859022 | 0.317378 [0.312904, 0.321828] |
| map7-bo1 | all | T | enemySightOccludingSmokeFraction | 204 / 420 | 0.485714 [0.439086, 0.530457] |
| map7-bo1 | all | T | friendlySightOccludingSmokeFraction | 168 / 420 | 0.400000 [0.352804, 0.446429] |
| map7-bo1 | all | T | justStoppedExposedFraction | 17591 / 173978 | 0.101110 [0.099137, 0.103179] |
| map7-bo1 | all | T | smokeOccludedEligibleSightFraction | 18428 / 940684 | 0.019590 [0.015587, 0.023780] |
| map7-bo1 | all | T | standingExposedFraction | 452117 / 15760085 | 0.028687 [0.028167, 0.029241] |
| map7-bo1 | all | CT defuser | defuserSeenByEnemyFraction | 7237 / 302129 | 0.023953 [0.022423, 0.025607] |
| map7-bo1 | Map7 | CT | aliveExposedFraction | 576259 / 22787176 | 0.025289 [0.024964, 0.025596] |
| map7-bo1 | Map7 | CT | bombPhasePlayerSightFraction | 669493 / 4917050 | 0.136157 [0.133372, 0.138820] |
| map7-bo1 | Map7 | CT | enemySightOccludingSmokeFraction | 44 / 125 | 0.352000 [0.273438, 0.430894] |
| map7-bo1 | Map7 | CT | friendlySightOccludingSmokeFraction | 47 / 125 | 0.376000 [0.295238, 0.457627] |
| map7-bo1 | Map7 | CT | justStoppedExposedFraction | 8912 / 245206 | 0.036345 [0.035430, 0.037309] |
| map7-bo1 | Map7 | CT | smokeOccludedEligibleSightFraction | 22225 / 1090346 | 0.020383 [0.016395, 0.024510] |
| map7-bo1 | Map7 | CT | standingExposedFraction | 270483 / 11958521 | 0.022618 [0.022131, 0.023123] |
| map7-bo1 | Map7 | T | aliveExposedFraction | 861221 / 25273517 | 0.034076 [0.033693, 0.034465] |
| map7-bo1 | Map7 | T | bombPhasePlayerSightFraction | 2494278 / 7859022 | 0.317378 [0.312904, 0.321828] |
| map7-bo1 | Map7 | T | enemySightOccludingSmokeFraction | 204 / 420 | 0.485714 [0.439086, 0.530457] |
| map7-bo1 | Map7 | T | friendlySightOccludingSmokeFraction | 168 / 420 | 0.400000 [0.352804, 0.446429] |
| map7-bo1 | Map7 | T | justStoppedExposedFraction | 17591 / 173978 | 0.101110 [0.099137, 0.103179] |
| map7-bo1 | Map7 | T | smokeOccludedEligibleSightFraction | 18428 / 940684 | 0.019590 [0.015587, 0.023780] |
| map7-bo1 | Map7 | T | standingExposedFraction | 452117 / 15760085 | 0.028687 [0.028167, 0.029241] |
| map7-bo1 | Map7 | CT defuser | defuserSeenByEnemyFraction | 7237 / 302129 | 0.023953 [0.022423, 0.025607] |

Population measurement is complete. Behavioral acceptance, role/IGL legibility, controlled-pressure effects and policy confirmation remain separate requirements. Exact CS2 evidence and frozen maps/atlases are unchanged.
