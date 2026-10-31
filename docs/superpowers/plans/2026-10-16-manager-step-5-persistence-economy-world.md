tha# Manager Schritt 5 — Savegame-Datenbank, tragfähige Wirtschaft, große Welt Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Der Karrierezustand wird in einer SQLite-Datenbank gespeichert und exakt wieder geladen (Speichern/Laden, abfragbare Transfer-/Vertrags-/Geldhistorie); danach trägt eine Einnahmeseite die normale Finanzkarte über mehrere Saisons, und erst dann wächst die Welt auf 50 Teams mit sechsmonatiger Saison, Tiers, Einladungen und freiwilliger Turnieranmeldung.

**Architecture:** Ein neues Gradle-Modul `persistence` (abhängig von `manager` und `batch`, plus JDBC) besitzt Schema, Migrationen und Store; `engine` und `manager` bleiben JDBC-frei. Ein reiner Java-`CareerCodec` im `manager` wandelt `CareerState` verlustfrei in versionierte Tabellenzeilen/JSON um (Heißzustand als Snapshot, wachsende Historie als append-only Tabellen). Die DB ist **nur** Ablage: Wahrheit zur Laufzeit bleibt der unveränderliche `CareerState`, jede akzeptierte Revision wird in einer Transaktion geschrieben. Wirtschaft und Welt bauen danach auf dem gespeicherten Modell auf.

**Tech Stack:** Java 25, Gradle, JUnit 5, JavaFX, vorhandener JSON-Parser/Writer (`engine.data`), neu: `org.xerial:sqlite-jdbc` (nur in `persistence`).

**Spec/Basis:** [roadmap2manager.md](../../../roadmap2manager.md) §3 Schritte 5/7, §4 (SQLite); [Step-4-Abnahme](../../manager/STEP-4-ACCEPTANCE.md) und [offene Punkte](../../manager/STEP-4-OPEN-ITEMS.md). Entscheidung des Projektinhabers (2026-10-16): **Savegame-DB jetzt**, danach **erst Wirtschaft, dann Weltgröße**. Zahlen und Formeln der Teile B/C sind Reviewvorschläge; es gibt noch kein separates Designspec — Task 13 erzeugt es und braucht Freigabe, bevor B/C-Code entsteht.

## Global Constraints

- Java 25; bestehendes Gradle/JUnit/JavaFX; **einzige neue Bibliothek: SQLite-JDBC, nur im Modul `persistence`** (Version in Task 1 exakt festschreiben und prüfen). Keine ORM-/Migrations-Frameworks.
- `engine` bleibt abhängigkeitsfrei; `manager` bekommt **kein** JDBC. Keine Änderung an `engine/combat`, `engine/perception`, `engine/ai` ohne Ownerfreigabe.
- Determinismus: Laden liefert einen Zustand, der byte-identisch zum gespeicherten re-kodiert; Fortsetzen nach Laden liefert byte-identische `career-summary.json` wie ein ununterbrochener Lauf. Die DB beeinflusst nie RNG-Reihenfolge; alle Leseabfragen mit explizitem `ORDER BY`; keine Hash-Iteration in Codec oder Entscheidungslogik; keine Wanduhr im kanonischen Zustand (Zeitstempel nur in Metadaten).
- Atomar: eine akzeptierte Revision = eine Transaktion; Abbruch/Fehler lässt den letzten gültigen Stand unverändert. Nie eine ältere Revision über eine neuere schreiben.
- Gespeichert wird nur an stabilen Grenzen (keine laufende Serie, `activeMatch` leer). Laufende Serien werden nicht gespeichert.
- Replays/Engine-Inhalte: Die DB speichert Match-Snapshots als `FullMatchManifest` + Hash und lädt Content über `MatchInputs`; ein anderer Content-Fingerprint blockiert das Laden mit klarer Meldung.
- Keine erfundenen Spieler, Kredite, Einnahmen oder Ergebnisse; offizielle Ergebnisse (`CompletedSeries`) werden nur über eine geprüfte Wiederherstellungsfunktion rekonstruiert, nie aus freien Werten gebaut.
- Vollständige öffentliche Javadoc; interne Sichtbarkeit begründen. Pro Task nur eigene Dateien stagen; fremde Doku-Änderungen im Hauptcheckout nicht anfassen.
- Zahlen der Teile B/C sind Reviewvorschläge; technische Tests sind keine Balance-/Gate-6-Abnahme.

