# Candidate C1 — CT post-plant calls from ordinary plans

**Status: rejected at the paired training target gate.** All eight baseline
and treatment event/spatial arms passed exact verification. Map6 improved,
but Map4's paired interval included zero. The three template changes were
rolled back; see the [decision](../C1-TRAINING-DECISION.md). No candidate has
been accepted.
The [frozen control](../CONTROL-REPORT.md) has high conditional no-six-cell
explosion rates on Map4 and Map6. The [action-zone probe](../ACTION-ZONE-PROBE.md)
shows selected CTs holding non-bomb zones after plant. The
[complete 500-match-per-map action-zone diagnostic](../ACTION-ZONE-REPORT.md)
finds that many successful defuses also start off-site and that 42–43% of
no-six explosions already selected a planted-site `Hold` within ten seconds.
The missing transition is therefore a plausible partial mechanism to test,
not a demonstrated explanation of all no-six outcomes.

An exploratory exact join of the first 20 frozen-control matches in each
target arm found that the affected three templates were selected for **47/49**
Map4 and **63/70** Map6 no-six explosions; the remaining 2 and 7 selected
`ct-retake`. This verifies that C1 reaches most sampled failure cases, while
also leaving some control failures outside its changed inputs. The join is a
post-control, seed-order exposure probe, not a treatment effect or an
independent estimate of template-specific risk.

## Mechanism and bounded change

`ct-heavy`, `ct-heavy-mid` and `ct-explore` have phases that may remain active
after a plant without a `bombPlantedAt` transition. In those phases the
gameplan can continue binding CT `Hold` objectives away from the bomb.
`ct-retake` already uses a caller-issued planted-bomb transition and is the
model for C1. Add `CALLER_ISSUED` planted-bomb transitions from every phase
of the first three CT templates that can remain active after a plant,
targeting a five-slot phase at the public planted site. Keep the existing
pre-plant role distribution, communication delay, caller choice and phase
duration rule. No map geometry, engine AI/combat/perception implementation,
buy policy or weapon data changes. This is a tactic-template candidate, not
a universal forced-retake rule; a caller may defer or decline the call.

The alternative of forcing a `PRE_AGREED` transition on every plant would
make the signal more reliable but bypass the existing caller decision.
An engine-level action override would cross the explicitly protected AI
boundary and change all CT styles. C1 uses the project's existing
template/call mechanism first; its limitations are measured, not assumed
away.

## Frozen comparison before treatment outcomes

- Pair baseline and C1 on the same complete-series seeds. Training starts
  at `4205100000`, validation at `4206100000`, confirmation at
  `4207100000`; within each phase Map1–Map7 BO1 arms use offsets
  `0,1000,…,6000` for 500 matches each, and the 200 active BO3s use
  offset `100000`. These ranges are disjoint from the frozen control and
  from one another. Run the baseline on those seeds before modifying the
  templates, then run C1 with exact executable and JSON hashes. Preserve
  all aborts and raw event signatures. The machine-readable manifests are
  [training](../../../../docs/j/gate4-c1/training.json),
  [validation](../../../../docs/j/gate4-c1/validation.json) and
  [confirmation](../../../../docs/j/gate4-c1/confirmation.json); baseline
  and treatment for a phase use the same manifest bytes.
- Primary target: the no-six-cell rate among explosions with at least two
  CTs alive at plant, separately on Map4 and Map6. Both maps must show a
  resolved paired improvement in validation and confirmation; a favorable
  pooled number cannot hide a worsening on either map. Also report the
  eligibility denominator, plant and defuse rates, and time to first
  planted-site `Hold` so a denominator shift cannot masquerade as a retake
  gain.
- Nonregression: no resolved worsening greater than five percentage points
  in CT win rate, five-second firearm traded-death rate, plant/defuse rate
  or other measured primary spatial outcomes on any active map; no resolved
  delay greater than five seconds for first contact or round duration.
  Opening-victim visibility and effective coverage remain `N/A` until a
  verified observer supplies them; this gap blocks final Gate 4 promotion.
- Resample **paired complete matches or BO3 series**, never individual
  rounds, for pointwise 95% intervals. Keep every map/gear/side and
  regulation/OT cell, including null and adverse results. Abort, replay,
  serial/parallel or source/content mismatch rejects the candidate.
- Roll back C1 if its target is unresolved, either target map worsens, or a
  nonregression/safety gate fails. Any later policy change invalidates its
  confirmation and requires a fresh paired comparison.

This card predeclares a concrete test, not a promised improvement or a Gate
4 sign-off. Training outcomes may reject C1 without changing the accepted
control evidence.

The exact [three-template patch](../../../../docs/j/gate4-c1/c1-template.patch)
was prepared and tested in a disposable copy, then applied only after the
paired baseline finished its event and spatial capture. The new
bundled-template mechanism test failed on baseline and passed with the patch.
The full Java suite also passed after application. The separate [execution
record](../../../../docs/j/gate4-c1/TREATMENT-PROVENANCE.md) gives the exact
baseline and treatment fingerprints and event-verification status.

The applied treatment's exact template SHA-256 values are `20e1f1ea26c96444ed15c89dd4a67f61fa82d5122e5c5e3645d118062b2c6915`
(`ct-heavy`), `f76942f908ebb42764ab96adbe435e1e0a2109f6572d9f6a40d4c2c762611a55`
(`ct-heavy-mid`) and `06ff07fa8914a65d1b7752445e9b9779180aafad390dfcbe7e4ab43f9c347042`
(`ct-explore`). The treatment manifests freeze these applied bytes.

The measurement-only [batch spatial launcher](../../../../docs/j/gate4-c1/Gate4SpatialBatch.java)
reuses loaded immutable inputs across fresh `MatchSession`s while calling the
unchanged `Gate4SpatialCapture.capture`. On Map1 baseline seeds
`4205100000`–`4205100002`, its event hashes and gzip sidecar SHA-256 values
matched the original one-process-per-series exports exactly. The
[resume/verifier](../../../../docs/j/gate4-c1/capture-spatial-batch.py)
checks each declared event hash and writes a sidecar digest only after that
series completes. This changes export throughput, not the match policy.

The complete training reports and two target-map paired intervals are retained
in the [decision record](../C1-TRAINING-DECISION.md). The target-first runner
was stopped after Map4 failed the predeclared resolved-improvement rule;
unreduced nonregression and held-out cells are explicitly untested, not
silently accepted.
