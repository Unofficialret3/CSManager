# Manager Schritt 3 — Entwicklung und Training Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reproduzierbare wöchentliche Attribut-, Dispositions- und Map-Wissensentwicklung mit konkreten Trainingsentscheidungen und sichtbaren Karriereberichten.

**Architecture:** Pure Manager-Services berechnen einen unveränderlichen Wochenabschluss aus Welt, Order, offiziellen Serien und eingefrorenen Regeln. Der Saison-Coordinator veröffentlicht ihn genau einmal; Match-Snapshots lesen nur die resultierenden Karrierewerte. Map-Wissens-Matchwirkung erhält einen getrennten, ausdrücklich freizugebenden Engine-Seam.

**Tech Stack:** Java 25, Gradle, JUnit 5, vorhandene JSON-Werkzeuge, JavaFX.

**Spec:** [Manager Schritt 3/4 Design](../specs/2026-10-11-manager-step-3-4-design.md), insbesondere §§3–6 und 9. Quellen: `roadmap2manager.md` §3, `roadmap.md` §§1.8/1.10/K+, `docs/manager/STEP-1-2-ACCEPTANCE.md`.

## Global Constraints

- Java 25; bestehendes Gradle/JUnit/JavaFX und bestehender JSON-Parser/Writer; keine neue Bibliothek oder SQLite.
- `engine` bleibt abhängigkeitsfrei. Keine Änderungen an `engine/combat`, `engine/perception` oder `engine/ai` ohne ausdrückliche Ownerfreigabe.
- Karriere-Zufall nur im Manager: `SeedDerivation`, versionierte Domains, stabile IDs; niemals den Match-RNG konsumieren.
- Entscheidung und Export in stabiler Reihenfolge; Attribute/Personality/Map-Wissen 0–100, Disposition −1 bis +1; finite Bruchteile, nur Anzeige runden.
- Atomare revisionierte Zustandsübergänge, idempotente Commands; laufende Snapshots und alte Replays unverändert.
- Keine erfundenen Produktionsmatches, Spieler, Kredite oder Einkünfte; echte Engine-Ergebnisse und bestehende Schulden-/Game-Over-Regeln.
- Vollständige öffentliche Javadoc; interne Sichtbarkeit begründen. Nur eigene Taskdateien stagen, keine vorhandene fremde Dokumentationsarbeit.
- Alle Formeln/Zahlen des verlinkten Specs sind Reviewvorschläge. Nach Freigabe versionieren; technische Tests sind keine Balance-/Gate-6-Abnahme.

## Review Focus

- Doppelte Woche oder letzter Major-Callback: kein zweiter Fortschritt; Test in Task 6.
- Veränderte Listenreihenfolge, zusätzlicher Report oder alte Replays: dieselben Karrierewerte/Eventhashes; Tests in Tasks 3 und 7.
- Alterswechsel, Nullfortschritt, 0/100 und Dispositionsziel erreicht: begrenzte finite Werte; Tests in Tasks 1, 3 und 4.
- Früh ausgeschieden, keine Menschenorder oder abgebrochene Serie: trotzdem eindeutiger Wochenabschluss, kein erfundener Praxiszuwachs; Tests in Tasks 5 und 6.
- Map-Wissen ohne Engine-Seam: UI behauptet keine Matchwirkung und Gesamtabnahme bleibt unvollständig; Tasks 8 und 10.

## Dateistruktur und Abhängigkeiten

`development/` besitzt Regeln, Fortschrittsdaten, reine Berechnung und Berichte. `training/` besitzt die Eingabe, `season/` die Veröffentlichung, `view/` nur Projektionen. Neue Dateien sind in den Tasks vollständig mit Pfaden benannt. Services sind stateless; State/Report-Typen immutable.

Reihenfolge: 1 → 2 → 3 → 4 → 5 → 6 → 7 → 8 → 9. Task 10 ist der eigenständig reviewbare 3B-Handoff; er darf keine geschützte Engineimplementierung starten. Kein Transfermarkt in Schritt 3. `absoluteWeek` startet im bestehenden Monat bei 1…4; Schritt 4 verbindet sie mit Folgesaisons. Bestehende `CareerPlayer`-Konstruktoren bleiben verwendbar; Entwicklungsmetadaten separat.

### Task 1: Versionierte Entwicklungsdaten und Altersreferenz

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentRules.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentState.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/PlayerDevelopment.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentRulesJson.java`
- Create: `data/manager/development-v1.json`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/development/DevelopmentStateTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/development/DevelopmentRulesJsonTest.java`

