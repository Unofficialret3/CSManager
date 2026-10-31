# Gate 3 grenade and spatial effect evidence (2026-09-29)

Scope: this is a controlled check of the current integrated simulator plus an exploratory
probe of extracted professional demo telemetry. It does **not** fit grenade constants to
external ground truth. The project owner accepted the tested assumptions for
[`THROUGH-J-COMPLETION.md` §3](THROUGH-J-COMPLETION.md) on 2026-09-29, superseding
the controlled effect-fitting requirement of [`IGL-prework.md` §13.5](../archive/IGL-prework.md)
for Gate 3 only. CS2 effect fidelity remains unverified.

## Accepted simulator assumptions

These are implementation rules, not CS2 measurements. At 100 ms per tick, a flash
affects a living player only if the detonation falls within the 90-degree sight
cone and has clear map/smoke line of sight. Its full-blind and fade windows scale
linearly from 50 and 30 ticks at zero distance to zero at 1,600 game units.
Overlapping flashes keep the later endpoint of each window, rather than adding
durations. Smoke uses abstract flight time, then 15 bloom ticks with no blocking;
it blocks sight fully within 4.5 cells for the next 180 ticks. Multiple active
clouds block the union of their sightlines. No claim is made for partial opacity,
volumetric flow, angle-within-cone flash strength or CS2-equivalent durations.

## Reproduce

From the repository root:

```sh
./gradlew :engine:test --tests '*GrenadeEffectIntegrationTest' --tests '*FlashInRoundSimulatorTest' --tests '*SmokeInRoundSimulatorTest' --tests '*SpatialEvaluatorTest' --tests '*PhysicalEquipmentTest'
python3 -m tools.refstats.grenade_effect_probe
```

The Java command passed on 2026-09-29. The new
[`GrenadeEffectIntegrationTest`](../../engine/src/test/java/io/github/unofficialret3/cssim/engine/core/GrenadeEffectIntegrationTest.java)
uses fixed seeds, stationary players and real `RoundSimulator` ticks, events and sight
checks. It establishes these controlled simulator facts:

| Manipulation | Result |
|---|---|
| Same flash cell and distance; victim faces toward/away, wall inserted, or active smoke inserted on the ray | Only the facing, unobstructed case emitted `PlayerBlinded` and caused full blindness. This checks physical blockers at detonation, separate from policy knowledge of enemy smoke. |
| Flash victim at 64, 608 and 1664 game units with clear facing/LOS | The first two emitted respectively 48/29 and 31/19 full-blind/fade ticks; the last emitted no blindness. These are numerical expectations for the *declared linear simulator approximation*, not measured CS durations. |
| Point-blank flash followed by a weaker flash before recovery | Two exposures were recorded. The weaker one did not shorten the original 50-tick full-blind window or its 30-tick fade. Overlap is a max-of-endpoints state rule, not additive exposure. |
| Two clouds on the same sightline, with staggered activation/expiry | Sight stayed blocked after the first expired and returned when the second expired. |
| An off-sightline wall alters the atlas's sampled directional approaches while both players remain on the same clear firing lane | Actual damage event amounts and armor remaining were equal on the paired fixed-seed rounds; both rounds fired and depleted armor. This checks that the positional cover feature did not directly scale damage or armor in this case. |

The paired combat test fixes player positions. It does not claim the spatial policy can
never alter *indirect* combat outcomes: changing its chosen position or facing can change
who sees whom and when shots occur. The integrated combat path computes actual damage
through `CombatTiming.damage`/`resolveArmor`; the atlas score is not passed to those
calls. No `engine/combat`, `engine/perception` or `engine/ai` production source was changed.

## External observation and fidelity gap

The local `generated/reference/telemetry-v1` archive has 40 extracted demo directories,
5,830 `flashbang_detonate` rows, and per-tick player position, yaw and `flash_duration`.
The reproducible Python probe bins living players' pre-detonation 3D distance and 2D
relative view angle, then counts a `flash_duration` increase above 0.2 seconds over
the next four frames. These are observational associations, not identified exposures:
there is no direct `player_blind` event in these extracts, no map LOS reconstruction,
and concurrent flashes cannot be assigned to victims from these columns. The frame
sampling and yaw timing around an event also need validation. The archive's extraction
provenance and demo hashes were not independently revalidated by this probe.

The probe output was 43,122 candidate player/detonation observations and 7,471
duration rises. Each cell below is `rises / candidates`; distances are game units and
angles are absolute degrees between pre-event yaw and the 2D bearing to the grenade.

