# Pre-correction IGL diagnostic — superseded for acceptance

Independent rounds; seed-paired right-minus-left differences, pointwise normal 95% intervals. Conditional timing uses only pairs observed in both arms. No multiplicity correction. Raw blind events can overlap; not assists or effective uptime.

Frozen runtime and external content hashes: `igl-runtime-manifest.json`; all arms and secondary endpoints: `igl-results.json`.

| Map | Right minus left | Metric | Δ [95% CI] | Pairs |
|---|---|---|---:|---:|
| arena_01 | style-slow − style-fast | duration_s | +16.2424 [+15.5231, +16.9617] | 1000 |
| arena_01 | style-slow − style-fast | opening_s_observed | +0.0000 [+0.0000, +0.0000] | 1000 |
| arena_01 | style-slow − style-fast | opening_s | -0.2866 [-0.2902, -0.2830] | 1000 |
| arena_01 | style-slow − style-fast | plant_s_observed | +0.0010 [-0.0010, +0.0030] | 1000 |
| arena_01 | style-slow − style-fast | plant_s | unobserved | 0 |
| arena_01 | cost-on − cost-off | igl_damage | -0.4957 [-0.7829, -0.2086] | 1000 |
| arena_01 | cost-on − cost-off | igl_kills | -0.0100 [-0.0162, -0.0038] | 1000 |
| arena_01 | quality-90 − quality-50 | correct_ct_choice | +0.3200 [+0.2911, +0.3489] | 1000 |
| arena_01 | quality-90 − quality-50 | ct_win | +0.1580 [+0.1344, +0.1816] | 1000 |
| arena_01 | utility-good-50 − utility-poor-50 | release | +0.0240 [+0.0072, +0.0408] | 1000 |
| arena_01 | utility-good-50 − utility-poor-50 | ct_win | -0.0140 [-0.0281, +0.0001] | 1000 |
| arena_01 | utility-good-90 − utility-poor-90 | release | +0.0380 [+0.0241, +0.0519] | 1000 |
| arena_01 | utility-good-90 − utility-poor-90 | ct_win | -0.0070 [-0.0183, +0.0043] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | release | -0.0020 [-0.0189, +0.0149] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | ct_win | -0.0570 [-0.0960, -0.0180] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | enemy_blinds | +0.0630 [-0.0111, +0.1371] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | friendly_blinds | -0.0240 [-0.0447, -0.0033] | 1000 |
| arena_01 | utility-good-90 − utility-good-50 | self_blinds | -0.0020 [-0.0206, +0.0166] | 1000 |
| arena_01 | utility-poor-90 − utility-poor-50 | release | -0.0160 [-0.0270, -0.0050] | 1000 |
| arena_01 | utility-poor-90 − utility-poor-50 | ct_win | -0.0640 [-0.1027, -0.0253] | 1000 |
| arena_01 | discipline-90 − discipline-50 | release | +0.0010 [-0.0173, +0.0193] | 1000 |
| arena_01 | discipline-90 − discipline-50 | ct_win | -0.0820 [-0.1222, -0.0418] | 1000 |
| arena_01 | discipline-90 − discipline-50 | delayed | +0.2270 [+0.0782, +0.3758] | 1000 |
| control_01 | style-slow − style-fast | duration_s | +18.3630 [+18.1795, +18.5465] | 1000 |
| control_01 | style-slow − style-fast | opening_s_observed | +0.0000 [+0.0000, +0.0000] | 1000 |
| control_01 | style-slow − style-fast | opening_s | +0.5230 [+0.5189, +0.5271] | 1000 |
| control_01 | style-slow − style-fast | plant_s_observed | +0.0000 [+0.0000, +0.0000] | 1000 |
| control_01 | style-slow − style-fast | plant_s | unobserved | 0 |
| control_01 | cost-on − cost-off | igl_damage | -2.0740 [-2.8045, -1.3434] | 1000 |
| control_01 | cost-on − cost-off | igl_kills | -0.0290 [-0.0411, -0.0169] | 1000 |
| control_01 | quality-90 − quality-50 | correct_ct_choice | +0.3170 [+0.2881, +0.3459] | 1000 |
| control_01 | quality-90 − quality-50 | ct_win | +0.3040 [+0.2755, +0.3325] | 1000 |
| control_01 | utility-good-50 − utility-poor-50 | release | +0.8220 [+0.7983, +0.8457] | 1000 |
| control_01 | utility-good-50 − utility-poor-50 | ct_win | +0.0060 [+0.0012, +0.0108] | 1000 |
| control_01 | utility-good-90 − utility-poor-90 | release | +0.8500 [+0.8279, +0.8721] | 1000 |
| control_01 | utility-good-90 − utility-poor-90 | ct_win | +0.0020 [-0.0008, +0.0048] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | release | +0.0280 [+0.0085, +0.0475] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | ct_win | -0.0060 [-0.0115, -0.0005] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | enemy_blinds | +0.4610 [+0.3507, +0.5713] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | friendly_blinds | -0.0140 [-0.0278, -0.0002] | 1000 |
| control_01 | utility-good-90 − utility-good-50 | self_blinds | +0.0560 [+0.0214, +0.0906] | 1000 |
| control_01 | utility-poor-90 − utility-poor-50 | release | +0.0000 [+0.0000, +0.0000] | 1000 |
| control_01 | utility-poor-90 − utility-poor-50 | ct_win | -0.0020 [-0.0048, +0.0008] | 1000 |
| control_01 | discipline-90 − discipline-50 | release | +0.3030 [+0.2706, +0.3354] | 1000 |
| control_01 | discipline-90 − discipline-50 | ct_win | +0.0000 [-0.0039, +0.0039] | 1000 |
| control_01 | discipline-90 − discipline-50 | delayed | -0.5840 [-0.6809, -0.4871] | 1000 |
| Map1 | style-slow − style-fast | duration_s | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | style-slow − style-fast | opening_s_observed | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | style-slow − style-fast | opening_s | -22.0850 [-22.1093, -22.0607] | 500 |
| Map1 | style-slow − style-fast | plant_s_observed | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | style-slow − style-fast | plant_s | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | cost-on − cost-off | igl_damage | -2.2608 [-3.1344, -1.3873] | 500 |
| Map1 | cost-on − cost-off | igl_kills | -0.0500 [-0.0707, -0.0293] | 500 |
| Map1 | quality-90 − quality-50 | correct_ct_choice | +0.3240 [+0.2829, +0.3651] | 500 |
| Map1 | quality-90 − quality-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-50 − utility-poor-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-50 − utility-poor-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-poor-90 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-poor-90 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | enemy_blinds | -0.0040 [-0.0118, +0.0038] | 500 |
| Map1 | utility-good-90 − utility-good-50 | friendly_blinds | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-good-90 − utility-good-50 | self_blinds | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-poor-90 − utility-poor-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | utility-poor-90 − utility-poor-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | discipline-90 − discipline-50 | release | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | discipline-90 − discipline-50 | ct_win | +0.0000 [+0.0000, +0.0000] | 500 |
| Map1 | discipline-90 − discipline-50 | delayed | +0.0000 [+0.0000, +0.0000] | 500 |

