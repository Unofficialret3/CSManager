**Überlegung: Eigene Maps statt flacher CS-Nachbauten**

Stand: 8. September 2026. Grundlage sind der aktuelle Projektcode, die Roadmap und unsere Mirage-Auswertung. Dieses Dokument ist eine Empfehlung zur Diskussion; es ändert weder die beschlossene Architektur noch die Roadmap. Es wurden keine neuen Simulationen oder Waffenmessungen durchgeführt. Aussagen über zukünftige Auswirkungen sind begründete Erwartungen, keine bereits gemessenen Ergebnisse.

**Meine Empfehlung**

Ja, wir können noch auf eigene Maps umsteigen. Für einen eigenständigen taktischen Manager würde ich eigene, bewusst für unser 2D-Modell entworfene Maps als Hauptweg bevorzugen. Die Demo-Pipeline sollten wir behalten. Echte CS-Daten können weiterhin die Kampfmechaniken und plausible Verhaltensmuster einschränken; die konkrete Balance unserer Maps müssen wir selbst prüfen.

Wenn das Kernversprechen dagegen lautet „Auf Mirage dieselben taktischen Möglichkeiten wie in CS“, reichen eigene Maps nicht als Ersatz. Dann müssten wir die räumliche Darstellung erweitern. Das ist eine Produktentscheidung: Wie wichtig ist die Wiedererkennbarkeit echter Maps gegenüber einem glaubwürdigen, gut lesbaren eigenen Spiel?

Ein schlechter Kompromiss wäre, eine deutlich verfälschte 2D-Map Mirage zu nennen und anschließend Kampfparameter so lange anzupassen, bis ihre Ergebnisse wie echte Mirage-Statistiken aussehen. Dadurch würden Geometriefehler in den Attributen und Waffen verschwinden und auf anderen Maps wieder auftauchen.

**Wie aufwendig wäre der Wechsel heute?**

Die technische Grundlage ist bereits weitgehend vorhanden. `GridMap`, `Pathfinder` und `LineOfSight` arbeiten mit übergebenen Map-Daten. Der Batch-Einstieg akzeptiert bei `--map` eine ID oder einen JSON-Pfad. `Scenario` verlangt begehbare Zonen `T_SPAWN`, `CT_SPAWN`, `A_SITE` und `B_SITE`; pro Spawn müssen mindestens fünf begehbare Zellen existieren. Ein eigener Entwurf kann diese Schnittstelle heute erfüllen. Der vorhandene Map-Editor bleibt dafür brauchbar.

Einige Demo-Ansichten laden noch fest `arena_01`. Eine bequeme Auswahl eigener Maps in jeder Ansicht wäre daher zusätzliche Integrationsarbeit. Ebenso macht ein erfolgreich geladenes JSON noch keine gute Map: Erreichbarkeit, Startpositionen, sinnvolle Bombenplätze und Sichtlinien müssen gesondert geprüft werden.

Besonders günstig ist der Zeitpunkt: `PlaceholderAi` führt feste Befehle aus und folgt Pfaden; Blickrichtung wird aus der Bewegung abgeleitet. Der eigentliche Belief State, taktische Entscheidungen und lernende Gegner-Reads sind laut Roadmap noch kommende Arbeit. Es gibt also noch keine aus Mirage-Demos trainierte taktische KI, die wir durch den Wechsel entwerten würden. Später werden mapbezogene Calls, Zonenwissen und Utility-Positionen mehr Umstellungsarbeit verursachen.

J6 und seine Abnahme verlangen derzeit ausdrücklich Mirage. Eine Entscheidung für eigene Hauptmaps müsste diese Zielsetzung ändern. Der Editor, die deterministische Engine, Waffen-Daten, Batch-Runner und Demo-Pipeline wären weiterhin verwendbar.

**Was an 3D tatsächlich für Rotationen wichtig ist**

Das Problem betrifft mehr als eine fehlende Höhenkoordinate. Wir müssen drei verschiedene Dinge auseinanderhalten:

