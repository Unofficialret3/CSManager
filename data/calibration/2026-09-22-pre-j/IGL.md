# Held-out executable IGL measurements

Independent rounds; seed-paired right-minus-left differences, pointwise normal 95% intervals. Conditional timing uses only pairs observed in both arms. No multiplicity correction. Raw blind events can overlap; not assists or effective uptime.

Frozen runtime and external content hashes: `igl-runtime-manifest.json`; all arms and secondary endpoints: `igl-results.json`.

| Map | Right minus left | Metric | Δ [95% CI] | Pairs |
|---|---|---|---:|---:|
| arena_01 | style-slow − style-fast | duration_s | +16.8400 [+16.0048, +17.6752] | 1000 |
| arena_01 | style-slow − style-fast | opening_s_observed | +0.0000 [+0.0000, +0.0000] | 1000 |
| arena_01 | style-slow − style-fast | opening_s | -0.2893 [-0.2918, -0.2868] | 1000 |
| arena_01 | style-slow − style-fast | plant_s_observed | +0.0000 [+0.0000, +0.0000] | 1000 |
| arena_01 | style-slow − style-fast | plant_s | unobserved | 0 |
| arena_01 | cost-on − cost-off | igl_damage | -0.4584 [-0.7364, -0.1803] | 1000 |
| arena_01 | cost-on − cost-off | igl_kills | -0.0090 [-0.0149, -0.0031] | 1000 |
| arena_01 | quality-90 − quality-50 | correct_ct_choice | +0.3150 [+0.2862, +0.3438] | 1000 |
| arena_01 | quality-90 − quality-50 | ct_win | +0.1300 [+0.1082, +0.1518] | 1000 |
| arena_01 | utility-good-50 − utility-poor-50 | release | +0.0170 [+0.0003, +0.0337] | 1000 |
| arena_01 | utility-good-50 − utility-poor-50 | ct_win | +0.0040 [-0.0087, +0.0167] | 1000 |
| arena_01 | utility-good-90 − utility-poor-90 | release | +0.0190 [+0.0065, +0.0315] | 1000 |
| arena_01 | utility-good-90 − utility-poor-90 | ct_win | -0.0040 [-0.0158, +0.0078] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | release | -0.0110 [-0.0268, +0.0048] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | ct_win | -0.0890 [-0.1295, -0.0485] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | enemy_blinds | +0.0650 [-0.0071, +0.1371] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | friendly_blinds | -0.0260 [-0.0486, -0.0034] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | self_blinds | -0.0170 [-0.0344, +0.0004] | 1000 |
| arena_01 | utility-poor-90 − utility-poor-50 | release | -0.0130 [-0.0246, -0.0014] | 1000 |
| arena_01 | utility-poor-90 − utility-poor-50 | ct_win | -0.0810 [-0.1209, -0.0411] | 1000 |
| arena_01 | discipline-90 − discipline-50 | release | -0.0170 [-0.0350, +0.0010] | 1000 |
| arena_01 | discipline-90 − discipline-50 | ct_win | -0.0730 [-0.1153, -0.0307] | 1000 |
| arena_01 | discipline-90 − discipline-50 | delayed | +0.2210 [+0.0784, +0.3636] | 1000 |
| control_01 | style-slow − style-fast | duration_s | +20.0828 [+19.2488, +20.9168] | 1000 |
| control_01 | style-slow − style-fast | opening_s_observed | +0.0000 [+0.0000, +0.0000] | 1000 |
| control_01 | style-slow − style-fast | opening_s | +12.9186 [+12.3719, +13.4653] | 1000 |
| control_01 | style-slow − style-fast | plant_s_observed | +0.0000 [+0.0000, +0.0000] | 1000 |
| control_01 | style-slow − style-fast | plant_s | unobserved | 0 |
| control_01 | cost-on − cost-off | igl_damage | -2.0196 [-2.7630, -1.2762] | 1000 |
| control_01 | cost-on − cost-off | igl_kills | -0.0240 [-0.0350, -0.0130] | 1000 |
| control_01 | quality-90 − quality-50 | correct_ct_choice | +0.3210 [+0.2920, +0.3500] | 1000 |
| control_01 | quality-90 − quality-50 | ct_win | +0.2990 [+0.2705, +0.3275] | 1000 |
| control_01 | utility-good-50 − utility-poor-50 | release | +0.8350 [+0.8120, +0.8580] | 1000 |
| control_01 | utility-good-50 − utility-poor-50 | ct_win | +0.0070 [+0.0018, +0.0122] | 1000 |
| control_01 | utility-good-90 − utility-poor-90 | release | +0.8460 [+0.8236, +0.8684] | 1000 |
| control_01 | utility-good-90 − utility-poor-90 | ct_win | +0.0020 [-0.0008, +0.0048] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | release | +0.0110 [-0.0087, +0.0307] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | ct_win | -0.0050 [-0.0102, +0.0002] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | enemy_blinds | +0.3840 [+0.2660, +0.5020] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | friendly_blinds | -0.0180 [-0.0313, -0.0047] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | self_blinds | +0.0330 [+0.0002, +0.0658] | 1000 |
| control_01 | utility-poor-90 − utility-poor-50 | release | +0.0000 [+0.0000, +0.0000] | 1000 |
| control_01 | utility-poor-90 − utility-poor-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 1000 |
| control_01 | discipline-90 − discipline-50 | release | +0.2990 [+0.2669, +0.3311] | 1000 |
| control_01 | discipline-90 − discipline-50 | ct_win | +0.0020 [-0.0028, +0.0068] | 1000 |
| control_01 | discipline-90 − discipline-50 | delayed | -0.5410 [-0.6373, -0.4447] | 1000 |
| Map1 | style-slow − style-fast | duration_s | +54.0224 [+53.6488, +54.3960] | 500 |
| Map1 | style-slow − style-fast | opening_s_observed | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | style-slow − style-fast | opening_s | -22.3074 [-22.3321, -22.2827] | 500 |
| Map1 | style-slow − style-fast | plant_s_observed | -1.0000 [-1.0000, -1.0000] | 500 |
| Map1 | style-slow − style-fast | plant_s | unobserved | 0 |
| Map1 | cost-on − cost-off | igl_damage | -1.9660 [-3.0192, -0.9128] | 500 |
| Map1 | cost-on − cost-off | igl_kills | -0.0340 [-0.0534, -0.0146] | 500 |
| Map1 | quality-90 − quality-50 | correct_ct_choice | +0.3200 [+0.2791, +0.3609] | 500 |
| Map1 | quality-90 − quality-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-50 − utility-poor-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-50 − utility-poor-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-poor-90 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-poor-90 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | enemy_blinds | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | friendly_blinds | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | self_blinds | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-poor-90 − utility-poor-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-poor-90 − utility-poor-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | discipline-90 − discipline-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | discipline-90 − discipline-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | discipline-90 − discipline-50 | delayed | +0.0000 [+0.0000, +0.0000] | 500 |

