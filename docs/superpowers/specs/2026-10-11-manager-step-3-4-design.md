# Manager Schritt 3 und 4 — Planungsentwurf

**Status:** zur Review; keine beschlossenen Balancewerte und keine Implementierungsabnahme.
**Auftrag:** Roadmap 2 §3, Schritt 3 (K: Entwicklung/Training) und Schritt 4 (L: Verträge/Transfers) detailliert für Superpowers SDD planen.
**Ausführung:** SDD ist vom Nutzer gewählt. Die folgenden Pläne werden nach Review ausgeführt; diese Dokumentation startet keine Implementierung.

## 1. Ausgangspunkt und Ziel

`roadmap2manager.md` und `roadmap.md` sind bindend. Schritt 1/2 ist im aktuellen Code vorhanden; HEAD bei Sichtung: `fa0828a`. `docs/manager/STEP-1-2-ACCEPTANCE.md` dokumentiert die technische/macOS-Abnahme. Die alte Statuszeile in Roadmap 2 §3 nennt D–F noch offen; sie ist keine Begründung, den bestehenden Code erneut zu implementieren. Menschliche Gate-6-Abnahme und langfristige Balance bleiben offen.

Vorhanden: acht Clubs, vier Wochen, 40 exklusiv zugeordnete Spieler, unveränderliche `CareerPlayer`, drei Personality-Werte, fünf Trainingsslots ohne Wirkung, `SeasonCoordinator` mit revisionierten Commands, echte BO3-Snapshots, Clubkasse/Budgetzuweisungen, feste `SalaryAgreement`s, Kredite und JavaFX-Manageroberfläche. `WorldState.withClub` erlaubt derzeit nur Umordnung derselben fünf Spieler. `TrainingPlan` ist auf Wochen 1–4 begrenzt. Gehalts-/Kredit-/Turnier-IDs sind bisher monatslokal.

Schritt 3 macht Training wirksam und erklärt Entwicklungen pro Spieler/Woche. Schritt 4 trägt diese Karrieren, Verträge, Ranking und echte Verbindlichkeiten in Folgesaisons weiter und erlaubt Kaderentscheidungen. Acht Teams und Vierwochen-Turnierformat bleiben der Testmaßstab; 50 Teams, sechsmonatige Kalender und Sponsoren gehören zu Schritt 5.

## 2. Vorgehensentscheidung

Empfohlen: Managerentwicklung zuerst, danach Vertragsmarkt, mit einem getrennten Engine-Seam für Map-Wissen. Das nutzt bestehende Grenzen und erlaubt jede Etappe unabhängig zu prüfen.

Alternativen: Alles einschließlich Wahrnehmungs-/Utility-Effekten gleichzeitig bauen vergrößert die Engine-Reviewfläche erheblich. Nur Trainingszahlen/Vertragslisten anzeigen liefert dagegen keine prüfbare Managerentscheidung. Deshalb wirken Attribute und Disposition bereits über vorhandene Snapshots; Map-Effekte werden gezielt separat freigegeben.

Die nachfolgenden Zahlen sind **konkrete Reviewvorschläge**, damit Implementierer keine Balance erfinden müssen. Nach Freigabe als versionierte JSON-Regeln einfrieren; Änderungen an Formeln/Seed-Domains erhöhen die Regelversion. Bis dahin nicht als verabschiedete ADRs in `DECISIONS.md` eintragen.

## 3. Globale Grenzen

