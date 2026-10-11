# Manager Schritt 4 — Verträge, Free Agents und Transfers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Über mehrere Saisons gültige Kader, wirksame Vertragsenden und bezahlbare Free-Agent-/Clubtransfers unter gleichen Regeln für Mensch und AI.

**Architecture:** Ein CareerState führt Kalender, Entwicklung, Vertragsmarkt und archivierte Saisons zusammen, während SeasonCoordinator weiterhin offizielle Serien verbucht. Verträge sind die einzige Gehaltsquelle; Finance bekommt berechnete Verpflichtungen. Angebote werden gegen Revision, Eigentum und gemeinsame Liquiditätsvorschau atomar umgesetzt; der Matchadapter erhält weiter genau fünf aktive Spieler.

**Tech Stack:** Java 25, Gradle, JUnit 5, vorhandener JSON-Parser/Writer, JavaFX; keine Persistenz-/Frameworkmigration.

**Spec:** [Manager Schritt 3/4 Design](../specs/2026-10-11-manager-step-3-4-design.md), insbesondere §§3 und 7–9. Voraussetzung: [Schritt3A-Plan](2026-10-11-manager-step-3-development-training.md), Tasks1–9, oder nachweislich gleichwertige akzeptierte Interfaces. Die Map-Matchwirkung aus3B ist separat freizugeben und kein Vorwand für einen Flat-Bonus im Transferadapter.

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

- Neue Saison mit wiederholter lokaler Woche/Fixture-ID: keine doppelte Lohnbuchung oder verlorene Kreditfälligkeit; Tasks1/3.
- Ablauf eines aktiven Starters/IGL und unbesetzter Kader: kein illegales Match und kein geschenkter Ersatz; Tasks2/3/7.
- Zwei Clubs bieten auf denselben Spieler, Doppelaccept oder veraltete Revision: höchstens ein Arbeitgeber und höchstens eine Zahlung; Tasks4/5.
- Zahlungs-/Kaderfehler nach Verkäuferaccept: beide Clubs, Verträge und Ledger bleiben atomar unverändert; Task5.
- Fremde Spielerberichte und AI-Vergleich: keine exakten verdeckten Werte/Potentiale und keine abweichenden Budgetregeln; Tasks6/9.

## Dateistruktur und Abhängigkeiten

`career/` besitzt saisonübergreifende Uhr/Koordination; `contracts/` Vertrags-/Gehaltsquelle; `transfer/` Offers und Marktentscheidungen; `world/` Identität/Kader/Free Agents; `finance/` allein das Geld; `view/` reine Anzeige. In diesem Plan verwendete bestehende Development-Typen stammen aus Schritt3A. Neue Dateien sind pro Task mit vollen Pfaden aufgeführt.

Reihenfolge: 1 → 2 → 3 → 4 → 5 → 6 → 7 → 8 → 9 → 10. Tasks teilen World/Coordinator; keine parallelen Implementierer. Task1 liefert zunächst saisonübergreifende Zeit ohne Transfers, Task2 die strukturelle Kaderfähigkeit, Task3 echte Vertragsenden. Vor Task3 ist der allgemeine Markthandel noch nicht produktiv aktiv. Bestehender einmonatiger CLI-/UI-Einstieg bleibt über einen CareerState für Saison1 nutzbar.

