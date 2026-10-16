# Roadmap 2 – CS-Manager

**Stand:** erste Ideensammlung, ergänzt um die Repo-Anbindung am 10. Oktober 2026  
**Basis:** die beigefügte Roadmap, besonders Block K–Q und die Entscheidungen zu Attributen, Maps und IGL.  
**Ziel dieser Datei:** Ideen sammeln, Zusammenhänge sichtbar machen und eine vorläufige Reihenfolge festhalten. Zahlen und Formeln sind Vorschläge, keine beschlossenen Balancewerte.

**Ausführungsstand Schritt 3 (2026-10-13):** Die 3A-Tasks einschließlich Task 9
sind technisch geprüft und unabhängig reviewed. Die historische Evidenz bleibt in
[STEP-3-ACCEPTANCE](docs/manager/STEP-3-ACCEPTANCE.md). Der separat freigegebene,
begrenzte 3B-Scope ist implementiert: unveränderliche Map-Wissens-Snapshots, versionierte
Replays, Inferenzzählung und Utility-Zielauswahl. Die lokale Abschlussprüfung mit 1340
bestandenen Tests und vier Javadoc-Prüfungen steht in
[Map-Wissen VERIFICATION](docs/manager/map-knowledge/VERIFICATION.md). Unabhängige
Implementierungsreview wird getrennt geführt; die menschliche Verhaltensabnahme ist offen.
Gegner-Ankunftszeiten und physische Utility-Lineups bleiben zurückgestellt; weiterer
Engine-Scope bleibt freigabepflichtig. Weder Schritt 3 insgesamt noch Block K sind vollständig
abgenommen. Gate 6 bleibt unabhängig offen.

**Ausführungsstand Schritt 4 (2026-10-16):** Verträge als einzige Gehaltsquelle, Free-Agent-
Angebote, beidseitig zugestimmte Clubtransfers mit atomarem Ledger, Coachverträge,
Nachwuchs/Austritte, AI-Kaderpflege unter denselben Regeln und die bedienbaren Contracts-/
Transfers-Tabs sind technisch umgesetzt; die Mehr-Saison-Abnahme auf der benannten
finanzierten Testkarte steht in [STEP-4-ACCEPTANCE](docs/manager/STEP-4-ACCEPTANCE.md).
Die normale Finanzkarte trägt die Verlängerungskosten **nicht** (Insolvenz in Saison 1,
Woche 4); Preisbalance, AI-Verkaufspreis (Platzhalter), Lohnformel, Coachbalance und
Spielgefühl sind offen. Gate 6 und menschliche Abnahme bleiben unabhängig offen.

**Ausführungsstand Schritt 5A (2026-10-16):** Die Savegame-Datenbank (SQLite im Modul
`persistence`) ist technisch umgesetzt: speichern/laden/weiterspielen mit byte-identischem
Ergebnis, Verifikation und Abfragen; Evidenz in [STEP-5A-ACCEPTANCE](docs/manager/STEP-5A-ACCEPTANCE.md).
Teile B (Wirtschaft) und C (große Welt) des
[Schritt-5-Plans](docs/superpowers/plans/2026-10-16-manager-step-5-persistence-economy-world.md)
sind nicht begonnen und warten auf Ownerfreigabe der Zahlen.

## 1. Spielidee und Leitplanken

Du leitest einen fiktiven CS-Club durch mehrere sechsmonatige Saisons. Die zentrale Schleife ist: Gelder auf Bereiche verteilen → Kader und Entwicklung planen → Turniere auswählen → Matches steuern, ansehen oder simulieren → Einnahmen, Ranking und Entwicklung auswerten → nächste Woche. Jede Saison endet mit einem Major; danach folgen Transferphase und neue Saison. Clubleitung und wirtschaftliche Entscheidungen stehen im Vordergrund, Training und Taktiken bleiben bedeutsam.

- **Match Engine bleibt die Quelle für Matchausgänge.** Managerdaten liefern Kader, Skills, Map-Wissen und Taktiken an die bestehende Engine; diese liefert Ergebnis, Statistiken und Ereignisse zurück. Kein zweites frei erfundenes Siegchancenmodell für reguläre Spiele.
- **Können, Stil und Karriere trennen.** Match-Attribute bleiben intern 0–100. `Disposition` beschreibt Spielerneigungen, Rollen sind Zuweisungen, `Personality` steuert Entwicklung und Karriere. Ein neuer Zahlenwert bekommt nur dann einen Platz, wenn er eine nachvollziehbare Mechanik hat.
- **Fiktive Szene zuerst.** Generierte Spieler und Teams; reale Demos dienen der Kalibrierung. Reale Namen/Roster sind wie in der alten Roadmap ein optionales spätes Thema.
- **Eine kleine, spielbare Saison zuerst.** Zum Testen ist die erste Saison **ein Monat mit acht Teams**; die angestrebte Endfassung bleibt bei sechs Monaten und zunächst 50 Teams. Der volle Umfang mit Sponsoren, Staff, Gebäude, Editor und komplexer Transfer-KI folgt schrittweise.
- **J-Stand prüfen.** Laut Repo-README ist die räumliche AI implementierungsbereit; Verhaltenskalibrierung und menschliche Spielgefühl-Abnahme (Gates 4–6) sind noch offen. Vor der Manager-Integration die tatsächliche Engine-Schnittstelle, Replay/Seed und gemessene Vollmatch-Kosten prüfen.

