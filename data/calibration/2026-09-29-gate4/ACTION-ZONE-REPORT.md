# Gate 4 complete Map4/Map6 CT action-zone diagnostic

The read-only, additive action-zone capture replayed **all 500 frozen
Map4 BO1 matches and all 500 frozen Map6 BO1 matches**. Every replayed
canonical event hash matched the original control signature. The new
sidecar hashes are in the deterministic 1,000-row
[signature archive](ACTION-ZONE-SIGNATURES.jsonl.gz), SHA-256
`473a8fcb2f62226acaca3fe3665ebb3060b1ba9d8ea15dff077ea7c8e3985c90`.
The [diagnostic manifest](../../../docs/j/gate4-c1/action-zone-manifest.json)
(SHA-256 `fde7932e02d14309f6af2f9f63e2e8d54d27740aba23aea34c22913ad52f1706`)
records the exact observer source and executable jars. The complete ignored
machine report is
`generated/gate4-diagnostic/action-zone-full/action-zone-report.json`,
SHA-256 `80048ea552d6ac141855c82de4ab91bc0a14d89c5eb4e19e5f1f722094bc152b`.
The committed capture runner and reducer are
[`gate4_action_capture.py`](../../../tools/refstats/gate4_action_capture.py)
and [`gate4_action_zone_metrics.py`](../../../tools/refstats/gate4_action_zone_metrics.py).
The original frozen sidecars and complete-control report were not modified.

Pointwise 95% intervals below resample **complete matches** 2,000 times.
The all-off-site and first-ten-second denominators are planted rounds with
at least two CTs alive at plant. `allOffsiteAtPlant` means every such CT's
first sampled action is `Hold` with an action zone other than the planted
site; connector/staging zones can still be useful routes. A site `Hold`
within ten seconds means at least one initially living CT selected that
action/zone during the first 100 ticks. It does not mean the CT reached the
bomb or survived.

| Metric | Map4 BO1 | Map6 BO1 |
| --- | --- | --- |
| All CTs initially `Hold` outside planted site | 2,757 / 3,485 = 79.11% [77.82%, 80.39%] | 2,651 / 4,084 = 64.91% [63.42%, 66.42%] |
| Any planted-site `Hold` within ten seconds | 1,877 / 3,485 = 53.86% [52.24%, 55.45%] | 1,795 / 4,084 = 43.95% [42.43%, 45.41%] |
| No-six explosion / eligible explosion | 1,281 / 1,874 = 68.36% [66.10%, 70.37%] | 1,871 / 2,763 = 67.72% [65.85%, 69.56%] |
| Planted-site `Hold` within ten seconds **among no-six explosions** | 539 / 1,281 = 42.08% [39.37%, 44.82%] | 810 / 1,871 = 43.29% [41.04%, 45.67%] |
| Planted-site `Hold` within ten seconds **among defuses with ≥2 CTs at plant** | 1,107 / 1,611 = 68.72% [66.54%, 71.05%] | 638 / 1,321 = 48.30% [45.71%, 50.89%] |

The no-six numerators and denominators reproduce the original control
**exactly** (Map4 `1,281/1,874`, Map6 `1,871/2,763`), independently joining
new sidecars to reverified event outcomes. This validates the eligibility
join; it does not establish that an off-site action caused each failure.
Many successful defuses begin with off-site holds and later rotate. Conversely,
539 Map4 and 810 Map6 no-six explosions already had a planted-site `Hold`
within ten seconds: selecting that zone did not ensure a CT came within six
cells. The selected [exact traces](ACTION-ZONE-PROBE.md) show both retained
non-bomb actions and later switches, plus deaths in transit.

The missing `bombPlantedAt` transitions in ordinary CT tactic templates are
a concrete, testable mechanism for *some* delayed retakes, but the diagnostic
does not isolate the share attributable to that mechanism from route length,
combat, call choice and timing. [Candidate C1](candidates/2026-09-30-ct-postplant-calls.md)
therefore enters paired training as a bounded data-only test, not as an
accepted fix. Both target maps, all other maps and lifecycle cells must
retain their adverse and null results through validation and confirmation.
