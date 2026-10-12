# Pre-seam map-knowledge compatibility baseline

Captured 2026-10-12 before any Step3B production change. Characterization is a passing
baseline, not a fabricated RED feature test. The immutable implementation baseline is
`ebb27201577dbc2843ac9fb423390fb155751b63`, isolated checkout
`.worktrees/manager-step3-4`, branch `manager/step3-4`. Production engine, batch, manager
and data are unchanged from that commit. The pre-existing `gradlew.bat` edit is excluded.

## Owner approval and boundary

On 2026-10-12 the owner answered **“Approve limited Step3B implementation”** after
reviewing the written inference-count and utility target-resolution proposal. This
approves the spec's exact bounded formulas and reduced scope: inference factor
`0.8 + 0.004 * knowledge`, clamped unaccounted count with exact neutral-50 early return;
utility ranking below 50 uses `q=(50-knowledge)/500` and `floor(v/q)*q`, preserving positive
eligibility and first-winner ties; above 50 examines `floor(8*(knowledge-50)/50)` ordered
adjacent cells with the declared feasibility/radius checks. The protected files approved
for later implementation are `engine/ai/InformationUrgencyConsideration.java`,
`engine/ai/UtilityPlanner.java`, `engine/ai/TacticalAi.java`, and the new internal
`engine/ai/MapKnowledgeInference.java` helper, relative to the common Java package.
Enemy arrival-time estimation and physical utility lineups/miss physics are deferred.
No combat/perception implementation, attribute/duel coefficients, movement, map/atlas,
visibility, RNG sites, action enumeration or route-budget change is authorized here.
Task 1 changes only characterization tests, their fixtures and this provenance record.
Technical passing does not approve balance, complete Step 3, or sign off Gate 6.

## Reconstructable oracle

`batch/src/test/resources/map-knowledge-v1/legacy.json` is fixture schema 1, recording
baseline commit, external active-pool selector, explicit seeds and forced-map choices,
all seven content hashes, exact schema 2 manifest bytes and digest, exact schema 2
terminal/prefix replay bytes and digests, terminal/prefix event hashes, statistics hashes,
and 1,202 SHA-256 source/content pins. Every series also stores seven schema 3
`frozenRoundJson` templates: the codec retains actual players, attributes, disposition,
roles, objectives, tactics and revision identities. These can be loaded with ReplayLoader
and the pinned geometry/catalogs without regenerating a career. Accepted veto, side,
purchase and match journals are retained in the exact series JSON; no invented result.

The active selector is `data/match-pools/active-v1.json`; tests load its identical bundled
resources so they do not depend on Gradle's working directory. Standard format is
MR12 (`bestOf=1/3`, regulation half 12, OT half 3, max rounds 120, max ticks 500000).
For each BO1, both teams declare only the named map as veto preference, exactly as
MatchAcceptance does; automatic recommendations choose CT and existing buy/tactic
defaults. BO3 has no preferences. Live driving uses 2000-tick chunks. Prefixes stop
at the first BuyStart after actual veto/side journals and before any round tick. Playback
checks the prefix hash, resumes the same barrier, and reproduces the terminal hash.

| Fixture | Seed | Event SHA-256 |
| --- | --- | --- |
| Map1 | 4240011000 | `6ac22889f13bd87e3f92de8bb4a5e007f7d72348ef8c307b19f06f65183ed4ec` |
| Map2 | 4240011001 | `43a929e7a78153d2bab182dcf8a0115298af0dd352ab2ce25de301416ba78381` |
| Map3 | 4240011002 | `e14935ffd61130cd93158208eaf1860ab00835cc5784b003d53dcf287ebc8239` |
| Map4 | 4240011003 | `d23e0e254d4c908364d5570320573f2fbdcf7c4dad76a84b75020aceb456c947` |
| Map5 | 4240011004 | `bf2f3a9813348bd383b2bc15a93972ccfa7ac3f36f423fbe5d0f3b41ba8f147c` |
| Map6 | 4240011005 | `231e9adff63072836f6891c0e92bf12dfe5b9f5d10fe2ebaf0bdf81d7fcc369c` |
| Map7 | 4240011006 | `4fc6b7362da702afbbeb0107535e5428d1ead81c5158d7127f987a6a18c6d338` |
| BO3 | 4240000000 | `bf419dd582913ba7643ddbfff613c5d287926f0bc2b63fecc60a5b2acccf1996` |

The standalone Map1 round uses seed `4240040000`, the actual active Map1 template,
and both sides' accepted Acknowledge decisions after MatchStart/RoundStart. Its schema
3 replay is self-contained apart from the pinned geometry/catalogs; content and replay
bytes/digests are asserted. Event hash:
`2d0a251bba0f6d0fa698dc1e00fdb9a78f1ad30a03a9cac4f4da522cf558c5fd`.

`manager/src/test/resources/map-knowledge-v1/legacy-manager.json` freezes a genuine
`WorldGenerator.generate(42, PrototypeRulesJson.bundled())` career and
`TournamentPlanner.regular(1, world, 42).nextFixture()`; fixture
`season-1-week-1-qf-1`, seed `-4033059003034416873`, revision 0. Original club B is
controlled, so club-01 becomes team A and club-07 becomes team B. The fixture retains
all ten explicit local→career mappings, seven self-contained schema 3 round templates,
all content/manifest bytes and hashes, economy/veto/buy/rating policy digests, the actual
schema 2 terminal and prefix replay/journals, and terminal/prefix event hashes. It uses
the active pool with the existing bounded BO3 test format `(3,1,1,120,500000)`.
Snapshot hash: `ec12bdb04467d5e80f5f2a9f017c989de3387059d03e1312ce31f081a502b2ff`.
Event hash: `778f1d22df74769af4461b02fb171af2fab64391c2733a7d4c64df2dd100ce3a`.

