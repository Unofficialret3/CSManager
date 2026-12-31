# CSManager

[![Java 25](https://img.shields.io/badge/Java_25-E76F00?style=for-the-badge&logo=openjdk&logoColor=white)](build.gradle.kts)
[![JavaFX](https://img.shields.io/badge/JavaFX-2563A6?style=for-the-badge)](viewer/build.gradle.kts)
[![SQLite](https://img.shields.io/badge/SQLite-07405E?style=for-the-badge&logo=sqlite&logoColor=white)](persistence/build.gradle.kts)
[![Gradle](https://img.shields.io/badge/Gradle-02303A?style=for-the-badge&logo=gradle&logoColor=white)](settings.gradle.kts)
[![JUnit 5](https://img.shields.io/badge/JUnit_5-208542?style=for-the-badge&logo=junit5&logoColor=white)](build.gradle.kts)
[![Python](https://img.shields.io/badge/Python-3776AB?style=for-the-badge&logo=python&logoColor=white)](tools/refstats/README.md)
[![MIT License](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)](LICENSE)

**CSManager** is an esports management game inspired by Counter-Strike, with a deterministic 5v5 match simulator.

Take charge of one of 50 clubs for a 26-week season. Scout players, negotiate contracts and choose how to play each series. Call the tactics yourself, watch the round unfold or skip straight to the report.

[Key Features](#key-features) · [Quick start](#quick-start) · [Architecture](#architecture-overview) · [Game guide](docs/GUIDE.md) · [AI credits](#development-and-ai-credits)

## Screenshots

![Sable Knights dashboard showing the week five tournament bracket, board goals and a win over Orbit Collective](docs/screenshots/dashboard.png)

| Player development | Round debugger |
| --- | --- |
| [![Dragon’s skills, estimated potential and recent performances](docs/screenshots/player.png)](docs/screenshots/player.png) | [![Two attackers engaging one defender in the support swing scenario](docs/screenshots/support-swing.png)](docs/screenshots/support-swing.png) |
| Compare current skills with potential and [match results](docs/screenshots/series.png). | Step through a firefight as a teammate joins 300 ms after first contact. |

## Key Features

- **Club management.** Build a five-player lineup, name a caller and decide which contracts to renew. Balance wages and transfer fees against sponsorship income and board targets.
- **Scouting and training.** Send scouts to narrow the range of a prospect’s estimated skills. Divide five weekly training slots among team priorities and choose a focus for each player.
- **Tournament seasons.** Respond to tournament invitations and follow your club from the group stage into the knockout bracket. Track your ranking across five tiers.
- **Match-day decisions.** In **Control** mode, veto maps, pick a starting side, manage purchases and call tactics. Choose **Watch** or **Instant** to let the team make those decisions.
- **Tactical AI.** Players build a picture of the opposing team from sight, sound and teammate reports. Pause a round to see how an outdated call can leave a player guarding an empty site.
- **Replays and careers.** Save a series at a decision point and resume it to try another call. SQLite autosaves your career and keeps previous match reports available.

## Quick start

Install **JDK 25** and open a terminal in the repository root. The game needs a graphical desktop. The included Gradle wrapper downloads the build tools and dependencies on first use.

| Platform | Start a career |
| --- | --- |
| macOS or Linux | `./gradlew :viewer:managerRun` |
| Windows PowerShell | `.\gradlew.bat :viewer:managerRun` |

Choose a world seed and a club, then use **Continue** on the dashboard to advance to the next decision. Careers autosave to `~/.cssim/careers.db`.

### Try the match engine

- **See what a player knows.** Run `./gradlew :viewer:run`, accept the suggested plans and select a player. Switch **Perspective** from **Ground Truth** to **Belief** to see where the player thinks an opponent is and how that differs from their actual position.
- **Replay your decisions.** Run `./gradlew :viewer:matchRun`, play a series and save a replay. Reload it to reconstruct the match from the seed, setup and recorded choices.
- **Run without a desktop.** Use `./gradlew :batch:run --args='--n 10 --seed 42 --out generated/rounds.csv'` to simulate ten independent rounds and export the results.

The [game and simulator guide](docs/GUIDE.md) covers controls, debugging, batch experiments and verification commands.

## Architecture Overview

The JavaFX game and the command-line simulator share the same 5v5 engine. A [match session](batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchSession.java) passes the teams’ decisions to the engine as play unfolds. A [replay](engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/FullMatchReplay.java) reconstructs the series from the original setup, random seed and recorded decisions.

```mermaid
flowchart LR
    A["Match setup and seed"] --> C["Match session"]
    B["Player or AI decisions"] --> C
    C --> D["5v5 engine"]
    C --> F["Replay file"]
    D --> E["Round events"]
    E --> G["Series report"]
```

The [Gradle build](settings.gradle.kts) separates the game into six modules.

| Module | Responsibility |
| --- | --- |
| [`viewer`](viewer/) | JavaFX dashboard, match controls and round debugger |
| [`manager`](manager/) | Club finances, player development, tournaments and preparation of each fixture |
| [`batch`](batch/) | Shared match sessions, command-line simulations and statistics exports |
| [`engine`](engine/) | Movement, perception, combat and round rules, independent of the UI and database |
| [`persistence`](persistence/) | SQLite saves, career history and the command-line career runner |
| [`tools`](tools/) | Map editor, spatial analysis and Python scripts for comparing simulation output with match data |

### Reproducibility and performance

[Independent matches run in parallel](manager/src/main/java/io/github/unofficialret3/cssim/manager/career/ParallelSeries.java), but the game applies results in a fixed order. If a lineup changes before a result is used, the engine discards it and plays the series again.

In one [benchmark](docs/manager/STEP-6-ACCEPTANCE.md), a week of 92 series took 139 seconds on one thread and 58–72 seconds on eight. The [regression tests](manager/src/test/java/io/github/unofficialret3/cssim/manager/career/ParallelSeriesTest.java) compare the outcomes and event histories of 24 series on one and four threads.

Run `./gradlew test` for the Java tests. [GitHub Actions](.github/workflows/ci.yml) also runs Python checks and compares event and statistics hashes for three seeded series across Linux, macOS and Windows. A separate [save and resume test](persistence/src/test/java/io/github/unofficialret3/cssim/persistence/ResumeDeterminismTest.java) loads SQLite saves in fresh Java processes and compares the final career reports with an uninterrupted run.

Reproducible results can still be wrong. In one early experiment, the defending team won **10,000 out of 10,000 rounds** in one configuration. The attacking bomb carrier had been assigned to hold position every time. The [investigation](docs/balance/BALANCE.md) shows how changing the order of tactical assignments isolated the problem without adjusting combat stats.

## Status and limitations

Development is paused. The career mode is playable, and the [final human review of match behaviour](docs/j/THROUGH-J-COMPLETION.md) is still open. The simulation uses simplified rules and experimental balance settings. Its results are unsuitable for predicting real matches.

## Development and AI credits

I worked with **OpenAI Codex** and **Anthropic Claude** to design CSManager. They wrote most of the code. For the core engine and most major technical decisions, we explored several approaches together. I weighed the trade-offs, chose an approach and asked the tools to implement it.

For example, I chose to let [firefights unfold over time](engine/src/test/java/io/github/unofficialret3/cssim/engine/core/CombatTimelineTest.java). That makes timing more complex, but it gives a wounded player a chance to reach cover or a teammate time to join the fight. I delegated some other decisions, including [how to speed up matches between other clubs](docs/manager/STEP-6-ACCEPTANCE.md).

I keep the [plans](docs/README.md), [decision log](DECISIONS.md) and test reports together so I can come back to a feature, understand why it works the way it does and see what was checked.

## License and disclaimer

Original CSManager code and documentation are available under the [MIT License](LICENSE).

CSManager is an independent fan project. Valve and the teams, tournament organisers and data providers referenced here have no affiliation with CSManager and do not endorse it. Counter-Strike and other third-party names and marks belong to their respective owners. See [Third-party notices](THIRD_PARTY_NOTICES.md) for software credits, data sources and licensing boundaries.