## 2. Gesammelte Features

### A. Spieler, Entwicklung und angezeigte Stärke (altes K)

- **Drei Entwicklungspfade aus der alten Roadmap:** Match-Attribute (mit Alter, Entwicklung, Höhepunkt, Abbau), `Disposition` (Rollen-Coaching, altersabhängige Formbarkeit und mögliches Scheitern) und Map-Wissen (Trainingszeit pro Map). Dazu Form und Moral. `Personality` wie Determination, Professionalism und Ambition bleibt außerhalb der Match Engine.
- **Anzeigen (entschieden):** intern bleiben Match-Attribute bei 0–100. Eigene Spieler zeigen ihre genauen Werte offen; gegnerische Spieler ohne Scouting nur Schätzbereiche, beispielsweise `Aim 55–65`. Sterne dienen als **globale** Übersichtsskala mit derselben Bedeutung in allen Tiers. Die genaue Umrechnung und die Darstellung unsicherer Gegnersterne müssen noch festgelegt werden; Sterne sollen keine präzise verdeckte Information verraten.
- **Potenzial (teilweise entschieden):** Entwicklung darf nicht garantiert sein. Eine altersabhängige Kurve, Training, Persönlichkeit, Spielpraxis und Zufall sind mögliche Einflussgrößen, ihre Gewichte noch offen. Ein Potenzialwert darf weder ein garantierter Endwert noch ein zweiter Match-Stat sein. Harter Deckel und weiches Ziel bleiben Alternativen; erst nach kleinen Langzeitsimulationen entscheiden.
- **Generierung:** Datenformat für fiktive Spieler und Teams, reproduzierbarer Seed, Rollen-/Stilvielfalt, Altersverteilung, realistische Qualitätsunterschiede und neue Prospects, damit die Szene über Jahre nicht ausstirbt. Eigene Datenbanken später über dasselbe validierte Importformat; Savegames speichern ihre Welt unabhängig von späteren Content-Änderungen.

### B. Training, Coach, Maps und Taktiken

- **Training:** begrenzte Wochenzeit auf Match-Attribute, Disposition/Rollen, Map-Wissen, Taktiken und gegebenenfalls Regeneration verteilen. Fortschritt klein, messbar und mit abnehmendem Ertrag; Training konkurriert mit Spielbelastung. Auch bei starkem Finanzfokus muss Spielerentwicklung eine wirksame Clubentscheidung bleiben. Trainingsslots und konkrete Map-Effekte können erst nach der laufenden Engine-Arbeit festgelegt werden.
- **Coach als erster Staff-Posten:** ein guter Coach erhöht allgemein den Entwicklungs-/XP-Ertrag und kann ein oder zwei Stärken für bestimmte Trainingsarten haben. Der genaue Multiplikator und seine Wechselwirkung mit Potenzial werden später kalibriert. Ein Scout verkürzt Scoutingdauer und verengt die Unsicherheitsspannen gegnerischer Attribute. Ein Analyst für Gegnerreports bleibt eine optionale spätere Rolle.
- **Map-Pool:** Favoriten und Perma-Bans ergeben sich aus Spielerwissen, map-spezifischer Taktikabdeckung und Veto-Entscheidungen. Entsprechend der alten Roadmap verbessert Map-Wissen vor allem Inferenz, Timing und Utility; kein flacher Aim- oder Duellbonus. Prüfen, welche dieser Schnittstellen in J wirklich vorhanden sind, bevor Map-Training Effekte bekommt.
- **Taktiken:** bestehende Map-Pläne und IGL-Vorschläge aus Block I/J zuerst in einem einfachen Manager-Screen auswählen, zuweisen und für das Match bereitstellen. Ein vollwertiger Taktik-Editor ist späterer Ausbau; vorhandene Pläne, Archetyp-Tags und Runden-Override weiterverwenden. Eigene Pläne müssen zum Map-Pool und zum IGL-Stil passen.
- **Scouting:** ein Scoutauftrag benötigt Zeit und Ressourcen. Danach werden einzelne Schätzintervalle wie `55–65` enger; der tatsächliche Wert des Gegners ändert sich dabei nicht. Ohne Auftrag bleiben Unsicherheiten sichtbar. Ein kurzer Gegnerbericht könnte bekannte Veto-Tendenzen und Spielstile zeigen und später die bestehende `OpponentTendency`-Struktur nutzen. Es bleibt offen, ob ein langer Auftrag jedes Attribut exakt enthüllen kann.