### Task 1: Absolute Karrierezeit und fortgesetzte Vierwochen-Saisons

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerClock.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerState.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCoordinator.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCommand.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/tournament/TournamentPlanner.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/FinanceService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/LedgerEntry.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/Loan.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonRunner.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/career/CareerClockTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/career/SeasonRolloverTest.java`

**Interfaces:** Produziert `CareerClock(int seasonIndex,int weekInSeason,int absoluteWeek)`, `CareerState.initial(long,PrototypeRules,Optional<ClubId>,DevelopmentRules,List<String>): CareerState`, `CareerCoordinator.apply(CareerState,CareerCommand): CareerState`. `CareerCommand.ApplySeason(String id,long revision,SeasonCommand)` und `StartNextSeason(String id,long revision)`; CareerState enthält aktuelle Saison/Uhr und `List<SeasonReport>`-Archiv. SeasonState ergänzt seasonIndex/absoluteWeek; bestehende initial-Aufrufe delegieren auf(1,1,1).

- [ ] **Step 1 — Red-Test schreiben:** Saison 1 Woche 4 → Transferfenster → Saison 2 Woche 1/absoluteWeek 5. Geburtstag erst in absoluteWeek 53. Ein Kredit mit Fälligkeit 6 wird in Saison 2 Woche 2 genau einmal bezahlt. Erste Saison behält Seeds/IDs; Folge-IDs sind eindeutig. Ranking, Kasse, Schulden und Entwicklung bleiben erhalten. Game Over, offene Kreditentscheidung und laufende Serie blockieren den Rollover.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*CareerClockTest' --tests '*SeasonRolloverTest' --tests '*FinanceServiceTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Karrierephase zunächst IN_SEASON, TRANSFER_WINDOW, GAME_OVER. Revision ist die SeasonState-Revision und läuft beim Rollover monoton weiter; Archive sind immutable. Lokale Wochen für UI/Turnierformat, absolute Wochen für Verpflichtungen/Entwicklung. Folgefixture/-turnier mit `s<seasonIndex>/` prefixen; Seed-Domain `season-calendar-v1`, Entity seasonIndex. Saison 1 unverändert. Rollover nutzt dieselbe Clubwelt; der bestehende separate Monats-Testmodus darf neue Testwelten generieren.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*CareerClockTest' --tests '*SeasonRolloverTest' --tests '*FinanceServiceTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Finanzierte Testkarte ausdrücklich benennen; aus tatsächlichem Monatsbudget keine dauerhafte Solvenz ableiten.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): retain career state across prototype seasons"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 2: Bank, Free Agents und stabile Eigentumsinvarianten

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/world/RosterService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/world/Club.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/world/WorldState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/match/ManagerMatchAdapter.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonCoordinator.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/world/RosterOwnershipTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/match/BenchSnapshotTest.java`

**Interfaces:** Club ergänzt `List<CareerPlayerId> registeredRoster`, bestehender Konstruktor delegiert mit activeRoster als Registry. Produziert `RosterService.setActive(WorldState,ClubId,List<CareerPlayerId>,CareerPlayerId): WorldState`, `register(WorldState,ClubId,CareerPlayerId): WorldState`, `release(WorldState,ClubId,CareerPlayerId): WorldState`; `WorldState.ownerOf(CareerPlayerId): Optional<ClubId>`.

