# Roadmap 2 Manager — Abnahme Schritt 1–2 (Etappen D–F)

Stand: 2026-10-10. Branch `worktree-manager-step-1-2-d-f`. Ergänzt die [A–C-Abnahme](STEP-1-ABC-ACCEPTANCE.md); Umfang: S2.1–S2.6.
Technische Kriterien sind unten belegt. Spielgefühl, Balance der Geldwerte und Gate 6 sind **nicht** abgenommen.

## Ergebnis und Grenzen

Ein Monat ist über `ManagerApp` bedienbar: Office (Kasse, drei Planungstöpfe, fällige Zahlungen, Warnungen, Darlehen), Kader/Aufstellung, Trainingsplan, Saison-/Rankingansicht, Match in drei Modi, Turnierbericht, Saisonabschluss. Geld, Kredit, Game Over, Preisgeld und Berichte laufen über denselben `SeasonCoordinator` wie die 28 Serien.

Grenzen:
- Alle Geldwerte (Start 30.000 €, Lohn 1.000 €/Woche, Preisgelder, Bankangebot 10.000 €/+5 %/4 Wochen/Limit 20.000 €) sind **ungeprüfte Prototypvorschläge** aus dem Plan; keine Balanceabnahme, kein Eintrag in `DECISIONS.md`.
- Training ist Planung und Historie, ohne Wirkung auf Spieler (Schritt 3). Die Oberfläche sagt das ausdrücklich.
- Kein Savegame: der Weltzustand lebt nur im Prozess; Replays sind überprüfbare Artefakte mit ihrem damaligen Snapshot.
- Die Oberfläche ist ein Bedienprototyp (reine Textflächen/Standardcontrols), kein Designentscheid.
- Nur macOS/aarch64 geprüft. Cross-OS und Gate 6 bleiben offen. `engine/` ist gegenüber `73e5434` unverändert (`git diff 73e5434 --stat -- engine` leer).

## Anforderungen und Nachweise

| Aufgabe | Verhalten | Nachweis |
|---|---|---|
| S2.1 | Eine Cent-Kasse je Club; Töpfe summieren sich immer auf `max(Kasse,0)`; Umschichten bucht nichts; Lohn einmal je Woche/Spieler, auch bei leerem Gehaltstopf; Vorschau = Buchung | `ClubLedgerTest`, `FinanceServiceTest`, `TournamentSettlementTest.officePreviewMatches…` |
| S2.2 | Negative Kasse → `DEBT_DECISION` mit genau einem Angebot; Annahme = Zufluss + getrennte Rückzahlungspflicht (10.500 € in Woche+4); Doppelannahme abgewiesen; Ablehnung/kein Angebot → `GAME_OVER`; Rückzahlung einmal, ggf. neue Schuldenkette; AI nimmt Angebot automatisch, unfinanzierbare AI stoppt den Lauf | `LoanDecisionTest` (7), `PlayableSeasonIntegrationTest` |
| S2.3 | 1/1/2/4 Platzierungen aus dem K.-o.-Pfad; Preisgeld einmal je Turnier-ID, nur bei fertigem Turnier; Summe je Turnier exakt 16.000 € bzw. 32.000 €; Bericht ohne Kausalbehauptungen | `TournamentSettlementTest` (4) |
| S2.4 | `MatchPane(MatchSession)` zeigt nur die übergebene Serie; `MatchMode` CONTROL/WATCH/INSTANT; INSTANT läuft auf einem Hintergrundworker, die UI liest keine Engine-State während des Laufs; Abschluss-Callback höchstens einmal, nie für Replays | `ManagerControllerTest` (8), `matchDesktopSmokeCheck`, `managerDesktopSmokeCheck` |
| S2.5 | Office → Vorbereitung → Match → Ranking/Bericht → nächste Woche ohne Dateiänderung; ungültige Commands ändern nichts; Doppelstart erzeugt eine Session; Edit während laufender Serie abgewiesen; Bericht einmal quittierbar; Dev-Geld nur im Dev-Modus und markiert | `ManagerControllerTest`, `TrainingPlanTest` (4), Desktopcheck |
| S2.6 | Voller Monat durch den Coordinator mit Menschenclub; Buchhaltungsinvarianten; drei Startkarten; Replay aus eigenem Snapshot, fremder Snapshot abgewiesen; reale Messung | `PlayableSeasonIntegrationTest` (4), Messläufe unten |

