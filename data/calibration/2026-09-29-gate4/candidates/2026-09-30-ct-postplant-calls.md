# Candidate C1 — CT post-plant calls from ordinary plans

**Status:** pre-treatment hypothesis; no implementation or outcome yet.
The [frozen control](../CONTROL-REPORT.md) has high conditional no-six-cell
explosion rates on Map4 and Map6. The [action-zone probe](../ACTION-ZONE-PROBE.md)
shows selected CTs holding non-bomb zones after plant. The complete 500-match
action-zone diagnostic on both maps is required before this candidate is
promoted to a treatment; selected failures alone cannot establish frequency
or cause.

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
