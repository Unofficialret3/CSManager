# J-era full-match sweep pipeline pilot — 2026-10-02

[Protocol and remaining execution](../../../docs/j/gate4-sweeps/PROTOCOL.md) and
[exact four-unit evidence](SWEEP-PILOT.json.txt) establish a one-axis full-match
runner. All ten attribute axes were tested across all seven active map templates;
team and IGL-only targeting preserve all other player/content inputs. Invalid
attributes and missing designated callers are rejected before simulation.

| Pipeline unit | Completed rounds | Verification |
| --- | ---: | --- |
| Map1, team A Composure 50 | 29 | Exact frozen control event/statistics/replay hashes |
| Active BO3, team A Composure 50 | 36 | Exact frozen control event/statistics/replay hashes |
| Map1, team A Composure 90 | 21 | Exact live/replay event/statistics/replay hashes |
| Active BO3, team A Composure 90 | 65 | Exact live/replay event/statistics/replay hashes |

Python independently verifies every event stream, Java statistic, complete-round
count and post-buy snapshot. Frozen runtime jar hashes, source hashes, content
hashes and exact exported evidence hashes are retained in the machine artifact.
Fresh review found no Critical/Important/Minor issue; it independently checked all
four v2 exports and both baseline compatibility comparisons. The missing API was
observed before implementation; the standalone Java assertions then passed.
The no-IGL test fixture also removes automatic tactics, because valid automatic
plans themselves require designated callers; this does not change campaign content.

Pilot wall times under the concurrent four-worker impact capture were 13.40/14.16
seconds for value-50 Map1/BO3, and 11.32/23.03 for value-90 Map1/BO3. These include
live and replay execution and content loading. They are runtime observations,
not a basis for reducing the predeclared treatment sample until a result resolves.
Large curve campaigns need a frozen resumable scheduler before launch.

These four units reuse control seeds for compatibility only and are excluded from
attribute-effect estimates, parameter choice and confirmation. No tiny-sample win
comparison is presented. Actual pressure-stratum outcomes remain descriptive;
controlled-pressure Composure, adverse Consistency/Communication/Discipline,
active role/disposition, caller-profile and useful-utility comparisons remain open.
No Gate 4 checkbox is closed by the runner pilot.