- [ ] **Step 1 — Red-Test schreiben:** Acht Clubs und mindestens 40 bekannte Spieler; fünf aktive Auswahlplätze je Club, höchstens sieben registrierte Spieler (bei Kaderreparatur auch weniger als fünf). Jeder registrierte Spieler gehört höchstens einem Club. Zwölf Free Agents sind gültig. Unbekannte/doppelte IDs und ein achter Registrant werden abgewiesen. Bankspieler erhalten keine Matchslots. Eine noch unberechtigte aktive Auswahl blockiert den Matchstart.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*RosterOwnershipTest' --tests '*BenchSnapshotTest' --tests '*WorldStateTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Strenge 40-Spieler-Grenze lösen, IDs und Registrierung weiterhin validieren. `registeredRoster` ist Eigentumsquelle und darf in der Reparaturphase 0…7 Spieler enthalten. `activeRoster` bleibt Auswahl von fünf bekannten IDs; nach Ablauf darf sie vorübergehend unberechtigte Plätze enthalten. Vor Matchstart müssen alle fünf registriert und vertragsberechtigt sein. `withClub` erhält Registrierungsmenge; echte Wechsel laufen über RosterService. Release eines aktiven Spielers nur nach Ersatz; Ablaufservice in Task 3 besitzt den gesonderten Reparaturpfad. Keine Hash-Iteration.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*RosterOwnershipTest' --tests '*BenchSnapshotTest' --tests '*WorldStateTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Jede Karriere genau einmal im zentralen Register; Verkauf und Ablauf duplizieren/löschen keine historische Identität.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): support registered rosters and free agency"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 3: Spielerverträge als einzige Gehaltsquelle und echte Abläufe

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/PlayerContract.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/ContractState.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/ContractService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCommand.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/FinanceService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/FinanceState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/SalaryAgreement.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonCoordinator.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/contracts/ContractLifecycleTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/contracts/ContractFinanceTest.java`

**Interfaces:** Produziert `PlayerContract(String id,CareerPlayerId player,ClubId club,int startWeek,int endWeek,long weeklyCents)`, `ContractState.fromLegacy(FinanceState): ContractState`, `ContractService.salaries(ContractState,int absoluteWeek): List<SalaryAgreement>`, `expire(ContractState,int absoluteWeek): ContractState`, `eligible(ContractState,ClubId,CareerPlayerId,int): boolean`. Ergänzt Karrierephase ROSTER_DECISION und `SetActiveRoster(String id,long revision,ClubId club,List<CareerPlayerId> order,CareerPlayerId igl)`. Ablaufresultat und Registrierungsentfernung werden gemeinsam durch CareerCoordinator veröffentlicht.

- [ ] **Step 1 — Red-Test schreiben:** Legacy-Lohn wird Vertrag [1,5): Woche 4 zahlen, Woche 5 nicht. Anschluss [5,13) ohne Überlappung. endWeek<=startWeek, Lohn<=0 und zwei aktive Arbeitgeber ablehnen. Office und Buchung nutzen dieselbe Gehaltsprojektion. Ablauf ist idempotent. Starter/IGL ohne Vertrag blockiert Match; Bankeigentum reicht nicht. Warnung zwei Wochen vor Ablauf.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*ContractLifecycleTest' --tests '*ContractFinanceTest' --tests '*LoanDecisionTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Verträge vor Wochenpflichten prüfen. Ablauf entfernt Registrierung; die bekannte aktive Auswahl bleibt als sichtbar zu ersetzender Platz erhalten. Neue CareerState ist ROSTER_DECISION, bis Matchberechtigung wieder stimmt. FinanceState.salaries ist ausschließlich Vertragsprojektion und wird vor openWeek aktualisiert. Alle Clubgehälter und Kredite werden dennoch am Wochenbeginn gebucht; Kaderentscheidung hebt keine Zahlungsfrist auf. Offene Debt/Game-Over-Entscheidung hat Vorrang vor Kaderentscheidung. SetActiveRoster und Marktreparaturen sind in ROSTER_DECISION erlaubt; Matches gesperrt.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*ContractLifecycleTest' --tests '*ContractFinanceTest' --tests '*LoanDecisionTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Keine doppelte feste SalaryAgreement im selben Zeitraum; fällige Löhne durch die vorhandene Schuldregel.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): settle contract expiry and wages"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 4: Free-Agent-Angebote, Konkurrenz und gemeinsame Liquiditätsreserve

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/TransferRules.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/TransferRulesJson.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/ContractOffer.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/TransferState.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/OfferService.java`
- Create: `data/manager/transfers-v1.json`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCommand.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/FinanceService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/OfficeView.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/transfer/FreeAgentOfferTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/transfer/OfferAffordabilityTest.java`

**Interfaces:** Produziert `ContractOffer(String id,ClubId buyer,CareerPlayerId player,long weeklyCents,int durationWeeks,Optional<ClubId> seller,long feeCents,int submittedWeek,int expiresWeek,long revision)`; `OfferService.minimumWeeklyCents(CareerPlayer): long`, `reserve(CareerState,ClubId,int throughWeek): long`, `resolve(CareerState,int absoluteWeek): CareerState`. Commands `SubmitOffer(String id,long revision,ContractOffer offer)`, `WithdrawOffer(String id,long revision,String offerId)` und `ResolveOffers(String id,long revision)`; `TransferRulesJson.read/write` strikte versionierte Karte.

- [ ] **Step 1 — Red-Test schreiben:** MeanSkills 60/Ambition 50 ergibt 135000 Cent Mindestlohn. Dauer 4 gültig, 3/53 ungültig. Free-Agent-Ablöse ungleich 0 ablehnen. Ein neuer Vertrag zwischen Serien bucht den aktuellen noch unbezahlten Wochenlohn einmal; im Transferfenster beginnt er in der Folgewoche. Verlängerung beginnt am bisherigen endWeek. Zwei Angebote nach Lohn absteigend, Dauer absteigend, Club-ID aufsteigend entscheiden. Reserve-/Cashmangel, Overflow, abgelaufenes Angebot oder veralteter Command ändern nichts. Ein Offer mit alter Einreichrevision bleibt nach legalen anderen Commands bei unveränderten Bedingungen gültig. Doppelannahme erzeugt keinen zweiten Vertrag.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*FreeAgentOfferTest' --tests '*OfferAffordabilityTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Spec §8 als strikte Transferregelkarte v1 einfrieren: Defaultdauer 8, Range 4…52, Reservehorizont 4, Free-Agent-Pool 12, Prospects 4. Ablauf submittedWeek+1 exklusiv. Im Fenster expliziter ResolveOffers-Command ohne Zeitfortschritt; außerhalb vor nächstem openWeek. Offers vor Resolve editier-/zurückziehbar. Reserve aus sämtlichen wirksamen und zugesagten Folgeverträgen plus Krediten bis throughWeek; gebuchte Löhne nicht erneut zählen. Künftige Einnahmen zählen nicht als Cash. Eigentum und Vertragslage beim Commit erneut prüfen. Einreichrevision des Offers ist Provenienz, aktuelle Commandrevision ist die Stale-Prüfung. Offers dürfen nach zwischenzeitlich legalen Commands aufgelöst werden. Laufzeit/Startwoche und sofort fälligen ungezahlten Wochenlohn nach Spec §8 berechnen; Ledger-ID enthält contractId/absoluteWeek. Free-Agent-Pool muss vor erster produktiver Marktaktivierung aus Task 7 vorhanden sein; Task 4 testet mit expliziten Free-Agent-Fixtures.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*FreeAgentOfferTest' --tests '*OfferAffordabilityTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Offers sind vor Annahme keine Verträge oder Zahlungen; Vorschau und Acceptance nutzen dieselbe Reservelogik.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): resolve affordable free agent offers"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 5: Clubtransfer mit beidseitiger Zustimmung und atomarem Ledger

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/TransferService.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/TransferAgreement.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCommand.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/TransferState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/LedgerEntry.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/FinanceService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/world/RosterService.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/transfer/ClubTransferTest.java`

