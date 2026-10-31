/# CS Match Engine — Roadmap

**Ziel:** Lernprojekt/Portfolio. Kein Release-Druck, keine Deadline.
**Stack:** Engine headless in Java, UI-Entscheidung bewusst offen.
**Leitsatz:** Das Backlog ist geordnet. Du machst immer das oberste offene Item. Wenn du nicht weißt, was als Nächstes dran ist, war das Item zu groß geschnitten — zerlege es.

**Aktuelle Phase (2026-10-10): Roadmap 2 — Manager / Block K+.** Der Projektinhaber hat den Wechsel zur [Manager-Roadmap](roadmap2manager.md) beauftragt. Sie konkretisiert K–Q und bestimmt die aktuelle Manager-Arbeitsreihenfolge. Diese Roadmap bleibt für Engine-Architektur, Determinismus und Modulgrenzen maßgeblich. Gate 4 ist mit dokumentierten Einschränkungen akzeptiert, Gate 5 lokal auf macOS geschlossen; Gate 6 bleibt im [A–J-Abnahmeprotokoll](docs/j/THROUGH-J-COMPLETION.md) offen. Der Phasenwechsel behauptet keine erfolgte menschliche Abnahme.

---

## Teil 1 — Kernentscheidungen, die vor der ersten Zeile Code feststehen

Diese acht Punkte sind teuer nachzurüsten. Alles andere darfst du später umwerfen.

### 1.1 Determinismus ist ein Feature, kein Nebeneffekt

Die Engine ist eine reine Funktion `(MatchSetup, Seed) → EventStream`. Gleicher Seed ⇒ byte-identisches Ergebnis, auf Windows und Mac.

Harte Regeln, die du nie brichst:

- **Eine** RNG-Instanz pro Match, explizit durchgereicht. Nie `Math.random()`, nie `ThreadLocalRandom`, nie ein statisches `Random`-Feld.
- RNG wird pro Tick in **fester Reihenfolge** konsumiert (z.B. immer Spieler 0…9 aufsteigend). Sonst verschiebt eine harmlose Änderung den ganzen Stream.
- Kein `HashMap`/`HashSet` in entscheidungsrelevantem Code. Iterationsreihenfolge ist nicht garantiert stabil. Nimm `ArrayList`, `LinkedHashMap` oder sortiere explizit.
- Kein `System.currentTimeMillis()` / `nanoTime()` im Engine-Modul. Zeit ist ausschließlich `tickIndex`.
- Keine Parallelisierung *innerhalb* eines Matches. Parallelisiert wird über Matches hinweg im Batch-Runner.

Gute Nachricht für Windows+Mac: Seit Java 17 (JEP 306) sind alle Fließkommaoperationen wieder strikt IEEE-754. `double` ist damit plattformübergreifend reproduzierbar — du brauchst kein `strictfp` und keine Fixed-Point-Arithmetik.

**Versionshinweis:** Java 25 ist seit September 2025 der aktuelle LTS. Java 21 bleibt supported und ist völlig okay — nimm 25, wenn du bei null anfängst, es gibt keinen Grund für die ältere Version.

### 1.2 Der Output der Engine ist ein Event-Stream, kein Bild

Die Engine rendert nichts und weiß nicht, dass es einen Renderer gibt. Sie emittiert typisierte Events:

```
Tick
PlayerMoved(player, from, to)
PlayerSpotted(observer, target, confidence)
SoundHeard(listener, kind, zone)
EngagementStarted(a, b, context)
Damage(attacker, victim, amount, weapon, hitbox)
Kill(killer, victim, weapon, wasTrade)
UtilityThrown(player, type, target)
UtilityActive(id, type, zone, ticksLeft)
BombPlanted(player, site) / BombDefused(player)
DecisionChanged(player, from, to, topReasons[])
RoundEnded(winner, reason)
```

Drei Konsumenten desselben Streams:

```
                 ENGINE (headless, deterministisch)
                        │  EventStream
        ┌───────────────┼───────────────┐
        │               │               │
   2D-Viewer      Round-Log         Statistik
   (JavaFX)       (Text)            (CSV)
```

Live / Fast Forward / Instant sind damit **kein Engine-Feature**, sondern nur die Frage, wie schnell der Viewer den Stream abarbeitet. Instant = niemand konsumiert visuell.

`DecisionChanged` mit den Top-3-Gründen ist das wichtigste Debug-Feature des ganzen Projekts. Ohne das kannst du eine Utility AI nicht verstehen.

### 1.3 Replays sind Seed + Setup, nicht gespeicherte Frames

Direkte Folge aus 1.1. Ein Replay ist ein paar hundert Bytes. Bug-Reports an dich selbst sind exakt reproduzierbar.

### 1.4 Fixed Timestep, 100 ms

