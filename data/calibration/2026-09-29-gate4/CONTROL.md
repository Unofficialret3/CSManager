# Gate 4 frozen control design and pre-outcome precision review

Declared 2026-09-29 before any treatment/candidate output. The three-series
[pilot](PILOT.md) tested plumbing only; its outcomes cannot select seeds,
weights, maps or a favorable subgroup. The untreated active Map1–Map7 content,
buy policy, roster, tactics and geometry are the control. The exact executable,
all repository JSON inputs and source hashes are frozen separately by
`run_match_acceptance.py` for each campaign arm. Every arm must use the same
content hashes and installed jar hashes; a changed hash invalidates pooled
control interpretation even if individual arms verify.

The immutable [machine manifest](CONTROL.json) declares seven forced-map BO1
arms, 500 independent matches each, plus 200 unforced active-pool BO3 series.
Seeds are disjoint, and the pilot `4204000000`–`4204000002` is excluded.
Training, validation, confirmation and pressure-pair ranges are disjoint from
control. A match/series, not a round or player, is the uncertainty unit.
The forced BO1 map is a declared design stratum; no map is chosen after seeing
its outcome. Initial sides follow the active pool and engine veto rules.

The default J-prework budget is retained. At a 50% event rate, 500 independent
BO1s yield an approximate uncorrected binomial 95% half-width of 4.4
percentage points; 200 BO3s yield about 6.9 points for a series-level binary
outcome. This is only a planning calculation: conditional planted-round,
gear, adverse and side-specific denominators can be much smaller, and rounds
inside one match are dependent. The 1,000 paired pressure comparisons remain
reserved for a *declared* pressure candidate; they are not part of the
untreated control. No budget was changed after viewing treatment results.

`gate4_control.py` validates unique nonoverlapping seed ranges and rejects
missing series. It invokes the frozen runner one arm at a time and will build
a report only when all 3,700 declared units are present and independently
reconciled. Large raw events and sidecars remain in ignored `generated/`;
compact signatures, content hashes, all cells, uncertainty and adverse cases
will be committed after the cohort is complete. Example commands:

```sh
python3 -m tools.refstats.gate4_control data/calibration/2026-09-29-gate4/CONTROL.json generated/gate4-control --arm map1-bo1
python3 -m tools.refstats.gate4_control data/calibration/2026-09-29-gate4/CONTROL.json generated/gate4-control --spatial-arm map1-bo1
python3 -m tools.refstats.gate4_control data/calibration/2026-09-29-gate4/CONTROL.json generated/gate4-control --report
```

The spatial command uses each arm's frozen jars and checks the observed event
hash against the unobserved signature for every seed. Its append-only digest
ledger permits resuming after a completed sidecar. The report command must
fail until every declared series has both a raw export and a verified sidecar.
No partial arm or unverified file counts toward Gate 4 acceptance.

The control runner copied its executable jars and source/JSON fingerprints
before running each arm. On 2026-09-30, after all 3,700 event exports were
complete but while their frozen-jar spatial sidecars were still being captured,
the Python report reducer's bootstrap loop was optimized to resample cached
per-series totals. This did not change any simulator input, jar, event or
sidecar; it changed only how the same whole-series totals are recombined for
confidence intervals. A seeded fixture and a randomized eight-group,
500-resample comparison against the original reducer found no result
differences. The final report records separate SHA-256 hashes for its analysis
source, so that this post-freeze analysis revision is explicit.
Independent series verification and spatial reduction run in a bounded
four-process pool; results are consumed in manifest order. This changes wall
time, not the bootstrap unit or reduction definition. The one-series active
pool integration test exercises the process-pool report path.
