# Gate 4 rifle/armor budget diagnostic

The frozen untreated control determines how often weapon priority crowds out an
otherwise affordable full rifle-plus-armor package. This hypothesis was selected
after seeing survivor-equipment and post-loss outcomes; it is exploratory and
cannot count as treatment/held-out evidence. No policy is changed.

At the first PURCHASE ledger entry for a player in a round, retain only a
self-paid rifle whose ID still matches the exact post-buy primary. Prior spending by that payer, first purchases that gift a weapon, other first
weapon categories, and purchases whose final primary ID differs are excluded.
Replacing carried gear or receiving a gift before the first self-paid purchase
is retained: neither changes the recorded cash inequality. This does not identify
the best available carry-aware package. Recover actual cash
before purchase from `balance - appliedDelta`, verify the delta equals the catalog
rifle price, and resolve side from persistent identity and lifecycle context.
A budget-crowding case must satisfy all three:

1. Cash before this rifle could pay the cheapest legal rifle plus the active rules'
   complete armor/helmet package price.
2. Cash immediately after the selected rifle is below that armor-package price.
3. The independently verified physical post-buy snapshot has zero armor.

Report cases/all eligible first self-paid rifles and total unarmored cases by map
and actual side, with 2000 whole-match/series bootstrap intervals. BO3 map cells
retain empty series. Never infer FULL/FORCE mode: it is not in the event export.
This conservative definition excludes many low-cash failures and does not prove
that cheaper weapons plus armor would improve combat, defuses or wins. Report
those unresolved tradeoffs before proposing a package-priority candidate.

Current catalog/rules/content must match every original arm manifest, not merely
remain stable during this reduction. Every unit passes the independent event/statistic/loadout reducer and must match
its original control seed/event signature. Map labels use the exact-hash replay's
pool order. Freeze exact diagnostic source, content, catalog, rules and input file
hashes; retain signatures and the first five qualifying cases per arm in seed,
round, player order. All 3700 series are required for the population report.