### C. Teams, Ranking, Tiers und Turniere (altes L)

- **Startidee:** 50 Teams. Plätze 1–10 = S, 11–20 = Tier 1, 21–30 = Tier 2, 31–40 = Tier 3, 41–50 = Tier 4. Die Tiergrenzen sind eine Anzeige und ein Werkzeug für Einladungen, keine separate Matchstärke.
- **Ranking (entschieden):** die BO-Serie ist genau **ein** offizielles Rankingereignis. Nach jedem abgeschlossenen offiziellen BO wird das ratingähnliche Ranking aktualisiert; die Tiers folgen unmittelbar der aktuellen Platzierung. Gegnerstärke und eventuell Format können die Punktänderung beeinflussen, ohne einzelne Maps noch einmal zu zählen. Turnierpreisgeld und Rankingpunkte bleiben getrennte Ergebnisse.
- **Einladungen (entschieden):** am festgelegten Einladungstag wird anhand des **dann aktuellen** Rankings/Tiers geprüft, wer teilnahmeberechtigt ist. Spätere Rangwechsel ändern die bereits vergebenen Einladungen nicht rückwirkend. Turniere laden überwiegend Teams ihres Tiers und einige Teams aus dem nächsthöheren Tier ein; genaue Plätze und Wege für niedrigere Tiers sind offen. Der Club entscheidet, welche Angebote er wahrnimmt; ausgelassene Turniere können zu wenig Einnahmen bedeuten.
- **Saison und Turnierfrequenz:** sechs Monate bis zum Major als Saisonabschluss mit dem höchsten Preisgeld; danach Transferphase und nächste Saison. Gewünscht sind im S-Tier Turniere etwa alle 1–3 Wochen, in niedrigeren Tiers mehr Turniere. Das sind Zielwerte für die Planung, noch keine technisch oder wirtschaftlich validierten Termine. Reisezeit, Überschneidungen, Belastung und die Kosten des Turniers müssen bei Entscheidungen sichtbar sein.
- **Saisonprototyp:** vier Wochen, acht Teams; in Woche 1–3 jeweils ein reguläres Turnier mit allen acht Teams und **zufällig ausgeloster Setzliste**, um Rankingpunkte zu sammeln. In Woche 4 ein Major mit allen acht Teams; das **aktuelle offizielle Ranking nach Woche 3** bestimmt dort die Setzliste. Es gibt für diesen Zweck keine separate Saisontabelle. Zum Teststart können alle Teams denselben Rankingwert haben; die BO-Ergebnisse verändern ihn fortlaufend. Der Vorschlag für einen möglichst kleinen Prototyp ist K.-o.-Format mit sieben BO-Serien je Turnier; ob die regulären Turniere später eine Gruppenphase erhalten, bleibt offen. Alle acht Teams nehmen im Prototyp fest teil, während freiwillige Turnieranmeldungen zur großen Welt gehören.
- **Major-K.-o.-Baum:** im Viertelfinale `#1 gegen #8`, `#4 gegen #5`, `#2 gegen #7`, `#3 gegen #6`. Die Sieger der ersten beiden Paarungen treffen in einem Halbfinale aufeinander, die der letzten beiden im anderen. So können `#1` und `#2` frühestens im Finale aufeinandertreffen. Setzliste einmal nach Abschluss von Woche 3 fixieren; Major-Ergebnisse ändern sie nicht nachträglich. Ein eindeutiger Gleichstandbrecher und die genaue Punkteformel sind noch offen.
- **Weltwoche:** AI-Teams erhalten Kader, Verträge, Trainingspläne und geplante Matches. Ein konsistenter Kalender verhindert Doppelbelegungen, verarbeitet die Serienergebnisse in eindeutiger Reihenfolge und erzeugt Einladungs-Snapshots am Stichtag. Neue Prospects und ausscheidende Spieler halten die Welt in Bewegung.
- **Wichtiger Test:** mehrere simulierte Saisons ohne Spielersteuerung laufen lassen: Teams bewegen sich zwischen Tiers, Spielerkader bleiben gültig, Turnierplätze werden gefüllt und die Szene kollabiert finanziell nicht.

### D. Budget, Verträge, Transfers und Sponsoren