| 3D distance | 0–<45° | 45–<90° | 90–<135° | 135–180° |
|---|---:|---:|---:|---:|
| <500 | 736 / 1,550 | 458 / 901 | 589 / 1,040 | 467 / 801 |
| 500–<1,000 | 1,649 / 5,442 | 577 / 2,465 | 549 / 1,857 | 273 / 1,030 |
| 1,000–<1,600 | 1,323 / 6,400 | 269 / 3,436 | 202 / 2,282 | 82 / 1,130 |
| ≥1,600 | 199 / 5,583 | 63 / 4,822 | 19 / 3,030 | 16 / 1,353 |

The strong close-range rises even in the 135–180° bin demonstrate why these cannot
be treated as the simulator's FOV curve: missing LOS, overlapping effects and event
timing can all contribute. Candidate observations from the same round/player are
dependent, so these counts are not independent trials or uncertainty intervals.

Any future controlled external flash fitting needs verified demo provenance, map geometry and
event-aligned victim state, a rule for overlapping flashes, and conditional duration
distributions by LOS, facing and distance. Smoke fitting additionally needs observed
occlusion/visibility through clouds with geometry, bloom and overlap timing. The present
tests prove implementation behavior against its declared placeholders; they do not
establish physical realism or justify changing reaction, turn, damage or armor constants.

## Follow-up primary-source audit (2026-09-29)

The locally retained raw recordings can be reparsed. With the pinned
`demoparser2==0.42.0`, a direct `parse_event("player_blind")` census across all
40 `.dem` files returned **zero victim events**. This confirms that the archived
absence is not merely a choice made by the CSV exporter. The `flash_duration`
property remains available, but without a victim event and authoritative map
geometry, it cannot establish which grenade caused an exposure or whether the
victim had clear line of sight. The distance/facing bins above are therefore
still exploratory and do not close flash fitting.

The new [smoke-lifetime probe](../../tools/refstats/smoke_duration_probe.py) checks
the archive SHA-256 for both event tables and pairs detonation to expiry by
`entityid` **and exact grenade position**. `entityid` alone is unsafe: it can recur
for a different smoke before an earlier detonation has a recorded expiry. Run:

```sh
python3 -m tools.refstats.smoke_duration_probe
python3 -m unittest tools.refstats.test_smoke_duration_probe -v
```

All 40 archives declare 64 ticks/s. Of 5,854 smoke detonations, 5,523 pair with an
expiry; 331 have no expiry in the archive and are excluded, with zero orphaned
expiries. **5,521 of the matched intervals are 1,412 ticks (22.0625 s)** and two
are 1,413 ticks (22.078125 s). This is strong primary evidence for the recorded
detonation-to-expiry interval. It does not identify the start/end of effective
occlusion, bloom shape, cloud radius or visibility through overlapping clouds.
The simulator's 18 s active interval plus 1.5 s bloom are defined on different
boundaries, so this result is not a justified direct constant replacement.

External CS2 effect fidelity remains unverified: flash exposure still needs
victim-aligned LOS/facing/distance/overlap evidence, and smoke needs observed
visibility across geometry and bloom/overlap, not only expiry events. No engine
effect constant was changed on the strength of this audit.

An independent [2026 smoke-volume reverse-engineering report](https://memorin.app/mechanics/smoke-voxels)
describes a networked 32³ voxel field and says its detonation-to-volume timing is
not captured. Its authors' [methods review](https://memorin.app/blog/how-we-measured-cs2-movement-physics.html)
explicitly leaves flash blind duration at a rough range. Those sources strengthen
the reason to keep the simulator's fixed-radius smoke and linear flash response
labelled approximations; neither supplies the conditional victim observations
needed to fit this gate.

## Public recording search (2026-09-29)

The [OpenCS2 demo index](https://huggingface.co/datasets/blanchon/opencs2_dataset_demo)
publishes 1,988 professional match/map demo records with original HLTV demo links.
Its [POV archive](https://huggingface.co/datasets/blanchon/opencs2_dataset)
offers round-level player-view MP4 and tick-aligned state sidecars, with a
documented route to a selected clip. These are useful public recordings for
observational checks, but the matches do not hold grenade position, victim
facing/distance, geometry and overlap fixed across repeated trials. The existing
40 raw demos already provide match telemetry of this kind. Downloading another
match or POV clip would not turn it into a controlled effect fit.

The [Memorin smoke-volume study](https://memorin.app/mechanics/smoke-voxels)
reports measured voxel behavior but explicitly leaves detonation-to-volume timing
uncaptured; it does not publish synchronized victim-view trials for cloud
visibility. The public material reviewed here does not supply a paired controlled
`.dem` and victim-view recording covering the Gate 3 flash LOS/facing/distance/
overlap and smoke bloom/occlusion matrix. This is a bounded source audit, not a
claim that no such recording exists anywhere. The minimum input and trial order
remain in [the optional capture protocol](gate-3-external-input.md). The owner
accepted the tested simulator assumptions as the Gate 3 manager-game scope;
the absence of a suitable recording no longer blocks that gate.