**Interfaces:** Produziert `TransferAgreement(ContractOffer offer,boolean sellerAccepted,boolean playerAccepted)`; `TransferService.commit(CareerState,String offerId): CareerState`. Commands `AcceptSale(String id,long revision,String offerId)`, `AcceptPlayerTerms(String id,long revision,String offerId)` und `CompleteTransfer(String id,long revision,String offerId)`; Ledger.Kind erweitert umTRANSFER_OUT/TRANSFER_IN. Verkäuferpost und Käuferpost teilen Offer-ID mit verschiedenen Club-Keys.

- [ ] **Step 1 — Red-Test schreiben:** Ablöse 100000 Cent: Käufercash −100000, Verkäufercash +100000, Weltcashsumme gleich. Bankplatz, Vertragswechsel und Geld gemeinsam. Verkäuferaccept allein verändert kein Eigentum/Geld. Fünf Starter beim Verkäufer ohne Ersatz → Reject. Geänderte Kasse, Kader, Arbeitgeber oder Revision nach Accept sowie laufendes Match und zweiter Käufer führen zu keiner Teilmutation. Doppelcommit ist No-op.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*ClubTransferTest' --tests '*OfferAffordabilityTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Nur im TRANSFER_WINDOW ohne aktive Serie oder Schuldentscheidung. Vor Veröffentlichung World/Contracts/Finance/Development-Assoziationen vollständig validieren. Käuferlimit 7, Reserve aus Task 4 und Mindestbedingungen erneut prüfen. Verkäufer ersetzt Starter/IGL vor Commit. Keine automatische Finanzierung. Alte Lohnbuchungen/Snapshots bleiben historisch; neuer Vertrag im Transferfenster ab noch ungeöffneter Folgewoche. Keine Agentgebühr, Signingfee oder Weiterverkaufsklausel.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*ClubTransferTest' --tests '*OfferAffordabilityTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Geld genau einmal verschieben; Free Agents und Verlängerungen lösen keine Ablöse aus.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): atomically settle club transfers"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 6: Sichtbare Fremdschätzungen und AI-Kaderpflege unter denselben Regeln

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/PlayerEstimate.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/AiRosterPlanner.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/transfer/OfferService.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/transfer/AiRosterPlannerTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/view/PlayerEstimateTest.java`

**Interfaces:** Produziert `PlayerEstimate.of(CareerPlayer): PlayerEstimate` mit zehn Intervallen ±10, an 0/100 geklemmt, und ohne Potential. `AiRosterPlanner.plan(CareerState,ClubId): List<CareerCommand>`. Fremdkandidaten durch Estimate vergleichen, eigene Entwicklung/Skills exakt; keine Engine-Matchausgänge vorhersagen.

- [ ] **Step 1 — Red-Test schreiben:** Skill 5 zeigt [0,15], Skill 95 zeigt [85,100]. View exportiert weder tatsächliche Fremdskills noch Potential. Auswahl ist reproduzierbar: auslaufende Starter/IGL, fehlende Plätze, dann höchstens eine Verbesserung pro Club/Fenster. Finance-Rejects gelten wie beim Menschen. Nicht bezahlbarer IGL-Ersatz meldet Diagnosefehler. Banklimit, Gegenangebote und Club-ID-Ties prüfen.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*AiRosterPlannerTest' --tests '*PlayerEstimateTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** AI-Commands über CareerCoordinator führen. Kandidatenschlüssel aus Spec §8; pro Runde erst Clubangebote in stabiler Reihenfolge sammeln, dann gemeinsam auflösen, danach Aufstellungen prüfen. Verlängerung verwendet gleichen Club und Anschluss an endWeek. Eigenen Rollen-/IGL-/Mapbedarf dokumentieren; Fremdskills nur aus PlayerEstimate, unbekannte Mapwerte nicht enthüllen. Ambition/Mindestlohn liest ausschließlich der private Spielerentscheidungspfad in OfferService. Unfinanzierbare Welt meldet Club/Woche/Verpflichtungen reproduzierbar.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*AiRosterPlannerTest' --tests '*PlayerEstimateTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Keine Sternskala, Scoutjobs oder Preisbalance nebenbei implementieren; diese Designs bleiben separat.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): maintain ai rosters with shared market rules"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 7: Neue Prospects, Marktaustritt und historisch stabile Karrieren

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/world/ProspectGenerator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/world/WorldGenerator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/world/WorldState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentState.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/world/ProspectLifecycleTest.java`

