oka# Roadmap 2 – CS-Manager

**Stand:** aktive Manager-Roadmap ab 10. Oktober 2026; offene Regeln werden schrittweise konkretisiert.
**Basis:** [roadmap.md](roadmap.md), besonders Block K–Q und die Entscheidungen zu Attributen, Maps und IGL.
**Ziel dieser Datei:** Ideen sammeln, Zusammenhänge sichtbar machen und eine vorläufige Reihenfolge festhalten. Zahlen und Formeln sind Vorschläge, keine beschlossenen Balancewerte.

**Phasenwechsel (Projektinhaber, 2026-10-10):** Wir arbeiten jetzt in Roadmap 2 / Manager (K+). Diese Datei konkretisiert den Manager-Backlog; die ursprüngliche Roadmap bleibt die Quelle für Engine-Architektur, Determinismus und Modulgrenzen. Gate 4 wurde mit dokumentierten Einschränkungen akzeptiert, Gate 5 lokal auf macOS geschlossen. Gate 6 (menschliche Spielgefühl-Abnahme) bleibt im [A–J-Abnahmeprotokoll](docs/j/THROUGH-J-COMPLETION.md) offen; der Phasenwechsel ist kein Nachweis dieser Abnahme. Erster Arbeitsbereich ist die Manager-Anbindung und der Acht-Team-/Vier-Wochen-Prototyp aus §3 und §5.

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
folgten (siehe unten).

**Ausführungsstand Schritt 5B (2026-10-17):** Sponsorenverträge, AI-Insolvenzbehandlung
(Freigabe, Verkauf, Neustart mit Kapitalspritze) und ein Wirtschafts-Harness sind umgesetzt;
Evidenz in [STEP-5B-ACCEPTANCE](docs/manager/STEP-5B-ACCEPTANCE.md).

**Ausführungsstand Schritt 5C (2026-10-18):** Die große Welt ist technisch umgesetzt:
50 Clubs in fünf rangbasierten Tiers, Ranking mit Deckel 1000, 26-Wochen-Saison mit
Wochen-Blöcken, Standard-/Groß-/Major-Turniere mit Schweizer Phasen, Einladungen mit Gästen
und Absagen, Preisgeldtabellen, verdecktes Potenzial, wertbasierte Ablösen, 20 Extra-Free-Agents
und eine Spielhistorie (jede Serie mit allen `MatchStatistics`-Feldern, Platzierungen, Titel).
Jede Serie läuft im Produkt auf der echten Engine; **Optimierung später:** etwa 1 900 Serien je
Saison (Messung mit verkürzten Serien: 100 s je 28 Serien ⇒ rund 2 h einthreadig; Hintergrundserien
dürfen über Matches parallelisiert werden); LOD nur nach Vergleich mit Vollsimulation (Abschnitt E, M).
Evidenz und offene Punkte in [STEP-5C-ACCEPTANCE](docs/manager/STEP-5C-ACCEPTANCE.md); menschliche
Abnahme der Bedienung steht aus.

**Ausführungsstand Schritt 6 (2026-10-30):** Gemessen mit der echten, volllangen Engine: eine Turnierwoche
der großen Welt (92 Serien) kostet 139 s einthreadig, davon Engine 99 %, Manager 1 %. Hintergrundserien laufen
jetzt parallel (`ParallelSeries`) mit **identischem** Ergebnis wie sequentiell (Snapshot-Hash als Wächter,
Verbrauch in kanonischer Reihenfolge): 58–72 s auf 8 Threads, begrenzt durch die Abhängigkeiten der Runden.
Fortschrittsanzeige und Stopp im Manager, `CareerCli --threads`. Kein LOD (Owner-Entscheidung „du entscheidest“:
die Vollsimulation bleibt einzige Ergebnisquelle). Laden 3,5 s und 64 MB je Saison bleiben, Kosten stecken im
Replay-Hash der Engine. Evidenz: [STEP-6-ACCEPTANCE](docs/manager/STEP-6-ACCEPTANCE.md).

## 1. Spielidee und Leitplanken

Du leitest einen fiktiven CS-Club durch mehrere sechsmonatige Saisons. Die zentrale Schleife ist: Gelder auf Bereiche verteilen → Kader und Entwicklung planen → Turniere auswählen → Matches steuern, ansehen oder simulieren → Einnahmen, Ranking und Entwicklung auswerten → nächste Woche. Jede Saison endet mit einem Major; danach folgen Transferphase und neue Saison. Clubleitung und wirtschaftliche Entscheidungen stehen im Vordergrund, Training und Taktiken bleiben bedeutsam.