| Eigenschaft | Bedeutung | Risiko beim flachen Nachzeichnen |
|---|---|---|
| Verbindungen | Welche Räume sind über welche Übergänge erreichbar? | Zwei übereinanderliegende Wege werden versehentlich verbunden oder einer verschwindet. |
| Wegdauer | Wie lange braucht ein Spieler entlang einer erlaubten Route? | Treppen, Umwege oder besondere Übergänge fehlen; Verstärkung kommt zu früh oder zu spät. |
| Sicht und Exposition | Wer kann wen während der Bewegung sehen oder bekämpfen? | Ein eigentlich geschützter Weg wird beschießbar, oder eine wichtige Sichtlinie verschwindet. |

Zwei Positionen können im Radar fast übereinanderliegen und trotzdem durch einen Boden getrennt sein. Eine einzelne Rasterzelle kann diese beiden begehbaren Orte mit unserem aktuellen Modell nicht gleichzeitig darstellen. Eine feinere Rasterauflösung löst diesen strukturellen Konflikt nicht.

Man kann einen verdeckten Durchgang im 2D-Entwurf seitlich versetzen und seine Route ungefähr nachbauen. Damit lassen sich einzelne Verbindungen oder Laufzeiten erhalten. Gleichzeitig ändern sich aber Entfernungen, Blickwinkel und Sichtbeziehungen zu anderen Orten. Es gibt keine Garantie, dass sich alle drei Eigenschaften einer echten Map gleichzeitig in einer Ebene erhalten lassen.

Für unsere eigene Map dürfen wir solche Konflikte vermeiden: getrennte Wege tatsächlich getrennt zeichnen, Deckung passend setzen und Laufzeiten auf das Spiel abstimmen. Flanken, Rotationen, falsche Reads und Überraschungen funktionieren auch ohne vertikale Ebenen. Wir verzichten allerdings bewusst auf Taktiken, die gerade von Höhenwechseln, überlappenden Wegen und vertikalen Winkeln leben.

Falls wir später mehrere Ebenen brauchen, ist vollständige 3D-Grafik nicht zwingend nötig. Mehrere 2D-Ebenen mit expliziten Übergängen wären eine mögliche Zwischenlösung. Aber auch diese braucht Regeln für Sicht zwischen Ebenen, Schall, Granaten, Übergangszeiten, Positionen und Darstellung. Nur einen `layer`-Wert anzuhängen würde nicht genügen. Eine solche Erweiterung widerspräche der derzeit dokumentierten Entscheidung für ein flaches Grid und müsste bewusst neu beschlossen werden.

**Würde eine eigene Map das Verhalten der Spieler zerstören?**

Nicht automatisch. Verhalten entsteht aus Regeln, verfügbaren Informationen, Fähigkeiten und den Möglichkeiten einer Umgebung. Wenn ein Spieler seine Entscheidung anhand erreichbarer Ziele, erwarteter Gegnerpositionen, eigener Sicht und benötigter Zeit trifft, kann dieselbe Entscheidungslogik auf unterschiedlichen Maps sinnvoll arbeiten.

Gefährlich wären stattdessen mapgebundene Abkürzungen: feste Mirage-Koordinaten, universelle Rotationsfristen oder Zielwerte wie „nach X Sekunden muss ein Spieler auf B sein“. Solche Regeln übertragen sich schlecht. Die spätere KI sollte Rollen und Entscheidungen an Eigenschaften der aktuellen Map binden: alternative Zugänge, kontrollierte Räume, gefährliche Sichtlinien und tatsächliche Reisezeiten.

Eine eigene Map kann trotzdem bestimmte Fähigkeiten praktisch wertlos machen. Ein einziger Korridor bietet wenig Raum für Flanks oder Gegner-Reads. Zu kurze Wege können falsche Rotationen folgenlos machen. Sehr viele gleichzeitige Zugänge können Absicherung unverhältnismäßig schwer machen. Extrem lange Sichtlinien können bestimmte Waffen dominieren lassen. Das sind Wechselwirkungen zwischen Map und Mechanik, kein Beweis für einen Fehler des jeweiligen Attributs.

Darum würde ich die KI früh auf mehreren unterschiedlich aufgebauten Maps prüfen. Eine symmetrische Kontrollmap hilft beim Erkennen von Teamlabel- und Spawn-Artefakten; zwei bewusst unterschiedliche Spielmaps zeigen, ob die Logik über einen einzelnen Entwurf hinaus funktioniert. Die aktuelle Platzhalter-KI kann technische Probleme sichtbar machen, aber noch keine abschließende Aussage über taktische Map-Balance liefern.