The manager preparation invokes the existing neutral legacy adapter intentionally;
knowledge transport and integration have not been implemented. Later nonneutral
before/after development cases belong to the subsequent tasks.

## Independent retained Gate 5 anchor

Read `docs/j/gate5/evidence/PROTOCOL.json`, `final-source-content.json`, all seven
`final-bo1-mapN__cohort__protocol.json`/`signatures.json`, and the first retained
`final-smoke__cohort__signatures.json` row. Gate 5 sourceBase was
`0f20b0504e9562de90827aa757d44128a150ad8a` plus its recorded BO5 decider fix and desktop
test observations. Although baseline commit identity differs, SHA-256 comparison of
every retained engine-main, batch-main and data pin yielded **zero mismatches**.
All eight reproduced event, replay and statistics hashes match the retained signatures.
For Map1 seed 4240011000, replay hash is
`484000d3d3e49330dc30a09d76348ba626b9d05821b78007bdd877e09e4b408a`.
Historical evidence is unchanged. Raw generated Gate 5 replays outside this checkout
were not loaded; the retained signatures and exact producer/protocol were reproduced.

## Capture, runtime and verification

Java: OpenJDK 25.0.1+8-27 (64-bit Server VM). OS: macOS 15.7.3 (24G419).
Gradle wrapper: 9.7.1. Existing Java 25 toolchain and JUnit 5.11.4; no added dependency.

Commands ran from the isolated checkout:

```text
./gradlew :batch:testClasses :manager:testClasses
# BUILD SUCCESSFUL in 2s
```

Offline capture used the two listed test classes' explicit public main methods only.
Their output path uses CREATE_NEW, so existing expected fixtures cannot be overwritten.
JUnit methods do not call main, do not write fixtures, and never compute expected values.
Actual current output is compared against retained expected strings and digests.
Exact launch orchestration (no additional helper source file):

```python
from pathlib import Path
import subprocess, time
cp = ['engine/build/classes/java/main', 'engine/build/resources/main',
      'batch/build/classes/java/main', 'batch/build/resources/main',
      'batch/build/classes/java/test', 'manager/build/classes/java/main',
      'manager/build/resources/main', 'manager/build/classes/java/test']
for family in ('org.junit.jupiter', 'org.junit.platform', 'org.opentest4j', 'org.apiguardian'):
    cp += [str(p) for p in (Path('/Users/marius/.gradle/caches/modules-2/files-2.1') / family).rglob('*.jar')]
java = '/Users/marius/Library/Java/JavaVirtualMachines/openjdk-25.0.1/Contents/Home/bin/java'
for cls, out in [
    ('io.github.unofficialret3.cssim.batch.MapKnowledgeCompatibilityTest',
     'batch/src/test/resources/map-knowledge-v1/legacy.json'),
    ('io.github.unofficialret3.cssim.manager.match.ManagerMapKnowledgeCompatibilityTest',
     'manager/src/test/resources/map-knowledge-v1/legacy-manager.json')]:
    subprocess.run([java, '-Xmx512m', '-cp', ':'.join(cp), cls, out], check=True)
```

Capture completed once: batch 16.970 seconds; manager 2.818 seconds. These are capture
wall times, not a performance/footprint campaign or acceptance claim. Run offline mains
only against the pinned unchanged baseline and a fresh path; never regenerate expected
outputs after product changes.

```text
./gradlew :batch:test --tests '*MapKnowledgeCompatibilityTest' :manager:test --tests '*ManagerMapKnowledgeCompatibilityTest'
# BUILD SUCCESSFUL in 47s; two characterization tests, no failures
./gradlew test
# BUILD SUCCESSFUL in 5m 18s; 25 actionable tasks: 2 executed, 23 up-to-date.
# Full inventory: engine 1028, batch 107, manager 108, viewer 34, tools 25;
# 1302 tests, zero failures/errors/skips. Batch+manager executed; unchanged others up-to-date.
```

Oracle file SHA-256 (exact resource bytes, including final newline):

- batch: `468f9fb4f1693f3f866e4073cad2d445d49abca2324ea1f963efda3bd053a589`
- manager: `0c34c9bdbeebb03d9d3d8121248ae1334c233ebaefb816af5a5cf678424a0d22`

This is local macOS evidence. It does not establish actual cross-platform execution.

The supported prefix lifecycle is specifically the series consumer: `MatchSession.java:173–189`
defines saveReplay/resumePrefix, and `:79`/`:225–230` detect journal exhaustion. The
single-round `ReplayLoader.java:49–58` instead returns only RoundSetup, seed and accepted
journal, with MatchStart resolved out of band by the caller; `ReplayWriter.java:64–87`
contains no terminal/prefix marker or final event hash. This task retains a genuine
terminal schema 3 round and does not invent a standalone round-prefix lifecycle. Later
replay work must preserve the existing supported series prefix behavior and rejection
policy for unsupported formats. Source paths are under
`engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/` and
`batch/src/main/java/io/github/unofficialret3/cssim/batch/`.