- Java 25, bestehendes Gradle/JUnit/JavaFX und bestehender JSON-Parser/Writer; keine neue Bibliothek oder SQLite.
- `engine` bleibt abhängigkeitsfrei. `manager` darf `engine` und `batch` nutzen; `viewer` bleibt Verbraucher.
- Keine Änderung an `engine/combat`, `engine/perception` oder `engine/ai` ohne ausdrückliche Freigabe des Projektinhabers. Die Planfreigabe für Managercode ersetzt diese spezielle Freigabe nicht.
- Ein Match verwendet genau seinen vorhandenen RNG. Karriere-Zufall ausschließlich außerhalb der Engine über `SeedDerivation`, versionierte Domains und stabile IDs.
- Entscheidung und Export iterieren deterministisch über sortierte Karriere-/Club-IDs beziehungsweise explizite Listen. Keine Hash-Iteration, Wanduhren oder Matchparallelität in der Engine.
- Werte bleiben endlich: Attribute/Personality/Map-Wissen 0–100, Disposition −1 bis +1. Intern mit Bruchteilen rechnen, nur Anzeigen runden.
- Änderungen atomar an legalen Karriere-/Saisongrenzen. Laufende `PreparedMatch`-Snapshots und alte Replays bleiben unverändert.
- Fällige Verpflichtungen nutzen die vorhandene Schulden-/Game-Over-Regel. Transfers sind freiwillige Ausgaben und dürfen keine impliziten Kredite oder negative Kasse erzeugen.
- Öffentliche Klassen, Methoden und Record-Komponenten vollständig mit Javadoc; interne Mitglieder mit Begründung der eingeschränkten Sichtbarkeit.
- Tasks bleiben unchecked bis Umsetzung und Review. Bestehende uncommitted Dokumentationsarbeit nicht pauschal stagen; keine automatische Veröffentlichung oder Integration.

## 4. Schritt 3: Daten und Wochenentscheidung

Neue Managerdaten leben in `development/`: `DevelopmentState` enthält pro `CareerPlayerId` Geburtsreferenz, individuelle Entwicklungsziele, sieben Map-Wissenswerte, Belastung und Moral sowie unveränderliche Wochenberichte. Karriere-IDs sind die Schlüssel, keine Matchslots. Attribute und Disposition bleiben im `CareerPlayer`. `DevelopmentState` hat eine eigene Regelversion und einen regel-/contentbezogenen Hash.

Das Alter wird aus Startalter, Startwoche und verstrichenen Karrierewochen berechnet: Geburtstag alle 52 Wochen ab Generierung (vereinfachtes Prototypmodell). Ein Vierwochen-Prototypjahr wird nicht als echtes Jahr behandelt. Startalter ist die bestehende Generation; individuelle Zielwerte pro Attribut liegen zwischen aktuellem Wert und `min(100, aktueller Wert + 10 + 20*u)`. Keine garantierten Endwerte; Zielwerte sind managerintern und keine zweiten Matchstats.

`WeeklyTrainingOrder(ClubId club, int absoluteWeek, TrainingPlan allocation, List<TrainingTarget> targets)` ergänzt die bestehenden Slots um konkrete Ziele. Bei ATTRIBUTE: genau ein der zehn Attribute pro Spieler; DISPOSITION: genau eine Achse und Ziel −1…+1; MAP_KNOWLEDGE: genau eine Map aus dem geladenen Pool. Ziele sind eindeutig je Spieler/Kategorie. Jeder Kategorie-Slot gilt für den beim ersten Wochenmatch eingefrorenen registrierten Trainingskader; später verpflichtete Spieler trainieren ab der nächsten Woche. Die Coachzuweisung wird an derselben Grenze eingefroren; Spieler bekommen keinen eigenen zusätzlichen Slotpool. Für nicht ausgewählte Trainingskategorien keine Ziele. TACTICS wird zunächst ausdrücklich als ohne Entwicklungswirkung angezeigt; die UI bietet dafür keine wirksame Buchung an. RECOVERY hat die nachfolgende Belastungswirkung. Legacy-Kategoriepläne werden im Übergang nach festen Defaults aufgelöst: Aim, Dispositionsziel 0 auf AGGRESSION, erste Poolmap in Contentreihenfolge.

Vor der ersten Serie der Woche fixieren; Änderungen danach ablehnen. Alle Clubs haben eine Order, auch headless und bei frühem Ausscheiden. Fehlende Menschenorder bedeutet nur Regeneration durch ungenutzte Slots; AI wählt reproduzierbar 3 Attribute-, 1 Map- und 1 Recovery-Slot. AI trainiert das niedrigste Attribut je Spieler (Tie: Attributreihenfolge), die niedrigste bekannte Map (Tie: Poolreihenfolge). Kein Blick auf gegnerische verdeckte Werte.

## 5. Schritt 3: überprüfbare Entwicklungsregel v1 (Vorschlag)

