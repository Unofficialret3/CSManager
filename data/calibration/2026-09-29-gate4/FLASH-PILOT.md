# Gate 4 exact flash attribution pilot

Two original untouched-control series were reexecuted using the isolated read-only
observer: Map1 seed 4204100000 (29 rounds, 19 positive exposures) and active BO3
seed 4204200000 (36 rounds, 20 exposures). Both match the original canonical event,
Java-statistics and replay hashes exactly. Every exposure independently joins its
ordered blindness event and known smoke/flash progress ID; side identity, living
victims and throw/victim uniqueness passed. All released flashes remain in the
throw denominator, including zero-effect and friendly-only throws.

The driver froze exact runtime/source/content, captured both units, resumed both
completed ledgers without duplicate records, and reverified the final report.
Fresh review found no remaining issues. Full Java validation passed 1,185 tests
with zero failures/errors/skips. After an additional smoke/flash versus legacy
molotov ID regression, all 18 selected flash/grenade tests passed. Javadoc retained
76 existing warnings; seven independent Python tests passed.

[Exact pilot report](FLASH-PILOT.json.txt) SHA-256:
`34f31872cbc47c4999507aaa79d068a6f211b45cfdf68dd1d1bbb2ea1f63b646`.
[Runtime/source snapshot](FLASH-PILOT-RUNTIME.json.txt),
[excluded pilot manifest](FLASH-PILOT-MANIFEST.json.txt),
[two exact signatures](FLASH-PILOT-SIGNATURES.jsonl.gz), and complete
[Map1](FLASH-PILOT-MAP1.jsonl.gz)/[BO3](FLASH-PILOT-BO3.jsonl.gz) sidecars are retained.
The [reviewed mechanism](FLASH-MECHANISM.json.txt) pins observer commit `f1e3794`.
Its runtime adds one observation record and changes RoundSimulator; four nested
class files also differ, while disassembled instructions, signatures and constants
are exactly unchanged. The engine/batch JSON and all other class entries match.

These two units validate the pipeline and are excluded from population estimates.
BO3 Map1/Map2 cells remain separate; unplayed registered maps are explicit. Enemy
exposure establishes an observable effect, not strategic usefulness or newly
extended blindness. Physical throw attribution relies on the reviewed observer;
neutral events alone cannot reconstruct exposure geometry. See the
[protocol](../../../docs/j/gate4-flash/PROTOCOL.md). Accepted production policy,
frozen maps and exact CS2 evidence remain unchanged. Full control capture and
other Gate 4 requirements remain open.
