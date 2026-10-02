# Gate 4 exact flash attribution

Execute inline under the already authorized Gate 4 plan. Preserve accepted engine
policy, frozen map/CS2 evidence and the running sweep/C2 runtime snapshots.

The existing neutral `PlayerBlinded` event identifies a thrower but no throw ID.
Same-player overlapping or simultaneous flashes therefore cannot be counted as
distinct useful throws from the event stream alone. Add an opt-in, disabled-default
core observer at the existing flash detonation boundary. Capture immutable throw
ID, tick, thrower/victim IDs and actual sides, and the already-computed full/fade
ticks for each emitted exposure. A throw is observationally useful when at least
one living enemy receives positive exposure; this does not certify strategic value
or professional CS2 fidelity. Friendly/self exposures remain separate.

Use an isolated observer worktree so running frozen campaigns remain reproducible.
Do not modify combat, perception, AI, event schemas, exposure calculations, RNG,
throw order, timing, inventory or decisions. Pass the already stored round-local
throw ID through the private detonation call only; make no second calculation.

- [x] Red fixtures: same-player simultaneous throws retain distinct IDs; every
      emitted blindness joins exactly; friendly exposure classification and zero
      exposure exclusions; immutable latest-tick clearing; observation off/on
      byte-identical events and subsequent RNG draw.
- [x] Add documented immutable observation record and opt-in latest-tick methods
      in core only. Drain before advancing and before final-round transitions.
- [x] Run targeted and full Java/Javadoc validation; independent review.
- [x] Add exact-hash replay sidecars and independent ordered event joins, including
      duplicate/same-tick throws, friendlies, missing/orphan/zero-use throws.
- [ ] Freeze runtime/source/content; pilot against original BO1/BO3 control then
      replay every original control series. Report whole-series map/side cells,
      sparse eligibility, complete signatures and limitations.

Smoke occlusion, exposed stopping and useful bomb coverage remain separate open
measurements; exact flash attribution cannot substitute for them or close Gate 4.

The [excluded pipeline pilot](../../../data/calibration/2026-09-29-gate4/FLASH-PILOT.md) passed exact control signatures, independent joins, completed-ledger resume and final revalidation. The observer remains isolated at `f1e3794`; the accepted root runtime is unchanged. Population capture is the next step.