**Interfaces:** Produziert `DevelopmentRulesJson.read(String): DevelopmentRules`, `write(DevelopmentRules): String`, `DevelopmentState.initial(WorldState, long worldSeed, List<String> mapIds, DevelopmentRules): DevelopmentState`, `PlayerDevelopment.ageAt(int absoluteWeek): int`. `PlayerDevelopment` speichert ID, startAge/startWeek, zehn Zielwerte in Attributreihenfolge, Mapwerte in Poolreihenfolge, load und morale.

- [ ] **Step 1 — Red-Test schreiben:** `ageAt(1)=startAge`, `ageAt(52)=startAge`, `ageAt(53)=startAge+1`; alle 40 Spieler genau einmal und sieben Maps mit Wissen 50, load=0, morale=50. Gleiches Seed/Regeln produziert gleiche Zielwerte; fehlende Map, doppelte ID, NaN, falsches Feldset und unbekannte Regelversion ablehnen.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*DevelopmentStateTest' --tests '*DevelopmentRulesJsonTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Spec §4/5 in JSON-Regelversion 1 vollständig mit benannten Koeffizienten abbilden; Zielquantil mit Domain `development-target-v1`, Entity `<playerId>/<attributeKey>`. Attributreihenfolge: aim, rifling, awping, reaction, gameSense, consistency, communication, discipline, leadership, composure. `DevelopmentState` validiert World-IDs und Map-IDs; strikter JSON-Roundtrip ohne Coercion.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*DevelopmentStateTest' --tests '*DevelopmentRulesJsonTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Zielwerte niemals als garantierte Fähigkeiten anzeigen; bestehende prototype-v1.json nicht inkompatibel erweitern.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): add versioned player development state"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 2: Konkrete Ziele für die fünf Trainingsslots

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/training/TrainingTarget.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/training/WeeklyTrainingOrder.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/training/TrainingPlan.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/training/WeeklyTrainingOrderTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/training/TrainingPlanTest.java`

**Interfaces:** Produziert sealed `TrainingTarget` mit `AttributeTarget(CareerPlayerId, AttributeKey)`, `DispositionTarget(CareerPlayerId, DispositionAxis, double target)`, `MapTarget(CareerPlayerId, String mapId)`; `AttributeKey` als verschachteltes Enum in TrainingTarget. `WeeklyTrainingOrder(ClubId,int absoluteWeek,TrainingPlan,List<TrainingTarget>)`; `validate(WorldState,List<String> mapIds): void`.

- [ ] **Step 1 — Red-Test schreiben:** 3 ATTRIBUTE +1 MAP_KNOWLEDGE +1 RECOVERY ist gültig; 6 Slots, fremder Spieler, unbekannte Map, doppeltes Ziel, fehlendes Spielerziel bei gebuchter Kategorie, NaN-Disposition und TACTICS>0 ablehnen. Recovery-only/empty benötigt keine Ziele.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*WeeklyTrainingOrderTest' --tests '*TrainingPlanTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Bestehenden Kategorieplan erhalten, aber wirksame Orders verlangen genau ein Ziel je registriertem Spieler und gebuchter Zielkategorie. Legacy-Defaults nach Spec §4 zentral in `WeeklyTrainingOrder.fromLegacy(ClubId,int,TrainingPlan,WorldState,List<String>): WeeklyTrainingOrder` auflösen. Wochenlokale allocation.week muss zum lokalen Saisonkalender passen.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*WeeklyTrainingOrderTest' --tests '*TrainingPlanTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Die fünf Slots gelten je Club, nicht zusätzlich je Spieler; keine taktische Wirkung vortäuschen.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): add targeted weekly training orders"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 3: Attributentwicklung mit weichem Ziel und Altersabbau

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/AttributeDevelopment.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/AttributeChange.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/development/AttributeDevelopmentTest.java`

**Interfaces:** Produziert `AttributeDevelopment.apply(CareerPlayer,PlayerDevelopment,WeeklyTrainingOrder,int seriesPlayed,long worldSeed,DevelopmentRules,double coachFactor): List<AttributeChange>`; `AttributeChange(AttributeKey,double before,double training,double practice,double decline,double after)`. Ausgabe exakt zehn Einträge in Task-1-Reihenfolge.