Für jeden Spieler/Woche zunächst offizielle absolvierte Serien zählen, maximal 3. Abgebrochene/ungewertete Serien zählen nicht. Entwicklung einmal nach der letzten offiziell abgeschlossenen Serie des Wochenturniers, auch Woche 4, vor Nachbericht und nächstem Wochenbeginn verbuchen. Bei Matchabbruch keine halb verbuchte Trainingswoche.

Personality-Faktor `P = 0.5 + (determination + professionalism)/200` (0.5…1.5). Ambition bleibt für Verträge. Altersfaktor A: 16–20 → 1.2; 21–24 → 1.0; 25–28 → 0.6; ab 29 → 0.3. Coachstandard C=1.0; optional zugewiesener Coach: `C = 1 + quality/500 + specialty/1000`, Qualität 0…100, specialty nur bei passender Kategorie sonst 0. Kosten und Coachmarkt werden erst mit Schritt 4 angeschlossen; kein kostenloser Startcoach mit Bonus.

Belastung am Wochenbeginn 0…100, anfangs 0. Effektivität `E = max(0.25, 1 - load/150)`. Moral anfangs 50; Faktor `M = 0.75 + morale/200`. Ein normales wöchentliches Zufallsquantil je Spieler/Attribut liefert J: u<0.2 → 0, sonst `(u-0.2)/0.8*1.5`. Das ist bewusst ein überprüfbarer Nullfortschritt, kein garantierter Lernwurf. Domain `development-attribute-v1`, Entity `<absoluteWeek>/<playerId>/<attributeKey>`.

Gezielter Trainingszuwachs: `0.08 * slots * A * P * C * E * M * max(0.1, 1 - value/100) * H * J`, mit weichem Ziel H=1 bis zum individuellen Ziel, sonst H=0.15. Praxiszuwachs: `0.01 * min(3, seriesPlayed) * A * max(0.1, 1-value/100) * J` für jedes Attribut; keine K/D- oder Siegprämie als Trainingsfähigkeit. Ab 29 jährlicher Abbau `0.5 + 0.15*(age-29)`, pro Woche durch 52 teilen, nur Aim/Rifling/Awping/Reaction; bei 0 klemmen. Ergebnis aller Attribute auf 0…100 klemmen.

Disposition: erfolgreicher Coachingwurf u≥0.25, Domain `development-disposition-v1`, Entity `<absoluteWeek>/<playerId>/<axis>`; sonst kein Fortschritt. Schrittweite `min(abs(target-current), 0.004*slots*A*P*C*E*M)`, mit passendem Vorzeichen. Alter erschwert Formung; Rollen selbst ändern sich hierdurch nicht. Keine Wirkung auf die anderen zwei Achsen.

Map-Wissen: pro trainierter Map `0.4*slots*A*P*C*E*M*(1-knowledge/100)`, auf 100 klemmen. Anfangs alle sieben Werte 50; Training einer Map ändert keine andere. Keine Matchpraxis nach Map gutschreiben, solange `CompletedSeries` keine verlässlich careerzugeordneten Mapteilnahmen liefert.

Wochenende: `load' = clamp(load + 8*seriesPlayed + 3*(attributeSlots+dispositionSlots+mapSlots) - 10*recoverySlots - 5*unusedSlots, 0,100)`. Moral: `clamp(morale + 2*wins - 2*losses + recoverySlots - (load'>80 ? 2 : 0),0,100)`, nur offiziell abgeschlossene Serien. Load/Moral wirken auf nächste Trainingswoche, bis zu einem eigenen Engine-Seam nicht auf Duelle. Bericht enthält vor/nach, Training/Praxis/Alter getrennt, Nullfortschritt, Order, Seed-/Regelversion. UI benennt diese begrenzte Wirkung ausdrücklich.

Harter Potentialdeckel bleibt eine Vergleichsvariante nur im Entwicklungsharness. Verteilung/Langzeitdrift prüfen, dann erst Balanceentscheidung; keine heimliche produktive Umschaltung.

## 6. Map-Wissen: gesonderter Freigabebereich

Aktuell hat `RoundSetup.PlayerSetup` keinen fertigen Map-Wissenseingang. Der in roadmap §1.10 gewünschte Wissens-Seam ist nicht mit einem globalen GameSense- oder Aim-Aufschlag gleichzusetzen. Deshalb liefert Schritt 3A Training und sichtbare Wissensentwicklung; vollständiger Schritt 3 verlangt zusätzlich 3B, einen freigegebenen, replaybaren Engine-Seam.