## Review Focus

- Speichern, Prozess beenden, Laden, weiterspielen: Ergebnis muss mit ununterbrochenem Lauf byte-identisch sein (Tasks 8, 9).
- Abbruch mitten im Speichern (Exception, volle Platte, zweiter Prozess): alter Stand bleibt lesbar, keine halbe Revision (Task 6).
- Datei von neuerer Version, anderem Content-Fingerprint oder manipulierten Hashes: Laden schlägt laut fehl, ändert nichts (Tasks 6, 7).
- Doppeltes Speichern derselben Revision und Speichern einer älteren Revision (Autosave-Rennen): idempotent bzw. abgelehnt (Task 6).
- 50-Team-Welt: Marktrunde, Speichern und Laden bleiben in angenehmer Zeit (Messung statt Behauptung, Task 17).

## Dateistruktur und Reihenfolge

`manager/.../persistence/` (reine Codecs, kein JDBC): `CareerCodec`, `*Codec`. Neues Modul `persistence/`: `SqliteCareerStore`, `Schema`, `Migrations`, `CareerQueries`. `viewer` hängt zusätzlich von `persistence` ab. Teile: **A (Tasks 1–10) Savegame-DB**, **B (Tasks 11–14) Wirtschaft**, **C (Tasks 15–19) große Welt**. Reihenfolge 1 → 19, ein Implementierer zur Zeit; Task 13 und Task 15 sind Freigabe-Gates (Owner entscheidet Zahlen).

---

## Teil A — Savegame-Datenbank

### Task 1: Modul, Abhängigkeit, Schema v1, Transaktionshelfer

**Files:**
- Create: `persistence/build.gradle.kts`, `persistence/src/main/java/io/github/unofficialret3/cssim/persistence/Database.java`, `Schema.java`, `Migrations.java`
- Modify: `settings.gradle.kts` (include `persistence`), `viewer/build.gradle.kts` (Abhängigkeit), `DECISIONS.md`, `CLAUDE.md` (Stack-Zeile: SQLite nur in `persistence`)
- Test: `persistence/src/test/java/io/github/unofficialret3/cssim/persistence/DatabaseTest.java`

**Interfaces:** Produziert `Database.open(Path): Database` (WAL, `foreign_keys=ON`, `busy_timeout`), `<T> T Database.inTransaction(SqlWork<T>)` (Commit/Rollback, Ausnahme rollt zurück), `Migrations.migrate(Connection): int`. Schema v1 Tabellen: `career(id,seed,schema_version,content_fingerprint,rules_hash,created_utc)`, `snapshot(career_id,revision,kind,payload,sha256)`, plus die Historientabellen aus Task 6.

- [ ] **Step 1 — Red:** `DatabaseTest`: leere Datei wird auf Version 1 migriert; zweites Öffnen ist No-op; Datei mit `user_version` > unterstützter Version wird mit `IllegalStateException` abgelehnt und nicht verändert; eine Exception in `inTransaction` rollt Einfügungen zurück; Fremdschlüssel werden erzwungen.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :persistence:test --tests '*DatabaseTest'`. Erwartet: Modul/Klassen fehlen.
- [ ] **Step 3 — Implementieren:** Modul anlegen; `org.xerial:sqlite-jdbc` mit fester Version einbinden (Version auf Maven Central prüfen, Prüfsumme notieren); Migrationen als geordnete SQL-Strings mit `PRAGMA user_version`; Fehlertexte nennen Datei und Version. `DECISIONS.md`: SQLite nur im Modul `persistence`, Begründung, Bruch der bisherigen „keine neue Bibliothek“-Regel ausdrücklich vom Owner freigegeben.
- [ ] **Step 4 — Green:** `./gradlew :persistence:test :engine:test` (Engine-Abhängigkeitsprüfung unverändert), `./gradlew build -x test`.
- [ ] **Step 5 — Commit:** `git commit -m "feat(persistence): add sqlite module with versioned schema"`.

### Task 2: Codec-Grundlage und Weltdaten

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/persistence/JsonCodec.java` (Hilfen: Pflichtfelder, strikte Typen, exakte Doubles), `WorldCodec.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/persistence/WorldCodecTest.java`

