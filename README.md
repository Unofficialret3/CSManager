# CSManager

A playable esports management game and a deterministic 5v5 match simulator, inspired by Counter-Strike.

Take charge of one of 50 clubs, scout players, negotiate contracts and guide your team through a 26-week season. On match day, you can call the tactics, watch the round unfold or skip straight to the report.

**Java 25 · JavaFX · SQLite · Gradle · JUnit 5 · Python**

[Play the game](#quick-start) · [Explore the simulator](docs/GUIDE.md) · [Read the decision log](DECISIONS.md) · [View the CI workflow](.github/workflows/ci.yml)

## How I worked with AI

I started CSManager to build the esports management game I wanted to play. It also became a way to learn how to direct a large software project with AI coding tools.

**OpenAI Codex and Anthropic Claude wrote most of the code.** I set the direction, worked out the structure with them and decided which features and trade-offs mattered to me. Sometimes I gave the tools a specific design to implement. Other times I delegated the choice of approach as well.

I keep detailed documentation so I can pick up where I left off. When I come back to a feature, I can trace the original idea through the [plans and roadmaps](docs/README.md), look up the reasoning in the [decision log](DECISIONS.md) and check the results against the test reports.

### An example from the match engine

**Should matches between other clubs use a simpler simulation to save time?** I delegated that question. The [performance report](docs/manager/STEP-6-ACCEPTANCE.md) explains why the game kept the full engine for every match.

On the test machine, a tournament week with 92 series took 139 seconds sequentially and 58–72 seconds on eight threads. [ParallelSeries](manager/src/main/java/io/github/unofficialret3/cssim/manager/career/ParallelSeries.java) runs independent matches ahead of time, then applies results in a fixed order. If a lineup changes in the meantime, the game discards the outdated result and simulates the match again.

The [regression tests](manager/src/test/java/io/github/unofficialret3/cssim/manager/career/ParallelSeriesTest.java) compare 24 series on one and four threads and deliberately change a lineup after scheduling a match. That gives me a way to check whether a future change affects match outcomes.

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

## What the tests check

Run `./gradlew test` for the Java tests. [GitHub Actions](.github/workflows/ci.yml) also runs Python checks and compares event and statistics hashes for three seeded series across Linux, macOS and Windows. A separate [save and resume test](persistence/src/test/java/io/github/unofficialret3/cssim/persistence/ResumeDeterminismTest.java) loads SQLite saves in fresh Java processes and compares the final career reports with an uninterrupted run.

Reproducible results can still be wrong. In one early experiment, the defending team won **10,000 out of 10,000 rounds** in one configuration. The attacking bomb carrier had been assigned to hold position every time. The [investigation](docs/balance/BALANCE.md) shows how changing the order of tactical assignments isolated the problem without adjusting combat stats.

## Status and limitations

Development is paused. The career mode is playable, and the [final human review of match behaviour](docs/j/THROUGH-J-COMPLETION.md) is still open. The simulation uses simplified rules and experimental balance settings. Its results are unsuitable for predicting real matches.

## License and disclaimer

Original CSManager code and documentation are available under the [MIT License](LICENSE).

CSManager is an independent fan project. Valve and the teams, tournament organisers and data providers referenced here have no affiliation with CSManager and do not endorse it. Counter-Strike and other third-party names and marks belong to their respective owners. See [Third-party notices](THIRD_PARTY_NOTICES.md) for software credits, data sources and licensing boundaries.