3B beginnt mit einem konkreten Call-Site-Audit und eigener Spezifikation unter `docs/superpowers/specs/2026-10-11-map-knowledge-engine-seam-design.md`. Eingabe: map-spezifisches Wissen je Spieler im eingefrorenen Setup, neutraler Default 50 für alte Setups/Replays. Zulässige Effekte nur auf Inferenz/Timing/Utility-Präzision; kein Aim-, Duell-, allgemeiner GameSense- oder Routingbudgetbonus. Neutralwert muss bisherige Event-Hashes erhalten. Erst nach Ownerfreigabe konkrete Formeln, Signaturen und Code planen. Die Datei entsteht im Audit-Task, nicht als jetzt erfundene fertige API. Bis dahin UI: „Map-Wissen entwickelt sich; Matchwirkung noch nicht aktiviert“. Vollständige K-Abnahme nicht behaupten.

## 7. Schritt 4: Kalender, Kader und Verträge

`CareerState` kapselt laufende `SeasonState`, `CareerClock`, Development, Vertrags-/Transferzustand und archivierte Saisonzusammenfassungen. `CareerClock(seasonIndex, weekInSeason, absoluteWeek)` startet (1,1,1), nach Saison 1 Woche 4 folgt Transferfenster und dann (2,1,5). Das Fenster verbraucht keine fiktive Woche. Alter, Darlehen, Gehaltsbuchungen und Entwicklung nutzen absoluteWeek. Turnier-/Fixture-/Command-IDs erhalten bei Folgesaisons den Prefix `s<seasonIndex>/`; bestehende erste Saison behält ihre IDs. Ranking, Kasse, Darlehen, Karriere-IDs und Daten bleiben erhalten; aktuelle Turnier-/Ergebnisjournale werden pro Saison archiviert, nicht überschrieben. Seeds für spätere Saisons werden domainsepariert abgeleitet; Saison 1 behält alte Seeds.

`WorldState` erlaubt genau acht Clubs und eine beliebige validierte Spielerzahl ≥40. Jeder Spieler existiert genau einmal im zentralen Register, einschließlich historischer Identitäten. Eigentum wird ausschließlich aus disjunkten Registrierungslisten abgeleitet und gegen wirksame Verträge geprüft. `Club` behält fünf aktive Auswahlplätze und einen ausgewählten IGL, ergänzt `registeredRoster` (0…7). Nach Vertragsablauf/Austritt darf die Auswahl vorübergehend unberechtigte, weiterhin bekannte IDs enthalten; das sind sichtbare Reparaturplätze, keine gültigen Matchstarter. Für einen Matchstart müssen alle fünf ausgewählten Spieler registriert, wirksam unter Vertrag und nicht ausgeschieden sein. Free Agents haben keine Registrierung; ausgeschiedene IDs haben zusätzlich einen archivierten Austrittsgrund. Ein gekaufter Spieler geht auf die Bank; Aktivierung ersetzt einen aktiven Slot, ohne den verdrängten Spieler zu löschen. Ohne fünf gültige Aktive kein Matchstart/Start der Folgesaison.

`PlayerContract`: ID, player, club, startWeek inklusiv, endWeek exklusiv, weeklyCents>0. Am Wochenbeginn zuerst Ablauf/Wirksamkeit, dann Kreditrückzahlungen und aktuelle Gehälter nach existierender Reihenfolge. Maximal ein wirksamer Arbeitgeber je Spieler. Bestehende Gehälter werden bei Migration in Verträge [1,5) überführt; neue Vertragsdefaultdauer 8 Wochen, zulässige Laufzeit 4…52. Gehalt aus bestehenden Verträgen darf nicht parallel als stehende `SalaryAgreement` fortlaufen: diese werden zur berechneten Finance-Projektion, nicht zweiter Quelle.