**Interfaces:** Produziert `WorldCodec.encode(WorldState): Map<String,Object>`, `WorldCodec.decode(Map<?,?>): WorldState` (Spieler, Clubs mit `activeRoster`, `registeredRoster`, IGL; Personality, Disposition, IglProfile, Attributes).

- [ ] **Step 1 — Red:** Round-trip `decode(encode(w)).equals(w)` für `WorldGenerator.generate(seeds 7,42,99)` und eine Welt mit Bank/Stale-Slot; Doubles bleiben bitgleich (inkl. `-0.0`, sehr kleine Werte); fehlendes Pflichtfeld, falscher Typ, unbekannte Felder und doppelte IDs → `IllegalArgumentException`; Re-Encode ist byte-identisch.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*WorldCodecTest'`.
- [ ] **Step 3 — Implementieren:** Feldreihenfolge explizit (`LinkedHashMap`); keine Rundung; Listen in kanonischer Reihenfolge, die der Zustand bereits hat.
- [ ] **Step 4 — Green + Step 5 — Commit:** `feat(manager): add exact world codec`.

### Task 3: Codecs für Geld, Verträge, Markt, Ranking, Turniere, Entwicklung

**Files:**
- Create: `FinanceCodec`, `ContractCodec`, `TransferCodec`, `RankingCodec`, `TournamentCodec`, `DevelopmentCodec` (alle in `manager/.../manager/persistence/`)
- Test: je `*CodecTest` im selben Paket

**Interfaces:** Jeweils `encode(X): Map<String,Object>` / `decode(Map<?,?>): X` für `FinanceState` (Ledger, Einträge, Darlehen, Schuld, Game Over), `ContractState` (Spieler- und Coachverträge, Historie), `TransferState` (Regeln inkl. Hash, offene Angebote, Zustimmungen, Historie), `RankingTable` (Tabelle + Historie), `TournamentState` (Fixtures), `DevelopmentState` (Spielerreferenzen, Berichte, Regel-Hash), `Retirement`.

- [ ] **Step 1 — Red:** Round-trip-Gleichheit je Typ aus echten Zuständen (Fixtures aus `MultiSeasonIntegrationTest`/`MarketFixtures` nach Saison 1 und 2; offene Angebote und Zustimmungen; Darlehen offen/zurückgezahlt; Schuldentscheidung; Game Over). Regel-Hash eines manipulierten Regelblocks wird beim Decode abgelehnt. Invarianten der Records (z. B. `FinanceState`, `ContractState`) schlagen beim Decode inkonsistenter Daten an.
- [ ] **Step 2–5:** Red, Implementierung, Green (`./gradlew :manager:test --tests '*CodecTest'`), Commit `feat(manager): add state codecs`.

### Task 4: Serien, Snapshots und Journale (geprüfte Wiederherstellung)

**Files:**
- Create: `PreparedMatchCodec`, `CompletedSeriesCodec`, `SeasonCommandCodec`; Modify: `manager/.../match/CompletedSeries.java` (öffentliche, dokumentierte Wiederherstellungsfunktion `CompletedSeries.restore(...)`), `manager/.../match/PreparedMatch.java` falls Hilfsfunktion nötig
- Test: `PreparedMatchCodecTest`, `CompletedSeriesCodecTest`

**Interfaces:** `PreparedMatchCodec.encode(PreparedMatch)` speichert Fixture, Revision, Seed, Clubs, Spieler-ID-Zuordnung, `snapshotHash` und das `FullMatchManifest` (JSON); `decode(Map, MatchInputs base)` baut `MatchInputs` über `FullMatchManifest.read(...)`/`withSetup(...)` und **verifiziert** `ManagerMatchAdapter.snapshotHash(...)` gegen den gespeicherten Hash. `CompletedSeries.restore(...)` prüft Hash-Formate, 10 Spieler, Score-Konsistenz und die Querverbindung `snapshotHash`; Replay-JSON und Event-Hash werden gespeichert. `SeasonCommandCodec` deckt alle `SeasonCommand`-Varianten ab.