- [ ] **Step 1 — Red-Test schreiben:** Mit aim=50, Alter 21, P=C=E=M=H=1, zwei Aimslots und J=1: training=0.08, eine Serie practice=0.005. u<0.2 liefert J=0. Nach Zielüberschreitung H=0.15; Alter 29 annualDecline=0.5 und weeklyDecline=0.5/52. Grenzen, Persönlichkeit 0/100, Alter 16/100 und permutierte Worldlisten prüfen.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*AttributeDevelopmentTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Formeln und RNG-Domain aus Spec §5 anwenden. u als erster `java.util.Random(SeedDerivation.derive(...)).nextDouble()`; pro Attribut lokaler Manager-RNG, keine Abhängigkeit von Schleifenverbrauch. Package-private pure Berechnung mit explizitem u für exakte Grenztests. Attribute ungezielt nur durch Praxis/Alter verändern; clamp nach Summierung.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*AttributeDevelopmentTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Assertions für double mit Toleranz 1e-12; kanonische Gesamtausgabe bleibt exakt reproduzierbar.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): calculate stochastic attribute development"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 4: Disposition, Map-Wissen, Belastung und Moral

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/PreferenceDevelopment.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentReport.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentService.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentUpdate.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/development/PreferenceDevelopmentTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/development/DevelopmentServiceTest.java`

**Interfaces:** Produziert `DevelopmentService.closeWeek(WorldState,DevelopmentState,List<WeeklyTrainingOrder>,List<CompletedSeries>,int absoluteWeek,long worldSeed,DevelopmentRules,List<CoachAssignment>): DevelopmentUpdate`; `DevelopmentUpdate(WorldState,DevelopmentState,DevelopmentReport)`. `CoachAssignment(ClubId,double quality,Optional<Category> specialty,double specialtyQuality)` als Record in `DevelopmentService`, später Vertragsprojektion aus Schritt 4.

- [ ] **Step 1 — Red-Test schreiben:** Disposition von 0 auf 0.5 bei einem Slot, A=P=C=E=M=1 und Erfolg → 0.004; u<0.25 →0. Wissen 50 mit einem Mapslot →50.2. Nur Zielmap/-achse ändern. 3 Serien +3 Attribute +1 Map +1 Recovery, load=0 →26. Keine Slots/Serien →load reduziert um25. Moral 50, zwei Siege/eine Niederlage/ein Recovery →53.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*PreferenceDevelopmentTest' --tests '*DevelopmentServiceTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Spec §5 implementieren; Worldspieler immutable ersetzen, Reports in ID-Reihenfolge. Wochenresultate explizit durch Coordinator begrenzen, Praxis auf3 Serien klemmen. Coach darf fehlen: Faktor1; doppelte Assignment ablehnen. DevelopmentState speichert erledigte absoluteWeeks und Berichte; identischen Abschluss No-op, widersprüchlichen Abschluss ablehnen (Inputdigest aus Order/Result-IDs/Regeln).
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*PreferenceDevelopmentTest' --tests '*DevelopmentServiceTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Load/Moral beeinflussen erst nächste Trainingswoche; nicht Matchattribute pauschal modifizieren.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): settle weekly development and wellbeing"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 5: Trainingsorders für Mensch und AI einfrieren

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/training/AiTrainingPlanner.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonCommand.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonCoordinator.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/training/AiTrainingPlannerTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/season/TrainingOrderLifecycleTest.java`

**Interfaces:** Produziert `AiTrainingPlanner.plan(WorldState,DevelopmentState,ClubId,int localWeek,int absoluteWeek,List<String> mapIds): WeeklyTrainingOrder`. Ergänzt `SeasonCommand.SetTrainingOrder(String id,long revision,WeeklyTrainingOrder order)`; SeasonState hält DevelopmentState, eingefrorene DevelopmentRules, Pool-IDs und Orders. Alte initial/setTraining-Aufrufe auf neutrale Defaults delegieren.

