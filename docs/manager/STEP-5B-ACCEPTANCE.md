# Step 5B acceptance — economy (sponsors, AI insolvency)

Status: implemented on `manager/step5b`; **not merged**. Owner decisions: sponsor contracts, survival ≥ 90 % of 16 seeds over 3 seasons, AI insolvency by shedding/replacing roster and finally rebooting the club with a cash injection.

| Criterion | Result |
|---|---|
| 3 seasons, 16 seeds, survive | **16/16** (sponsors variant) |
| 6 seasons, 16 seeds | **16/16**, 63 reboots total (3–6 per career over 6 seasons) after the follow-up below (before: 12/16) |
| Unsponsored card | survives 2 seasons for seeds 3/5 but needs reboots (6 for seed 3); economy still relies on sponsors |
| Full suite | green (239 tests) after updating tests; javadoc clean |

## Follow-up (owner direction: AI-to-AI selling, free-agent surplus)
- Free-agent surplus: every window tops the market up to `freeAgentPool` (now 24) with seasoned free agents (`free-agent-s<season>-<n>`); free agents cost no transfer fee.
- AI-to-AI selling: in the transfer window an AI club in distress first tries to sell its most expensive player to another AI club (fee = 4 weekly wages, buyer pays the minimum wage, ordinary transfer rules); otherwise it releases him. How often a sale happens in the sweeps was not measured.
- Bug found by the 6-season sweep: a club re-signed the player it had just released, which undid the remedy. A just-released player is now last choice.
- Reboot capital is at least enough to cover the liquidity reserve of five upper-quartile free agents.

Note (2026-10-18): the large world of Step 5C replaces these numbers for the 50-club card; the 8-team card above is unchanged.

## Deviations / proposals to confirm
- `rebootCapitalFactor` 2, staggered AI renewals, sponsor tiers (6500/5000/3500 € per week) and the sale fee are proposals.