- [ ] **Step 1 — Red:** Echte Serie (Test-Content wie in den Integrationstests): Snapshot encode→decode→`snapshotHash` stimmt; Abweichung eines Manifest-Bytes → Fehler; `CompletedSeries` round-trip inkl. Replay; ein später per `MatchSession.replay` abgespieltes geladenes Replay liefert denselben Event-Hash; `restore` mit falschem Hash/Score wird abgelehnt; Journal enthält jede Befehlsart (Test über Reflexion/`permits`-Liste stellt sicher, dass neue Befehle den Codec erzwingen).
- [ ] **Step 2–5:** Red, Implementierung, Green, Commit `feat(manager): restore frozen series with verified hashes`.

### Task 5: `CareerCodec` — ganzer Zustand, Heiß-/Kaltsplit

**Files:**
- Create: `manager/.../persistence/CareerCodec.java`, `CareerImage.java`
- Test: `CareerCodecTest`

**Interfaces:** `CareerCodec.split(CareerState): CareerImage` trennt **Heißzustand** (Welt, Verträge, Markt-offen, Ranking-Tabelle, aktuelle Turniere, Kassenstände/Töpfe/offene Darlehen, Entwicklungszustand ohne Berichte, Regelkarten, Revision, Uhr, Retirement-Liste) von **Historie** (Ledger-Einträge, Ergebnisse, Ranking-Historie, Entwicklungsberichte, Journale, abgeschlossene Saisons, Marktentscheidungen); `CareerCodec.join(CareerImage, MatchInputs base): CareerState`. `CareerImage` ist unveränderlich und enthält nur Strings/Zeilen.

- [ ] **Step 1 — Red:** Für Zustände nach Wochen 1–4 von Saison 1, im Transferfenster, nach `StartNextSeason`, mit offenem Kredit und im `ROSTER_DECISION`: `join(split(x))` ist semantisch gleich (record-`equals` für alles außer `MatchInputs`-Identität; dort `snapshotHash`-Gleichheit), und `split(join(split(x)))` ist byte-identisch. Heißzustand ist bei 3 Saisons < 1 MB (Messung festhalten, kein harter Grenzwert außer „wächst nicht mit der Historie“).
- [ ] **Step 2–5:** Red, Implementierung, Green, Commit `feat(manager): split career into hot state and history`.

### Task 6: `SqliteCareerStore` — atomar, append-only, Konflikte

**Files:**
- Create: `persistence/.../SqliteCareerStore.java`; Modify: `Schema.java`/`Migrations.java` (Historientabellen)
- Test: `SqliteCareerStoreTest`

**Interfaces:** `SqliteCareerStore.create(Database, long seed, String contentFingerprint): CareerId`, `save(CareerId, CareerState): SaveResult` (Revision, Bytes, Dauer), `load(CareerId, MatchInputs base): CareerState`, `list(): List<CareerSummary>`, `delete(CareerId)`. Tabellen: `snapshot` (Heißzustand je Revision, nur stabile Grenzen; Aufbewahrung: letzte 8 Wochenstände + alle Saisonenden/Fenster), `ledger_entry`, `series_result`, `ranking_history`, `development_report`, `command_journal`, `season_archive`, `market_outcome` — alle append-only mit natürlichem Schlüssel `(career_id, id)`.

- [ ] **Step 1 — Red:** `save`→`load` ergibt gleichen Zustand (Task-5-Gleichheit); zweimal dieselbe Revision speichern ist No-op und ändert keine Zeile; ältere Revision → `IllegalStateException` ohne Änderung; ein in `save` nach halber Arbeit geworfener Fehler (Test-Hook) lässt den vorigen Stand vollständig ladbar; laufende Serie (`activeMatch` gesetzt) wird abgelehnt; Datei mit anderem Content-Fingerprint blockiert `load`; manipuliertes `sha256` blockiert `load`; zwei Karrieren in einer Datei bleiben getrennt; ein zweiter Prozess, der gleichzeitig schreibt, wartet (`busy_timeout`) oder scheitert klar.
- [ ] **Step 2–5:** Red, Implementierung (eine Transaktion pro `save`; Historienzeilen `INSERT OR IGNORE`, danach Zeilenzahl-Prüfung gegen Zustand), Green, Commit `feat(persistence): save and load careers atomically`.

