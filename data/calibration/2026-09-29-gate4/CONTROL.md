# Gate 4 frozen control design and pre-outcome precision review

Declared 2026-09-29 before any treatment/candidate output. The three-series
[pilot](PILOT.md) tested plumbing only; its outcomes cannot select seeds,
weights, maps or a favorable subgroup. The untreated active Map1–Map7 content,
buy policy, roster, tactics and geometry are the control. The exact executable,
all repository JSON inputs and source hashes are frozen separately by
`run_match_acceptance.py` for each campaign arm. Every arm must use the same
content hashes and installed jar hashes; a changed hash invalidates pooled
control interpretation even if individual arms verify.

All eight completed event arms carry the same source base commit
`accb2a765e6100824b28033d388b485b296bb68a`, 267 JSON-input fingerprints
and 383 Java/Python source fingerprints. Their frozen engine jar SHA-256 is
`38e3d75390658d3bcaae80574082b69d7e36dcdba596262f888ddcc08ee46d45`;
the batch jar is
`ed2d63484201dc6a2898288ed9c1aedca91c86ab9a0674f941673aaaf779d215`.
Each arm reports zero aborts and identical serial, one-tick replay and
two-worker parallel signatures; Python independently reconciled all declared
series. The report rechecks raw streams and sidecar digests rather than trusting
these summary flags.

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

The compact [3,700-row signature archive](CONTROL-SIGNATURES.jsonl.gz) records
each declared seed, canonical event/statistics/replay hash and exact spatial
sidecar SHA-256 in manifest order. It is deterministic gzip (`mtime=0`) and has
SHA-256 `7dd9a3317ee8cb17b03e15e4652a0df22ceb8c77f78b81755e49bb4b13f6c6af`.
The archive was assembled only after all eight append-only sidecar ledgers
reached their declared counts; the complete report separately rechecks the
underlying raw files.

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
eight-process pool; results are consumed in manifest order. This changes wall
time, not the bootstrap unit or reduction definition. The one-series active
pool integration test exercises the process-pool report path.

The 200-series active BO3 export has already passed the separate
capability-matched [reference audit](../../../tools/refstats/j_reference_compare.py)
against the retained [96-round, 12-cluster CS2 cohort](../2026-09-22-pre-j/reference.json).
It contains 11,495 completed rounds, 9,932 regulation non-opening rounds,
and only **37** rounds in which all ten players had armor and rifle/sniper
gear after buy. All nine supported metric rows in the audit carry the verdict
`N/A (cohort unmatched)`: the seven active custom maps are not Mirage, and
the 37-round gear overlap is too narrow for a geometry-dependent fit.
Physical shot count, discrete hitgroups and walking-conditioned accuracy
remain unsupported. The full per-series audit and hashes are retained at
`generated/gate4-control/active-bo3/reference-comparison.json` (SHA-256
`b9bf23c114f15281d8a714b41eff0f2f6350212bd742bc83157dc9f9edcea7aa`);
the frozen CS2 source and extraction provenance remain in the linked reference
package.