- [ ] **Step 1 — Red-Test schreiben:** AI 3/1/1; gleiche schwächste Attribute wählen Task-1-Tie-Reihenfolge, gleiche Mapwerte erste Poolmap. Menschenorder vor erster Serie editierbar, nach BeginMatch gesperrt, auch bevor ein Sieger eingetragen wurde. Headless acht Orders, human empty-default, frühes Ausscheiden verliert Order nicht.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*AiTrainingPlannerTest' --tests '*TrainingOrderLifecycleTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Orders, Trainingskader und Coachzuweisung beim ersten BeginMatch der Woche für alle Clubs einfrieren. Bestehende SetTraining-Prüfung nur auf Siegerjournal reicht nach Abbruch nicht: eigenes Freeze-Merkmal in SeasonState verwenden. Alle replace-Methoden erhalten neue Felder. Revision/Duplicate-Verhalten des Coordinators fortführen; illegale Orders ändern keine Welt.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*AiTrainingPlannerTest' --tests '*TrainingOrderLifecycleTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. UI/Reports dürfen keine erneute AI-Planung oder RNG-Nutzung auslösen.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): freeze deterministic weekly training decisions"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 6: Wochenabschluss genau einmal inklusive Major

**Files:**
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonReport.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonRunner.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/season/WeeklyDevelopmentSettlementTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/season/PlayableSeasonIntegrationTest.java`

**Interfaces:** Konsumiert Task4 `closeWeek` und Task5 Orders. Coordinator schließt Woche beim finalen offiziellen Turnierresultat atomar mit Ranking/Preisgeld ab; DevelopmentReport über `SeasonState.development()` erreichbar. Saisonrapport exportiert vier Wochenberichte kanonisch.

- [ ] **Step 1 — Red-Test schreiben:** Woche1–4 jeweils genau ein Abschluss, auch beim letzten Major; jede der40 Karrieren vier Reportzeilen. Doppel-Finish mit gleicher oder neuer Command-ID kein zusätzlicher Zuwachs. Abgebrochene Serie/ungültiger letzter Callback verändert weder Ranking, Geld noch Entwicklung. Quartierfinalaussteiger erhält Training plus nur seine echte Praxis.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*WeeklyDevelopmentSettlementTest' --tests '*PlayableSeasonIntegrationTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Neuen Zustand erst veröffentlichen, wenn sportliche, finanzielle und Entwicklungsprüfung bestanden sind. Resultatjournal nach aktueller Tournament-Fixturemenge filtern. Abschluss vor TOURNAMENT_REPORT/SEASON_FINISHED, NextWeek berechnet nie nochmals. Bestehende Constructor/replace-Aufrufer korrekt erhalten; Testdoubles bleiben im Testscope.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*WeeklyDevelopmentSettlementTest' --tests '*PlayableSeasonIntegrationTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Beide alten Saisonphasenverläufe bleiben gültig; erwartete sportliche Ergebnisse dürfen sich ab Woche2 durch neue echte Attribute ändern.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): commit development at weekly settlement"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 7: Snapshot- und Replaygrenze gegen spätere Entwicklung

**Files:**
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/match/ManagerMatchAdapter.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/match/DevelopmentSnapshotTest.java`

**Interfaces:** Verwendet bestehendes `PreparedMatch`, `ManagerMatchAdapter` und Replay APIs; keine neue Engine-Abhängigkeit. Neue Snapshots lesen CareerPlayer.attributes()/disposition() nach Wochenabschluss, keine Personality-/load-/morale-/Potentialfelder.

- [ ] **Step 1 — Red-Test schreiben:** Altes PreparedMatch vor Fortschritt sichern; nach Fortschritt unveränderte Setups, Digest und Replayeventhash. Neues Match erhält geänderte Aim/Disposition auf allen sieben Maps in identischer Slotreihenfolge. WATCH und INSTANT identische akzeptierte Inputs/Seed → gleicher Eventhash. Zusätzlicher Reportaufruf verändert Ergebnis nicht.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*DevelopmentSnapshotTest' --tests '*ManagerMatchAdapterTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Nur erforderliche Adapteranpassungen; falls vorhandene Immutable-Kopien genügen, ausschließlich aussagekräftige Integrationstests hinzufügen. Keine Engine-RNG-/AI-/Combatänderung. Kleines echtes BO für Replayprüfung verwenden; Snapshot-Lifecycletests ohne viele volle Monate.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*DevelopmentSnapshotTest' --tests '*ManagerMatchAdapterTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Alte Replays werden mit damaligem Setup wiederholt, niemals aus aktuellem WorldState rekonstruiert.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "test(manager): preserve replay inputs across development"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 8: Trainingsoberfläche und verständliche Verlaufssicht

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/DevelopmentView.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/TrainingPane.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/RosterPane.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ManagerController.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/RosterView.java`
- Test: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/TrainingDevelopmentControllerTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/view/DevelopmentViewTest.java`