**Interfaces:** Produziert `ProspectGenerator.generate(long worldSeed,int seasonIndex,int count): List<CareerPlayer>`; IDs `prospect-s<seasonIndex>-<index>`, Domain `prospect-v1`. Initiale FA-IDs `free-agent-<index>` mit Domain `free-agent-v1`. CareerState ergänzt archivierte Austritts-IDs/Gründe und freeSinceWeek-Metadaten; DevelopmentState behält alle historischen Karriere-IDs.

- [ ] **Step 1 — Red-Test schreiben:** Zwölf initiale Free Agents, vier neue Spieler je Fenster, Alter 16…20; Repeat erzeugt keine doppelte ID. Vierzigjähriger tritt nur im Fenster aus; aktiver IGL-Austritt öffnet Kaderentscheidung. Nach 52 ununterbrochen vertragslosen Wochen Marktaustritt; neuer Vertrag setzt Freizeituhr zurück. Alte Statlines/Replays behalten ihre ID; neuer Prospect bekommt genau einen Development-Eintrag.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*ProspectLifecycleTest' --tests '*WorldGeneratorTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Bestehende Club-/40-Spieler-Generation für Saison 1 beibehalten. Neue Spieler mit versionierten Domains anhängen und Task-1-Uhr für Alter verwenden. Das zentrale World-Spielerregister behält auch historische IDs; CareerState archiviert ausgeschiedene IDs und Austrittsgründe, keine zweite CareerPlayer-Kopie. Markt/Training filtern ausgeschiedene IDs. Free-Agent-Marktaustritt nur ohne Vertrag; Retirement beendet Vertrag und Registrierung, aktive Auswahl erfordert Ersatz. Alte Replays verwenden ausschließlich FrozenSetup.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*ProspectLifecycleTest' --tests '*WorldGeneratorTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Keine Garantie langfristiger Solvenz aus der Nachwuchsregel ableiten.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): generate and retire career prospects"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 8: Coachverträge an Training und Lohnquelle anschließen

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/WageObligation.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/CoachContract.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/CoachCandidate.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/StaffService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/ContractState.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/contracts/ContractService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCommand.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/career/CareerCoordinator.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/finance/FinanceService.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/development/DevelopmentService.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/contracts/CoachContractTest.java`

**Interfaces:** Produziert `WageObligation(String payeeId,ClubId club,long weeklyCents)` in `contracts/WageObligation.java`, `CoachCandidate(String id,double quality,Category specialty,double specialtyQuality,long minimumWeeklyCents)`, `CoachContract(String id,ClubId club,String coachId,int startWeek,int endWeek,long weeklyCents)`; `StaffService.assignments(ContractState,int): List<DevelopmentService.CoachAssignment>`. Commands SignCoach/ReleaseCoach. Gehaltsprojektion erweitert um Staff-Lohnpflichten mit Coach-ID statt einer falschen CareerPlayerId.

- [ ] **Step 1 — Red-Test schreiben:** Ohne Coach C=1; Qualität 100/Spezialität 100 passend C=1.3, unpassend C=1.2. Höchstens ein Coach je Club und ein Arbeitgeber je Coach. Ablauf, Lohnbuchung, Kreditentscheidung und Reserve gelten wie bei Spielern. Kein Bonus ohne wirksamen bezahlten Vertrag. Ersatz/Release nur an legaler Grenze.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*CoachContractTest' --tests '*DevelopmentServiceTest' --tests '*ContractFinanceTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Vier reproduzierbare Coachkandidaten: Qualität 25/50/75/100; Spezialität ATTRIBUTE/DISPOSITION/MAP_KNOWLEDGE/ATTRIBUTE, Spezialitätsqualität jeweils 50; Mindestwochenlohn 50000/75000/100000/125000 Cent. Laufzeit 4…52. Gehälter über neutralen `WageObligation(String payeeId,ClubId club,long weeklyCents)` projizieren, SalaryAgreement nicht mit falscher Spieler-ID befüllen. `ContractService.wages(ContractState,int absoluteWeek): List<WageObligation>` ergänzt Spielerprojektion, Finance verwendet nur diese vollständige Liste. Release beendet zukünftige Pflichten sofort, gebuchte Woche ohne Refund; v1 ohne Abfindung offen anzeigen.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*CoachContractTest' --tests '*DevelopmentServiceTest' --tests '*ContractFinanceTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Coachdefaults sind Vorschläge im Spec; keine zusätzliche Balance durch Implementierer. Scout, Analyst und HQ bleiben später.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(manager): apply paid coach contracts to training"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 9: Verträge, Markt, Vorschau und Transferfenster bedienbar machen

**Files:**
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/ContractView.java`
- Create: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/TransferView.java`
- Create: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/TransferPane.java`
- Create: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ContractPane.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ManagerApp.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/ManagerController.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/RosterPane.java`
- Modify: `viewer/src/main/java/io/github/unofficialret3/cssim/viewer/OfficePane.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/RosterView.java`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/view/OfficeView.java`
- Test: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/TransferControllerTest.java`
- Test: `manager/src/test/java/io/github/unofficialret3/cssim/manager/view/TransferViewTest.java`

**Interfaces:** Produziert `ContractView.of(CareerState,ClubId): ContractView`, `TransferView.of(CareerState,ClubId): TransferView`. ManagerController besitzt CareerState und `career(): CareerState`; bisheriges `state()` projiziert laufende SeasonState. UI-Aktionen entsprechen CareerCommands; keine autonomen UI-Buchungen.

- [ ] **Step 1 — Red-Test schreiben:** Ablaufwarnung zwei Wochen vorher, Free-Agent-Angebot mit Budgetprüfung, neuer Spieler zunächst Bank, dann aktive Slots/IGL wählen. Verkäufer- und Spieleraccept vor atomarem Commit. Kaderentscheidung zeigt fehlenden Platz und legalen Ausweg. Doppelclick zahlt nicht doppelt. Office zeigt dieselbe Reserve wie Acceptance. Fremdschätzungen verdecken exakte Werte/Potential; laufende Serie sperrt Marktänderungen.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*TransferViewTest' :viewer:test --tests '*TransferControllerTest'`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Bestehende ManagerApp um Contracts/Transfers ergänzen. Formular zeigt Wochenlohn, Laufzeit, Ablöse, Reserve, Status und Ablehnungsgrund. Transferfenster erlaubt Preview/Commands/StartNextSeason, niemals neue WorldGenerator-Welt. Eigener Kader exakt, Fremdkader nur PlayerEstimate. Traineranstellung mit derselben Officevorschau. Controller prüft monotonen Revisionsstand und menschlichen Kontrollclub.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*TransferViewTest' :viewer:test --tests '*TransferControllerTest'`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Controller-Tests belegen noch keine echte Anzeige; diese folgt in Task 10.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "feat(viewer): expose contract and transfer decisions"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

