# Roadmap 2 Manager — Abnahme Etappen A–C

Stand: 2026-10-10. Umsetzungsbranch: `manager/steps-1-abc`; geprüfter Produktcode: `c1c7cd6`.
Umfang: S1.1–S1.6 / Schritt 1 aus [Roadmap 2](../../roadmap2manager.md).
Die technischen Kriterien werden unten mit Tests und echten Läufen belegt. Eine Spielgefühlentscheidung bleibt beim Projektinhaber.

## Ergebnis und Grenzen

Das neue `manager`-Modul erzeugt acht Clubs mit 40 Spielern und führt vier Wochen mit je einem Acht-Team-K.-o.-Turnier aus. Die 28 offiziellen Serien laufen über bestehende `MatchSession` und Match Engine. Wochen 1–3 haben reproduzierbare Auslosungen; das Major übernimmt die Rangfolge nach exakt 21 Serien und friert seinen Baum ein. Nach jedem BO erfolgen Ergebnisübernahme, Baumfortschritt und Ranking gemeinsam und genau einmal.

Schritt 2 / Etappen D–F (Finanzen, UI, Training) ist offen. Persönlichkeitswerte sind neutral, Entwicklung ist noch inaktiv. Exporte sind überprüfbare Laufartefakte und kein vollständiges Savegame. Globale Tierlabel werden mit der Manageranzeige ergänzt; im Acht-Team-Prototyp wären alle Clubs formal S-Tier. Gate 6 sowie Cross-OS-Abnahme bleiben offen. `engine/` wurde gegenüber dem Ausgangscommit `73e5434` nicht verändert; eingefrorene Maps und Spatial-Artefakte bleiben erhalten.

## Anforderungen und Nachweise

| Aufgabe | Verhalten | Nachweis |
|---|---|---|
| S1.1 | Stabile Karriere-IDs, acht Clubs, fünf aktive Spieler je Club, gültiger eigener IGL, keine Mehrfachbesitzer; immutable Listen und strenge Regeldatei | `WorldStateTest`, `PrototypeRulesJsonTest` |
| S1.2 | Reproduzierbare Welt; feste Konsumreihenfolge; getrennte Seed-Domänen | `WorldGeneratorTest`, `SeedDerivationTest`; unabhängig berechneter Golden-Seed |
| S1.3 | Sieben Fixtures je Turnier, Gewinner erreichen richtige Slots, Major-Paarungen #1–#8 / #4–#5 / #2–#7 / #3–#6 | `TournamentPlannerTest`, `SeasonCoordinatorTest`, unabhängige Prüfung aller vier echten Bäume |
| S1.4 | Elo pro BO: Start 1000, K=24, Skala 400, eine ganzzahlige Nullsummenänderung, Club-ID-Tie-Break; Duplikate ohne Doppelwertung | `RankingTableTest`; unabhängige Neuberechnung aller 28 Rankingereignisse |
| S1.5 | Karrierezuordnung auf allen sieben Maps; menschlicher Club als Team A; fester Snapshot; offizielle Ergebnisse nur aus abgeschlossenen Live-Serien | `ManagerMatchAdapterTest`, `MatchCompletionTest`; zehn Spielerstatistiken je BO |
| S1.6 | Vier-Wochen-Coordinator, 28 echte Serien, Major nach 21, kanonischer Export, Pacing-/Replay-Parität, Abort ohne erfundenes Resultat | `SeasonCoordinatorTest`, `SeasonRunnerIntegrationTest`; aktive Map1–Map7-Läufe und Replayprüfung |

## Tests und Review

Finaler Produktcode wurde mit folgendem Befehl geprüft:

```sh
./gradlew test :manager:javadoc :manager:installDist
```

Ergebnis: `BUILD SUCCESSFUL`, 81 Sekunden, 7 Tasks ausgeführt / 19 unverändert und up-to-date.
JUnit-Bestand: Engine 1028, Batch 106, Viewer 23, Tools 25, Manager 17 — insgesamt 1199 Tests, keine Fehler oder übersprungenen Tests. Die 17 Manager-Tests liefen frisch; Ergebnisse unveränderter Module wurden wiederverwendet.

Der unabhängige Abschlussreview fand zwei korrigierte Punkte: Ein öffentlicher `CompletedSeries`-Konstruktor erlaubte erfundene offizielle Ergebnisse; nun erstellt nur der Adapter im Match-Package solche Objekte. Exportierte Scores hatten keine ausdrücklichen Karriereclubs für Engine-Team A/B; nun enthalten Summary und Ergebnisdateien `teamAClub` und `teamBClub`. Beide Regressionen wurden zunächst rot (zwei Fehler) und nach der Korrektur grün geprüft. Außerdem wurde zuvor die Snapshotidentität unabhängig geladener Policies von Objektidentität auf Contenthashes korrigiert.

## Echte Map1–Map7-Abnahme

Zwei unabhängige JVM-Läufe mit Seed `42`, Regelkarte `prototype-v1.json` und aktivem Map1–Map7-Pool sind erfolgreich abgeschlossen: lokal `generated/manager-abc-20261010/run-3` und `run-4`. Beide stammen aus Produktcode `c1c7cd6`, nach den Reviewkorrekturen. Historische Vorläufe `run-1`/`run-2` werden nicht als finale Evidenz vermischt.

