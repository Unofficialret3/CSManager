# Optional controlled CS2 grenade-effect capture protocol

**Status, 2026-09-29:** The project owner accepted tested flash/smoke simulator
assumptions for Gate 3. This protocol is for a future fidelity study, not a
current Gate 3 input requirement. See [the decision](../../DECISIONS.md) and
[effect report](gate-3-effects.md).

The analysis code and 40 professional demos are already in this repository. This
development host is Apple Silicon macOS with no CS2 installation. CS2 is listed
by Valve for Windows and Linux, so a new controlled game recording cannot be
produced on this host. The professional demos are observational and contain no
`player_blind` events under the pinned parser; they cannot turn into controlled
flash trials by further filtering.

The [public OpenCS2 archive](https://huggingface.co/datasets/blanchon/opencs2_dataset)
has tick-aligned professional POV recordings, but they are uncontrolled match
observations. The [source audit](gate-3-effects.md#public-recording-search-2026-09-29)
found no public paired controlled trial set satisfying the grenade matrix below.

## Grenade-effect capture: one supported CS2 machine

The smallest useful future handoff is **one raw CS2 `.dem` and one synchronized
victim-view screen recording** from a Windows/Linux CS2 session, placed under
`generated/reference/gate3-controlled/`. The demo supplies build/protocol,
detonation ticks, positions, view angles and per-tick flash state; the video
supplies the actual visible/occluded smoke outcome that the demo's ordinary
event tables do not expose. Include a short text note identifying the trial
order and the stationary target/observer, or speak each trial label in the
recording. No Steam credentials, private account data or manually calculated
statistics are needed. Preserve the original `.dem` and video bytes.

In one map with a clear sightline and a solid-wall alternative, hold the thrower
and victim still for each trial. Run at least three repeats of each condition:

| Trial family | Controlled conditions |
| --- | --- |
| Flash facing/distance | Victim faces toward, sideways and away from one flash at near, middle and far positions with clear line of sight. |
| Flash LOS | Repeat one fixed distance/facing with the solid wall between flash and victim, then without it. |
| Flash overlap | At one fixed clear position, detonate a second flash while the first effect remains; repeat with no second flash. |
| Smoke visibility | Keep a stationary target on a fixed sightline. Record before detonation, bloom, full cloud and expiry, with one smoke on the line, one off the line, and two overlapping clouds. |

Do not mix live combat or extra grenades into a trial. The exact distances and
angles can be derived from the demo; fixed positions and an unambiguous trial
order are enough. Once the two files are present, the remaining work here is to
hash the inputs, extract tick-aligned states, reconcile the video visibility
intervals, compare against the current simulator's explicit approximation and
report residuals and uncertainty by condition. A `.dem` alone cannot validate
effective smoke visibility.

## D6 comparison: accepted scope

The J simulator uses custom maps; the audited professional reference uses
`de_mirage`. No additional professional Mirage demos can remove that geometry
gap. The current gear audit also finds zero all-ten-armored rifle/sniper J
rounds, against 96 in the reference. This is a design-level comparability
problem, not a missing file.

The project owner accepted resolution (1) on 2026-09-29. The alternatives were:

1. **Manager-game scope:** accept the completed D6 capability audit and shared
   reducer, retain every unmatched professional metric as `N/A`, and move
   distribution-level realism to Gate 4. This is the revised Gate 3 D6
   Definition of Done.
2. **Same-map external comparison:** add a reviewed CS2 `de_mirage` geometry and
   compatible economic/full-buy campaign to the simulator, then rerun and audit
   a matched J cohort. This is substantial new map and behavior work, not an
   analysis-only follow-up; the existing frozen Map1–Map7 must stay unchanged.

The accepted choice preserves honest capability flags and avoids presenting
custom-map results as a Mirage fit. Gate 4's behavior and plausibility review
remains required.
