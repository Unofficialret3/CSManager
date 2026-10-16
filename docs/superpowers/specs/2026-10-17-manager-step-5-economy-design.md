# Manager Schritt 5B — Wirtschaft: Messbefund und Designvorschlag (zur Freigabe)

**Status:** Reviewvorschlag. Keine Zahl hier ist beschlossen; Code für Teil B entsteht erst nach Ownerentscheidung (Task 13 des [Schritt-5-Plans](../plans/2026-10-16-manager-step-5-persistence-economy-world.md)).
**Messung:** `EconomyHarness` (echte Engine, verkürzte Serien, 8 Seeds, 3 Saisons je Variante, ein Prozess je Variante); Rohdaten in [`docs/manager/evidence/step5-economy/`](../../manager/evidence/step5-economy/). Die Harness-Parallelität innerhalb einer JVM brachte keine Beschleunigung, daher laufen Sweeps als getrennte Prozesse.

## 1. Befund

Alle Beträge in Euro (Zentbeträge/100).

| Variante | Überleben 3 Saisons | Median-Kasse Ende Saison 1 / 2 / 3 | niedrigste Kasse 1 / 2 / 3 |
|---|---|---|---|
| `baseline` | 0/8 | 18000 / – / – | 10000 / – / – |
| `cash-x3` | 8/8 | 78000 / 59619 / 40729 | 70000 / 43871 / 16299 |
| `prize-x4-wage-30` | 8/8 | 42000 / 71635 / 99268 | 10000 / 9561 / 1289 |
| `prize-x4-wage-70` | 1/8 | 42000 / 46546 / 83159 | 10000 / 22497 / 18628 |
| `prize-x4` | 0/8 | 42000 / – / – | 10000 / – / – |
| `prize-x8-wage-70` | 1/8 | 74000 / 102546 / 195159 | 10000 / 54497 / 66628 |
| `wage-30` | 8/8 | 18000 / 19135 / 19768 | 10000 / 3561 / 1458 |

Varianten: `baseline` = aktuelle Karte; `cash-x3` = Startkasse ×3; `prize-x4`/`-x8` = alle Preisgelder ×4/×8; `wage-70`/`wage-30` = Mindestlohnformel auf 70 %/30 %.

Messgrößen der aktuellen Karte (Saison 2+): Löhne 28.000 € je Club und Saison (7.000 €/Woche bei Mindestlohn ≈ 1.400 €/Spieler), Preisgelder im Schnitt 10.000 € je Club und Saison (gesamte Liga 80.000 €), Startkasse 30.000 €. Strukturelles Defizit im Schnitt **≈ 18.000 € je Club und Saison (≈ 4.500 €/Woche)**.

**Was die Zahlen zeigen**

1. Der Zusammenbruch der Normalkarte kommt nicht erst nach Jahren, sondern in **Saison 1, Woche 4**: Zur Verlängerung muss die Kasse die Liquiditätsreserve (vier Wochen aller Gehälter) abdecken; Clubs mit schlechter Platzierung haben dann nur ca. 10.000 € und können ihre Starter nicht halten.
2. **Preisgeld skalieren hilft nicht gegen Pech:** selbst ×8 Preisgeld und 70 % Mindestlohn lässt 7 von 8 Karrieren in Woche 4 scheitern, obwohl der Median bei 74.000 € liegt — der schlechteste Club hat weiter 10.000 €. Einkommen, das von der Platzierung abhängt, trägt keine Fixkosten.
3. **Nur zwei Hebel tragen 3 Saisons:** viel Startkasse (`cash-x3`, aber die Kasse sinkt ca. 18.000 € je Saison, trägt also nur bis etwa Saison 5) oder sehr niedrige Löhne (`wage-30`; die niedrigste Kasse fällt trotzdem auf 1.458 €, Darlehen tauchen auf). Beide sind Vermeidung des Problems, keine Wirtschaft.
4. Fehlt ein **fixes, von der Platzierung weitgehend unabhängiges Einkommen**, bleibt jede Karte entweder zu großzügig oder instabil.

## 2. Vorschlag (Reviewvorschlag, alle Zahlen änderbar)

**Sponsorenverträge als Einnahmen-Gegenstück zu Gehältern** (`SponsorContract(id, club, weeklyCents, startWeek, endWeek, minRank)`): wöchentlich vom Vertrag projiziert, über denselben Wochenbeginn wie Löhne gebucht (idempotent), im selben `ContractState`.

* **Angebot:** zu Saisonbeginn je Club ein Standardangebot nach Rankingplatz zum Saisonende: Platz 1–2: 6.500 €/Woche; 3–5: 5.000 €; 6–8: 3.500 € (Mittel ≈ 4.900 €/Woche, deckt das Defizit). Laufzeit 8 Wochen (zwei Saisons), Verlängerung als Angebot der folgenden Saison.
* **Bedingung:** fällt der Club mehr als zwei Ränge unter die Angebotsplatzierung, endet der Vertrag zum nächsten Monatsende (kein Raub-Kündigungsmechanismus in v1).
* **Sicht:** Sponsorvertrag steht im Office und zählt **nicht** in die Reserve (zugesagte Zukunftseinnahmen zählen weiterhin nicht, bleibt konservativ). Dafür deckt die laufende Wochenzahlung die Löhne, sodass die Kasse nicht schrumpft.
* **Lohnformel:** unverändert beibehalten (≈1.400 €/Spieler); der Alt-Lohn der Startverträge (1.000 €) bleibt als Altlast der Erstsaison.
* **AI-Insolvenz:** Ein AI-Club, der Starter nicht bezahlen kann, nimmt zuerst den Bankkredit (existiert), danach wird sein bester Spieler zum Marktpreis (Platzhalter: 20 Wochengehälter) verkauft, bevor die Welt mit reproduzierbarer Meldung endet. Ziel: die Welt stirbt nie durch einen einzelnen Pechclub.
* **Zielwert (Vorschlag):** Normalkarte mit Sponsoren überlebt 3 Saisons in **≥ 90 %** der 16 Harness-Seeds, mit höchstens einem Club unter 0 € Kasse am Saisonende und ohne Darlehen als Dauerzustand.

## 3. Alternativen

* **A (empfohlen): Sponsoren wie oben.** Wirkt direkt auf die gemessene Ursache; Wirtschaft bleibt erklärbar (Vertrag, Wochenzahlung).
* **B: Niedrigere Mindestlöhne (`wage-30`) plus mehr Startkasse.** Keine neue Mechanik, aber ein kleiner Puffer (niedrigste Kasse 1.458 €) und Spielern ohne Gehaltsdruck.
* **C: Garantiertes Fixeinkommen je Club (keine Verträge).** Einfachste Umsetzung (eine Zahl), aber kein Managerhebel und kein Reputationsbezug.

## 4. Entscheidungen für den Owner (Task 13)

1. Welche Alternative (A/B/C) bzw. welche Kombination?
2. Sponsorhöhen und Rankingstufen (Vorschlag 6.500/5.000/3.500 €).
3. Zielwert für das Überleben (Vorschlag ≥ 90 % von 16 Seeds über 3 Saisons).
4. AI-Insolvenzregel (Kredit → Spielerverkauf → Weltende) und der Platzhalter-Verkaufspreis.

## 5. Offene Grenzen der Messung

Verkürzte Serien (Ergebnisverteilung der Platzierungen hängt von der Spielstärke, nicht vom Format); 8 Seeds je Variante sind eine Orientierung, keine Statistik; Menschenclub-Entscheidungen (Training, Trainer, Transfers) sind nicht enthalten; AI baut keinen Kader um und verkauft keine Spieler.