### Task 7: Integrität, Verifikation, Migration-Sicherheit

**Files:**
- Create: `persistence/.../CareerVerifier.java`; Test: `CareerVerifierTest`

**Interfaces:** `CareerVerifier.verify(CareerId, Depth): VerificationReport` mit `QUICK` (Hashes, Zeilenzahlen, Fremdschlüssel, Invarianten) und `DEEP` (spielt nach Wahl N gespeicherte Replays ab und vergleicht Event-Hashes). Meldet jede Abweichung mit Revision und Tabelle.

- [ ] **Step 1 — Red:** Unverändertes Savegame besteht beide Stufen; bewusst beschädigte Zeile (Test ändert `ledger_entry.amount`, `series_result.event_hash`, `snapshot.payload`) wird mit genauer Fundstelle gemeldet; DEEP erkennt ein verändertes Replay. Migration-Test: Datei der Schema-Version 1 lässt sich nach Einführung von Version 2 (Dummy-Migration im Test) verlustfrei hochziehen.
- [ ] **Step 2–5:** Red, Implementierung, Green, Commit `feat(persistence): verify saved careers`.

### Task 8: Abfragen für Markt und Historie

**Files:**
- Create: `persistence/.../CareerQueries.java`; Test: `CareerQueriesTest`

**Interfaces:** `transfersOfPlayer(CareerId, CareerPlayerId)`, `contractTimeline(CareerId, ClubId)`, `ledgerByClubAndWeek(CareerId, ClubId, int fromWeek, int toWeek)`, `resultsOfSeason(CareerId, int season)`, `offersHistory(CareerId, ClubId)`, `retiredPlayers(CareerId)`. Alles nur lesend, immer mit `ORDER BY`.

- [ ] **Step 1 — Red:** Nach dem scripted 3-Saison-Lauf (`ScriptedMarket`, finanzierte Karte) liefern die Abfragen exakt dieselben Mengen wie die entsprechenden Auswertungen auf dem In-Memory-Zustand (Gleichheitstests, nicht Beispielzeilen): Transferhistorie des verkauften Spielers (zwei Verträge, ein TRANSFER_OUT/IN-Paar), Vertragszeitleiste mit Ablauf/Verlängerung, Geldfluss einer Woche, Ergebnisse je Saison, Ausscheiden. Leere Ergebnisse sind leere Listen.
- [ ] **Step 2–5:** Red, Implementierung, Green, Commit `feat(persistence): query market and history`.

### Task 9: Weiterspielen nach Laden (Determinismusnachweis)

**Files:**
- Create: `manager/.../career/CareerRunner.java`-Erweiterung (Fortsetzung ab geladenem Zustand), `persistence/src/test/.../ResumeDeterminismTest.java`, `persistence/src/test/.../ResumeMain.java`

**Interfaces:** `CareerRunner.resume(CareerState, MatchInputs, PrototypeRules, int untilSeason, Consumer<CompletedSeries>, UnaryOperator<CareerState> windowHook): Result`. `ResumeMain` (Kind-Prozess) lädt aus der DB, spielt bis Saison 3 weiter, speichert, schreibt `career-summary.json`.

- [ ] **Step 1 — Red:** Lauf A spielt 3 Saisons (finanzierte Karte, verkürzte echte Engine, `ScriptedMarket`) ununterbrochen. Lauf B spielt 1 Saison, speichert in die DB, **beendet den Prozess**, ein neuer Prozess lädt und spielt weiter. `career-summary.json` beider Läufe ist byte-identisch; wiederholt für einen Abbruch im Transferfenster und im `ROSTER_DECISION`.
- [ ] **Step 2–5:** Red, Implementierung, Green (`./gradlew :persistence:test --tests '*ResumeDeterminismTest'`), Commit `test(persistence): prove resume equals uninterrupted run`.