- **Finanzen als Entscheidungsdruck (entschieden):** im Office-Screen stehen die gesamte Clubkasse, ihre Aufteilung und eine Vorschau. Der Spieler kann Mittel jederzeit zwischen mindestens **Transfers**, **Gehältern** und **Operations** umschichten. Gehälter für Spieler/Staff werden dem Gehaltstopf, Ablösen dem Transfertopf, HQ und später gegebenenfalls Reise/Hotel Operations zugeordnet. Preisgelder und Sponsoren speisen die Clubkasse. Vorschlag zur Buchung: Die Töpfe sind Zuweisungen innerhalb **einer** Kasse. Ist nur der Gehaltstopf zu klein, kann man aus anderen Töpfen umschichten; echtes Minus entsteht erst, wenn die **gesamte** Clubkasse für eine fällige Zahlung nicht reicht. Die Zahlung wird trotzdem gebucht und erzeugt Schulden. Gebundene künftige Gehälter und fällige Ausgaben stehen in der Vorschau, damit Geld nicht versehentlich doppelt verplant wird.
- **Verträge:** Laufzeit, Gehalt, Vertragsende, Angebote und gegebenenfalls Transferablösen. Einfache erste Regel für AI-Teams und Free Agents, damit Spieler verfügbar bleiben; Verhandlungstiefe später. Vertragsablauf muss auch ohne Eingriff des Nutzers handhabbar sein.
- **Transfers:** Free Agents zuerst, dann Verhandlungen mit Teams. Bewertungen sollten Können, Alter/Prognose, Rolle, IGL-Fit, Map-Pool, Vertragskosten und Budget gegeneinander abwägen; gleiche Spielerbewertung muss nicht für jedes Team gleich nützlich sein.
- **Sponsoren und Bekanntheit:** ein teambezogener Reichweiten-/Rufwert kann Vertragsangebote beeinflussen, mit Leistung, Tier und Turnierteilnahme als Inputs. Reputation nicht mit Matchranking gleichsetzen: Ein Sieg verbessert das Ranking unmittelbar, Bekanntheit und Sponsorenwert können träger reagieren. Erste Version mit wenigen klaren Verträgen und regelmäßigen Zahlungen; komplexe Ziele, Laufzeiten und Markenprofil später.
- **Headquarters/Equipment (offene Mechanik):** Investitionen aus Operations dürfen nach deinem Wunsch kleine **direkte** Boni geben, etwa bessere Maus → `+1 effektives Aim`; sie könnten alternativ Trainingsqualität, Scouting oder Regeneration verbessern. Ein eventueller Matchbonus muss offen angezeigt, klein und begrenzt sein und nur für ausgerüstete Spieler gelten. Er verändert nicht dauerhaft deren Grundattribut; so bleiben Können und Ausstattung unterscheidbar. Ob ein unmittelbarer Statbonus spielerisch gut funktioniert und wie er zur Engine passt, wird erst mit der J-Schnittstelle und Balancingtests entschieden. Sponsor-Sachleistungen könnten dasselbe Equipment bereitstellen.
- **Schulden und Spielende (entschieden im Grundsatz):** Eine fällige Gehaltszahlung bei leerer Clubkasse wird **nicht blockiert**, sondern macht den Kontostand negativ. Der Spieler erhält eine Warnung und muss dann ein verfügbares Bankdarlehen aufnehmen; ohne Darlehen folgt Game Over. Das Darlehen hebt den Kontostand, bleibt aber als eigene Verbindlichkeit mit späterer Rückzahlung bestehen. Kreditlimits, Zinsen, Fälligkeiten und die genaue Abwicklung dieser Entscheidung sind offen. Im ausdrücklich aktivierten **Dev-Modus** kann man sich jederzeit Geld geben, um Systeme auszuprobieren; diese Option gehört nicht in die normale Clubökonomie.

### E. Performance, Savegames, UI und Content (altes M–Q)

- **M – Hintergrundmatches:** zuerst Vollmatch-Kosten auf der tatsächlichen J-Engine und einer Managerwoche messen. Ein schnelleres Level of Detail erst bei echtem Bedarf und nur mit Vergleich gegen Vollsimulation über Ergebnisse **und** relevante Statistiken, Maps und Teamkonstellationen. Keine unabhängige Ergebnisformel ungeprüft einschleusen.
- **N – Persistenz:** für Prototypen versionierte JSON-Daten/Snapshots; SQLite erst bei wachsender Welt und belastbaren Savegame-Anforderungen, wie in der alten Roadmap vorgesehen. Stabil festlegen: IDs, Save-Version, Seed/RNG-Zustand, Kalender, Verträge, Kontobewegungen und Rankinghistorie.
- **O – Manager-UI:** Kernansichten für Posteingang/Woche, Kader, Training, Kalender/Turniere, Ranking, **Office mit Clubkasse/Budgettöpfen**, Transfers und Matchvorbereitung. Für ein BO stehen drei Nutzungsarten zur Wahl: Veto und jede Runde selbst steuern; ansehen und den IGL entscheiden lassen; ganz schnell simulieren. Die beiden unbeeinflussten Modi sollen bei identischem Setup und Seed dieselbe Engine-Entscheidung auswerten; aktive Eingriffe ändern natürlich den Verlauf. Bestehenden Viewer/Matchablauf wiederverwenden; das UI-Framework erst nach einem kurzen Bedienprototyp festlegen.
- **P – Content/Polish:** Teamidentitäten, Turnierformate, Datenbankvarianten, verständliche Reports und Balancing. Menüs und Flavor-Text folgen dem funktionierenden Saisonkreislauf.
- **Q – optional spät:** echte Spieler importieren. Die alte Roadmap beschreibt Attribut-Fitting aus echten Statlines als anspruchsvolle separate Arbeit, nicht als Voraussetzung für eine fiktive Welt.