**Interfaces:** Produziert `DevelopmentView.of(SeasonState,ClubId): DevelopmentView`; Controller `setTrainingOrder(WeeklyTrainingOrder): void`. View liefert eigene exakte Vorher/Nachherwerte, Gründe, Ziel, load/morale und Mapseam-Status. Fremddaten niemals über eigenen RosterView-Ausweg anzeigen.

- [ ] **Step 1 — Red-Test schreiben:** Fünf Slots mit konkretem Ziel bedienbar; validierter Reject sichtbar, nach Freeze deaktiviert. Nullfortschritt bleibt sichtbare0, Training/Praxis/Abbau unterscheiden sich. NaN/100-Randanzeigen, früh ausgeschiedener Spieler und Woche4-Report. Hinweis auf nicht aktivierte Map-Matchwirkung und fehlende Taktikentwicklung.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*DevelopmentViewTest' :viewer:test --tests '*TrainingDevelopmentControllerTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Vorhandene TrainingPane erweitern statt zweites Menü. Legacy-Plananzeigen weiter lesbar, neue Eingabe verwendet nur wirksame Kategorien; TACTICS deaktiviert/begründet. Roster zeigt wochen-/saisonbezogene Entwicklung. Projektionen rein lesend, UI rundet und erhält intern volle Präzision.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*DevelopmentViewTest' :viewer:test --tests '*TrainingDevelopmentControllerTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Manueller Desktopablauf wird in Task9 nachgewiesen; Controller-Tests allein belegen keine reale Anzeige.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(viewer): expose targeted training and development history"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 9: Langzeitentwicklung, reale Saison und Teilabnahme 3A

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentRunner.java`
- Create: `manager/src/test/java/io/github/unofficialret3/cssim/manager/development/DevelopmentLongRunTest.java`
- Create: `docs/manager/STEP-3-ACCEPTANCE.md`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonRunner.java`
- Modify: `manager/README.md`
- Modify: `docs/README.md`
- Modify: `roadmap2manager.md`
- Test: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/ManagerDesktopSmokeCheck.java`

**Interfaces:** Produziert CLI `DevelopmentRunner --seeds 7,42,99 --weeks 520 --out <path>`; reine Entwicklungswelt, keine erfundenen Matchsiege. Für Praxisvergleich explizit markierte Testprofile0/1/3 Serien, keine Produktionsfixture. Runner exportiert Regelhash, Alters-/Attribut-/Disposition-/Map-Verläufe und Nullfortschritte.

- [ ] **Step 1 — Red-Test schreiben:** 520 Wochen: gleiche Eingabe gleiche Bytes, Geburtstag alle52 Wochen, keine NaN/Rangeverletzung, weicher Zielverlauf und Abbau sichtbar. Kontrollpaare: gleiche Spieler/Seed, andere Trainings-/Personality-/Coachentscheidungen; keine Garantie für individuellen Wochenzuwachs. Hard-cap nur als benannte Vergleichsvariante im Harness.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*DevelopmentLongRunTest' :manager:javadoc :viewer:test`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Harness mit den tatsächlichen pure Services ausführen; echte vollständige 28-BO3-Saison Seed42 über SeasonRunner messen und Replayprüfung dokumentieren. Prüfen mit `./gradlew test :manager:javadoc :viewer:javadoc`; dann `./gradlew :viewer:managerDesktopSmokeCheck` auf echter Anzeige. Rohdaten unter generated/manager-step-3/, versionierter Bericht nur reale Befunde.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*DevelopmentLongRunTest' :manager:javadoc :viewer:test`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Keine Timing-/Laufzeitwerte aus alter Abnahme übernehmen. Im Bericht 3A technisch bestanden und 3B offen unterscheiden; keine vollständige K-Abnahme.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "test(manager): verify weekly and long-term development"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 10: Map-Wissens-Seam auditieren und 3B konkret vorbereiten

**Files:**
- Create: `docs/superpowers/specs/2026-10-11-map-knowledge-engine-seam-design.md`
- Create: `docs/superpowers/plans/2026-10-11-map-knowledge-engine-seam.md`

**Interfaces:** Ergebnis ist ein eigener Spec/Plan mit geprüften exakten Engine-Call-Sites; Eingang mapId + playerId + neutral knowledge50. Dieser Task produziert noch keine produktive Engine-API.

