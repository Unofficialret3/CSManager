# Map4/Map6 no-six route-to-death trace probe

The [read-only probe](../../../docs/j/gate4-c1/route_contact_probe.py), SHA-256
`7bd856afcef7995e50387172c7664c14b44d6d899bec40e5a6272b61af87d1e8`,
rejoined the first 20 complete C1-training matches in each Map4/Map6
baseline and treatment arm. Every input event was independently verified;
each sidecar digest was checked against its frozen capture ledger. It
selected only explosions with at least two CTs alive at plant and no living
CT ever observed within six bomb cells. The exact per-round and per-death
rows are retained in [`route-contact/`](route-contact/).

| Selected no-six cell | Rounds | CTs alive at plant / post-plant deaths | Rounds with all initial CTs dead | Median last-alive distance of dead CTs | Median plant-to-death time |
| --- | ---: | ---: | ---: | ---: | ---: |
| Map4 baseline | 59 | 190 / 189 | 58 | 10.15 cells | 11.6 s |
| Map4 C1 | 47 | 156 / 156 | 47 | 9.73 cells | 10.35 s |
| Map6 baseline | 77 | 238 / 237 | 76 | 14.51 cells | 22.8 s |
| Map6 C1 | 67 | 205 / 205 | 67 | 14.55 cells | 7.6 s |

On Map4, 183/189 baseline and 150/156 C1 post-plant deaths had a last-alive
position within 15 bomb cells. On Map6 the counts were 125/237 and 107/205.
The last-alive sample can precede a kill by up to one observer tick; distance
is straight-line map cells, not route length or exposure. The whole-arm
retake report independently confirms that almost all conditional no-six
explosions ended with the initially living CTs dead. These selected,
outcome-conditioned traces show that many defenders moved toward the site
and died before crossing the six-cell threshold, especially on Map4. They
cannot establish that a route, a missed call, combat balance or utility
caused the deaths, nor compare survival across arms without selection bias.
The Map6 difference in median death time is particularly unsuitable as a
causal treatment estimate because the set of no-six explosions changed.

Exact row-file SHA-256 values: Map4 baseline
`98a0a5f4840eaa6642636bc59fb583056426073b167a3feecd8c5d021ef5440b`,
Map4 C1 `f2bcd7547285bb1d21a96d0fc02621c75daf60c76e34bca2137b3d860964fef7`,
Map6 baseline `1dee67969d7084350ffc328b71fba984cefbe52775854458fefa855927630ebb`,
and Map6 C1 `f4f1d9e64c45a4670446f342b4fe4beb3d208f413ba19cc989027c5c391ebdcd`.
The original full 500-match-per-arm paired decision remains
[C1-TRAINING-DECISION.md](C1-TRAINING-DECISION.md); this trace probe neither
replaces its independent-unit interval nor reopens the rejected candidate.