### F. Weitere Ideen zur Diskussion – noch keine Zusagen

| Idee | Welche Entscheidung entsteht? | Wann sinnvoll? |
|---|---|---|
| **Belastung und Erholung** | Viele Turniere bringen Punkte und Geld, lassen aber weniger Zeit für Training/Erholung. Der Manager wägt Termine gegen Entwicklung und Form ab. Keine Verletzungswürfe im ersten Prototyp nötig. | Früh als Kalender-/Trainingskonflikt; tiefere Formeffekte erst nach K |
| **Ersatzspieler und Kaderbreite** | Das gesamte Gehaltsbudget in fünf Stars stecken oder einen bezahlbaren Ersatz bereithalten? Zunächst nur interessant, wenn Verträge, Ausfälle oder Erschöpfung den Ersatz wirklich nötig machen. | Nach Verträgen/Belastung; nicht für den ersten Monat erzwingen |
| **Gleiche wirtschaftliche Regeln für AI-Clubs** | Gegner müssen Gehälter, Verträge und Teilnahmeentscheidungen ebenfalls bezahlen. Dadurch können finanzstarke Clubs dominieren und Entwicklungsteams über gute Transfers aufholen; die Welt bleibt erklärbar. | Grundregeln früh, ausgefeilte AI erst in L |
| **Turnier-Nachbericht mit Ursachen** | Neben dem Ergebnis sieht man Punkteänderung, Preisgeld, Ausgaben, Map-Vetos und beobachtete Entwicklung. So kann der Spieler erkennen, welche Entscheidung nützlich war, ohne behauptete Scheingenauigkeit für einen einzelnen Matchausgang. | Schon im Prototyp als knappe Übersicht |
| **Clubprofil/Zielsetzung** | Ein Club kann auf Nachwuchsentwicklung, sofortige Major-Erfolge oder niedrige laufende Kosten setzen. Später könnten Sponsoren oder Vereinsziele diese Ausrichtung spiegeln, ohne dem Manager die Budgethoheit zu nehmen. | Nach einer spielbaren Saison; zunächst als optionale Startvariation |

**Priorität:** Nachbericht und einfache Termin-/Trainingsabwägung bereichern schon den Acht-Team-Test. Ersatzbank und Clubprofil haben erst Wert, wenn die damit verbundenen Verträge, Ausfälle und längerfristigen Folgen bestehen. Die AI-Teams müssen spätestens mit der größeren Welt unter denselben Geld- und Kaderregeln spielen; sonst verlieren Transfers und Wettbewerb an Glaubwürdigkeit.

## 3. Vorläufige Arbeitsreihenfolge

| Schritt | Wozu? | Erstes prüfbares Ergebnis |
|---|---|---|
| 0. J-Gates und Manager-Anbindung prüfen | Stabile Eingaben und Ausgaben für den Manager | Ein fiktives BO mit gewähltem Roster/Plan liefert reproduzierbar Ergebnis und Statistiken; Kosten sind gemessen |
| 1. Weltmodell und Wochenablauf | Basis für alle späteren Features | Acht gültige Teams, vierwöchiger Kalender, BO-Punkte und reproduzierbar ausgeloste reguläre Turnierbäume |
| 2. Kleinste spielbare Saison | Clubentscheidungen früh prüfen | Drei reguläre Acht-Team-Turniere, Major nach aktuellem Ranking, Budgettöpfe und negative Kasse samt Darlehens-/Game-Over-Regel; knapper Turnier-Nachbericht |
| 3. K: Entwicklung und Training | Spielerentscheidungen erhalten langfristige Folgen | Attribut-, Dispositions- und Map-Wissensentwicklung mit sichtbarem Saisonverlauf |
| 4. L: Verträge, Free Agents, Transfers | Kaderplanung wird zur Managerentscheidung | Vertragsenden, Angebote, AI-Kaderpflege und Budget wirken über mehrere Saisons |
| 5. L: Große Welt und Turnier-/Sponsorentiefe | Belohnungs- und Risikokreislauf vertiefen | 50 Teams, sechsmonatige Saison, Tier-Einladungen, freiwillige Turnieranmeldung, Preisgelder und Sponsoren |
| 6. M: Performance nach Messung | Wochenvorschub bleibt angenehm | Batchvergleich voller Engine gegen eventuelles validiertes LOD |
| 7. N/O: Savegames und UI | Längere Spielstände bedienbar machen | Speichern/Laden und kompakte Manageransichten ohne verlorene Weltzustände |
| 8. P/Q: Content, Staff-Ausbau, HQ, Datenbanken | Tiefe und Wiederspielbarkeit | Spielerische Abnahme über mehrere Startseeds und Saisons |