### Task 10: Controller, UI und CLI — Speichern, Laden, Weiterspielen

**Files:**
- Modify: `viewer/.../ManagerController.java` (Autosave an stabilen Grenzen, `load`), `ManagerApp.java` (Startdialog: Neue Karriere / Laden / Löschen, Menü „Speichern“), `manager/.../season/SeasonRunner.java` (`--db`, `--resume`)
- Create: `viewer/src/test/.../PersistenceControllerTest.java`; Modify: `ManagerDesktopSmokeCheck.java`
- Docs: `docs/manager/STEP-5A-ACCEPTANCE.md`, `manager/README.md`, `docs/README.md`, `roadmap2manager.md`

- [ ] **Step 1 — Red:** Controller speichert nach jeder akzeptierten Revision an stabiler Grenze (nicht bei `MATCH_RUNNING`), ein Speicherfehler wird als sichtbare Meldung gezeigt und ändert den Spielzustand nicht; Laden stellt Phase, Kader, Markt, offene Angebote und Zustimmungen her; ein Doppelklick auf „Laden“ erzeugt keine zweite Sitzung; Desktopcheck: speichern, Fenster schließen, neu laden, Tabs zeigen denselben Stand.
- [ ] **Step 2–4 — Implementieren/Green/Messen:** Vollständig `./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc`, beide Desktopchecks; messen: Speichern/Laden in ms je Phase, DB-Größe nach 3 Saisons gegenüber den JSON-Exporten, Heapspitze. Ergebnisse in `STEP-5A-ACCEPTANCE.md`; JSON-Exporte (`career-summary.json`, Season-Ordner) bleiben als kanonische Beweisformate bestehen.
- [ ] **Step 5 — Commit:** `feat(viewer): save, load and resume careers`.

---

## Teil B — Tragfähige Wirtschaft (Freigabe-Gate in Task 13)

### Task 11: Einnahmeseite als Verträge (Sponsoren) — Designspec

**Files:**
- Create: `docs/superpowers/specs/2026-10-17-manager-step-5-economy-design.md`
- Test: keiner (Dokument)

- [ ] **Step 1 — Schreiben:** Spec mit konkreten Reviewvorschlägen und den Messwerten aus `STEP-4-OPEN-ITEMS.md` (Mindestlohn ≈1.350–1.550 €, Altlohn 1.000 €, Preisgeld je Woche, Kasse 30.000 €). Inhalt: `SponsorContract(id, club, weeklyCents, startWeek, endWeek, condition)` (z. B. Ranking-Schwelle), Sponsorangebote nach Clubruf (Ranking), Preisgeld-Skalierung je Tier, Lohnformel-Alternativen (Mindestlohn proportional zum Club-Einkommen, Altlohn-Anhebung), AI-Insolvenzregel (Darlehen, Verkauf, Auflösung). Offene Owner-Fragen als Liste. Keine Implementierung.
- [ ] **Step 2 — Commit:** `docs(manager): specify step 5 economy`.

### Task 12: Kalibrierungsharness

**Files:**
- Create: `manager/.../career/EconomyHarness.java`, `manager/src/test/.../EconomyHarnessTest.java`

**Interfaces:** `EconomyHarness.run(Collection<Long> seeds, PrototypeRules rules, int seasons): HarnessReport` — spielt viele Karrieren mit **vereinfachter Ergebnisquelle** (nur für Wirtschaftsfragen: echte Engine ist zu teuer) und ausdrücklich benannter Testdouble-Kennzeichnung, meldet Überlebensrate, Median-/Min-Kasse je Saison, Kollapsursachen. Kein produktiver Pfad nutzt erfundene Ergebnisse.

- [ ] **Step 1 — Red:** Harness ist deterministisch (gleiche Seeds → gleicher Bericht), markiert jedes Ergebnis als Testdouble, bricht bei der aktuellen Normalkarte reproduzierbar mit der bekannten Ursache ab.
- [ ] **Step 2–5:** Red, Implementierung, Green, Commit `test(manager): add economy calibration harness`.

### Task 13: Freigabe-Gate Wirtschaftszahlen (Owner)

