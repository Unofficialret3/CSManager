# Trace-2 survival sensitivity — complete diagnostic

All 1,000 complete paired BO1 matches (500 Map1 + 500 Map6; 2,000 executions) pass exact serial/parallel/one-tick replay checks and independent reconciliation, without aborts. Report SHA-256: `6f3a8d9e8e685f3768649e8f64ddde46591aecfb5da07cd7de077b45a55f8629`.

[Machine report](TRACE2-REPORT.json.txt), [all producer manifests, signatures and independent checks](TRACE2-INPUTS.json.gz), [mechanism/test inventory](TRACE2-PILOT.md). All source/content/runtime identities match the fixed comparison card; only GeometryFacingPlanner.class differs.

Delta is ablation minus accepted route-preview baseline. Survival and win-rate deltas use percentage points (pp); lifetime and duration use seconds. Pointwise 95% intervals use 2,000 whole-match paired bootstrap samples. Individual encounters/rounds are not paired.

| Map | Metric | Baseline n/d (value) | Ablation n/d (value) | Delta [95% CI] |
| --- | --- | --- | --- | --- |
| map1-bo1 | ctMeanSampledLifetimeSeconds | 2377455.8 / 57495 (41.350653) | 2489278.100000001 / 56725 (43.883263) | +2.533 s [+2.030, +3.041] |
| map1-bo1 | ctSurvival | 17397 / 57495 (0.302583) | 14583 / 56725 (0.257082) | -4.550 pp [-5.325, -3.752] |
| map1-bo1 | ctWinRate | 6098 / 11499 (0.530307) | 5752 / 11345 (0.507007) | -2.330 pp [-3.613, -0.945] |
| map1-bo1 | durationMeanSeconds | 695297.8999999999 / 11499 (60.465945) | 767675.6000000001 / 11345 (67.666426) | +7.200 s [+6.506, +7.928] |
| map1-bo1 | tMeanSampledLifetimeSeconds | 2633226.199999996 / 57495 (45.799221) | 2744754.2000000007 / 56725 (48.387029) | +2.588 s [+2.001, +3.182] |
| map1-bo1 | tSurvival | 17383 / 57495 (0.302339) | 18427 / 56725 (0.324848) | +2.251 pp [+1.401, +3.132] |
| map1-bo1 | tWinRate | 5401 / 11499 (0.469693) | 5593 / 11345 (0.492993) | +2.330 pp [+0.940, +3.580] |
| map6-bo1 | ctMeanSampledLifetimeSeconds | 2084940.9000000008 / 57230 (36.430909) | 1971519.500000001 / 57210 (34.461099) | -1.970 s [-2.518, -1.401] |
| map6-bo1 | ctSurvival | 14279 / 57230 (0.249502) | 16438 / 57210 (0.287327) | +3.783 pp [+3.030, +4.566] |
| map6-bo1 | ctWinRate | 6387 / 11446 (0.558012) | 6364 / 11442 (0.556196) | -0.182 pp [-1.476, +1.179] |
| map6-bo1 | durationMeanSeconds | 688124.7999999993 / 11446 (60.119238) | 644263.1000000003 / 11442 (56.306861) | -3.812 s [-4.743, -2.847] |
| map6-bo1 | tMeanSampledLifetimeSeconds | 2319330.8999999976 / 57230 (40.526488) | 2294619.1 / 57210 (40.108707) | -0.418 s [-1.070, +0.256] |
| map6-bo1 | tSurvival | 15051 / 57230 (0.262991) | 16330 / 57210 (0.285440) | +2.245 pp [+1.475, +3.000] |
| map6-bo1 | tWinRate | 5059 / 11446 (0.441988) | 5078 / 11442 (0.443804) | +0.182 pp [-1.181, +1.474] |

The diagnostic establishes outcome sensitivity, with different effects by map and side. On Map1, removing route preview lowers CT survival by 4.550 pp and raises T survival by 2.251 pp; CT win rate falls 2.330 pp. On Map6, removing route preview raises CT survival by 3.783 pp and T survival by 2.245 pp, while the win-rate difference remains unresolved. Longer sampled lifetime on Map1 accompanies longer rounds and lower CT terminal survival; it is not evidence of improved reaction or turn time.

This resolves the narrow open question of whether the trace-2 mechanism can affect survival/round outcomes on the current J engine. It does not establish universal superiority, professional fidelity or a held-out policy verdict. The diagnostic intentionally removes required route-preview behavior and retains seven diagnosed integration fixture failures; it is not production compatible and will not be merged or promoted. Accepted engine policy is unchanged. Gate 4 remains open.
