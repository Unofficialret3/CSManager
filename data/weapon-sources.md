# C2 source snapshot and follow-up measurements

Imported 2026-09-07 as `cs2-community-2026-07-20-v1`. The 28 firearm rows come
from the user's supplied tables, attributed to
[Tradeit's CS2 weapon reference](https://tradeit.gg/blog/cs2-weapon-stats/).
The page reports a July 20, 2026 check; the user reports a March 18, 2026 baseline.
These are provenance claims, not a Valve build ID or proof of current accuracy.
No local vdata extraction or in-game measurements were performed.

The JSON deliberately preserves the supplied numbers, including rounded RPM.
Changing a number later requires a new content revision and a reason here. Source
metadata is annotation; the loader retains the revision and weapon definitions.
A future replay must identify the weapon snapshot as part of setup/content (C3/J).
Never silently replace old replay inputs with whichever weapon table is newest.

## What was checked

On 2026-09-07 the linked community page was accessible and identified the claimed
July check date. Limited primary-source checks:

- [Valve, January 28, 2025](https://store.steampowered.com/news/posts/?appids=730&enddate=1743462391&feed=steam_announce/1000): M4A4 $2,900 and FAMAS $1,950 match those price changes.
- [Valve, January 2026](https://store.steampowered.com/news/posts/?appids=730&enddate=1769122493&feed=steam_community_announcements): MP7/MP5-SD damage and price were adjusted. This confirms patch sensitivity, not every exact value in this snapshot.
- [Valve, May 23, 2024](https://store.steampowered.com/news/posts/?appids=730&enddate=1717019112&feed=steam_community_announcements): incendiary price became $500 and duration/spread were reduced. These notes do not establish a current seven-second duration; later changes would need their own evidence.

This is not an exhaustive update-history audit. All firearm rows remain a
community baseline, not independently verified current game constants.

## Conventions and important limitations

- Base damage is per bullet, before hitgroup, armor, and distance.
- `armorPenetration` is a fraction: AK 77.5% becomes `0.775`, SG 553 100% becomes
  `1.0`. It describes retained health damage against sufficient armor. It is not
  the raw vdata armor ratio, wall penetration, or an armor-depletion algorithm.
- `rangeModifier` is retained damage per 500 game units: AK's 2% loss becomes
  `0.98`. Intended distance scaling is `pow(rangeModifier, distanceUnits / 500.0)`;
  e.g. AK damage at 1,000 units before armor/hitgroup is `36 * 0.98 * 0.98`.
  C2 stores the inputs; C3 owns actual damage evaluation, hitgroups and rounding.
- Headshots are weapon-specific: M4A1-S **3.475**, Desert Eagle **3.9**. Both differ
  from 4.0; M4A1-S is not the only exception in the supplied set.
- RPM is the supplied rounded nominal default-mode rate. Glock's reported 1,200
  burst RPM and FAMAS's 800 burst RPM are intra-burst rates, not sustained fire
  rates. No alternate-mode behavior is modeled. R8's 120 RPM is the reported
  charged mode; first-shot charge delay still needs a separate C3 model/input.
  Do not round firing intervals to the 100 ms simulation tick: C3's timing is analytic.
- USP-S/M4A1-S use their default silenced state. No mode-switch effects are modeled.
- `purchaseSides` limits buying, not weapon use after a pickup. Loadout slots,
  inventory, armor/helmets, ammunition, reloads and economy are not implemented here.
- Shotguns, LMGs, Zeus and knife attacks are deliberately outside this initial set.

Before C3/G calibration: measure or extract AK, M4A4, M4A1-S, AWP and Deagle damage
against armored/unarmored targets at known distances, confirm precise fire intervals,
and record the actual game build and experiment setup. This task cannot be replaced
by claiming that an import test verifies the real game.

## Grenade notes retained for H/J — not active simulation parameters

These are the user's supplied community estimates. Prices/limits are recorded for
later economy work; the full set has not been independently verified. Carry limits
are per type, not the total inventory cap. No inventory rule is inferred here.

| Type | Purchase side | Price | Per-type carry limit | Reported effect (unverified) |
|---|---|---:|---:|---|
| HE | T/CT | 300 | 1 | Approximately 98 unarmored / 57 armored damage at the center; falls with distance |
| Flashbang | T/CT | 200 | 2 | Full blindness up to approximately 5 seconds; depends on geometry and facing |
| Smoke | T/CT | 300 | 1 | Approximately 18 seconds; bullets/HE can temporarily open the smoke |
| Decoy | T/CT | 50 | 1 | Approximately 15 seconds of weapon-like sound, then a small explosion |
| Molotov | T | 400 | 1 | Approximately 7 seconds of area fire; damage grows with exposure |
| Incendiary | CT | 500 | 1 | Reported approximately 7 seconds and smaller spread; current duration requires verification |

Follow-up work belongs with its mechanism:

- **H1 implemented (2026-09-15):** `engine.utility.SmokeCloud` is a dynamic
  `SightBlocker` (roadmap 1.5/B5), wired into `RoundSimulator` via a new
  `throwSmoke(thrower, target)`. Duration is this table's ~18s figure (180 ticks) —
  still unverified, as noted above. Radius (4.5 cells, ≈144 units — real CS's
  reported smoke radius), flight speed (2.0 cells/tick, ≈640 units/s straight-line)
  and bloom time (15 ticks, ≈1.5s) have **no source at all**, unlike duration; they
  are placeholders in the same spirit as `DuelModel`'s curve constants, pending a
  later calibration pass (G3-style), and live as constants on `SmokeCloud` itself,
  not in `weapons.json` (no grenade data model exists there yet — that's J1).
  Flight is a pure time delay, not a simulated trajectory: no arc, no collision, no
  miss chance; a thrown smoke always lands exactly on its target cell. Bullet/HE
  openings are not modeled — deliberately deferred, see the still-open item below.
- **Open, deferred out of H1:** `engine.combat.Trade` gives a trader
  `expectation = 1.0` ("perfect info" via the death notification) with no reduction
  when a smoke sits between the trader and the killer's last known position — the
  gap `DECISIONS.md` flagged back in C4/C5 for "once smokes land as dynamic
  occluders." H1 intentionally did not fix this (user call, 2026-09-15) so its diff
  stays scoped to the occluder mechanism; tracked as the next H-item in
  `roadmap.md`.
- **H2 implemented (2026-09-15):** flash blindness is state on `engine.core.Player`
  (`applyFlash`/`isFullyBlind`/`flashPenalty`), two phases — full blindness (gates
  `RoundSimulator.sees()`, so a fully-blind player perceives nobody, mirroring how
  smoke's LOS-block already cancels an in-progress contact automatically) then a
  fading window where sight is back but `engine.combat.DuelModel.tReact` reads a
  continuous `flashPenalty` via a new field on `Combatant` (the one `engine.combat`
  change made, with explicit user go-ahead: one field + one multiplicative term in
  `tReact`, nothing else in that package touched). `engine.utility.FlashBang`
  computes both window lengths from one distance-driven intensity (1.0 at
  point-blank, 0.0 at/beyond a placeholder max range) — a barely-caught victim gets a
  short version of both phases, not a hard cutoff. Targeting reuses the exact
  `SightCone`+blocker combination `sees()` already uses (FOV + LOS to the detonation
  point), so a smoke sitting between a victim and the flash already protects them,
  no special-casing. `RoundSimulator.throwFlash(thrower, target)` mirrors
  `throwSmoke`'s shape; detonation is a one-shot event via a `PendingFlash` countdown
  ticked in `advanceUtility`, not a persistent occluder. No side/team exemption —
  including the thrower. View-angle-within-cone falloff and exposure-time tracking
  are explicitly deferred (user decision), same as bullet/HE-opens-smoke was for H1.
  Full-blind max duration (~5s) is the one sourced figure below; fade duration and
  effective range have no source and are placeholders on `FlashBang`, same treatment
  as `SmokeCloud`'s and `DuelModel`'s constants. Detonation additionally emits
  `PlayerBlinded` for every victim actually affected (skips a zero-exposure "eligible
  but negligible" case), so blinding is visible in the round log.
- **H3 implemented (2026-09-15):** `engine.utility.MolotovFire` mirrors `SmokeCloud`'s
  lifecycle (flying → igniting → active → extinguished) but implements a new
  `engine.map.PathHazard` instead of `SightBlocker` - fire doesn't occlude sight at
  this fidelity, it costs extra to path through and burns. `Pathfinder.findPath` gained
  a new overload taking `List<PathHazard>` (the plain 3-arg overload delegates to it
  with an empty list, so existing callers - including `engine.ai.TacticalAi`, which is
  otherwise untouched - keep compiling and behaving identically). Damage explicitly
  ramps rather than being flat DPS, per this file's own instruction above: a
  `fireExposureTicks` counter on `engine.core.Player` tracks continuous standing-in-fire
  time (reset the instant a player leaves), and `MolotovFire.damagePerTick` scales
  linearly from a placeholder minimum to a placeholder maximum over a placeholder ramp
  window, then plateaus. Damage is applied via the same generic `RoundState.applyDamage`
  path gunfire uses - fire isn't run through `engine.combat`'s probabilistic duel model
  at all. Only `ACTIVE_TICKS` (~7s, shared by Molotov/Incendiary per the table above,
  though Incendiary's figure is explicitly flagged there as needing separate
  verification) traces to a source; radius, ignition delay, the damage ramp's min/max/
  window, and the path-cost penalty have no source at all and are placeholders on
  `MolotovFire`, same treatment as `SmokeCloud`'s and `FlashBang`'s. AI-driven throwing
  and actually consulting the cost-aware path overload are both still H4 - H3 only
  makes both capabilities available and tested, exactly like H1/H2 left AI usage to H4.
  No side/team exemption, including the thrower. Emits `UtilityThrown` at throw and
  `UtilityActive` once ignited (`MolotovFire.justActivated()`), and `FireDamage`/
  `FireKill` per victim while it burns, so molotov is visible in the round log the
  same way smoke and flash are.
- **H4 implemented (2026-09-16):** this table's smoke (1) and flashbang (2) carry
  limits are now actually consumed, not just recorded - `engine.ai.TacticalAi` gives
  every player exactly that many of each per round (`SMOKES_PER_ROUND`/
  `FLASHES_PER_ROUND`), since Block J's economy doesn't exist yet to make it a real
  purchase. Molotov/incendiary get no AI-driven throw decision this pass (see
  roadmap.md/DECISIONS.md, 2026-09-16) - their own carry limits stay recorded-only
  until a real trigger motivates one.
- **H4:** before adding HE or decoy behavior, specify and validate HE blast falloff,
  armor handling, and occlusion; decoy sound/expiry needs the E sound channel.
- **J1:** validate prices, side restrictions, total grenade cap and per-type caps
  against the selected game build before implementing purchases.

Unknown curves are intentionally absent from machine-readable combat data. A null
or guessed damage parameter must not quietly become a working simulation constant.