- **Match Engine bleibt die Quelle für Matchausgänge.** Managerdaten liefern Kader, Skills, Map-Wissen und Taktiken an die bestehende Engine; diese liefert Ergebnis, Statistiken und Ereignisse zurück. Kein zweites frei erfundenes Siegchancenmodell für reguläre Spiele.
- **Können, Stil und Karriere trennen.** Match-Attribute bleiben intern 0–100. `Disposition` beschreibt Spielerneigungen, Rollen sind Zuweisungen, `Personality` steuert Entwicklung und Karriere. Ein neuer Zahlenwert bekommt nur dann einen Platz, wenn er eine nachvollziehbare Mechanik hat.
- **Fiktive Szene zuerst.** Generierte Spieler und Teams; reale Demos dienen der Kalibrierung. Reale Namen/Roster sind wie in der alten Roadmap ein optionales spätes Thema.
- **Eine kleine, spielbare Saison zuerst.** Zum Testen ist die erste Saison **ein Monat mit acht Teams**; die angestrebte Endfassung bleibt bei sechs Monaten und zunächst 50 Teams. Der volle Umfang mit Sponsoren, Staff, Gebäude, Editor und komplexer Transfer-KI folgt schrittweise.
- **J-Stand berücksichtigen.** Gate 4 ist mit Einschränkungen akzeptiert; Gate 5 ist lokal geschlossen, Cross-OS-Abnahme bleibt zurückgestellt. Der [Gate-5-Bericht](docs/j/gate5/REPORT.md) dokumentiert Messungen und Grenzen. Gate 6 bleibt offen. Die Manager-Integration prüft ihre konkreten Snapshots, Replay/Seed und Laufzeit auf dieser Basis.

## 2. Gesammelte Features

### A. Spieler, Entwicklung und angezeigte Stärke (altes K)

- **Drei Entwicklungspfade aus der alten Roadmap:** Match-Attribute (mit Alter, Entwicklung, Höhepunkt, Abbau), `Disposition` (Rollen-Coaching, altersabhängige Formbarkeit und mögliches Scheitern) und Map-Wissen (Trainingszeit pro Map). Dazu Form und Moral. `Personality` wie Determination, Professionalism und Ambition bleibt außerhalb der Match Engine.
- **Anzeigen (entschieden):** intern bleiben Match-Attribute bei 0–100. Eigene Spieler zeigen ihre genauen Werte offen; gegnerische Spieler ohne Scouting nur Schätzbereiche, beispielsweise `Aim 55–65`. Sterne dienen als **globale** Übersichtsskala mit derselben Bedeutung in allen Tiers. Die genaue Umrechnung und die Darstellung unsicherer Gegnersterne müssen noch festgelegt werden; Sterne sollen keine präzise verdeckte Information verraten.
- **Potenzial (entschieden, Details offen):** jeder Spieler (auch die bestehende Acht-Team-Welt) erhält einen **verdeckten Potenzialwert**, der die Entwicklung beeinflusst; er stammt aus einer eigenen Seed-Domäne, damit bestehende Attribute und Goldhashes unverändert bleiben. Gegner sehen nur eine Scouting-Schätzung; kein garantierter Endwert und kein zweiter Match-Stat. Entwicklung bleibt zusätzlich von Alter, Training, Persönlichkeit, Spielpraxis und Zufall abhängig. Heute werden Vereinsspieler mit je 50–80 pro Attribut (Alter 18–28, Persönlichkeit 50/50/50), Start-Free-Agents mit 45–75 (Alter 20–32), Prospects mit 35–65 (16–20) erzeugt; es gibt noch kein Potenzialfeld.
- **Generierung:** Datenformat für fiktive Spieler und Teams, reproduzierbarer Seed, Rollen-/Stilvielfalt, Altersverteilung, realistische Qualitätsunterschiede und neue Prospects, damit die Szene über Jahre nicht ausstirbt. Eigene Datenbanken später über dasselbe validierte Importformat; Savegames speichern ihre Welt unabhängig von späteren Content-Änderungen.

### B. Training, Coach, Maps und Taktiken

- **Training:** begrenzte Wochenzeit auf Match-Attribute, Disposition/Rollen, Map-Wissen, Taktiken und gegebenenfalls Regeneration verteilen. Fortschritt klein, messbar und mit abnehmendem Ertrag; Training konkurriert mit Spielbelastung. Auch bei starkem Finanzfokus muss Spielerentwicklung eine wirksame Clubentscheidung bleiben. Trainingsslots und konkrete Map-Effekte können erst nach der laufenden Engine-Arbeit festgelegt werden.
- **Coach als erster Staff-Posten:** ein guter Coach erhöht allgemein den Entwicklungs-/XP-Ertrag und kann ein oder zwei Stärken für bestimmte Trainingsarten haben. Der genaue Multiplikator und seine Wechselwirkung mit Potenzial werden später kalibriert. Ein Scout verkürzt Scoutingdauer und verengt die Unsicherheitsspannen gegnerischer Attribute. Ein Analyst für Gegnerreports bleibt eine optionale spätere Rolle.
- **Map-Pool:** Favoriten und Perma-Bans ergeben sich aus Spielerwissen, map-spezifischer Taktikabdeckung und Veto-Entscheidungen. Entsprechend der alten Roadmap verbessert Map-Wissen vor allem Inferenz, Timing und Utility; kein flacher Aim- oder Duellbonus. Prüfen, welche dieser Schnittstellen in J wirklich vorhanden sind, bevor Map-Training Effekte bekommt.
- **Taktiken:** bestehende Map-Pläne und IGL-Vorschläge aus Block I/J zuerst in einem einfachen Manager-Screen auswählen, zuweisen und für das Match bereitstellen. Ein vollwertiger Taktik-Editor ist späterer Ausbau; vorhandene Pläne, Archetyp-Tags und Runden-Override weiterverwenden. Eigene Pläne müssen zum Map-Pool und zum IGL-Stil passen.
- **Scouting:** ein Scoutauftrag benötigt Zeit und Ressourcen. Danach werden einzelne Schätzintervalle wie `55–65` enger; der tatsächliche Wert des Gegners ändert sich dabei nicht. Ohne Auftrag bleiben Unsicherheiten sichtbar. Ein kurzer Gegnerbericht könnte bekannte Veto-Tendenzen und Spielstile zeigen und später die bestehende `OpponentTendency`-Struktur nutzen. Es bleibt offen, ob ein langer Auftrag jedes Attribut exakt enthüllen kann.