### Task 10: Mehr-Saison-Abnahme mit echter Engine und Wirtschaftsnachweis

**Files:**
- Create: `manager/src/test/java/io/github/unofficialret3/cssim/manager/career/MultiSeasonIntegrationTest.java`
- Create: `docs/manager/STEP-4-ACCEPTANCE.md`
- Modify: `manager/src/main/java/io/github/unofficialret3/cssim/manager/season/SeasonRunner.java`
- Modify: `manager/README.md`
- Modify: `viewer/src/test/java/io/github/unofficialret3/cssim/viewer/ManagerDesktopSmokeCheck.java`
- Modify: `docs/README.md`
- Modify: `roadmap2manager.md`

**Interfaces:** CLI ergänzt `--seasons 3` mit CareerCoordinator/echtem Adapter. Export je Saison und kanonischer Karriereabschluss: Clock, Ranking, Spieler, Contracts, Offers, Entwicklung, Ledger, Schulden, Archiv und Regelhashes. Keine SQLite-/Savegame-Produktfunktion.

- [ ] **Step 1 — Red-Test schreiben:** Drei Saisons: 84 echte BO3, zwölf Turniere/Entwicklungswochen, eindeutige globale Fixture-IDs. Benannte Testkarte deckt Ablauf, Verlängerung, Free-Agent- und Clubtransfer ab. Geldinvariante mit Coachlöhnen und Ablösen; Interclubzahlungen bleiben in Summe neutral. Alter Replay vor/nach Transfer hat gleichen Eventhash. Zwei unabhängige Prozesse exportieren byte-identische kanonische Summary.
- [ ] **Step 2 — Red bestätigen:** `./gradlew :manager:test --tests '*MultiSeasonIntegrationTest' :manager:javadoc :viewer:test`. Erwartet: fehlende neue API oder die konkret verletzte Assertion; bestehenden Fehler nicht als eigenes Red zählen.
- [ ] **Step 3 — Implementieren:** Günstige Welt-/Eigentums-/Debt-Langläufe mit Testdoubles getrennt von echter Engineabnahme. Zwei identische Drei-Saison-Prozesse mit Seed 42 starten. Normale Finanzkarte bei Insolvenz korrekt beenden und Ursachen dokumentieren; zusätzlich klar benannte finanzierte Fixture für 84 BOs. Endprüfung `./gradlew test :manager:javadoc :viewer:javadoc`; Desktopchecks `./gradlew :viewer:managerDesktopSmokeCheck` und `:viewer:matchDesktopSmokeCheck`. Laufzeit, RSS, Content-/Regelhashes, Seed, Version und Bytes messen; ausschließlich außerhalb engine.
- [ ] **Step 4 — Green bestätigen:** `./gradlew :manager:test --tests '*MultiSeasonIntegrationTest' :manager:javadoc :viewer:test`. Erwartet: `BUILD SUCCESSFUL`, keine fehlgeschlagenen Tests. Finanzierte Fixture belegt Invarianten, keine normale Wirtschaftsstabilität. Mapseam/Gate 6/Cross-OS und Spielgefühl separat offenlegen.
- [ ] **Step 5 — Scoped Commit:** ausschließlich die oben genannten tatsächlich geänderten Dateien stagen und `git commit -m "test(manager): verify multi season roster and finance lifecycle"`; Report mit Testbefehl/Ergebnis schreiben, dann SDD-Taskreview.

