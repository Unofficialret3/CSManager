# Gate 4 behavioral acceptance design

## Intent and decision boundary

The project owner asked to begin Gate 4 after accepting Gate 3's explicitly
limited manager-game scope. Gate 4 asks whether the *current, post-J* simulator
produces coherent full-match behavior across the active maps, sides, roles,
equipment and pressure states. It must expose failures and establish their cause
before tuning. It does not claim that custom Map1–Map7 reproduce Mirage or that
unmeasured CS2 grenade/armor mechanics have been verified.

The selected approach is **measurement first, then one bounded candidate at a
time**. Immediate weight changes would mix geometry, buy policy, equipment,
economy, team calls and spatial policy effects. A reference-only fit is also
insufficient because the audited professional cohort is Mirage full-buy while
the current J diagnostic cohort has no matching all-ten gear round. The frozen
current policy is therefore the control for paired interventions; professional
data are shown only where capability and cohort conditions genuinely overlap.

## Frozen inputs and sample units

The active pool is `data/match-pools/active-v1.json`; Map1–Map7 geometry and its
spatial atlas remain frozen. Freeze the exact executable jars, all loaded JSON
content, source commit, Java version, roster, buy policy, tactic templates and
metric definitions before observing a treatment result. The first three BO3s
are a **pipeline pilot only**, using seeds `4204000000`–`4204000002`. Their
outcomes cannot select parameters or count toward confirmation.

The default full campaign budget is 500 independent BO1 matches per map and
policy arm, 200 BO3 series for lifecycle/economy coverage, and 1,000 paired
matches for each pressure comparison, as proposed in `J-prework.md` §13. A
precision review may revise these numbers *before* treatment outcomes are
inspected. Training, validation and confirmation use disjoint 64-bit seed
ranges; one series/match, not one round or player, is the independent unit.
Paired arms reuse seed and content but may consume RNG differently after a
changed decision. Resample whole matches or series for intervals. Aborts and
missing observations are separately counted and never converted to losses or
zeros.

## Measurements and comparison rules

The first frozen control pass emits two linked evidence layers:

1. Event/loadout/economy reduction: map and side outcomes, live duration, OT,
   plant/defuse, buys and spend, survivor equipment, loss recovery, armor-
   conditioned damage, useful utility exposure and pressure contexts.
2. Read-only spatial/decision diagnostics: route detour against shortest legal
   route, exposed stopping time, bomb coverage, deadline failure, stuck time,
   position/angle switching, first contact, opening-victim visibility, trades
   and post-plant CT approach. Diagnostics must not consume RNG, rescore or
   create a second pathfinding budget.

All rates have explicit eligible denominators and null states. A throw count is
not a useful effect, a same-zone throw is not proven waste, a fire kill is not
a firearm trade, and a round with no plant has no defuse opportunity. Opening
time, traded-death rate, KAST and survival use the shared reducer definitions.
The Mirage reference is shown with its regulation/gear/side filters and `N/A`
for incompatible map or unsupported measures; it is not a calibration target
for geometry-dependent absolute rates.

Before running candidates, freeze a metric dictionary and a comparison card
for each hypothesis. Primary spatial outcomes are opening-victim visibility,
5-second traded-death rate and the rate of planted rounds with at least two
CTs alive and no timely approach. Report per-map/side estimates and match-level
95% intervals. A proposed improvement requires a resolved primary gain on its
declared target, no resolved worsening larger than 5 percentage points on any
other primary outcome, and no new safety/determinism failure. For seconds-valued
outcomes, the nonregression margin is 5 seconds. These are *candidate promotion*
rules, not a claim that the current baseline meets professional targets.
Unresolved differences stay unresolved; no favorable subset is promoted after
looking at results. A policy change invalidates affected confirmation evidence.

## Work sequence and review

First freeze the protocol and make the existing J acceptance runner accept and
hash the active pool; execute the three-series pilot and verify Java/Python
agreement. Next add event-derived diagnostics, then spatial observer exports
only where current event data cannot answer a predeclared question. Follow with
capability-matched reference tables and a frozen baseline campaign. Investigate
the retained Consistency/Communication/Discipline adverse contexts, Composure
independently, the two-defuse diagnostic, trace-2 survival and post-plant CT
non-approach. Repeat attribute, role, IGL and utility sweeps with actual J
equipment and lifecycle. Only a root-caused candidate enters paired training,
validation and held-out confirmation; record every rejected candidate in
`BALANCE.md`.

Read at least 20 sampled round traces stratified by map, side, outcome and
failure mode; retain the selection rule and human observations. A numerical
win-rate gain alone cannot sign off Gate 4. Gate 4 ends only when the checklist
in `docs/j/THROUGH-J-COMPLETION.md` §4 has evidence or an explicit owner scope
decision for each remaining item. Gate 5's cross-OS/final performance and Gate
6's human map review remain separate.

## Constraints and risks

- Do not change frozen Map1–Map7 geometry without re-review and atlas regeneration.
- Do not edit `engine/combat`, `engine/perception` or `engine/ai` as part of the
  measurement pilot. Any later behavioral change there needs the repository's
  explicit go-ahead and a separate, replay-verified candidate.
- Keep one RNG per match, fixed tick/player order and byte-identical replay.
- Preserve the existing four-query `RouteBudget`; read-only diagnostics may not
  call `Pathfinder` from `TacticalAi` or alter decisions.
- A pilot that exposes a reducer/observer gap blocks interpretation of that
  metric; it does not authorize filling the gap with an estimate.