### C. Teams, Ranking, Tiers und Turniere (altes L)

- **Startidee (entschieden):** 50 Teams. Plätze 1–10 = S, 11–20 = Tier 1, 21–30 = Tier 2, 31–40 = Tier 3, 41–50 = Tier 4; die Tiers folgen unmittelbar der aktuellen Platzierung. Die Tiergrenzen sind eine Anzeige und ein Werkzeug für Einladungen und Preisgelder, keine separate Matchstärke. Der Spieler wählt zu Beginn eines der 50 Teams (Team erstellen später). Details: `docs/superpowers/specs/2026-10-18-manager-step-5-world-calendar-design.md`.
- **Rankingpunkte (entschieden):** ganze Punkte, Elo-artig, eine BO-Serie = ein Ereignis. Start gleichmäßig von 1000 (stärkstes Team nach Mittel der Top-5-Attribute) bis 100. Niemand darf über 1000; ein Führender bei 1000 gewinnt nichts mehr, der **Verlierer verliert aber mindestens 1 Punkt**. Nie unter 0. Ein Team überholt ein anderes nur mit **mehr** Punkten; bei Gleichstand bleibt das zuvor vorne liegende Team vorne. Etwa 60 Punkte Transfer bei gleichen Teams (Vorschlag).
- **Ranking (entschieden):** die BO-Serie ist genau **ein** offizielles Rankingereignis. Nach jedem abgeschlossenen offiziellen BO wird das ratingähnliche Ranking aktualisiert; die Tiers folgen unmittelbar der aktuellen Platzierung. Gegnerstärke und eventuell Format können die Punktänderung beeinflussen, ohne einzelne Maps noch einmal zu zählen. Turnierpreisgeld und Rankingpunkte bleiben getrennte Ergebnisse.
- **Einladungen (entschieden):** keine Anmeldegebühr. Einladungstag = Anmeldeschluss = 7 Tage vor Start; die Setzliste wird zu diesem Zeitpunkt aus dem dann aktuellen Ranking fixiert und von späteren Rangwechseln nicht verändert. Eingeladen wird **zufällig (deterministisch aus Seed) innerhalb des Tiers**; lehnt ein menschlicher Club ab oder bleibt ein Platz frei, rückt das nächste noch nicht eingeladene Team des Tiers nach, danach das nächstniedrigere Tier. Ein bereits in einem überlappenden Block gebuchtes Team wird übersprungen. Ein Standardturnier hat 12 Teams: 8–10 aus dem eigenen Tier, bis zu 1 aus dem höheren und 1–2 aus dem niedrigeren Tier (**Gäste immer**, damit Teams mehr verdienen, Krisen überstehen und größere Ranking­sprünge machen können). Der Club entscheidet, welche Einladungen er annimmt; ausgelassene Turniere bedeuten entgangene Einnahmen.
- **Saison und Kalender (entschieden):** 26 Wochen. Wochen 1–3 sind Pause und Transferphase (auch zu Karrierebeginn), Wochen 4–23 reguläre Turniere, Wochen 24–26 das Major (eine Phase pro Woche; es pausiert alle anderen Turniere), danach wieder 3 Wochen Transferphase. Jede Woche hat zwei Blöcke (A = Wochenende); ein Turnier belegt einen Block, ein Team spielt höchstens ein Turnier je Block, also **zwei pro Woche möglich**. Vorschlag Block je Tier: S, T2, T4 = A; T1, T3 = B (benachbarte Tiers kollidieren nie). Höchstens **4 Turniere pro Woche** weltweit (ein Tier pausiert reihum). Wochen ohne Turnier buchen weiter Löhne. Reisezeit, Belastung und Kosten bleiben sichtbar.
- **Standardturnier (entschieden):** 12 Teams, zwei Gruppen à 6 (Snake-Setzung nach Ranking), **Schweizer System über 3 Runden je Gruppe, BO1**, Top 3 je Gruppe weiter (Gleichstand: Buchholz, dann Setzplatz). Playoffs: Gruppenersten direkt ins Halbfinale; A2 gegen B3, Sieger gegen B1; B2 gegen A3, Sieger gegen A1. BO3, Finale BO5, **kein Spiel um Platz 3** (beide Halbfinalverlierer teilen sich Platz 3/4). 23 Serien.
- **Große Turniere (entschieden):** ersetzen die Standardturniere der zwei am stärksten betroffenen Tiers (die meisten Teilnehmer). Variante 16 Teams (S + Tier 1) nur Playoffs, 1 gegen 16 usw. (15 Serien), oder bis 24 Teams mit 4 Gruppen und folgenden Playoffs (Vorschlag: Gruppenerste mit Freilos). Etwa monatlich im S-Tier; auch in niedrigeren Tiers (reihum, etwa alle 6 Wochen, Vorschlag), damit Teams aufsteigen können.
- **Major (entschieden):** 32 Teams = Ränge 1–32, Setzliste eine Woche vor Phase 1 **eingefroren**. Phase 1: Ränge 17–32, Schweizer System bis 3 Siege / 3 Niederlagen (BO1, Entscheidungsspiele BO3), 8 Teams kommen weiter. Phase 2: diese 8 + Ränge 9–16; Phase 3: diese 8 + Ränge 1–8. Die 8 Teams mit 3 Siegen spielen Playoffs: Setzung nach Bilanz, Buchholz, Setzplatz = 1–8, 4–5, 2–7, 3–6 (3-0 gegen 3-2); die beiden 3-0-Teams treffen frühestens im Finale.
- **Preisgeld (entschieden, Zahlen teils Vorschlag):** Verteilung nach Platzierung: 12er-Turnier Sieger 60 %, Finalist 15 %, Halbfinalverlierer je 6 %, Viertelfinalverlierer je 3 %, Gruppenaus je etwa 1,17 %; gleiche Platzierung = gleicher Anteil. Pools: Major 2 Mio., S-groß 1,5 Mio., S-Standard 1 Mio.; Vorschlag für T1/T2/T3/T4 Standard 500k/250k/120k/60k, groß 800k/400k/200k/100k (später anpassbar). **Geldmaßstab:** diese Pools sind ~25× größer als die heutigen; Löhne, Startkasse und Sponsoren werden mit einem globalen Faktor skaliert und mit dem Wirtschafts-Harness kalibriert (6 Saisons × 16 Seeds ≥ 90 % Überleben).
- **Saisonprototyp:** vier Wochen, acht Teams; in Woche 1–3 jeweils ein reguläres Turnier mit allen acht Teams und **zufällig ausgeloster Setzliste**, um Rankingpunkte zu sammeln. In Woche 4 ein Major mit allen acht Teams; das **aktuelle offizielle Ranking nach Woche 3** bestimmt dort die Setzliste. Es gibt für diesen Zweck keine separate Saisontabelle. Zum Teststart können alle Teams denselben Rankingwert haben; die BO-Ergebnisse verändern ihn fortlaufend. Der Vorschlag für einen möglichst kleinen Prototyp ist K.-o.-Format mit sieben BO-Serien je Turnier; ob die regulären Turniere später eine Gruppenphase erhalten, bleibt offen. Alle acht Teams nehmen im Prototyp fest teil, während freiwillige Turnieranmeldungen zur großen Welt gehören.
- **Major-K.-o.-Baum:** im Viertelfinale `#1 gegen #8`, `#4 gegen #5`, `#2 gegen #7`, `#3 gegen #6`. Die Sieger der ersten beiden Paarungen treffen in einem Halbfinale aufeinander, die der letzten beiden im anderen. So können `#1` und `#2` frühestens im Finale aufeinandertreffen. Setzliste einmal nach Abschluss von Woche 3 fixieren; Major-Ergebnisse ändern sie nicht nachträglich. Ein eindeutiger Gleichstandbrecher und die genaue Punkteformel sind noch offen.
- **Weltwoche:** AI-Teams erhalten Kader, Verträge, Trainingspläne und geplante Matches. Ein konsistenter Kalender verhindert Doppelbelegungen, verarbeitet die Serienergebnisse in eindeutiger Reihenfolge und erzeugt Einladungs-Snapshots am Stichtag. Neue Prospects und ausscheidende Spieler halten die Welt in Bewegung.
- **Wichtiger Test:** mehrere simulierte Saisons ohne Spielersteuerung laufen lassen: Teams bewegen sich zwischen Tiers, Spielerkader bleiben gültig, Turnierplätze werden gefüllt und die Szene kollabiert finanziell nicht.

