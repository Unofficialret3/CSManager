# Manager Step 4 acceptance — technical evidence / human acceptance outstanding

Status on 2026-10-16: contracts, free agency, club transfers, coach contracts, prospects and
retirements, AI roster upkeep under the human rules and the Contracts/Transfers screens are
implemented and technically verified on a **clearly named funded test card**. This is not
a balance, Gate 6, cross-platform or human-feel acceptance. The normal money card does
**not** carry the renewal costs (see below).

## What was verified

* `./gradlew test :manager:javadoc :viewer:javadoc` — 1433 tests; one expectation
  (`PlayableSeasonIntegrationTest` wage count) had been edited wrongly, was corrected and
  that class re-run green. Javadoc builds without warnings.
* `:viewer:managerDesktopSmokeCheck` (real JavaFX windows, extended for the Contracts and
  Transfers tabs in the transfer window) and `:viewer:matchDesktopSmokeCheck` passed.
  Automated only; no human acceptance.
* `MultiSeasonIntegrationTest` (shortened real-engine series, funded card): 84 series,
  12 tournaments, development weeks 1–12, 84 globally unique fixture IDs, expiry, AI and
  scripted renewal, free-agent signing, coach contract and one club transfer, exact cent
  accounting (fees net to zero), an old season-1 series replaying to its original event hash
  after the transfer, and two independent JVMs writing byte-identical `career-summary.json`
  (also equal to the in-process run).

## Genuine full active-pool run (funded card)

`manager --seed 42 --seasons 3 --rules manager/src/test/resources/funded-test-card-v1.json`,
Java 25.0.1, macOS, `-Xmx768m`, nothing else running.

| Measure | Value |
|---|---|
| Series / seasons | 84 real BO3 / 3, no collapse |
| Simulation wall time | 326.75 s (process real 327.86 s) |
| Peak RSS / footprint | 536,068,096 / 725,878,176 bytes |
| Heap pool peaks (sum) | 636,513,760 bytes |
| `career-summary.json` | 82,370 bytes, SHA-256 `cd00a3c4904da8edf04458bd560896bf6e18af40e56f3c894f1888a1aa0e400f` |
| Rule hashes | prototype `0c7c136c…5780`, development `c6b5f720…1f`, transfers `f7022f38…c83f` |

The funded card is a fixture (1,000,000.00 € opening cash per club) for roster, contract and
accounting invariants. It proves nothing about economic stability.

## Normal money card

`manager --seed 42 --seasons 3` ends reproducibly in **season 1, week 4**:
`AI club club-03 cannot replace player-013 in week 4: no affordable free agent (cash 1200000,
reserve 1123852)`. Cause: minimum wages (≈1,350–1,550 €/week by the proposed formula) exceed
the 1,000 € weekly wage of the legacy contracts, so five renewals per club exceed the cash left
after one month. No money, players or results are invented; the career summary records the
collapse. Summary SHA-256 `a739f2e185884a07b4f91785ee87485004920c20d561a7b939fec45977e883a0`.

## Open

Human behavior acceptance, Gate 6, wage formula and price balance, coach balance, **the AI
selling price (a placeholder: fee ≥ 4 weekly wages and lineup cover)**, AI never buying from
clubs, long-run solvency, map-knowledge sign-off and cross-OS equivalence remain open. Scout,
analyst and HQ, sponsors, a 50-team world and savegames are not part of Step 4.
