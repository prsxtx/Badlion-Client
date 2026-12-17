# Badlion 0.1.57 im lokalen Test

Stand 12. Dezember 2026. Die sieben Builds liegen unter
`D:\Badlion-Builds\0.1.57`. Der öffentliche Client bleibt auf 0.1.56,
der Launcher auf 2.9.20 und der Dienst auf Version 20. Die bisherigen
Release-Dateien und die Rückfallversion 0.1.55 bleiben erhalten.

## Änderungen und Ergebnisse

| Bereich | Ergebnis |
| --- | --- |
| Menüabsturz | Auf 1.8.9 und 26.2 ist der Fehler mit dem veröffentlichten Client 0.1.56 reproduzierbar. Die ausgelieferte Bibliothek verwaltet die Unschärfe in ThemeConfig. Der Client ermittelt beim Laden, wo der Schalter liegt, und liest dessen aktuellen Wert beim Zeichnen. |
| Hintergrundanmeldung | Nach einer Ablehnung wartet der Client zunächst 30 Sekunden, maximal fünf Minuten. Bei vorübergehenden Verbindungsfehlern wartet er zwei bis 60 Sekunden. Ein anderes Konto oder eine neue Sitzung kann sofort starten. Ein abgelehnter Nachweis beendet den Versuch vor der Dienstanmeldung. |
| Kontowechsel | Die Anmeldung prüft Konto, Zielserver und Onlinefreigabe erneut, bevor sie ein Ergebnis speichert. Das Freundemenü lädt bei deaktivierten Onlinediensten keine Chat-Berechtigungen. |
| Cosmetics | Der Ausrüstungsstatus beschreibt lokale Änderungen auch ohne Anmeldung oder bei deaktivierter Freigabe. Der Test legt ein Schild und ein Cape an, verwirft eine veraltete Auswahl und entfernt nur das Cape. |
| Shader-Cache | 26.2 und 26.3 vermeiden gleichzeitige Schreibzugriffe auf denselben Eintrag und behalten identische Dateien. Beide Varianten bestanden jeweils 960 Schreibversuche sowie einen Test mit gesperrtem Dateiaustausch unter Windows. Geprüft wurden auch die Prüfsumme, die Reparatur eines beschädigten Eintrags und das Entfernen temporärer Dateien. |

Die sieben lokalen Varianten für 1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2,
26.2 und 26.3 starteten mit eigenen Testwelten. In jeder Variante öffnete
der Test das Freunde- und das Kontomenü, schaltete die Hintergrundunschärfe
aus, ein und wieder aus und prüfte die gerenderten Zustände. Er prüfte
außerdem die lokale Cosmetic-Auswahl und das Verhalten des Offline-Chats.
Die [Prüfsummen und Einzelergebnisse](client-0.1.57-qa.json) gehören zu den
tatsächlich getesteten JARs. Alle ZIP-Einträge bestanden die CRC-Prüfung.
Die Prüfung der Feldverweise auf OneConfigConfig und ThemeConfig fand
in 194.852 Klassen keinen fehlenden Verweis mehr.

## Automatisierte Tests

| Bereich | Bestanden |
| --- | ---: |
| Client, Laufzeitbibliothek und lokale Protokolltests | 35 |
| Launcher-Anmeldung | 9 |
| Launcher-Instanzen | 24 |
| Minecraft-Integration im Launcher | 60 |
| Netzwerk und Downloads im Launcher | 20 |
| Cosmetics-Dienst im lokalen Test | 74 |
| **Gesamt** | **222** |

Die Asset-Tests prüften unter anderem 1.871 Katalogeinträge, 14.330 PNG-Frames,
221 Modelle und 76 Schilddesigns mit beiden Gson-Varianten. Die Menütests
mit echten Spielinstanzen zählen separat.

## F5 in 26.2

Auflösung 1280 × 720, Obergrenze 240 FPS, feste Position in einer lokalen
Welt. Nach 60 Sekunden Aufwärmzeit lief jede Perspektive für 30 Sekunden.
Der Test schloss jeweils die ersten drei Sekunden sowie die Zeit für
Screenshots aus. Die Spalte „99 %“ gibt die Zeit an, in der 99 % der
gemessenen Frames fertig waren.

| Ansicht | Frames | Ø FPS | 99 % | Längster Frame | Über 50 ms |
| --- | ---: | ---: | ---: | ---: | ---: |
| Ego-Perspektive | 6.421 | 237,44 | 6,55 ms | 16,57 ms | 0 |
| F5 ohne Cosmetics | 6.187 | 237,63 | 6,53 ms | 16,39 ms | 0 |
| F5 mit fünf ausgewählten Cosmetics | 6.007 | 230,70 | 7,67 ms | 25,18 ms | 0 |

Die Aufnahme mit Cosmetics zeigt unter anderem Cape, Flügel, Kopfschmuck
und Begleiter. Während der Messung startete eine weitere Minecraft-Instanz.
Der Unterschied von 6,93 FPS lässt sich deshalb nicht eindeutig den
Cosmetics zuschreiben. Der Test vergleicht Ansichten im selben Build.
Er misst keinen Leistungsgewinn gegenüber 0.1.56.

## Grenzen

Die Tests liefen ohne echte Kontodaten. Sie belegen weder eine vollständige
Multiplayer-Sitzung noch einen echten Microsoft-Kontowechsel oder die
Darstellung auf einem zweiten Rechner. Bei Offline-Testprofilen melden
Minecraft und Realms teilweise fehlende Anmeldung. Die Windows-Abfrage
der Prozessstatistik lieferte unter 26.2 und 26.3 zeitweise keine Werte.
Dies betraf die Diagnosedaten, das Spiel lief weiter. Controller-Hardware
wurde nicht geprüft. Das Replay-System ist weiterhin in Arbeit.