Ablauf führt ohne Erneuerung zu Free Agency und entfernt Registrierung. Alle fälligen Clubzahlungen werden auch während Kaderreparatur gebucht; offene Schuld-/Game-Over-Entscheidungen haben Vorrang. In ROSTER_DECISION sind Free-Agent-Auflösung und Aufstellung legal, Matchstarts nicht. Ein aktiver IGL-Ablauf erfordert eine explizite Ersatzaufstellung, kein heimliches Enginefallback. Mensch sieht Ablaufwarnungen mindestens zwei Wochen vorher. AI plant Verlängerungen vor Ablauf. Ablösesummen nur im Transferfenster; Free Agents, Verlängerungen und Aufstellungswechsel zwischen Serien möglich. Bei abgelaufenem Starter pausiert der Menschenclub in `ROSTER_DECISION`, bis fünf gültige Aktive stehen. Unfinanzierbare AI-Kaderpflege meldet reproduzierbaren Fehler; keine geschenkten Spieler/Gelder.

## 8. Schritt 4: Angebote und Atomizität (Vorschlag)

Angebot enthält stabile ID, Anbieter, Spieler, Wochenlohn, Laufzeit, optionalen Verkäufer und Ablöse, absolute Einreich-/Ablaufwoche und Einreichrevision zur Provenienz. Neue Commands verlangen die aktuelle Revision; ein Angebot bleibt über intervenierende legale Commands gültig, sofern seine beim Commit erneut geprüften Bedingungen gelten. Ablaufwoche ist Einreichwoche+1 exklusiv. Bei Annahme alle Identitäten, aktuellen Arbeitgeber, Vertragsstand, Phase, Kaderlimit und Finanzierbarkeit erneut prüfen. Dasselbe angenommene Angebot/Command ist ein No-op; gleiche ID mit anderem Inhalt ablehnen.

Free Agents: Mindestwochenlohn `roundHalfUpToCent(50000 + meanAttributes*1000 + ambition*500)` (Cent); 60/50 ergibt 135000 Cent. Mindestdauer 4 Wochen. Auflösung im Transferfenster per explizitem ResolveOffers-Command oder am nächsten Wochenbeginn vor Gehaltsbuchung, jeweils in Karriere-ID-Reihenfolge, konkurrierende gültige Angebote nach Wochenlohn absteigend, Laufzeit absteigend, ClubId aufsteigend. Ein bereits bis zum früheren Entscheidungszeitpunkt angenommener Vertrag wird nicht nachträglich verdrängt. Keine Nullzeit-RNG-Verhandlungsschleife; Ablehnung mit nachvollziehbarem Grund.

Freiwillige Ausgabe nur, wenn Transferzuweisung ≥ Ablöse und Cash nach Ablöse ≥ Summe aller **bereits gebundenen plus neuen** Gehälter bis einschließlich absoluteWeek+4 sowie fälliger Kredite im selben Horizont (ohne bereits gezahlte laufende Wochengehälter). Vorschau und Acceptance verwenden dieselbe Formel. Budgettöpfe bleiben frei umschichtbar; keine Doppelkasse. Vorschau ist eine Liquiditätsreserve, keine Buchung künftiger Löhne. Verkäufer erhält exakt die Ablöse, Käufer zahlt exakt sie; Weltcashsumme verändert sich durch Transfer nicht. Keine Ablöse bei Free Agents oder Verlängerung. Im Transferfenster nach Woche 4 beginnen Neuverträge in der noch ungeöffneten Folgewoche 5; Verlängerungen beginnen am Ende des bisherigen Vertrags. Bei Verpflichtung zwischen Serien oder während einer Kaderreparatur beginnt ein neuer Vertrag in der aktuellen absoluten Woche: die noch nicht gebuchte volle Wochenvergütung wird beim Commit genau einmal fällig. Keine anteilige Rückerstattung bereits gebuchter Gehälter; der Käufer zahlt bei Clubwechsel im Fenster ab der Folgewoche. Die Reserve enthält auch aktuell ungezahlte Gehälter. Damit entstehen weder Gratiswochen noch rückwirkende Lohnstornos.

Clubtransfer: separater Verkäufer-Accept und Spieler-Accept erforderlich; Spieler nutzt dieselbe Mindestlohn-/Dauerregel. Unter laufendem Vertrag bleibt er bis zum atomaren Commit beim Verkäufer. Spieler/Verkäuferentscheidung, beidseitiger Ledger, Vertragsbeendigung/-beginn, Kaderwechsel und IGL-Gültigkeit werden zusammen geprüft und committed. Würde der Verkäufer unter fünf gültige Aktive fallen, Commit ablehnen; vorher Ersatz registrieren/aufstellen. Keine Transferentlassung ohne Folgekader.