`TICK_MS = 100` als Konstante, im Replay mitgespeichert. Sub-Tick-Timing (Peeker's Advantage liegt im Bereich 20–80 ms) wird **nicht** über die Tickrate abgebildet, sondern analytisch im Duellmodell. Das entkoppelt Auflösung von Genauigkeit und hält Batch-Sims schnell.

### 1.5 Map = Grid, nicht Polygone

- Zelle ≈ 32 Units. Eine CS-Map (~4000×4000 Units) sind ~128×128 Zellen.
- Pro Zelle: `walkable`, `blocksSight`, `zoneId`, optional `cover`.
- Zonen sind benannt (`A_SITE`, `RAMP`, `MID`, `CONNECTOR`, …). Zonen brauchst du für Taktik, für den Round-Log und für den Belief State.
- Line of Sight = Raycast über Grid-Zellen. Billig genug für 10.000 Matches.
- **2D-Vereinfachung:** CS-Maps sind 3D, LOS hängt an Höhe. Du ignorierst das bewusst. Es kostet dich Sprünge, erhöhte Winkel und Mirage-Palace-vs-Ramp-Feinheiten. Akzeptiere es, schreib es in `DECISIONS.md`, geh weiter. (Nachgetragen 2026-09-08, ausgelöst durch den echten Mirage-Underpass-Fall beim J6-Editor: siehe `DECISIONS.md`.)

**Kritisch:** Das LOS-System muss **dynamische Occluder** von Anfang an vorsehen (Interface `isBlocked(cell)` fragt statische *und* dynamische Blocker ab). Wenn du LOS als precomputed Visibility-Matrix baust, kannst du Smokes später nicht nachrüsten — und CS ohne Utility ist kein CS.

### 1.6 Duelle werden probabilistisch aufgelöst, Positionen und Timing aber echt simuliert

Kein Bullet-für-Bullet mit Recoil-Pattern. Das ist für einen Solo-Dev eine Falle und für Batch-Sims viel zu teuer.

Vorschlag für das Modell — pro Kämpfer wird eine Zeit bis zum Kill geschätzt:

```
t_total = t_react + t_aim + t_damage

t_react   Reaktionszeit. Nahe null, wenn der Spieler den Winkel erwartet
          (→ Belief State!). 300–500 ms, wenn er überrascht wird.
          Moduliert durch: Reaktion, Game Sense (Crosshair Placement),
          Flash-Status, ob Kontakt erwartet wurde.

t_aim     Zeit aufs Ziel. Moduliert durch: Distanz, Waffe, Bewegungszustand
          (stehend / laufend / gerade gestoppt), Aim-Attribut.

t_damage  Schüsse × Feuerrate bis Kill. Moduliert durch: Waffe, Armor,
          Distanz-Falloff, Trefferzone-Verteilung (wieder Aim).
```

Gewinner = niedrigere Gesamtzeit, plus Rauschen. Die Streuung σ hängt an `Consistency` und Form.

**F0-Präzisierung (2026-09-09):** Diese Gewinnerformel bleibt der isolierte C3-Benchmark.
Echte Runden halten laufende Reaktions-/Ziel-/Feuerphasen pro Spieler; Zeit vergeht,
Schaden wird schrittweise angewendet und Kontakt kann ohne Tod abbrechen. Die obigen
Kurven bleiben Bausteine. Feueraktionen werden innerhalb des festen Ticks nach Zeit
geordnet; Bewegung/Geometrie bleibt tickweise. Siehe Block F0 vor F1.


Warum dieses Modell gut ist: Peeker's Advantage fällt **automatisch** heraus (der Peeker weiß, wann der Kampf beginnt, der Haltende muss reagieren). AWP-Dominanz auf Distanz fällt heraus. Entry-Fragging fällt heraus. Du musst nichts davon von Hand einbauen.

Trades sind eine eigene Mechanik: Nach einem Kill bekommen Teamkollegen in Reichweite mit LOS eine Engagement-Chance gegen den Killer, der jetzt in einem Nachkampf-Zustand ist (repositioniert, nachlädt, evtl. angeschlagen).

Wenn du Peeker's Advantage und Trades **nicht** modellierst, ist dein CS kein CS, sondern ein Stat-Vergleich mit Karte drumherum.

### 1.7 Der Belief State ist das Herzstück, nicht die Utility AI

Pro Spieler:

```java
record EnemyBelief(
    int enemyId,
    ZoneId lastKnownZone,
    int lastUpdatedTick,
    double confidence,
    InfoSource source   // SIGHT | SOUND | COMM | DEATH_INFO | INFERENCE
) {}
```

Update-Quellen:
- **Sicht**: hohe Confidence, exakte Position
- **Sound**: Schritte/Schüsse im Radius → Zonen-Granularität, mittlere Confidence
- **Comms**: verzögert um Kommunikations-Latenz, verrauscht durch `Communication` von Sender *und* Empfänger
- **Todesinfo**: wo und wodurch ein Teamkollege starb
- **Inferenz**: „3 Gegner auf A gesehen, also sind höchstens 2 woanders" — Qualität hängt an `Game Sense`
- **Decay**: Confidence fällt über Zeit

Erst wenn Information veralten, unvollständig sein und verzögert ankommen kann, *tun* `Game Sense` und `Communication` überhaupt etwas. Das Utility-Scoring darauf sind vielleicht 200 Zeilen. Der Belief State ist die eigentliche Arbeit.

### 1.8 Attribute folgen Mechaniken, nicht umgekehrt

**Regel: Ein Attribut existiert nur, wenn genau eine Mechanik es liest.**

Start mit fünf:

Die Regel ist ausdrücklich **nicht** „möglichst wenige Attribute". Sie ist „kein Attribut ohne Mechanik". Die Zahl darf wachsen, solange jedes neue Attribut die Prüfung besteht.

**Start (Block C–G) — ursprünglich 5, nach der C3-Verfeinerung unten 7 Attribute:**

| Attribut | Liest welche Mechanik |
|---|---|
| `Aim` | Universeller Ziel-Skill; `t_aim` und Trefferzonen-Verteilung im Duell; für Pistolen die einzig maßgebliche Zielgröße |
| `Rifling` | Sturmgewehr-/SMG-spezifische Meisterschaft; skaliert `Aim`s Wirkung im Duell für diese Kategorien |
| `Awping` | Scharfschützengewehr-spezifische Meisterschaft; skaliert `Aim`s Wirkung im Duell für diese Kategorie |
| `Reaction` | `t_react` im Duell |
| `GameSense` | Crosshair Placement (senkt `t_react` und `t_aim`), Inferenz-Qualität, Rauschen auf Utility-Scores |
| `Discipline` | Wie stark der Spieler von Gameplan und zugewiesener Rolle abweicht |
| `Consistency` | **Grundniveau** von σ auf Duelle und Entscheidungen |

**C3-Verfeinerung (2026-09-07):** `Aim` wurde beim Bau des Duellmodells in drei Attribute aufgeteilt statt eins — `Aim` bleibt der universelle Ziel-Skill (und bleibt für Pistolen die einzige maßgebliche Zielgröße), `Rifling` und `Awping` sind waffenfamilien-spezifische Meisterschaft, die `Aim`s Wirkung für ihre jeweilige Kategorie skalieren (0 Meisterschaft → 60 % von `Aim`s roher Wirkung, 100 → volle Wirkung; siehe `engine.combat.DuelModel.effectiveAim`). Grund: Block Q listet „AWP-Kills/Runde" explizit als Ziel-Statline für das spätere Attribut-Fitting — dafür braucht es etwas, das sich von allgemeinem Aim unterscheidet, sonst gibt es nichts, wogegen man das fitten könnte. Volle Begründung in `DECISIONS.md`.

**Kommen dazu, sobald ihre Mechanik existiert:**

| Attribut | Voraussetzung | Block |
|---|---|---|
| `Communication` | Comm-Kanal mit Latenz und Fehlerrate | E |
| `Composure` | Druck als modellierter Zustand (siehe unten) | G/J |
| `Leadership` | IGL-Mechanik | I |

Endstand also zehn (nach der C3-Verfeinerung), jedes mit klarem Angriffspunkt. Deine ursprünglichen zehn minus die Dopplungen, plus `Reaction`, das dir gefehlt hat — plus die spätere Aufspaltung von `Aim`.

#### `Composure` vs. `Consistency` — Achsenabschnitt und Steigung

Das ist eine berechtigte Ergänzung, aber nur mit dieser präzisen Abgrenzung, sonst dopple ich `Consistency`:

```
σ(Situation) = σ_base(Consistency) + pressure × slope(Composure)
                    ↑ Achsenabschnitt        ↑ Steigung
```

- `Consistency` = wie schwankend ist er **grundsätzlich**
- `Composure` = wie stark schlägt **Druck** zusätzlich durch

Beides ist unabhängig und beides existiert real: der generell schwankende Spieler, der in Clutches aufblüht, und der Metronom, der bei Matchpoint zumacht.

Voraussetzung ist ein modellierter `pressure`-Wert. Speisen ihn: Clutch-Situation (1vX), Rundenwichtigkeit (Matchpoint, Verlängerung), Turnierstufe/LAN, Punktestand. Das meiste davon existiert erst mit Block J — deshalb kommt `Composure` dort dazu, nicht früher.

Messbar ist es auch, damit besteht es die zweite Hälfte der Prüfung: Clutch-Winrate gegen Erwartungswert, Leistung in Highstakes-Runden gegen Baseline.

**`Experience` ist kein Attribut, sondern eine abgeleitete Karrierestatistik** (Matches, LAN-Matches, Big-Match-Anzahl). Sie dämpft die Druckwirkung: `effectiveComposure = f(Composure, bigMatchExperience)`. Ein junger Spieler mit gutem `Composure` ist trotzdem anfälliger als ein Veteran mit demselben Wert. Das kostet dich kein Attribut und gibt Karrieredauer automatisch Bedeutung.

#### Was ausdrücklich kein Match-Attribut ist

| Konzept | Wohin es gehört | Warum |
|---|---|---|
| `Aggressiveness` | `Disposition` (F-A) | Neigung, nicht Fähigkeit |
| `Confidence` | Form + `Composure` | keine eigene Mechanik übrig |
| `Experience` | abgeleitete Karrierestatistik | ergibt sich aus gespielten Matches |
| `Determination`, `Professionalism`, `Ambition` | **Personality-Layer**, Block K | wird von der Match-Engine nie gelesen |

Der letzte Punkt ist wichtig genug für eine eigene Ebene.

#### Personality-Layer: Karriere-Eigenschaften, die die Match-Engine nie anfasst

Entwicklungsgeschwindigkeit, Trainingsfleiß, Ehrgeiz, Anpassung an ein neues Team, Burnout-Neigung — die gehören **nicht** in die Attributliste, weil die Match-Engine sie niemals liest. Sie sind eine dritte, getrennte Gruppe neben Attributen und Disposition:

```java
record Personality(
    double determination,   // Entwicklungsgeschwindigkeit, Trainingsertrag
    double professionalism, // Formstabilität, Verhalten außerhalb des Servers
    double ambition         // Vertragsverhalten, Wechselwilligkeit
) {}
```

Gelesen ausschließlich von Block K (Entwicklung) und Block L (Transfers, Weltsimulation). Kostet die Simulation exakt nichts.

Damit ist die Antwort auf „brauche ich ein Attribut für Entwicklungsgeschwindigkeit": ja — aber nicht in dieser Liste. Football Manager macht das übrigens genauso, mit versteckten Persönlichkeitsattributen getrennt von den sichtbaren Fähigkeitsattributen.

Attribute ohne Mechanik sind Zahlen, die nichts tun. Spieler merken das sofort — es ist genau die Kritik, die Manager-Spiele regelmäßig kassieren.

### 1.9 Die Engine wird von außen getrieben und kann an Entscheidungspunkten anhalten

**Anlass:** Der Spieler soll pro Runde eine von fünf selbst gebauten Taktiken wählen können (oder den IGL entscheiden lassen). Das Feature liegt weit hinten — die architektonische Voraussetzung dafür nicht.

Falsch wäre:

```java
MatchResult result = engine.simulateMatch(setup, seed);   // ← nicht rückholbar
```

Richtig ist eine Engine, die von außen getaktet wird und an definierten Stellen stehenbleibt:

```java
Engine e = new Engine(setup, seed);
while (!e.isFinished()) {
    DecisionPoint dp = e.advanceToNextDecisionPoint();   // z.B. ROUND_START
    Decision d = controller.decide(dp);                   // Mensch ODER IGL-AI
    e.submit(d);
}
```

`controller` ist im Instant-Sim die IGL-AI, im Live-Match der Spieler. Beides derselbe Code-Pfad, dieselbe Engine.

Zwei Konsequenzen, die du jetzt mitnehmen musst:

1. **Die IGL-AI ist keine Alternative zum Spieler-Feature, sondern dessen Voraussetzung.** Instant Sim braucht sie, Fast Forward braucht sie, und jedes der ~hundert AI-Teams in der späteren Weltsimulation braucht sie sowieso. Der Spieler-Override ist der billige Teil obendrauf.
2. **Replay = Seed + Input-Sequenz**, nicht mehr nur Seed. Sobald ein Mensch Entscheidungen trifft, ist der Seed allein nicht mehr ausreichend. Speicher die Entscheidungen mit — jetzt ist das ein Feld, später ein Refactoring.

Und ein schöner Nebeneffekt fürs Spieldesign: wenn der IGL per Default entscheidet, werden `Leadership` und `GameSense` deines IGL **direkt fühlbar**. Ein schlechter IGL ruft erkennbar schlechte Calls. Das ist genau die Attribut-Sichtbarkeit, die du eigentlich willst — und ein Grund, einen guten IGL zu verpflichten.

### 1.10 Map-Pool: warten — außer an zwei Stellen

Das Feature (Map-Pool, Veto, Main Map vs. Perma Ban) gehört komplett in Block J/L. Du kannst es bis dahin ignorieren. **Zwei Dinge musst du aber jetzt richtig machen, sonst wird es ein Refactoring durch Block E und H.**

#### Die eigentliche Frage: woran hängt Map-Stärke?

Die naheliegende Lösung wäre eine Zahl „Spieler X ist 82 auf Mirage", die als Multiplikator auf die Leistung geht. Das ist genau der magische Modifikator, den du an anderen Managern kritisierst. Tu das nicht.

Die richtige Antwort: **Map-Stärke ist Wissen, nicht Können.** Dein Aim ändert sich nicht, wenn du die Map wechselst — deine Priors ändern sich. Auf einer Map, die du in- und auswendig kennst, weißt du wo Gegner typischerweise stehen, wie lange sie brauchen um irgendwo zu sein, und welche Utility-Lineups funktionieren.

Damit greift Map-Wissen an genau drei Stellen an, die du sowieso baust:

| Wirkung | System | Block |
|---|---|---|
| Qualität der Inferenz über Gegnerpositionen | Belief State | E |
| Genauigkeit von Timing-Schätzungen („wie lange bis er auf A sein kann") | Belief State | E |
| Präzision von Utility-Lineups | Utility-Nutzung | H |

Kein Multiplikator auf `Aim`, kein Bonus auf Duelle. Ein Spieler auf einer fremden Map trifft genauso gut — er steht nur öfter falsch und wirft ungenauer. Das ist realistisch **und** es fällt aus vorhandenen Systemen heraus, statt danebengerechnet zu werden.

#### Was du jetzt tun musst (Kosten: nahezu null)

1. **`mapId` von Anfang an im Datenmodell**, überall. Du startest mit einer einzigen synthetischen Map — die Versuchung, das wegzulassen, ist groß. Tu es nicht.
2. **Inferenz- und Utility-Qualität als Funktion schreiben, nicht als Feldzugriff.** Also `effectiveGameSense(player, map)` statt `player.gameSense` an den Call-Sites in Block E und H. Der Map-Parameter darf bis Block J konstant 1,0 zurückgeben.

Das ist heute eine Zeile pro Call-Site. Später ist es eine Änderung an jeder Stelle, die je eine Inferenz macht.

#### Was warten kann

Alles andere: Map-Pool pro Team, Veto-System (J4), Trainingszeit auf Maps, Map-Wissen als Entwicklungsziel (Block K), strategische Map-Pool-Planung bei Transfers (Block L). Das sind Features, keine Architektur.

Ein Teil davon fällt sogar gratis heraus: die Taktik-Bibliothek ist **pro Map** (Taktiken referenzieren Zonen einer konkreten Map). „Wir sind gut auf unserer Hauptmap" entsteht also teilweise von selbst dadurch, dass ihr dafür mehr und bessere Taktiken habt.

---

## Teil 2 — Modulstruktur

```
cs-sim/
├── engine/          Reines Java. Keine UI, keine DB, kein Netzwerk.
│   ├── core/        Tick-Loop, MatchState, RNG, Events
│   ├── map/         Grid, Zonen, Pathfinding, LOS
│   ├── combat/      Duellmodell, Waffen, Schaden
│   ├── perception/  Belief State, Sound, Comms
│   ├── ai/          Utility-Framework, Actions, Considerations
│   └── tactics/     Gameplans
├── data/            JSON: Maps, Waffen, Rosters, AI-Gewichte
├── batch/           CLI-Batch-Runner, CSV-Export, Statistik
├── viewer/          JavaFX Debug-Renderer  (hängt von engine ab)
└── tools/           Map-Editor, Analyse-Skripte
```

**Die eine Abhängigkeitsregel:** `engine` hängt von nichts ab. Alles andere hängt von `engine` ab. Erzwinge das über Gradle-Modulgrenzen, nicht über Disziplin — dann kann ein Coding-Agent es nicht versehentlich verletzen.

Damit bleibt deine UI-Entscheidung wirklich offen: der Viewer ist ein austauschbarer Konsument des Event-Streams.

---

## Teil 3 — Das Backlog

Geordnet. Immer oben anfangen. Jedes Item hat ein Definition of Done — wenn du das nicht erfüllst, ist das Item nicht fertig, auch wenn der Code „läuft".

Legende: **S** = mach das selbst · **D** = delegierbar an Claude Code / Codex · **S+D** = du entwirfst, Agent implementiert

---

### Block A — Fundament

| # | Aufgabe | Wer |
|---|---|---|
| A1 | Repo, Gradle Multi-Module (`engine`, `batch`, `viewer`), Java 25, JUnit 5, GitHub Actions (build + test) | D |
| A2 | `CLAUDE.md` im Repo mit den Determinismus-Regeln aus 1.1 | S |
| A3 | `MatchState`, `TICK_MS`, Tick-Loop, RNG-Durchreichung | S |
| A4 | Event-Typen + `EventStream` + Text-Formatter für den Round-Log | S+D |
| A5 | Determinismus-Test: gleicher Seed zweimal → gleicher Event-Hash | S |
| A6 | `DECISIONS.md` anlegen (ADR-lite: Datum, Entscheidung, Alternativen, Begründung) | S |
| A7 | `DecisionPoint` / `Controller`-Konzept nach 1.9: `advanceToNextDecisionPoint()` + `submit()`, vorerst mit einem Dummy-Controller | **S** |

**DoD:** `./gradlew :batch:run` simuliert 100 leere Ticks, gibt ein Textlog aus, der Determinismus-Test ist grün und läuft in CI.

Das fühlt sich nach nichts an. Es ist das Fundament, auf dem alles andere steht.

---

### Block B — Raum

| # | Aufgabe | Wer |
|---|---|---|
| B1 | Grid-Map-JSON-Format definieren + Loader | S (Format), D (Loader) |
| B2 | Synthetische Testmap `arena_01` von Hand schreiben: 2 Sites, 3 Lanes, ein paar Sichtblocker | S |
| B3 | A*-Pathfinding auf dem Grid | D |
| B4 | Bewegung: Geschwindigkeit, Pfadverfolgung, Kollision | S+D |
| B5 | LOS-Raycast über Zellen, mit Interface für dynamische Occluder | S (Interface), D (Impl) |
| B6 | JavaFX-Viewer: Zonen, Spielerpunkte, LOS-Linien, Play/Pause/Step, Speed-Slider, Tick-Anzeige | D |
| B7 | Blickrichtung unabhängig von Bewegung, konfigurierbarer Sichtkegel + geometrische Sichtprüfung (Kegel ∧ LOS), Darstellung im Viewer | S+D |

**B6 implementiert (2026-09-07):** `./gradlew :viewer:run` startet die pausierte
`arena_01`-Patrouillen-Demo mit zehn Punkten, Zonenlegende und auswählbarem
LOS-Beobachter. Bedienung und Desktop-Smoke-Check: `README.md`. Bis echte
Spieler-Events existieren, verbindet ein viewer-lokaler Adapter Tick-Events mit den
vorhandenen Bewegungs-/LOS-Utilities (Begründung in `DECISIONS.md`).

**B7 implementiert (2026-09-07):** `SightCone` prüft kontinuierliche Zielrichtung
und vorhandenen Grid-LOS. Blickrichtung ist unabhängig vom Bewegungspfad. Die Demo
nutzt tick-basierte Blickwechsel und 90° als veränderbaren Startwert (keine
Kalibrierungsbehauptung). Der Viewer zeigt Blickmarker, Kegel und nur tatsächlich
geometrisch sichtbare Ziele; der FOV-Regler verändert keine Positionen oder Ticks.
Kegelkeile sind verkürzte Winkelhilfen, keine Sichtweite oder an Wänden beschnittene
Sichtflächen. Die bestehende LOS-Abfrage bleibt unverändert und ohne Blickrichtung.

**DoD:** 10 Punkte laufen über `arena_01`, du siehst im Viewer wer wen sieht, und du kannst Tick für Tick durchsteppen.
Ziele hinter dem Beobachter werden trotz freier LOS nicht gesehen; ein Blickwechsel
kann Sicht ändern, ohne die Bewegung zu ändern. Tests decken Kegelgrenzen,
Winkel-Wraparound sowie statische und dynamische Sichtblocker ab.

**Abgrenzung und Folgearbeit:** B7 liefert nur geometrische Sicht, noch keine
Aufmerksamkeit oder Überraschungsstrafe. Außerhalb des Kegels bedeutet ungesehen,
nicht automatisch unerwartet. C3 nutzt gerichtete Sicht als Kontaktvoraussetzung und
modelliert Reaktionszeit; E1/E2 ergänzen Erwartung durch Sichtgeschichte, Sound und
Comms. F1 entscheidet später anhand des Wissens, wohin ein Spieler schaut, und
modelliert Blickwechsel/Turn-Timing. Die Demo-Blickskripte werden dabei ersetzt.

**Warum eine erfundene Map:** Du weißt noch nicht, welche Daten eine Map braucht, und
zum AI-Debuggen willst du eine kleine, kontrollierbare Map. Das bleibt auch das Muster
für die eigentlichen Spiel-Maps — eigene, zweckgebaute Entwürfe statt Nachbauten
offizieller CS-Maps, siehe `DECISIONS.md`.

---

### Block C — Eine echte Runde

| # | Aufgabe | Wer |
|---|---|---|
| C1 | Rundenregeln: Timer, Bombe aufnehmen/legen/entschärfen, Siegbedingungen | S+D |
| C2 | Waffen-Datentabelle als JSON (Schaden, Feuerrate, Falloff, Armor-Penetration, Preis, waffenspezifischer HS-Multiplikator) + validierter Loader | D |
| C3 | **Duellmodell nach 1.6**: gerichtete Sicht aus B7 für Kontakt, Reaktionszeit abhängig von Erwartung (später E1/E2); ungesehen ≠ automatisch überrascht | **S** |
| C4 | Trade-Mechanik | **S** |
| C5 | Platzhalter-AI: feste Befehle (`GO_A`, `GO_B`, `HOLD`), nur damit Runden durchlaufen | S+D |

**C2 implementiert (2026-09-07):** `data/weapons.json` enthält 28 Schusswaffen
(Pistolen, SMGs, Rifles, Sniper) mit Content-Revision; `WeaponCatalogLoader` lädt sie
unveränderlich und in stabiler Reihenfolge. Schema und Einheiten: `data/README.md`.
Quellenstatus, gerundete Feuerraten, fehlende In-Game-Checks und Granaten-Notizen:
`data/weapon-sources.md`. Community-Snapshot, kein verifizierter aktueller Valve-Build.
C3 muss Waffen explizit an Spieler/Setup anbinden, die Content-Revision für Replays
bewahren und Schaden/Armor/Feuerintervalle selbst auswerten; C2 implementiert keine Duelle.

**Offen aus C3/C4 (2026-09-07):** Das Schema hat kein Magazingröße-/Nachlade-Feld.
`DuelModel` nimmt implizit unbegrenzte Munition für die Dauer eines Duells/Trades an.
Sauber nachgerüstet werden muss: eine reale, sourcete Magazingröße pro Waffe (gleiche
Sorgfalt wie die übrigen Felder, dokumentiert in `data/weapon-sources.md`) plus ein
Nachlade-Zeit-Mechanismus. Bewusst nicht in der C3/C4-Nachschärfung mit erledigt —
größerer, anders geschnittener Scope als der Rest dieser Aufräumrunde.

**C1 implementiert (2026-09-07):** `Player`/`Side`/`Bomb`/`BombState`/`RoundRules`/
`RoundState` (`engine.core`) implementieren Timer, Bombe aufnehmen/legen/entschärfen
und alle vier Siegbedingungen (Explosion, Entschärfung, Elimination vor Plant,
Zeitablauf ohne Plant). Timings sind gängige CS-Richtwerte, nicht kalibriert
(Block D6/G3). Noch nicht in `Engine`s Tick-Loop verdrahtet — das, und die
Kampflogik, die tatsächlich Spieler tötet, sind C2–C5.

**C1-Lücke geschlossen (2026-09-09):** Bis hierhin gab es keine echte Bewegungs-/
Feuersperre während Planting/Defusing — dass ein Planter in Praxis stehen blieb, war
reines AI-Verhalten (`TacticalAi` re-pfadet nicht, sobald es schon auf dem Site steht),
kein erzwungenes Spielregel. Neu: `RoundState.isImmobilized(PlayerId)` — eine reine
Abfrage, die während Planting (aktiver Planter) oder Defusing (aktiver Defuser) `true`
liefert. `RoundSimulator.advanceCombat()` schließt einen immobilisierten Spieler jetzt
explizit von Akquisition und Feuer aus (ein bestehender Kontakt endet wie bei
Sichtverlust — `DISENGAGED`), bleibt aber weiterhin normal sichtbar und tötbar (Tod
unterbricht Plant/Defuse bereits über `handleDeathFallout`). `TacticalAi` überspringt
einen immobilisierten Spieler komplett — keine Entscheidung, keine Bewegung, auch nicht
unter einem starken Auslöser (z. B. Schaden, der sonst sofort `Fallback` erzwingen
würde). Timings selbst bleiben unverändert (Plant 3.2 s, Entschärfen ohne Kit 10 s,
Bombenzünder 40 s — bereits vom Nutzer bestätigt); ein Entschärf-Kit (5 s) bleibt
bewusst Block Js Wirtschaft vorbehalten, kein Halb-Feature vorab.

**C3 implementiert (2026-09-07):** `DuelModel` (`engine.combat`), „kurvenbasierte"
Variante nach 1.6: `t_react`/`t_aim`/`t_damage`, Sieger = niedrigere Gesamtzeit +
Rauschen. `Aim` wurde dabei in drei Attribute aufgeteilt (siehe die 1.8-Verfeinerung
oben). Design-Entscheidungen (expectation als externer Input, Kurvenform, Scope-in
~5ms, Counter-Strafe-Behandlung, Aim-Aufspaltung): `DECISIONS.md`. Offen: ein bereits
eingescopter AWPer sollte sich langsamer bewegen (~75 % der Rifle-Geschwindigkeit) —
braucht Spieler↔Waffe↔Bewegungs-Verdrahtung, die noch nicht existiert; festgehalten
für sobald sie es tut.

**C4 implementiert (2026-09-07):** `Trade` (`engine.combat`), Variante „echtes
Health-Tracking". `Combatant` trägt jetzt `health`; `DuelModel.shotsNeeded` zielt
auf die tatsächliche aktuelle Gesundheit des Gegners statt auf einen festen Wert von
100. Design-Entscheidungen (Health-Tracking vs. einfachere Alternativen,
`winnerHealthRemaining`-Herleitung, Trade-Eligibility als Momentaufnahme,
erzwungene Trader-/Killer-Expectation, Multikills als Chaining statt Sonderfall):
`DECISIONS.md`.

**C3/C4-Nachschärfung (2026-09-07):** Drei vom Nutzer identifizierte Lücken behoben:
(1) `Player` trägt jetzt echte `health` über mehrere Kämpfe hinweg fort, (2) Killer-
`expectation` in `Trade` skaliert mit `gameSense` statt fest zu sein, (3)
Trefferchance existiert jetzt (`DuelModel.effectiveIntervalMs`). Alle drei inkl. der
verworfenen ersten Trefferchance-Implementierung (kollabierte die AWP-Winrate von
~85–98 % auf 0 %): `DECISIONS.md`. Magazingröße/Nachladen bleiben bewusst
unmodelliert — C2s Waffenschema hat dafür noch kein Feld; siehe Notiz dort.

**Sicht-/Todeskorrektur (2026-09-09, expliziter Nutzerauftrag):** Feuerfreigabe wird
pro Schütze über lebend ∧ Blickkegel ∧ LOS geprüft, auch bei Trades. Einseitiger
Kontakt erlaubt kein unsichtbares Zurückschießen; automatisches Umdrehen bleibt F1.
Trades werden einzeln mit aktueller Paar-Distanz aufgelöst. Tote erhalten keine neuen
Wahrnehmungen oder verzögerten Callouts und bleiben im Viewer als X am Todesort.
Ein Duell hat genau einen Überlebenden; ein separater Trade kann diesen im selben Tick
töten. Details und bewusst geänderte Resultate: `DECISIONS.md`.

**C5 implementiert (2026-09-07):** `PlaceholderAi` + `RoundSimulator` (`engine.core`)
verdrahten C1–C4 zu einer echten Runde: feste `GO_A`/`GO_B`/`HOLD`-Befehle,
Pathfinder-Bewegung, Kontaktprüfung über `SightCone`, Duellauflösung über
`DuelModel`, Trade-Versuche über `Trade.resolveChain`. Kontakt-Expectation ist
pauschal 0,5 (Platzhalter für E1/E2s echten Belief State), jeder Spieler trägt
dieselbe feste Testwaffe — keine Ökonomie vor Block J. Design-Entscheidungen
(deterministisches Befehls-Zyklieren, Blickrichtung aus Bewegungsdelta, Dependency
Injection statt Selbstbau der AI, feste Trade-Distanz als bekannte Vereinfachung,
`livingPlayers` für tote Spieler): `DECISIONS.md`. `batch:run` simuliert jetzt ein
volles 5v5 auf `arena_01` und druckt das Round-Log (Tick-Events gefiltert, sonst
ertrinkt der Bericht in 1150 Zeilen Rauschen).

**DoD:** Eine komplette Runde läuft headless durch. Der Round-Log liest sich wie ein Bericht: *„34.2s: p3 (CT) hört Schritte Mid, hält Connector — 36.8s: p7 (T) peekt Connector, tötet p3 (AK, 2 Schuss) — 37.4s: p4 tradet p7."* Erfüllt (2026-09-07) via `batch:run`, siehe C5-Notiz oben — kein Schritte-hören/Halten-Bericht (keine Sound-/Positions-AI vor F1), aber Kills/Trades/Rundenende laufen headless durch und lesen sich als Zeitleiste.

C3 ist das wichtigste Item des gesamten Projekts. Nimm dir dafür Zeit und schreib mehrere Varianten auf, bevor du eine implementierst.

---

### Block D — Messen (bewusst früh!)

Das war in deinem ursprünglichen Plan Phase 6. Es muss **vor** die intelligente AI.

| # | Aufgabe | Wer |
|---|---|---|
| D1 | Batch-Runner CLI: `batch --a teamA.json --b teamB.json --map arena_01 --n 10000 --seed 42 --out r.csv` | D |
| D2 | Parallelisierung über Matches (`parallelStream` über Seeds), Determinismus bleibt erhalten | D |
| D3 | Stat-Aggregation: Winrate + Konfidenzintervall, Kills/Runde, ADR, KAST, Opening-Duell-Rate, Plant-Rate, Rundendauer-Verteilung | D |
| D4 | Sweep-Tool: ein Attribut variieren, Winrate-Kurve ausgeben | D |
| D5 | **Common Random Numbers**: beim Vergleich zweier Varianten dieselben Seeds verwenden | S+D |
| D6 | Referenzwerte aus echten Profi-Daten sammeln (HLTV-Statistiken, öffentliche Demo-Datensätze) und als Zielverteilungen dokumentieren | **S** |

**D1–D4 implementiert (2026-09-08):** `batch` lädt zwei versionierte Fünfer-Roster
(`data/rosters/`), eine Map und den Waffenkatalog. `--n` ist einstellbar (Default 10),
`--seed` definiert die geordnete Seed-Folge, `--serial`/`--parallel` wechseln nur die
Ausführung über Runden. Ergebnisse und CSVs bleiben in Seed-Reihenfolge identisch.
Ein Sample ist derzeit **eine unabhängige 5v5-Runde**, kein vollständiges Match vor J.
D3 emittiert zusätzlich `Damage` und `BombPlanted` und liefert Winrate mit Wilson-95%-KI,
Kills/Runde, tatsächliche ADR, KAST, Opening-/Plant-Raten und Dauerverteilung.
Definitionen (Assist ab 20 Schaden, Trade-Fenster 5 Sekunden) und Einheiten stehen in
`batch/README.md`. D4 verändert genau ein vorhandenes Attribut für alle fünf A-Spieler
bei gleichen Seeds; B bleibt fest. CSV: Roh-Runden, Team-Zusammenfassung und Spieler.

**Optionaler Workbench-Viewer:** `./gradlew :viewer:batchRun` bietet dieselben Inputs,
einstellbare Batchgröße, Fortschritt/Abbruch, Sweep-Kurve mit Konfidenzgrenzen,
Dauer-Histogramm, Spielertabelle und CSV-Export. B6/B7 bleibt unter `:viewer:run`.

**Follow-up 2026-09-08:** Attribute unterstützen end-to-end endliche Dezimalwerte in
[0,100], insbesondere 0.01–99.9; Sweep-Schritte sind frei wählbar (max. 10.001 Punkte,
beide Endpunkte enthalten). Batchgröße bleibt einstellbar. Größere Diagnose-Batches
sind vom Nutzer freigegeben; Ergebnisse siehe `BALANCE.md`. D6-Zuschnitt siehe unten.

**C5-Wundkorrektur erledigt:** Wunden werden nach jedem Trade-Gefecht persistiert,
auch beim erfolgreichen Trader und vor dem späteren Tod des Killers. Regressionen
prüfen Modell-vs.-Runden-Health und Schadenszuordnung. Duellzeiten werden weiterhin
nicht zur Round-Clock addiert.

**D5 implementiert (2026-09-08):** `BatchRunner.compare` führt zwei Varianten mit
identischer Seed-Folge und frischen Engines pro Arm aus. CLI: `--compare-a variant.json`,
`--n` zählt Seed-Paare (2*n Runden). Report: gepaarte Gewinne/Verluste/unveränderte
A-Ausgänge und Winrate-Differenz (Variante minus Baseline); CSV enthält beide
Setup-Hashes, Event-Hashes und die Seed-Paare. D4/Workbench-Sweeps verwenden weiterhin
dieselben Seeds je Punkt. Tests prüfen Paarung, identische Varianten, Serial/Parallel-
Gleichheit und fehlerhafte Paarzuordnung.

**D5-Voraussetzung erledigt:** Batch vergibt Placeholder-Kommandos in stabiler
T-dann-CT-Reihenfolge mit unveränderter Slot-Reihenfolge innerhalb der Seiten.
A/B-Relabeling ändert damit nicht mehr die Taktik; Regression mit ungleichen Rostern
prüft Rundenausgänge und Spieler-Schaden pro Seed. Der T-Bombenträger erhält GO_A.
Bombenaufnahme bleibt als echte AI-Aktion bei F1. Keine Combat-Koeffizienten geändert.
Messungen und Begründung: `BALANCE.md`, `DECISIONS.md`.

**CRN-Grenze:** Identische Seeds bedeuten denselben initialen Zufallsstrom, nicht
notwendig identische spätere Zufallsereignisse: unterschiedliche Branches können
unterschiedlich viele RNG-Züge verbrauchen. Varianzreduktion ist nicht garantiert.
D5 ist keine Combat-Kalibrierung.

**D6-Zuschnitt (2026-09-08):** D6 liefert **keine Zahlen zum Nachtunen**, sondern einen
Vertrag und eine Pipeline. Der Vertrag steht in `data/reference/README.md`: jede
Referenzstatistik bekommt einen Tier und ein **Gate** — den frühesten Block, ab dem der
Vergleich mit der Sim aussagekräftig ist. Außerhalb ihres Gates druckt
`batch --reference` sie als `N/A (gated)`, und sie darf keine Koeffizientenänderung
begründen. Grund: `DuelModel`s Kurvenkonstanten sind laut `DECISIONS.md` und dem eigenen
Klassen-Javadoc ausdrücklich Platzhalter für D6/G3. Die Sim hat aber keine Ökonomie,
keine Rüstung im Rundenlauf, keine Utility, keinen Belief State, kein Bombenaufheben und
eine synthetische Map. Eine heute gefittete Konstante absorbiert genau diese Lücken,
sieht aus wie gelungene Kalibrierung und muss bei H5 und nach J wieder heraus — und
macht G2 unbeantwortbar, weil die fehlende Mechanik schon numerisch weggerechnet wäre.

**Zwei Kalibrierungsebenen.** `DuelModel` ist eine reine Funktion beobachtbarer
Kovariaten, und mehrere seiner Teilfunktionen entsprechen direkt dem, was ein
Demo-Parser pro Schuss misst (`missChance` ↔ Treffer/Schüsse nach Distanz und
Bewegungszustand, `headshotChance` ↔ Kopftreffer-Anteil, `effectiveDamagePerShot` ↔
Schaden pro Treffer, `effectiveIntervalMs` ↔ Abstand zwischen gelandeten Treffern).

- **Ebene A — Funktionsebene:** direkter Vergleich gegen diese geschlossenen Formen,
  *ohne* Simulationslauf, also unkontaminiert von den fehlenden Mechaniken. Die
  **Form**-Parameter (`DISTANCE_MAX_FACTOR`, `DISTANCE_SATURATION_UNITS`, die
  Bewegungsleiter) sind aus *innerhalb*-Spieler-Variation identifizierbar: `missChance`
  ist multiplikativ, der Skill-Term fällt im Log der Fehlerrate heraus, solange die Wahrscheinlichkeit nicht am Cap liegt — **keine Annahme darüber nötig,
  wo ein Profi auf der 0–100-Skala liegt**. Die **Niveau**-Parameter
  (`MISS_CHANCE_BASE`, `HEADSHOT_CHANCE_*`) brauchen genau diese Annahme; sie wird im
  Target dokumentiert und bei Block Q neu geprüft, nie stillschweigend passend gewählt.
- **Ebene B — Runden-/Aggregatebene:** alles aus `batch`s Reports, gegated wie oben.
  Heute fast durchgängig `N/A`.

Zwei Befunde fallen dabei sofort an und gehören zu G2: `headshotChance` hat **keinen
Waffen-Term** (gleicher Kopftreffer-Anteil für Deagle, AK und AWP bei gleichem
effektivem Aim), und es gibt **zwei Bewegungsleitern** für dasselbe Phänomen
(`movementPenalty` 1,4/2,0 in `tAim` gegen 1,3/1,8 in `missChance`) — Demos schränken
nur deren kombinierte Wirkung ein, also muss vor dem Fit eine der beiden per Setzung
fixiert werden.

**Bedingte, nicht marginale Verteilungen.** Jede duellnahe Zielgröße wird pro
Konditionierungs-Bucket gespeichert (Waffe × Distanz × Rüstung), mit eigenem `n`. Ein
marginaler Duellwert wird von der Distanzverteilung der Map dominiert; `arena_01`
(33 × 19 Zellen à 32 Einheiten, Diagonale ≈ 1218 Einheiten) gegen Mirage verglichen misst
die Maps, nicht das Duellmodell. Über ~1200 Einheiten hinaus ist der Distanz-Fit bis J6
ungetestet. `targets.schema.json` erzwingt die Form.

**Eine Metrik-Implementierung, zwei Eingänge.** Demo- und Sim-Events werden in ein
neutrales Event-Schema übersetzt; `tools/refstats/metrics.py` rechnet beide Seiten. D3s
Java-Aggregation bleibt unangetastet und wird per Golden-Test daran festgenagelt. Spalten,
die die Sim nicht füllen kann, bleiben leer und gelten als „nicht anwendbar", nie als
Null — dadurch sind die Gates mechanisch erzwungen statt nur aufgeschrieben. Was die Sim
gar nicht liefern kann, steht im Contract §4.3: kein diskretes Kopftreffer-Ereignis
(`headshotChance` skaliert nur die erwartete Höhe eines Treffers), keine Schusszahl im
Rundenoutput, und `RoundSimulator` setzt `MovementState.STANDING` und `armored = false`
fest.

**Datenquelle:** Demos, nicht Aggregat-Seiten — wie in Teil 7 begründet, und für Ebene A
zwingend, weil nur Demos Treffer/Schuss, Trefferzone, Distanz und Bewegungszustand pro
Schuss liefern. Ein Tier-1-Event, eine Map, ~40–60 Demos ≈ 1000–1500 Runden. Parser:
`demoparser2` (0.42.0, August 2026); `awpy` (2.0.2, März 2025) nur für Nav-/Sicht-Hilfen.
Ins Repo kommen Manifest, Skripte und `targets.v1.json` — nicht die `.dem`-Dateien und
keine Roh-Events (`generated/` ist bereits gitignored).

**HLTV-Rating ist dauerhaft als Ziel ausgeschlossen:** Formel nie veröffentlicht und
beweglich (Rating 3.0, 20.08.2025 — Round-Swing statt Impact, Ökonomie-Korrektur,
Assist-Schwelle von 25 auf 40 Schaden). Unser Assist liegt bei 20, unser Trade-Fenster
bei 5 s ohne veröffentlichtes HLTV-Gegenstück. Alle Referenzzahlen werden selbst aus
Demo-Events gerechnet.

**Erwartetes Ergebnis:** eine kleine Zahl handlungsfähiger Ebene-A-Zeilen, alles andere
extrahiert, dokumentiert und geparkt. Das ist der *richtige* Ausgang — die DoD unten
verlangt, dass du den Abstand kennst, nicht dass er klein ist.

**D6-Fortschritt (2026-09-08):** Drei offene Punkte entschieden und der Sim-seitige
Exporter gebaut.

- **Bewegungsleiter:** gefittet wird die Leiter in `missChance`; `movementPenalty` in
  `tAim` bleibt fest. Nur `missChance` hat ein direkt beobachtbares Gegenstück
  (gelandete Treffer je Schuss nach Bewegungszustand); `tAim` taucht in Demos nur in
  der Summe auf.
- **Attribut-Anker:** ein Tier-1-Profi ist `aim = rifling = awping = 80`. Das ergibt
  `effectiveAim` 0,736 für Gewehre und 0,800 für Pistolen — die Zahl allein wäre
  mehrdeutig, weil die Kategorie-Mastery mitskaliert. Bewusst nicht 90+, damit oben
  Luft für die Ausnahmespieler einer Generation bleibt und unten Platz für Tier 2–4,
  wenn der Manager expandiert. Vorhersagen, die der Anker festnagelt, stehen in
  `DECISIONS.md`; Block Q prüft ihn neu.
- **Event-Exporter:** `batch --events-out DIR` schreibt das neutrale Event-Schema
  (`rounds`/`kills`/`damages`/`players`/`shots` plus `source.json`). **Nur Rohfakten** —
  kein Opening-, Trade- oder Survival-Flag, keine Spielersummen. Genau das gibt dem
  Golden-Test später Zähne: er verlangt, dass `metrics.py` D3s unabhängige
  Java-Reduktion derselben Runden reproduziert. Der Modus läuft seriell und streamt
  Runde für Runde; ein Test prüft, dass der Report identisch zum Parallellauf ist.
  Kein Engine-Code angefasst, keine Event-Hashes verändert.

**D6-Abnahme (Teilkriterien zur Block-D-DoD unten):** Contract committed · `manifest.json` · `targets.v1.json` (Ebene A vollständig,
T1–T5 extrahiert und geparkt) · `tools/refstats/` mit grünem Golden-Test in CI ·
`batch --reference data/reference/targets.v1.json` druckt die Ist/Ziel-Tabelle mit
`MATCH`/`OUT`/`N/A (gated)` · erster Ist-vs-Ziel-Eintrag in `BALANCE.md` ·
`DECISIONS.md`-Einträge zu Tier/Gate, Zwei-Ebenen-Split und Single-Metric-Implementation.

**DoD:** `batch -n 10000` läuft in unter 5 Minuten und spuckt einen Report aus. Du kennst deine Ist-Verteilungen und deine Ziel-Verteilungen und siehst, wie weit sie auseinanderliegen.

**DoD-Hälfte 1 erfüllt (2026-09-08):** 10.000 Runden laufen in 8–10 Sekunden (Messung
des Nutzers, macOS, paralleler Runner) — rund zwei Größenordnungen unter der
Fünf-Minuten-Grenze. **Aber wörtlich genommen sagt die DoD „10.000 Matches", und ein
Sample ist heute eine Runde.** Die Zeitaussage gilt also in ihrer Runden-Form; sobald
Block J echte Matches mit Ökonomie, Halbzeiten und Overtime bringt, ist sie neu zu
messen und nicht als bereits erfüllt zu behandeln. Hälfte 2 (Ist- und Zielverteilungen
kennen) ist D6.

**Statistik-Hinweis, den du brauchen wirst:** Bei n = 10.000 ist der Standardfehler einer Winrate ≈ √(0,25/10.000) = 0,5 Prozentpunkte, das 95 %-Intervall also ungefähr ±1 pp. Deine „58,32 %" sind in Wahrheit „58,3 % ± 1". Um einen Effekt von 1 pp zwischen zwei Varianten sauber aufzulösen, brauchst du grob 20.000 Matches **pro Arm** — oder du nutzt Common Random Numbers (D5), was bei positiv korrelierten gepaarten Ergebnissen die Varianz senken kann; die Seed-Level-Grenze steht oben.

Ohne Block D tunest du die AI blind und merkst drei Monate später, dass deine Rotationslogik CTs systematisch bevorteilt.

---

### Block E — Wissen

**Todeswissen korrigiert (2026-09-15, Nutzerauftrag):** Bestätigte Tode entfernen
die Positions-Beliefs über den Verstorbenen sofort bei allen Beobachtern. Verspätete
Sichtmeldungen können sie nicht wiederherstellen; Erwartung und Unaccounted-Inferenz
schließen bekannte Tote aus. Kein neuer RNG-Verbrauch, keine Änderung an Decay oder
Communication. Pro Runde wird dieses Todeswissen neu aufgebaut. Details: `DECISIONS.md`.

| # | Aufgabe | Wer |
|---|---|---|
| E1 | `BeliefState` pro Spieler nach 1.7 | **S** |
| E2 | Wahrnehmung: Sicht-Update über B7 (Blickkegel ∧ LOS), Sound-Events (Schritte, Schüsse, Plant), Todesinfo; Wissen auch außerhalb des Sichtkegels erhalten | **S** |
| E3 | Kommunikations-Kanal mit Latenz + Fehlerrate, moduliert durch `Communication` | **S** |
| E4 | Confidence-Decay und Inferenz-Regeln, moduliert durch `GameSense` | **S** |
| E5 | Viewer-Toggle: „Ground Truth" ↔ „was p3 gerade glaubt" | D |

**E1/E2 implementiert (2026-09-08), delegiert trotz „S ohne Ausnahme":** Neues Paket
`engine.perception` (`InfoSource`, `EnemyBelief`, `BeliefState`, `SoundPropagation`,
`Perception`) nach 1.7s Sketch. `RoundSimulator` hält jetzt pro lebendem Spieler einen
`BeliefState` und liest ihn in `toCombatant()` statt der bisherigen flachen
`PLACEHOLDER_EXPECTATION = 0,5` — der Platzhalter ist entfernt. Wahrnehmungsquellen:
direkte Sicht (vor der Duellauflösung gelesen, danach aktualisiert — „was wusste ich
schon" treibt die Überraschung, nicht „ich sehe dich gerade"), Sound (Schritte bei
Zonenwechsel statt jeden Tick, Schüsse bei jeder aufgelösten Konfrontation, Plant
kartenweit — alle drei ohne neue Pro-Tick-Kosten), Todesinfo (lebende Teamkollegen
erfahren die Zone des Killers). Sound-Ausbreitung ist eine einfache Breitensuche über
begehbare Zellen, keine vorberechnete Zonen-Adjazenzstruktur und keine
Map-Format-Änderung — siehe `DECISIONS.md` für die Begründung, warum das den
ursprünglich diskutierten Zonen-Graph-Ansatz ersetzt. `Trade`s eigene erzwungene
Expectation-Werte bleiben unverändert (dokumentierter Seam). Bewusst offen gelassen,
auf expliziten Wunsch: keine neuen `Event`-Typen, kein Round-Log sichtbar — das bleibt
E5 (weiterhin „D"). Volle Design-Begründung: `DECISIONS.md`.

**E3/E4 implementiert (2026-09-09), ebenfalls delegiert:** `Attributes` bekommt ein
siebtes Feld `communication` (jeder Konstruktor-Aufruf, das Roster-JSON-Schema, `Skill`s
Sweep-Enum und die README-Schemata wurden mitgezogen — ein brechender, kein additiver
Schema-Wechsel). Neues `engine.perception.Comms`: relayt eine direkte Sichtung an die
eigenen Teamkollegen, verzögert um wenige Ticks („sehen → denken → sagen", explizit
keine echte Latenz) und pro Empfänger entweder ganz verworfen oder mit abgewerteter
Confidence zugestellt, moduliert durch `Communication` beider Seiten — bewusst nur für
Sicht, nicht Sound/Todesinfo (Begründung: `DECISIONS.md`). Confidence-Decay ersetzt den
alten harten `STALE_AFTER_TICKS`-Cutoff durch eine Exponentialkurve; `GameSense` steuert
die Zerfallsgeschwindigkeit, und zwar so, dass **höheres** `GameSense` **schneller**
zerfällt (mit dem Nutzer vorab abgestimmt) — ein scharfer Spieler erkennt veraltete
Information korrekt als veraltet, ein schwacher Spieler hält zu lange daran fest und
lässt sich davon ködern. Die Inferenz aus 1.7 („3 auf A gesehen, also höchstens 2
woanders") existiert als `BeliefState.stillUnaccounted` — konfidenzgewichtet statt einer
harten Zählung, exakt wie vom Nutzer gewünscht — ist aber bewusst **nirgends
verdrahtet**: reine Grundlage für F1s Peek/Aggressions-Entscheidung, die es noch nicht
gibt. Volle Design-Begründung: `DECISIONS.md`.

**E5 implementiert (2026-09-09):** `RoundSimulator.beliefStateOf(PlayerId)` ist jetzt
öffentlich (vorher testonly) — lesend vertraut, wie schon bei `Player`/`RoundState`
üblich. Der Live-Viewer bekommt einen „Perspective"-Umschalter (Ground Truth ↔ Belief)
neben dem bestehenden Observer-Dropdown: In Belief-Ansicht verblasst jeder gegnerische
Spieler zu einem kleinen, unauffälligen Punkt an seiner **echten** Position, während ein
leuchtender Marker an der **geglaubten** Zone erscheint — Helligkeit nach Confidence
(inkl. E4-Zerfall). Das Inspector-Panel listet pro Gegner geglaubte Zone, Quelle, Alter
und Confidence und nennt explizit die tatsächliche Zone, wenn sie abweicht — genau der
DoD-Fall. Eigenes Team und der Beobachter selbst bleiben immer Ground Truth. Getestet
per `LiveRoundTest` (Kopfinvariante: Zonen-Mittelpunkt liegt wieder in derselben Zone)
und einem erweiterten `desktopSmokeCheck`.

**DoD:** E5 funktioniert. Du kannst im Viewer sehen, dass p3 einen Gegner auf A vermutet, der längst auf B ist — und nachvollziehen, warum.

E5 ist ein enorm starkes Debug-Werkzeug. Investier die Zeit.

**Viewer-Vorbereitung (2026-09-09):** Der Debug-Viewer zeigt jetzt echte, einzeln
getaktete Runden statt der B6-Patrouille: CT-/T-Roster mit Namen, aktueller Waffe und
HP, Spielerinspektor, Event-Log, Map-/Seed-Auswahl und Zoom. E5 war zu diesem Zeitpunkt offen:
Ground Truth ist verfügbar, die Belief-Perspektive benötigt noch einen lesbaren
Perception-Snapshot samt Quelle/Confidence/Alter. Keine künstlich aus LOS abgeleiteten
Beliefs. Aktuell gilt die gemeinsame Szenario-Waffe; Primary-/Pistol-Slots und
Waffenwechsel sind eine separate Engine-Erweiterung, Kauf-/Carry-Regeln bleiben J1.


---

### Block F0 — Unterbrechbare Kämpfe (vor F1)

Expliziter Nutzerauftrag (2026-09-09): Kämpfe verbrauchen Simulationszeit und müssen
nicht mit einem Tod enden. Kein zufälliger Escape-Wurf, kein vorab festgelegter Sieger.

| # | Aufgabe | Wer |
|---|---|---|
| F0.1 | Pro Spieler ein aktives Ziel, Reaktions-/Zielphase und gemeinsame Feuerbereitschaft; analytische C3-Kurven weiterverwenden | S+D |
| F0.2 | Bewegung/Wahrnehmung laufen während des Kampfes weiter; Sichtverlust bricht direkten Beschuss ab, Schaden bleibt bestehen | S+D |
| F0.3 | Mehrere Angreifer können gleichzeitig Druck aufbauen; Zielwechsel kostet erneut Zeit, keine unabhängigen Voll-Duelle pro Gegner | S+D |
| F0.4 | Feueraktionen nach simulierter Zeit innerhalb des 100-ms-Ticks, Gleichstand nach Spieler-ID; Tod verwirft ausstehende Aktionen | S+D |
| F0.5 | Viewer: Ziele, Phasen/Restzeit, Feuerimpulse und Beginn/Abbruch im Event-Log | D |

**DoD:** Erstkontakt tötet nicht sofort. Ein kurzer Peek kann ohne Tod enden, ein
verwundeter Spieler kann Deckung erreichen, ein zweiter Angreifer kann während eines
laufenden Kampfes eingreifen. Tote schießen nie, direkte Angriffe brauchen weiterhin
eigene Sicht. Gleiche Seeds liefern identische Streams in Live und Batch. Regressionen
prüfen Abbruch, Zielwechsel, Mehrfachangriff, Todes-Cancel und deterministische Ordnung.

**F0 implementiert und validiert (2026-09-09):** `CombatTiming` verwendet die C3-Kurven,
`RoundSimulator` hält pro Spieler Ziel/Deadlines/Cooldown; `CombatActivity` protokolliert
Akquisition, Abbruch und Feuer mit Sub-Tick-Offset. `CombatStatus` liefert unveränderliche
Viewer-Snapshots. `RoundDriver` trennt Bewegung/Blickrichtung vom Scheduler. Der Viewer
zeigt beide Teams nebeneinander, farbige Ziel-/Phasenlinien und kurze Treffer-Spuren.
Die Modi **Peek & retreat** und **Support swing** demonstrieren echte Scheduler-Ergebnisse
mit geskripteter Bewegung auf `combat_lab` (Glock-18, feste Basisattribute, Seed 42).
Tests prüfen auch dynamische Sichtblocker, Zielwechsel-Cooldown, exakte Zeitgleichstände,
Roster-Reihenfolge, Live/Batch-Hashes und beide Desktop-Demos. F1/H bleiben offen.

**Grenzen:** Geometrie/Bewegung bleibt bei 100 ms, nur Feuerzeitpunkte werden innerhalb
dieses Intervalls geordnet. F0 baut keine Bullet-Physik, Recoil-Patterns, Magazine oder
intelligente Retreat-/Blickentscheidungen (F1). H ergänzt explizites Suppressionsfeuer
auf vermutete Positionen/Flächen: Smoke blockiert Wissen, nicht automatisch Geschosse.
Keine heimliche Zielverfolgung unsichtbarer Gegner. Die bisherige atomare Kill-/Trade-
Kette wird im Live-/Batch-Rundenpfad ersetzt; isolierte C3/C4-Benchmarks bleiben erhalten.

---

### Block F — Entscheiden

| # | Aufgabe | Wer |
|---|---|---|
| F1 | Action-Set: `Hold`, `Peek`, `Rotate(zone)`, `Push(zone)`, `Fallback`, `Trade(mate)`, `Reposition`, `Plant`, `Defuse`, `PickupBomb`; wissensbasierte Blickziele unabhängig von Bewegung und explizites Turn-Timing (B7-Demo ersetzen) | S |
| F2 | Utility-Framework: Considerations mit Response-Kurven, Gewichte aus JSON | S (Design), D (Impl) |
| F3 | Rauschen auf Scores, moduliert durch `GameSense` / `Consistency` / Druck | **S** |
| F4 | **Hysterese / Commitment**: Aktion für N Ticks halten oder bis ein Trigger-Event kommt | **S** |
| F5 | **`Disposition`-Vektor pro Spieler** (siehe F-A) | **S** |
| F6 | **Rollen-Zuweisung** pro Runde/Seite als Regelwerk (`RoleRule`, nicht Gewichts-Target), Reibung mit Disposition über `Discipline` (siehe F-B, F-E) | **S** |
| F7 | Gewichte tunen gegen die Metriken aus Block D | **S** |

**F7-Messpass (2026-09-15, expliziter Nutzerauftrag):** Acht Gewichtskandidaten gegen
96 aus bestehenden D6-Archiven gefilterte Profi-Runden ausgewertet, mit getrennten
Trainings-/Validierungs-/Bestätigungs-Seeds. Der beste Kandidat (`Trade.beliefMatch`
2,5 → 0,5) wurde nach 2.000 Seed-Paaren pro Map abgelehnt: kein aufgelöster Vorteil
auf `arena_01`, Verschlechterung auf der Nutzer-Map `Map1`. Gewichte unverändert;
**F7-Abnahme bleibt offen**, statt einen nicht übertragbaren Fit als Erfolg zu zählen.
Vollständige Zahlen und Reproduktion: `BALANCE.md`, `data/calibration/2026-09-15/REPORT.md`.

**Encounter-Folgepass (2026-09-15):** Read-only Geometrie-/Blick-/Kontakt-/Trade-Audit
auf Map1; 500 neue gepaarte Seeds bestätigen deterministische Team-Zielreservierungen:
exakt überlappende Opfer 1.274 → 0, 2-s-Trades 25,35 % → 15,00 %.
5-s-Trades fallen unter die Referenz; Erstkontakt/Blickdeckung bleibt offen.
Kleine Maps sind Regressionsfixtures, keine Mirage-Fit-Gates. F7/G3 bleiben offen.
Details einschließlich Nebenwirkungen: `data/calibration/2026-09-15-encounters/REPORT.md`.


**DoD:** Der Sweep aus D4 zeigt: `GameSense` 50 vs. 90 ergibt einen messbaren, sinnvoll gerichteten Winrate-Unterschied. Und die Round-Logs lesen sich plausibel, wenn du 20 zufällige Runden durchliest. Zwei Spieler mit identischen Attributen, aber unterschiedlicher Disposition, verhalten sich sichtbar verschieden.

**Praktische Falle, die Anfänger immer treffen:** Ohne F4 flippen deine Spieler jeden Tick zwischen Rotate und Hold hin und her und laufen sinnlos auf der Stelle. Bau das Commitment gleich mit ein, nicht als Bugfix hinterher.

**F1, erste Stufe implementiert und validiert (2026-09-09):** Nutzerentscheidung: gestuft
umsetzen, Blickrichtung/Turn-Timing zuerst, danach genau eine neue, eng begrenzte Aktion
— das volle Action-Set (`Hold`, `Peek`, `Rotate`, `Push`, `Trade`, `Reposition`, `Plant`,
`Defuse`, `PickupBomb`) bleibt offen für F2s Utility-Scoring. `KnowledgeBasedFacing`
(neuer `RoundDriver`-Decorator) ersetzt B7s rein bewegungsabgeleitete Blickrichtung:
aktives Kampfziel zuerst, sonst der zuletzt aktualisierte gegnerische Belief innerhalb
von `BeliefState.MIN_HALF_LIFE_TICKS`, sonst der bisherige Bewegungs-Fallback — mit
`TURN_DEGREES_PER_SECOND`-begrenztem Turn-Timing statt Sofort-Snap (Platzhalter 360°/s,
wie jede andere unkalibrierte Konstante in diesem Projekt). `DisengageAi` (zweiter
Decorator) ist die einzige neue Aktion dieser Stufe: ein einmaliger Reflex, der bei
Gesundheit unter `DISENGAGE_HEALTH_FRACTION` (Platzhalter 0.4) genau eine Zone
zurückweicht — nie bis zum Spawn — und damit bewusst *nicht* das echte `Fallback(zone)`
aus der Action-Set-Tabelle ist (das bleibt F2s bewusste, kartenkontrollbewusste
Entscheidung; deshalb der andere Name). `RoundSimulator` bekommt `currentTick()`,
`GridMap` bekommt `zoneCenter(ZoneId)` (gemeinsame Logik mit E5s Viewer-Overlay).
`PlaceholderAi` weist sein Pfadziel jetzt neu zu, sobald der `Mover` steht (statt
einmalig bei Rundenstart) — sonst bleibt ein Spieler nach einem externen Reroute (z. B.
`DisengageAi`) für immer stehen. Fingerprint auf `F1-v1` erhöht. Tests decken beide
Decorator gezielt ab: graduelles statt sofortiges Umdrehen auf ein akquiriertes Ziel,
Umdrehen aus dem toten Winkel allein durch Schussgeräusch, Rückfall auf die
Bewegungsrichtung ohne Ziel/Beleif, einmaliger Rückzug in die Vorzone samt Reroute-
Immunität danach, und Untätigkeit ohne Zonenhistorie.

**Geometrisches Blickverhalten (2026-09-15, Nutzerauftrag):** Der letzte Bewegungsvektor
ist nur noch letzter Fallback. Ohne handgeschriebene Watch-Areas erzeugt die Engine aus
statischem Grid/LOS sichtbare-zu-verdeckte Grenzbereiche und breite begehbare Sektoren.
Beliefs werden mit E4s bestehendem, GameSense-abhängigem Zerfall über statische
Wegdistanzen auf diese Kandidaten projiziert; Rollen-/Aktionsziele sind nur grobe
Zonen-Priorität. Mindesthaltezeit, Wechselmarge, tatsächlich gesehene Bereiche und eine
weiche Teammate-Coverage-Präferenz verhindern nervöses Umschauen. Alle Spieler wählen
aus demselben Pre-Turn-Snapshot; kein neuer RNG. Ein aktives Ziel wird nur exakt verfolgt,
solange es mit altem Blickkegel und aktuellen Blockern sichtbar bleibt — keine versteckte
Positionsverfolgung hinter Wänden. Details und H/I-Erweiterungsgrenzen:
`FACING-prework.md`; Entscheidung: `DECISIONS.md`.

**Weiterarbeit an Blick-/Attention-Logik:** Vor Änderungen an
`KnowledgeBasedFacing` oder `GeometryFacingPlanner` zuerst `FACING-prework.md` lesen.
Das Dokument hält die offenen H-/I-Anbindungen, Informationsgrenzen, Prüfkriterien und
Performance-Risiken fest; diese Roadmap bleibt für Umfang und Reihenfolge maßgeblich.

**Grenzen:** Reaktionsverzögerung vor dem Drehen wird bewusst nicht separat modelliert —
die Turn-Rate-Begrenzung allein verhindert Sofort-Umdrehen, das reicht für diese Stufe.
Die Batch-Sanity-Prüfung (200 Runden, Seed 42) zeigt eine drastische Verschiebung
gegenüber F0: Plant-Rate fällt von 100 % auf 0 %, Rundenlänge trifft in allen 200 Seeds
exakt das Zeitlimit. Kein Bug: `PlaceholderAi`s Rush-Pfad ist pro Seed identisch und ohne
jede Täuschung, und ein CT-Verteidiger, der jetzt korrekt auf Schritte/Schüsse reagiert
statt für immer in eine fixe Richtung zu starren, gewinnt gegen einen vollständig
vorhersehbaren geraden Rush fast immer, bevor der Angreifer die Site erreicht — dieselbe
Art Verschiebung wie bei der AWP-Distanz-Korrektur (siehe DECISIONS.md): eine echte
Verhaltenskorrektur macht alte, durch den Bug künstlich aufgeblähte Erfolgsraten sichtbar
falsch. Kalibrierung bleibt explizit D6/G3s Aufgabe, siehe DECISIONS.md für Details und
den Testsymmetrie-Preis bei `ComparisonTest`.

**F1 vollständig implementiert und validiert (2026-09-09):** Das volle Action-Set —
`Hold`, `Peek`, `Rotate(zone)`, `Push(zone)`, `Fallback`, `Trade(mate)`, `Reposition`,
`Plant`, `Defuse`, `PickupBomb` — ist jetzt `engine.ai.TacticalAi`, ein neuer
`RoundDriver`, der `PlaceholderAi` und die erste Stufe (`DisengageAi`) in Produktion
ersetzt. Jede Aktion ist ein kleiner Record in `engine.ai` (eigene Datei je Aktion, wie
bei `BombState`s `Carried`/`Dropped`/...). Ausgewählt wird über eine feste
Prioritätskette — bewusst *keine* echte Utility-Bewertung, die ist F2s Aufgabe und
existiert noch nicht. Eine gewählte Aktion bleibt mindestens `COMMIT_TICKS` (Platzhalter
30) bestehen, außer ein starker Auslöser (Schaden, neu erfasstes Kampfziel,
Bombenstatus-Wechsel, frischer `DEATH_INFO`-Beleif) erzwingt eine sofortige
Neubewertung — ein minimaler, fest verdrahteter Ersatz für F4s echtes
Hysterese-Framework, gebaut genau wegen der oben genannten "Praktischen Falle".
`DisengageAi` ist vollständig abgelöst (gelöscht, samt Test) — sein exaktes Verhalten
lebt jetzt als `Fallback`, vom einmaligen Flag zu einer echten (weiterhin
commit-Fenster-gebundenen) Entscheidung befördert. `PlaceholderAi` bleibt unverändert
als reine Kampf-Mechanik-Testfixture bestehen (`RoundSimulatorTest`,
`RoundTelemetryTest`, `PlaceholderAiTest`, `RoundDemo`) — losgelöst von taktischer
Intelligenz.

**F2 implementiert und validiert (2026-09-09):** Nutzerentscheidung: Approach B —
`Consideration`-Kurvenform bleibt fest verdrahtetes Java (wie `DuelModel`s eigene
Kurvenkonstanten), nur das Gewicht je (Aktion, Consideration)-Paar kommt aus
`data/ai_weights.json` (`AiWeights`/`AiWeightsLoader`, gleiches Schema wie
`weapons.json`). Ausgangspunkt war ein Modellierungsfehler, den der Nutzer direkt
benannt hat: F1 hatte `Plant`/`Defuse`/`PickupBomb` als automatischen Gewinn behandelt,
sobald sie zulässig waren — dabei sind "jetzt defusen oder fake-defusen und den Rest
wegkämpfen", "Site erst clearen oder blind planten", "die Bombe vom Spawn holen oder dem
Team überlassen, das geschlossen pusht" echte Ermessensentscheidungen. Jetzt bleibt
Zulässigkeit (`candidatesFor`) eine harte Schranke, aber *alle zehn* Aktionen konkurrieren
über einen gewichteten geometrischen Mittelwert (`score`, `MIN_FACTOR`-Bodenwert 0,1
gegen Verwässerung durch einen einzelnen schwachen Faktor). Zwölf neue `Consideration`s
(`HealthConfidence`/`-Urgency`, `DistanceConfidence`, `TeamBalance`,
`InformationUrgency`, `BeliefMatch`, `ThreatAbsence`, `FuseUrgency`,
`TeammatesCovering`, `TeamCommitment`, `RepositionBoredom`) decken alle zehn Aktionen ab,
zentral nachgeschlagen über `ConsiderationRegistry`. `Rotate` wird nicht mehr separat
bewertet, sondern ist ein reines Relabel: sobald `Push`/`Hold` direkt gegeneinander
punkten, würde ein eigenes "soll ich wechseln"-Urteil dieselbe Entscheidung doppelt
zählen — `relabelIfSwitchingSites` markiert nachträglich nur, wenn sich die gewonnene
Zone gegenüber der zuletzt committeten unterscheidet. Ein echter Enumerationsreihenfolge-
Bug wurde dabei in Produktionscode gefunden und behoben: `Fallback`/`Trade` standen vor
`Push`/`Hold` in `candidatesFor`, wodurch ein Gleichstand (z. B. nach einem legitimen
`Peek`-Ausflug mit stehengebliebener Zonenhistorie) fälschlich an `Fallback` ging statt
an den sicheren Default — siehe DECISIONS.md für Details. Fingerprint auf `F2-v1`
erhöht. Batch-Sanity-Check (200 Runden, Seed 42) zeigt eine deutliche Verschiebung
gegenüber F1-complete (~83/17 % Sieg-Split) hin zu einem ausgeglicheneren Bild (48/52 %,
Plant-Rate 5,5 %/0 %) — als Datenpunkt dokumentiert, nicht auf eine Zahl hin
kalibriert; die Gewichte in `ai_weights.json` sind ausdrücklich ungeprüfte
Startwerte, D6/G3s Aufgabe bleibt offen.

Zwei bereits vorbereitete, aber bewusst nie verdrahtete Engine-Teile finden hier ihren
ersten Verbraucher: `BeliefState.stillUnaccounted` (E4) treibt jetzt `Peek`s Auslöser
direkt; `Perception.recordDeath`s `DEATH_INFO`-Beleif (E2) treibt `Trade` direkt — beides
ohne neue Perception-Verdrahtung, nur ein neuer Konsument. Neu:
`GridMap.zoneNeighbors(ZoneId)`, ein einmalig beim Laden berechneter Zonen-Adjazenzgraph
(vorher nirgends im Engine vorhanden, siehe `SoundPropagation`/`Comms`-eigene
Doku-Hinweise) — `Peek` ist der erste Verbraucher, um eine echte Nachbarzone zum
Hineinschauen zu wählen. Fingerprint auf `F1-v2` erhöht.

Drei echte Bugs wurden während der Implementierung gefunden — alle durch das erneute
Ausführen der Batch-Sanity-Prüfung *während* der Arbeit, nicht erst am Ende (dieselbe
Lektion wie schon bei F1-Stufe-1): (1) `TacticalAi` rief anfangs nirgends
`Mover#advanceOneTick()` auf — Pfade wurden zugewiesen, aber niemand bewegte sich
jemals. (2) Eine frisch committete Aktion wurde stillschweigend ignoriert, wenn der
Spieler gerade noch auf dem Pfad der *vorherigen* Aktion unterwegs war, weil die
Bewegungs-Ausführung immer erst `Mover#isMoving()` prüfte, bevor sie einen neuen Pfad
zuwies — behoben durch ein `justCommitted`-Flag, das eine frische Entscheidung immer
sofort umsetzt. (3) `Plant`/`Defuse` prüften nur die Endzustände `Carried`/`Planted`,
nicht die Zwischenzustände `Planting`/`Defusing` — der Statuswechsel beim *Start* des
Plants/Defuses löste selbst den Bombenstatus-Trigger aus, die Bedingung passte danach
nicht mehr, und der Planter/Defuser brach mitten in der Aktion ab (der Plant/Defuse lief
trotzdem mechanisch zu Ende, aber sichtbar falsch). Eine vierte, echte Scoping-Lücke
(kein Einzeiler-Bug): `Peek`/`Reposition` konnten auch auf dem Weg zum eigentlichen Ziel
ausgelöst werden, mit ihren eigenen langen Cooldowns feststecken und so das Erreichen
des Ziels dauerhaft verzögern — behoben durch eine `atObjective`-Bedingung: beide sind
Dinge, die man von einer gehaltenen Position aus tut, kein Umweg dorthin.

**Grenzen:** Die Prioritätskette ist ein ehrlicher Platzhalter, keine Utility-Bewertung —
F2 wird `TacticalAi`s Entscheidungslogik vermutlich großteils ersetzen, nicht nur
ergänzen. Die Batch-Sanity-Prüfung (200 Runden, Seed 42) zeigt eine Erholung gegenüber
der 0-%-Plant-Rate der ersten F1-Stufe: Runden lösen sich jetzt meist in wenigen
Sekunden per Elimination auf, Plants passieren in einem kleinen Teil der Runden (~2 %)
statt nie. Das wird als Beobachtung dokumentiert, nicht auf eine Zahl hin optimiert —
weder `PlaceholderAi`s Rush-Pfad noch `TacticalAi`s Konstanten
(`COMMIT_TICKS`, `PEEK_*`, `ROTATE_CONFIDENCE_THRESHOLD`, ...) sind kalibriert; das
bleibt explizit D6/G3s Aufgabe.

**F3 implementiert und validiert (2026-09-09):** `TacticalAi.score()` addiert jetzt ein
`Rng.nextGaussian() * sigma`-Rauschen auf den deterministischen gewichteten
geometrischen Mittelwert — dieselbe Form, die `engine.combat.DuelModel.resolve` bereits
für Duell-Timing verwendet (`base + rng.nextGaussian() * sigma(...)`), bewusst
wiederverwendet statt neu erfunden, damit der Engine eine einzige Rausch-Vokabular hat,
nicht zwei. Drei Ansätze standen zur Wahl (Nutzerentscheidung, siehe DECISIONS.md für
den vollen Vergleich): additives Rauschen auf den finalen Score (gewählt — deckt sich
wörtlich mit der Roadmap-Formulierung zu `GameSense`, "Rauschen auf Utility-Scores");
Rauschen auf einzelne `Consideration`-Faktoren (realistischer, aber deutlich mehr
RNG-Verbrauch und schwerer gegen die DoD-Sweep zu validieren); Softmax/probabilistische
Auswahl statt genoistem Argmax (am billigsten in RNG-Zügen, spaltet aber das
Rausch-Modell vom `DuelModel`-Vorbild ab). `scoreNoiseSigma` kombiniert drei Faktoren:
`Consistency` liefert das Grundniveau über dieselbe Kurvenform wie `DuelModel.sigma`
(eigene Konstanten, da die Score-Skala nichts mit der Millisekunden-Skala von
Duell-Timing zu tun hat); `GameSense` skaliert dieses Grundniveau zusätzlich herunter,
bis auf `GAME_SENSE_NOISE_FLOOR` (0,4) bei `GameSense = 100`; `Druck`
(`TacticalAi.pressureOf`) addiert einen dritten, flachen Term obendrauf. `Druck` ist vor
Block G/J ein reiner Platzhalter-Proxy — `Composure` selbst ist erst dort verfügbar, und
kein Match-Score/Rundenwichtigkeits-Zustand existiert vor Block J —, daher liest
`pressureOf` ausschließlich das eine Signal aus der Roadmap-Beispielliste (1.8), das
schon jetzt existiert: wie zahlenmäßig unterlegen das eigene Team gerade ist
(`max(0, (lebendeGegner − eigeneLebende) / lebendeGegner)`, in `[0, 1)`). Der spätere
Composure-Anschluss ist eine Ein-Zeilen-Änderung in `scoreNoiseSigma`, kein neuer
Mechanismus.

Eine echte Wechselwirkung mit F2s eigenem Tie-Break-Fix wurde dabei gefunden und
durchdacht, nicht weggebügelt: ein exakter Score-Gleichstand (z. B. `Push(A_SITE)` vs.
`Push(B_SITE)`, beide zu Rundenbeginn echt unkommittiert) wurde bisher deterministisch
per Enumerationsreihenfolge entschieden — jetzt bekommt jeder Kandidat einen eigenen,
unabhängigen Rausch-Zug, wodurch ein exakter Gleichstand fast nie unverändert übersteht:
er wird zum seed-abhängigen Münzwurf statt zum garantierten Default-Gewinn. Das ist
gewollt, keine Regression — sobald echtes Entscheidungsrauschen existiert, ist genau
das die Art Entscheidung, die es durcheinanderbringen soll. Drei `TacticalAiTest`-Fälle
mussten dafür angepasst werden (nicht ihre eigentliche Aussage, nur ihr Aufbau, der
bisher unbemerkt auf dem alten deterministischen Gleichstand ruhte) — siehe DECISIONS.md
für alle drei im Detail, gefunden über einen temporären Scratch-Reproduktions-Test und
Score-Debug-Ausgaben, nicht vermutet.

Fingerprint auf `F3-v1` erhöht (`decision=scored-considerations-with-noise`).
Batch-Sanity-Check (200 Runden, Seed 42) verschiebt F2s ausgeglichenes Bild (A 48,0 % /
B 52,0 %, Plant 5,5 %/0 %, Rundendauer im Schnitt 20,4 s) zu A 40,5 % / B 59,5 % (Plant
5,0 %/0 %, Rundendauer im Schnitt 17,6 s) — als Datenpunkt dokumentiert, nicht
kalibriert: bei `Consistency = 50`/`GameSense = 50` für beide Standard-Rosters tragen
jetzt beide Seiten echtes, unkalibriertes Entscheidungsrauschen, keine Werteentscheidung
darüber, wem dieses Rauschen bei diesen Platzhalter-Gewichten zufällig nützt. DoD-Prüfung
("`GameSense` 50 vs. 90 ergibt einen messbaren, sinnvoll gerichteten Winrate-
Unterschied"): `--sweep GAME_SENSE --from 50 --to 90 --step 40 --n 300 --seed 42` zeigt
Team As Winrate von 47,0 % [95%-KI 41,4–52,6 %] bei `GameSense = 50` auf 58,3 %
[52,7–63,8 %] bei `GameSense = 90` steigen — knapp nicht überlappende Konfidenzintervalle,
ein echter, richtig gerichteter Sprung um 11,3 Punkte (höheres `GameSense` schärft sowohl
Duelle über C3 als auch beruhigt es Entscheidungsrauschen über F3; der Sweep misst beide
Effekte zusammen, genau wie von der DoD verlangt).

**Grenzen:** Der Druck-Proxy ist bewusst intra-round-only (numerische Unterlegenheit) —
Rundenwichtigkeit, Turnierstufe und Punktestand aus der Roadmap-Beispielliste (1.8)
brauchen Match-Score/Rundenwichtigkeits-Zustand, der erst mit Block J existiert; der
echte `Composure`-Term ersetzt den aktuellen `PRESSURE_SIGMA_SLOPE`-Platzhalter dann in
`scoreNoiseSigma`, nicht daneben. Alle Sigma-Konstanten (`SCORE_SIGMA_BASE`,
`SCORE_SIGMA_SCALE`, `SCORE_SIGMA_EXPONENT`, `GAME_SENSE_NOISE_FLOOR`,
`PRESSURE_SIGMA_SLOPE`) sind unkalibrierte Platzhalter wie jede andere Konstante in
diesem Projekt, D6/G3s Aufgabe bleibt offen. Das DoD-Kriterium "Round-Logs lesen sich
plausibel, wenn du 20 zufällige Runden durchliest" wurde wie schon bei F1/F2 nicht als
wörtliches manuelles Lesen abgehakt, sondern über Batch-Statistiken als primäres
Verifikationssignal in diesem frühen, ungewichteten Stadium.

**F4 implementiert und validiert (2026-09-09):** Vor der Implementierung wurde zuerst
gemessen, nicht vermutet: mit temporären Debug-Zählern in `TacticalAi` (vor diesem
Commit wieder entfernt) über 500 `arena_01`-Runden zeigt sich bei Standard-Attributen
(`GameSense = 50`, `Consistency = 50`), dass nur 4,4 % der Nicht-Trigger-
Neubewertungen die gewählte Aktion überhaupt ändern — das bestehende 30-Tick-Fenster
absorbiert F3s Rauschen dort meist schon. Bei `GameSense = 10, Consistency = 10` (dem
eigenen Worst Case des Projekts, genau die Population, für die der D4-Sweep messbar
*schlechtere* Entscheidungen zeigen soll) steigt das auf 49,3 % — rund die Hälfte aller
"stabilen" Neubewertungen waren reine Münzwürfe zwischen nahezu gleichauf liegenden
Kandidaten, keine Situationsreaktionen.

Nutzerentscheidung nach Drei-Optionen-Vergleich (siehe DECISIONS.md für den vollen
Vergleich): **Score-Margin-Hysterese** — `TacticalAi.chooseAction` addiert jetzt einen
festen `STICKY_BONUS` (0,15) auf den Score desjenigen Kandidaten, der mit der aktuell
committeten Aktion übereinstimmt (`isCurrentCommitment`, das über den `Rotate`-Relabel
hinweg rein über `ZoneObjective.zone()` vergleicht), bevor verglichen wird — ein
Herausforderer muss den Incumbent um mehr als diese Marge schlagen, nicht ihn nur per
frischem F3-Rauschzug knapp überbieten. `COMMIT_TICKS` (30, F1s ursprünglicher flacher
Platzhalter) und die feste Strong-Trigger-Liste bleiben unverändert — F4 ändert nur
*wie* eine Neubewertung entschieden wird, nicht *wann* eine stattfindet. Verworfene
Alternativen: eine adaptive Commit-Dauer (verzögert Flip-Flopping nur, statt es zu
beheben — sobald das inzwischen längere Fenster doch abläuft, entscheidet wieder
nacktes, ungebremstes Argmax); ein "K aufeinanderfolgende Neubewertungen müssen
übereinstimmen"-Zustandsautomat (statistisch am robustesten, aber neuer Pro-Spieler-
Zustand und zusätzliche Latenz *obendrauf* auf das bestehende Fenster, plus eine
0–100-`Discipline` später unelegant auf eine Ganzzahl abzubilden). Die Bonushöhe liegt
deutlich über der σ eines Standard-Spielers (`scoreNoiseSigma`, ≈0,014 bei
Standard-Attributen), aber unter einer echten, entscheidenden Score-Lücke (0,25–0,4+ in
den F2/F3-Einträgen oben) — eine echte Situationsänderung gewinnt weiterhin sofort,
ohne eigene Trigger-Liste dafür nötig. Bewusst *nicht* groß genug, um das Worst-Case-
Roster vollständig zu stabilisieren (σ kann dort ≈0,3+ erreichen): F3 existiert genau
damit Spieler mit niedrigem `GameSense`/`Consistency` unberechenbarer wirken, F4 soll
unnötiges Flip-Flopping reduzieren, ohne diese Differenzierung wegzubügeln. Fingerprint
auf `F4-v1` erhöht (`decision=scored-considerations-with-noise-and-hysteresis`).

Flip-Flop-Messung, vorher/nachher (derselbe 500-Runden-Messaufbau): Standard-Attribute
4,4 % → 0,52 % Switch-Rate (0/18 statt 3/46 Flip-Backs). Worst-Case-Roster: 49,3 % →
23,2 % (4/110 statt 14/240 Flip-Backs) — mehr als halbiert, wie erwartet aber nicht
verschwunden am oberen Ende. Batch-Sanity-Check (200 Runden, Seed 42) verschiebt F3s
A 40,5 % / B 59,5 % zu A 31,0 % / B 69,0 % (Plant 7,5 %/0 %, Rundendauer im Schnitt
22,5 s) — wieder ein großer Sprung, erwartet aus demselben Grund wie schon bei F3: sobald
sich irgendeine Spielerentscheidung überhaupt ändert, divergiert die gesamte
nachgelagerte Simulationstrajektorie (andere Bewegung → anderes Duell-Timing → andere
RNG-Verbrauchsfolge ab diesem Punkt), nicht nur der Tick, an dem der Unterschied
entsteht. Als Datenpunkt dokumentiert, nicht kalibriert. DoD-Nachprüfung (da F4 den
Mechanismus ändert, über den F3s DoD gemessen wurde): derselbe GameSense-Sweep zeigt
Team As Winrate weiterhin klar und richtig gerichtet steigend, von 31,7 %
[95%-KI 26,7–37,1 %] bei `GameSense = 50` auf 55,7 % [50,0–61,2 %] bei `GameSense = 90`
— ein Sprung um 24 Punkte, nicht überlappende Konfidenzintervalle.

Kein bestehender Test musste angepasst werden: `STICKY_BONUS` unterdrückt nur Switches,
die ohnehin nur mit einer kleineren Marge gewonnen hätten, und jedes `TacticalAiTest`-
Szenario mit einem festgelegten Gewinner war schon vorher bewusst um eine echte,
dominante Score-Lücke gebaut (siehe F2/F3-Einträge oben), nie um eine knappe.

**Grenzen:** `COMMIT_TICKS` und die Strong-Trigger-Liste bleiben F1s flacher, nicht
attribut- oder konfidenzmodulierter Platzhalter — F4 hat bewusst nur die *wie*-Hälfte
seines eigenen Titels ("Hysterese / Commitment") umgesetzt, nicht die *wann*-Hälfte neu
gebaut. `STICKY_BONUS` ist wie jede Konstante hier unkalibriert, D6/G3s Aufgabe bleibt
offen. Der naheliegende künftige Anschluss ist eine Ein-Zeilen-Änderung, keine neue
Mechanik: `STICKY_BONUS` wird `BASE + Discipline-skalierter Term`, sobald F6s
`Discipline`-Attribut existiert — genau das Muster, das F3 für den künftigen
`Composure`-Anschluss vorgezeichnet hat.

**F5 implementiert und validiert (2026-09-09):** Neuer `Disposition`-Record
(`engine.core`, drei Achsen — `aggression`, `independence`, `utilityFocus`, jeweils ein
vorzeichenbehafteter Lean in `[-1, 1]`, siehe F-A unten), an `Player` neben `Attributes`
angehängt, mit `Disposition.NEUTRAL` als Default über einen Konstruktor-Overload für
jeden Aufrufer, der keine eigene Disposition mitgibt. `TacticalAi.score` liest die
geteilte `data/ai_weights.json`-Tabelle nicht mehr direkt — jeder (Aktion,
Consideration)-Weight-Lookup läuft jetzt über das neue `engine.ai.DispositionBias.
effectiveWeight`, das die geteilte Baseline mit der Disposition des bewerteten Spielers
verzerrt. Das ist die linke Hälfte von F6s eigener künftiger Formel
`finalWeights = lerp(dispositionBias, roleTarget, effectiveDiscipline)` (F-B) — F6 muss
nur noch den zweiten Lerp-Operanden ergänzen, sobald `Role`/`Discipline` existieren,
nicht diese Schicht neu bauen.

Nutzerentscheidung nach Drei-Optionen-Vergleich (siehe DECISIONS.md für den vollen
Vergleich): **Pro-Spieler-Weight-Bias** — gewählt trotz größerem Aufwand jetzt, weil es
F6 direkt etwas zum Weiterbauen gibt. Verworfen: drei neue `Consideration`s
(`DispositionAggression`/`Independence`/`UtilityFocus`), risikoärmer und billiger, aber
gibt F6 nichts — F6 müsste dieselbe Pro-Spieler-Weight-Bias-Maschinerie dann ohnehin von
Grund auf bauen, nur unter Zeitdruck; ein hartes Eligibility-Gate (z. B. `Push` für
niedrige `aggression` gar nicht erst als Kandidat), verworfen, weil es direkt einer
bereits etablierten Projektregel widerspricht (siehe F2-Eintrag oben: Eligibility ist
eine harte Schranke, Priorität eine Ermessensfrage, ein Trait darf eine legale Option
nicht automatisch disqualifizieren) — ein durchgehend passives Team könnte strukturell
unfähig werden, je einen Site anzulaufen, selbst wenn es offensichtlich richtig wäre.

Eine echte algebraische Falle wurde vor dem Ausliefern gefunden, nicht danach: der
erste Entwurf skalierte eine Aktions-Gewichtsreihe komplett uniform (z. B. jede
Consideration von `Push` um denselben `aggression`-Faktor) — das hat **null Effekt**
auf `TacticalAi.score`s Ergebnis, da der gewichtete geometrische Mittelwert
skaleninvariant gegenüber einer uniformen Skalierung aller Gewichte in der Summe ist
(kürzt sich zwischen Zähler und `totalWeight` heraus). Derselbe Grenzfall trifft noch
härter zu, wann immer eine Aktion nur eine einzige Consideration mit Gewicht > 0 hat
(der Regelfall in diesem Projekts eigenen `weightsFavoring`/`headToHead`-Testhelfern):
jedes positive Gewicht auf einem Einzelterm liefert dasselbe Ergebnis — `DispositionBias`
bleibt in solchen Tests bauartbedingt unsichtbar, kein Bug. Der reale Effekt zeigt sich
erst, wenn sich die Considerations einer Aktion relativ zueinander verschieben, oder
unter der echten, mehrgliedrigen `ai_weights.json`.

Acht kuratierte Zellen, kein volles Raster: `Push:distanceConfidence` /
`Hold:distanceConfidence` / `Fallback:distanceConfidence` stehen sich bei `aggression`
entgegen; `Peek:informationUrgency` / `Reposition:boredom` (beide `+independence`) gegen
`Trade:beliefMatch` (`-independence`); `PickupBomb:teamCommitment` /
`Defuse:teammatesCovering` (beide Richtung Support-Pol, `-utilityFocus`).
`utilityFocus` erreicht bewusst nur zwei Zellen — dem aktuellen Zehn-Aktionen-Set fehlt
eine explizite "Duell suchen"-Aktion für den "eigene Frags"-Pol; Block Hs
Utility-Entscheidungen (sobald H4 landet) sind ein deutlich stärkeres künftiges Zuhause
für diese Achse. Grenzen (`[-1, 1]` statt `[0, 100]`, da bipolarer Lean statt
unipolarer Skill-Magnitude) und Bias-Stärke (`STRENGTH = 0,7`) sind Projekt-eigene,
unbelegte Platzhalter-Entscheidungen, siehe DECISIONS.md. Fingerprint auf `F5-v1`
erhöht (`decision=scored-considerations-with-noise-hysteresis-and-disposition`).

Für jeden bestehenden Spieler als unwirksam verifiziert: `Disposition.NEUTRAL` (der
Default über `Player`s Vier-Argument-Konstruktor — jeder `Roster`-geladene,
`PlaceholderAi`-Fixture- und Vor-F5-Test-Spieler) reproduziert `score`s Vor-F5-Ausgabe
bit-für-bit — der Batch-Sanity-Check (200 Runden, Seed 42) ist **identisch zu F4s
eigenen Zahlen bis auf die Nachkommastelle** (A 31,0 % / B 69,0 %, Plant 7,5 %/0 %,
Rundendauer im Schnitt 22,5 s). Als Bestätigung dokumentiert, nicht als neuer
Datenpunkt: dieser Umbau war als verhaltensneutral für heutige Rosters geplant, und ist
es messbar auch. `Roster`/`data/*.json`-Rosterladen trägt noch keine `Disposition` —
das zu erweitern ist Block Ks Aufgabe (echte Spielergenerierung), passend zu F-Cs
eigener Einordnung unten.

Tests: `DispositionBiasTest` prüft `effectiveWeight`s Mathematik direkt (Neutral
reproduziert die Basis exakt, jede Achsen-Extremwert liefert exakt `exp(±STRENGTH)` nur
auf den eigenen Zellen, eine echte aber nicht-kuratierte Zelle bleibt selbst bei
maximaler Disposition unberührt, ein Null-/Negativ-Basisgewicht wird nie eingeschaltet).
Ein neuer `TacticalAiTest` erfüllt F5s eigene DoD direkt: zwei Spieler, identische
Attribute, nur `independence` unterschiedlich (+1 vs. −1), gleiche Karte/Gewichte/
frische Death-Info-Belief — der solo-leanende Spieler wählt `Push`, der
gruppenleanende `Trade`. Bewusst auf der jeweils ersten Entscheidung gemessen (kein
vorher committetes Ziel), um F4s `STICKY_BONUS` als Störgröße zu vermeiden, mit einem
rauscharmen Attributprofil (`GameSense = 100, Consistency = 100`), damit die
Disposition-Score-Lücke (~0,06) deutlich über F3s Rauschboden (σ ≈ 0,008) liegt statt
gegen ihn anzutreten — die Marge wurde vorab in einem Wegwerf-Scratch-Test berechnet,
dieselbe empirie-zuerst-Disziplin wie schon bei F3/F4.

**F6, Skeleton implementiert (2026-09-09):** Die Mechanik aus F-E steht — der volle
Rollenkatalog (Entry beidseitig, Lurker, Support, Rotation, Map-Control) ist bewusst
ein eigener Folge-Schritt, gemeinsam mit dem Nutzer entworfen statt in einer Sitzung
geraten. Neu: `Attributes` bekommt `discipline` als achtes (letztes) Feld, per
Sieben-Argument-Konstruktor-Overload auf neutral `50` defaultet — hält alle ~50
bestehenden `new Attributes(...)`-Aufrufe unverändert, dasselbe Muster wie `Player`s
`Disposition`-Overload aus F5. `Disposition` bekommt `DispositionAxis` (ein
Drei-Werte-Enum plus `valueOf(Disposition)`), wie ein `RoleRule` seine Achse benennt.
Neu in `engine.ai`: `Role`/`RoleAssignment`/`RoleRule` (Interface mit
`filterCandidates`/`preferenceBonus`, beide mit No-op-Default), `EffectiveDiscipline`
(eigenständig, nicht in `TacticalAi` versteckt — `I7` wird dieselbe
Druck-Erosionsformel für Call-Abweichung lesen, ohne von `TacticalAi`s Internals
abzuhängen), zwei wiederverwendbare Regeltypen (`ForbidElsewhereRule`,
`PreferZoneRule`) und `RoleCatalog`/`RoleCatalogLoader` (`data/roles.json`, Schema von
`ai_weights.json`). `TacticalAi` bekommt einen neuen Konstruktor-Overload mit
`Map<PlayerId, RoleAssignment>` (Default: leer, unverändertes Verhalten) — `chooseAction`
filtert Kandidaten über die zugewiesenen `RoleRule`s, bevor F2–F5 überhaupt bewerten,
und summiert ihre Discipline-skalierten Boni zusätzlich zu `STICKY_BONUS`. Ein Beweis-
Eintrag in `data/roles.json`: `Anchor` (verbietet `Hold` abseits der zugewiesenen Zone,
gesteuert von `aggression`; bevorzugt `Hold` auf der zugewiesenen Zone).

Für jeden bestehenden Spieler/jede bestehende Runde als unwirksam verifiziert: leere
Rollenzuweisung (der Default) reproduziert F5s Ausgabe bit-für-bit — Batch-Sanity-Check
(200 Runden, Seed 42) identisch zu F5s eigenen Zahlen bis auf die Nachkommastelle
(A 31,0 % / B 69,0 %, Plant 7,5 %/0 %, Rundendauer 22,5 s im Schnitt). Fingerprint auf
`F6-v1-skeleton` erhöht (`decision=scored-considerations-with-noise-hysteresis-
disposition-and-roles`) — bewusst als Skeleton markiert, nicht als abgeschlossenes F6.

Tests (274 insgesamt im Engine-Modul): `EffectiveDisciplineTest` prüft die
Ungehorsams-Formel direkt (Null-Pull → immer null, Maximal-Pull bei maximaler
Discipline → exakt `DISOBEY_FLOOR`, nie null; Discipline senkt die Wahrscheinlichkeit
monoton). `ForbidElsewhereRuleTest` — statistisch über 500–1000 Läufe mit festem Seed:
Null-Aggression gehorcht immer; niedrige Discipline + hohe Aggression gehorcht meist
nicht; hohe Discipline + hohe Aggression gehorcht meist, aber nie zu 100 %.
`PreferZoneRuleTest` prüft den linearen Bonus direkt. `RoleCatalogLoaderTest` deckt
den echten Katalog sowie alle Ablehnungsfälle ab (unbekannter Regeltyp, unbekannte
Aktion, unbekannte Achse, unbekanntes Feld, falsche Schema-Version). `RoleIntegrationTest`
schließt die Kette über einen echten `TacticalAi`-Konstruktor und eine echte Runde:
ein Null-Pull-Anchor bleibt über 40 Ticks auf seiner Zone, obwohl `TeamBalance` ohne
Rolle klar die andere Site favorisieren würde (deterministisch gewählt, keine
statistische Marge gegen F3s Rauschen nötig).

**Grenzen (zum Skeleton-Stand):** Nur `Anchor` existierte an dieser Stelle, als Beweis
der Mechanik. `AWPer` (Kaufpriorität) und IGL bleiben absichtlich außerhalb dieses
Systems, siehe F-E. `EffectiveDiscipline`s Konstanten (`PRESSURE_SLOPE`,
`DISOBEY_FLOOR`) sind unkalibrierte Platzhalter wie jede andere Konstante hier, D6/G3s
Aufgabe bleibt offen.

**F6-Katalog, erster Durchgang (2026-09-10):** Vier weitere Rollen in
`data/roles.json`, zwei weitere `RoleRule`-Typen, ein `invert`-Feld — alle drei aus dem
tatsächlichen Bauversuch entstanden, nicht vorab geplant (siehe DECISIONS.md für den
vollen Fund-Hergang). `invert` behebt eine echte Lücke: `Lurker`s „nicht traden" wird
von *niedriger*, nicht hoher `INDEPENDENCE` versucht — ein naives `max(0, independence)`
hätte genau verkehrt gelesen. `ForbidRule`/`PreferActionRule` (`ForbidElsewhereRule`/
`PreferZoneRule`s zonenlose Geschwister) wurden nötig, weil `Trade`s Zielzone erst beim
Tod eines Teamkollegen feststeht, nie zum Zuweisungszeitpunkt — `PreferActionRule`
funktioniert dabei sogar für `Peek` (kein `ZoneObjective`), ganz ohne neuen Code.

Neue Rollen: `Entry` (`preferZone Push`) und `Clear` (`preferZone Hold`) — dieselbe Idee
auf beiden Seiten, aber zwei Einträge statt einem, weil `Push` nur T-seitig und `Hold`
nur CT-seitig überhaupt als Kandidat existiert. `Lurker` (`forbid Trade`, invertiert auf
`INDEPENDENCE`, plus `preferAction Peek`). `Support` (`preferAction Trade`) — bewusst
minimal, eine Defuse-Komponente wurde erwogen und verworfen statt geraten.

Offen, bewusst nicht entschieden: **Map Control** ist mechanisch identisch zu `Anchor`
(nur die zugewiesene Zone unterscheidet sich, Site vs. `MID`) — noch keine eigene
Rolle, Frage an den Nutzer, ob ein eigener Name trotzdem sinnvoll ist. **Rotation**
braucht ein Ziel, das sich erst zur Laufzeit ergibt (die jeweils schwächer verteidigte
Site) — eine echt andere Regelform, die keiner der vier bestehenden Typen abdeckt,
bewusst nicht versucht. **AWPer**s Verhaltenshälfte ist noch offen, welche
Considerations sie tragen sollte.

Für jede bestehende Runde als unwirksam verifiziert: Batch-Sanity-Check (200 Runden,
Seed 42) identisch zu den Skeleton-Zahlen bis auf die Nachkommastelle. 285 Tests
insgesamt im Engine-Modul.

**F6-Katalog, Bucket 1/2 (2026-09-10):** Direkte Nutzerfrage — „kann die aktuelle
Implementierung das überhaupt leisten, was Rollen können sollen?" — mit konkreten
Beispielen (Anchor soll passiv sein und Zeit erkaufen; Entry soll pushen, *wenn* er
gedeckt ist, nicht immer; Anchor soll erst rotieren, *sobald* die Bombe woanders
bestätigt ist). Die Beispiele sortieren sich sauber in drei Eimer, siehe DECISIONS.md
für den vollen Vergleich: **Eimer 1** — gehört in eine neue, generisch bewertete
`Consideration`, nicht ins Rollensystem. **Eimer 2** — das Rollensystem kann es noch
nicht: eine Regel, die nur *solange ein Rundenzustand gilt* wirkt, nicht nur
personality-skaliert. **Eimer 3** — braucht einen Block, der noch nicht existiert
(Utility = Block H, IGL-Calls/Comms-getriebene Rotation = Block I) — hier dokumentiert
als offen, nicht vorgetäuscht; das JSON-Schema erlaubt, das später ohne Umbau
nachzurüsten.

Eimer 1: `TeamCommitmentConsideration` (existierte schon für `PickupBomb`) auch für
`Push` verdrahtet, plus Platzhalter-Gewicht 0,5 in `ai_weights.json` — „bin ich gerade
gedeckt, bevor ich pushe", eine echte, globale Verbesserung für jeden Spieler, nicht nur
für Entry. Eimer 2: neues `RoundCondition`-Interface (mit `negate()`) plus
`ConditionalRule` — ein Decorator, keine fünfte Regelart, damit jede bestehende *und
künftige* Regel kostenlos gate-fähig wird. Zwei Bedingungen: `BombPlantedElsewhere`
(Bombe an einer anderen Site als der zugewiesenen Zone gelegt/defused — liest
`round.bomb().state()` direkt, dieselbe Quelle wie `TeammatesCovering`/`ThreatAbsence`,
ehrliche bestehende Vereinfachung, keine neue Inkonsistenz) und `TeammatesNearby(minCount)`
(mindestens `minCount` lebende Teamkollegen in der eigenen Zone — das Gate-Gegenstück
zu Eimer 1s Consideration, dieselbe Tatsache, hier als Schranke statt als Score).

Direkt angewendet: `Anchor`s `forbidElsewhere` läuft jetzt in
`ConditionalRule(new BombPlantedElsewhere().negate(), ...)` — die Rotations-Sperre
gilt nur, solange die Bombe *nicht* anderswo bestätigt ist; danach ist eine späte
Rotation eine normale, bewertete Option (`TeamBalance`/Distanz entscheiden dann), statt
die ganze Runde gesperrt zu bleiben. Der `preferZone`-Teil bleibt bewusst unbedingt —
„spät", nicht „sofort", ergibt sich schon aus der bestehenden Präferenz, ohne
Timer-Hardcoding. `Entry`s `preferZone Push` läuft jetzt in
`ConditionalRule(new TeammatesNearby(1), ...)` — der Push-Bonus greift nur, wenn
mindestens ein Teamkollege tatsächlich mit in der Zone steht.

Für rollenlose Spieler als unwirksam verifiziert — isoliert von Eimer 1: der
Bucket-2-Mechanismus allein ändert nichts, da ihn ohne Rollenzuweisung niemand
aufruft. Der Batch-Sanity-Check (200 Runden, Seed 42) verschiebt sich trotzdem, von
A 31,0 % / B 69,0 % (Katalog erster Durchgang) auf A 28,0 % / B 72,0 % (Plant 8,0 %/0 %,
Rundendauer 19,7 s im Schnitt) — vollständig auf Eimer 1s neues, global wirksames
`Push:teamCommitment`-Gewicht zurückzuführen, nicht auf Eimer 2. Als Datenpunkt
dokumentiert, nicht kalibriert. 295 Tests insgesamt im Engine-Modul.

**F6-Katalog, Arbeitsweise ab jetzt (2026-09-10):** Rollen entstehen ab hier im
Vorschlag-Reaktion-Umsetzung-Zyklus pro Rolle, nicht mehr in Sitzungs-Batches: erst der
konkrete Regelvorschlag mit Begründung, dann Nutzer-Korrektur, wiederholen bis
freigegeben, erst dann Code. **Anchor** war die erste Rolle in diesem Zyklus: eine neue
Regel, `preferAction Peek -0,2` — die erste absichtliche Nutzung eines *negativen*
`maxBonus` (`PreferActionRule` unterstützte das schon rein rechnerisch, war aber nie als
Absicht dokumentiert oder getestet) — Anchor soll keine Angles für Picks abklappern,
das widerspricht „sein Leben wertschätzen". Bewusst schmal: `Fallback`/`Defuse` bleiben
unangetastet, da echte Gefahrenerkennung für einen Anchor nicht schlechter sein soll
als für jeden anderen Spieler — nur optionale Risiken (Peeken) werden gedämpft.

Zwei Punkte aus der ursprünglichen Anchor-Beschreibung wurden **nicht** gebaut und
stattdessen in `data/roles.json`s neuem `metadata.reserved` festgehalten, nicht
stillschweigend fallengelassen: „nutzt Utility, um Zeit zu erkaufen" (Block H, es gibt
noch keine Utility-Aktion überhaupt) und „...oder wenn der IGL die Rotation ruft" als
Alternative zu `bombPlantedElsewhere` (Block I; mechanisch nur ein künftiges
`RoundCondition.or(...)`, `negate()`s Geschwister, bewusst nicht vorab gebaut, da es
noch nichts zum Verknüpfen gibt). Für rollenlose Runden als unwirksam verifiziert
(Batch-Sanity-Check identisch zum vorherigen Durchgang). 296 Tests insgesamt.

**Entry, dieselbe Runde — eine Korrektur am Modell, kein Code.** Nutzer-Einwand, bevor
`teammatesNearby(1)` als fertige Antwort missverstanden werden konnte: Push-Timing soll
gar nicht Entrys eigene lokale Entscheidung sein — es soll dem Team-Call folgen
(„Push A" vom IGL/Gameplan), Entry geht zuerst, *wenn die Gruppe geht*, nicht wann immer
zufällig ein Teamkollege in der Nähe steht. In `data/roles.json`s `metadata.reserved.Entry`
festgehalten, reine Dokumentation, keine Regeländerung: sobald Block Is Call-System
existiert, ersetzt eine `IglCalledPush`-artige `RoundCondition` vermutlich
`teammatesNearby(1)`, statt sie nur zu ergänzen — der echte Auslöser ist der Call, nicht
lokale Nähe; die heutige Bedingung ist ein ehrlich benannter Platzhalter dafür, kein
endgültiges Design. Ebenfalls festgehalten: Entrys eigenes Utility-Item („nutzt Utility
schnell für Map Control, weil er eher stirbt"), gleicher Block-H-Status wie bei Anchor.

**Supports eigenes Utility-Item wurde im vorherigen Durchgang übersehen, hier
nachgetragen:** „bietet Utility für Fights" (einen Teamkollegen *vor* dem Duell
vorbereiten, nicht nur danach traden) — die bestehende `preferAction Trade`-Regel deckt
nur die Nachher-Hälfte von Supports Aufgabe ab. Gleicher Block-H-Status wie die anderen
beiden.

**F6-Katalog: Clear entfernt, Lurker erster Durchgang (2026-09-10):** `Clear`
(CT-Gegenstück zu `Entry`) auf expliziten Nutzerwunsch entfernt, kein Ersatz. `Lurker`
durchlief zwei Korrekturrunden im Vorschlag-Reaktion-Zyklus, beide dokumentiert, nicht
nur das Endergebnis: (1) die ursprüngliche `forbid Trade`-Regel war falsch der Art
nach, nicht nur in den Parametern — ein Lurker soll ganz normal traden, wenn er zufällig
einen Teamkollegen hat, seine Trade-Seltenheit soll sich daraus ergeben, dass er meist
allein steht, nicht aus einer unterdrückenden Regel. Komplett entfernt, nicht angepasst.
(2) Der eigene erste Lösungsvorschlag für „sein Leben festhalten, wenn entdeckt" leckte
Information, die der Spieler nicht haben dürfte — eine `Spotted`-Bedingung, die den
eigenen `CombatStatus`-Zieleintrag eines Gegners liest, ist Allwissenheit, genau das,
wovor die Belief/Perception-Architektur (Block E) schützen soll; dieselbe Disziplin gilt
jetzt auch für `RoleRule`-Bedingungen, nicht nur für `Consideration`s. Ersetzt durch eine
strukturell andere, unbedingte, Discipline-skalierte Abschreckung auf `Push`
(`preferAction Push -0,15`) — `Peek` bleibt das Informations-Werkzeug (kurz, geringes
Commitment von Natur aus), „weniger kampfbereit" bildet sich auf *Commitment* ab, das
`Push` repräsentiert und `Peek` strukturell nicht.

„Wartet auf Information, bevor er spät einsteigt" bekam bewusst **keine** neue Regel —
`InformationUrgency`/`BeliefMatch` und F5s `independence`-Bias liefern das schon,
eine Lurker-eigene Mechanik obendrauf würde dasselbe Signal doppelt zählen.

Zwei Punkte als offen festgehalten: „wirft keine Utility, wenn unbekannt" (Block H) und
— beim Nachschauen bestätigt: **lautloses Bewegen/Schritte vermeiden existiert
nirgends im Engine**, nicht nur für Lurker aufgeschoben — `Mover` hat eine feste
Geschwindigkeit pro Spieler ohne Stealth-Wahl, `RoundSimulator.detectFootsteps()` löst
bei jedem Zonenwechsel unbedingt ein Schrittgeräusch aus. Passt zu keinem bestehenden
künftigen Block sauber, als eigene offene Lücke markiert, kein Block-Buchstabe geraten.

Für rollenlose Runden als unwirksam verifiziert (Batch-Sanity-Check identisch zum
vorherigen Durchgang). 297 Tests insgesamt.

**F6-Katalog: Support, erster Durchgang (2026-09-15):** Zwei neue Regeln, beide
`preferAction`, keine neuen Regeltypen nötig. `PickupBomb +0,2` — ein Support ist
derjenige, der die fallengelassene Bombe zuverlässig fürs Team aufhebt, verstärkt
`TeamCommitmentConsideration`s bestehendes generisches Signal statt es zu ersetzen,
dieselbe Schichtung wie bei Entrys Push-Präferenz auf `Push` (Eimer 1). `Push -0,15` —
ein Support folgt dem Entry, statt selbst zu führen; genau wie bei Lurkers
Push-Abschreckung als offene Frage vorgeschlagen, nicht behauptet, und vom Nutzer direkt
bestätigt: „ein echter Support folgt, ist aber nicht wirklich bequem damit, zuerst zu
gehen." Dieselbe Zahl wie bei Lurker, aber bewusst unterschiedlich begründet — Lurker
vermeidet unnötige Fights, Support ist einfach nicht der, der den Kontakt eröffnet;
zwei verschiedene Rollen kommen zufällig auf dieselbe Zahl, nicht eine Regel mit zwei
Bedeutungen. Supports Utility-Item war schon aus dem vorherigen Durchgang reserviert.

Für rollenlose Runden als unwirksam verifiziert (Batch-Sanity-Check identisch zum
vorherigen Durchgang). 297 Tests insgesamt.

**F6-Katalog: Rotation und Map Control, erster Durchgang (2026-09-15):** Beide Rollen
durchliefen eine echte Korrektur vor der Umsetzung, dieselbe Disziplin wie bei Lurkers
zwei Runden. **Rotation** (CT-only): erster Vorschlag verstärkte `TeamBalanceConsideration`
(weniger Verteidiger = mehr Zug) — vom Nutzer direkt korrigiert: es geht nicht um
Verteidiger-Anzahl, sondern darum, wohin er (oder künftig der IGL) den Gegner erwartet
— eine Glaubens-, keine Kopfzahl-Frage. `BeliefMatchConsideration` berechnet genau das
schon, aber nur für `Trade`/`Peek` — **verallgemeinert** auf jedes `ZoneObjective`
(`Peek` behält sein eigenes `intoZone()`), in `Hold`s Registry + `ai_weights.json`
verdrahtet (`beliefMatch: 1.0`) als echte, generelle Verbesserung für jeden CT-Spieler,
nicht nur für Rotation. Neue `PreferBelievedEnemyZoneRule` nutzt dieselbe Consideration
direkt wieder (keine doppelte Logik) als Rotations eigene Verstärkung, skaliert sowohl
mit Discipline als auch mit Glaubensstärke. Reserviert: „oder der IGL erwartet [den
Gegner dort]" — braucht Block I.

**MapControl** (T-seitig, Gegenstück zu Anchor): erster Vorschlag nahm an, es sei
mechanisch identisch zu Anchor mit anderer Zone — vom Nutzer korrigiert: Anchor ist
CT-only, MapControl ist die T-seitige Entsprechung, hält einen Teil der Karte, gibt
diesen Raum aber bereitwillig auf, wenn er den Fight nicht gewinnen erwartet (z. B.
„erwartet viele CTs pushen") — das Gegenteil von Anchors passivem Halten. Beim
Nachprüfen gegen `TacticalAi.candidatesFor` eine echte architektonische Lücke gefunden:
`Push`/`Hold`-Kandidaten entstehen ausschließlich für die zwei konfigurierten Bombensites
— eine auf `MID` zugewiesene Rolle hätte nichts Legitimes zum Halten gehabt.
Behoben mit neuer `InjectZoneCandidateRule` — fügt einen `Push`/`Hold`-Kandidaten für die
zugewiesene Zone hinzu, falls noch keiner existiert (mit Duplikat-Prüfung, sonst zwei
unabhängige F3-Rauschwürfe für dieselbe Zone). Genau das macht „hält einen Teil der
Karte" ehrlich, nicht nur Anchor umbenannt. MapControls „gibt Raum auf, wenn unter
Druck" wurde bewusst als einfache Version gebaut (`preferAction Fallback +0,3`, unbedingt)
statt der volleren, glaubensbasierten Variante (eine neue Consideration, die zählt, wie
viele *verschiedene* Gegner er gerade glaubt in der Nähe zu haben) — auf Nutzerwunsch
für diesen Durchgang, reserviert statt verworfen.

Nebenbei behoben: ein fehlerhaftes Zeichen (`]1` statt `]`) war in `data/roles.json` auf
der Platte aufgetaucht — ungültiges JSON, gemeldet statt still gepatcht, aber im
selben Edit behoben, da es jede weitere Änderung sowieso blockiert hätte.

Für rollenlose Runden als unwirksam verifiziert — keine Batch/Viewer-Rolle trägt
Rotation/MapControl. Der Batch-Sanity-Check verschiebt sich trotzdem deutlich, von
A 28,0 % / B 72,0 % auf A 51,0 % / B 49,0 % (Plant 4,5 %/0 %, Rundendauer 13,4 s im
Schnitt) — vollständig auf `Hold.beliefMatch`s neues, generelles Gewicht zurückzuführen,
nicht auf eine der beiden neuen Rollen. Als Datenpunkt dokumentiert, nicht kalibriert.
308 Tests insgesamt.

**F6-Katalog: AWPer, erster Durchgang (2026-09-15):** Nur die Verhaltenshälfte, bewusst
klein gehalten, keine neuen Regeltypen. `preferAction Reposition -0,2` (geduldig, hält
den Angle statt zu fummeln) und `preferAction Push -0,15` (führt den Push nicht an —
sein Wert ist die lange Sichtlinie, nicht die Tür zuerst). Kaufpriorität bleibt für
Block J reserviert, wie von Anfang an angemerkt. Für rollenlose Runden als unwirksam
verifiziert (Batch-Sanity-Check identisch). 309 Tests insgesamt.

**Damit deckt der Katalog jede Rolle aus der ursprünglichen Nutzerliste ab**: Anchor,
Entry, Lurker, Support, Rotation, MapControl, AWPer — Clear entfernt, IGL bewusst
außerhalb dieses Systems (Block Is eigenes Konzept). Vier wiederverwendbare Regeltypen,
eine Kandidaten-Injektionsregel, eine glaubensverstärkende Regel und ein
Bedingungs-Decorator mit zwei `RoundCondition`s — der gesamte Katalog ohne einen
einzigen Regeltyp mehr als tatsächlich gebraucht, `data/roles.json` erledigt den Rest
als reine Daten.

---

#### F-A: Rollen sind weder Stats noch Tags — sondern eine dritte Ebene

Die Frage „implementiert man Rollen über Stats oder über Tags" hat eine dritte Antwort, weil hier drei Dinge zusammengeworfen werden, die getrennt gehören:

| Ebene | Was es beantwortet | Form | Ändert sich |
|---|---|---|---|
| **Attribute** | Wie *gut* bin ich? | 5 Zahlen (1.8) | langsam, alters- und potentialgebunden |
| **Disposition** | Was *will* ich tun? | Vektor, 3 Achsen | mittelfristig, durch Training |
| **Rolle** | Was *soll* ich tun? | Zuweisung pro Runde/Seite | sofort, vom IGL/Manager |

Warum keine der beiden einfachen Antworten funktioniert:

- **Nur Stats:** Attribute beschreiben Fähigkeit, nicht Neigung. `Aim 85` sagt dir nichts darüber, ob der Spieler Raum nehmen *will*. Ein Lurker und ein Anchor können nahezu identische Attributprofile haben und sich völlig unterschiedlich verhalten. Außerdem könnte der Manager dann keine Rollen zuweisen — und das ist ein Kern-Feature.
- **Nur Tags:** Wenn der Tag das Verhalten vollständig bestimmt, hört das Attribut auf zu zählen. Ein `LURKER`-Tag auf einem Spieler mit schlechtem Game Sense muss einen *schlechten* Lurker ergeben, nicht ein anderes Verhaltensmuster.

Die Disposition ist der fehlende Teil:

```java
record Disposition(
    double aggression,     // Raum nehmen ↔ Raum halten
    double independence,   // allein arbeiten ↔ im Verbund bleiben
    double utilityFocus    // eigene Frags ↔ Team-Setup   (Baiter ↔ Support)
) {}
```

**Drei Achsen zum Start, nicht acht.** Gleiche Regel wie bei Attributen und IGL-Stil: eine Achse existiert nur, wenn eine Mechanik sie liest *und* eine Statistik sie zeigt.

Der elegante Nebeneffekt: **Rollennamen werden zu abgeleiteten Beschreibungen, nicht zu harten Kategorien.** „Lurker" ist einfach ein Name für eine Region in diesem Raum (hohe `independence`, niedrige bis mittlere `aggression`). Die UI kann sagen „dieser Spieler spielt wie ein Lurker", indem sie den nächstgelegenen Archetyp sucht. Du brauchst keine Enum-Taxonomie und keine Sonderfälle für Mischtypen.

#### F-B: Die eigentliche Mechanik ist die Reibung zwischen Rolle und Disposition

Das ist der Punkt, an dem das interessant wird.

```
finalWeights = lerp(dispositionBias, roleTarget, effectiveDiscipline)
```

- Hohe `Discipline` → der Spieler spielt die zugewiesene Rolle, auch gegen seine Neigung
- Niedrige `Discipline` → seine eigene Tendenz blutet durch; er lurkt, obwohl er Support spielen sollte
- Zusätzlich sinkt `effectiveDiscipline` unter Druck (Eco, hinten liegend, Clutch) — dann fallen Spieler in ihre Natur zurück

Damit tut `Discipline` endlich echte Arbeit, und es entsteht eine Sache, die Manager-Spiele fast nie haben: **Rollenbesetzung, die schiefgehen kann, ohne dass du einen Malus draufrechnest.** Setzt du einen naturgemäß passiven Spieler als Entry ein, zögert er im Round-Log sichtbar, kommt zu spät in den Site-Hit, und die Utility ist verpufft. Kein „Unhappiness-Modifikator" nötig — es fällt aus der Simulation heraus.

#### F-C: Disposition ist der zweite Entwicklungspfad

Direkt relevant für den Manager-Teil (Block K), deshalb gehört die Datenstruktur schon in F5.

Zwei getrennte Entwicklungsachsen:

| | Attribute | Disposition |
|---|---|---|
| Ändert sich | langsam | mittelschnell |
| Grenze | `Potential`, Alterskurve | Persönlichkeit, Gewohnheit |
| Steuerung | Training, Spielzeit, Coach | gezieltes Rollen-Coaching |
| Kann scheitern | selten (nur langsam) | **ja, dauerhaft** |

„Kann man einen Entry dazu umerziehen, weniger zu pushen?" → Ja, aber es ist ein Projekt, es kostet Zeit, und es kann teilweise scheitern. Ein 17-Jähriger ist formbar. Ein 28-Jähriger mit zehn Jahren Entry-Fragging ist es kaum noch.

Das gibt jungen Spielern einen Wert **jenseits von rohem Potential** — sie sind formbar. Und es macht Coaching-Staff zu einer echten Investition statt zu einem Prozentbonus.

#### F-D: Jeder Spieler hat ein IGL-Profil, auch die schlechten Leader

Bestätigt und wichtig für die Konsistenz: `IglProfile` (Block I-A) ist bei **jedem** Spieler vorhanden, nicht nur bei ausgewiesenen IGLs. Es liegt brach, solange er nicht IGL ist. `Leadership` entscheidet über die Qualität und darf katastrophal sein.

Folge: Du kannst jeden zum IGL machen und live sehen, wie es scheitert — und du kannst einen jungen Spieler mit schwachem `Leadership`, aber hohem Potential gezielt zum IGL entwickeln. Das ist eine gute Langzeit-Manager-Entscheidung.

**Generierungs-Hinweis:** Erzeuge `IglProfile` **korreliert mit `Disposition`**, nicht unabhängig. Ein naturgemäß aggressiver Spieler sollte selten ein Slow-Default-Caller sein. Korreliert, aber nicht determiniert — die Ausreißer (der ruhige Caller, der selbst aggressiv spielt) sind genau die interessanten Spieler. Ohne diese Korrelation fühlen sich generierte Spieler zusammengewürfelt an.

#### F-E: F6s Mechanik — `RoleRule` statt Gewichts-Lerp, ein Ungehorsams-Wurf statt Hardcoding

F-B beschreibt Rolle↔Disposition-Reibung noch abstrakt als Gewichts-Lerp
(`finalWeights = lerp(dispositionBias, roleTarget, effectiveDiscipline)`). Das trägt
konzeptionell weiter — Rolle und Disposition stehen weiter in Reibung, moduliert von
Discipline —, aber die *konkrete* Umsetzung hat sich geändert, per Nutzerkorrektur beim
Planen von F6: eine Rolle wie „Anchor", „Entry", „Lurker", „Support", „Rotation" oder
„Map-Control-Spieler" lässt sich nicht sauber als Punkt im dreiachsigen
`Disposition`-Raum ausdrücken — dafür gibt es schlicht zu viele davon, mit zu feinen
Unterschieden. Und eine Rolle soll sich wie eine **echte taktische Anweisung** anfühlen,
nicht wie eine weitere Stimme im gewichteten Mittelwert.

**Die Mechanik: `RoleRule` als kuratierbare Regelbausteine, nicht Gewichts-Zellen.**
Eine Rolle (`Role`) ist ein Name plus eine kleine Liste `RoleRule`s — jede Regel filtert
den Kandidatensatz *vor* der eigentlichen F2–F5-Bewertung (verbietet z. B.
`Hold`-Kandidaten außerhalb der zugewiesenen Zone) und/oder vergibt einen
Discipline-skalierten Bonus auf die bevorzugte Aktion (dieselbe „additiver Bonus vor dem
Argmax"-Form, die F4s `STICKY_BONUS` schon bewiesen hat). Alles danach — Considerations,
F3s Rauschen, F4s Hysterese, F5s `DispositionBias` — läuft unverändert auf dem
(gefilterten) Kandidatensatz weiter; eine Rolle weiß nichts von Scores, sie kuratiert nur
die Optionsmenge.

**Der Ungehorsams-Wurf — die eigentliche Nutzeranforderung.** „Die Natur des Spielers
darf nicht aus ihm herausgerechnet werden." Ein Rolle-verbotener Kandidat wird nicht
hart entfernt, sondern pro Neubewertung einmal ausgewürfelt, ob die Regel diesmal greift:

```
pull = max(0, relevanteDispositionsachse)
Ungehorsamswahrscheinlichkeit = pull × (FLOOR + (1 − FLOOR) × (1 − effectiveDiscipline/100))
```

Ein Spieler ganz ohne Neigung in die verbotene Richtung (`pull = 0`) gehorcht immer,
unabhängig von `Discipline` — da ist keine Natur, die durchschlagen könnte. Ein
naturgemäß aggressiver Spieler mit niedriger `Discipline` ignoriert ein „nicht pushen"
meistens; mit hoher `Discipline` sehr selten, aber **nie mit Wahrscheinlichkeit exakt
null** (`FLOOR` sorgt dafür) — exakt das Nutzerbeispiel ("8 von 10 bei niedriger
Disziplin, 1–2 von 10 bei hoher, aber nie null"). Jede verbietende `RoleRule` bindet sich
dafür an genau eine `DispositionAxis` — welche Neigung hier überhaupt zur Versuchung
wird (Anchor/„nicht pushen" bindet an `aggression`, Lurker/„nicht sofort traden" würde
an `independence` binden, usw.).

**Warum das nicht dieselbe Falle wie ein hartes Eligibility-Gate ist** (siehe F5s
Entscheidung dagegen, DECISIONS.md): eine `RoleRule` schränkt ausschließlich den
*taktisch-positionellen* Kandidatenraum ein (welche Zone pushen/halten, ob peeken) —
sie rührt nie an den sicherheitskritischen Eligibility-Gates, die bereits unabhängig von
Rollen existieren (`Fallback` bei echtem Schaden, `Plant`/`Defuse` am Bombentimer). Ein
Anchor, dem `Push` verboten ist, kann trotzdem fliehen, wenn er stirbt — die Rolle engt
die taktische Absicht ein, nie die Selbsterhaltung. Und weil der Ungehorsams-Wurf
strukturell zu jeder `RoleRule` gehört, nicht optional ist, kann eine Rolle prinzipiell
kein Team strukturell lahmlegen — bei genug Restneigung kommt immer jemand durch.
Sollte je eine wirklich unverhandelbare Regel nötig werden (kein taktischer Wunsch,
sondern eine physische Beschränkung), gehört die in die bestehenden harten
Engine-Gates, nicht in `RoleRule` — die Grenze bleibt scharf.

**Zuweisung — pro Runde/Seite, extern, kein neues Feld an `Player`.** Da
`BatchRunner`/`LiveRound` ohnehin für jede Runde eine frische `Player`-Liste bauen,
braucht `RoleAssignment` (Rolle + optionale Zonen-Parameter, z. B. welche Site dieser
Anchor deckt) keine eigene Mutierbarkeit — sie ist einfach ein weiterer
Konstruktor-Input für `TacticalAi`, wie `weights` heute schon. F6 selbst entscheidet
nicht, *welche* Rollen ein Team bekommt — das ist I6s (IGL-AI) künftige Aufgabe, sobald
sie existiert; bis dahin liefern Batch/Viewer/Tests die Zuweisung direkt, dasselbe Muster
wie in jedem Block seit F1 (erst den Mechanismus bauen, ihn extern füttern, später von
einer KI treiben lassen).

**Katalog: JSON-getrieben von Anfang an**, `data/roles.json` im Schema von
`ai_weights.json`/`weapons.json` — neue `RoleRule`-*Typen* (selten) sind Java, neue
*Rollen* (die meiste künftige Arbeit) sind Daten: eine Kombination bestehender
Regeltypen mit eigenen Parametern (welche Aktion, welche Achse, welcher Bonus). Damit
kann der Rollenkatalog wachsen, ohne dass jede neue Rolle eine neue Java-Klasse braucht
— direkt die vom Nutzer gewünschte Erweiterbarkeit.

**Zwei bewusste Auslassungen, keine vergessenen Fälle:**
- **IGL gehört nicht in dieses Rollensystem.** Das ist Block Is eigenes Konzept (I3:
  „IGL als besetzbare Rolle"), mit eigenem `IglProfile`, eigener Mechanik
  (Taktik-*Auswahl* fürs Team, nicht Site-*Verhalten* für einen Spieler) — andere Ebene,
  siehe I-A/I-F oben. Würde man IGL hier einmischen, verwischt genau die Trennung, die
  I-A schon explizit zieht.
- **AWPer** existiert hier nur mit seiner Verhaltenshälfte (geduldig, hält lange
  Sichtlinien, rotiert seltener) — die Kaufpriorität-Hälfte („wer darf die AWP kaufen")
  braucht eine Ökonomie, die erst Block J bringt. Bis dahin ein ehrlich unvollständiges,
  nicht ein vorgetäuscht vollständiges Feature.

---

### Block G — Attribute kalibrieren

| # | Aufgabe | Wer |
|---|---|---|
| G1 | Für jedes Attribut einen Einzel-Sweep fahren (50 → 90 in 5er-Schritten) | S |
| G2 | Attribute ohne messbaren Effekt: entweder streichen oder die fehlende Mechanik bauen | **S** |
| G3 | Gegen die Referenzverteilungen aus D6 kalibrieren | **S** |
| G4 | `BALANCE.md`: Log jeder Änderung mit Vorher/Nachher-Zahlen | S |

**G-Messpass (2026-09-15, expliziter Nutzerauftrag):**

- **G1 erledigt:** Alle acht implementierten Attribute, 50–90 in 5er-Schritten,
  2.000 identische Seeds pro Punkt, beide Seiten auf `arena_01`/`control_01`:
  32 vollständige Kurven, 576.000 Runden. Awping mit AWP; Discipline mit echten
  Rollen/Dispositionen. Zwei zusätzliche rollenbezogene Kurven mit 5.000 Seeds/Punkt.
- **G2 erledigt:** Alle acht Mechaniken haben messbare Effekte. Batch konnte
  Discipline bisher weder laden noch sweepen, setzte sie bei anderen Sweeps auf 50
  zurück und wies keine Rollen zu — Messlücke repariert, keine neue Engine-Mechanik
  erfunden. Discipline kann bei einer schlechten festen Zuweisung die Winrate senken;
  das ist Adhärenz, kein universeller Gewinnbonus. Composure bleibt bis J zurückgestellt.
- **G3 untersucht, Abnahme offen:** 96 Loadout-gefilterte Runden aus 12 geprüften
  Mirage-Matches, Match-Cluster-Konfidenzintervalle, gemeinsame Demo-/Sim-Metriken
  und konkrete MATCH/OUT/N/A-Vergleiche vorhanden. T1-Restabweichungen insbesondere
  bei Trades/Erstkontakt bleiben; alle getesteten Gewichtsanpassungen verfehlen die
  Bestätigungsregel. J-gated Aggregate und geparkte Ebene-A-Werte rechtfertigen keine
  Koeffizientenänderung. Vollständige Profi-Verteilungs-DoD daher nicht abgehakt.
- **G4 erledigt:** Baseline, alle Kandidaten, Vorher/Nachher, abgelehnte Anpassung,
  Konfidenzintervalle und Befehle stehen in `BALANCE.md` und im versionierten Bericht.

Artefakte: `data/calibration/2026-09-15/`; Rohdaten bleiben unter
`generated/fg-calibration/`. `generated/d6-review` ist selbst ein Sim-Export;
verwendet wurden die bereits vorhandenen Profi-Extrakte/Archive unter
`generated/reference/`, ohne erneutes Demo-Parsen. Keine Kampfkonstanten verändert.


**DoD:** Jedes Attribut hat eine dokumentierte Winrate-Kurve. Deine Stat-Verteilungen liegen in derselben Größenordnung wie echte Profi-Daten.

Das ist die eigentliche Spielentwicklung. Alles davor war Infrastruktur.

---

### Block H — Utility (Nades)

| # | Aufgabe | Wer |
|---|---|---|
| H1 | Smoke als dynamischer Occluder im LOS-System | S+D |
| H1b | `Trade`-`expectation` durch Smoke abschwächen (aus C4/H1 zurückgestellt) | S+D |
| H2 | Flash: Zustand am Spieler, wirkt auf `t_react` und Sicht | S+D |
| H3 | Molotov: temporäre Kostenzone im Pathfinding + Schaden | D |
| H4 | Utility-Nutzung in die Utility AI integrieren (Wann werfe ich was wohin?) | **S** |
| H5 | Nach H1–H4: komplette Neukalibrierung (Block G nochmal) | S |

**Daten-Vorarbeit aus C2:** `data/weapon-sources.md` bewahrt Granatenpreise,
Carry-Limits und ausdrücklich ungeprüfte Wirkungswerte. H1 prüft Smoke-Dauer und
optionale HE/Beschuss-Öffnungen; H2 definiert die Flash-Kurve mit B7-Blickrichtung;
H3 prüft getrennte Feuerdauer, Ausbreitung und Schadensrampe für T/CT. Vor HE/Decoy
in H4 müssen Blast-Falloff/Armor bzw. Sound/Expiry spezifiziert werden. Keine
Wirkungskurve aus einem einzelnen Maximalwert erfinden. J1 prüft die Kauf-/Carry-Regeln.

**H1 implementiert (2026-09-15):** `engine.utility.SmokeCloud` implementiert
`SightBlocker` (roadmap 1.5/B5) — Flug (reine Zeitverzögerung, keine Flugbahn, kein
Miss-Chance) → Bloom → aktives Blocken → dauerhaftes Verschwinden, ohne dass je etwas
aus der Blocker-Liste entfernt wird. `RoundSimulator.throwSmoke(thrower, target)`
hängt eine Wolke an; `advanceOneTick()` tickt sie vor `advanceCombat()`, sodass
bestehender LOS-Verlust-Code (Sichtverlust bricht Kontakt ab) unverändert auch für
Smoke greift — keine Sonderbehandlung nötig, genau wie in `SightBlocker`s Javadoc
angelegt. Dauer (18s/180 Ticks) ist die einzige mit einer Quelle (`weapon-sources.md`,
weiterhin unverifiziert); Radius (4,5 Zellen), Fluggeschwindigkeit (2,0 Zellen/Tick)
und Bloom-Zeit (15 Ticks) haben **keine** Quelle und sind Platzhalter wie `DuelModel`s
Kurvenkonstanten — liegen als Konstanten auf `SmokeCloud`, nicht in `weapons.json`
(dort existiert noch kein Granaten-Datenmodell, das ist J1). Bullet/HE-Öffnungen sind
nicht modelliert. AI-gesteuertes Werfen (wann/wohin) bleibt explizit H4; H1 liefert eine
direkte Engine-API (`throwSmoke`). Wurf und Bloom-Abschluss sind im Round-Log sichtbar:
`UtilityThrown` feuert sofort beim Werfen, `UtilityActive` genau einmal, wenn die Wolke
fertig geblüht ist (`SmokeCloud.justActivated()` erkennt den Übergang, ohne dass die
Klasse selbst etwas von Events wissen muss) — kein Tick-für-Tick-Spam über die ganzen
180 aktiven Ticks.

**Offen aus C4, jetzt H1b:** `engine.combat.Trade` gibt einem Trader pauschal
`expectation = 1.0` ("perfekte Information" — die Death-Notification zeigt genau, wo
der Killer steht). Das ist nur korrekt, solange der Killer für den Trader tatsächlich
sichtbar/bekannt ist. Jetzt, wo H1 Smokes als dynamische Occluder eingeführt hat, muss
dieser Bonus entfallen oder abgeschwächt werden, wenn Smoke zwischen Trader und der
zuletzt bekannten Killer-Position liegt — sonst "weiß" ein Trader durch Smoke hindurch,
wo der Killer steht, was nicht realistisch ist. Bewusst nicht in H1 mit erledigt (User-
Entscheidung 2026-09-15), damit H1s Diff auf den Occluder-Mechanismus beschränkt
bleibt — siehe H1b oben. Volle Begründung: `DECISIONS.md`.

**H2 implementiert (2026-09-15):** Zwei Phasen als Zustand direkt auf `Player`
(`applyFlash`/`isFullyBlind`/`flashPenalty`) — Vollblindheit blockiert `sees()`
komplett (bestehende Sichtverlust-Logik greift automatisch, keine Sonderbehandlung),
danach eine Fade-Phase mit klarer Sicht aber weiterhin erhöhtem `t_react`. Dafür genau
eine `engine.combat`-Änderung, mit explizitem User-Go-ahead (2026-09-15): ein neues
`flashPenalty`-Feld auf `Combatant` plus ein multiplikativer Term in `DuelModel.tReact`
— sonst nichts in `combat/` angefasst. `engine.utility.FlashBang` leitet beide
Fensterlängen aus einer einzigen distanzbasierten Intensität ab (1,0 auf Punktleere,
0,0 ab einer Platzhalter-Maximalreichweite) statt zwei unabhängig erfundenen Kurven.
Ziel-Ermittlung nutzt dieselbe `SightCone`+Blocker-Kombination wie `sees()` (FOV+LOS
zur Detonation) — eine Smoke zwischen Opfer und Flash schützt bereits automatisch.
`RoundSimulator.throwFlash(thrower, target)` spiegelt `throwSmoke`s Form (inklusive
`UtilityThrown`); Detonation ist ein Einmal-Ereignis über einen `PendingFlash`-Countdown
in `advanceUtility`, keine dauerhafte Occluder-Fläche, und emittiert `PlayerBlinded`
für jedes tatsächlich betroffene Opfer, sodass Blenden im Round-Log sichtbar ist. Kein
Team-/Werfer-Ausschluss. Blickwinkel-Gradient innerhalb des Sichtkegels und
Expositionsdauer bleiben bewusst offen (User-Entscheidung), genauso wie
Bullet/HE-Öffnungen bei H1. Vollblind-Maximaldauer (~5s) ist die einzige Zahl mit
Quelle; Fade-Dauer und effektive Reichweite sind Platzhalter auf `FlashBang`, gleiche
Behandlung wie `SmokeCloud`s und `DuelModel`s Konstanten.

**H3 implementiert (2026-09-15):** `engine.utility.MolotovFire` spiegelt `SmokeCloud`s
Lebenszyklus (Flug → Entzünden → aktiv → erloschen), implementiert aber ein neues
`engine.map.PathHazard` statt `SightBlocker` — Feuer blockiert bei dieser Genauigkeit
keine Sicht, kostet aber extra im Pathfinding und brennt. `Pathfinder.findPath` bekommt
einen neuen Overload mit `List<PathHazard>`; der bisherige 3-Parameter-Overload
delegiert mit leerer Liste, sodass `engine.ai.TacticalAi` unverändert bleibt und gleich
weiterläuft. Schaden rampt ausdrücklich statt flacher DPS (`data/weapon-sources.md`s
eigene Anweisung): ein `fireExposureTicks`-Zähler auf `Player` (setzt sich zurück,
sobald verlassen) treibt `MolotovFire.damagePerTick`, das linear von einem
Platzhalter-Minimum zu einem Platzhalter-Maximum über ein Platzhalter-Rampfenster
steigt, dann plateaut. Schaden läuft über denselben generischen
`RoundState.applyDamage`-Pfad wie Waffenschaden — kein `engine.combat`-Kontakt für
Feuer. Nur Aktivdauer (~7s) hat eine Quelle; Radius, Zünddelay, Rampfenster/-werte und
Pathfinding-Mehrkosten sind Platzhalter. AI-gesteuertes Werfen und tatsächliches
Konsultieren des kostenbewussten Pathfindings bleiben H4 — H3 macht beides nur verfügbar
und getestet. Kein Team-/Werfer-Ausschluss. Emittiert `UtilityThrown` beim Werfen und
`UtilityActive` beim Entzünden sowie `FireDamage`/`FireKill` pro betroffenem Spieler,
sodass Molotovs im Round-Log genauso sichtbar sind wie Smoke und Flash.

**H4 implementiert (2026-09-16, User-Entscheidung: "you do it please" statt der im
Roadmap markierten reinen S-Eigenleistung):** `ThrowSmoke(zone)`/`ThrowFlash(zone)` sind
zwei neue `TacticalAction`s, die in genau demselben gewichteten Kandidatenpool wie
`Push`/`Hold`/etc. mitbieten — kein separater Entscheidungslayer. Eignung ist nur "hat
dieser Spieler noch eine übrig" (Platzhalter-Vorrat pro Runde: 1 Smoke, 2 Flash, aus den
bereits in `weapon-sources.md` notierten Carry-Limits, da Block Js Wirtschaft noch nicht
existiert); *ob* es gerade sinnvoll ist, entscheidet ausschließlich Scoring, dieselbe
"Eignung ist hartes Gate, Priorität ist Ermessenssache"-Regel wie bei jeder anderen
Aktion. Zwei neue Considerations tragen beide Roadmap-DoD-Beispiele mit nur zwei
Signalen statt drei: `PressureConsideration` (wiederverwendet `TacticalAi.pressureOf`,
bereits für F3 gebaut) für den einsamen bedrängten Anchor; die bestehende
`TeamCommitmentConsideration` für den vorbereiteten Executen-Trupp. Wurf-Ausführung
ruft `RoundSimulator.throwSmoke`/`throwFlash` auf und setzt die Selbstverpflichtung
sofort auf `null` zurück — ein Einmal-Ereignis, kein `COMMIT_TICKS`-Halten wie bei
`Push`/`Hold`.

Die Rolle-Ebene (F6) bekam ihre eigenen, bereits im Katalog als "reserved" vermerkten
Lücken gefüllt: `Anchor` bevorzugt `ThrowSmoke` ("uses utility to buy time when
pressured"), `Entry` bevorzugt `ThrowFlash` ("uses utility fast"), `Support` bevorzugt
beide ("offers utility for fights" — die bestehende `Trade`-Regel deckte bisher nur die
Nachträglich-Hälfte ab), `Lurker` verbietet beide bedingt über eine neue
`AlreadyEngaged`-`RoundCondition`, negiert ("don't throw utility when unknown" — das
Verbot gilt nur, solange noch kein Kampfziel erfasst ist). `DispositionBias`s eigener
Klassenkommentar hatte Block Hs Utility-Entscheidungen bereits vorab als "much more
natural, stronger future home" für die bislang kaum genutzte `UTILITY_FOCUS`-Achse
benannt — genau diese Einlösung: `ThrowSmoke`/`ThrowFlash`s `teamCommitment`-Zelle wird
jetzt von ihr Richtung Team-Setup-Pol verschoben.

Molotov bleibt in H4 bewusst ohne AI-Anbindung: keine der beiden DoD-Zeilen verlangt es,
und ein Auslöser ohne echten Anlass wäre erfunden, nicht abgeleitet — offen für einen
späteren, eigens motivierten Nachtrag. Ebenso offen: `Pathfinder`s kostenbewusster
Overload aus H3 wird von keiner KI konsultiert (kein `engine.ai`-Aufrufer existiert
dafür); H4 macht nur die Wurf-Entscheidung selbst real.

**H5-Nachkalibrierung (2026-09-17, Messpass abgeschlossen; Abnahme offen):** G wurde mit aktiver Smoke-/Flash-AI
und utility-bewusster Blicklogik wiederholt. Das feste Protokoll steht in
`data/calibration/2026-09-16-utility/PROTOCOL.md`: alle acht Attribute, beide Seiten,
Arena/Control, zusätzliche Rollen-Probes, derselbe erneut geprüfte D6-Loadout-Cohort
und getrennte Trainings-/Validierungs-/Bestätigungs-Seeds. `utility.csv` exportiert
jetzt rohe Würfe, Aktivierungen und Blend-Expositionen; der Szenario-Fingerprint ist
`H5-v1-utility`. Engine-Entscheidungen und Kampfkonstanten bleiben unverändert.

Alle 32 Attributkurven und zwei Rollen-Probes sind abgeschlossen: insgesamt
690.000 Kalibrierungsrunden plus 2.200 Diagnoserunden. G1/G2/G4 sind erneut
dokumentiert; G3 wurde verglichen, seine vollständige Verteilungsabnahme bleibt
offen. 40.000 identische All-80-Event-Hash-Paare bestätigen die Wiederholbarkeit
zwischen vergleichbaren Sweeps. Ergebnisse und Konfidenzintervalle:
[H5-Bericht](data/calibration/2026-09-16-utility/REPORT.md),
[Utility-/Timing-Diagnose](data/calibration/2026-09-16-utility/UTILITY.md).

Die unabhängige Bestätigung des besten Gewichtskandidaten (`ThrowSmoke.pressure`
1,5→0,5) ist abgeschlossen: Verbesserung auf Control, aber keine abgesicherte
Verbesserung auf Arena oder Map1. Deshalb bleiben die bisherigen Gewichte erhalten.
Alle acht implementierten Attribute zeigen in mindestens einem H5-Fixture einen
messbaren Winrate-Effekt; Richtung und Stärke hängen weiter von Seite/Rolle ab.

**H5-Abnahmegrenze:** Die vollständige Profi-Verteilungs-DoD bleibt offen. Auf Map1
erzeugen 37.719 Flash-Würfe in 2.000 Bestätigungsrunden keine einzige protokollierte
Blend-Exposition; mindestens 90 % werden bis 0,1 s geworfen. Der einzige positive
Flash-Score-Faktor normiert sein Gewicht heraus, daher löst Umgewichten das Problem
nicht. Ein separater Diagnoseversuch zeigt zudem eine Consistency-Inversion unter
dieser Utility-Policy. Nächste Verhaltensarbeit: wissens-/geometriebasierte Bewertung
von Wurfgelegenheit und Ziel, ohne fest geschriebene Watch-Areas; Details in
`data/calibration/2026-09-16-utility/FOLLOW-UP.md`. Vorher/Nachher und Ablehnungsregel:
`BALANCE.md`. Molotov-AI/Feuerstatistiken, H1b, IGL-Tempo und J-Gates behalten ihren
eigenen Umfang; sie werden nicht durch Kampfkoeffizienten verdeckt.

**DoD:** Ein CT-Anchor smoket sich raus, wenn er allein gegen drei steht. Ein T-Team wirft Utility vor einem Execute. Beides ohne dass du es explizit skriptest.

Ab hier fühlt sich die Sim das erste Mal nach CS an.

---

### Block I — Taktik

**Voraussetzung nach H5 (2026-09-17):** Der H5-Messpass ist abgeschlossen; die
lokale Utility-Reparatur aus
[FOLLOW-UP.md](data/calibration/2026-09-16-utility/FOLLOW-UP.md) ist vor I umgesetzt
und mit frischen Seeds geprüft: geometrische Wurfziele, wissensbasierter Nutzen,
Friendly-Kosten und überlappende eigene Würfe. Teamweite Utility-Koordination kommt
mit empfangenem Intent in I (P3–P6), nicht als zweiter vorgezogener IGL-Controller.
Die vollständige G/H5-Neumessung gehört zur I-Abnahme und erneut hinter J;
Profi-Timing-Gleichheit ist keine zirkuläre Vorbedingung für deren noch fehlende
Mechaniken. Effekt-Fitting bleibt separate kontrollierte Extraktion; Feuerstatistik
und Neutralexport müssen vor einer späteren Molotov-AI vollständig sein.
Ergebnis: Auf Map1 168 statt 9.420 Flashes pro 500 Runden, mit 103 statt null
Enemy-Blend-Expositionen; Median-Wurfzeit 22,7 statt 0,1 s. Die Consistency-Inversion
ist im neuen Endpunkt nicht mehr zu sehen, dessen Intervall umfasst aber null.
10.000 Entwicklungs-/Bestätigungsrunden, 479 Java-Tests und die Python-Suite sind
ausgewertet; [Bericht und Grenzen](data/calibration/2026-09-17-local-utility/REPORT.md).
Die Vor-I-Checkliste ist abgeschlossen; `IGL-prework.md` ordnet die offenen
Utility-Aufgaben direkt P3 (§4.4), P4 (§8), P6 (§7.4), P10 (§13.4) und nach I
(§13.5) zu.

**Stand (2026-09-23): Pre-J-Nacharbeit abgeschlossen; J kann beginnen.**
Der Audit fand Integrationslücken hinter den gemergten Mechanismen. Engine trägt
jetzt vollständige Pläne und führt Auswahl, Rollen/Utility und Phasen für Batch,
Viewer und Replay gemeinsam aus. Roster-IGLs bleiben erhalten; gelernte Reads
verändern tatsächliche Folgeentscheidungen. Readiness folgt realen Würfen/Effekten,
mit sicheren Deadlines und eingeschränkter, datierter gegnerischer Utility-Evidenz.
Replay-Schema 2 prüft Inhaltsidentität. Auch die Plant-Vorbereitung respektiert
jetzt das empfangene Staging-/Site-Ziel; zuvor umging sie Calls zur weiter entfernten
Site. Dieser im Sequenzversuch gefundene Fehler wurde vor frischen Endmessungen
korrigiert, die alten Ergebnisse bleiben als Diagnose erhalten.

Die vollständige G/H5-Wiederholung, 47.500 finale aktive IGL-Runden und 4.800
Sequenzrunden sind ausgewertet. Stile ändern Tempo, Leadership verbessert die
belegte CT-Auswahl und auf beiden Kontrollkarten die Winrate, die IGL-Rolle kostet
eigene Leistung, reale Flash-Effekte lösen koordinierte Rotationen aus und
Adaptivität folgt einem tatsächlich beobachteten A→B-Wechsel. 787 Java-Tests,
Python-Suite, Javadocs und beide Desktop-Smoke-Checks bestehen.

[Abnahme mit Grenzen](data/calibration/2026-09-22-pre-j/ACCEPTANCE.md),
[Messprotokoll](data/calibration/2026-09-22-pre-j/PROTOCOL.md),
[Plan und kritische Neubewertungen](docs/pre-j-completion-plan.md).
**Keine Gewichte/Kampfkoeffizienten geändert:** der beste Kandidat scheitert an
Validierung und Bestätigung. G3s Profi-Verteilungsabnahme bleibt offen; negative
Attribut-Endpunkte, schlechte Map1-Pläne und offene Utility-Wirkungsdiagnostik werden
nicht als erledigtes Balancing verkauft. `IGL-prework.md` §13.5 hält die späteren
Capability-Gates fest; J liefert Match-RNG/Uhr, Wirtschaft, Rüstung und Match-Replay.

| # | Aufgabe | Wer |
|---|---|---|
| I1 | Gameplan-Format: Ziele + Prioritäten statt Laufwege, **mit Archetyp-Tags** (siehe unten) | **S** |
| I2 | Conditional Calls („wenn B schwach → B Execute") | S |
| I3 | IGL als besetzbare Rolle: jeder Spieler kann es sein, genau einer muss es sein | S |
| I4 | **IGL-Kosten**: die Rolle kostet den Träger eigene Leistung | **S** |
| I5 | `IglProfile`: Präferenzvektor über Archetyp-Tags + Risikobereitschaft + Adaptivität | **S** |
| I6 | IGL-AI als Default-Controller am `ROUND_START`: wählt aus dem Pool, gewichtet nach Profil × Situation, begründet die Wahl im Log | **S** |
| I7 | `Discipline` steuert, wie stark Spieler vom Call abweichen | S |
| I8 | Spieler-Override: Taktik-Auswahl im Viewer, IGL-Vorschlag vorausgewählt | S+D |
| I9 | Gegner-Read: der IGL baut über das Match eine Belief über Gegnertendenzen auf und verschiebt seine Calls | **S** |

**DoD:** Zwei IGLs mit unterschiedlichem Profil und identischen Attributen produzieren im Batch-Lauf **messbar unterschiedliche Tempo- und Stat-Profile** (Rundendauer, Opening-Duell-Rate, Plant-Zeitpunkt). Ein schwacher IGL wählt messbar schlechter als ein starker mit demselben Profil.

---

#### I-A: Stil und Qualität sind zwei verschiedene Dinge

Der wichtigste Fehler, den du hier machen könntest, ist beides zu vermischen.

- **Qualität** = wie gut sind die Calls. Das sind Attribute: `Leadership`, `GameSense`.
- **Stil** = welche Calls mag er überhaupt. Das ist ein Präferenzprofil, **kein Attribut**.

Gleiche Regel wie bei den Attributen in 1.8: `Aggressiveness` ist kein Attribut, sondern ein Profil. Für den IGL gilt dasselbe.

Nur wenn du das trennst, kannst du einen *guten* aggressiven IGL und einen *schlechten* aggressiven IGL haben. Vermischst du es, wird „aggressiv" implizit zu „schlecht" oder „gut" und das ganze Konzept kollabiert.

```java
record IglProfile(
    Map<TacticArchetype, Double> preference,  // was ruft er gern
    double riskTolerance,                     // Force-Buys, Aggro-Reads
    double adaptability                       // wie schnell weicht er vom Lieblingsstil ab
) {}
```

`adaptability` ist der interessante Regler: ein IGL mit niedriger Adaptivität spielt sein Ding durch, auch wenn es nicht funktioniert. Einer mit hoher Adaptivität wechselt — aber nur so gut, wie sein `GameSense` ihm erlaubt zu erkennen, *dass* es nicht funktioniert.

#### I-B: Taktiken brauchen Tags, sonst generalisiert Stil nicht

Das ist die Design-Entscheidung, die in I1 landet und danach teuer wird.

Wenn Taktiken nur benannte Pläne sind, ist „Stil" eine Präferenz über eine flache Liste. Sobald der Spieler eine *eigene* Taktik baut, weiß der IGL nicht, ob sie zu ihm passt.

Lösung: jede Taktik trägt Archetyp-Tags, auch die selbstgebauten:

```
DEFAULT · EXECUTE · SPLIT · RUSH · CONTACT_PLAY
LURK_HEAVY · UTILITY_HEAVY · SLOW_TEMPO · FAST_TEMPO
MID_CONTROL · RETAKE_ORIENTED · ECO_ADAPTED
```

Der IGL-Präferenzvektor läuft über Tags, nicht über Taktik-IDs. Damit funktioniert er automatisch für alles, was der Spieler jemals baut. Und der Taktik-Editor kann dem Spieler direkt anzeigen: *„Diese Taktik passt schlecht zu deinem IGL."*

#### I-C: Stil muss messbar sein, sonst ist er Flavor-Text

Gleiche Härte wie bei Attributen (Block G): Wenn „bevorzugt Defaults" nichts an messbaren Ergebnissen ändert, ist es ein Label.

Ein default-lastiges Team sollte im Batch-Lauf sichtbar anders aussehen als ein hit-lastiges: längere durchschnittliche Rundendauer, mehr Mid-Round-Informationsgewinnung, spätere Plants, niedrigere Varianz. Ein hit-lastiges Team: kürzere Runden, mehr Opening-Duelle pro Runde, höhere Varianz im Rundenergebnis.

Das ist gleichzeitig ein starker Validierungs-Hook: **echte Teams haben messbar unterschiedliche Tempo-Profile**, und das siehst du in Demos. Du kannst also prüfen, ob deine Stil-Achsen dieselbe Art von Unterschied erzeugen wie reale Stilunterschiede.

Starte mit drei Achsen, nicht acht: **Tempo** (slow/default ↔ fast/hit), **Risiko**, **Struktur** (durchgeplante Executes ↔ freies Spiel). Eine Achse kommt erst dazu, wenn eine Mechanik sie liest *und* eine Statistik sie zeigt.

#### I-D: Die IGL-Rolle muss etwas kosten (I4)

Sonst ist „wer ist dein IGL" eine Checkbox statt einer Entscheidung. Du würdest immer einfach deinen besten Spieler nehmen.

In echtem CS ist die IGL-Bürde real: geteilte Aufmerksamkeit kostet eigene Fragging-Leistung. Modelliere das — der IGL bekommt einen Malus auf sein eigenes Duellverhalten (z.B. auf den `GameSense`-Anteil in `t_react`, weil sein Kopf beim Team ist), während `Leadership` bestimmt, wie gut er den Job dafür macht.

Damit entsteht ein echter Trade-off und eine gute Manager-Entscheidung: Opferst du 15 % Leistung deines Stars, oder nimmst du einen schwächeren Fragger mit hohem `Leadership`?

#### I-E: Roster-Fit ist die eigentliche Manager-Mechanik

Das ist der Grund, warum sich der ganze Aufwand lohnt — vermutlich der stärkste Gameplay-Hebel im ganzen Projekt.

Ein IGL mit `LURK_HEAVY`-Präferenz braucht einen Spieler, der lurken kann (Geduld, Game Sense, Einzelduelle). Ein IGL mit `EXECUTE`/`FAST_TEMPO`-Präferenz braucht Entry-Fragger und Utility-Disziplin. Wenn dein Roster nicht zum Stil deines IGL passt, unterperformt das Team — **auch wenn alle Einzelattribute gut sind**.

Damit werden Transfers echte Entscheidungen statt „hol den mit den höchsten Zahlen". Genau das fehlt schwachen Manager-Spielen.

Wichtig: das muss aus der Simulation *herausfallen*, nicht als expliziter „Chemie-Bonus" draufgerechnet werden. Wenn dein Lurk-Call an einen Spieler geht, der schlecht allein spielt, verliert er das Duell — fertig. Kein Modifikator nötig. Das ist der Unterschied zwischen einer echten Simulation und einer Tabellenkalkulation mit Grafik.

#### I-F: Spielerstil ≠ IGL-Stil

Zwei getrennte Ebenen, nicht verwechseln:

- **Spielerstil** = `Disposition` + Rollen-Zuweisung in der Utility AI (F5/F6) plus `Discipline`. Steht schon im Plan.
- **IGL-Stil** = Präferenz über Taktik-Archetypen. Neue, team-weite Ebene obendrauf.

#### I-G: Der Gegner-Read (I9) ist der Belief State auf Teamebene

Der IGL sammelt über das Match Beobachtungen über den Gegner (aggressives Mid? A-Stack? Force-Buy-Tendenz?) und verschiebt seine Calls. Das ist strukturell dasselbe wie der Belief State aus Block E, nur auf Team- statt Spielerebene — du kannst dieselbe Architektur wiederverwenden.

Qualität dieses Reads hängt an `GameSense` + `Leadership`, Geschwindigkeit an `adaptability`. Erst damit wird ein IGL über 24 Runden sichtbar, nicht nur pro Runde.

#### Design-Warnung zu I8

Fünf Taktiken × 24+ Runden manuell wählen ist viel Klickarbeit. Der IGL-Vorschlag muss vorausgewählt sein, damit „einfach weiter" der Normalfall ist und die eigene Wahl die Ausnahme. Und: ein Mensch, der pro Runde mit vollem Informationsstand wählt, hat einen Vorteil, den AI-Teams nicht haben — entweder du beschränkst seine Informationen auf das, was sein Team wissen könnte, oder du balancierst die Asymmetrie bewusst ein. Entscheidung kann bis Block I warten, aber nicht länger.

---

### Block J — Vollständiges Match

**Aktueller Abschlussplan A–J (einschließlich J):**
[`THROUGH-J-COMPLETION.md`](docs/j/THROUGH-J-COMPLETION.md) konsolidiert die noch
offenen Technik-, F7/G3/H5-/Armor-/Effekt-Kalibrierungs-, Map-/Taktik- und menschlichen
Abnahme-Gates. Aktiver Pool ist auf Nutzerwunsch jetzt **Map1–Map7**
(`data/match-pools/active-v1.json`). Gate 1 (Map-Prüfung und Freeze) ist seit
2026-09-25 geschlossen. Die ursprüngliche Gate-2-Taktikbibliothek ist seit
2026-09-27 mit map-spezifisch instanziierten Templates für alle sieben Maps abgeschlossen.
**Gate 2 ist am 2026-09-27 auf Nutzerwunsch für räumliche AI wieder geöffnet worden**;
die bisherigen Implementierungsnachweise bleiben erhalten, ersetzen aber nicht die
Abnahme des neuen Verhaltens. Gates 3–6 bleiben offen.
Diagnose-/CI-Läufe wählen weiter explizit den historischen Diagnosepool.

**Verbindlicher räumlicher Nachtrag vor A–J-Abschluss (2026-09-27), Flag
`revaluatingPathfindingFacing`:** Die detaillierte Arbeitsliste steht in
[`THROUGH-J-COMPLETION.md`, Gate 2.1](docs/j/THROUGH-J-COMPLETION.md#21-required-spatial-follow-up--revaluatingpathfindingfacing).
Die [Bewertung](docs/j/revaluatingPathfindingFacing.md) dient als Hintergrunddokument
für Begründungen, Codebefunde, Beispiele und ausdrücklich ungemessene Kostenschätzungen.
Dieser Nachtrag übernimmt den räumlichen Ausbau in den aktuellen J-Abschlussumfang;
er behauptet weder erfolgte Implementierung noch bestandene Abnahme.

**Stand 2026-09-29:** Die Implementierungsreife von §2.1 A–F ist auf Branch `spatial-ai-2-1`
geschlossen; das ist keine Verhaltensabnahme. Die Nachweise sind in THROUGH-J-COMPLETION.md
§2.1 verlinkt. Das Peak-Footprint-Budget ist erfüllt (Median 364,2 MiB, +91,3 MiB gegen die
gepoolte Baseline, Budget +128 MiB; der frühere Stand `89799d9` hatte mit +132,0 MiB
überschritten). Der wörtliche Max-RSS-Wert liegt weiter über dem Budget und wird nur
berichtet. Offen bleiben drei Verhaltensrestpunkte, per ausdrücklicher Scope-Entscheidung
nach Gate 4 verlegt und nicht behoben: die 11 Post-Plant-Restfälle (Off-Site-Halten),
Trace 2 (Blickrichtung, Überlebensrelevanz unbekannt) und die unkalibrierten
Platzhalterkonstanten. Gates 4–6 sind damit nicht abgenommen.

- **Gate 2 — Atlas und Basis (umgesetzt, Stand 2026-09-29; Nachweis THROUGH-J §2.1 A–B):**
  Baseline-Traces und gemessene Vollmatch-Kosten einfrieren,
  Informations-/Ausführungsverträge und nachvollziehbare Diagnostik festlegen. Einen
  statischen Atlas für **jede begehbare Zelle** ableiten: Zusammenhang/Erreichbarkeit,
  gerichtete Exposition und Deckungsmöglichkeiten, Sichtansätze, Fluchtverbindungen,
  Ziel-/Rotationsdistanzen. Bestehende Map-Analyse erweitern; teure Erzeugung offline,
  unveränderliche Daten zwischen Matches wiederverwenden. Laufzeit-Artefakte erhalten
  Inhalts-Hash, Schema-/Analyzer-Version, Bewegungs-/LOS-Annahmen und Replay-Provenienz
  mit definierter Behandlung fehlender/veralteter Daten.
- **Gate 2 — Verhalten integrieren (umgesetzt, Stand 2026-09-29; Nachweis THROUGH-J §2.1 C–D;
  Verhaltensrestpunkte offen und nach Gate 4 verlegt):** Zuerst taktische Zielzellen für Hold/Retake und
  Reposition bewerten, danach die übrigen passenden Zonenaktionen sowie Post-Plant-
  Verteidigung/Map-Control anbinden. Kleine Kandidatenmengen, Wegkosten/Erreichbarkeit,
  Objective-Deadlines, Teamabdeckung und Commitment gemeinsam berücksichtigen. Die
  bisher akzeptierte schlechte CT-Retake-Position ist jetzt zu beheben und erneut zu
  prüfen; ein neues Template-Feld allein genügt nicht. Anschließend deterministische
  Routen mit nichtnegativen Zeit-/Risiko-/bekannten Hazard-Kosten und sinnvollen
  Alternativkorridoren integrieren. Kein zufälliges A*-Wackeln als Routenvielfalt.
- **Gate 2 — Facing und lokale Abnahme (umgesetzt, Stand 2026-09-29; Nachweis THROUGH-J §2.1 E–F;
  Trace 2 nicht als verbessert belegt, nach Gate 4 verlegt):** Gemeinsame statische Ansatzdaten, tatsächliche
  Routen-/Eckenabsicht, stabile Aufmerksamkeitsanker und mehrere plausible Gegnerwege
  nutzen. Sichtbares Zieltracking, Turn-Limit, Beliefs und Tick-Reihenfolge erhalten;
  unbekannte Gegner/Utility dürfen Präferenzen nicht verraten. Kontrollierte Geometrie-,
  Retake-/Post-Plant-, Routen-, Informationsinvarianz- und Determinismusfälle sowie
  aktive Map-Playbacks und Kosten pro Umsetzungsschritt belegen die Integration.
- **Gate 3 — Effektnachweise:** Betroffene Smoke-/Flash-/Facing-/LOS-Evidenz auf dem
  integrierten Stand prüfen; geometrischer Positionswert ist kein Schadensbonus.
  Geänderte Exposition nicht durch neue Reaktions-/Combat-Konstanten wegkalibrieren.
  Unabhängige Armor-/Effektarbeit darf während Gate 2 weiterlaufen.
  **Stand 2026-09-29:** Die integrierten Simulator-Effektprüfungen sind belegt
  ([THROUGH-J §3](docs/j/THROUGH-J-COMPLETION.md#3-close-remaining-ruleeffect-evidence-gates-d6hj));
  Gate 3 ist unter den nachstehenden explizit begrenzten Manager-Spiel-Entscheidungen
  abgenommen. Die 40-Demo-Armor-Auswertung ist beobachtend, keine
  kontrollierte exakte CS2-Validierung. Die spätere Entscheidung des Projektinhabers
  vom 2026-09-29 akzeptiert diese Auswertung zusammen mit den dokumentierten aktuellen
  Online-Ergebnissen als ausreichenden Armor-Nachweis für das Manager-Spiel; der
  ursprünglich verlangte kontrollierte CS2-Versuch ist damit kein Gate-3-Kriterium
  mehr. Exakte Einzelschuss-Gleichheit und niedriges Armor-Depletion-Verhalten sind
  weiterhin nicht nachgewiesen. Die getesteten Flash-/Smoke-Simulatorannahmen
  (90°-Sichtkegel und LOS, linearer Distanzabfall, Max-Endpunkt bei Flash-Overlap;
  abstrakter Smoke-Flug, 15 Ticks Bloom, 180 Ticks voller Block innerhalb
  4,5 Zellen, Vereinigung überlappender Clouds) sind für Gate 3 akzeptiert.
  Externe CS2-Effektfits bleiben unbestätigte mögliche spätere Genauigkeitsarbeit;
  die Originalanforderung aus IGL-prework §13.5 ist für Gate 3 ersetzt.
  Der Projektinhaber hat D6 für Gate 3 als Capability-Audit mit gemeinsamem
  Demo-/Simulator-Reducer und ehrlichen `N/A`-Vergleichen akzeptiert; ein
  kohorten-/map-passender D6-J-Fit ist kein Gate-3-Kriterium mehr. Realistische
  Verteilungen und Buy-Policy gehören weiterhin zu Gate 4. Post-Buy-Ausrüstung
  ist exportiert; der geprüfte BO3 hat null All-Ten-Armor+Rifle/Sniper-Runden.
  Die Folgeprüfung bestätigt 5.523 zugeordnete Smoke-Detonation/Ablauf-Intervalle,
  aber keine effektive Sichtblockierungsdauer; alle 40 Rohdemos enthalten mit dem
  angehefteten Parser null `player_blind`-Ereignisse. Die D6-Gear-Überlappung ist
  zahlenmäßig begrenzt und die Map-Geometrie weiterhin verschieden.
  Keine Effekt- oder Combat-Konstante
  wurde an die neue räumliche Policy angepasst.
- **Gate 4 — Verhalten kalibrieren:** Erst nach der räumlichen Integration Content,
  Atlas und Policy für die Kampagne einfrieren. Vorab definierte Baseline-/Schritt-
  Vergleiche und unabhängige Bestätigung über Maps, Rollen, Seiten und Equipment;
  Wege/Umwege, exponierte Stopps, Bombenabdeckung, Deadline-Verletzungen, Stillstand,
  Blick-/Positionswechsel, Kontakte, Trades und Plant-/Defuse-Ergebnisse auswerten.
  Attribut-/Dispositionseffekte erneut prüfen, Null-/Negativbefunde behalten und
  verständliche Traces neben Verteilungen abnehmen. Winrate allein genügt nicht.
- **Gate 5 — Technik und Kosten:** Finale Artefakt-/Replay-Identität, kalte/warme Caches,
  Diagnostik an/aus, unabhängige Parallelmatches und echte Drei-OS-Nachweise prüfen.
  BO1/BO3 und eine deklarierte Manager-artige Batchlast auf dem Ziel-MacBook messen:
  Offline-Erzeugung/Laden getrennt von CPU-Zeit pro Match, Durchsatz bei begrenzter
  Parallelität, Speicher/Allokation und Viewer-Reaktionsfähigkeit, einschließlich
  langer/OT- und Dauerlastfälle. Gegen das vorab festgelegte Budget prüfen;
  Zellzahlen oder alte Rundenbenchmarks sind keine Vollmatch-Performance-Abnahme.
- **Gate 6 — menschliche Abnahme:** Deckung→Entry/Defuse, Post-Plant, Unterstützung/
  Crossfires, Routen unter Gefahr/Zeitdruck und Blickführung beim Halten, Vorstoßen
  und Rückzug ansehen; Jitter, Passivität und Stapeln offen dokumentieren. Den Ersatz
  der zuvor akzeptierten Retake-Schwäche ausdrücklich bewerten.

**Grenzen des Nachtrags:** Team-IGL, Belief-System, Rollen/Disposition, vorhandenes
additives Entscheidungsrauschen und Combat-Timing bleiben die Grundlage. Keine neue
Attributliste, kein universeller bester Blickwinkel pro Zelle und keine Tabelle aller
Spielsituationen. Statische Sichtdaten ersetzen niemals dynamische LOS; eine volle
Sichtmatrix wäre eine ausdrücklich zu dokumentierende Änderung des bisherigen
Facing-Prework-Scopes, keine implizite Pflicht. Das gesampelte Dense-Contact-Feld ist
Forschungsgeometrie, keine gelernte Gegnerwahrscheinlichkeit. Fire-AI bleibt an ihre
bestehenden Capability-Gates gebunden. Die Map-Geometrie bleibt eingefroren;
Policy-Änderungen verlangen neue betroffene Verhaltens-/Hash-/Performance-Nachweise,
aber heben die bisherige menschliche Map-Freigabe nicht pauschal auf.

**Implementierung begonnen (2026-09-24):**
[`J-prework.md`](docs/archive/J-prework.md) beschreibt Architektur, Regel-Snapshot, Umsetzungsschritte,
Abnahmekriterien und die kritische Prüfung des Ansatzes. J-00s Regel-Snapshot und die
ersten J-01-Verträge (stabile Teams, Seitenzuordnung, validiertes Setup und
inhaltsgeprüftes Setup-Manifest) sind vorhanden. J-02 führt jetzt mehrere diagnostische Runden in derselben Engine mit einem RNG
und globaler Uhr aus: frischer Rundenzustand, kontextgebundene Team-Eingaben und
beobachtetes Lernen. Globale Evidenzzeit und relative Taktikzeit sind getrennt.
J-03 ergänzt typisierte Wirtschaftsregeln, ein unveränderliches Ledger, atomare
Kaufprüfung und validierte Rundenabrechnung mit Carry-/Reset-Regeln. J-04 verbindet
diese mit Kaufbarrieren, tatsächlich genutzten Spielerwaffen, endlicher Rüstung, Kits
und verbrauchtem Granateninventar über mehrere Runden mit festen Seiten. Rules v2
korrigiert den T-Bonus nach Plant/Defuse auf 600 pro Spieler. Die Rüstungsformel bleibt
eine dokumentierte Simulatornäherung; der Gate-3-Armor-Nachweis wurde mit expliziten
Evidenzgrenzen akzeptiert, exakte CS2-Kalibrierung bleibt mögliche spätere Arbeit; siehe
[`J-04-review.md`](docs/j/J-04-review.md). J-05 ergänzt einen deterministischen,
versionierten Buy-Planer (Full/Force/Eco/Save, AWPer-Sniper-Priorität mit
Einzelspieler-Teamgeschenk, Seiten-/Kapazitätslegalität) mit gecachten Empfehlungen pro
Kaufbarriere und einem eigenen Annahme-oder-Übersteuerung-Protokoll, beide über den
bestehenden Engine-Ledger-Barrier committet und mit Herkunft journalisiert; siehe
[`J-05-review.md`](docs/j/J-05-review.md). J-06 ergänzt eine score-getriebene
Regulation-Lifecycle für eine einzelne Map: früher Abbruch bei erreichtem Rundenziel,
Halbzeit-Seitenwechsel, wiederholte Overtime-Blöcke mit korrektem
Wechsel-vs-Beibehalten je Grenze (gemäß den eingefrorenen
`overtimeFirstSide`/`nextOvertimeFirstSide`-Regeln) und ein expliziter Sicherheitsabbruch
statt einer erfundenen Gewinner-Zuweisung. Die beobachtete Site-Tendenz des Gegners ist
jetzt pro Team statt pro Seite verankert, was einen echten Cross-Team-Kontaminationsfehler
bei Seitenwechsel behebt; siehe [`J-06-review.md`](docs/j/J-06-review.md).

**J-07 (Serie/Veto) implementiert, mit Platzhalter-Kartenpool:** Ein neues `Engine.series`
führt die eingefrorenen BO1/BO3/BO5-Veto-Skripte (siehe
`data/match-rules/simulator-mr12-v2.json`) — `VetoRules`, ein deterministischer
`VetoPlanner`-Basis-Controller mit erklärten Team-Präferenzen und stabilen
Gleichstand-Regeln, ein Annahme-oder-Übersteuerung-Protokoll analog zu J-05s Buy-Barrier
— und spielt danach jede gewählte Map über J-06s unveränderte Regulation-Lifecycle,
alles auf derselben besitzenden Engine/RNG. Die Skripte verlangen einen
Sieben-Karten-Pool; aktuell existieren vier echte Karten (`control_01`, `arena_01`,
`combat_lab`, `Map1`), keine sieben unterscheidbaren Spielmaps. J-07 läuft deshalb
gegen einen Platzhalter-Sieben-Karten-Pool (identische Geometrie, nur unterschiedliche
MapIds) — die Mechanik selbst ist real und getestet (BO1/BO3 inkl. früher
Serien-Beendigung, Seitenwahl-Zuständigkeit, frischer Wirtschaft/Tendenz pro Map,
Override-Journalisierung, Pool-Validierung), bis ein von Menschen freigegebener
Sieben-Karten-Pool existiert — das eigentliche Kartendesign bleibt „S" (Teil 4), nicht
automatisierbar. Siehe [`J-07-review.md`](docs/j/J-07-review.md). Serien-Abnahme mit
echten Spielmaps bleibt ausständig.

**J-08 (vollständiges Replay und statistiken) implementiert:** `FullMatchReplay`
(`engine.replay`) kodiert/dekodiert/repliziert eine Serien-Engine vollständig — Seed,
Inhalts-Fingerprints (Regeln, Waffen, Rollen, AI-Gewichte, Veto) und alle vier
akzeptierten Journale (Veto, Seitenwahl, Käufe, Taktik) — und treibt eine frische
`Engine.series` bis zu einem bytegleichen kanonischen Event-Hash, ob das Ergebnis
entschieden oder ein expliziter Sicherheitsabbruch war; manipulierte Journal-Einträge
werden von der echten Engine-Validierung zurückgewiesen, nicht von einer separaten
Replay-Prüfung. Eine neue `MatchStatistics` (`batch`) und `RatingRules` (`engine.core`)
reduzieren den bestehenden J-Event-/Journal-Vertrag zu K/D/A, ADR, Multikills, Trades,
Survival, Clutches und Wirtschaftssummen plus dem veröffentlichten Projekt-Rating —
getrennt von der Vor-J-`Statistics` (die J-Streams explizit zurückweist), nicht deren
Ersatz. Die neutrale Python-Adapter-Abgleichprüfung ist in diesem Schritt explizit
nicht erfolgt (als eigener Folgeschritt markiert). Siehe
[`J-08-review.md`](docs/j/J-08-review.md).

**J-09 (Druck/Composure) implementiert:** Ein unveränderlicher öffentlicher
Rundenkontext liefert Score, aktuelle Seiten, OT-Block und Map-Point. Nur das vorhandene
Entscheidungsrauschen erhält diesen Match-Druck; Composure bestimmt dessen Steigung,
Consistency weiterhin das Grundniveau, ohne zusätzlichen RNG-Zug. Rollen-/Utility-Druck
bleibt unverändert numerisch. Alte Roster erhalten Composure 50; neue Attribut-/Replay-
Schemas sind explizit versioniert. Alte Replays benötigen die zugehörige Engine-Version.
Mechanische Tests und ein vorab deklarierter Held-out-Pilot stehen in
[`J-09-review.md`](docs/j/J-09-review.md). Koeffizienten bleiben unkalibrierte
Simulatorannahmen; Karriereerfahrung und Turnierstufe bleiben neutral. Keine J1–J6-
Gesamtabnahme oder universelle Winrate-Verbesserung wird daraus abgeleitet.


**J-10 (Viewer/Batch und Map-Diagnostik) implementiert, 2026-09-25:** CLI und
Desktop nutzen denselben gepaceten Series-Consumer. Veto, Seitenwahl, Buy-/Taktik-
Overrides, Auto, Reset sowie vollständige und Prefix-Replays sind integriert;
886 Java-Tests und echte Desktop-Smokes bestehen. BO3/BO5-Evidenz und Review:
[`J-10-review.md`](docs/j/J-10-review.md). Die sieben Diagnose-Slots enthalten nur
zwei Geometrien. Loader/Erreichbarkeit, Reise-/Rotationszeiten, Alternativpfad-Probes,
Taktikabdeckung und Encounter-Zeiten sind geprüft bzw. ausgewiesen; auf beiden Maps
fehlt ein autorisierter T-B-Execute. Echtes Sieben-Map-Pool, menschliche Spiel-/Map-
Abnahme und J-11-Gesamtkampagne bleiben offen.

**J-11 (map-unabhängiger technischer Teil) lokal geprüft, 2026-09-25:** Der unabhängige
Python-Reducer gleicht rohe Events gegen alle Java-Runden-/Spieler-/Economy-Metriken
sowie Ledger und Scores ab; die J-08-Adapter-Lücke ist damit geschlossen. Ein vorab
festgelegter, eingefrorener 20-BO3-Smoke umfasst 1.289 Runden, davon 105 OT, ohne
Abbruch. Seriell, zwei parallele unabhängige Serien und Ein-Tick-Replay liefern gleiche
Event-, Statistik- und vollständige Replay-Hashes. Replay erhält jetzt die ursprüngliche
RECOMMENDED/OVERRIDE-Herkunft; Null-Runden-Abbrüche bleiben exportierbar.
888 Java-Tests, 49 Python-Tests (ein weiterer optional übersprungen) und drei echte
Desktop-Smokes bestehen. Review/Evidenz: [`J-11-review.md`](docs/j/J-11-review.md).
Die Drei-OS-CI-Vergleichsstufe ist eingerichtet, aber Windows/Linux-Ausführung wurde
noch nicht beobachtet. Benutzer-Maps bleiben unverändert; finale Pool-/Spielgefühl-
Abnahme sowie map-abhängige Kalibrierung/G/H5-/Pressure-Kampagnen bleiben offen.

Keine J1–J6-Abnahme wird vorweggenommen. Die Roadmap bleibt maßgeblich.

| # | Aufgabe | Wer |
|---|---|---|
| J1 | Economy: Startgeld, Rundenprämien, Kill-Rewards, Verlustserie | D |
| J2 | Buy-Entscheidungen: Full Buy / Force / Eco / Save, teamkoordiniert | S+D |
| J3 | Halbzeit, Seitenwechsel, Overtime | D |
| J4 | BO1 / BO3 / BO5, Map-Veto | D |
| J5 | Match-Statistiken vollständig (Rating, Clutches, Utility-Damage, Multi-Kills) | D |
| J6 | Eigene 2D-Maps: Kontrollmap + Spielmaps mit dem Map-Editor entwerfen | D (Editor), S (Map-Design) |

**J6 (Editor-Hälfte) vorgezogen und implementiert (2026-09-08):** Neues Modul `tools`
(`engine`, `batch`, `viewer`, `tools` — kein anderes Modul hängt davon ab). `MapEditorApp`
(JavaFX, `./gradlew :tools:run`) malt B1s `cells`/`zones`-Grids per Maus (Freihand oder
Rechteck-Fill), mit einem optionalen Referenzbild-Layer darunter. `MapDocument`/
`MapDocumentIo` sind ein eigenes Modell statt eines `GridMap`-Wrappers; jedes Speichern
validiert sich selbst gegen den echten `GridMapLoader`. Design und Abwägungen:
`DECISIONS.md`.

**Entschieden (2026-09-08): eigene Maps statt Nachbau offizieller CS-Maps.** J6 zielte
ursprünglich auf ein aus Mirage abgeleitetes Grid. Nach Auswertung echter Mirage-Demos
ist das vom Tisch: die Hauptmaps sind eigene, zweckgebaute 2D-Entwürfe, keine
Nachbauten echter CS-Maps — endgültig, nicht mehr nur Empfehlung. Voller Beschluss und
Begründung: `DECISIONS.md`. Der Editor bleibt unverändert nutzbar, nur wofür er
eingesetzt wird, ändert sich. Das konkrete Map-Design (Kontrollmap + mehrere
unterschiedlich aufgebaute Spielmaps) bleibt „S" — eine Spielgefühl-Entscheidung, kein
delegierbarer Task (Teil 4).

**Größenentscheidung (2026-09-08, vorgezogen im Rahmen von Block E):** Die erste echte
Spielmap zielt auf reale CS-Größenordnung (~4000×4000 Einheiten, ~125×125 Zellen bei
unveränderter Zellgröße), damit Rotationen bei der bestehenden Bewegungsgeschwindigkeit
(200 Einheiten/s) tatsächlich ~15–20s dauern statt wie auf `arena_01` wenige Sekunden.
`arena_01` selbst bleibt unverändert die kleine Engine-/Test-Fixture aus B2 — zu viele
Tests hängen an ihrer exakten Geometrie. Begründung und Perf-Einordnung: `DECISIONS.md`.

**Kontrollmap gebaut (2026-09-08):** `data/maps/control_01.json` — 31×31 Zellen, exakt
180°-punktsymmetrisch (`T_SPAWN`↔`CT_SPAWN`, `A_SITE`↔`B_SITE`,
`UPPER_LINK`↔`LOWER_LINK`, `LEFT_LINK`↔`RIGHT_LINK`, `MID` selbstsymmetrisch), damit ein
gemessener T/CT-Winrate-Unterschied nur aus Code stammen kann, nie aus Geometrie.
Symmetrie ist durch Konstruktion garantiert (aus einer symmetrischen 3×3-Raumaufteilung
generiert) und gegen den echten geladenen `GridMap` erneut geprüft
(`engine`s `ControlMapTest`); `batch`s `ControlMapTest` prüft zusätzlich, dass
`Scenario`-Validierung und ein echter Mehrrunden-Batch-Lauf sauber durchlaufen. Bewusst
kein Winrate-Assert bei wenigen Runden — dafür fehlt die statistische Power (D6). Design
und Bauweise: `DECISIONS.md`. Die Kontrollmap ist reine Symmetrie-Korrektheit, keine
Spielgefühl-Entscheidung, deshalb hier als „D" gebaut; die echten Spielmaps bleiben „S"
wie oben festgehalten.

**Editor-Nacharbeit beim echten Mapbau (2026-09-09):** Drei Reibungspunkte behoben, die
beim Bau einer echten Map auffielen. `Resize Canvas…` (Edit-Menü) macht Breite/Höhe
nachträglich änderbar — vorher nur bei „New…" fest wählbar. Jede neue Map startet mit
`T_SPAWN`/`CT_SPAWN`/`A_SITE`/`B_SITE` bereits in der Zonen-Palette (`arena_01.json`s
eigene Symbolkonvention), damit `Scenario`s exakte Namensanforderung nie durch einen
Tippfehler verfehlt wird; `Validate…` prüft jetzt zusätzlich, ob genug begehbare Zellen
in jeder davon liegen (dieselbe Regel wie `Scenario`, jetzt einmal in
`GridMap.walkableCellsInZone` statt doppelt gepflegt). Der Wechsel zu „Paint zones"
zeigt Wände jetzt als Referenz unter der Zonenfarbe, statt eine leere Fläche. Zusätzlich
alloziert `SoundPropagation`s Flutung jetzt nur noch eine Box um die Quelle statt des
gesamten Grids — relevant, weil eine kleine Hörweite auf einer ~125×125-Map sonst unnötig
das gesamte Kartenraster reserviert hätte. Details: `DECISIONS.md`.

**DoD:** Du kannst ein vollständiges BO3 auf einer eigenen Map simulieren, live zuschauen oder instant rechnen — mit identischem Ergebnis bei gleichem Seed.

**Das ist der Entscheidungspunkt.** Hier hast du ein eigenständiges Ding: *CS Tactical Simulator*. Wenn das keinen Spaß macht, wird ein Manager drumherum es nicht retten. Wenn es Spaß macht, geht es weiter.

J6 ist übrigens der eine Block, den du jederzeit vorziehen darfst, wenn du Motivation brauchst — sobald das Map-Format aus B1 stabil ist.

---

### Block K+ — Manager (erst nach der Entscheidung bei J)

**Aktiv seit 2026-10-10:** Die konkrete Manager-Planung und Arbeitsreihenfolge stehen in [roadmap2manager.md](roadmap2manager.md). Die folgende Übersicht bleibt als Architekturrahmen erhalten.

Grob, bewusst noch nicht ausgeplant:

- **K** Spielerentwicklung: **drei Pfade** — Attribute (Alter, Potential, Entwicklungsrate, Peak, Decline), Disposition (Rollen-Coaching, altersabhängige Formbarkeit, kann scheitern) und Map-Wissen (Trainingszeit pro Map). Gesteuert vom `Personality`-Layer aus 1.8. Dazu Form und Moral. Siehe F-C.
- **L** Weltsimulation: AI-Teams, Transfers, Prospect-Generierung, Saisons, Turniere
- **M** Performance-Arbeit: Level-of-Detail für Hintergrundmatches — **plus Nachweis**, dass die LOD-Variante statistisch dieselben Verteilungen liefert wie die volle Sim
- **N** Persistenz: jetzt erst SQLite. Bis dahin reicht JSON, und es koppelt dich nicht.
- **O** Manager-UI: hier fällt die UI-Entscheidung endgültig
- **P** Content und Polish
- **Q** *Optional, sehr spät:* Import echter Spieler — siehe Teil 7

**Performance-Vorwarnung für Block M** (Größenordnung, mit Annahmen): Tick 100 ms, Runde ~60 s effektiv = 600 Ticks × 10 Spieler = 6.000 Spieler-Updates. Bei ~2 µs pro Update inklusive LOS-Raycast sind das ~12 ms pro Runde, ~300 ms pro Match. 10.000 Matches ≈ 50 Minuten single-threaded, ~7 Minuten auf 8 Kernen — für Balancing völlig okay.

**Einordnung nach `revaluatingPathfindingFacing` (2026-09-27):** Diese Zahlen sind
historische Annahmen, keine Messung der aktuellen J-Engine oder der neuen räumlichen
AI. Gate 5 muss Vollmatch-Kosten nachweisen. Offline gelernte Ansatz-/Rollen-/Positions-
Priors bleiben optional nach der interpretierbaren räumlichen Basis; sie brauchen
Support/Unsicherheit, Trainings-/Policy-Provenienz, Bestätigung auf zurückgehaltenen
Seeds/Taktiken/Maps und Invalidierung nach relevanten Regeländerungen. Map-Vertrautheit
bleibt am Wissens-Seam aus 1.10/K. Tatsächliche Weltsimulationsplanung und validiertes
Hintergrund-LOD bleiben L/M; weder ML noch eine zweite Match-Ergebnisformel ist eine
neue J-Abschlussvoraussetzung.

Aber: eine Manager-Woche mit 50 Hintergrundmatches wären ~15 Sekunden Wartezeit pro Klick auf „Weiter". Das ist der Punkt, an dem dein „eine Engine für alles"-Prinzip unter Druck gerät. Die saubere Antwort ist LOD **mit statistischer Validierung**, nicht eine zweite, unabhängige Formel. Plane es ein, statt in Block L überrascht zu werden.

---

## Teil 4 — Was du selbst machst und was du delegierst

### Selbst — ohne Ausnahme

Alles, wo „richtig" durch Spielgefühl definiert ist, und alles, was du später debuggen musst:

- Duellmodell (C3) und Trades (C4)
- Belief State und Wahrnehmung (Block E komplett)
- Utility-Gewichte, Kurven, Rauschen, Commitment, Kalibrierung (F3, F4, F7)
- `Disposition` und die Rolle↔Disposition-Reibung (F5, F6)
- Attribut-Kalibrierung (Block G komplett)
- IGL-Rolle, -Kosten, -Stilprofil und Gegner-Read (I3–I6, I9)
- Der Tick-Loop, die Kern-Datenstrukturen und das `DecisionPoint`-Konzept (A3, A7) — da lebst du jahrelang drin
- Jede Entscheidung, die schwer zu revidieren ist

Der Grund ist nicht Prinzipienreiterei: **Emergentes Verhalten kann nur debuggen, wer das Modell im Kopf hat.** Wenn deine fünf CTs sich alle gleichzeitig in die Ecke stellen, hilft dir kein Stacktrace. Du musst das Modell so gut kennen, dass du die Hypothese direkt hast.

### Delegieren — gerne und viel

Alles, wo „richtig" durch eine Spezifikation definiert ist:

- Gradle-Setup, CI, Multi-Module-Struktur, Packaging (A1)
- JSON-Formate, Loader, Serialisierung
- A*, Grid-Raycast — klassische Algorithmen mit klarer Definition (B3, B5)
- Der komplette JavaFX-Viewer (B6, E5) — und später der Map-Editor (J6)
- Batch-Runner, CSV, Statistik-Aggregation, Sweeps, Plot-Skripte (Block D fast komplett)
- Waffen-/Economy-Tabellen und -Regeln (C2, J1, J3, J4, J5)
- Test-Scaffolding
- Refactorings mit klarer Spezifikation
- Später: SQLite-Schema, DAO-Layer, Manager-UI-Screens

### Delegieren als Werkzeug, nicht als Autor

Drei Muster, die bei diesem Projekt besonders gut funktionieren:

1. **„Kritisiere mein Duellmodell und nenn mir drei Alternativen."** Du behältst die Entscheidung, bekommst aber Optionen, auf die du allein nicht kommst.
2. **„Implementier mir Variante A, B und C hinter demselben Interface."** Dann misst du mit Block D, welche gewinnt — statt zu glauben.
3. **Code-Review** vor jedem Merge in `engine`.

### Das Anti-Pattern

Lass dir nicht die AI-Architektur schreiben. Nicht weil es technisch nicht ginge — sondern weil du dann ein System hast, das du nicht verstehst, und dessen emergentes Verhalten du nicht mehr korrigieren kannst. Genau da liegt aber der ganze Wert deines Projekts.

### Praktischer Tipp: Grenzen im Repo verankern

Leg eine `CLAUDE.md` an mit:

- den Determinismus-Regeln aus 1.1 (sonst schreibt dir ein Agent irgendwann `Math.random()` in die Engine)
- der Abhängigkeitsregel „`engine` hängt von nichts ab"
- der Notiz: „Änderungen in `engine/combat`, `engine/perception` und `engine/ai` nur nach ausdrücklicher Ansage"

Dann kannst du `viewer`, `tools` und `batch` weitgehend freilaufend delegieren und behältst den Kern.

---

## Teil 5 — Arbeitsweise ohne Deadline

Du hast keinen Zeitdruck. Das ist gut, macht aber ein anderes Problem wahrscheinlicher: nach drei Wochen Pause nicht mehr zu wissen, wo du warst.

Drei Dinge dagegen:

1. **Items klein schneiden.** Wenn ein Backlog-Item mehr als 2–3 Sitzungen braucht, zerlege es. „B5: LOS-Raycast" ist eine Sitzung. „Block B" ist keine Aufgabe.
2. **`DECISIONS.md` pflegen.** Über Jahre vergisst du sonst, warum du dich für das Grid statt Polygone entschieden hast, und drehst es aus Versehen zurück.
3. **`BALANCE.md` pflegen.** Jede Kalibrierungsänderung mit Zahlen davor/danach. Das ist bei einem Sim-Projekt bares Geld und nebenbei die beste Portfolio-Story, die du haben kannst.

**Historischer Startschritt (Block A):** A1 delegieren, A2/A3 selbst schreiben. Ziel der ersten Sitzung: ein Repo, das 100 leere Ticks simuliert und dabei zweimal denselben Hash produziert.

---

## Teil 6 — Design-Fragen, die noch offen sind

Die musst du selbst beantworten, aber nicht heute:

1. **Wie viele Maps willst du am Ende?** Das bestimmt, wie viel Aufwand ins Map-Editor-Tool fließt. Bei einer Map reicht Handarbeit, bei zehn brauchst du ein gutes Tool.
2. **Wie sichtbar sollen Attribute für den Spieler sein?** Football Manager zeigt Zahlen, andere Manager zeigen nur Scout-Berichte. Das ist eine Design-Entscheidung mit großer Wirkung, aber sie kommt erst in Block K.
3. **Bekommt der Spieler zusätzlich Mid-Round-Eingriffe?** Die Taktikwahl pro Runde ist entschieden (siehe 1.9 und I5/I6). Offen ist, ob es darüber hinaus Timeouts oder Eingriffe während der Runde gibt. Die Architektur unterstützt beides über weitere `DecisionPoint`-Typen — es ist eine reine Design-Frage.
4. **Informationsasymmetrie zwischen Spieler und AI-Teams** — siehe Design-Warnung bei I6.
5. **Soll der IGL-Read auch das eigene Track-Record berücksichtigen, nicht nur Gegnertendenzen?** I9 modelliert bewusst nur beobachtete Gegnertendenzen (aggregierte, evidenzbasierte Beliefs; siehe IGL-prework.md §11), nicht eine naive „welche eigene Taktik hat öfter gewonnen"-Zählung — Letzteres vermischt Taktikqualität mit Duell-/Ausführungsglück. Ob ein eigenes Track-Record-Signal trotzdem sinnvoll ergänzt werden sollte, ist offen. Das `OpponentTendency`-Datenmodell muss unabhängig davon so gebaut sein, dass es sich versionieren/serialisieren lässt — v1 setzt es pro Session/Gegner zurück, aber ein späteres Manager-Feature „Gegner vorab scouten" (Block K+) würde genau dieselbe Struktur über Matches hinweg persistieren, statt sie neu zu erfinden.

**Entschieden (Sept 2026):**

- Spieler wählt pro Runde eine von mehreren selbst gebauten Taktiken, IGL-Vorschlag ist Default. → 1.9, I6, I8, A7
- Fiktive Spieler zum Start, echte Daten zur Kalibrierung, echte Spieler frühestens ganz am Ende. → Teil 7
- IGL ist eine besetzbare Rolle (jeder Spieler kann es sein) mit eigenem Stilprofil, getrennt von seiner Qualität. Jeder Spieler hat ein IGL-Profil, auch schlechte Leader. → Block I, insb. I-A bis I-E, sowie F-D
- Rollen laufen über drei getrennte Ebenen: Attribute (Können) / Disposition (Wollen) / Rollen-Zuweisung (Sollen), verbunden durch `Discipline`. → F-A bis F-C
- Attributliste wächst von 5 auf 8, jedes erst wenn seine Mechanik existiert. `Composure` ja, aber als Druck-Steigung neben `Consistency` als Grundniveau. Karriere-Eigenschaften (`Determination` etc.) liegen in einem eigenen Personality-Layer, den die Match-Engine nie liest. → 1.8
- Map-Pool wartet bis Block J/L. Ausnahme: `mapId` gehört ab sofort ins Datenmodell, und Inferenz-/Utility-Qualität werden als Funktion `(player, map)` geschrieben. Map-Stärke ist Wissen, nicht Können. → 1.10

---

## Teil 7 — Echte Spieler vs. fiktive Szene

Hier werden drei Dinge oft vermischt, die eigentlich getrennt sind:

| | Was | Braucht echte Daten? | Wann |
|---|---|---|---|
| 1 | **Kalibrierung** — reproduziert meine Sim realistische Verteilungen? | **Ja** | Block D6, früh, nicht optional |
| 2 | **Realistische fiktive Szene** — Attributverteilungen so, dass sich die erzeugte Welt wie echtes CS anfühlt | Nur die Ergebnisse aus 1 | Block K/L |
| 3 | **Echte Namen und Rosters** | Ja | Block Q, ganz am Ende, rein optional |

Punkt 1 machst du sowieso — das ist keine Entscheidung, sondern eine Voraussetzung. Punkt 3 ist ein Content-Feature und technisch das kleinste Problem von den dreien.

**Also: fiktive Spieler bauen.** Das ist die richtige Wahl, und zwar nicht nur weil es einfacher ist, sondern weil es dich zwingt, die Attribut-Semantik sauber zu definieren, statt sie aus einer HLTV-Zahl herbeizuinterpretieren.

Ein Ratschlag, der heute nichts kostet: **lade Spieler von Anfang an aus JSON/DB** und lass einen Generator die fiktiven erzeugen. Der Importer für echte Spieler ist dann später ein separates Tool, das dasselbe Format schreibt. Damit bleibt die Tür offen, ohne dass du heute irgendetwas dafür baust.

### Datenquellen — Stand September 2026

**HLTV hat keine offizielle API.** Es existieren inoffizielle Scraper (`gigobyte/HLTV` für Node, mehrere Python-Varianten) sowie kommerzielle Scraping-Dienste. Die brechen regelmäßig, weil HLTV Bots aktiv blockt, und du solltest HLTVs Nutzungsbedingungen prüfen, bevor du etwas Veröffentlichtes darauf aufbaust. Für ein Lernprojekt ist das entspannt, als Release-Grundlage wäre es fragil.

**Für dein Projekt sind Demo-Files die deutlich bessere Quelle.** `awpy` (Python) und `demoparser2` (Rust-Kern mit Python- und JS-Bindings) parsen CS2-`.dem`-Dateien auf Tick-Ebene: Positionen, Blickrichtungen, Kills, Utility, Timings.

Der Grund ist wichtig: **Deine Sim ist räumlich und zeitlich, HLTV-Aggregate sind es nicht.** HLTV gibt dir Ergebnisverteilungen (ADR, Rating, KAST). Demos geben dir die *Mechanismen* — wo Duelle tatsächlich stattfinden, wie lange Rotationen dauern, wie oft ein Trade innerhalb von zwei Sekunden fällt, wann im Rundenverlauf Smokes geworfen werden, wie die Rundendauer verteilt ist. Genau das brauchst du für D6, für das Duellmodell (C3) und für die Utility-AI-Kalibrierung (F7).

Ein paar Dutzend Demos von einem Turnier auf einer Map reichen dafür völlig. Du brauchst keine Zehntausende.

### Block Q — Attribut-Fitting als inverses Problem

Das ist der eigentlich interessante Weg zu echten Spielern, und nebenbei das stärkste Portfolio-Stück im ganzen Projekt.

Das naive Vorgehen wäre: „HLTV-Rating 1,15 → Aim 82, GameSense 74". Das ist unterbestimmt — eine Zahl kann fünf nicht festlegen, du würdest die Abbildung frei erfinden.

Das saubere Vorgehen ist die Umkehrung:

> Gegeben die reale Statline eines Spielers (ADR, KAST, Opening-Duell-Winrate, AWP-Kills/Runde, Clutch-Rate, Trade-Beteiligung …), finde den Attributvektor, mit dem *meine Sim* diese Statline reproduziert.

Zielfunktion = Abstand zwischen simulierten und echten Statverteilungen, Optimierung über den 5-dimensionalen Attributraum (Least Squares, Simulated Annealing oder CMA-ES). Jede Auswertung der Zielfunktion ist ein Batch-Lauf aus Block D.

Warum das gut ist:

- Es funktioniert nur, wenn deine Sim vorher sauber kalibriert ist — es ist also automatisch ein **Validierungstest** für dein Modell. Wenn kein Attributvektor die Statline eines echten Spielers reproduzieren kann, fehlt deiner Sim eine Mechanik. Das ist eine harte, ehrliche Rückmeldung.
- Es ist gleichzeitig der Import-Mechanismus für echte Spieler.
- Es ist ein echtes Optimierungsproblem mit teurer, verrauschter Zielfunktion — genau die Sorte Aufgabe, die in einem Portfolio auffällt.

Deshalb steht es ganz hinten: es setzt praktisch alles davor voraus. Aber es ist ein gutes Fernziel, und es ist ein Argument dafür, Block D und Block G ernst zu nehmen.


**D6-Merge-Review (2026-09-08):** Vertrag und Sim-Exporter geprüft; D6 insgesamt bleibt
offen bis zur oben genannten Abnahme. Export ergänzt `event_index` zur Rekonstruktion
der tabellenübergreifenden Reihenfolge innerhalb eines Ticks und die bekannte Defuse-Zeit.
Report-/Event-Verzeichniskollisionen und ungültige Exportparameter werden vor dem
Überschreiben abgewiesen. Schema erzwingt gebucketete Ebene-A-Ziele. Fit-Annahme
korrigiert: multiplikativ ist die Fehlerrate, nicht die Trefferrate; Cap, Confounder
und Identifizierbarkeit müssen beim späteren Fit berücksichtigt werden.


**D6-Pipeline-Follow-up (2026-09-08):** Python-Metriken und Live-Golden-Test gegen
Java-Exporte implementiert, in der CI-Matrix verdrahtet. Lokaler Demo-Adapter und
SHA-256-geprüfte Manifest-Wiederholung vorhanden; öffentliche Parser-Testdemo mit neun
Mirage-Runden geprüft (keine Profi-Referenz). HLTV-Direktabruf liefert 403, echte
Match-Demos werden benötigt. Vollständige Zielwerte bleiben offen: `targets.py` erzeugt
nur partielle, ausdrücklich geparkte Beobachtungen mit Coverage-Lücken. Keine geratenen
Schussziele/Trefferquoten, keine Combat-Kalibrierung. Details: `tools/refstats/README.md`.

**D6-Profi-Daten (2026-09-08):** Nutzer hat die drei Demos des Köln-Finales geliefert;
Download-Blocker damit aufgelöst. 63 vollständige Runden extrahiert, Scores geprüft.
Erster echter, bewusst partieller Mirage-Snapshot (21 Runden) mit Manifest, Hash und
Coverage: `data/reference/cologne-final-mirage-v1/`. Anubis/Inferno separat ausgewertet.
Kein Fit; Ebene A und übrige Abnahmekriterien bleiben offen (siehe Coverage/Report).

**D6-Mirage-Erweiterung (2026-09-08):** 12 Maps aus 15 Dateien, 287 vollständige
Runden (259 regulär / 28 OT), alle Scores geprüft. `cohort.py` verbindet p1/p2 über
Rundenzähler und Steam-IDs, verweigert Lücken/Duplikate und trennt OT von Regulation.
Snapshot samt Quellen/Hashes: `data/reference/cologne-mirage-v2/`. 4.886 bedingte
Trefferbeobachtungen; weiterhin beschreibend/gegated, kein Fit. Andere Maps unangetastet.

**D6-Telemetriearchiv (2026-09-10):** `tools/refstats/archive_demos.py` ergänzt den
engen Vergleichsadapter um alle entdeckten Events, Spieler-Zustandsverläufe
(Position/Blick/Bewegung/Waffe/Ökonomie/Flash), Granaten-Trajektorien und
Coverage-/Hash-Metadaten als CSV. Verzeichnis-Batches, geprüfte Wiederaufnahme,
konfigurierbare Tick-Abtastung und zusätzliche Parser-Felder; Event-Ticks samt
Vorgängertick immer enthalten. `extract_demos --from-archive` speist bestehende
Metriken ohne erneutes Demo-Parsen. Reale Mirage-Demo geprüft (47 Tabellen,
22 vollständige Runden). D6-Gates/Fit-Abnahme bleiben unverändert offen; keine
F6-/Engine-Änderungen. Bedienung und Grenzen: `tools/refstats/ARCHIVE.md`.

**Through-J Gate 4 closure (2026-10-10, explicit owner scope revision):** Accept the existing baseline with documented Leadership/AWPing exposure, support/utility usefulness and uncalibrated-constant limitations deferred. Attribute/style/pressure populations are complete; no held-out policy superiority or constant calibration is claimed. Retake attrition remains accepted for now. See `data/calibration/2026-09-29-gate4/ACCEPTANCE.md`. Gates 5 and 6 remain separate.

**Through-J Gate 5 performance scope revision (2026-10-10, project owner):** Retire D's obsolete 10,000-full-match / five-minute target; its earlier round-only result remains historical. Final full-match acceptance uses measured BO1/BO3 and bounded manager-workload costs against the existing spatial budgets. Cross-OS technical acceptance is explicitly deferred; local macOS closure is authorized after its actual checks pass. No all-OS or 10,000-full-match result is asserted.

**Through-J Gate 5 local closure (2026-10-10, owner-revised scope):** Final macOS lifecycle/replay/reducer/desktop/test acceptance and existing spatial performance budgets pass. BO5 remaining-map decider regression corrected with a failing-then-passing test. Full-match and two-worker manager costs are measured; actual cross-OS CI remains deferred and the obsolete 10,000-full-match target retired. Viewer pulse gaps remain documented. See `docs/j/gate5/REPORT.md`; Gate 6 human review remains open.
