# Manager Step 10 acceptance — headquarters training facility (technical evidence)

Status on 2026-10-31: implemented, UI first, then the effect. Technical evidence only; the new "Headquarters" tab was not opened in a real window (no display here).

## What exists
* **Rules** (`management-v1.json`): four levels costing 300 k / 600 k / 1.2 M / 2 M €, each adding **+10 training quality** to the human club's coaching (`hqCostCents`, `hqQualityPerLevel`).
* **Effect:** the coach factor of development is `1 + quality/500`, so level 4 = +40 quality ≈ **+8 % development gain** on top of a hired coach (quality is capped at 100); a club without a coach receives a plain assignment. Applied by `ManagementService.applyHqToFrozenTraining` at the moment a training week freezes (`CareerCoordinator`), stored in the saved `trainingCoaches`, so saves, restores and the development digest stay consistent. **No effect on matches, the engine or the RNG** (owner's open question on match bonuses stays open).
* **State/commands:** `ManagementState.hqLevel` (saved only when > 0, older saves load unchanged), `CareerCommand.UpgradeHq` (revisioned, idempotent, journaled), paid from Operations with the liquidity-reserve check.
* **UI:** `HqView` and the "Headquarters" tab: level list with price and effect per level, current effect text, build button.

## Verification
`HeadquartersTest` — cost booked, idempotent id, view rows, codec round trip and old documents, the frozen week carries the bonus for the human club only and no assignment appears without HQ; `StateCodecsTest` (command round trip), `ManagementSaveTest` (hq level survives a save).

## Open
Real-window check; whether prices/effect size feel right (all in the card); equipment/match bonuses still need an owner decision and an engine input path.

## Result of the full run

`./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` on 2026-10-31: **BUILD SUCCESSFUL**, 0 failures.