- [ ] **Step 1:** Harness-Berichte für die Vorschläge aus Task 11 erzeugen (`docs/manager/evidence/step5-economy/`), dem Owner mit Empfehlung vorlegen. **Stopp bis zur Entscheidung**: Wirtschaftsformeln (Sponsoren, Preisgelder, Mindestlohn, AI-Verkaufspreis) und Zielwert „Normalkarte überlebt 3 Saisons in ≥ X % der Seeds“ festlegen. Entscheidung in `DECISIONS.md` eintragen.

### Task 14: Einnahmen, Lohnregel, AI-Wirtschaft implementieren

**Files:**
- Create: `manager/.../contracts/SponsorContract.java`, `SponsorService.java`, `data/manager/economy-v1.json`, `EconomyRulesJson.java`
- Modify: `ContractState` (Sponsorlisten), `ContractService.income(...)`, `FinanceService.openWeek` (Einnahmen nach Pflichten buchen, gleiche Idempotenz), `OfferService.reserve` (nur vertraglich zugesagte Einnahmen im Horizont **nicht** anrechnen, bleibt bewusst konservativ), `AiRosterPlanner` (Kosten-bewusste Verlängerung, Insolvenzregel, Verkaufspreis laut Freigabe), `CareerCodec`/Schema (Version 2, Sponsorverträge persistiert), Views/Panes (Office zeigt Einnahmen)
- Test: `SponsorContractTest`, `EconomyIntegrationTest`

- [ ] **Step 1 — Red:** Sponsor-Einnahme wird einmal je Woche gebucht (Wiederholung bucht nichts), endet mit Vertrag, Bedingung wirkt; Normalkarte besteht das in Task 13 festgelegte Überlebensziel im Harness; AI-Insolvenz endet reproduzierbar mit Ursache statt Zufallsabbruch; Speichern/Laden bewahrt Sponsorverträge (Migration v1→v2 getestet).
- [ ] **Step 2–5:** Red, Implementierung, Green (`./gradlew test`), Commit `feat(manager): add sponsor income and sustainable wage rules`. Abnahme mit echter Engine: 3 Saisons Normalkarte ohne Kollaps (oder dokumentierter Kollaps nach Freigabeziel).

---

## Teil C — Große Welt, Kalender, Tiers (Freigabe-Gate in Task 15)

### Task 15: Designspec Welt/Kalender/Tiers + Freigabe

**Files:** Create: `docs/superpowers/specs/2026-10-18-manager-step-5-world-calendar-design.md`

- [ ] **Step 1 — Schreiben:** konkrete Vorschläge: 50 Teams in Tiers (z. B. 4/12/34 nach Startrating), 26-Wochen-Saison, Turnierkatalog (Tier, Teilnehmerzahl 8 bzw. 16 mit Gruppen- oder K.-o.-Format, Preisgeld, Einladungsregel nach Ranking, freiwillige Anmeldung mit Anmeldegebühr), Wochenkapazität (Belastungs-/Trainingskonflikt aus Roadmap §2), Majorregel, Kosten je Woche in Engine-Serien (Messung: 100 s je 28 Serien ⇒ Budget). **Owner-Freigabe nötig**, bevor Task 16 beginnt; offene Fragen als Liste.

### Task 16: Weltgröße parametrisieren und Markt skalieren

**Files:**
- Modify: `PrototypeRules` (Teamzahl), `WorldGenerator`, `WorldState` (Clubzahl), `RankingTable`, `AiRosterPlanner` (kandidatenindex statt Vollscan), `CareerQueries`/Schema (Index auf Spieler/Club)
- Test: `LargeWorldTest`

- [ ] **Step 1 — Red:** Welt mit 50 Teams (350+ Spieler) ist reproduzierbar, jede ID einmalig, Erstgeneration der 8-Team-Welt (Seed 42, Goldhash) bleibt unverändert; eine AI-Marktrunde und ein Speichern/Laden bleiben unter den im Spec festgelegten Zeitgrenzen (gemessen, Test mit großzügiger Obergrenze plus ausgegebenen Werten).
- [ ] **Step 2–5:** Red, Implementierung, Green, Commit `feat(manager): support fifty team worlds`.

