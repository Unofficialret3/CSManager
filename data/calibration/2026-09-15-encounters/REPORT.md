# Encounter audit and teammate destination spacing

## Decision

Keep deterministic teammate destination reservations: they remove a demonstrated
stacking artifact on Map1. F7/G3 realism acceptance remains open. Small maps are
movement, objective and determinism regression fixtures; they are not required to
reproduce Mirage distributions. The earlier Trade-weight candidate remains rejected
because it worsened the primary Map1 comparison.

This is one spatial change, with no weight or combat-coefficient tuning. A player
prefers reachable zone/reposition cells that living teammates neither occupy nor
are moving toward. Stable player order resolves competing choices. If no free cell
is reachable, occupied reachable cells remain eligible. Exact bomb pickup/defuse
positions remain shared. This is soft destination spacing, not collision physics;
players can still cross and full zones can still stack. Enemy positions do not
participate in reservations. The scenario policy fingerprint is F7-v2-team-destinations.

## Evidence and fresh-seed result

Discovery: 500 Map1 rounds, seeds 200042–200541, plus 100 rounds per small map.
In Map1, 557 of 780 traded victims occupied exactly the same position as a living
teammate. Common endpoints were A_SITE (1648,2224) and B_SITE (1296,304).
Independent nearest/farthest destination selection in TacticalAi explained this.
Read-only audit event hashes match all 700 corresponding historical baseline rounds.

Confirmation uses 500 previously unused matched Map1 seeds, 400042–400541. Both
teams use all-eight-attributes 80, neutral dispositions, default weights, AK-47,
Team A on T, no armor/economy. These are independent rounds, not complete matches.

| Map1 measurement | Baseline | Destination spacing |
|---|---:|---:|
| Deaths | 2,971 | 2,853 |
| Victim exactly overlaps a living teammate | 1,274 (42.88%) | 0 |
| Overlap among five-second traded deaths | 577 / 801 (72.03%) | 0 / 474 |
| Traded within 2 seconds | 25.35% | 15.00% |
| Traded within 3 seconds | 26.25% | 16.02% |
| Traded within 5 seconds | 26.96% | 16.61% |
| First geometric LOS, mean | 16.802 s | 16.744 s |
| First directed visibility/acquisition, mean | 16.883 s | 16.786 s |
| Acquisition → first firing quantum, mean | 0.504 s | 0.501 s |
| First kill, mean (sub-tick) | 17.476 s | 17.385 s |
| Opening victim sees attacker | 8.8% | 17.8% |
| CT wins | 25 / 500 | 30 / 500 |
| Time-expired rounds | 11 / 500 | 22 / 500 |

The extracted 96-round Mirage loadout cohort has traded-death rates of 13.66%,
16.80%, and 21.82% at 2/3/5 seconds. Spacing removes excess immediate revenge,
but the five-second rate now falls below that reference: this is not a complete
distribution fit. The change shifts outcomes too: Map1 bomb explosions rise from
415 to 436 and time-expired rounds double. Movement tests cover full and disconnected
zones; they do not establish that the resulting tactics are good.

## Contact timing and trade interpretation

The baseline first geometric opportunity is already at 16.8 seconds; directed
visibility and acquisition follow nearly immediately, with roughly half a second
to a firing quantum. The reference first kill is about 40.5 seconds, but these are
different maps and tactical setups. Adding 23 seconds of reaction delay would not
address the measured cause. First mutual visibility can occur after the first kill
and is absent in some rounds. Global first-event stages can involve different pairs.

After spacing, 82.2% of opening victims still cannot see the attacker. Discovery
traces show CTs moving toward assigned destinations with their backs to approaching
Ts; coordinated coverage and travel-facing behavior remain the next investigation.
Inspect the approach paths and knowledge available to each CT before changing facing
or route selection. Do not give players unseen enemy positions or change reaction
curves to compensate for map geometry.

Of 801 baseline five-second traded deaths, 333 had a trader already targeting the
killer, 36 had already fired in that ongoing contact, and 479 had a Trade commitment
on a subsequent tick before revenge. After spacing these are 177, 35 and 304 of 474.
These categories overlap. A Trade commitment is zone based and does not prove intent
toward that particular death. Revenge kills and deliberate Trade actions are therefore
reported separately. Killer exposure, displacement and teammate distances are retained
in the raw audit and aggregate JSON.

## Small-map regression observations

100 matched fresh seeds per map; neither fixture has a Mirage target gate.

| Fixture | Overlapping victims, before → after | Five-second trades | CT wins | Timeouts |
|---|---:|---:|---:|---:|
| arena_01 | 28 → 1 | 56.60% → 52.17% | 34 → 61 | 0 → 0 |
| control_01 | 74 → 0 | 38.51% → 38.52% | 52 → 48 | 12 → 9 |

Arena has a substantial side-result shift, so this change must not be described as
balance neutral. Both versions still end 97 arena rounds by elimination. Existing
movement/objective tests pass; no requirement says the fixture must retain its old
win rate after changing destination geometry.

## Validation and artifacts

- Java tests cover byte-identical observed/unobserved runs, both side orientations,
  AK/AWP, repeat exports, output protection, separated destinations, full zones and
  disconnected free cells. Full Gradle tests and engine/batch Javadoc pass; Javadoc
  retains 15 existing warnings.
- Python tests independently compare audit trades at all three windows against
  ordinary exported kill events and check missing-value handling. Full suite:
  35 tests, one optional archive integration skipped because pandas is unavailable.
- [Discovery traces](DISCOVERY.md), [fresh-seed traces](SEEDS.md),
  [summary](summary.json), [input/source/runtime hashes](provenance.json).
- Raw files and frozen before/after runtimes: `generated/encounter-audit/`.
  Historical baseline is the retained runtime, not current source.

## Reproduce

From the repository root, choose output directories that do not already exist:

```sh
./gradlew test :engine:javadoc :batch:javadoc :batch:installDist
batch/build/install/batch/bin/batch \
  --a data/calibration/2026-09-15-encounters/inputs/a.json \
  --b data/calibration/2026-09-15-encounters/inputs/b.json \
  --map data/maps/Map1.json --n 500 --seed 400042 \
  --audit-out generated/encounter-replay/map1 \
  --out generated/encounter-replay/map1.csv
python3 -m tools.refstats.encounter_report \
  --audit generated/encounter-replay/map1 \
  --out generated/encounter-replay/report
python3 -m unittest discover -s tools/refstats -t .
```

For the baseline use `generated/encounter-audit/runtime/bin/batch` with the same
arguments and separate outputs. For each fixture replace the map with `arena_01.json`
or `control_01.json` and use 100 rounds. Runtime and input hashes are in provenance.
All raw audit times use simulation seconds; FIRED is an expected landed-hit quantum,
not a physical shot. Kill time uses its matching quantum, while trade eligibility
retains inclusive 100-ms tick windows and event order. Same-tick revenge has no
post-kill geometry sample and therefore leaves exposure fraction blank.
