# Documentation index

Development is paused. Start with the [project overview and AI credits](../README.md) or the [game and simulator guide](GUIDE.md). The plans below record the project as it evolved. Earlier reports describe smaller prototypes.

## Development history and decisions

- [Manager roadmap](../roadmap2manager.md): K–Q planning, open design rules, engine adapter and eight-team/four-week prototype.
- [Detailed manager steps 1–2 plan](superpowers/plans/2026-10-10-manager-step-1-2.md): implemented world/calendar/ranking and playable month with finance; see the acceptance reports for actual evidence and limitations.
- [Manager A–C acceptance](manager/STEP-1-ABC-ACCEPTANCE.md): real 28-series months, deterministic exports, tests and implementation rulings.
- [Manager step 2 acceptance](manager/STEP-1-2-ACCEPTANCE.md): playable month, club finances, loans, local desktop checks and real engine measurements.
- [Manager steps 3–4 design draft](superpowers/specs/2026-10-11-manager-step-3-4-design.md): review proposals, development/contract rules and the separate map-knowledge engine approval boundary.
- [Manager step 3 SDD plan](superpowers/plans/2026-10-11-manager-step-3-development-training.md): targeted training, weekly development, reports and replay checks; Step 3A and the approved limited Step 3B scope are implemented and technically reviewed; human acceptance remains outstanding.
- [Manager Step 3 technical evidence](manager/STEP-3-ACCEPTANCE.md): retained training, season and desktop evidence; outstanding human acceptance.
- [Map-knowledge verification](manager/map-knowledge/VERIFICATION.md): approved inference and utility target-selection effects, replay compatibility and deferred timing/lineups.
- [Manager step 4 SDD plan](superpowers/plans/2026-10-11-manager-step-4-contracts-transfers.md): contracts, free agents, transfers, AI roster maintenance and subsequent seasons; technically implemented, see the acceptance report.
- [Manager Step 4 technical evidence](manager/STEP-4-ACCEPTANCE.md): funded-card three-season run, normal-card collapse, open items; human acceptance outstanding.
- [Manager Step 4 open items](manager/STEP-4-OPEN-ITEMS.md): owner decisions, unverified parts and known debt.
- [Manager Step 5A savegame database evidence](manager/STEP-5A-ACCEPTANCE.md): SQLite savegames, byte-identical resume, queries, limits.
- [Manager Step 5B economy evidence](manager/STEP-5B-ACCEPTANCE.md): sponsors, AI insolvency handling (release, sale, restart).
- [Manager Step 5C evidence](manager/STEP-5C-ACCEPTANCE.md): 50-club world, calendar, tournaments, invitations, wages, history database; open items.
- [Manager Step 6 evidence](manager/STEP-6-ACCEPTANCE.md): measured week of the large world, parallel background series with identical results, decisions on LOD and limits.
- [Manager Step 7/8 evidence](manager/STEP-7-8-ACCEPTANCE.md): scouting department, paid scouting orders with narrowing estimates, derived weekly inbox.
- [Manager Step 9 evidence](manager/STEP-9-ACCEPTANCE.md): opponent report, board goals with cash bonuses.
- [Manager Step 10 evidence](manager/STEP-10-ACCEPTANCE.md): headquarters training facility.
- [Code review 2026-10-31](manager/CODE-REVIEW-2026-10-31.md): bugs fixed, owner decisions, remaining proposals.
- [Manager UI overhaul](manager/UI-OVERHAUL.md): the playable shell, pages, how it was checked (screenshot tool, desktop smoke checks).
- [Step 5C world, calendar and tournament design](superpowers/specs/2026-10-18-manager-step-5-world-calendar-design.md) and [plan](superpowers/plans/2026-10-18-manager-step-5c-large-world.md).
- [Engine roadmap](../roadmap.md): architecture, determinism, module boundaries and original backlog.
- [Operational rules](../CLAUDE.md): repository working rules.
- [Decision log](../DECISIONS.md): adopted choices and their rationale.
- [Game and simulator guide](GUIDE.md) covers entry points and usage.

## Engine acceptance and measurements

- [Through-J completion checklist](j/THROUGH-J-COMPLETION.md): retained acceptance ledger. Gate 4 accepted with limitations, Gate 5 closed locally on macOS; Gate 6 human review outstanding.
- [Gate 5 final report](j/gate5/REPORT.md): technical acceptance, measured costs and deferred cross-OS checks.
- [Balance history](balance/BALANCE.md): calibration studies, findings and limitations.
- [J reviews and spatial evidence](j/): individual slice reviews and supporting reports.
- [Calibration evidence](../data/calibration/): reports stay beside their versioned inputs and artifacts.

## Archived implementation and design documents

These retain their original dated status and proposals. See the project overview for the current status.

- [Block I implementation plan](archive/Block-I.md)
- [IGL prework](archive/IGL-prework.md)
- [Block J implementation plan](archive/J-prework.md)
- [Geometry-facing design and extension guide](archive/FACING-prework.md)
- [Detailed plans](superpowers/plans/) and [design specifications](superpowers/specs/)

Module and data READMEs remain beside the code or data they explain: [batch](../batch/README.md), [tools](../tools/README.md), [reference tooling](../tools/refstats/README.md), and [data](../data/README.md).
