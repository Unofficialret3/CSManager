# Roadmap 2 Manager — Schritt 1 und 2: detaillierter Implementierungsplan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. Etappen A–C sind im Folgeauftrag umgesetzt; D–F bleiben offen. Umsetzungsentscheidungen und technische Abnahme stehen im verlinkten Bericht.

**Goal:** Eine reproduzierbare Welt mit acht Clubs und vier Wochen aufbauen und daraus eine spielbare Saison mit vier Turnieren, laufendem Ranking, Clubfinanzen und drei Matchmodi machen.

**Architecture:** Ein neues headless `manager`-Modul besitzt Weltzustand, Kalender, Ranking, Turniere und Clubwirtschaft. Ein Adapter friert Clubdaten als Match-Snapshot ein und verwendet die bestehenden `batch`-/Engine-Bausteine. Der bestehende `viewer` erhält kompakte Manageransichten; Ergebnisse werden nach Abschluss einer Serie atomar und genau einmal in die Welt übernommen.

**Tech Stack:** Java 25, bestehendes Gradle-Multi-Module-Projekt, JUnit 5, bestehende JSON-Werkzeuge, JavaFX für den vorläufigen Bedienprototyp.

**Spec:** [roadmap2manager.md §3, Schritt 1 und 2](../../../roadmap2manager.md#3-vorläufige-arbeitsreihenfolge), ergänzt um §1, §2 und §5. [roadmap.md](../../../roadmap.md) bleibt für Engine-Grenzen und Determinismus maßgeblich.

**Status:** Etappen A–C / S1.1–S1.6 am 2026-10-10 umgesetzt, siehe [A–C-Abnahme](../../manager/STEP-1-ABC-ACCEPTANCE.md). BO3 und Rankingdefaults 1000/K24/400 mit Club-ID-Tie-Break wurden für den beauftragten Prototyp verwendet. Etappen D–F / S2.1–S2.6 sind am 2026-10-10 umgesetzt, siehe [D–F-Abnahme](../../manager/STEP-1-2-ACCEPTANCE.md); ihre Geld-, Kredit-, Trainings- und UI-Regeln bleiben ungeprüfte Vorschläge (keine Balanceabnahme). Dieser Plan ersetzt weder die offenen Fragen der Manager-Roadmap noch Gate 6 der [A–J-Abnahme](../../j/THROUGH-J-COMPLETION.md).

## 1. Umfang und Erfolgskriterium

**Schritt 1 — Weltmodell und Wochenablauf:** Acht gültige Clubs mit je fünf aktiven Spielern, stabile Karriere-IDs, deterministische Weltgenerierung, vier Wochen Kalender, vier K.-o.-Turniere, reproduzierbare Setzlisten, laufendes BO-Ranking und ein headless Monatslauf mit nachvollziehbarer Ergebnisverarbeitung.

**Schritt 2 — Kleinste spielbare Saison:** Der Spieler führt einen dieser Clubs durch denselben Monat. Office, drei Budgettöpfe, Gehaltsverpflichtungen, negative Kasse, Darlehensentscheidung/Game Over, einfache Trainingsplanung, Matchvorbereitung, drei Matchmodi und Turniernachberichte bilden eine bedienbare Schleife.

Am Ende lässt sich eine frische Saison mit einem Seed starten, über alle vier Wochen spielen und als Saisonabschluss auswerten. Ein vollständig automatisch gespielter Monat umfasst **28 abgeschlossene BO-Serien**. Spielerentscheidungen können spätere Serien beeinflussen; unveränderte Eingaben und Seeds reproduzieren dieselben Resultate.

### Bewusst später

- Vollständige Entwicklungsmechanik für Attribute, Disposition und Map-Wissen: Schritt 3.
- Transferverhandlungen, Free Agents, Vertragsablauf und komplexe AI-Kaderpflege: Schritt 4.
- 50 Teams, sechsmonatige Saison, freiwillige Teilnahme, Tier-Einladungen, Sponsoren: Schritt 5.
- Hintergrund-LOD: erst nach gemessenem Bedarf und Validierung.
- SQLite und vollständige Savegame-/Migrationsarchitektur: später N; hier versionierte Contentdaten und überprüfbare Laufartefakte.
- Vollständiger Taktik-Editor, HQ-Boni, Scouts, globale Sterne und Gegnerintervalle: eigene nachfolgende Arbeit. Der Prototyp zeigt keine ungeprüfte Sternskala.

## 2. Verbindliche Anforderungen und vorgeschlagene Prototypregeln

| Bereich | Aus der Roadmap verbindlich | Konkretisierung für diesen Plan |
|---|---|---|
| Welt | Acht Teams, vier Wochen | Genau 40 aktive Spieler; ein vom Nutzer gewählter Club |
| Turniere | Wochen 1–3 regulär, Woche 4 Major; alle acht Teams nehmen teil | **Vorschlag:** alle vier Turniere Single Elimination, alle Serien BO3; Format bleibt versionierte Regel |
| Reguläre Setzung | Zufällig ausgeloste Setzliste | Deterministische Fisher–Yates-Permutation der nach Club-ID sortierten Teilnehmer |
| Major | Ranking nach Woche 3 fixiert die Setzliste | Viertelfinale #1–#8, #4–#5, #2–#7, #3–#6; Halbfinale jeweils erste/zweite und dritte/vierte Paarung |
| Ranking | Jedes abgeschlossene offizielle BO ist ein Rankingereignis | **Vorschlag:** Elo-artig, Start 1000, K=24, Skala 400; keine zusätzlichen Major-/Map-/Preisgeldpunkte |
| Gleichstand | Noch offen | **Vorschlag:** Rating absteigend, dann stabile Club-ID aufsteigend; keine zweite Saisontabelle |
| Geld | Transfers/Gehälter/Operations frei umschichtbar; Gehälter dürfen negative Kasse auslösen | **Vorschlag:** eine Clubkasse, Töpfe als Planungszuweisung; Unterdeckung eines Topfs blockiert fällige Gehälter nicht |
| Gehälter | Spieler/Staff belasten den Gehaltstopf | **Vorschlag:** einmal wöchentlich am Wochenanfang; im ersten Prototyp nur Spielergehälter |
| Kredit | Nach negativer Kasse Darlehen oder Game Over; Details offen | **Vorschlag:** ein fixes, begrenztes Angebot je Schuldensituation; Zinsen/Laufzeit/Limit aus versionierten Regeln |
| Training | Eine einfache Entscheidung gehört früh zur Saison | Wochenplan mit begrenzten Slots; tatsächliche Entwicklung erst mit Schritt 3 und vorher sichtbar als noch nicht aktiv |
| UI | Office und drei Matchmodi bereits im Prototyp | **Vorschlag:** JavaFX im vorhandenen `viewer`; keine endgültige O-Frameworkentscheidung |

**Für A–C verwendete Defaults:** BO3, Ranking 1000/K24/400, Club-ID-Tie-Break. **Vor D–F festzulegen:** Zahlungsreihenfolge, Verbindlichkeit der Töpfe, Kreditangebot/Fälligkeit und der Umfang der frühen Trainingsentscheidung. Die technischen Aufgaben darunter zeigen jeweils die vorgeschlagene Regel; bei Änderungen zuerst diese Tabelle, Regeldatei und betroffene Tests gemeinsam anpassen. Offene Vorschläge nicht als Balanceabnahme in `DECISIONS.md` eintragen.

### Wirtschaftliche Startkarte als Vorschlag

Für einen verständlichen Vier-Wochen-Test kann die Regeldatei folgende **ungeprüfte Startwerte** enthalten. Das sind Prototypwerte, keine Balanceabnahme:

- Clubkasse zu Beginn: 30.000,00 Euro je Club.
- Spielerlohn: 1.000,00 Euro pro Woche je Spieler; 5.000,00 Euro je Club/Woche.
- Reguläres Turnier: Sieger 8.000,00; Finalist 4.000,00; zwei Halbfinalisten je 2.000,00.
- Major: Sieger 16.000,00; Finalist 8.000,00; zwei Halbfinalisten je 4.000,00.
- Ausgeschiedene Viertelfinalisten: kein Preisgeld; Preisgeld einmal bei Turnierabschluss.
- Erstaufteilung: Transfers 10.000,00; Gehälter 15.000,00; Operations 5.000,00.
- Bankangebot: 10.000,00 Euro; ausstehender Nennbetrag maximal 20.000,00 Euro; 5 % einmaliger Aufschlag; Fälligkeit vier Wochen nach Aufnahme.
- Ein bereits überschuldeter Club darf ein Angebot nur erhalten, wenn dessen Auszahlung die aktuelle Kasse mindestens auf null bringt. Andernfalls Game Over beim menschlichen Club.

Keine Transfers, Operationskäufe oder Trainergehälter werden erfunden, nur um die Töpfe zu füllen. Der Erstmonat hat bewusst einen finanziellen Sicherheitspuffer. Negative Kasse wird zusätzlich mit knappen Startkarten und konkreten Fälligkeitsfällen getestet. Für eine fortlaufende Saison muss die Wirtschaft später erheblich erweitert und kalibriert werden.

## 3. Global Constraints

- `engine` erhält keine neue Projekt-, UI-, DB- oder Netzwerkabhängigkeit.
- Keine Änderungen in `engine/combat`, `engine/perception` oder `engine/ai` ohne explizite Freigabe.
- Genau eine RNG-Instanz pro Match; kein zusätzlicher Manager-RNG wird in die Engine eingespeist.
- Weltgenerierung/Turnierauslosung besitzen getrennte, versionierte Zufallsdomänen; Welt-RNG wird niemals innerhalb eines Matches konsumiert.
- Entscheidungsrelevante Verarbeitung erfolgt in expliziter Reihenfolge: Listen, `LinkedHashMap`, sortierte Identitäten. Keine ungeordnete Map-/Set-Iteration.
- Geld in `long`-Eurocent; validierte Beträge und geprüfte Addition/Subtraktion; keine Geldbeträge in `double`.
- Kalender verwendet Spielwoche und logische Reihenfolge; keine Echtzeit als Simulationsinput.
- Match-Content, Kader und Attribute bleiben während einer Serie unverändert. Alte Replays hängen am damaligen Snapshot.
- Menschlicher Club ist im Match-Snapshot immer Team A, weil `MatchSession.controlledTeam()` aktuell Team A steuert. Ergebnisübersetzung verwendet explizite Karriere-Zuordnung.
- Abgebrochene Serien erzeugen weder Sieger, Rankingänderung, Preisgeld noch Turnierfortschritt.
- Public APIs erhalten vollständige Javadocs; interne Methoden erklären ihre eingeschränkte Sichtbarkeit.
- Gate 4/5 akzeptierte Grenzen bleiben dokumentiert, Gate 6 bleibt offen.

## 4. Review Focus

1. Doppeltes Weiter/Matchende darf Rating, Auszahlung oder Gehalt nicht doppelt verbuchen — Tests S1.4, S1.5 und S2.1.
2. Ein Club verliert früh, trotzdem laufen restliche Begegnungen und Preisgelder korrekt weiter — Tests S1.3 und S2.5.
3. UI-Tempo, Replay oder Schließen des Matchfensters dürfen das offizielle Ergebnis nicht verändern oder doppelt eintragen — Tests S1.6 und S2.4.
4. Gehalt bei leerem Topf/negativer Kasse wird einmal gebucht; Kreditentscheidung pausiert die Welt und versteckt Schulden nicht — Tests S2.1 und S2.2.
5. Nach Woche 3 oder mitten im Major verändertes Ranking darf den eingefrorenen Major-Baum nicht umsetzen — Tests S1.3 und S1.4.

## 5. Architektur und vorhandene Anknüpfungspunkte

```mermaid
flowchart TD
  V[viewer: Manageransichten und Matchansicht] --> M[manager: Welt und Regeln]
  V --> B[batch: MatchInputs und MatchSession]
  M --> B
  M --> E[engine: Datentypen]
  B --> E
  D[Versionierte JSON-Regeln] --> M
```

Drei mögliche Wege: alles im `viewer` zu bündeln wäre schneller anzufangen, würde aber Weltregeln an UI-Lebenszyklen binden. Ein sofortiges Herauslösen eines neuen Match-Service-Moduls würde einen größeren Umbau des bestehenden Codes verlangen. **Empfehlung:** `manager → batch → engine`, `viewer → manager/batch/engine`; gemeinsam genutzte Match-Bausteine erst bei nachgewiesenem Bedarf extrahieren. Das entspricht dem Einstieg in Roadmap 2 §5.

**Bei der Repo-Sichtung bestätigt:**

- `settings.gradle.kts` enthält bisher `engine`, `batch`, `viewer`, `tools`; ein `manager`-Modul existiert noch nicht.
- [`MatchInputs.load(String,int)` und `withSetup(FullMatchSetup)`](../../../batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchInputs.java) liefern Content und ersetzen validierte Setups.
- [`MatchSession`](../../../batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchSession.java) bietet `advance(int,boolean)`, Entscheidungsmethoden, `engine()`, `saveReplay()` und `replay(...)`.
- [`FullMatchSetup`](../../../engine/src/main/java/io/github/unofficialret3/cssim/engine/core/FullMatchSetup.java) verlangt Team-A-dann-Team-B-Spielerreihenfolge und gleiche Spielerattribute/Disposition/IGL-Designation auf allen Pool-Maps.
- [`RoundSetup.PlayerSetup`](../../../engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java) enthält ID, Seite, Spawn, Attribute, Disposition und IGL-Designation. Map-Wissen ist kein fertiger Karriereinput.
- [`MatchStatistics`](../../../batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchStatistics.java) reduziert Engine-Events zu Spielerstatistiken; Teamranking muss separat entstehen.
- [`MatchApp`](../../../viewer/src/main/java/io/github/unofficialret3/cssim/viewer/MatchApp.java) lädt derzeit selbst ein Demo-Match. Für Manager-Matches muss eine konkrete Session eingebunden werden; bloßes Starten der bisherigen App würde wieder Demo-Roster laden.
- Der [Gate-5-Bericht](../../j/gate5/REPORT.md) enthält gemessene Vollmatch-/Managerkosten und Viewer-Pulslücken. Daraus folgt keine feste Laufzeitgarantie für die neue Saison.

### Vorgesehene Dateien

Basispaket: `io.github.unofficialret3.cssim.manager`. Im Folgenden bedeutet `M/` exakt `manager/src/main/java/io/github/unofficialret3/cssim/manager/`, `MT/` exakt `manager/src/test/java/io/github/unofficialret3/cssim/manager/`. `V/` und `VT/` stehen entsprechend für die vorhandenen `viewer/src/main/java/.../viewer/` und `viewer/src/test/java/.../viewer/`.

| Bereich | Dateien | Verantwortung |
|---|---|---|
| Aufbau | `manager/build.gradle.kts`, `settings.gradle.kts` | Headless Modul und Tests |
| Welt | `M/world/{ClubId,CareerPlayerId,Personality,CareerPlayer,Club,WorldState,WorldGenerator,SeedDerivation}.java` | Identität, gültige Kader, immutable Welt |
| Regeln | `M/data/{PrototypeRules,PrototypeRulesJson}.java`, `data/manager/prototype-v1.json` | Versionierte Welt-/Turnier-/Wirtschaftsregeln |
| Turniere | `M/tournament/{TournamentId,FixtureId,Fixture,TournamentState,TournamentPlanner}.java` | Setzung, Baum, Siegerfortschritt |
| Ranking | `M/ranking/{RankingEntry,RankingRules,RankingTable,RankingUpdate}.java` | Genau eine Bewertung pro BO |
| Integration | `M/match/{ManagerMatchAdapter,PreparedMatch,CompletedSeries,MatchCompletion}.java` | Snapshot und Ergebnistransaktion |
| Kalender | `M/season/{SeasonPhase,SeasonState,SeasonCommand,SeasonCoordinator,SeasonRunner,SeasonReport}.java` | Wochenlogik, Kommandos, Headless-Lauf |
| Wirtschaft | `M/finance/{ClubLedger,LedgerEntry,BudgetAllocation,SalaryAgreement,Loan,FinanceRules,FinanceService}.java` | Cent-Buchhaltung und Verbindlichkeiten |
| Training | `M/training/{TrainingPlan,TrainingAllocation}.java` | Validierte Wochenentscheidung als Vorbereitung für Schritt 3 |
| Projektionen | `M/view/{OfficeView,RosterView,TournamentReport,SeasonSummary}.java` | Eigene Daten/Public-Daten für UI |
| Manager-UI | `V/{ManagerApp,ManagerController,OfficePane,SeasonPane,RosterPane,TrainingPane,TournamentReportPane}.java` | Kleine Saisonoberfläche |
| Match-UI | `V/MatchPane.java`, Änderung `V/MatchApp.java` | Wiederverwendbare Darstellung einer übergebenen Session |
| Evidenz | `docs/manager/STEP-1-2-ACCEPTANCE.md`, `manager/README.md` | Tatsächliche Abnahme und Bedienung |

Dateinamen sind vorgeschlagene neue APIs; bestehende Engine-Typen werden nicht umbenannt. Kleine Records dürfen gebündelt werden, wenn ihre Verantwortung dadurch verständlicher bleibt. Es entsteht kein generisches Event-Bus-, Plugin- oder Repository-Framework.

## 6. Weltvertrag, Seeds und Zustandsübergänge

### IDs und Zufall

`ClubId(String value)` und `CareerPlayerId(String value)` sind nichtleere stabile Kennungen; IDs wie `club-01` und `player-001` folgen der Generierungsreihenfolge. Ein Karriere-Spieler gehört genau einem Club. Eine Vereinsmitgliedschaft ist nicht dasselbe wie eine lokale Match-`PlayerId`. `CareerPlayer` enthält zusätzlich `Personality(double determination, double professionalism, double ambition)` im Managerpaket; alle drei Werte liegen in [0,100] und werden in diesem Plan weder von der Engine gelesen noch als Matchbonus verwendet. Für die vorgeschlagene Generierung bleiben sie zunächst neutral bei 50, bis Schritt 3 ihre Mechaniken festlegt.

`SeedDerivation.derive(long worldSeed, String domain, String entityId)` nutzt SHA-256 über eine fest spezifizierte UTF-8-Darstellung mit längenpräfigierten Feldern; erste acht Digest-Bytes in Big Endian ergeben den `long`-Seed. Domains `world-generation-v1`, `regular-draw-v1` und `fixture-v1` verhindern versehentliche Kopplung. `Fixture` speichert seinen Seed bei Erstellung; keine `String.hashCode()`-/Echtzeit-/UUID-Zufallsableitung. Generator und Auslosung verwenden jeweils explizit erzeugte `java.util.Random`-Instanzen mit fester Lesereihenfolge außerhalb der Engine.

Generierungsvorschlag: 40 Spieler, Alter 18–28, alle zehn vorhandenen Matchattribute im Bereich 50–80; zehn Werte in `Attributes`-Komponentenreihenfolge, danach die drei `Disposition`-Werte in Record-Reihenfolge. Implementierung v1 ergänzt danach explizite Caller-Profil-Züge: Tag-Shuffle, Risk, Adaptability, Patience; keine Demo-Profile übernehmen. Ein IGL je Club, zunächst Slot 0. Persönlichkeitswerte liegen nur in der Karrierewelt. Keine Aussage, dass gleichverteilt generierte Werte eine realistische Szene ergeben; Verteilungskalibrierung gehört in die spätere K/L-Arbeit.

### Wochenablauf als vorgeschlagene Reihenfolge

1. Woche eröffnen; fällige Kredite und Gehälter in stabiler Club-/Verpflichtungsreihenfolge buchen.
2. Bei negativer Kasse Schuldensituation verarbeiten, vor Turnierstart pausieren.
3. Menschlicher Club prüft Office, Kader, Trainingsplan und Matchmodus.
4. Woche 1–3: Turnierauslosung beim Turnierstart einfrieren. Woche 4: Major-Setzung aus Ranking nach abgeschlossenem Woche-3-Turnier einfrieren.
5. Viertelfinale, Halbfinale, Finale seriell in Baumreihenfolge austragen; Ranking direkt nach jeder abgeschlossenen Serie aktualisieren.
6. Turnierplatzierungen und Preisgeld atomar einmal buchen, Nachbericht erstellen.
7. Woche abschließen. Nach Woche 4 `SEASON_FINISHED`; offene Darlehen bleiben in der Abschlussbilanz sichtbar.

`SeasonState` hält Welt, Weltseed, Regelversion, menschlichen Club, Woche, Phase, Revision, Turnierzustände, Rankinghistorie und verarbeitete Command-/Fixture-IDs. Schritt 2 ergänzt Club-Ledger, Gehaltsvereinbarungen, Kredite und fixierte Trainingspläne. Kopien behalten die Reihenfolge aller Listen.

`SeasonPhase`: `WEEK_OPEN`, `DEBT_DECISION`, `PREPARATION`, `MATCH_PENDING`, `MATCH_RUNNING`, `TOURNAMENT_REPORT`, `SEASON_FINISHED`, `GAME_OVER`, `BLOCKED_MATCH`. Ein Kalender enthält vier Wochen, keine erfundenen täglichen Termine. „Weiter“ führt immer zum nächsten sichtbaren Entscheidungspunkt; es überspringt keine Schuldensituation oder menschliche Matchentscheidung.

`SeasonCoordinator.apply(SeasonState state, SeasonCommand command) → SeasonState` ist die einzige Quelle offizieller Zustandsänderungen. Match-Session und Worker sind Laufzeitobjekte außerhalb des serialisierbaren Weltzustands. Commands tragen erwartete Zustandsrevision und eine eindeutige Command-ID; veraltete Commands scheitern ohne Teiländerung.

### Ergebnis und atomare Übernahme

`PreparedMatch` enthält Fixture-ID, eingefrorene Weltrevision, Clubs, lokale Spielerzuordnung, Match-Seed und `MatchInputs`. `CompletedSeries` enthält Fixture-ID, Snapshot-Identität, Sieger, Serienstand, zehn zugeordnete Spielerstatistiken, Event-Hash und Replay-JSON.

`MatchCompletion.apply(SeasonState, PreparedMatch, CompletedSeries) → SeasonState` prüft Identität, Fertigstellung, Siegerzugehörigkeit und bereits verarbeitete Fixture-ID; berechnet Ranking und Turnierfortschritt vollständig, bevor ein neuer State veröffentlicht wird. Gleicher Abschluss erneut ist ein No-op mit identischem State; widersprüchlicher Zweitabschluss wird abgewiesen. Halb fertige/abgebrochene Serie wird nicht in `CompletedSeries` umgewandelt.

## 7. Schritt 1 — Weltmodell und Wochenablauf

### S1.1 — Modul, Regeldatei und gültige Welt

**Files:** Create `manager/build.gradle.kts`, `M/world/{ClubId,CareerPlayerId,Personality,CareerPlayer,Club,WorldState}.java`, `M/data/{PrototypeRules,PrototypeRulesJson}.java`, `data/manager/prototype-v1.json`; modify `settings.gradle.kts`; test `MT/world/WorldStateTest.java`, `MT/data/PrototypeRulesJsonTest.java`.

**Interfaces:** `PrototypeRulesJson.read(String json) → PrototypeRules`; `WorldState(List<Club> clubs, List<CareerPlayer> players)`; `Club(ClubId id, String name, List<CareerPlayerId> activeRoster, CareerPlayerId designatedIgl)`; `CareerPlayer` trägt Karriere-ID, Namen, Alter, vorhandene Attribute/Disposition und Karriere-Persönlichkeit.

- [x] `manager` einschließen, Abhängigkeiten auf `engine` und `batch` deklarieren; Regeldatei als Modulresource bündeln, ohne Engine-Builddatei zu ändern.
- [x] Tests schreiben: acht Clubs/40 Spieler akzeptiert; vier/sechs Spieler im aktiven Kader, doppelte IDs, fremder IGL, Spieler in zwei Clubs und unreferenzierte Spieler abgewiesen; Listen gegen nachträgliche Mutation geschützt.
- [x] Regeln streng lesen: Schema-Version 1, vollständige Pflichtfelder, keine stillen Defaults für unbekannte Felder; BO nur 1/3/5, vier Wochen, acht Teams, endliche Rankingparameter prüfen. Centbeträge werden mit Etappe D ergänzt; A–C enthält keine Geldfelder.
- [x] Vor Implementierung `./gradlew :manager:test --tests '*WorldStateTest' --tests '*PrototypeRulesJsonTest'` ausführen; erwartetes Rot dokumentieren.
- [x] Records, Validierungen und Loader minimal implementieren; auf bestehende `JsonParser`-/`JsonWriter`-Konventionen aufbauen.
- [x] Denselben Testbefehl grün ausführen, `:manager:javadoc` prüfen; scoped Commit `feat(manager): add prototype rules and world identities`.

**Abnahme:** Ein manuell gebauter Weltzustand ist gültig und unveränderlich; fehlerhafte Regeldateien/Kader scheitern vor Simulationsstart.

### S1.2 — Seed-basierte Weltgenerierung

**Files:** Create `M/world/{WorldGenerator,SeedDerivation}.java`; test `MT/world/{WorldGeneratorTest,SeedDerivationTest}.java`.

**Interfaces:** `WorldGenerator.generate(long seed, PrototypeRules rules) → WorldState`; `SeedDerivation.derive(long worldSeed, String domain, String entityId) → long`.

- [x] Tests schreiben: gleicher Seed erzeugt gleiche Spieler/Clubs/Reihenfolge; 8×5 aktive Spieler, je ein IGL und gültige Attribute; Änderungen einer Zufallsdomäne verändern gespeicherte Fixture-Seeds anderer Domains nicht.
- [x] Seed-Ableitung mit festem UTF-8-/Byteformat und Golden-Digest testbar spezifizieren; Generator mit genau der in §6 beschriebenen Konsumreihenfolge bauen.
- [x] Red/green: `./gradlew :manager:test --tests '*WorldGeneratorTest' --tests '*SeedDerivationTest'`.
- [x] Generator-Version in `PrototypeRules`/Laufmanifest festhalten; scoped Commit `feat(manager): generate reproducible eight-club worlds`.

**Abnahme:** Die Welt ist aus Seed und Regeln exakt neu aufbaubar. Ein anderer Seed muss nicht in einem einzelnen Attribut verschieden sein; geprüft wird die gesamte Welt über mehrere ausgewählte Seeds.

### S1.3 — Kalender, K.-o.-Baum und eingefrorene Setzung

**Files:** Create `M/tournament/{TournamentId,FixtureId,Fixture,TournamentState,TournamentPlanner}.java`, `M/season/{SeasonPhase,SeasonState}.java`; test `MT/tournament/TournamentPlannerTest.java`.

**Interfaces:** `TournamentPlanner.regular(int week, WorldState world, long seed) → TournamentState`; `TournamentPlanner.major(RankingTable weekThreeRanking, WorldState world, long seed) → TournamentState`; `TournamentState.recordWinner(FixtureId id, ClubId winner) → TournamentState`.

- [x] Tests schreiben: sieben Fixtures je Turnier; acht Teilnehmer genau einmal im Viertelfinale; jeder Gewinner erreicht genau den richtigen Folgeplatz; frühes Ausscheiden verhindert keine verbleibenden Spiele.
- [x] Reguläre Bäume durch reproduzierbare Auslosung erzeugen; Fixture-IDs aus Saison/Woche/Runde/Slot, Seeds aus stabilen Fixture-IDs ableiten. Teilnehmer späterer Runden werden erst nach Vorgängersieg aufgelöst.
- [x] Major-Snapshot-Test: Ranking 1–8 ergibt exakt die Roadmap-Paarungen; verändertes Ranking während des Majors verändert den Baum nicht; #1/#2 können bei Siegen erst im Finale zusammentreffen.
- [x] Fehlerfälle: Sieger ist kein Teilnehmer, unbekannte Fixture, Finale vor Halbfinale, doppelter widersprüchlicher Sieger — atomare Ablehnung.
- [x] Red/green: `./gradlew :manager:test --tests '*TournamentPlannerTest'`; scoped Commit `feat(manager): schedule four seeded knockout tournaments`.

**Abnahme:** Vier Turniere bilden zusammen 28 offizielle Serien. Keine parallelen Clubbelegungen oder zufallsabhängigen Abschlussreihenfolgen.

### S1.4 — Teamranking pro abgeschlossenem BO

**Files:** Create `M/ranking/{RankingEntry,RankingRules,RankingTable,RankingUpdate}.java`; test `MT/ranking/RankingTableTest.java`.

**Interfaces:** `RankingTable.initial(List<ClubId> clubs, RankingRules rules) → RankingTable`; `RankingTable.apply(FixtureId id, ClubId winner, ClubId loser) → RankingUpdate`; Update enthält neue Tabelle und beide Vorher-/Nachherwerte.

- [x] Testfall bei vorgeschlagenen Regeln: 1000 gegen 1000, A gewinnt → 1012/988; genau eine Historienzeile für das BO unabhängig von 2:0/2:1 oder Mapanzahl.
- [x] Formel implementieren: `expectedA = 1 / (1 + 10^((ratingB-ratingA)/400))`; ganzzahlige Delta-Rundung einmal mit `StrictMath.round(K * (actualA-expectedA))`, Gegenpartei erhält exakt negatives Delta. Keine separate Rundung beider Seiten.
- [x] Tests für Favorit/Außenseiter, gleiche Ratingwerte/Club-ID-Tie-Break, unbekannten Club, Selbstspiel, Duplicate-ID und Konfliktresultat schreiben.
- [x] Neue Tabelle sofort nach BO veröffentlichen; Seeding-Snapshot getrennt behalten. Tierlabel bleiben Anzeigeumfang für D–F, kein Stärkeinput; im Acht-Team-Prototyp liegen alle acht formal im S-Bereich. Diese Abweichung ist in der A–C-Abnahme festgehalten.
- [x] Red/green: `./gradlew :manager:test --tests '*RankingTableTest'`; scoped Commit `feat(manager): rank clubs once per completed series`.

**Abnahme:** Rankinghistorie zählt nach dem Monat genau 28 BO-Ereignisse; Major-Setzung benutzt die Tabelle nach genau 21 abgeschlossenen Serien.

### S1.5 — Match-Snapshot, Karrierezuordnung und Ergebnisübernahme

**Files:** Create `M/match/{ManagerMatchAdapter,PreparedMatch,CompletedSeries,MatchCompletion}.java`; test `MT/match/{ManagerMatchAdapterTest,MatchCompletionTest}.java`.

**Interfaces:** `ManagerMatchAdapter.prepare(WorldState world, Fixture fixture, Optional<ClubId> controlledClub, MatchInputs base) → PreparedMatch`; `ManagerMatchAdapter.complete(PreparedMatch prepared, MatchSession session) → CompletedSeries`; `MatchCompletion.apply(SeasonState state, PreparedMatch prepared, CompletedSeries result) → SeasonState`.

**Voraussetzung:** Roadmap-Schritt 0 ist keine erledigte Tatsache. Diese Aufgabe integriert dessen fehlenden Karriere→Match-Adapter als Voraussetzung für echte Schritt-1-Matches; kein erneutes Öffnen akzeptierter J-Gates.

- [x] Snapshot-Tests schreiben: menschlicher Club wird Team A; 10 lokale IDs bilden 10 Karriere-IDs eindeutig ab; alle sieben Map-Setups behalten Attribute/Disposition/IGL konsistent; Spawns, Rollenbesitzer, Taktikzuordnung und Objective-Schlüssel stimmen nach ID-Umschreibung.
- [x] Beim Adapter bestehende Map-/Planinhalte erhalten. Für Nicht-Spieler-Matches A/B in kanonischer Club-ID-Reihenfolge bestimmen. IGL-Profile pro Club explizit anbinden, nicht unbemerkt Demo-Profile als Clubentscheidung übernehmen.
- [x] `FullMatchSetup` und `MatchInputs.withSetup(...)` verwenden; keine laufenden `Player`-Objekte aus der Welt wiederverwenden. Geänderte Weltattribute nach Serienstart verändern den Snapshot nicht.
- [x] Ergebnis aus `session.engine()` und `MatchStatistics` lesen. Nur `isFinished()` ohne Sicherheitsabbruch, vorhandener gültiger Sieger, konsistenter Serienstand und vollständige Spielerzuordnung dürfen ein `CompletedSeries` erzeugen.
- [x] Abschluss-Tests: doppelt geliefert identisch → keine Änderung; widersprüchliche Wiederholung/staler Snapshot/fremde Fixture → Ablehnung; Abort → kein Ranking/Fortschritt. Statistik-ID-Zuordnung und Turnier-/Rankingtransaktion gemeinsam prüfen.
- [x] Red/green: `./gradlew :manager:test --tests '*ManagerMatchAdapterTest' --tests '*MatchCompletionTest'`; scoped Commit `feat(manager): adapt career rosters to official engine series`.

**Abnahme:** Zwei generierte Clubs spielen ein echtes BO mit ihrem Kader; amtliches Ergebnis ist atomar der richtigen Fixture und richtigen Spielern zugeordnet.

### S1.6 — Headless Monatslauf und Wiederholung

**Files:** Create `M/season/{SeasonCommand,SeasonCoordinator,SeasonRunner,SeasonReport}.java`, `manager/README.md`; test `MT/season/{SeasonCoordinatorTest,SeasonRunnerIntegrationTest}.java`.

**Interfaces:** `SeasonCoordinator.apply(SeasonState state, SeasonCommand command) → SeasonState`; `SeasonRunner.run(long seed, PrototypeRules rules, MatchInputs content) → SeasonReport`. Headless Einstieg über `:manager:run --args='--seed 42 --out generated/manager-step1/seed-42'` ist neu einzurichten, nicht bereits vorhandener Befehl.

- [x] Coordinator mit kontrollierten, verkürzten echten Engine-Serien testen (keine synthetischen Produktionsresultate): 21 BOs vor Major, 28 insgesamt, korrekte Phasen, veraltetes/doppeltes Weiter ohne Teilmutation.
- [x] Runner verwendet für jede Serie eine frische `MatchSession`; `advance(budget,true)` bis Abschluss, mit explizitem Sicherheitslimit und Abort-Bericht statt erfundenem Sieger.
- [x] Eine echte Serie mit Budget 1 und größerem Budget sowie aufgenommenem Replay wiederholen: Event-Hash, Sieger, Serienstand und zehn Spielerstatistiken stimmen überein.
- [x] Vollständigen frischen Monat mit echter aktiver Engine laufen lassen; separat denselben Seed/Regeln/Content wiederholen und kanonische Welt-/Ranking-/Baum-/Ergebnissignaturen vergleichen.
- [x] Ausgeben: Regeln-/Contentidentitäten, Weltseed, 28 Fixture-Seeds, Reihenfolge, Sieger/Serienstände, Event-Hashes, Replayartefakte, Rankinghistorie, Major-Seed-Snapshot und Laufkosten. Runtimewerte sind Diagnostik und nicht Teil der deterministischen Signatur.
- [x] Red/green für unit-level Coordinator: `./gradlew :manager:test --tests '*SeasonCoordinatorTest'`; echte Integration separat `./gradlew :manager:test --tests '*SeasonRunnerIntegrationTest'`.
- [x] scoped Commit `feat(manager): run reproducible four-week seasons headlessly`.

**Schritt-1-DoD:** 8 Clubs, 40 Spieler, 4 Turniere, 28 vollständige Serien, 28 Rankingereignisse, 21-BO-Major-Snapshot, echte Replay-/Pacing-Parität; keine Codeänderung in den geschützten Engine-Bereichen.

## 8. Schritt 2 — Kleinste spielbare Saison

### S2.1 — Eine Clubkasse, drei Töpfe und fällige Gehälter

**Files:** Create `M/finance/{ClubLedger,LedgerEntry,BudgetAllocation,SalaryAgreement,FinanceRules,FinanceService}.java`, `M/view/OfficeView.java`; extend `SeasonState`/`SeasonCommand`; test `MT/finance/{ClubLedgerTest,FinanceServiceTest}.java`.

**Interfaces:** `FinanceService.openWeek(SeasonState state) → SeasonState`; `FinanceService.reallocate(SeasonState state, ClubId club, BudgetAllocation requested) → SeasonState`; `OfficeView` enthält Kasse, drei Zuweisungen, offene Verpflichtungen, verfügbare Mittel und Vorschau.

- [x] Cent-Buchhaltung testen: 30.000,00 Start minus 5×1.000,00 Gehalt = 25.000,00; einmalige stabile Transaktions-ID je Saison/Woche/Spieler verhindert doppelte Gehaltszahlung.
- [x] Reallocation-Regel implementieren: nichtnegative neue Töpfe summieren sich bei solventem Club auf `cash`; keine Geldschöpfung durch Verschieben. Neue Aufteilung erzeugt keine Einnahme-/Ausgabezeile.
- [x] Zahlung belastet zuerst den vorgesehenen Topf; falls dieser nicht reicht, verbleibende Zuweisungen proportional abbauen, Restcent in fester Topfreihenfolge Transfers → Gehälter → Operations. Die proportionale Reduktion wird mit Cent-Ganzzahlen berechnet: für jeden Resttopf den Anteil abrunden, verbleibende Cent in dieser Reihenfolge abbauen, ohne einen Topf negativ zu machen. Bei negativer Kasse alle Zuweisungen null, die Differenz als Fehlbetrag zeigen. Gehalt bleibt vollständig gebucht.
- [x] Einnahmen in Clubkasse buchen und standardmäßig Operations zuweisen; vorgezogene zukünftige Verpflichtungen nur als Vorschau, nicht erneut vom Kontostand abziehen.
- [x] Tests: leerer Gehaltstopf bei insgesamt ausreichender Kasse → Zahlung und Warnung, keine Insolvenz; Gesamtkasse 1.000,00 bei 5.000,00 Gehalt → −4.000,00 und genau eine Schuldensituation. Überlauf und negative Pflichtbeträge abweisen.
- [x] Vorschau aus denselben Verbindlichkeiten ableiten wie tatsächliche Buchung; gleiche Zahlen dürfen nicht mit separaten UI-Formeln berechnet werden.
- [x] Red/green: `./gradlew :manager:test --tests '*ClubLedgerTest' --tests '*FinanceServiceTest'`; scoped Commit `feat(manager): add club cash budgets and weekly wages`.

**Abnahme:** Umverteilen verändert die Kasse nicht; Zahlung verändert sie exakt; Unterdeckung wird vor dem nächsten Match erklärt.

### S2.2 — Schuldensituation, Darlehen und Game Over

**Files:** Create `M/finance/Loan.java`; extend `FinanceService`, `SeasonCoordinator`, `SeasonCommand`; test `MT/finance/LoanDecisionTest.java`.

**Interfaces:** `FinanceService.acceptLoan(SeasonState state, ClubId club, String offerId) → SeasonState`; `SeasonCommand.AcceptLoan`/`DeclineLoan` tragen Command-ID, erwartete Revision und Offer-ID.

- [x] Tests: bei −4.000,00 und gültigem 10.000,00-Angebot → Kasse 6.000,00, separate Rückzahlungspflicht 10.500,00 in Aufnahme-Woche+4; Kredit ist Finanzierungszufluss, kein Gewinn.
- [x] Welt in `DEBT_DECISION` stoppen; Weiter/Turnierstart bei offenem Angebot ablehnen. Angebotenes Darlehen bindet Regelversion und Weltrevision.
- [x] Ablehnung durch menschlichen Club → `GAME_OVER`; kein ausreichend großes/zulässiges Angebot → Game Over mit Grund. Doppeltes Akzeptieren darf Auszahlung/Schuld nicht verdoppeln.
- [x] Rückzahlung bei Fälligkeit einmal buchen; wird die Kasse negativ, dieselbe Entscheidungskette verwenden. Offene Schulden nach Woche 4 im Abschlussbericht zeigen, auch wenn Fälligkeit erst später liegt.
- [x] **Vorschlag für AI-Clubs:** gleiche Gehalts-/Kreditregeln, automatische Annahme eines zulässigen Angebots. Nicht finanzierbare AI-Insolvenz stoppt diesen Prototyplauf mit Weltfehlerbericht; kein kostenloser Ersatzclub/erfundene Auszahlung. Der normale Startpuffer vermeidet diesen Fall im Erstmonat, die größere Welt braucht später eine eigene Insolvenzregel.
- [x] Red/green: `./gradlew :manager:test --tests '*LoanDecisionTest'`; scoped Commit `feat(manager): pause insolvent clubs for loan decisions`.

**Abnahme:** Negative Kasse bleibt sichtbar, Kredit ist eine echte Verbindlichkeit, Game Over ist terminal und nachvollziehbar.

### S2.3 — Platzierungen, Preisgeld und Nachberichte

**Files:** Create `M/view/{TournamentReport,SeasonSummary}.java`; extend `TournamentState`, `FinanceService`, `SeasonCoordinator`; test `MT/season/TournamentSettlementTest.java`.

**Interfaces:** `FinanceService.settleTournament(SeasonState state, TournamentId tournament) → SeasonState`; `TournamentReport.from(SeasonState state, TournamentId tournament, ClubId club) → TournamentReport`.

- [x] Tests: 8 Teilnehmer erhalten 1 Sieger/1 Finalist/2 Halbfinalisten/4 Viertelfinalisten; jede Platzierung passt zum tatsächlichen K.-o.-Pfad.
- [x] Abrechnung nur nach sieben abgeschlossenen BOs; offizielle Turnier-ID als einmalige Buchungsidentität verwenden. Finale zweimal abgeschlossen darf keine zweite Auszahlung erzeugen.
- [x] Preisgeld und Ranking getrennt halten: Preisgeld folgt Turnierplatzierung, Ranking den einzelnen BO-Ergebnissen. Kein Rankingbonus beim Turnierabschluss.
- [x] Report zeigt gespielte Gegner, Serien/Maps, Vorher-/Nachherranking, Preisgeld, Wochengehälter, Kredite/Schulden, Kontostand und beobachtete Spielerstatistiken. Unbewiesene Kausalbehauptungen wie „Training brachte diesen Sieg“ unterlassen.
- [x] Nach frühem Ausscheiden kann der Spieler Hintergrundfortschritt verfolgen und am Turnierende den vollständigen Bericht öffnen.
- [x] Red/green: `./gradlew :manager:test --tests '*TournamentSettlementTest'`; scoped Commit `feat(manager): settle tournament prizes and season reports`.

**Abnahme:** Summierte Club-Preisgelder entsprechen exakt dem Turnierpreisgeld; Abschlusszustand und Bericht sind wiederholbar.

### S2.4 — Vorhandene Matchansicht auf konkrete Manager-Sessions erweitern

**Files:** Create `V/MatchPane.java`, `V/MatchMode.java`; modify `V/MatchApp.java`, `viewer/build.gradle.kts`; test `VT/ManagerMatchControllerTest.java` und bestehenden Match-Desktopcheck erweitern.

**Interfaces:** `MatchPane(MatchSession session)` zeigt ausschließlich die übergebene Serie; `ManagerController.startFixture(FixtureId fixture, MatchMode mode)` erzeugt genau eine Session. `V/MatchMode.java` enthält `CONTROL`, `WATCH`, `INSTANT`.

- [x] Bestehende Anzeige/Bedienung aus `MatchApp` soweit nötig in `MatchPane` herauslösen; Standalone-App bleibt Wrapper mit ihrem bisherigen „New match“-Verhalten. Manager-Pane darf keinen neuen Demo-Matchstart oder freie Best-of-/Seedänderung anbieten.
- [x] CONTROL stoppt an den vorhandenen Team-A-Barrieren für Veto, Seitenwahl, Buy und Taktik; WATCH akzeptiert IGL/Buy/Veto-Defaults, rendert paced; INSTANT verwendet dieselben Defaults und drainiert schneller.
- [x] Test: WATCH und INSTANT bei gleichem PreparedMatch ergeben identisches Ergebnis; CONTROL mit denselben explizit akzeptierten Eingaben ebenso. Absichtliche eigene Eingriffe müssen nicht dasselbe Resultat erzeugen.
- [x] Simulation in einem einzigen Hintergrundworker je aktiver Serie; Session wird nur dort mutiert. JavaFX bekommt immutable Renderprojektionen; UI-Lesen erzeugt keine Engine-Aktionen. Keine gleichzeitige Sessionmutation durch UI/Worker.
- [x] Pause/Schließen während eines Matches hält die aktive Session und erlaubt Wiederaufnahme. Kein automatischer Sieger und kein Neustart mit anderem Seed; Restart verwirft nur noch nicht übernommene Serie und verwendet denselben Snapshot/Seed.
- [x] Replay-Wiederansehen ist Beobachtung einer bereits offiziellen Serie; Abschlusscallback bleibt deaktiviert. Originalabschluss wird nur über `MatchCompletion` verarbeitet.
- [x] Regression: Standalone `:viewer:matchDesktopSmokeCheck` und Headless-Parität für die konkrete Manager-Session. Desktopprüfungen mit echter Anzeige gesondert ausführen.
- [x] scoped Commit `refactor(viewer): embed supplied match sessions in manager flow`.

**Abnahme:** Keine versteckten Demo-Roster; die drei Modi verwenden dieselbe Engine und denselben offiziellen Abschlussweg. UI bleibt während Instant responsiv, Fortschritt und Pause sind sichtbar.

### S2.5 — Office, Kader, Wochenplan und Saisonbedienung

**Files:** Create `V/{ManagerApp,ManagerController,OfficePane,SeasonPane,RosterPane,TrainingPane,TournamentReportPane}.java`, `M/view/RosterView.java`, `M/training/{TrainingPlan,TrainingAllocation}.java`; modify `viewer/build.gradle.kts`; test `VT/ManagerControllerTest.java`, `MT/training/TrainingPlanTest.java`.

**Interfaces:** `ManagerController` besitzt Welt-/SeasonState und ruft Commands auf; die Panes besitzen keine Ranking-/Finanzregeln. `TrainingPlan(int week, List<TrainingAllocation> allocations)` wird bei Wochenfreigabe fixiert; Kategorien ATTRIBUTE, DISPOSITION, MAP_KNOWLEDGE, TACTICS, RECOVERY.

- [x] Neue Saison: Weltseed, Clubauswahl, Startkarte und deutlicher Dev-Modus-Schalter. Seed/Regeln nach Beginn nicht still ändern.
- [x] Office: Kasse, Transfers/Gehälter/Operations, gültige Umschichtung, kommende Zahlungen, negative Kasse, aktive Kredite und Darlehensdialog. Weiter ist während offener Schuldensituation gesperrt.
- [x] Kader: fünf eigene Spieler mit genauen vorhandenen Attributen; IGL/aktive Slot-Reihenfolge sind vor einem Match einstellbar und werden im Snapshot fixiert. Gegneransicht nur öffentliche Namen/Ergebnisse; keine versteckten Skills aus dem Debugger in Managerpanels anzeigen.
- [x] Trainingsplan: **Vorschlag** fünf Slots je Woche, frei auf Kategorien verteilt; Summe 0–5, keine unbekannte Map. Zunächst Planung und Historie, mit klarer Anzeige „Entwicklungswirkung folgt in Schritt 3“. Wenn bereits messbare Trainingswirkung gewünscht ist, zuerst Umfang auf Schritt 3 erweitern und dessen Mechanik entwerfen.
- [x] Kalender/Ranking/Baum: aktuelle Woche, nächste Begegnung, offizielle Rangliste und fixierte Major-Setzung. Weiter startet/verarbeitet eine Begegnung beziehungsweise den nächsten Entscheidungspunkt; menschlicher Club kann nach Ausscheiden bis zum Bericht fortfahren.
- [x] Tests: Invalid Command verändert nichts; Doppelklick startet keine zweite Session; Editieren während laufender Serie wird für den aktuellen Snapshot abgewiesen; Bericht einmal quittieren; terminale Saison/Game Over akzeptieren kein Weiter.
- [x] Dev-Geld nur bei explizitem Dev-Modus, als markierte Ledgertransaktion; Normalmodus weist denselben Command ab. UI-Einstieg `./gradlew :viewer:managerRun` neu registrieren.
- [x] Red/green: `./gradlew :manager:test --tests '*TrainingPlanTest' :viewer:test --tests '*ManagerControllerTest'`; scoped Commit `feat(viewer): add playable month and club office`.

**Abnahme:** Der Spieler erreicht Office → Vorbereitung → Match → Ranking/Turnierbericht → nächste Woche ohne externe Dateiänderungen. Dev-Zahlungen verfälschen nicht unbemerkt normale Wirtschaftsberichte.

### S2.6 — Saisonabnahme, Wirtschaftsinvarianten und gemessene Laufkosten

**Files:** Create `MT/season/PlayableSeasonIntegrationTest.java`, `VT/ManagerDesktopSmokeCheck.java`, `docs/manager/STEP-1-2-ACCEPTANCE.md`; extend `SeasonRunner`, `manager/README.md`, `docs/README.md`, `roadmap2manager.md` mit tatsächlichen Ergebnissen.

- [x] Headless vollständigen Monat durch denselben Coordinator laufen lassen: 28 Serien, 4 Titelträger, 4 Preisgeldabrechnungen, 4 Gehaltswochen, 28 Rankingereignisse; jeder Club bekommt korrekte Platzierung/Finanzbewegung.
- [x] Buchhaltungsinvarianten prüfen: Endcash = Startcash + Preisgeld + Kreditauszahlungen + markierte Dev-Zuflüsse − Gehälter − Kreditrückzahlungen; offene Schulden separat; Budgetzuweisungen erzeugen keine Kassenbewegung.
- [x] Wenige feste Seeds für echte End-to-End-Prüfung und günstige Coordinator-Tests mit synthetischen Resultaten für viele Randbedingungen verwenden. Synthetische Resultate sind Testdoubles, kein Produktionsmodell für Matchausgänge.
- [x] Drei gezielte Startkarten prüfen: sicherer Monat, Gehaltsdefizit mit rettendem Kredit, nicht finanzierbares Defizit/Game Over. Keine Behauptung langfristiger Wirtschaftsstabilität aus einem Monat.
- [x] Desktopcheck: eigener Club, Budgetverschiebung, Gehaltstopf-Warnung, Watch/Control/Instant, frühes Ausscheiden, Major-Baum, Nachbericht, Darlehen und Game Over. UI während Instant bedienen und Sessionabschluss genau einmal beobachten.
- [x] Eine frische reale 28-BO3-Saison messen: Hardware, Java, Seed, Content/Regelhashes, kalter Contentload, Serien-/Wochen-/Monatswalltime, Prozessspeicher, Artefaktumfang. Weltlogikzeit vom Engine-Matchaufwand trennen; Uhrmessungen ausschließlich außerhalb `engine`.
- [x] Replayausgabe einer abgeschlossenen Manager-Serie mit damaligem Snapshot rekonstruieren; nach späterer Weltänderung bleibt alter Replay unverändert oder wird bei fehlendem Content explizit abgewiesen.
- [x] Endprüfung `./gradlew :manager:test :viewer:test :batch:test :engine:test :manager:javadoc :viewer:javadoc`; anschließend `:viewer:managerDesktopSmokeCheck` und bestehenden Match-Desktopcheck auf echter Anzeige. Neue Desktopaufgabe muss in S2.6 registriert werden.
- [x] Im Abnahmebericht jede Anforderung mit Test/Artefakt belegen; ungetestete Plattformen, Trainingswirkung, UI-Schwächen und offene Gate-6-Abnahme separat festhalten. scoped Commit `test(manager): verify playable month and finance lifecycle`.

**Schritt-2-DoD:** Ein kompletter Monat ist bedienbar; Finanzen, Kreditentscheidung, Game Over, Major-Setzung, Ranking und Nachberichte stimmen. Alle drei Matchmodi und alte Replays verwenden unveränderte Engine-Regeln. Die frühe Trainingsplanung ist sichtbar, ihre noch fehlende Entwicklungswirkung wird ausdrücklich benannt.

## 9. Empfohlene Umsetzungsreihenfolge und Stopppunkte

| Etappe | Aufgaben | Prüfbarer Zwischenstand |
|---|---|---|
| A | S1.1–S1.2 | Gültige Welt aus Seed und Regeln |
| B | S1.3–S1.4 | Vier Turniere und korrektes Ranking mit Ergebnisfixtures |
| C | S1.5–S1.6 | Ein echter headless Monat über bestehenden Engine-Adapter |
| D | S2.1–S2.3 | Headless Monat mit Geld, Schulden, Auszahlung und Berichten |
| E | S2.4–S2.5 | Spielbare Manageroberfläche mit echter Matchansicht |
| F | S2.6 | Reproduzierte Abnahme und dokumentierte Messkosten |

**Nächster Implementierungsschritt:** Etappe D / S2.1; zuerst offene Geldregeln in §2 konkretisieren. Keine vollständige Manager-UI bauen, bevor der headless Monat über echte Serien funktioniert. Kein Hintergrund-LOD hinzufügen, bevor Kosten des tatsächlichen Monats gemessen sind.

**Stopppunkt nach Schritt 1:** Welt und Rangfolge prüfen: Gibt es plausible Unterschiede, richtige Major-Paarungen und nachvollziehbare Ergebnisse? Die technische Reproduzierbarkeit ersetzt keine Spielgefühlentscheidung.

**Stopppunkt nach Schritt 2:** Einen Monat manuell spielen. Sind Clubkasse, nächste Zahlungen und Folgen von Weiter verständlich? Welche Entscheidung vermisst der Spieler? Danach Schritt 3 konkretisieren, damit Training wirksam wird; dieser Plan entscheidet keine Wachstumskurve vorab.

## 10. Nachweis- und Dokumentationsregeln

- Tasks bleiben bis zur tatsächlichen Umsetzung unchecked; dieser Plan ist keine Completionmeldung.
- Jeder Commit umfasst nur Dateien der eigenen Aufgabe; bereits vorhandene Dokumentationsänderungen nicht pauschal mit `git add -A` aufnehmen.
- Neue Tests sollen Regeln, Zustandsübergänge, Idempotenz und Engine-Parität prüfen; keine bloßen Getter-/Implementierungsduplikate.
- Produktionsregeln werden nach Freigabe in `DECISIONS.md` begründet. Hier vorgeschlagene Zahlen bleiben bis dahin Vorschläge.
- `STEP-1-2-ACCEPTANCE.md` erhält erst während Umsetzung tatsächliche Ergebnisse; keine leeren Pass-Behauptungen oder aus älteren J-Läufen übernommenen Managerwerte.
- Roadmap 2 markiert Schritt 1/2 erst nach ihrer jeweiligen DoD als umgesetzt. Entwicklung und Training aus Schritt 3 bleiben getrennt.
