# C2 Map5 target decision — rejected

C2 increased post-buy armor but did not satisfy either primary improvement requirement. The complete predeclared 500 seed pairs passed live/replay, serial/across-match-parallel and independent event/statistics checks with zero aborts. Each paired analysis unit is a complete match, with all completed regulation/OT rounds and ending kinds retained. The current accepted engine policy remains unchanged.

| Endpoint | Untreated baseline (numerator / denominator) | C2 (numerator / denominator) | Change [95% paired CI] |
| --- | --- | --- | --- |
| CT terminal survival **primary** | 12.8593% (7360 / 57235) | 12.2470% (6952 / 56765) | -0.6123 pp [-1.2241, +0.0198] |
| Defuses / planted rounds **primary** | 15.3316% (1556 / 10149) | 15.6042% (1591 / 10196) | +0.2726 pp [-0.6945, +1.2664] |
| Post-buy CT positive armor | 8.7586% (5013 / 57235) | 65.2938% (37064 / 56765) | +56.5351 pp [+55.1317, +57.8913] |
| Post-buy CT armored rifle/sniper | 8.7551% (5011 / 57235) | 65.2444% (37036 / 56765) | +56.4893 pp [+55.0869, +57.8461] |
| CT round wins | 24.4518% (2799 / 11447) | 23.7646% (2698 / 11353) | -0.6872 pp [-1.7640, +0.4083] |
| Planted rounds | 88.6608% (10149 / 11447) | 89.8089% (10196 / 11353) | +1.1481 pp [+0.3788, +1.8892] |
| Five-second firearm traded deaths | 35.6253% (27206 / 76367) | 34.6038% (26129 / 75509) | -1.0215 pp [-1.5044, -0.5511] |
| Opening seconds (observed rounds) | 22.2153 s (254298.3 / 11447) | 22.2351 s (252435.50000000003 / 11353) | +0.0199 s [-0.4268, +0.4554] |
| Round duration seconds | 63.8579 s (730981.1000000001 / 11447) | 64.6490 s (733960.5000000002 / 11353) | +0.7912 s [+0.2406, +1.3241] |

The card requires both primary 95% intervals strictly above zero. Survival is unresolved at −0.6123 pp [−1.2241,+0.0198]; defuse-given-plant is unresolved at +0.2726 pp [−0.6945,+1.2664]. Accordingly, reject C2. The secondary trade rate declines by 1.0215 pp [−1.5044,−0.5511]. Armor coverage confirms that the budget intervention acted; it cannot substitute for the tactical targets. Weapon choice and protection change together, so the result does not isolate the causal value of armor.

Baseline has 11,447 completed rounds and 10,149 plants; C2 has 11,353 completed rounds and 10,196 plants. Survival denominators are five actual CT opportunities per round. Different plant/round opportunities are retained and reported rather than silently treated as equal exposure. Intervals use 2,000 paired complete-match bootstrap resamples with fixed analysis seed. They are model observations, not professional CS2 evidence.

No other-map/BO3 nonregression, validation or held-out confirmation runs were launched, following the predeclared target-first rejection rule. The rejected patch remains isolated at `11c8e6c`. Additional pressure/role/utility/coverage requirements, sparse and stratified secondaries, and Gate 4 acceptance remain open.

[Exact target report](C2-TARGET-REPORT.json.txt) SHA-256 `bbf3853163be19e2df52f49870dfbb97c6d688e136716b1e50e9ed3e697bd9a6`; [1,000 complete signatures](C2-TARGET-SIGNATURES.jsonl.gz) SHA-256 `f4ebd1671795b05b233f08fc819feac6575b9475c9e69c5ee79c8e19400e5e24`. [Baseline manifest](C2-BASELINE-MANIFEST.json.txt), [C2 manifest](C2-C2-MANIFEST.json.txt), and [reviewed mechanism](C2-MECHANISM.json.txt) retain executable/source/content identity. The report records raw event/loadout/replay/statistic file hashes for every pair. Raw evidence remains in `generated/gate4-c2/training/`. The original frozen definition is in commit `b921f89`; [current card](candidates/2026-10-02-ct-affordable-armor.md) records this rejection.