Die unabhängige Pythonprüfung ist PASS: **59 kanonische Dateien byte-identisch** (Summary, Welt, Regeln, 28 Ergebnisse und 28 Replays). `timing.json` ist ausdrücklich ausgenommen. Sie berechnet außerdem alle Elo-Änderungen erneut, prüft Nullsumme 8000, alle Karrierebesitzer, explizite Scorezuordnung, vier Titelträger, Gewinnerfortschritt und den Major-Snapshot nach 21 BOs.

| Beobachtung | Lauf 3 | Lauf 4 |
|---|---:|---:|
| Kalter Contentload | 0,757 s | 0,746 s |
| Monatsimulation | 106,644 s | 105,588 s |
| Export | 0,019 s | 0,014 s |

Runtime: Java 25.0.1, Mac OS X, aarch64, 10 verfügbare Prozessoren. Diese Walltimes sind lokale Beobachtungen, keine Cross-OS- oder Skalierungsabnahme. Prozessspeicher wurde für diese A–C-Abnahme nicht belastbar gemessen; umfassendere Kostenmessungen bleiben S2.6.

Endranking: club-02 1046, club-06 1027, club-01 1013, club-08 1000, club-03/04/07 je 979, club-05 977. Titelträger: Woche 1 club-06, Wochen 2/3 club-02, Major club-01.

Das aufgezeichnete erste aktive BO3 wurde aus dem ursprünglichen Welt-/Fixture-Snapshot rekonstruiert und bei Replay-Budgets 17/1000 erneut abgespielt. Eventhash, Sieger, Serienstand und alle zehn Statlines stimmen überein. Eventhash: `4e527c060e57336f8e1dff961cbd10c8d0d41460eb5b723737033e44f3e91605`. Zusätzlich prüft der automatisierte Adaptertest eine Live-Serie bei Budgets 1/10000 und ihr Replay.

Das versionierte [Prüfprotokoll](evidence/verification.json) enthält Datei-SHA-256, Regelkarte, Map-/Policyidentitäten, Endranking und Messwerte. Die aktive Engine lief ohne Sicherheitsabbruch. Die korrigierten Exporte verändern gegenüber dem historischen Lauf nur die ausdrückliche Scorebesitzerzuordnung; Welt, Ergebnisse, Ranking und Bäume bleiben gleich.

## Festgehaltene Umsetzungsentscheidungen

- Aktueller Checkout auf neuem Branch statt Worktree, entsprechend der ausdrücklichen Nutzerwahl. Bereits vorhandene Dokumentationsänderungen bleiben separat erhalten.
- Manueller Aufgabenledger für S1.1–S1.6, weil die Planüberschriften nicht das `Task N`-Format des Skill-Helfers verwenden. A–C ist der beauftragte Umfang.
- BO3, Elo 1000/K24/400 und lexikalischer Tie-Break sind die verwendeten Prototypdefaults; dies ist keine Balanceabnahme. Geldregeln bleiben Vorschläge für D.
- Regeldatei enthält nur A–C-Felder. Centbeträge, Verträge, Kredite und Training werden erst im folgenden Umfang ergänzt.
- Generator v1 zieht nach Disposition explizite Caller-Profile (Tag-Shuffle, Risk, Adaptability, Patience), damit Karriereclubs keine Demo-Profile erben. Diese zusätzliche feste Reihenfolge ist versioniert.
- Turnier- und Rankingverträge wurden gemeinsam implementiert und committed, weil Fixtureidentität und Setzung beide benötigen.
- Matchlokale Teams heißen `manager_a`/`manager_b`; Spieler behalten lokale Template-Slots. Separate Karrierezuordnung erhält Rollen-, Spawn- und Objectivebesitzer ohne Engine-Content-Umschreibung.
- Coordinator- und Integrationsprüfungen verwenden echte verkürzte Engine-Serien statt eines synthetischen Produktionsgenerators. Kosten: rund 75–81 Sekunden für die Manager-Testprüfung.
- Verkürzte Tests nutzen Regulation/OT-Halbe 1, aber Produktionsschutzgrenzen 120 Runden/500000 Ticks. Ein früherer Testcap von 20 Runden brach berechtigte wiederholte Overtime ab; Abort-Ablehnung bleibt separat geprüft.
- Engine- und Replayinternals bleiben unverändert. Ein dort festgestellter Fehler wäre eigene autorisierte Arbeit. Technische Reproduzierbarkeit ersetzt weder Cross-OS-Prüfung noch offene Gate-6-Spielgefühlabnahme.

## Wiederholen

[Manager README](../../manager/README.md) beschreibt CLI und Artefakte. Ausgaben brauchen jeweils ein frisches Verzeichnis:

```sh
./gradlew :manager:installDist
manager/build/install/manager/bin/manager --seed 42 --out generated/manager-abc-repeat/run-1
manager/build/install/manager/bin/manager --seed 42 --out generated/manager-abc-repeat/run-2
python3 docs/manager/evidence/verify_abc.py generated/manager-abc-repeat/run-1 generated/manager-abc-repeat/run-2 generated/manager-abc-repeat/verification.json
java --class-path 'manager/build/install/manager/lib/*' docs/manager/evidence/ReplayCheck.java generated/manager-abc-repeat/run-1/series/season-1-week-1-qf-1/replay.json
```

Die unabhängige Pythonprüfung berechnet Ranking, Karrierebesitzer und Major-Baum erneut und vergleicht alle kanonischen Dateien byteweise. Timing ist getrennte Diagnostik. Rohläufe unter `generated/` sind lokale, nicht versionierte Artefakte; das kompakte [Prüfprotokoll](evidence/verification.json) hält ihre SHA-256-Identitäten fest.
