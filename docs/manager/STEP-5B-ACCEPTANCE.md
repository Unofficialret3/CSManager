# Step 5B acceptance — economy (sponsors, AI insolvency)

Status: implemented on `manager/step5b`; **not merged**. Owner decisions: sponsor contracts, survival ≥ 90 % of 16 seeds over 3 seasons, AI insolvency by shedding/replacing roster and finally rebooting the club with a cash injection.

| Criterion | Result |
|---|---|
| 3 seasons, 16 seeds, survive | **16/16** (sponsors variant) |
| 6 seasons, 16 seeds | **12/16**, 55 reboots total; 4 collapse at season 4–6 start ("cannot field five entitled players") |
| Unsponsored card | no collapse in 2 seasons, but only through 17–23 reboots per career (economy still unbalanced) |
| Full suite | 239 tests green after updating the old "normal card collapses" test; javadoc clean |

## Deviations / proposals to confirm
- AI sheds players by **release** (no refund), not by selling to other AI clubs as the owner described.
- `rebootCapitalFactor` 2, staggered AI renewals, sponsor tiers (6500/5000/3500 € per week) are proposals.
- Open: long horizon. Options: count contracted sponsor income in the liquidity reserve (changes the Step-4 rule), higher sponsor tiers, or implement AI-to-AI selling.

Evidence: `docs/manager/evidence/step5-economy/`.