- [ ] **Step 1 — Red-Test schreiben:** Als Auditnachweis die tatsächlichen Inferenz-, Timing-, Utility- und Replaywege auflisten. Prüfkriterien: Default50 erhält alte Hashes; 0/100 wirken nur auf freigegebene Wissensmechaniken; alte Replayversionen rekonstruieren Default50; fehlende Map-ID wird abgewiesen. Vollständige Mechanikformeln erst aus dem konkreten Audit ableiten.
- [ ] **Step 2 — Red bestätigen:** `rg -n 'infer|inference|timing|lineup|precision|gameSense' engine/src/main/java/io/github/unofficialret3/cssim/engine`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Read-only Audit, kein TDD-Pass behaupten. Eigenen Ansatz und konkrete Reviewfläche mit Tests/Signaturen dokumentieren. Geschützte Dateien benennen; Ownerfreigabe der geschriebenen 3B-Spezifikation einholen, bevor ein Engine-Implementierer startet. Ändert der Seam geschützte Bereiche nicht, dies mit tatsächlichen Call-Sites belegen.
- [ ] **Step 4 — Green bestätigen:** `rg -n 'infer|inference|timing|lineup|precision|gameSense' engine/src/main/java/io/github/unofficialret3/cssim/engine`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Dieser Dokumentationstask nutzt anstelle Red/Green eine Vollständigkeitsprüfung des Audits; rg-Ergebnisse sind keine Featuretests. Schritt3-Gesamtabnahme erst nach separat freigegebenem, umgesetztem und verifiziertem 3B.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "docs(manager): specify gated map knowledge engine seam"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

## Definition of Done und Fortsetzung

**3A:** Alle neun Implementierungsaufgaben reviewt, jede Wochenentscheidung genau einmal wirksam, vier Wochenreports, echte Snapshot-/Replayprüfung und Entwicklungslanglauf dokumentiert. **Schritt 3 vollständig:** zusätzlich der in Task10 spezifizierte/freigegebene 3B-Seam implementiert, geprüft und menschlich bewertet. Die Planung darf diese offene Enginefreigabe nicht stillschweigend aushebeln.

Schritt4 kann auf 3A aufbauen, solange alle Oberflächen die noch fehlende Map-Matchwirkung benennen. Map-Wissen ist dann bereits Karriere-/Transferinformation; keinen behaupteten Winrategewinn ableiten. Für Formeln, Curve-Fit und Spielgefühl die Reviewvorschläge aus dem Spec prüfen, bevor sie als Regeln eingefroren werden.

## SDD-Handoff

Der Nutzer hat **superpowers:subagent-driven-development** als Methode gewählt. Vor Produktcode den geschriebenen Plan reviewen lassen; danach im isolierten Worktree ausführen. Keine erneute Methodenwahl erforderlich.

1. Aktuellen Checkout und existierende Implementierung prüfen; insbesondere Schritt 2 nicht wegen veralteter Roadmapzeilen wiederholen. Dokumentationsänderungen des Nutzers erhalten.
2. `superpowers:using-git-worktrees` verwenden. Zum Umsetzungsstart die SDD-Skripte aus dem installierten Skillverzeichnis benutzen: `bash scripts/sdd-workspace <PLAN_FILE>`, dort `progress.md` mit diesem Planpfad anlegen bzw. vorhandenen Ledger fortsetzen.
3. Tasknummern sind lokal zu diesem Plan. Je Task `BASE=git rev-parse HEAD` erfassen und `bash scripts/task-brief <PLAN_FILE> <N>` ausführen. Implementierer erhält Briefpfad, Global Constraints, nötige Interfaces und Reportpfad; `fork_turns: none`, keine Worker-Unteragenten.
4. Ein Implementierer zur Zeit. Danach `bash scripts/review-package <PLAN_FILE> <BASE> <HEAD>`; unabhängiger Taskreviewer prüft Spec-Erfüllung und Codequalität. Beide Verdicts im Ledger festhalten, relevante Fixes vor Folgetask reviewen.
5. Status, Tests, Commitrange, offene Minors und `Ruling:`-Entscheidungen im Ledger erhalten. Kein abhängiger Task vor akzeptierten Interfaces; Fixloop gemäß SDD, keine parallelen konkurrierenden Implementierer.
6. Nach allen freigegebenen Tasks Gesamtbranchreview, frische angemessene Verifikation und `superpowers:finishing-a-development-branch`. Merge/Push ist kein Bestandteil dieses Planungsauftrags.

**Planungsstand:** Alle Aufgaben sind offen. Die hier genannten Befehle sind zukünftige Nachweise, keine bereits ausgeführten Tests.