**Welche echten Daten bleiben übertragbar?**

Unsere Roadmap trennt bereits zwischen Funktionsebene A und Rundenebene B. Eigene Maps machen diese Trennung noch wichtiger. Auch eine Bedingung nach Waffe und Distanz beseitigt nicht automatisch alle Einflüsse der Originalmap: Deckung, Höhenwinkel, Überraschung und Auswahl der Duelle können weiterhin hineinspielen.

| Beobachtung aus Demos | Nutzen auf eigenen Maps | Grenze |
|---|---|---|
| Schaden nach Waffe, Distanz, Trefferzone und Rüstung | Gut geeignet, um übernommene Waffenregeln zu prüfen. | Restgesundheit, Durchschüsse und weitere Schadenseinflüsse müssen berücksichtigt werden. |
| Treffer- und Kopftrefferverhalten unter vergleichbaren Bedingungen | Kann Form und Größenordnung von Duellmodellen einschränken. | Benötigt passende Bedingungen und Nenner; heutige Trefferereignisse sind keine Trefferquote je Schuss. |
| Zeitliche Abläufe von Kämpfen | Potenziell hilfreich für das Zeitmodell. | Zeit zwischen Treffern enthält auch Fehlschüsse, Pausen, Deckung und Zielwechsel. |
| Trades, Unterstützung und Reaktion auf Information | Hilfreich für Hypothesen und Szenariotests. | Häufigkeit hängt stark von Abständen, Sicht, Rollen und Informationslage ab. |
| Konkrete Mirage-Routen, Positionshäufigkeiten und Rotationszeiten | Referenz für Mirage und Inspiration für eigene Entwürfe. | Keine direkten Sollwerte für eine andere Map. |
| ADR, KAST, CT-Winrate, Plant- und Rundendauerverteilungen | Grober Vergleich und Anlass zur Ursachenanalyse. | Nicht ungeprüft als Kalibrierungsziel übernehmen: Map, Ökonomie, Teamstärke und Taktik beeinflussen sie. |

Wir arbeiten damit weiterhin anhand echter Daten, aber beantworten eine andere Frage: Welche Mechaniken und Zusammenhänge lassen sich auf unser Spiel übertragen? Die Frage „Reproduziert unser Modell das vollständige Verhalten auf echter Mirage?“ könnten wir ohne ausreichend getreue Geometrie nicht überzeugend beantworten.

**Was lernen wir über Attribute?**

Demos enthalten Leistung und Verhalten, nicht unmittelbar die Werte unserer Attributskala. Hohe AWP-Kills beweisen beispielsweise keinen bestimmten `Awping`-Wert: Waffenzugang, Rolle, Gegner, günstige Winkel und Unterstützungsleistungen beeinflussen die Zahl ebenfalls.

`Aim`, `Rifling` und `Awping` lassen sich am ehesten über vergleichbare Kampfsituationen untersuchen. Variationen desselben Spielers über unterschiedliche Distanzen können helfen, räumliche Einflüsse von stabilen Spielerunterschieden zu trennen. Sie beweisen aber noch keine Ursache: Der Spieler wählt unterschiedliche Duelle nicht zufällig. Und ein Profi-Datensatz deckt nicht automatisch den gesamten Bereich unserer Attribute von sehr schwach bis sehr stark ab.

Der bereits gesetzte Profi-Anker von 80 bleibt deshalb eine Modellannahme. Er ist keine aus Demos ablesbare Wahrheit. Eigene Maps ändern diese grundsätzliche Unsicherheit nicht.

Bei `Reaction` und `GameSense` ist die Trennung schwieriger: Sichtbarer Erstkontakt, Erwartung, Crosshair Placement und eigentliche Reaktion überlagern sich. Ohne verlässliche Rekonstruktion dessen, was der Spieler wissen und sehen konnte, ist „Zeit bis zum ersten Treffer“ kein sauberer Reaktionstest.

