# J-00 / J-01 implementation review — 2026-09-24

## Plan before code

Add stable TeamId, a five-player TeamRoster, SideAssignment, MatchFormat,
FullMatchSetup, and a strict canonical setup manifest codec. FullMatchSetup owns an
ordered map pool of existing RoundSetup content and checks player identity/order and
stable skills/dispositions/designation across maps. Keep legacy constructors unchanged.
The manifest resolves supplied immutable round content by map ID and verifies its
actual RoundContent hash; it is not yet a self-contained full-match replay.

Record frozen simulator rules and source limitations before activating money behavior.
Do not build a rules interpreter or unused generic tournament framework now. Lifecycle
format is typed; economic rules remain a versioned data contract for J-03.

## Critical review

- A side-assignment map alone permits two teams on T: use exactly two distinct IDs
  in a typed T/CT pair. Swapping returns a new value; player IDs never change.
- A list of ten players alone permits duplicate IDs: validate globally, including
  roster overlap and exact order across maps. Preserve caller-declared roster order.
- Sorting maps would alter veto preference/tie order: preserve explicit pool order;
  ignore only lookup-map insertion order during manifest resolution.
- A setup hash of revisions misses edits: reference actual existing RoundContent
  hashes, and encode format values rather than only a ruleset name.
- A codec accepting unknown keys lets misspelled limits silently default: reject
  missing/extra fields and fractional/out-of-range integers before construction.
- Copying RoundSetup players into a second player model risks divergence: reference
  existing round templates, enforcing stable attributes/disposition/IGL designation.
- No new RNG, ticking or combat code is needed for these contracts. J-02 must wire
  them into actual execution before claiming production full-match support.

Tests: side-swap roundtrip and unknown teams; overlap/duplicate/map/roster rejection;
manifest roundtrip, lookup insertion-order invariance, content tampering and invalid
schema/numeric fields. Run existing Java suites and Javadocs after focused checks.

Round-context/event/journal wiring belongs with the J-02 state machine, where its
semantics can be exercised. J-01 remains partial until that integration exists; do
not add dead event types just to claim that checklist complete.

## Implemented and checked

Implemented the six planned identity/setup/manifest types, without changing existing
engine execution or dependencies. Eight new tests cover the failure cases above.

Validation on 2026-09-24:

- `./gradlew :engine:test --tests '*FullMatchManifestTest' :engine:javadoc`: passed.
- `./gradlew test :engine:javadoc :batch:javadoc :viewer:javadoc`: passed.
- 795 Java tests: engine 687, batch 66, viewer 21, tools 21; no failures or skips.
- Engine Javadocs retain 46 pre-existing warnings; no new type warnings.
- Rule snapshot JSON, referenced weapon IDs, rating weights and veto counts checked.
- `git diff --check`: clean.

Logs: `/tmp/csmanager-j01-focused.log` and `/tmp/csmanager-j01-validation.log`.
No desktop/Python rerun was needed: no UI, Python, or runtime behavior changed.

J-00 design snapshot is complete. J-01 remains in progress: decision/event/journal
context and actual lifecycle integration are not implemented. The next bounded step
is the J-02 shared-owner repeated-round state machine with that remaining context
wiring. FullMatchManifest is external-content setup transport, not match replay.

Follow-up: J-02 now wires round context, boundary events and contextual team inputs
into actual repeated-round execution; see `J-02-review.md` for current evidence.