### Task 17: Kalender, Turnierkatalog, Einladungen, freiwillige Anmeldung

**Files:**
- Create: `manager/.../calendar/CalendarPlanner.java`, `TournamentCatalog.java`, `Invitation.java`, `EntryService.java`
- Modify: `TournamentPlanner` (Teilnehmerauswahl statt „alle acht“), `CareerCommand` (`EnterTournament`, `WithdrawEntry`), `SeasonCoordinator`/`CareerCoordinator`, Codecs/Schema v3
- Test: `CalendarPlannerTest`, `InvitationTest`, `EntryServiceTest`

- [ ] **Step 1 — Red:** Kalender ist deterministisch aus Seed; Einladungen folgen dem festgelegten Rankingschlüssel mit Club-ID-Tie-Break; Anmeldung ist idempotent, kostet die Gebühr genau einmal, ist nach Anmeldeschluss gesperrt; AI nutzt dieselbe Regel; jeder Club bucht Löhne in Wochen ohne Turnier weiter; Fixture-IDs bleiben global eindeutig (Saisonpräfix); Altes 4-Wochen-Format bleibt als Testmodus erhalten.
- [ ] **Step 2–5:** Red, Implementierung, Green, Commit `feat(manager): add calendar, invitations and voluntary entry`.

### Task 18: Anzeige — Kalender, Einladungen, Anmeldung

**Files:** Create: `viewer/.../CalendarPane.java`, `viewer/src/test/.../CalendarControllerTest.java`; Modify: `ManagerApp`, `ManagerController`, `ManagerDesktopSmokeCheck`

- [ ] **Step 1 — Red/Implementieren/Green:** Kalenderliste mit Einladungsstatus, Anmeldeformular mit Gebührenvorschau (gleiche Reserveformel wie Annahme), Sperre bei laufender Serie; Desktopcheck rendert den Tab.
- [ ] **Step 5 — Commit:** `feat(viewer): show calendar and tournament entry`.

### Task 19: Mehr-Saison-Abnahme der großen Welt

**Files:** Create: `manager/src/test/.../LargeWorldIntegrationTest.java`, `docs/manager/STEP-5-ACCEPTANCE.md`; Modify: `roadmap2manager.md`, `docs/README.md`, `manager/README.md`

- [ ] **Step 1 — Red:** Zwei volle Saisons der 50-Team-Welt (verkürzte echte Engine) mit Speichern/Laden in der Mitte, Wirtschaftsinvarianten (jeder Cent erklärt, Transfers netto null, Sponsoren gebucht), Replays alter Serien identisch, zwei unabhängige Prozesse byte-identisch.
- [ ] **Step 2–4:** Vollständig `./gradlew test :manager:javadoc :persistence:javadoc :viewer:javadoc` plus beide Desktopchecks; echte Vollpool-Laufzeit, RSS, DB-Größe, Hashes messen; Ergebnis ehrlich dokumentieren (inklusive Entscheidung, ob Teil „M Performance/LOD“ nötig wird).
- [ ] **Step 5 — Commit:** `test(manager): verify large world multi season lifecycle`.

## Definition of Done und Grenzen

A: Karriere speichern/laden/weiterspielen byte-identisch, abfragbare Historie, verifizierbare Datei. B: Normalkarte trägt Verlängerungen über das freigegebene Ziel, AI-Wirtschaft gleiche Regeln. C: 50 Teams, 26 Wochen, Tiers, Einladungen, freiwillige Anmeldung, gemessene Kosten. Nicht Gegenstand: Scout/Analyst/HQ, LOD-Optimierung (Schritt 6, nur falls Messung es verlangt), Content-/Teamidentitäten, reale Spieler, Cloud-Saves, Mehrbenutzer. Spielgefühl, Balance und Gate 6 bleiben separat.

## Handoff

Teil A ist ohne weitere Owner-Entscheidung ausführbar. Teil B/C blockieren an Task 13/15 bis zur Freigabe. Empfohlene Methode: wie bei Schritt 3/4 (isolierter Worktree ab `main`, ein Implementierer zur Zeit, nach Teil A Zwischenabnahme).
