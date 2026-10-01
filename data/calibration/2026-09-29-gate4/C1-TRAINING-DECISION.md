# C1 paired training decision — rejected

The three-template caller-issued CT post-plant transition candidate did not
pass its predeclared two-map target. Its eight baseline and eight treatment
arms each completed seven 500-match BO1 cohorts and 200 active BO3 series.
Event, replay, parallel, independent Python and same-seed spatial signatures
were verified with zero aborts. The full baseline and treatment reports have
SHA-256 values `4d9bb65cfa3bea2f93878372787b3dffeacc18e3237533950165da53a87a4236`
and `24b98856bc29a541fbf88651c662d85e207bf9d1d779cfdd856e21f6038c4cc4`.
The [exact primary rows](C1-TRAINING-PRIMARY.json.txt) preserve the paired
analysis output and its source fingerprints.

| Primary: no-six explosion / eligible explosion | Baseline | C1 | Paired delta, 95% complete-match interval |
| --- | ---: | ---: | ---: |
| Map4 | 1,331/1,995 = 66.72% | 1,217/1,874 = 64.94% | −1.78 pp [−4.71, +0.83] |
| Map6 | 1,845/2,748 = 67.14% | 1,655/2,659 = 62.24% | −4.90 pp [−7.32, −2.50] |

The [candidate card](candidates/2026-09-30-ct-postplant-calls.md) required a
resolved improvement on **both** maps and rollback if either target remained
unresolved. Map4's paired interval includes zero, so C1 is rejected at the
training gate despite a resolved Map6 improvement. The target-first paired
runner was stopped after these two complete arms; all-map nonregression and
action-zone intervals were not reduced, and validation/confirmation were not
run. Those omissions cannot be read as passed checks. The three templates
and mechanism test were restored to the exact untreated baseline; all
`data/**/*.json` hashes match the frozen baseline arm manifest again. The
patch and raw treatment evidence remain retained for audit, not promotion.

The complete reports add a descriptive constraint on the mechanism. In
Map4 no-six explosions, all CTs initially alive at plant were dead at the
last observed tick in 1,316/1,331 baseline cases and 1,216/1,217 C1 cases;
Map6 counts were 1,823/1,845 and 1,654/1,655. This does **not** establish
that those CTs died because of a retake route or that they could have defused
if they survived. It shows why changing the selected site alone is unlikely
to explain most conditional no-six failures.

An exploratory seed-order probe of the first 20 Map4 matches per arm found
planted-site `Hold` within ten seconds in 56.17% of eligible baseline plants
and 93.42% with C1. Site `Hold` ever rose from 62.35% to 97.37%. Among the
47 C1 no-six explosions in those 20 matches, all initially living CTs died;
their median minimum bomb distance was 10.55 cells, after a median 33.98-cell
maximum reduction. The corresponding baseline subset had 59 no-six
explosions, 58 with all initial CTs dead, median minimum 13.29 cells and
median reduction 33.10 cells. These were post-outcome exploratory traces,
not a predeclared effect estimate or independent acceptance sample.

The next mechanism study should join planted-site action selection to actual
route, first enemy contact, death position and remaining fuse time on both
maps. A data-only call change has now been tested and rejected for the
two-map target; further coefficient or AI-policy changes require their own
root-cause evidence, explicit folder authorization where applicable, and
fresh paired training and held-out confirmation.