`Discipline` und `Communication` sind noch weniger direkt zugänglich: Eine Abweichung von einem unbekannten Teamplan kann Ungehorsam, ein neuer Call oder eine vernünftige Entscheidung gewesen sein. Die Demo allein liefert den beabsichtigten Plan und die vollständige Kommunikation nicht. Auch `Consistency` darf nicht einfach mit schwankenden Match-Statistiken gleichgesetzt werden.

Für unser Spiel bleibt daher entscheidend: Jedes Attribut braucht eine erklärbare Mechanik und kontrollierte Tests. Eine höhere Fähigkeit sollte unter geeigneten Bedingungen eine sinnvoll gerichtete Wirkung haben, ohne auf jeder Map und jedem Seed zwingend einen besseren Ausgang zu garantieren. Rollen und Disposition müssen davon getrennt bleiben.

**Was lernen wir für Waffen-Balancing?**

Hier ist der Nutzen der Pipeline weiterhin hoch, sofern wir zwischen Waffenregeln und Gesamtbalance unterscheiden. Wenn wir CS-Waffenregeln übernehmen wollen, können wir Schadens- und Distanzannahmen gegen passende reale Beobachtungen prüfen. Verlässliche Spielparameter oder kontrollierte Messungen sind dabei stärkere Belege für Basiswerte als eine rohe durchschnittliche Schadenszahl aus Profimatches.

Wie stark eine Waffe im fertigen Spiel ist, hängt zusätzlich von der Häufigkeit passender Gefechte ab. Eine eigene Map mit fast nur kurzen Duellen kann dieselbe Waffe anders bewerten als Mirage. Dann sollten wir zunächst Distanzverteilung, Deckung und Zugänge untersuchen, bevor wir Schaden oder Attributwirkung ändern. Preise und Kaufentscheidungen brauchen außerdem eine funktionierende Ökonomie; unsere jetzigen Runden mit einer gemeinsamen festen Testwaffe bilden das noch nicht ab.

Ich würde zunächst nachvollziehbare Waffenregeln stabil halten und mit unterschiedlichen eigenen Maps prüfen. Falls wir später bewusst eigene Waffenbalance wollen, sollten Abweichungen versioniert und als Designentscheidung dokumentiert werden. Sie wären dann kein Versuch mehr, unverändert CS zu reproduzieren.

**Ist das Demo-Tool damit unnötig geworden?**

Nein. Es liefert bereits eine überprüfbare Datenbasis und eine unabhängige Kontrolle unserer Statistikberechnung. Der Java/Python-Golden-Test bleibt auch bei eigenen Maps wertvoll. Herkunft, Dateihashes, Multipart-Prüfung und Trennung von Regulation und Overtime verhindern Fehler, die mit der Wahl der Spielmaps nichts zu tun haben.

Aktuell haben wir 12 Mirage-Maps mit 287 vollständigen Runden, davon 28 OT-Runden, und 4.886 passende Trefferereignisse in bedingten Buckets. Das ist ein nutzbarer Anfang. Es ist aber noch keine vollständige Kalibrierungsgrundlage: Bewegungszuordnung, Ziele verfehlter Schüsse, Full-Buy-Auswahl, geeignete Schadensfilter und fortlaufende Zonenpfade fehlen noch. Die vorhandene Zielzeile bleibt ausdrücklich beschreibend und gegated.

Diese Grenzen existieren schon heute auf unserem synthetischen Testfeld und auch auf einem ungenauen Mirage-Nachbau. Eigene Maps verursachen sie nicht erst. Ich würde als Nächstes die Qualität der relevanten Extraktion verbessern, bevor wir allein durch weitere große Demo-Mengen mehr Sicherheit erwarten.

**Wie ich die Entscheidung praktisch absichern würde**

