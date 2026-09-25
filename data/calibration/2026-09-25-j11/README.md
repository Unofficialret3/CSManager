# J-11 — map-independent technical acceptance, 2026-09-25

The user is building the authored maps separately. This cohort uses the bundled
seven-slot diagnostic pool over control_01/Map1 geometry; no map/tactic files were
edited. The prior plan and critical review are in
[docs/j/J-11-review.md](../../../docs/j/J-11-review.md).

## Protocol and reproducibility

Twenty independent BO3 series, seeds **1101100000–1101100019**, actual MR12/MR3,
default frozen policies, no tuning. Unit of sampling: **series**. Rounds and maps
within a series are dependent; round descriptions below carry no inferential claims.
The proposed larger behavioral/calibration cohorts are deferred, not silently counted
as completed by this smoke.

```sh
./gradlew :batch:installDist
python3 -m tools.refstats.run_match_acceptance /tmp/csmanager-j11-frozen-final
```

Use a new destination to reproduce. The wrapper copies installed engine/batch jars,
checks the copy against source jars, writes `manifest.json` before running, then uses
only those copied jars. Serial budget 2,000; replay budget 1; parallel budget 37 with
two workers across independent series. Exact jar/source hashes, base commit, working-
tree caveat and Java version are retained. Rehash after completion confirmed unchanged
executables. This was macOS with OpenJDK 25.0.1; the base commit alone does not capture
the uncommitted J-09/J-10/J-11 work.

`signatures.json` compares engine event SHA-256, canonical Java statistics SHA-256,
**full accepted-input replay SHA-256**, winner and ordered map winners. Every serial,
parallel and replay signature agrees. `python-verification.json` independently checks
every Java per-round/aggregate/economy field against raw event records, verifies the raw
canonical event hash/count, and reconciles signed cash changes, final engine balances,
map winners and series score. Rating comparisons allow only floating arithmetic
rounding (absolute 1e-9, relative 1e-12); integer counts compare exactly.

## Results

| Observation | Result |
|---|---:|
| Completed independent series / aborts | 20 / 0 |
| Completed rounds | 1,289 |
| Rounds per series: min / median / max | 48 / 64.5 / 90 |
| OT rounds / series containing OT | 105 / 14 |
| Series winners: alpha / bravo | 6 / 14 |
| Round winners: T / CT | 712 / 577 |
| Endings: elimination / explosion / timeout / defuse | 728 / 465 / 94 / 2 |
| Round duration median / nearest-rank p90 | 51.9 / 87.7 seconds |
| Purchase transactions / total spend | 25,127 / 36,653,650 |
| Plants / utility throws | 467 / 962 |
| Negative reset entries / capped awards observed | 855 / 0 |

`series-summary.csv` preserves per-series counts. `summary.json` and raw per-series
reports retain underlying values. Only two defuses and zero capped awards occurred:
keep that limitation visible even though controlled tests cover the corresponding
mechanics. This is no map-quality, balance or professional-rating acceptance and
provides no pressure/policy calibration result. Sparse observations were not removed.

## Failed attempt and correction

The first frozen attempt used the same declared seeds and stopped at series 1:
strict replay serialization differed in 134 origin fields, all RECOMMENDED→OVERRIDE.
Events and gameplay results matched. Both old replay consumers applied resolved
recorded inputs via explicit live APIs, losing reporting provenance in the newly
constructed journal. Retain that attempt's manifest, failure transcript and finding
under `failed-provenance-attempt/`.

The corrected engine preserves recorded origins through the same legality/atomic-
commit paths, without recomputing recommendations. Both immediate and paced replay
are covered. The full replay signature criterion stayed strict; the final run repeated
the same 20 seeds on new frozen jars. No outcomes or seeds were selected to obtain a
pass and no gameplay parameters were adjusted.

## Retained versus generated artifacts

- All 20 accepted-input replays and compact player/economy/round/encounter/result reports
  are retained, together with manifests, signatures and Python verification.
- `series-0002/` additionally retains the raw gzip event stream and full Java metric
  expectations. It contains OT; it was selected for coverage, not favorable metrics.
  Recheck directly with:
  `python3 -c 'from tools.refstats.full_match import verify; print(verify("data/calibration/2026-09-25-j11/series-0002"))'`.
- Other raw streams and full Java expectations remain generated local artifacts under
  `/tmp/csmanager-j11-frozen-final/cohort/`; frozen jars remain under its sibling `lib/`.
  They are reproducible, not promised permanent local storage. `artifact-hashes.json`
  records every output's exact hash, size and whether it is retained here.
- `macos-ci-profile/` contains actual local results for the CI seeds
  1101101000–1101101002, which also passed Python reconciliation. Linux/Windows and
  the remote cross-OS comparison are **not yet observed**. The workflow now requires
  those real artifacts before that gate passes; synthetic comparator tests do not count.

Final Java/Python/desktop verification and the full open-gate ledger are recorded in
[J-11-review.md](../../../docs/j/J-11-review.md). New authored-pool, human play-feel and
map-dependent calibration acceptance remain open.

## Post-cohort immediate-API audit

The final audit subsequently tightened `FullMatchReplay.replay` for truncated completed
recordings, unused suffixes and wrong side-choice map IDs. The 20-series runner uses
`MatchSession`'s already strict paced replay, so its execution path was unaffected.
The original cohort manifest was not overwritten. A separately frozen three-seed
post-audit profile records the final executable and compares the same seeds against
`macos-ci-profile/`; see `post-audit-profile/`. This preserves the distinction between
what executable produced each result instead of retroactively relabeling older evidence.

The post-audit profile passed all serial/parallel/replay and Python checks; its event,
statistics and full-replay signatures are identical to the earlier same-seed macOS
profile (`post-audit-profile/comparison.json`). Full Java/Javadocs and Python checks
also passed on the final build. Cross-OS results remain pending.
