# Launcher- und Client-Verbesserungen

Auftrag vom 14.11.2026: alle 21 ausgewählten Verbesserungen für den Launcher und die sieben ausgelieferten Minecraft-Versionen. Ausgangspunkt: Launcher 2.9.11, Client 0.1.15, signierter Mod-Katalog Revision 13. Normale Nutzer erhalten weiterhin ausschließlich die verwalteten Clientversionen; Storage/API/Developer bleiben Adminseiten. Minecraft-Tests bleiben stumm, isoliert und ohne echte Anmeldung.

Status: Alle 21 Punkte sind implementiert. Client 0.1.16 ist im signierten Katalog Revision 14 aktiv; Launcher 2.9.13 ist signiert, veröffentlicht und lokal installiert. Sieben stumme, isolierte Spielprüfungen und 25 gezielte Rust-Prüfungen sind bestanden. Das laufende 2.9.12 hat 2.9.13 automatisch installiert und neu gestartet; die installierte Datei stimmt exakt mit dem freigegebenen Build überein. Die Tastenkürzel aus einem fokussierten Suchfeld sowie Pfeiltasten und Enter in der Versionsauswahl sind zusätzlich im sichtbaren 2.9.13-Fenster geprüft.

Die Prüfungen belegen die unten beschriebenen Funktionen und Grenzen. Ein voller Online-PvP-Test, eine Messung der gesamten FPS und eine Messung der Eingabe-bis-Bild-Latenz sind nicht durchgeführt. Unterschiedliche Server-TAB-Plugins, Auflösungen und sämtliche Cosmetic-/Rüstungskombinationen sind damit nicht vollständig abgedeckt.

Das geplante Wartungsfenster kommt von `/badlion/status.json` auf dem HTTPS-Dienst.
Die Datei enthält `starts_at` und `ends_at` als Unix-Zeitstempel in Sekunden.
Ein leeres JSON-Objekt zeigt kein Wartungsfenster an. Abgelaufene Termine werden ausgeblendet.
Zum Veröffentlichen eines Termins nimmt `branding/vserver/publish-status.py` Beginn und Ende mit Zeitzone entgegen. `--clear` entfernt den Termin.

In der Versionsauswahl öffnen die Pfeiltasten das Menü und wechseln den Eintrag. Enter übernimmt die Auswahl. Strg+F fokussiert die Suche in Versionen und Einstellungen. Alt+1, Alt+2 und Alt+3 öffnen Startseite, Versionen und Launcher-Einstellungen.

| Nr. | Verbesserung | Umsetzung und Prüfumfang |
|---|---|---|
| 1 | Gleichmäßigere Frametimes | Zwei gemeinsame Modell-Worker, begrenzte Warteschlange und Lastregelung mit Hysterese; JVM- und sieben native Cape-/Flügel-Proben |
| 2 | Entfernungsgerechte Cosmetic-Details | Detailstufen bis 16/32 Blöcke, danach reduzierte Animationen und Nebeneffekte; Quellbuilds aller Versionen und nativer Nahbereich geprüft |
| 3 | Textur-Uploads optimieren | Gemeinsame Cape-Texturen, neuester Frame gewinnt, maximal zwei Uploads pro Frame; ein einzelner großer Upload bleibt möglich |
| 4 | Cosmetic-Speicher begrenzen | Begrenzte Modell-/Bild-/GPU-Caches, Leerlauf-Freigabe und Weltwechsel-Reset; Regression für veraltete laufende Modellaufträge bestanden |
| 5 | Eingabeverzögerung reduzieren | Renderarbeit ausgelagert; Windows-GLFW-Eingaben unter Last früher abfragen, vorhandenen Raw-Input-/SDL-Pfad erhalten; keine Latenz-Messung behauptet |
| 6 | TAB-Layout stabilisieren | Namen nach verfügbarer Spaltenbreite kürzen, Icon-/Punkte-/Ping-Platz reservieren; große Icons und langer Servername in sieben nativen Proben |
| 7 | HUD-Skalierung verbessern | Manuell platzierte HUD-Elemente bei kleinen Fenstern sichtbar halten, gespeicherte Position für größere Fenster erhalten; Quellbuilds und Weltstarts geprüft |
| 8 | Cosmetic-Kollisionen verbessern | Rüstungsabstand bei Hüten, Capes und Schilden berücksichtigen; Quellbuilds und Darstellungspfad geprüft, keine Garantie für jede Kombination |
| 9 | Schriftwechsel absichern | Alte Schrift bis zum erfolgreichen Wechsel behalten; unnötiges vollständiges Ressourcen-Neuladen vermeiden; Schriftwechsel vor Weltbeitritt in sieben Proben |
| 10 | Partikellast begrenzen | Zusätzlich erzeugte Partikel teilen ein Zeitbudget; Budget-/Erholungsprüfung mit sehr hohem Wunschwert bestanden |
| 11 | Schnellere Startseite | Sortierte Profildaten 30 Sekunden wiederverwenden, Rang-Anzeigetakt reduzieren; sichtbare Home-Ansicht und Quellbuild geprüft |
| 12 | Verständliche Startfehler | Fehler nach Java, Anmeldung, Netzwerk, Dateien und Speicher einordnen; Erklärung, Details und passende Reparatur-/Java-Aktion |
| 13 | Download-Anzeige verbessern | Geschwindigkeit, Restbytes und Restzeit; fünf Transfer-Tests einschließlich Neustart und unbekannter Größe |
| 14 | Downloads fortsetzen | Stabile Teil-Datei nur bei bekannter Inhaltsidentität; TCP-Tests für Abbruch, erneuten Aufruf, ignorierte Range und falschen Hash bestanden |
| 15 | Installation vor Start prüfen | SHA-Prüfung und erneute Prüfung nach Reparatur; gleich große manipulierte Assets, Bibliothek und Spiel-JAR im isolierten Test erkannt |
| 16 | Speicher verständlich anzeigen | Leseübersicht für Spielstände, Ressourcen und temporäre Dateien; vier Speicher-Tests einschließlich verknüpfter Dateien bestanden |
| 17 | Kontowechsel übersichtlicher | Aktives Konto hervorheben, Rang nur bei frischer Dienstbestätigung als bestätigt kennzeichnen; keine neue Rang-Berechtigung vergeben |
| 18 | Tastaturbedienung verbessern | Alt+1/2/3 auch in Suchfeldern, Strg+F, Pfeiltasten/Enter/Escape im Versionsmenü; Fokus-/Auswahl-Regressionen und Admin-Suchfilter bestanden |
| 19 | Fehler vereinheitlichen | Gemeinsame Fehlerklassen im Launcher, gleiche Netzwerkformulierung im Client; Build und betroffene Netzwerk-/Fehlerprüfungen |
| 20 | Einstellungen vereinheitlichen | Gemeinsame Quelle mit klaren Namen, FPS-/GUI-Pixel-Einheiten und gleichen Vorgaben; sieben Builds und native Einstellungsproben |
| 21 | Wartungshinweise | Eigener Health-Endpunkt plus begrenztes Wartungs-JSON; aktuelle/zukünftige/abgelaufene/ungültige Fenster getestet; HTTPS-Veröffentlichung möglich |

## Freigabe

Die Freigaben sind in `client-0.1.16-release.json`, `artifacts-latest.json` und `launcher-2.9.13-release.json` protokolliert. Testlogs liegen unter `oneclient-unified/build/logs`. Aussagen zu Frametimes/FPS bleiben an das tatsächlich gemessene Szenario gebunden.