### D. Budget, Verträge, Transfers und Sponsoren

- **Finanzen als Entscheidungsdruck (entschieden):** im Office-Screen stehen die gesamte Clubkasse, ihre Aufteilung und eine Vorschau. Der Spieler kann Mittel jederzeit zwischen mindestens **Transfers**, **Gehältern** und **Operations** umschichten. Gehälter für Spieler/Staff werden dem Gehaltstopf, Ablösen dem Transfertopf, HQ und später gegebenenfalls Reise/Hotel Operations zugeordnet. Preisgelder und Sponsoren speisen die Clubkasse. Vorschlag zur Buchung: Die Töpfe sind Zuweisungen innerhalb **einer** Kasse. Ist nur der Gehaltstopf zu klein, kann man aus anderen Töpfen umschichten; echtes Minus entsteht erst, wenn die **gesamte** Clubkasse für eine fällige Zahlung nicht reicht. Die Zahlung wird trotzdem gebucht und erzeugt Schulden. Gebundene künftige Gehälter und fällige Ausgaben stehen in der Vorschau, damit Geld nicht versehentlich doppelt verplant wird.
- **Gehaltsforderung (entschieden, 2026-10-18):** Ein Spieler fordert nicht nur nach Können. Titel erhöhen sein Gehalt (+4 % je Titelpunkt, ein Major zählt drei, höchstens +40 %: „bewährt“), der Rang des Clubs ändert es (−10 % beim bestplatzierten Club bis +15 % beim schlechtesten, linear nach Ranglistenplatz: gute Teams ziehen Spieler an). Gilt für Mensch und AI, Verlängerungen und Startverträge.
- **Verträge:** Laufzeit, Gehalt, Vertragsende, Angebote und gegebenenfalls Transferablösen. Einfache erste Regel für AI-Teams und Free Agents, damit Spieler verfügbar bleiben; Verhandlungstiefe später. Vertragsablauf muss auch ohne Eingriff des Nutzers handhabbar sein.
- **Freie Spieler und Spielerwert (entschieden):** Es gibt dauerhaft einen Überschuss an Free Agents (zunächst 20 Extra-Spieler, Alter 16–34, ältere als Veteranen ohne Team, teils mit höherem Potenzial als manche Stammspieler); sie kosten keine Ablöse und dürfen mehr als den Mindestlohn verlangen, wenn Können und Potenzial es rechtfertigen. Der **Spielerwert** ergibt sich aus Gehalt, Können, Alter und gewonnenen Titeln und bestimmt AI-Ablösen (ersetzt die pauschalen 4 Wochengehälter).
- **Transfers:** Free Agents zuerst, dann Verhandlungen mit Teams. Bewertungen sollten Können, Alter/Prognose, Rolle, IGL-Fit, Map-Pool, Vertragskosten und Budget gegeneinander abwägen; gleiche Spielerbewertung muss nicht für jedes Team gleich nützlich sein.
- **Sponsoren und Bekanntheit:** ein teambezogener Reichweiten-/Rufwert kann Vertragsangebote beeinflussen, mit Leistung, Tier und Turnierteilnahme als Inputs. Reputation nicht mit Matchranking gleichsetzen: Ein Sieg verbessert das Ranking unmittelbar, Bekanntheit und Sponsorenwert können träger reagieren. Erste Version mit wenigen klaren Verträgen und regelmäßigen Zahlungen; komplexe Ziele, Laufzeiten und Markenprofil später.
- **Headquarters/Equipment (offene Mechanik):** Investitionen aus Operations dürfen nach deinem Wunsch kleine **direkte** Boni geben, etwa bessere Maus → `+1 effektives Aim`; sie könnten alternativ Trainingsqualität, Scouting oder Regeneration verbessern. Ein eventueller Matchbonus muss offen angezeigt, klein und begrenzt sein und nur für ausgerüstete Spieler gelten. Er verändert nicht dauerhaft deren Grundattribut; so bleiben Können und Ausstattung unterscheidbar. Ob ein unmittelbarer Statbonus spielerisch gut funktioniert und wie er zur Engine passt, wird erst mit der J-Schnittstelle und Balancingtests entschieden. Sponsor-Sachleistungen könnten dasselbe Equipment bereitstellen.
- **Schulden und Spielende (entschieden im Grundsatz):** Eine fällige Gehaltszahlung bei leerer Clubkasse wird **nicht blockiert**, sondern macht den Kontostand negativ. Der Spieler erhält eine Warnung und muss dann ein verfügbares Bankdarlehen aufnehmen; ohne Darlehen folgt Game Over. Das Darlehen hebt den Kontostand, bleibt aber als eigene Verbindlichkeit mit späterer Rückzahlung bestehen. Kreditlimits, Zinsen, Fälligkeiten und die genaue Abwicklung dieser Entscheidung sind offen. Im ausdrücklich aktivierten **Dev-Modus** kann man sich jederzeit Geld geben, um Systeme auszuprobieren; diese Option gehört nicht in die normale Clubökonomie.