## Leadership curve

| Map | Leadership | P(stack A) | CT win rate | n |
|---|---:|---:|---:|---:|
| arena_01 | 50 | 0.6800 | 0.8150 | 1000 |
| arena_01 | 55 | 0.6920 | 0.8210 | 1000 |
| arena_01 | 60 | 0.7120 | 0.8340 | 1000 |
| arena_01 | 65 | 0.7480 | 0.8480 | 1000 |
| arena_01 | 70 | 0.7850 | 0.8650 | 1000 |
| arena_01 | 75 | 0.8190 | 0.8790 | 1000 |
| arena_01 | 80 | 0.8800 | 0.9060 | 1000 |
| arena_01 | 85 | 0.9430 | 0.9450 | 1000 |
| arena_01 | 90 | 1.0000 | 0.9730 | 1000 |
| control_01 | 50 | 0.6830 | 0.6410 | 1000 |
| control_01 | 55 | 0.7020 | 0.6590 | 1000 |
| control_01 | 60 | 0.7160 | 0.6720 | 1000 |
| control_01 | 65 | 0.7460 | 0.7020 | 1000 |
| control_01 | 70 | 0.7800 | 0.7330 | 1000 |
| control_01 | 75 | 0.8240 | 0.7740 | 1000 |
| control_01 | 80 | 0.8750 | 0.8240 | 1000 |
| control_01 | 85 | 0.9440 | 0.8900 | 1000 |
| control_01 | 90 | 1.0000 | 0.9450 | 1000 |
| Map1 | 50 | 0.6760 | 0.0000 | 500 |
| Map1 | 55 | 0.7020 | 0.0000 | 500 |
| Map1 | 60 | 0.7280 | 0.0000 | 500 |
| Map1 | 65 | 0.7480 | 0.0000 | 500 |
| Map1 | 70 | 0.7800 | 0.0000 | 500 |
| Map1 | 75 | 0.8180 | 0.0000 | 500 |
| Map1 | 80 | 0.8760 | 0.0000 | 500 |
| Map1 | 85 | 0.9440 | 0.0000 | 500 |
| Map1 | 90 | 1.0000 | 0.0000 | 500 |

The quality fixture supplies a permitted synthetic A-site tendency (four observations, estimate 0.75); it measures response to evidence, not acquisition of that evidence. Actual observation-to-next-selection feedback has a separate production regression. Map1 saturation cannot establish an outcome benefit there. Cost fixes both plans and changes only the T caller designation. Utility good/poor changes only the requested target; positive local opportunity is still required. A deadline or a round ending before release is not successful coordination. Higher adherence need not improve wins under a poor call.