**Reihenfolge als Abhängigkeit, nicht als starres Gesetz:** Die drei Budgettöpfe, Warnungen, negative Kasse und ein einfacher Office-Screen gehören bereits zu Schritt 2. In diesem Testformat spielen alle acht Teams die vier Turniere; Turnierwahl und Einladungen werden erst mit der größeren Welt nötig. Eine einfache Trainingsentscheidung gehört früh dazu, auch wenn das volle Entwicklungssystem in Schritt 3 folgt. Die schnelle Matchsimulation darf die Match Engine zunächst vollständig durchlaufen; M beginnt mit Messung in Schritt 0 und optimiert nur bei Bedarf. N beginnt mit sauberen IDs und versionierten Daten, obwohl SQLite später kommen kann. Der vollständige Taktik-Editor ist kein Gate für die erste Saison.

## 4. Technische Kandidaten und Arbeitsmittel

- **Java + bestehende Gradle-Module** beibehalten. Ein eigenes Manager-/World-Modul kann Kalender, Ökonomie und Entwicklung tragen und von der reinen Match Engine abhängen; die Engine hängt weiterhin weder von UI noch Datenbank ab. Gradle unterstützt getrennte Subprojekte: <https://docs.gradle.org/current/userguide/multi_project_builds.html>.
- **JSON für Daten/erste Spielstände**, entsprechend der vorhandenen Roadmap; später **SQLite** für längere Spielstände und Historien. SQLite-Transaktionen sind für konsistente Wochenupdates und Geldflüsse nützlich: <https://www.sqlite.org/lang_transaction.html>.
- **JavaFX** liegt nahe, weil es bereits einen JavaFX-Viewer gibt; endgültig erst nach einem kleinen UI-Prototyp entscheiden. Einstieg und Gradle-Anbindung: <https://openjfx.io/openjfx-docs/>.
- **JUnit und Batch-Runner** für Regeln, Seed-Reproduzierbarkeit, Turnierkalender, Bilanz-Invarianten und viele Saisons. Einzelne Balancezahlen nicht als starre Testwerte verankern: <https://docs.junit.org/5.13.1/user-guide/index.html>.
- **CSV/Plots aus dem vorhandenen Batch-/Tooling-Bereich** für Wachstumsverteilungen, Tierwechsel, Sponsoren-/Finanzlage und die spätere LOD-Prüfung. Vor neuen Abhängigkeiten zunächst die schon vorhandenen Repo-Werkzeuge nutzen.
- **Hilfreiche Aufgabenteilung:** Du entscheidest Wachstumskurven, Economy-Trade-offs, Ranking und Spielgefühl. Klar spezifizierte Loader, UI-Listen, Datenbankzugriff und Auswertungswerkzeuge können getrennt gebaut und anschließend gegen die Sim geprüft werden.

## 5. Konkrete Anbindung an die bestehende Engine (Repo-Sichtung vom 10. Oktober 2026)

**Grenze:** Ein neuer Manager-/World-Bereich besitzt Clubs, Verträge, Clubkasse, Kalender, Turniere und Ranking. Für eine angesetzte BO-Serie baut ein Adapter daraus einen **unveränderlichen Match-Snapshot**. Die Engine besitzt Veto, Ingame-Economy, Runden, Taktiken und Matchausgang. Danach übersetzt der Adapter das Ergebnis zurück in die Manager-Welt. `engine` erhält keine Abhängigkeit von Manager, Datenbank oder UI.