### E. Performance, Savegames, UI und Content (altes M–Q)

- **M – Hintergrundmatches:** (Entscheidung 2026-10-18: vorerst alle Serien mit der echten Engine; Schätzung ≈ 2 100 Serien pro Saison, mit der früheren Messung ≈ 2 h einthreadig — bei Vollserien neu messen. Optimierung/LOD später, Limits: AI-Marktrunde < 5 s, Speichern/Laden < 2 s.) zuerst Vollmatch-Kosten auf der tatsächlichen J-Engine und einer Managerwoche messen. Ein schnelleres Level of Detail erst bei echtem Bedarf und nur mit Vergleich gegen Vollsimulation über Ergebnisse **und** relevante Statistiken, Maps und Teamkonstellationen. Keine unabhängige Ergebnisformel ungeprüft einschleusen.
- **Spielhistorie (entschieden):** Die SQLite-Datenbank speichert zusätzlich jede Serie, jede Map und **eine Statzeile je Spieler und Map mit allen Feldern von `MatchStatistics`**, Titel, Transfers/Verträge und Rankinghistorie (keine Runden-Events; Replays entstehen aus Seed und Setup). Abfragen liefern die Karriere eines Spielers. Test-Datenbanken bleiben lokal und git-ignoriert.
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

**Detailplan für Schritt 1 und 2:** [Weltmodell, Wochenablauf und kleinste spielbare Saison](docs/superpowers/plans/2026-10-10-manager-step-1-2.md). Etappen A–C / Schritt 1 sind implementiert und technisch geprüft: [Abnahme und Messungen](docs/manager/STEP-1-ABC-ACCEPTANCE.md). Verwendete Prototypdefaults: BO3, Ranking 1000/K24/400, Club-ID-Tie-Break. Etappen D–F / Schritt 2 sind ebenfalls implementiert; ihre technische und lokale macOS-Abnahme sowie die verwendeten Finanzregeln sind in [Schritt-2-Abnahme](docs/manager/STEP-1-2-ACCEPTANCE.md) dokumentiert. Spielgefühl und langfristige Balance bleiben separat zu prüfen.

