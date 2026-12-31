# CSManager

An esports management game inspired by Counter-Strike, with a deterministic 5v5 match simulator.

Take charge of one of 50 clubs for a 26-week season. Scout players, negotiate contracts and choose how to play each series. Call the tactics yourself, watch the round unfold or skip straight to the report.

**Java 25 · JavaFX · SQLite · Gradle · JUnit 5 · Python**

[Quick start](#quick-start) · [Game guide](docs/GUIDE.md) · [How I worked with Codex and Claude](#development-and-ai-credits)

![Sable Knights dashboard showing the week five tournament bracket, board goals and a win over Orbit Collective](docs/screenshots/dashboard.png)

| Player development | Round debugger |
| --- | --- |
| [![Dragon’s skills, estimated potential and recent performances](docs/screenshots/player.png)](docs/screenshots/player.png) | [![Two attackers engaging one defender in the support swing scenario](docs/screenshots/support-swing.png)](docs/screenshots/support-swing.png) |
| Compare current skills with potential and [match results](docs/screenshots/series.png). | Step through a firefight as a teammate joins 300 ms after first contact. |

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

## Inside the simulation

The same match engine simulates every club’s games. [Independent matches run in parallel](manager/src/main/java/io/github/unofficialret3/cssim/manager/career/ParallelSeries.java), but the game applies results in a fixed order. If a lineup changes before a result is used, the engine discards it and plays the series again.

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