| Übergabe | Vorhandene Stelle | Konkrete Manager-Aufgabe |
|---|---|---|
| Clubkader → Match | [`TeamRoster`](https://github.com/Unofficialret3/CSManager/blob/main/engine/src/main/java/io/github/unofficialret3/cssim/engine/core/TeamRoster.java), [`RoundSetup.PlayerSetup`](https://github.com/Unofficialret3/CSManager/blob/main/engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSetup.java) | Genau fünf aktive Spieler je Team in stabiler Slot-Reihenfolge übergeben: Match-ID, Attribute, Disposition, Rolle, Spawn und IGL. Ersatzbank bleibt im Manager. Match-lokale `PlayerId`s auf dauerhafte Karriere-Spieler-IDs abbilden; Kader- und Werteänderungen erst zwischen Serien. |
| Sieben Maps und Pläne → BO | [`FullMatchSetup`](https://github.com/Unofficialret3/CSManager/blob/main/engine/src/main/java/io/github/unofficialret3/cssim/engine/core/FullMatchSetup.java), [`RoundTactics`](https://github.com/Unofficialret3/CSManager/blob/main/engine/src/main/java/io/github/unofficialret3/cssim/engine/tactics/RoundTactics.java) | Für jede Pool-Map einen gültigen `RoundSetup` mit demselben aktiven Kader/Werten und map-spezifischen Rollen, Spawns, Planangeboten und IGL-Profilen bereitstellen. `FullMatchSetup` prüft die Konsistenz. Die sieben Pool-Slots gehören zum Veto der bestehenden Engine; ein einzelnes BO1 benötigt trotzdem den Pool. |
| Content laden → Manager-Match | [`MatchInputs.load` und `withSetup`](https://github.com/Unofficialret3/CSManager/blob/main/batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchInputs.java) | Waffen, Rollen, Regeln, AI-Gewichte und Map-Content einmal laden und das bisher fest eingebaute Demo-Setup (`alpha`/`bravo`) durch einen pro Begegnung gebauten Snapshot ersetzen. `withSetup` ist schon vorhanden, aber der Karriere→`RoundSetup`-Adapter fehlt. |
| Entscheidungen und Tempo | [`Engine.series(...)`](https://github.com/Unofficialret3/CSManager/blob/main/engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java#L285-L325), [`MatchSession`](https://github.com/Unofficialret3/CSManager/blob/main/batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchSession.java) | Einen Seed pro Serie und Map-Veto-Präferenzen übergeben. Veto, Seitenwahl, Buy und Rundentaktik bei manueller Steuerung einreichen oder Empfehlungen akzeptieren. Zuschauen und schnell simulieren unterscheiden sich primär im Konsumtempo; bei identischen Eingaben/Seed darf das Ergebnis nicht abweichen. |
| BO-Ergebnis → Ranking/Wirtschaft | [`seriesWinner`, `seriesScore`, `isAborted`](https://github.com/Unofficialret3/CSManager/blob/main/engine/src/main/java/io/github/unofficialret3/cssim/engine/core/Engine.java), [`MatchStatistics`](https://github.com/Unofficialret3/CSManager/blob/main/batch/src/main/java/io/github/unofficialret3/cssim/batch/MatchStatistics.java) | Nach **abgeschlossener, nicht abgebrochener** Serie Sieger und Statistiken lesen, Match-IDs zurückübersetzen und genau einmal Rankingänderung, Turnierfortschritt und Preisgeld verbuchen. Ein Sicherheitsabbruch darf keinen Sieger oder Rankingpunkt erfinden. |
| Ansicht und Replay | [`MatchApp`](https://github.com/Unofficialret3/CSManager/blob/main/viewer/src/main/java/io/github/unofficialret3/cssim/viewer/MatchApp.java), [`FullMatchReplay`](https://github.com/Unofficialret3/CSManager/blob/main/engine/src/main/java/io/github/unofficialret3/cssim/engine/replay/FullMatchReplay.java) | Die bestehende JavaFX-Matchansicht und den gemeinsamen `MatchSession` als Ausgangspunkt nutzen; aktuell ist Team A das kontrollierte Team. Replays benötigen Seed, akzeptierte Entscheidungen und **den damaligen unveränderten Match-Content**. Später trainierte Werte dürfen alte Replays nicht unbemerkt verändern. |

**Zwei verschiedene Geldsysteme und Ratings:** `EconomyLedger` in der Engine verwaltet das Geld für Waffen/Käufe **im Match**. Gehälter, Transfers, Darlehen und Preisgelder werden ausschließlich im Club-Ledger gebucht. `RatingRules` berechnet ein Projekt-*Spielerrating* aus Statistiken; unsere laufend aktualisierte *Teamrangliste* ist eine eigene Managerregel und wertet eine ganze BO-Serie als genau ein offizielles Ergebnis.

**Noch keine fertige Engine-Eingabe:** Map-Wissen aus Training und ein möglicher HQ-/Ausrüstungsbonus auf effektive Matchwerte sind derzeit keine fertigen Felder des `RoundSetup`. Persönlichkeit, Scouting, Coach und Potenzial können zunächst vollständig im Manager bleiben; sie wirken zwischen Serien auf Entwicklung oder Anzeige. Falls Map-Wissen beziehungsweise Equipment während eines Matches wirken soll, ist dafür später ein expliziter, dokumentierter und replaybarer Eingabeweg nötig. Keinen versteckten Flat-Bonus in der AI oder im Viewer verteilen.

**Modulwahl für den Anfang:** Ein `manager`-Modul mit einem `ManagerMatchAdapter` kann die bestehenden `batch`-Bausteine `MatchInputs`, `MatchSession` und `MatchStatistics` verwenden; `batch` hängt bereits von `engine` ab, `viewer` von beiden. Erst wenn der Manager stabil läuft, lohnt sich gegebenenfalls das Herauslösen dieser gemeinsam genutzten Match-Bausteine aus dem CLI-orientierten `batch`-Modul. UI-Technik bleibt separat entscheidbar; Figma kann Screens entwerfen, ohne die Engine-Schnittstelle zu ändern.

**Erste überprüfbare Integration:** Ein einziges BO mit zwei generierten Clubs vorbereiten → dieselbe Serie einmal automatisch und einmal mit Zuschauer-Tempo/identischen Eingaben ausführen → Sieger, Serienstand, zehn Spielerstatistiken und Event-Hash vergleichen → Rangliste nur nach abgeschlossenem BO einmal aktualisieren → gespeichertes Replay mit dem damaligen Snapshot wiederholen. Danach die vier Acht-Team-K.-o.-Turniere des Monats durch denselben Adapter laufen lassen (bei sieben Serien pro Turnier insgesamt 28 BOs) und Laufzeit messen. Das Repo-README hält die J-Gates 4–6 weiterhin offen; diese Integration behauptet ihre Abnahme nicht.

## 6. Entscheidungsstand und Fragen für die nächste Runde

**Jetzt entschieden:** Clubleitung als Schwerpunkt; frei veränderbare Geldtöpfe für Transfers, Gehälter und Operations; Gehälter können Schulden auslösen, danach Darlehen oder Game Over; eigene Spielerwerte offen, Gegnerwerte als Scoutingintervalle; globale Sterne; BO-Serie als Rankingereignis und sofortige Rangaktualisierung; Einladungsprüfung am Stichtag; Potenzial nicht garantiert; Coach als allgemeiner und teils spezialisierter Entwicklungshelfer, Scout für Tempo/Genauigkeit; Geldfunktion im Dev-Modus; drei Matchmodi. **Prototyp:** acht Teams, vier Wochen, drei zufällig gesetzte reguläre Turniere, Major-Setzliste nach offiziellem Ranking. **Endziel:** sechsmonatige Saison mit Major und anschließender Transferphase. Turnierdichte ist ein Wunschwert.

**Noch zu entscheiden:**

1. **Budgettöpfe und Schulden:** Eine gemeinsame Clubkasse mit drei frei veränderbaren Zuweisungen ist der aktuelle Vorschlag. Wie verbindlich sind diese Töpfe, wenn eine Zahlung fällig wird? Welche Darlehen stehen beim negativen Kontostand zur Wahl?
2. **Potenzial:** harter Deckel oder weiche individuelle Entwicklungskurve; welche Rolle spielen Trainingszeit, Spielpraxis, Alter, Persönlichkeit und Zufall? Wie soll Potenzial in Scoutberichten aussehen?
3. **Scouting/Sterne:** Breite und Dauer der Anfangsintervalle, Verengung nach Scoutqualität, Unsicherheit von Gegnersternen und globale Sternschwellen. Werden Gegnerskills jemals exakt bekannt?
4. **Training/Maps:** Zahl der Entscheidungen pro Woche und konkret nutzbare Map-Wissens-Effekte nach der laufenden Engine-Arbeit.
5. **HQ-Bonus:** direkter kleiner effektiver Matchwert, Entwicklungsbonus oder beides? Welche technische Schnittstelle erlaubt einen transparenten, begrenzten Ausrüstungseffekt?
6. **Punkte und Turniere:** Das aktuelle Ranking setzt das Major. Die Punkteformel und der Gleichstandbrecher bei identischem Rankingwert sind noch offen. Für die große Welt bleiben Zahl/Länge pro Tier, Qualifikation für den Major, Wege aus unteren Tiers und Tragfähigkeit freiwilliger Teilnahme offen.
7. **Darlehen/Game Over:** Kreditlimit, Zinsen, Rückzahlung, Mahnfrist und Insolvenzzeitpunkt.
8. **Matchtag/Performance:** Wie lange darf eine sechsmonatige Saison beim schnellen Simulieren technisch dauern? Welche Unterschiede zwischen Zuschauer- und Schnellmodus wären akzeptabel?

**Nächste gemeinsame Vertiefung:** erst die Regeln für Geldtöpfe und die wirtschaftlich tragfähige Saison festlegen; danach Scouting/Potenzial und die konkrete Trainingswirkung getrennt entwerfen. Diese Datei bleibt eine erweiterbare Sammlung, kein eingefrorener Implementierungsplan.