## Tests

```sh
./gradlew test :manager:javadoc :viewer:javadoc
```
`BUILD SUCCESSFUL` (3 min 24 s). JUnit gesamt (Engine, Batch, Viewer, Tools, Manager): **1239 Tests, 0 Fehler, 0 übersprungen**; davon Manager 49.

Die Tests `ClubLedgerTest`/`FinanceServiceTest` wurden zuerst rot (Kompilierfehler, Klassen fehlten) und dann grün gesehen. `LoanDecisionTest`, `TournamentSettlementTest`, `TrainingPlanTest`, `ManagerControllerTest` und `PlayableSeasonIntegrationTest` entstanden nach der Implementierung und liefen beim ersten Versuch grün; sie waren nicht rot. Das ist eine ehrliche Abweichung vom strikten Test-zuerst-Ablauf.

Gezielte Invarianten im Monatstest (Karte „sicher“, Seed 42, Menschenclub): 28 Serien, 28 Rankingereignisse, 4 Titelträger, 160 Lohnbuchungen (−160.000,00 € gesamt über alle Clubs), Preisgeld gesamt 80.000,00 € (3×16.000 + 32.000), Gesamtkasse 160.000,00 € = Start + Preisgeld − Löhne, jede Kasse = Start + Summe ihrer Buchungen, Töpfe = Kasse, Umschichten ohne Buchung. Karte „Defizit“ (Start 1.000 €, Lohn 1.000 €): alle Clubs über Darlehen solvent, Summe offener Rückzahlungen im Abschlussbericht sichtbar. Karte „nicht finanzierbar“: Ablehnung → `GAME_OVER` mit sichtbarer Schuld; unfinanzierbare AI → `IllegalStateException`; Mensch ohne Angebot → Game Over auf `FinanceService`-Ebene (`LoanDecisionTest`). Eine Monatsleistung sagt nichts über langfristige Wirtschaftsstabilität.

## Desktopabnahme (echte Anzeige, macOS)

`./gradlew :viewer:managerDesktopSmokeCheck` bestanden. Skript bedient nur echte Controls: Budget umschichten (Kasse unverändert, Gehaltstopf-Warnung sichtbar), ungültige Umschichtung (sichtbare Ablehnung), Trainingsplan, Control (echte Veto-/Seiten-/Kauf-/Taktikdialoge), Watch, Instant, Hintergrundserien, Turnierberichte, Major-Setzung entspricht dem eingefrorenen Woche-3-Ranking, 28 Serien, Darlehen annehmen (Kasse 6.000 €, Darlehen sichtbar), Ablehnen → Game Over, Weiter gesperrt. Jede Menschenserie wurde genau einmal offiziell verbucht (zweites `complete()` ohne Wirkung).

Einschränkungen: Das Skript nutzt für den Monat verkürzte Engineserien; die Menschenclub-Ausscheiden (Viertelfinale in Woche 1–3) ist damit seed-bedingt beobachtet, nicht erzwungen (Headless-Test deckt es ab). Die Instant-UI-Reaktionszeit wurde nur kurz gemessen (Serie wuchs auf Sekunden, ≤ 1 ms Roundtrip-Proben): eine Aussage „UI bleibt responsiv“ gilt nur für diese kurzen Läufe; eine Volllängenserie (Diagnosepool) dauerte 3,5 s. Eine Langzeit-/Reaktionsmessung steht aus. `matchDesktopSmokeCheck` (Standalone) bestand nach dem `MatchPane`-Umbau; sein Pulsintervall (p95 383 ms) ist nur eine Diagnostik.

## Reale Messung: frische 28-BO3-Saison, aktiver Map1–Map7-Pool

Hardware/Software: Apple M4, 10 Prozessoren, 16 GiB, Java 25.0.1 (OpenJDK), macOS aarch64. Seed `42`, Regelkarte `data/manager/prototype-v1.json` (SHA-256 `251086977f09674de18ee4924cc6df399e2b9cd3b8baa3a9d00a662754b6aebe`), Content-Hashes wie in [verification.json](evidence/verification.json) (Maps Map1–Map7, Economy/Veto/Weapon/Role/AI-Revisionen unverändert). Zwei unabhängige Prozesse über `manager/build/install/manager/bin/manager`, Produktcode-Basis `bbc07f6` plus Timing-Erweiterung dieses Commits.

