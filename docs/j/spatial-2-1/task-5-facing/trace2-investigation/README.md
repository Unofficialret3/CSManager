# Trace 2 follow-up: back-turn kills, direction split, 0.0° facing, Map1/Map6

Tools: `FacingKillBearingAcceptanceTest` (corrected, see below) and
`FacingBackTurnDiagnosticsTest` (new) in `batch/src/test/java/io/github/unofficialret3/cssim/batch/`.
Both only observe public diagnostics. Neither feeds anything back into a match.

## 0. Measurement defect in the original tool (fixed)

The tool stepped with `MatchSession.advance(1, true)`. When a tick ends the round, that same
call also starts the next round. So for every round-ending kill, the "kill-tick" snapshot was
really the next round's respawned players: alive again, at spawn, with the default 0° facing.
The tool now steps one engine tick at a time while a round runs (`step`). It asserts that every
victim snapshot is dead. The matches themselves are unchanged: kill counts match the old files
exactly, fixture by fixture. Corrected 56-BO1 rates: before Task 5 **12.4%** (the old file said
12.8%), HEAD `4030142` **13.0%** (the old file said 13.6%, which is also exactly what `4030142`
reproduces with the old tool). The earlier files in `../` are kept as history. They carry this
bias, and it differs by map and cause: the old tool counted spawn-zone kills as `stale`.

## Files

| File | Engine | Sample | Back-turn |
|---|---|---|---|
| `results-56-before-474c77a.txt` | 474c77a | 56 BO1s | 1099 / 8879 = 12.4% |
| `results-56-after-4030142.txt` | 4030142 | 56 BO1s | 1168 / 8971 = 13.0% |
| `results-map1-map6-16seeds-before-474c77a.txt` | 474c77a | Map1+Map6, fresh seed blocks k=8..23 | 535 / 4815 = 11.1% |
| `results-map1-map6-16seeds-after-4030142.txt` | 4030142 | same seeds | 716 / 5356 = 13.4% |
| `ablation-farthest-open-sample-map1-map6-16seeds.txt` | 4030142 + pre-Task-5 open samples restored (not committed) | same seeds | 668 / 5050 = 13.2% |
| `ablation-no-route-intent-map1-map6-16seeds.txt` | 4030142, route-preview intent off (not committed) | same seeds | 496 / 5104 = 9.7% |
| `ablation-no-route-intent-56.txt` | 4030142, route-preview intent off (not committed) | 56 BO1s | 945 / 8593 = 11.0% |
| `diagnostics-56-after-4030142.txt` | 4030142 | 56 BO1s | direction split, exact-axis facings |

Reproduce: `FACING_SEEDS_PER_MAP=8 ./gradlew :batch:test --tests '*FacingKillBearingAcceptanceTest'`
(add `FACING_FIRST_K=8 FACING_SEEDS_PER_MAP=16 FACING_MAPS=1,6` for the Map1/Map6 runs; same
env for `*FacingBackTurnDiagnosticsTest`). Before-files: `git archive 474c77a` into a scratch
directory, copy the corrected tool in, and run the same command. Ablations: the same approach on
`git archive 4030142`, with the one-line planner edit named in each file's provenance line.

## Findings

1. **Direction split (`none` cause, 383 back-turn kills at HEAD).** 212 victims were
   stationary (no route). Of the 171 on a route, the killer was up-route (within ±45° of the
   route's next visible corner, the bearing facing's route intent targets) in only **3**.
   65 were side-on and **103 came from behind the route**. Route-aware pre-aim therefore
   almost never "failed where it applies". The failures are outside its information.
2. **Exact 0.0°.** Task 1's example (`Map5-BO1`, tick 12670, victim 5) was re-run at `47c89c7`.
   The victim's facing was a *decided* facing, not a default. At tick 12238 it switched its
   anchor to cell (103,62), the cell directly east of its own (102,62), so the bearing is exactly
   0°. It then held that facing for about 430 ticks. The killer shot first at 12668 and killed
   at 12670, which is less than a 180° turn. At HEAD, the only alive players with no attention
   decision are one tick per player per round, at round start (12,770 player-ticks ≈ 56 BO1s ×
   rounds × 10). Among kills, 0.0° is not over-represented relative to the other axes once the
   defect in §0 is removed. Almost every exact-0° facing that does not match its anchor comes from
   tracking a combat target.
3. **Map1/Map6.** On 16 new seed blocks per map, the rise replicates: Map1 10.6%→13.4% and
   Map6 11.6%→13.3%. Restoring the dropped farthest-open-sample candidates does not undo it
   (13.2%). Turning off the route-preview intent does: 9.7% on Map1/Map6 and 11.0% across all
   7 maps, which is below pre-Task-5 (12.4%). Route-preview intent does raise the >135°
   "back-turn" proxy, with high confidence, replicated on independent seeds (clustered
   z ≈ 2.9 overall, ≈5.1 on Map1/Map6). **But it does not change how often victims are killed
   by someone outside their 90° view cone.** With the same ablation, the outside-cone share of
   kills (side + rear + back) is statistically unchanged: 56 BO1s 40.8% (route intent on) vs
   40.6% (off), z=0.13; Map1/Map6 37.5% vs 36.0%, z=1.31 — neither significant. The whole
   >135° rise is a shift out of the 45–90° bucket (Map1/Map6 side 16.0%→12.8%, back
   11.1%→13.4%), not an increase in unseen-killer deaths, which if anything falls slightly
   (outside-cone 38.8%→37.5%). So route-preview intent changes *which direction* a moving
   player is facing when an unseen killer gets them (up their own route, rather than roughly
   sideways) — it does not make unseen kills more frequent. It would be wrong to call this
   "net-negative for the failure mode": whether the facing-direction shift matters for survival
   is unknown without further data (it could only matter through reaction/turn time — a 90°
   turn is faster than a 180° one — which needs a turn-time-specific analysis or round/win
   outcomes, neither done here). These ablations were not committed. Whether and how to
   re-weight that term is a facing-design decision, pending that follow-up data.