1. Eigene 2D-Maps als vorläufigen Produktweg wählen, sofern echte Mirage-Treue nicht das Hauptversprechen ist. Einen Mirage-Entwurf als ausdrücklich vereinfachte Referenz behalten, falls er hilfreich ist.
2. Eine Kontrollmap und zwei unterschiedlich aufgebaute Spielmaps erstellen. Derselbe Regel- und Waffensatz gilt für alle; Weltmaßstab, Bewegungsgeschwindigkeit und Zeitregeln werden dokumentiert.
3. Zuerst Geometrie prüfen: legale Verbindungen, Spawn-Erreichbarkeit, Laufzeiten, alternative Routen, Sichtlinien und Bombenplatz-Zugänge. Nicht mit Kampfparametern auf räumliche Probleme reagieren.
4. Nach den entsprechenden KI-Blöcken gezielte Situationen prüfen: richtige und falsche Rotation, Flank bei falscher Blickrichtung, Trade bei vorhandener oder fehlender Sicht, Unterstützung bei rechtzeitiger oder veralteter Information. Unterschiede müssen im Log erklärbar sein.
5. Attribute und Map-Änderungen mit Seitenwechseln, gleichen Seed-Sätzen und dokumentierten Vorher/Nachher-Vergleichen untersuchen. Eine zusätzliche, beim Abstimmen nicht benutzte Map prüft später die Übertragbarkeit. Gemeinsame Seeds bedeuten dabei nicht identische Zufallsereignisse nach veränderten Entscheidungen.
6. Für Demo-Vergleiche vergleichbare Situationen auswählen. Außerhalb beobachteter Distanzen oder Bedingungen bleibt die Aussage ungesichert. Unsicherheit möglichst auf Match-Ebene berücksichtigen; tausende Treffer aus wenigen Maps sind nicht tausende unabhängige Versuche.

Die konkrete Wahl der Maps und Abnahmekriterien wäre ein neuer Arbeitsauftrag. Dieses Dokument setzt sie nicht eigenmächtig um.

**Welche Entscheidung würde meine Empfehlung ändern?**

Wenn Spielspaß und taktische Glaubwürdigkeit auf unseren eigenen Maps funktionieren, sehe ich heute keinen ausreichenden Grund, allein für die Kalibrierung mehrere Ebenen einzubauen. Wenn dagegen wiedererkennbare echte CS-Taktiken oder regelmäßig übereinanderliegende Wege unverzichtbar werden, sollte vor weiterer Map-Arbeit ein begrenzter Prototyp mit zwei Ebenen die Auswirkungen auf Bewegung, Sicht und Debugging untersuchen. Den Aufwand würde ich erst danach schätzen.

Meine bevorzugte Richtung ist damit: eigene 2D-Maps für das Spiel, reale Demos für sauber eingegrenzte empirische Vergleiche und kontrollierte Szenarien zur Prüfung unserer KI. Das erhält einen großen Teil der bisherigen Arbeit und vermeidet, dass eine unpassende Geometrie die Bedeutung von Attributen und Waffen verzerrt.

**Nachvollziehbare Projektgrundlagen**

- [roadmap.md](roadmap.md): 1.5 räumliches Modell, 1.7 Belief State, 1.8 Attribute, D6 Ebenen und Gates, E/F/G sowie J6.
- [DECISIONS.md](DECISIONS.md): „2D-only maps“ und die dokumentierten Entscheidungen zu Duellmodell und Referenzdaten.
- [Scenario.java](batch/src/main/java/io/github/unofficialret3/cssim/batch/Scenario.java), [BatchRunner.java](batch/src/main/java/io/github/unofficialret3/cssim/batch/BatchRunner.java) und [Main.java](batch/src/main/java/io/github/unofficialret3/cssim/batch/Main.java): Map-Eingang, Zonenvorgaben und aktueller Rundenaufbau.
- [PlaceholderAi.java](engine/src/main/java/io/github/unofficialret3/cssim/engine/core/PlaceholderAi.java), [Pathfinder.java](engine/src/main/java/io/github/unofficialret3/cssim/engine/map/Pathfinder.java) und [LineOfSight.java](engine/src/main/java/io/github/unofficialret3/cssim/engine/map/LineOfSight.java): heutige Bewegung, Blickrichtung und flache Sichtprüfung.
- [DuelModel.java](engine/src/main/java/io/github/unofficialret3/cssim/engine/combat/DuelModel.java) und [RoundSimulator.java](engine/src/main/java/io/github/unofficialret3/cssim/engine/core/RoundSimulator.java): Attributwirkung und aktuelle Integrationsgrenzen.
- [Mirage-Auswertung v2](data/reference/cologne-mirage-v2/REPORT.md) und [Coverage](data/reference/cologne-mirage-v2/coverage.json): tatsächlich vorhandene Beobachtungen und offene Extraktionsarbeit.