## Utility execution diagnostics

| Map / arm | Throws / round | First throw s (observed rounds) | Same-zone repeats / round | Release probability |
|---|---:|---:|---:|---:|
| arena_01 / utility-good-50 | 0.781 | 2.187 (n=671) | 0.001 | 0.045 |
| arena_01 / utility-good-90 | 0.718 | 2.250 (n=631) | 0.001 | 0.034 |
| arena_01 / utility-poor-50 | 0.800 | 2.044 (n=682) | 0.001 | 0.028 |
| arena_01 / utility-poor-90 | 0.733 | 2.115 (n=647) | 0.000 | 0.015 |
| control_01 / utility-good-50 | 1.728 | 3.258 (n=964) | 0.010 | 0.835 |
| control_01 / utility-good-90 | 1.707 | 3.586 (n=940) | 0.000 | 0.846 |
| control_01 / utility-poor-50 | 1.866 | 3.884 (n=964) | 0.002 | 0.000 |
| control_01 / utility-poor-90 | 2.043 | 4.326 (n=940) | 0.000 | 0.000 |
| Map1 / utility-good-50 | 0.148 | 38.268 (n=73) | 0.000 | 0.000 |
| Map1 / utility-good-90 | 0.074 | 38.414 (n=37) | 0.000 | 0.000 |
| Map1 / utility-poor-50 | 0.148 | 38.268 (n=73) | 0.000 | 0.000 |
| Map1 / utility-poor-90 | 0.074 | 38.414 (n=37) | 0.000 | 0.000 |

Same-zone repeats are a descriptive overlap proxy: another own-team throw of the same kind into the same zone within 50 ticks. They are not a count of proven wasted grenades; zone size and actual effect overlap differ. This proxy is excluded from acceptance gates.


## Leadership curve

| Map | Leadership | P(stack A) | CT win rate | n |
|---|---:|---:|---:|---:|
| arena_01 | 50 | 0.6850 | 0.8440 | 1000 |
| arena_01 | 55 | 0.6980 | 0.8520 | 1000 |
| arena_01 | 60 | 0.7140 | 0.8600 | 1000 |
| arena_01 | 65 | 0.7390 | 0.8710 | 1000 |
| arena_01 | 70 | 0.7780 | 0.8890 | 1000 |
| arena_01 | 75 | 0.8230 | 0.9030 | 1000 |
| arena_01 | 80 | 0.8690 | 0.9250 | 1000 |
| arena_01 | 85 | 0.9400 | 0.9450 | 1000 |
| arena_01 | 90 | 1.0000 | 0.9740 | 1000 |
| control_01 | 50 | 0.6790 | 0.6290 | 1000 |
| control_01 | 55 | 0.6990 | 0.6490 | 1000 |
| control_01 | 60 | 0.7240 | 0.6720 | 1000 |
| control_01 | 65 | 0.7490 | 0.6940 | 1000 |
| control_01 | 70 | 0.7780 | 0.7210 | 1000 |
| control_01 | 75 | 0.8170 | 0.7570 | 1000 |
| control_01 | 80 | 0.8800 | 0.8140 | 1000 |
| control_01 | 85 | 0.9500 | 0.8830 | 1000 |
| control_01 | 90 | 1.0000 | 0.9280 | 1000 |
| Map1 | 50 | 0.6800 | 0.0000 | 500 |
| Map1 | 55 | 0.6960 | 0.0000 | 500 |
| Map1 | 60 | 0.7200 | 0.0000 | 500 |
| Map1 | 65 | 0.7420 | 0.0000 | 500 |
| Map1 | 70 | 0.7820 | 0.0000 | 500 |
| Map1 | 75 | 0.8260 | 0.0000 | 500 |
| Map1 | 80 | 0.8760 | 0.0000 | 500 |
| Map1 | 85 | 0.9440 | 0.0000 | 500 |
| Map1 | 90 | 1.0000 | 0.0000 | 500 |

The quality fixture supplies a permitted synthetic A-site tendency (four observations, estimate 0.75); it measures response to evidence, not acquisition of that evidence. Actual observation-to-next-selection feedback has a separate production regression. Map1 saturation cannot establish an outcome benefit there. Cost fixes both plans and changes only the T caller designation. Utility good/poor changes only the requested target; positive local opportunity is still required. A deadline or a round ending before release is not successful coordination. Higher adherence need not improve wins under a poor call.