**Detailplanung für Schritt 3 und 4 (2026-10-11, zur Review):** [Gemeinsamer Designentwurf](docs/superpowers/specs/2026-10-11-manager-step-3-4-design.md), [Schritt 3 — Entwicklung und Training](docs/superpowers/plans/2026-10-11-manager-step-3-development-training.md) und [Schritt 4 — Verträge, Free Agents und Transfers](docs/superpowers/plans/2026-10-11-manager-step-4-contracts-transfers.md). Ausführungsmethode: **Superpowers SDD**. Die Pläne enthalten Aufgaben, Schnittstellen, Tests und Abnahmekriterien. Schritt 3A und der separat freigegebene begrenzte 3B-Scope sind implementiert und technisch reviewed; die menschliche Abnahme bleibt offen. Schritt 4 bleibt unbegonnen. Balancezahlen sind Reviewvorschläge. Map-Wissensentwicklung im Manager und die separat freizugebende Matchwirkung sind ausdrücklich getrennte Etappen.

| Schritt | Wozu? | Erstes prüfbares Ergebnis |
|---|---|---|
| 0. J-Gates und Manager-Anbindung prüfen | Stabile Eingaben und Ausgaben für den Manager | Ein fiktives BO mit gewähltem Roster/Plan liefert reproduzierbar Ergebnis und Statistiken; Kosten sind gemessen |
| 1. Weltmodell und Wochenablauf | Basis für alle späteren Features | Acht gültige Teams, vierwöchiger Kalender, BO-Punkte und reproduzierbar ausgeloste reguläre Turnierbäume |
| 2. Kleinste spielbare Saison | Clubentscheidungen früh prüfen | Drei reguläre Acht-Team-Turniere, Major nach aktuellem Ranking, Budgettöpfe und negative Kasse samt Darlehens-/Game-Over-Regel; knapper Turnier-Nachbericht |
| 3. K: Entwicklung und Training | Spielerentscheidungen erhalten langfristige Folgen | Attribut-, Dispositions- und Map-Wissensentwicklung mit sichtbarem Saisonverlauf |
| 4. L: Verträge, Free Agents, Transfers | Kaderplanung wird zur Managerentscheidung | Vertragsenden, Angebote, AI-Kaderpflege und Budget wirken über mehrere Saisons |
| 5. L: Große Welt und Turnier-/Sponsorentiefe | Belohnungs- und Risikokreislauf vertiefen | 50 Teams, 26-Wochen-Saison mit Blöcken, Tier-Einladungen (zufällig im Tier, Gäste), Standard-/große Turniere, Major mit Schweizer System, Preisgelder, Sponsoren und Spielhistorie |
| 6. M: Performance nach Messung | Wochenvorschub bleibt angenehm | Messung einer volllangen Woche der großen Welt; parallele Hintergrundserien mit identischem Ergebnis; danach erst ein eventuelles validiertes LOD — [Plan Schritt 6](#plan-schritt-6--performance-nach-messung) |
| 7. N/O: Savegames und UI | Längere Spielstände bedienbar machen | Speichern/Laden und kompakte Manageransichten ohne verlorene Weltzustände |
| 8. P/Q: Content, Staff-Ausbau, HQ, Datenbanken | Tiefe und Wiederspielbarkeit | Spielerische Abnahme über mehrere Startseeds und Saisons |

**Reihenfolge als Abhängigkeit, nicht als starres Gesetz:** Die drei Budgettöpfe, Warnungen, negative Kasse und ein einfacher Office-Screen gehören bereits zu Schritt 2. In diesem Testformat spielen alle acht Teams die vier Turniere; Turnierwahl und Einladungen werden erst mit der größeren Welt nötig. Eine einfache Trainingsentscheidung gehört früh dazu, auch wenn das volle Entwicklungssystem in Schritt 3 folgt. Die schnelle Matchsimulation darf die Match Engine zunächst vollständig durchlaufen; M beginnt mit Messung in Schritt 0 und optimiert nur bei Bedarf. N beginnt mit sauberen IDs und versionierten Daten, obwohl SQLite später kommen kann. Der vollständige Taktik-Editor ist kein Gate für die erste Saison.

### Plan Schritt 6 — Performance nach Messung

**Ergebnis (geplant 2026-10-18, umgesetzt 2026-10-29/30):** 6.0 gemessen, 6.1 gebaut (parallele Hintergrundserien, identisches Ergebnis), 6.4 gebaut (Fortschritt und Stopp), 6.2 und 6.3 nicht nötig bzw. zurückgestellt (Manager-Anteil 1 %, Speicher 27 MB je Saison), 6.5 (LOD) entfällt. Zahlen und Entscheidungen: [STEP-6-ACCEPTANCE](docs/manager/STEP-6-ACCEPTANCE.md). Der ursprüngliche Plan unten bleibt als Begründung stehen; die vier Owner-Fragen wurden so entschieden: Zielzeit unter 60 s je Woche (erreicht knapp, 58–72 s), kein LOD, Zielhardware 8 Kerne/16 GB, alle Serien bleiben in der Datenbank.


**Ziel:** Eine Spielwoche der großen Welt (rund 90 Serien, davon höchstens ein paar mit dem eigenen Club) bleibt bedienbar, **ohne** dass sich Matchausgänge, Determinismus oder Savegame-Inhalt ändern. Jede Verbesserung beweist ihre Gleichheit gegen den bisherigen Weg; ein schnelleres Ersatzmodell für Ergebnisse (LOD) kommt erst zuletzt und nur nach Vergleich mit der Vollsimulation (Leitplanke aus Abschnitt 1 und E, M).

**Ausgangslage (gemessen, Stand 2026-10-18):**

| Größe | Wert | Quelle |
|---|---|---|
| Serien je Saison | rund 1 800–1 900 (72 Turniere), je Woche etwa 90 | `LargeWorldSeasonTest` |
| Engine je Serie | 100 s je 28 **verkürzte** Serien ⇒ rund 3,6 s je Serie, rund 2 h einthreadig je Saison; volllange Serien der großen Welt **nicht gemessen** | Schritt 1/2, nur `LargeWorldControllerTest` lief auf der echten Engine |
| Manager-Aufwand je Serie ohne Engine | 12–16 ms (Snapshot bauen und hashen, Validierung); Saison mit Ersatzspieler 20–25 s CPU | Wirtschafts-Sweep |
| Speichern / Laden | 0,35 s / 3,5 s am Saisonende (Ziel Laden: 2 s); 64 MB Datei je Saison; Laden = Hash-Prüfung jedes Serien-Snapshots (jetzt parallel, einmal) | `CareerHistoryTest` |
| Speicher | acht Karrieren à sechs Saisons gleichzeitig brauchten über 2 GB; eine Karriere hält alle Serien und Journalbefehle der laufenden Saison sowie vollständige Staaten abgeschlossener Saisons | Wirtschafts-Sweep |

**Arbeitspakete (Reihenfolge = Abhängigkeit):**

1. **6.0 Messung zuerst (Gate M0).** `PerformanceHarness`: eine echte volllange Woche der großen Welt (alle ~90 Serien auf der echten Engine, 1/2/4/8 Threads), Zeit je Serie als Verteilung, Spitzenspeicher, Anteil Manager-Aufwand; Ergebnisse in `docs/manager/STEP-6-ACCEPTANCE.md`. Daraus folgt, welche der folgenden Pakete überhaupt nötig sind. Keine Änderung am Produktverhalten.
2. **6.1 Parallele Hintergrundserien mit exakt gleichem Ergebnis.** Die Determinismusregeln erlauben Parallelität **über Matches**. Spekulativ vorab simulieren: für alle aktuell bereiten, fälligen Serien ohne den eigenen Club werden Snapshot und Engine-Session auf einem Thread-Pool gerechnet; der Zustand verbraucht sie **streng in der kanonischen Reihenfolge** (zuerst fälliges Turnier, dann Serie), nimmt ein Vorabergebnis nur an, wenn der frisch gebaute Snapshot denselben Hash hat, und rechnet sonst inline nach. Damit sind Rankingreihenfolge, Journal und Ergebnisse byte-identisch zum sequentiellen Weg. Begrenztes Fenster (2× Kerne) wegen Ereignisströmen im Speicher. Abnahme: `FastSeries`-freier Vergleich Woche sequentiell gegen parallel (gleiche Hashes), Wanduhrzeit je Woche gemessen.
3. **6.2 Manager-Aufwand je Serie senken.** Nur Rechenweg, kein anderes Ergebnis: Snapshot-Hash ohne erneutes Serialisieren unveränderter Karten-Vorlagen (identischer Hash als Abnahme), `ManagerMatchAdapter.prepare`/`validateSnapshot` einmal je Woche für unveränderte Kader teilen, Journal- und Ergebnislisten ohne quadratische Kopien (Persistente Listen oder Block-Anhängen). Messziel: unter 5 ms je Serie.
4. **6.3 Savegame-Größe und Ladezeit.** Abgeschlossene Saisons als kompakter Archivzustand (Evidenz liegt in der Historien-Datenbank: Serien, Statistikzeilen, Platzierungen, Titel), nur die laufende Saison hält Journal und Ergebnisse im Speicher; Snapshot-Zeilen älterer Saisons nur auf Abruf wiederherstellen (lazy, Hash weiterhin bei erster Nutzung und im DEEP-Verifier geprüft); Rundenjournal-Verdichtung. Ziel: Laden unter 2 s am Saisonende, Datei unter 20 MB je Saison, Speicher einer Sechs-Saisons-Karriere unter 1 GB. Abnahme: `LargeWorldResumeTest` bleibt grün (gespeichert-und-geladen = ununterbrochen), `CareerVerifier` DEEP weiterhin möglich.
5. **6.4 Wochenvorschub in der Bedienung.** Fortschrittsanzeige und Abbruch/Fortsetzen für „andere Matches spielen“, Hintergrund-Thread bleibt UI-unabhängig; „Woche überspringen“ für Wochen ohne eigene Serie; Anzeige, wie viele Serien noch laufen. Abnahme: Desktopcheck mit Latenzmessung wie beim Instant-Modus (UI-Antwort unter 1,5 s während der Simulation) — braucht eine Desktop-Sitzung.
6. **6.5 LOD-Studie (nur wenn 6.0–6.4 nicht reichen).** Vergleich eines schnellen Serienmodells (z. B. kürzere Taktik-/Kampfauflösung für Serien ohne eigenen Club) gegen die Vollsimulation: Gewinnerverteilung nach Stärkeabstand, Rundenverteilung, **alle** `MatchStatistics`-Felder, Karten- und Teamkonstellationen, über Tausende Seeds, Batch-Ergebnis als Bericht. Ein LOD wird erst eingeschaltet, wenn die Abweichung gegen Schwellen aus Abschnitt E liegt und der Owner zustimmt; Änderungen an `combat/`, `perception/`, `ai/` brauchen ohnehin ausdrückliche Freigabe (CLAUDE.md). Bis dahin bleibt die Vollsimulation Standard und LOD wäre schaltbar (Option je Karriere, im Savegame vermerkt).

**Reihenfolge und Gates:** 6.0 → (6.1 und 6.2 unabhängig) → 6.3 → 6.4 → 6.5 nur bei Bedarf. Nach jedem Paket die vollständige Testsuite plus die Savegame-Gleichheit (Wochenhash sequentiell = parallel = geladen). Kein Paket darf den Weltzustand, Preisgelder, Ranking oder Statistiken verändern; jede Abweichung ist ein Fehler, kein Kompromiss.

**Nicht Teil von Schritt 6:** Spielbalance, neue Features, Änderungen der Engine-Regeln, neue Turnierformate. Menschliche Abnahme der Bedienung (Kalender, Einladungen, Historie) bleibt ein eigener, noch offener Punkt aus Schritt 5C.

**Offene Fragen an den Owner:** (a) Zielzeit für „andere Matches einer Woche spielen“ auf deiner Maschine (Vorschlag: unter 60 s bei 8 Kernen für volllange Serien); (b) darf ein späteres LOD überhaupt für Serien ohne den eigenen Club eingesetzt werden, oder bleibt die Vollsimulation Pflicht und nur Parallelität zählt; (c) Mindest-Hardware, für die Speicher und Wartezeit gelten sollen (Kerne, RAM); (d) soll die Historien-Datenbank mit der Zeit verdichtet werden dürfen (ältere Saisons nur noch Aggregate) oder bleiben alle Serien erhalten.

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

**Erste überprüfbare Integration:** Ein einziges BO mit zwei generierten Clubs vorbereiten → dieselbe Serie einmal automatisch und einmal mit Zuschauer-Tempo/identischen Eingaben ausführen → Sieger, Serienstand, zehn Spielerstatistiken und Event-Hash vergleichen → Rangliste nur nach abgeschlossenem BO einmal aktualisieren → gespeichertes Replay mit dem damaligen Snapshot wiederholen. Danach die vier Acht-Team-K.-o.-Turniere des Monats durch denselben Adapter laufen lassen (bei sieben Serien pro Turnier insgesamt 28 BOs) und Laufzeit messen. Gate 4 ist mit Einschränkungen akzeptiert und Gate 5 lokal geschlossen; diese Integration ersetzt die offene menschliche Gate-6-Abnahme nicht.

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

## Ausführungsstand Schritt 7/8 (2026-10-30)

Scouting-Abteilung (Stufen 0–3), bezahlte Scoutaufträge mit wöchentlich enger werdenden Schätzintervallen, abgeleiteter Posteingang und zwei neue Tabs sind umgesetzt und auf `main` (Nachweis: `docs/manager/STEP-7-8-ACCEPTANCE.md`, Regeln: `data/manager/management-v1.json`). Offen: HQ-/Ausrüstungsboni, Club-Profil/Ziele, Taktik-Auswahlbildschirm, Fenster-Abnahme durch den Menschen.

## Ausführungsstand Schritt 9 (2026-10-30)

Gegnerbericht, Vorstandsziele (Rang, Siegquote, Zahlungsfähigkeit) mit Geldbonus bei Erfüllung und Tab „Opponent & Board“ sind auf `main` (`docs/manager/STEP-9-ACCEPTANCE.md`). Entscheidung des Owners: alle Teams nutzen vorerst dieselben Taktiken; keine Taktikauswahl, keine Engine-Änderung. Offen: HQ-/Ausrüstungsboni, Club-Profil, Fenster-Abnahme durch den Menschen.

## Ausführungsstand Schritt 10 (2026-10-31)

Headquarters als Trainingsanlage (4 Stufen, +10 Coaching-Qualität je Stufe, Tab „Headquarters“) sind auf `main` (`docs/manager/STEP-10-ACCEPTANCE.md`). Keine Matchwirkung. Offen: Ausrüstungs-/Matchboni (Owner-Entscheidung plus Engine-Eingabeweg), Fenster-Abnahme durch den Menschen.

## Ausführungsstand Manager-UI (2026-10-31)

Komplette Manager-Oberfläche (Shell mit Navigation, Dashboard mit Matchmodi, Kader, Training, Transfers, Club, Finanzen, Wettbewerb, Posteingang, Berichte, Neue-Karriere-Dialog) ist auf `main` (`docs/manager/UI-OVERHAUL.md`). Start: `./gradlew :viewer:managerRun`. Offen: echte Spieler-/Clubnamen, Match-Fenster-Redesign, menschliche Abnahme.