| Beobachtung | Lauf 1 | Lauf 2 |
|---|---:|---:|
| Kalter Contentload | 0,79 s | 0,75 s |
| Monatsimulation | 102,47 s | 105,28 s |
| davon Engine-Serien (Summe) | 101,39 s | — |
| davon Weltlogik (Snapshot, Coordinator, Finanzen, Ranking) | 1,07 s | — |
| Export | 0,02 s | 0,02 s |
| Prozesslaufzeit gesamt (`/usr/bin/time -l`) | 103,6 s | 106,1 s |
| Max. Resident Set (Prozess) | 505 MB | 583 MB |

Einzelserien (Lauf 1): min 2,05 s, Median 3,64 s, max 5,78 s. Summe der Heap-Pool-Spitzen (Java-Management) 313 MB. Artefaktumfang: 60 Dateien, 2,8 MB je Lauf. Eine Woche entspricht rund 25 s, der Monat rund 105 s. Weltlogik ist rund 1 % der Laufzeit; Optimierung wäre Engine-Arbeit. Uhrmessungen liegen ausschließlich in `SeasonRunner` (`manager`), nicht in `engine`.

`summary.json` beider Läufe ist **byte-identisch** (kanonisch, inkl. neuer Finanzsektion). Sportliche Ergebnisse sind gegenüber der A–C-Abnahme unverändert (Endranking club-02 1046, club-06 1027, club-01 1013; Titelträger club-06, club-02, club-02, club-01; Eventhash der ersten Serie identisch): die Finanzschicht beeinflusst keine Matches. Preisgeld gesamt 80.000,00 €, keine Darlehen.

Hinweis: `docs/manager/evidence/verify_abc.py` ist auf das A–C-Summary-Schema (Regelschema 1) geschrieben und wurde für die neue Regelversion nicht angepasst oder erneut ausgeführt.

## Festgehaltene Umsetzungsentscheidungen

- **Basis:** Das Worktree wurde von `73e5434` geschnitten, A–C existierte nur uncommitted im Hauptcheckout. Sie wurden unverändert als Baseline-Commit `dcd107a` übernommen.
- **Regelschema 1 → 2:** Die Finanzfelder ändern das Feldset der strengen Regeldatei; `PrototypeRulesJsonTest` erwartet nun Version 2 und lehnt 1 ab.
- **Schnittstellen:** Plan nennt `FinanceService.*(SeasonState,…)`; `finance` darf nicht von `season` abhängen, daher arbeitet `FinanceService` auf `FinanceState`, die `SeasonState`-Übergänge laufen über `SeasonCommand` (`Reallocate`, `AcceptLoan`, `DeclineLoan`, `DevGrant`, `SetTraining`, `SetLineup`).
- **Zahlungsreihenfolge/Töpfe:** wie im Plan vorgeschlagen (Gehaltstopf zuerst, Rest proportional, Restcent Transfers→Gehälter→Operations); Töpfe sind nicht verbindlich.
- **Wochenbeginn:** Wochen 2–4 öffnen beim `NextWeek`-Command; Woche 1 in `SeasonState.initial`. Fällige Rückzahlungen vor Löhnen.
- **Kein WEEK_OPEN/PREPARATION:** neue Phasen nur `DEBT_DECISION` und `GAME_OVER`; Vorbereitung sind Commands in `MATCH_PENDING`.
- **Training:** nur bis zum ersten Serienstart der Woche änderbar; Aufstellung/Caller nur in `MATCH_PENDING`/`TOURNAMENT_REPORT`.
- **Worker:** Nur INSTANT nutzt den Hintergrundworker; Control/Watch laufen wie bisher auf getakteten JavaFX-Pulsen (bounded). Abweichung vom Plan, der einen Worker je Serie nennt.
- **Hintergrundserien anderer Clubs** laufen im UI auf einem Thread über den Controller, ohne Anzeige.
- **Scratch/Evidenz:** Rohläufe unter `generated/manager-step-2/` sind lokal und nicht versioniert.

## Wiederholen

```sh
./gradlew test :manager:javadoc :viewer:javadoc
./gradlew :manager:installDist
/usr/bin/time -l manager/build/install/manager/bin/manager --seed 42 --out generated/manager-step-2/repeat-1
./gradlew :viewer:managerRun              # spielen
./gradlew :viewer:managerDesktopSmokeCheck # echte Anzeige nötig
./gradlew :viewer:matchDesktopSmokeCheck
```
