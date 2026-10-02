# Gate 4 dynamic sight, stopping and bomb coverage

Continue the authorized Gate 4 plan inline. Use a separate observer worktree from
`f1e3794`, leaving root sweep sources and the running flash observer untouched.

Add an opt-in immutable latest-tick observation in core at the existing boundary
**after movement and utility, before combat**. This is when physical smoke/blind
state and movement classification used by combat are available. Default capture
is off. No RNG, beliefs, rescoring, routes, decisions or event schema changes.
No edits in combat, perception or AI; no geometry/atlas or CS2 evidence changes.

Record living players in ascending ID order, actual side, authoritative movement
state, enemies currently visible and enemies that currently see them. Record the
same directed enemy sight with SmokeCloud blockers removed while retaining every
other blocker and the same cone/blindness. An occluded direction requires sight
without smoke and absent sight with smoke. Attribute physical smoke IDs using
single-cloud rays against the non-smoke blockers; overlapping smoke IDs stay a set,
not duplicated pair-time. Synthetic unregistered clouds remain explicitly unknown.
This measures geometric occlusion, not a tactically beneficial grenade decision.

For Planted/Defusing state, use its actual physical bomb cell. Record living actors
with cone/blindness/dynamic-blocker sight of that cell. For Defusing, also record
living T actors with actual sight of the living CT defuser. Bomb-cell visibility
and an actual defuser's visibility are distinct endpoints, neither guarantees
successful coverage or a defuse. Non-planted/defusing state yields no opportunity.

Stopping exposure uses actual `JUST_STOPPED` player-ticks and separately exposed
`STANDING` ticks; do not merge settling with stable standing. Multiply by TICK_MS
only as sampled nominal time, not continuous sub-tick exposure. Capture before a
same-tick lethal impact; later ticks exclude dead actors. Lists and nested lists
are immutable. Retain the final tick after round completion.

- [x] Red tests for smoke bloom/expiry, overlapping identities, unknown cloud
      attribution, facing/blindness/solid-wall eligibility, moving/just-stopped/
      standing exposure, physical bomb cell and defuser coverage, same-tick death,
      immutable snapshots, final tick and event/downstream RNG identity.
- [x] Add documented core record and opt-in methods; run focused/full Java/Javadoc
      and independent review before accepting observer instrumentation.
- [x] Export per-round aggregate counters outside the engine, with exact control
      event/statistics/replay signatures. Never store these as replay frames.
- [x] Independently validate tick/round/player/side joins, eligibility and bounds;
      freeze full runtime/source/content and excluded BO1/BO3 pilots.
- [ ] Capture all 3,700 original controls; report complete-series map/side intervals,
      missingness, attribution exclusions and limitations; retain exact evidence.

This fills measurement gaps. No policy candidate or Gate 4 completion follows
from instrumentation alone. Role/IGL legibility, full curves/controlled pressure,
root-cause acceptance and held-out confirmation remain open.