AI: erst auslaufende Starter/IGL verlängern, dann fehlende Plätze aus Free Agents füllen, optional im Fenster eine bezahlbare Verbesserung. Kandidatenvergleich verwendet eigene wahre Skills und bei Fremden ausschließlich `PlayerEstimate`-Intervalle (initial wahrer Wert ±10, an 0/100 geklemmt), Disposition-/IGL-/Map-Fit und Kosten. Vergleichsschlüssel: niedrigster Skill-Unterrand im Kader verbessern, dann Leadership-Unterrand bei fehlendem IGL, dann Preis, dann CareerPlayerId. Gleiche Markt-, Budget- und Vertragsregeln wie Mensch. Anzeige keine exakten Fremdwerte, Potential oder exakten Sterne; globale Sterne/Scoutingaufträge bleiben getrennte Designs.

## 9. Nachwuchs, Coach und Abnahme

Start-Free-Agent-Pool: 12 generierte Spieler mit stabilen IDs; je Transferfenster 4 neue Prospects (16…20 Jahre). Generator verwendet bestehende Attribut-/Dispositions-/Personalityvalidierung und eigene Domains. Alter 40: im Transferfenster Karriere beenden, Registrierung beenden, betroffene aktive Auswahl als Reparaturplatz markieren und historische Identität im zentralen Register erhalten. Auslaufwarnung vorher; genau fünf neue Spieler nicht einfach herbeizaubern. Free Agents seit 52 Wochen ohne Vertrag verlassen den aktiven Markt, bleiben im Archiv. Jede neue ID erzeugt genau einen Development-Eintrag.

Coach: zunächst nur eine zuweisbare Vertragsposition pro Club; neutrale Wirkung ohne Coach. Vier feste Prototypkandidaten: Qualität 25/50/75/100, Spezialität ATTRIBUTE/DISPOSITION/MAP_KNOWLEDGE/ATTRIBUTE, Spezialitätsqualität jeweils 50, Mindestwochenlohn 50000/75000/100000/125000 Cent. Positive Wochengehälter und festes Ablaufdatum, derselbe Salary-/Reserve-/Debt-Weg wie Spieler. Qualitäts-/Spezialitätswerte lesen nur die Entwicklung. Staff nutzt eine neutrale Lohnpflicht mit eigener payeeId statt einer erfundenen CareerPlayerId. Release beendet zukünftige Gehälter sofort, ohne Refund für die gebuchte Woche; im Prototyp keine Abfindung, diese Regel offen anzeigen. Scout-/Analyst-/HQ-Ausbau folgt später.

Technische Abnahme: Regel-/Command-/Idempotenztests; Entwicklungsharness 520 Wochen über Startseeds 7,42,99; drei echte volle Vierwochenmonate über denselben Adapter; mindestens ein alter Replay vor und nach Entwicklung/Transfer mit identischem Eventhash. Viele reine Welt-/Finanztests mit Testdoubles, keine fiktiven Matchausgänge in Produktion. Ein Langlauf darf echte Zahlungsunfähigkeit melden; er darf nicht finanzielle Stabilität behaupten oder heimlich Sponsorengeld hinzufügen. Gut finanzierte Testkarte als klar benannte Fixture für Kader-/Vertragsinvarianten, normale Karte separat mit Kollapszeitpunkt und Ursachen.

UI-Abnahme: Training auswählen, Fortschritt/Nullfortschritt erklären, Ablaufwarnung, Free-Agent-Angebot, Ablösetransfer, Ersatz/IGL wählen, Officevorschau, Transferfenster, Folgesaison. Vollständige Schritt-3-Abnahme benötigt 3B; 3A ist ein ausdrücklich benannter Teilabschluss. Schritt 4 verlangt mehrere Saisons mit gültigem Kader und nachgewiesener Buchhaltung. Spielgefühl, Potentialkurve, Lohnformel und Coachbalance separat vom technischen Pass entscheiden.
