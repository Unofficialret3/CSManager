# Gate 4 firearm-impact observer

## Purpose and authorization

The owner's continuing instruction is to complete Gate 4 against its existing
goals. The Gate 4 design already authorizes read-only observations for signals
absent from the event stream. This bounded extension supplies physical armor
at impact and opening-victim directed visibility, which cannot be recovered
accurately from end-of-tick state after a victim dies.

## Selected approach

Add an opt-in observer to `engine/core/RoundSimulator`, alongside its existing
read-only combat status and visibility APIs. At each actual firearm quantum,
read target loadout before armor is consumed and directed visibility before
damage is applied. Record the same tick, offset, shooter, target, health damage
and armor consumed that the existing scheduler uses. Include the target's
living teammates who can see the shooter, in ascending player ID order.

Return immutable observations for the latest completed tick only. The batch
consumer must drain these after each direct engine tick and write its own
sidecar. Observation is disabled by default and is neither an event nor replay
content. It cannot consume RNG, route queries or change beliefs, timing,
target acquisition or fire resolution. Existing diagnostics are independent.
No production files in `engine/combat`, `engine/perception` or `engine/ai`
are changed; maps and spatial atlases remain frozen.

Alternatives considered: sampling `canSee` before an external engine tick
misses movement/utility changes inside that tick; sampling after the tick
loses dead-victim eligibility; inferring armor from post-buy or end-round gear
misses depletion. The selected observation reads the exact impact boundary.

## Meaning and limits

Each impact is an expected landed-hit quantum, matching `CombatActivity.FIRED`
and `Damage`; it is not a physical shot count. Armor and helmet are absent
when the target has no economic loadout. Visibility is the existing direct-fire
check: living enemies, target facing cone, physical blockers and full blindness.
Support means a living victim-side teammate currently sees the shooter; it
does not prove an intended crossfire, a fired trade or safe bomb coverage.

The opening metric joins the first death in a round to its matching lethal
firearm impact. Fire-first rounds have no firearm opening-visibility sample.
The report must retain their denominator separately. Armor-conditioned health
damage uses armor immediately before the impact and excludes fire damage.
This observer does not supply effective smoke duration, flash attribution or
exposed stopping time.

## Verification and evidence

Tests must cover one-sided facing, mutual sight, blind targets, armor depletion
across consecutive impacts, absent physical gear, immutable latest-tick lists,
and observation-on/off event plus downstream RNG identity. A real economic
BO1 pilot must join every impact one-to-one with ordered firearm damage and
verify identical events/statistics/replay against the frozen control. Pilot
failure blocks any population report. Full capture uses the same frozen
3,700 control series, with exact signature/sidecar hashes and complete-series
uncertainty; adverse/null map cells stay visible.
