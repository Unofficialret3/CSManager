# Candidate C2 — preserve an affordable CT rifle/armor package

**Status: rejected after complete predeclared Map5 training; no promotion or later-stage runs.** Gate 4's survivor-equipment
and post-loss reports show low CT armor support in adverse Map5 contexts. A concrete
frozen trace is Map5 seed 4204104000, round 1, player 6: cash $4,200; first self-paid
rifle purchase AUG $3,300; $900 remaining; post-buy armor zero. The active catalog
allows a $1,950 FAMAS plus the $1,000 complete armor/helmet package. This identifies
a budget choice, not a demonstrated explanation of the map's defuse or survival gap.
The [exact population diagnostic](../../../../docs/j/gate4-buy/PROTOCOL.md) checks
that mechanism conservatively across all 3,700 original control series. Its [complete report](../BUY-BUDGET-REPORT.md)
finds 31,390/49,137 Map5 CT cases (63.88% [62.88,64.88]); all 3,700 complete
series are retained before implementing this candidate. It does not infer FULL mode
from event data, nor count gifts/earlier payer spending as ordinary first purchases.

## Bounded mechanism

`BuyPlanner.selectMode` computes rifle-package feasibility from the cheapest legal
rifle plus planned armor cost. `buildEquipPass` instead spends the full remaining
budget on the most expensive affordable weapon in the first available tier before
calling `buyArmor`. Its armor request does not fall back from the complete helmet
package to standalone Kevlar. Neither policy is certified professional behavior.

C2 changes only the ordinary CT rifle choice in FULL/FORCE construction:

- Keep the original recommendation when CT already has positive armor, when the
  selected weapon is not a rifle, or when the rifle leaves enough for planned armor.
- If CT armor is zero, the original rifle crowds out planned armor, and the cheapest
  legal rifle plus that armor package is affordable, reserve the planned armor cost
  before selecting the ordinary rifle. Use the existing deterministic catalog
  order/price/ID tie-break. If the reserve leaves no legal non-owned rifle, retain
  the existing primary and let the normal armor step proceed.
- Preserve mode selection, T choices, AWPer/gift priority, kits, utility order,
  armor arithmetic, rewards, timing, maps, templates, all AI weights and RNG behavior.
  Do not add a cheap-armor fallback as a second coupled intervention.

This changes rifle/upgrade choice together with protection; weapon price does not establish firepower ordering, so this is not an isolated armor effect. Higher armor
coverage alone cannot establish tactical improvement. Implement in an isolated
candidate workspace or retain a reviewed patch until the fresh baseline is frozen;
the accepted current policy stays unchanged unless all promotion gates pass.
No changes to protected `engine/combat`, `engine/perception` or `engine/ai` are needed.

## Tests before treatment

Prove the $4,200 CT package through real ledger purchases (zero armor before,
positive armor afterward, legal retained/acquired rifle). Prove unchanged T behavior,
positive-armor CT choices, insufficient-package budgets, already-affordable expensive
rifle plus armor, carry fallback and designated AWPer priority. Verify recommendation
legality, full live/replay equality, serial/across-match parallel equality and zero
aborts. Freeze exact BuyPlanner patch, source/classes/jars, Java and unchanged content
fingerprints before the first treatment unit. No production change is accepted merely
because these mechanism tests pass.

## Frozen comparison before treatment outcomes

Training starts 4205400000, validation 4206400000, confirmation 4207400000.
Map1–Map7 offsets are 0,1000,…,6000 for 500 BO1 matches each; active BO3 uses
100000 for 200 series. These fresh blocks do not overlap control, C1, pipeline or
reserved pressure/sweep seeds. Same complete-series seed pairs baseline/C2 within
phase; stages are disjoint. Original baseline must be frozen before applying C2; resolve Map5 targets first,
then run other declared arms if they pass. Machine manifests: [training](../../../../docs/j/gate4-c2/training.json),
[validation](../../../../docs/j/gate4-c2/validation.json), [confirmation](../../../../docs/j/gate4-c2/confirmation.json).

Primary target on **Map5**, separately:

1. CT physical terminal survival fraction: surviving CT players / five CT player
   opportunities per completed round, with all round-ending kinds retained.
2. Defuses / planted rounds. Report plants and eligibility alongside the rate so
   changed opportunities cannot masquerade as a retake gain.

Require both paired gains to resolve above zero in training, validation and held-out
confirmation. If either training target is unresolved or adverse, reject and retain
C2 without running later stages. A better armor tally or a favorable pooled map rate
cannot substitute. Secondary report: positive post-buy CT armor, purchased/carried
rifle IDs/categories, armor-conditioned damage, CT wins, recovery, pre-plant attrition,
no-six retakes and exact rejected/unchanged buy decisions. Preserve every map/side and
regulation/OT cell, including null or sparse cells.

Nonregression on every other active map: no resolved worsening greater than five
percentage points in CT survival, CT win rate, defuse-given-plant, five-second firearm
trades, opening-victim visibility or eligible no-six explosion rates; no resolved
worsening above five seconds in contact timing or round duration. Report active BO3
map cells at the complete-series unit and retain unplayed maps as missing. Useful
utility/coverage remains unaccepted if the required observer is missing; C2 cannot
close the other Gate 4 items by itself.

Use 2000 paired complete-match/series bootstrap resamples with fixed reducer seed,
pointwise 95% intervals, never rounds/players as independent observations. Source,
content, replay, inventory or abort failure rejects the run. Later policy changes
invalidate affected confirmation. Record all results/rejections in BALANCE.md and
keep frozen Map1–Map7 plus exact CS2 evidence unchanged.

## Training decision (2026-10-02)

The [complete target report](../C2-TARGET-REPORT.md) rejects C2: survival −0.6123 pp [−1.2241,+0.0198] and defuses/plant +0.2726 pp [−0.6945,+1.2664] both remain unresolved. Post-buy positive armor rose from 8.76% to 65.29%, which does not substitute for either primary target. All 500 complete seed pairs independently verified with zero aborts. The original pre-outcome definition is frozen in commit `b921f89` and C2-MECHANISM; source/target checks were unchanged during analysis. The patch remains isolated at `11c8e6c`. No other-map, validation or confirmation stages were launched.
