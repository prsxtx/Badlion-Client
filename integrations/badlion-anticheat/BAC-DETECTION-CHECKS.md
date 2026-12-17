# Serverseitige Beobachtungen

Paper wertet bei `detection.enabled: true` die folgenden Ereignisse im Beobachtungsmodus aus. `/bacreview [UUID]` zeigt bis zu zehn aktuelle Befunde. Eine Schwelle von null deaktiviert den jeweiligen Check.

| Check | Messung und Standardwert | Einschränkung |
|---|---|---|
| Nahkampfdistanz | Direkter Spielerschaden, Augpunkt bis zur Server-Bounding-Box, über 6 Blöcke | Momentaufnahme beim Bukkit-Ereignis. Attribute, Plugins und Positionsverzögerungen beeinflussen die Aussage. |
| Bewegung am Boden | Horizontale Strecke zwischen zwei Messpunkten mit 0,5 bis 1 Sekunde Abstand, über 18 Blöcke pro Sekunde | Erfasst ausgewählte Bodenblöcke. Nach Teleport und Knockback pausiert die Beobachtung. Zwischen den Messpunkten sind auch andere Untergründe möglich. |
| Platzierfrequenz | Mehr als 40 bestätigte Platzierungen in fünf Sekunden | Die Anzahl liefert einen Frequenzhinweis. |
| Abbaugeschwindigkeit | Mehr als 80 bestätigte Abbauten in fünf Sekunden | Servermechaniken mit hohem Durchsatz können Hinweise erzeugen. |

Die Adapter filtern abgebrochene Ereignisse, Nicht-Survival-Spieler, Fahrzeuge, kürzliche Teleportationen sowie Messungen außerhalb der konfigurierten Ping- und TPS-Grenzen. Der Bodencheck pausiert zusätzlich beim Fliegen, Gleiten, Schwimmen, in Flüssigkeiten und bei aktiven Statuseffekten. Die Checks greifen in keine Spielaktion ein. Die Engine sammelt maximal 256 Befunde. Verdopplungen desselben Checks werden fünf Sekunden unterdrückt. Ältere Befunde verlieren schrittweise Gewicht und werden nach 60 Sekunden verworfen. Einzelbefunde bleiben höchstens LOW. MEDIUM braucht wiederholte Hinweise aus mindestens zwei Kategorien. Bei aktivierter Aufnahme kann das Team über `/bacreview save <UUID>` die Beobachtungen des ausgewählten Spielers zusammen mit dem Replay festhalten.

Der Vollständigkeitsstand und die realen Kalibrierungsvoraussetzungen stehen im [Abschlussbericht 0.4.0-rc.1](BAC-0.4.0-REPORT.md).


## Zusätzliche Checks in 0.3.0-rc.1

Die vier bisherigen Checks bleiben erhalten. Alle acht laufen in nicht sanktionierenden Modi. Die vier neuen Beobachtungen sind experimentell und tragen nicht zur Korrelation unabhängiger Regelverstöße bei.

| Check | Messung | Einschränkung |
|---|---|---|
| Bestätigte Angriffe | Mehr als 18 bestätigte Spielertreffer pro Sekunde | Keine Messung von Mausklicks oder abgewiesenen Angriffen |
| Zielwechsel | Mehr als 4 verschiedene Ziele unter bestätigten Treffern pro Sekunde | Gruppenkämpfe und Plugins können legitime Hinweise erzeugen |
| Schweben | Mehr als 1,5 Sekunden mit wenig Höhenänderung, ohne nahen Untergrund und mit fortlaufenden Bewegungsereignissen | Benötigt ausreichend häufige Messdaten, Pausen nach Teleports und Geschwindigkeitsänderungen |
| Vielfältige Platzierflächen | Mindestens 30 Platzierungen an vier oder mehr Blockseiten in fünf Sekunden | Auch durch legitime Bauweisen möglich |

Die Modi DISABLED, OBSERVE, ALERT und REVIEW sind pro Check konfigurierbar. ENFORCE wird bei der Konfigurationsprüfung zurückgewiesen.

## Zusätzliche Checks in 0.4.0-rc.1

| Check-ID | Beobachtete Eigenschaft und Standardgrenze | Filter und offene Kalibrierung |
|---|---|---|
| `STABLE_TARGET_LOOK_ANGLE` | Blickrichtung bei einem von Paper vorgeprüften Angriff verfehlt die großzügig erweiterte Zielhülle um mehr als 32 Grad | Stehende Spieler, stabile Verbindungen, Bodenkontakt, Abstand zwischen einem und sechs Blöcken. Zwischen Paketverarbeitung und dem Serverereignis können sich die Blickdaten unterscheiden. |
| `PLACEMENT_SUPPORT_DISTANCE` | Abstand zwischen Augpunkt und dem Würfel des angeklickten Nachbarblocks bei bestätigter Platzierung ist größer als acht Blöcke | Gleiche Welt, einzelne Platzierung, Ping bis 100 ms. Server-Plugins und besondere Baumechaniken brauchen eigene Vergleichsaufnahmen. |
| `CONTAINER_CLICK_WITH_MOVEMENT` | Bestätigter Klick im geöffneten oberen Container-Inventar nach mehr als 2,5 Blöcken gemessener Bodenbewegung im gültigen Zeitfenster | Truhen, Fässer und Shulker-Kisten. Bewegung muss zeitnah sein. Teleports, Geschwindigkeitsänderungen, Fahrzeugfahrt und Flug setzen den Kontext zurück. Servergesteuerte Interaktionen brauchen Vergleichsaufnahmen. |

Die drei Checks sind `EXPERIMENTAL`. Die gemeinsame Datenqualität berücksichtigt den Ping, seine Schwankung, TPS und MSPT. Bei mehr als 45 MSPT werden neue Befunde ausgesetzt, solange der Grenzwert entsprechend gesetzt ist. Ein lokaler Befund kann Beweismaterial für die manuelle Prüfung liefern. Experimentelle Signale bleiben bei der Korrelation für `MEDIUM` außen vor. Die maximalen 256 Befunde, die fünf Sekunden Entprellung und die Abklingzeit gelten weiterhin.

Die Adapter benötigen die verwendete Paper-API. Mit ViaVersion stehen die übersetzten Serverereignisse zur Verfügung. Die praktische Eignung pro Clientversion muss separat kalibriert werden. Die vollständige Physiksimulation und die eigenen Modelle für Paketfolgen, Criticals, Velocity, AntiKnockback, AimAssist, AutoClicker und KillAura haben den Status `NOT_IMPLEMENTED`. Die Rate bestätigter Treffer bildet nur diese Serverereignisse ab.
