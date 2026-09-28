# §2.1-E facing: victim facing vs killer bearing (Task 1 trace 2)

Tool: `batch/src/test/java/io/github/unofficialret3/cssim/batch/FacingKillBearingAcceptanceTest.java`
(method declared in its Javadoc). Output: `batch/build/reports/facing-kill-bearing/results.txt`.

| File | Engine | Sample | Back-turn (>135°) kills |
|---|---|---|---|
| `results-before-474c77a.txt` | 474c77a (pre-Task-5) | 7 frozen BO1 fixtures | 139 / 1114 = 12.5% |
| `results-after.txt` | Task 5 | 7 frozen BO1 fixtures | 161 / 1246 = 12.9% |
| `results-8seeds-before-474c77a.txt` | 474c77a | 56 BO1s (`FACING_SEEDS_PER_MAP=8`) | 1137 / 8879 = 12.8% |
| `results-8seeds-after.txt` | Task 5 | 56 BO1s | 1154 / 8788 = 13.1% |
| `results-4seeds-variant-dwell-across-movement.txt` | Task 5 with the dwell lock kept across cell changes (rejected) | 28 BO1s | 651 / 4475 = 14.5% (adopted code on the same 28 seeds: 564 / 4430 = 12.7%; pre-Task-5: 560 / 4445 = 12.6%) |
| `results-8seeds-after-fix1.txt` | Task 5 fix round 1 (dwell interrupt reads belief strength, not shared evidence) | 56 BO1s | 1218 / 8971 = 13.6% (`fresh` 40) |

Reproduce: after-files with `./gradlew :batch:test --tests '*FacingKillBearingAcceptanceTest'`
(prefix `FACING_SEEDS_PER_MAP=8` for the 56-BO1 file). Before-files: copy the test into a
worktree of 474c77a and run the same command (it only reads public APIs that already
existed there). For verification, `results-before-474c77a.txt`, `results-after.txt` and
`results-8seeds-after.txt` were re-run and matched these files exactly, apart from the `#`
comment lines. The 56-BO1 before-file was not re-run in full, but its first seven rows
match the re-run seven-fixture before-file.

**Result: trace 2 did not measurably improve.** The back-turn rate is the same before
and after, within noise (56 BO1s: 12.8% vs 13.1%, difference ≈0.6 SE). The cause
breakdown explains why. Of 1154 back-turn kills after Task 5, 484 are `late` (the belief
naming the killer's zone was updated no more than 5 ticks before the kill, less time than
a 180° turn takes at the turn cap, usually from the fatal gunfire itself). 378 are `none`
(no belief about the killer at all), 149 are `eng` (tracking a different visible enemy,
where target priority is mandated) and 105 are `stale`. Only 38 (3.3%) are `fresh`,
meaning a permitted belief old enough to have turned toward. Before Task 5 that figure
was 24. Most back-turn kills are information or timing failures, not attention-ranking
failures, so permitted-information facing cannot remove them. Doing so would need hidden
information, an unmodeled reaction, or changes in perception or positioning, which are
out of this task's scope.

**Correction (trace-2 follow-up):** the files above were produced before a measurement fix. The
old stepping read every round-ending kill from the next round's respawned players, which carry
the default 0° facing. Corrected 56-BO1 rates are 12.4% before Task 5 and 13.0% at `4030142`. The
Map1/Map6 rise holds up on new seeds, and a route-intent ablation explains it; see
`trace2-investigation/README.md`.
