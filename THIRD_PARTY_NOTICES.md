# Third-party notices

The [MIT License](LICENSE) covers original CSManager code and documentation. It does not grant rights to third-party software, source material, trademarks or branding. Existing notices and the terms of each upstream project still apply.

## Counter-Strike and reference data

CSManager is an unofficial, independent project inspired by Counter-Strike. Counter-Strike is a trademark of Valve Corporation.

- **Weapon statistics.** The [weapon catalogue](data/weapons.json) uses a snapshot of community figures attributed to [Tradeit](https://tradeit.gg/blog/cs2-weapon-stats/). The [source notes](data/weapon-sources.md) record the snapshot, selected checks against Valve updates, modelling choices and known limitations.
- **Match statistics.** The [reference reports](data/reference/README.md) include measurements derived from match recordings. The [Mirage report](data/reference/cologne-mirage-v2/REPORT.md) links to the corresponding HLTV match pages and explains the sample and extraction process. The raw demo files are not included. Anyone reproducing the analysis needs their own authorised access to the recordings.
- **Simulation results.** Generated match reports, player ratings and balance experiments describe the behaviour of this simulator. They do not represent official rankings or predictions.

## Software

The repository includes the [Gradle wrapper](https://github.com/gradle/gradle) in `gradlew`, `gradlew.bat` and `gradle/wrapper/`. The wrapper is distributed under the [Apache License 2.0](LICENSES/Apache-2.0.txt). The launcher scripts retain their original notices.

The build and analysis tools fetch additional dependencies separately. The following links identify the main components and their upstream projects.

| Component | Purpose | Where it is declared |
| --- | --- | --- |
| [OpenJFX](https://openjfx.io/) and the [JavaFX Gradle plugin](https://github.com/openjfx/javafx-gradle-plugin) | Desktop game and map editor | [Viewer](viewer/build.gradle.kts) and [tools](tools/build.gradle.kts) |
| [Xerial SQLite JDBC](https://github.com/xerial/sqlite-jdbc) | Career database | [Persistence](persistence/build.gradle.kts) |
| [JUnit](https://junit.org/) | Java test suite | [Root build](build.gradle.kts) |
| [demoparser2](https://pypi.org/project/demoparser2/), [pandas](https://pandas.pydata.org/) and [jsonschema](https://pypi.org/project/jsonschema/) | Optional reference data extraction | [Python requirements](tools/refstats/requirements.txt) |

For a packaged release, check the licenses and notices of the exact components included in that distribution.