## Definition of Done und Grenzen

Mehrere Saisons durch denselben CareerCoordinator sind möglich, Verträge enden/verlängern sich, Free Agents und Clubtransfers ändern echte Kader, AI nutzt dieselben Markt-/Budgetregeln, Coaches werden bezahlt und alle Buchungen/Replaygrenzen stimmen. Menschenclub kann auf fehlende Starter/IGL reagieren; ein nicht finanzierbarer Zustand wird sichtbar und reproduzierbar beendet.

Nicht Gegenstand: 50-Team-Welt, Tier-Einladungen, Sponsoren, reale Spieler, komplexe Verhandlungen, Scoutjobs, SQLite und neues UI-Framework. Technische Abnahme dokumentiert die tatsächliche Spiel-/Finanzkarte. Sie ersetzt weder langfristige Economy-Balance noch die separate Freigabe für Map-Wissens-Matchwirkung.

## SDD-Handoff

Der Nutzer hat **superpowers:subagent-driven-development** als Methode gewählt. Vor Produktcode den geschriebenen Plan reviewen lassen; danach im isolierten Worktree ausführen. Keine erneute Methodenwahl erforderlich.

1. Aktuellen Checkout und existierende Implementierung prüfen; insbesondere Schritt 2 nicht wegen veralteter Roadmapzeilen wiederholen. Dokumentationsänderungen des Nutzers erhalten.
2. `superpowers:using-git-worktrees` verwenden. Zum Umsetzungsstart die SDD-Skripte aus dem installierten Skillverzeichnis benutzen: `bash scripts/sdd-workspace <PLAN_FILE>`, dort `progress.md` mit diesem Planpfad anlegen bzw. vorhandenen Ledger fortsetzen.
3. Tasknummern sind lokal zu diesem Plan. Je Task `BASE=git rev-parse HEAD` erfassen und `bash scripts/task-brief <PLAN_FILE> <N>` ausführen. Implementierer erhält Briefpfad, Global Constraints, nötige Interfaces und Reportpfad; `fork_turns: none`, keine Worker-Unteragenten.
4. Ein Implementierer zur Zeit. Danach `bash scripts/review-package <PLAN_FILE> <BASE> <HEAD>`; unabhängiger Taskreviewer prüft Spec-Erfüllung und Codequalität. Beide Verdicts im Ledger festhalten, relevante Fixes vor Folgetask reviewen.
5. Status, Tests, Commitrange, offene Minors und `Ruling:`-Entscheidungen im Ledger erhalten. Kein abhängiger Task vor akzeptierten Interfaces; Fixloop gemäß SDD, keine parallelen konkurrierenden Implementierer.
6. Nach allen freigegebenen Tasks Gesamtbranchreview, frische angemessene Verifikation und `superpowers:finishing-a-development-branch`. Merge/Push ist kein Bestandteil dieses Planungsauftrags.

**Planungsstand:** Alle Aufgaben sind offen. Die hier genannten Befehle sind zukünftige Nachweise, keine bereits ausgeführten Tests.

