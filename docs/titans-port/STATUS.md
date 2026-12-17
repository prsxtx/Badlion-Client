# Titans-Port: Arbeitsstand

## Server-Resourcepacks in Minecraft 26.2

Seit dem 14. Dezember 2026 liefert der signierte Mod-Katalog in Revision 54
den Resourcepack-Fix für Badlion 0.1.57 aus. Alle fünf Pakete für 26.2
enthalten den Fix. Das neue Serverpack blieb beim Test des Packwechsels
aktiv, obwohl einzelne Schriftgrafiken fehlten. Der Katalog und alle
33 Paket-, Mod- und Quelldateien dieser Prüfung waren über HTTPS abrufbar
und stimmten mit ihren Prüfsummen überein.
Der [Release-Nachweis](server-pack-font-fix-release-54.json) hält die geprüften Dateien fest.

## Client 0.1.57

Seit dem 13. Dezember 2026 liefert der vServer Revision 53. Die
Veröffentlichung umfasst sieben Client-Varianten, 31 Versionspakete,
sieben Launcher-Deltas und das Quellarchiv. Alle 46 Downloads wurden
vollständig über HTTPS geprüft und der öffentliche Katalog wurde
signaturgeprüft.

Der Fix für den Absturz im Freunde- und Kontomenü steckt direkt
in 0.1.57. Auf 26.2 wurde der Release-Build zusätzlich mit FWM 2.5.1
und dem lokalen Modpaket getestet. Die lokalen Builds liegen unter
`D:\Badlion-Builds\0.1.57`. Details stehen im
[Prüfbericht](client-0.1.57-qa.md) und im [Release-Nachweis](client-0.1.57-release.json).

## Client 0.1.56, Launcher 2.9.20 und Dienst 20

Veröffentlicht am 8. Dezember 2026: Client-Katalog Revision 52 mit sieben
Client-Varianten, 31 Versionspaketen, sieben Delta-Dateien und den zugehörigen
Quellen. Alle 48 öffentlichen Dateien sind vollständig über HTTPS geprüft.
Der Launcher-Installer ist signiert und enthält das geprüfte Build-Binary;
der Dienst besteht 74 Tests im tatsächlich veröffentlichten Container.
Die signierte Rückfallversion ist 0.1.55.

Alle sieben Client-Dateien bestehen isolierte Starttests. Native Menüprüfungen
und der lokale F5-Vergleich liefen auf 26.2. Vollständige Multiplayer- und
Controller-Praxistests fehlen; die Controller-Menübedienung auf 1.8.9 ist
eingeschränkt. Replay-System: Momentan noch in Arbeit.
Einzelne Prüfumfänge und offene Abnahmen stehen in [expansion-60.json](expansion-60.json);
die öffentliche Abschlussprüfung steht in
[expansion-60-public-verification.json](expansion-60-public-verification.json).

Die anschließende Bereinigung ist fehlerfrei abgeschlossen: 31,49 GiB auf C:
freigegeben. Quellen, Test-Abhängigkeiten und die Releases 0.1.56/0.1.55 sind
geprüft erhalten. Welten und Nachweise liegen unter
`D:\OneLauncher-Aufbewahrung\20261208-033346`.

## Client 0.1.55 - Scrollleiste in der Cosmetics-Auswahl

Eine ziehbare Scrollleiste rechts neben den Cosmetic-Kacheln ermoeglicht schnelle
Spruenge durch die Auswahl. Sie besitzt einen eigenen Randbereich, ueberdeckt
keine Kacheln und verschwindet, wenn alle Treffer in die Liste passen.
Alle sieben Versionen sind gebaut und ihre UI-Klassen byteweise geprueft.
Ziehen, Track-Klicks und leere/wiederhergestellte Suche bestehen den nativen
26.2-Test. Katalog Revision 51, alle Dateien und die Quellen sind ueber HTTPS geprueft.


## Client 0.1.54 – Resourcepack-Suche

Die ursprünglichen Resourcepack-Menüs von 1.8.9 und 1.21.1 erhalten ein
Suchfeld. Groß-/Kleinschreibung wird ignoriert; das Leeren stellt alle Treffer
wieder her. Filtern verändert die ausgerüsteten Packs nicht. Das erweiterte
1.8.9-Menü von Packed Packs und die fünf neueren Versionen behalten ihre
vorhandenen Suchfelder. Sieben Versionsmenüs und der zusätzliche Legacy-
Fallback bestehen Auswahl-, Filter- und Resize-Prüfungen. Neuere Client-JARs
bleiben bei 0.1.53; das Paketupdate ist 0.1.54, Katalog Revision 50.
Quellen und Dateien sind geprüft; aktueller Client und Rollback bleiben erhalten.


## Client 0.1.53 – ESP und Chams

Gleiche benachbarte Effekte teilen sich Modellpuffer, Clear und Compositing.
Unterschiedliche Farben behalten ihre Reihenfolge. OpenGL leert nur den
benötigten Modellbereich und kopiert bei Image-Chams nur dessen Tiefe.
Alle Zielmodelle bleiben im Test erhalten. Sieben Versionen bestehen 126
Darstellungsszenen; CPU/GPU-Messungen vergleichen 64 Spieler bei 2560×1440
mit statischen und entfernungsabhängigen Farben. Der frühere Treiber-Zustandstest
bleibt aktiv. Katalog Revision 49 und alle Dateien sind über HTTPS geprüft.
Stabiler Rollback bleibt 0.1.48. Offline-Messungen garantieren keine Server-FPS.


## Client 0.1.52 – Admin Tools und No Jump Delay

Die bisherigen Admin-Module Reach, No Hit Delay und Velocity stehen jetzt unter
Admin Tools. In 1.8.9 sind dort auch Eagle mit Block Check/Sneak Press und
KeepSprint mit Preserve Hit Reduction erreichbar. Gespeicherte Optionen und
Reach-/Velocity-Aktivierungstasten werden weiterverwendet. HUDs und Profile
sind ebenfalls auf der Seite verfügbar.
No Jump Delay ist ein eigener, standardmäßig ausgeschalteter Admin-/Owner-Mod
für alle sieben Versionen. Der native Sprung-Hook prüft Schalter und Live-Rechte.
Die neuen Einträge unterstützen Tastenbelegungen; Rechteverlust deaktiviert die
Bewegungs-Module. Sieben native Varianten bestehen Rollen-, Ein/Aus-, Air-Jump-,
Remote-Spieler- und Eingabeprüfungen. Rendering und Cosmetics bleiben bytegleich
zum optimierten Stand 0.1.51. Katalog Revision 48 und Dateien sind über HTTPS
geprüft. Stabiler Rollback bleibt 0.1.48.


## Client 0.1.51 — Renderkosten und Treffer-Erholung

Die Legacy-Zustandsabfragen werden pro Bild statt pro Avatar erfasst. Effektpässe
zeichnen nur den belegten Bildschirmbereich; Zusatzmodelle zeichnen Cosmetics
nicht erneut. Benachbarte Legacy-Cosmetic-Flächen teilen sich Material-Batches.
Animierte Bilder werden im Decoder in das Uploadformat umgewandelt; der
Legacy-Upload kopiert Pixelblöcke ohne Farbumrechnung auf dem Renderthread.
KeepSprint erhält während der Treffer-Erholung standardmäßig die normale
Angriffs-Bewegungsdämpfung bei weiter aktivem Sprint. Das eingehende Knockback
bleibt unverändert. Die Option Preserve Hit Reduction kann separat geändert werden.
Sieben Versionen bestehen 126 Render-Szenen; Legacy-Zustandswiederherstellung,
Treffer-Erholung, F5 und der Performance-Vergleich werden separat aufgezeichnet.
Katalog Revision 47 und alle Dateien sind über HTTPS geprüft. Stabiler Rollback
bleibt 0.1.48. Offline-Messungen garantieren keine universellen FPS.


## Client 0.1.50 — ESP-/Chams-Absturz behoben

Die OpenGL-Effektpässe stellen ihren Zustand nach Ressourcenaufbau und nach jedem
Modell wieder her. Dadurch gelangen deren Shader und Vertex-Array nicht in den
nächsten nativen Modellaufruf. Der alte 1.8.9-Client verletzt die neue Zustandsprüfung;
der Hotfix besteht sie mit vier Avataren und über 1.000 Modellaufrufen.
Der Legacy-Alphatest wird in den Effektpässen ausgeschaltet, damit er die
Entfernungsdaten des Glow-Effekts nicht verwirft. Alle sieben Versionen bestehen
jeweils 18 native Render-Szenen. Geändert wurden nur die Renderer-Klassen und
Versionsmetadaten; weitere Module sind unverändert.
Katalog Revision 46, 38 Assets und Quellarchiv sind vollständig über HTTPS geprüft.
Stabiler Rollback: 0.1.48; Build-Basis 0.1.49 bleibt erhalten. Der Launcher bleibt
auf 2.9.19. Offline-Tests garantieren keine FPS
auf jeder Hardware und prüfen keine Annahme durch externe Multiplayer-Server.


## Client 0.1.49 — Chams, ESP und Tastenbelegungen

Chams und ESP sind für Admins und Owner in allen sieben Spielversionen verfügbar.
Chams bietet Normal und Image mit Repeat, Stretch und Cover. ESP bietet Box, 2D,
Legacy2D und Glow mit zehn Shader-Stilen. Die Einstellungen übernehmen die
LiquidBounce-0.43.0-Optionen über native Adapter. Alle zehn Admin Tools zeigen
Tastenbelegungen mit Toggle, Hold und Smart direkt unter dem Modul an.

135 gezielte Tests, sieben native Funktionstests mit allen zehn Bindings und
126 Render-Szenen bestehen. Die erweiterten Chams-/ESP-Formulare sind sichtbar
geprüft. OpenGL verwendet die native Zustandswiederherstellung; Vulkan nutzt eigene
Texturen und native Post-Processing-Pässe. F5-Durchläufe erfassen jeweils 600 Frames mit
Cosmetics; sie garantieren keine durchgehend perfekten FPS. Die Tests verwenden
isolierte Offline-Welten und prüfen keine Annahme durch externe Server.

Katalog Revision 45, alle 38 Assets und das passende Quellarchiv sind über HTTPS
geprüft. Nachweise: `client-0.1.49-release.json` und
`../admin-tools/release-0.1.49-native-validation.json`. Rollback: 0.1.48.
Der Launcher bleibt bei 2.9.19 und lädt die Client-Dateien über den Mod-Katalog.


## Client 0.1.48 — Admin Tools

AutoTool, FastBreak, Scaffold, Backtrack, TickBase, TpAura, TriggerBot und Aimbot
sind für alle sieben unterstützten Spielversionen verfügbar. Die Seitenleiste
zeigt **Admin Tools** ausschließlich bei einer aktuellen Admin-/Owner-Freigabe.
Die Module behalten die übernommenen Modi und erweiterten Optionen, eigene
Tastenbelegungen und die vorgesehenen Rücksetzungen beim Ausschalten.

128 gezielte Tests, sieben native Funktionstests aller acht Module und sieben
Render-Prüfungen bestehen. Die erweiterten TpAura-/Scaffold-Formulare wurden
zusätzlich sichtbar geprüft. Der OneConfig-Start-Deadlock durch die asynchrone
Kategorieaktualisierung ist korrigiert. Jeder F5-Durchlauf erfasst 600 Frames
mit mehreren Cosmetics. Die Messwerte belegen keine durchgehend perfekten FPS.
Die Prüfungen verwenden isolierte Offline-Welten; die Annahme der Aktionen
durch externe Multiplayer-Server ist nicht geprüft.

Der signierte Katalog Revision 44 und alle 38 referenzierten Assets sind über
HTTPS geprüft. Das passende Quellarchiv ist ebenfalls öffentlich geprüft.
Nachweise: `client-0.1.48-release.json` und
`../admin-tools/release-0.1.48-native-validation.json`. Rollback: 0.1.47.
Der Launcher bleibt bei 2.9.19; die Client-Dateien werden über den Mod-Katalog aktualisiert.

TickBase behält die ursprüngliche KillAura-Anforderung. Wer KillAura nicht
verwendet, muss diese Anforderung in den Einstellungen abwählen. Separate
Upstream-Module wie KillAura und Clutch sind nicht Teil dieses Acht-Modul-Ports.


## Fortsetzung am 15.11.2026

Client 0.1.20 ist über den signierten Mod-Katalog Revision 18 aktiv. Die sieben stummen Spieltests und die sichtbare Hauptmenüprüfung in 1.8.9 und 1.21.1 sind bestanden. Alle 38 Dateien sind über HTTPS verifiziert. Die Ergebnisse stehen in `client-0.1.20-release.json`.

Launcher 2.9.15 ist mit dem überarbeiteten Microsoft-Anmeldedialog veröffentlicht. Der Standardbrowser zeigt Microsofts Anmeldung. Der Launcher zeigt den Fortschritt und bietet den Gerätecode auf Wunsch an. Installer-Signatur und Download-Prüfsumme sind in `launcher-2.9.15-release.json` dokumentiert. Eine Anmeldung mit einem echten Microsoft-Konto steht aus.

## Fortsetzung am 14.11.2026: Spieler-Cache und Emote-Ereignisse

Client 0.1.19 ergänzt einen lokalen UUID-Cache für öffentliche Cosmetic-Erscheinungen. Die Spielerliste der aktuellen Verbindung steuert die Abfragen. Neue UUIDs kommen in die nächste Sammelanfrage, bekannte UUIDs werden alle 30 Sekunden geprüft. Die Batches umfassen höchstens 128 Spieler und laufen mit eigenem Fehler-Backoff. Blickrichtung und Sichtbarkeit entscheiden über die Darstellung aus dem Cache. Die Profilantworten werden im Hintergrund geparst.

Der Cache unter `badlion/cache/cosmetics-*.json` ist nach Dienst und lokalem Konto getrennt, auf 512 Einträge und 512 KiB begrenzt und berücksichtigt höchstens zwei Minuten alte Looks. Er wird im Hintergrund atomar geschrieben. Ein bestätigtes leeres Ergebnis entfernt den alten Look. Abgelaufene, beschädigte und zukünftige Cache-Einträge werden verworfen. Aktuelle Dienstantworten bestimmen Ränge und kurzzeitige Aktionen.

Dienstversion 18 ist auf dem vServer aktiv. Kurze Emotes und Pet-Tricks werden über wartende HTTP-Anfragen als Ereignisse übermittelt. Die Verbindung wartet bei Ruhe 25 Sekunden. Profiländerungen ohne Aktionswechsel wecken sie nicht. Server- und Kontowechsel beenden die alten Anfragen. Ein während einer Profilabfrage eintreffendes Emote bleibt erhalten, ohne die Gültigkeit von Rang- oder Premium-Bestätigungen zu verlängern.

Sechs Diensttests haben lokal und im vServer-Container bestanden. Die öffentliche HTTPS-Prüfung bestätigt die wartende Antwort nach 25 Sekunden. Vier Java-Prüfläufe mit aktuellem und Legacy-Gson sowie alle sieben stummen Welt-/F5-/TAB-/Schrift-/Einstellungs-/UUID-Wechseltests bestehen. Der signierte Update-Katalog ist aktiv. Die Prüfsummen aller 38 Dateien sind bestätigt und in `client-0.1.19-release.json` dokumentiert. Ein Emote-Test mit zwei echten Minecraft-Konten und eine Messung der Bildrate im Online-PvP stehen aus.

## Fortsetzung am 14.11.2026: Lokale Profile und F5-Cosmetics

Launcher 2.9.14 ist signiert veröffentlicht und lokal installiert. Mod- und HUD-Profile bleiben auf dem jeweiligen Computer. Vier gezielte Prüfungen decken den Wechsel desselben Minecraft-Kontos zwischen zwei Rechnerzuständen und die Bereinigung alter Cloud-Snapshots ab. Details stehen in `LOCAL-GAME-PROFILES.md` und `launcher-2.9.14-release.json`.

Client 0.1.17 ist über den signierten Mod-Katalog Revision 15 aktiv. Die F5-Optimierung begrenzt bei automatischer und niedriger Cosmetics-Qualität die Aktualisierungsrate eigener Cape-Geometrie und Animationen. Das Cape verwendet in der geprüften F5-Szene 48 Flächen, zuvor waren es 154. Die stummen Welt- und F5-Tests haben auf allen sieben Versionen bestanden. Prüfdaten stehen in `client-0.1.17-release.json`.

## Fortsetzung am 14.11.2026: 21 ausgewählte Verbesserungen

Client 0.1.16 ist über den signierten Mod-Katalog Revision 14 aktiv. Alle sieben Artefakte haben stumme, isolierte Welt-/TAB-/Schrift-/Einstellungs-/UUID-Wechseltests bestanden; 38 Assets sind über HTTPS geprüft. Launcher 2.9.13 mit korrigierten Tastenkürzeln und Versionsmenü ist signiert, veröffentlicht und durch das automatische Update von 2.9.12 lokal installiert. 25 gezielte Rust-Prüfungen, Installer-Signatur, vollständiger HTTPS-Hash und Gleichheit des installierten Builds sind bestätigt. Navigation aus dem Suchfeld, Pfeiltasten und Enter wurden zusätzlich im sichtbaren Launcher geprüft. Fortschritt und Prüfumfang des Pakets stehen in `IMPROVEMENTS-21.md`, die Freigaben in `client-0.1.16-release.json` und `launcher-2.9.13-release.json`. Ein voller Online-PvP-Test und eine Messung der gesamten FPS/Eingabelatenz sind nicht durchgeführt.

Der vollständige Auftrag steht in `request.md`. Dies ist ein laufender Port. Sieben integrierte JARs einschließlich der aktuellen Cloth-/Komfort-/Social-/Profil-/FreeLook-Ergänzungen wurden erneut zusammengesetzt. Implementierung, Quellbuild, Starttest und normale Spiel-/Online-Abnahme werden getrennt dokumentiert. Große Teile des Auftrags bleiben offen. Dateiinhalte und aktuelle SHA-256 stehen in `ARTIFACTS.md`/`artifacts-latest.json`, die bisherige Bedienung in `USER-GUIDE.md`.

## Fortsetzung am 14.11.2026: TAB-Rangbilder und Prüfung aller Versionen

- Client 0.1.15 ist für alle sieben Versionen über den signierten Katalog Revision 13 veröffentlicht. PolyPlus und PolyNametag sind frisch kompiliert und mit der anhand der veröffentlichten Prüfsummen bestätigten 0.1.14-Basis integriert. Unveränderte Komponenten und externe Mods bleiben erhalten. Alle 38 Assets wurden vollständig über HTTPS anhand ihrer SHA-256 geprüft; der aktive Katalog und seine Ed25519-Signatur sind bestätigt. Nachweis: `client-0.1.15-release.json`.
- TAB zeichnet Rangbilder direkt als Texturen. Schriftzeichen und Text-Caches entscheiden nicht mehr darüber, ob das Bild erscheint. Breite, Abstand, Seite und Zeilenhöhe bleiben berücksichtigt; Nametag-Bilder verwenden weiterhin den bestehenden Pfad. Abweichende TAB-UUIDs werden über bekannte Spieler desselben Verbindungs-/Weltkontexts zugeordnet, mit begrenztem Cache und kurzer Gültigkeit. Das gewährt keine Ränge oder Berechtigungen: Die Rangdaten stammen weiterhin aus dem eigenen Dienst.
- Die Cape-Stoffphysik und die daraus erzeugten Modelle werden auf einem einzelnen Hintergrundthread in einer begrenzten Warteschlange berechnet. Der Renderthread verwendet das zuletzt fertige Modell weiter. Simulationszustand und die zuletzt beobachtete Spielerbewegung haben getrennte Zuständigkeiten. Native Textur-Uploads bleiben auf dem Renderthread. Modelle, Stoffparameter und Cosmetics werden dabei nicht reduziert oder abgeschaltet.
- Die Nametag-Konfiguration hatte beim Einrichten noch eine Abhängigkeit auf den entfernten Schalter `isShowOwnNametag`. Diese ungültige Abhängigkeit wurde entfernt; das bisherige Setup-Fehlerprotokoll tritt in den neuen sieben Tests nicht mehr auf.
- Alle sieben isolierten, stummen Minecraft-Starts betreten eine lokale Welt und bestehen tatsächliche TAB-Zeichenaufrufe mit normalem und abweichendem TAB-Profil, Schriftwechsel, neun Crosshair-Formen, Preset-Roundtrip, Partikelmenge/-sichtbarkeit/-glow, MLG-Konfiguration, zwei UUIDs mit getrennten Looks sowie nichtleere Cape-/Flügel-Geometrie. 1.8.9 bestätigt außerdem die tatsächliche Ausgabe nach dem Text-Batching. Sichtprüfungen der gespeicherten 1.8.9-, 26.1.2- und 26.3-Bilder zeigen beide TAB-Rangbilder. Protokolle: `oneclient-unified/build/logs/tab-performance-*-0.1.15.json`.
- Der 1.8.9-Vergleich der Cape-Abfrage einschließlich Texturpfad misst nach 20 Aufwärmproben bei 80 weiteren Proben p95 12,3181 ms mit 0.1.14 und 5,8329 ms mit 0.1.15. Das ist kein Gesamt-FPS- oder Online-PvP-Benchmark. Es gab keine Anmeldung an echten Minecraft-Accounts und keinen Beitritt zu öffentlichen Servern.
- Die Welten sind eigene Testkopien. 26.1.2/26.2 wurden mit konvertierten Testwelten und anschließendem Weltbeitritt geprüft. 1.21.1 wird nach Abschluss der Schrift-Neuladungen über den normalen Weltöffnungsablauf getestet; ein Schnellstart während noch laufender Schrift-Neuladungen ist damit nicht abgenommen. Frühere fehlgeschlagene Testläufe bleiben als Diagnose erhalten und bestätigen keinen anderen Build.

## Fortsetzung am 13.11.2026: Cosmetics pro UUID und Renderlast

- Client 0.1.14 ist für alle sieben Versionen veröffentlicht. Die geänderten PolyPlus-Klassen und die gemeinsame Laufzeit wurden frisch kompiliert und in die anhand der veröffentlichten SHA-256 geprüften 0.1.13-Ausgaben integriert. Unveränderte Komponenten bleiben erhalten; jeder JAR-Bericht dokumentiert die Basis und die neuen Quellbuilds. Der aktive Mod-Katalog Revision 12 und seine Ed25519-Signatur sind bestätigt. Alle sieben Clientdateien und 31 Bundles wurden vollständig über HTTPS anhand ihrer SHA-256 geprüft. Nachweis: `client-0.1.14-release.json`.
- Lokale Looks einschließlich Größen und Hutpositionen, Outfits, Favoriten, Farbverknüpfungen, Spray-Auswahl und Kamerapfade werden nach Minecraft-UUID getrennt. Bestehende flache Einstellungen werden einmalig dem zuerst verwendeten Konto zugeordnet. Ein anderes Konto übernimmt diesen Look nicht. Der Accountwechsel verwirft Vorschau, alte Netzwerkaufträge und fremde Accountdaten; die Garderobe erstellt ihren Zustand pro UUID neu. Der veröffentlichte Katalog bleibt kostenlos. Die bereits bestätigte UUID-Bindung des Onlinedienstes bleibt bestehen, ohne Dienständerung.
- Begrenzte Hintergrund-Caches bereiten CPU-Geometrie für Flügel, Begleiter, zusätzliche Effekte und Schilde vor. Sie blockieren den Renderthread nicht und behalten das zuletzt fertige Bild bis zum nächsten bereit. Unveränderliche Auswahlobjekte verwenden gecachte Hashwerte, JSON-Darstellungen und bereits bereinigte Ansichten; JSON-Kopien benötigen keinen Text-Roundtrip mehr. Modelle und Geometrie bleiben erhalten.
- Vier Runtime-/Asset-Prüfungen bestehen mit Gson 2.2.4 und 2.13.2. Sie prüfen Migration, Kontentrennung, defensive Kopien, begrenzte Hintergrundarbeit und die vorhandenen Modelle. Alle sieben stummen, isolierten Minecraft-Starts bestätigen A/B/A/B-Wechsel mit unterschiedlichen Hüten, Größen und Positionen sowie Branding und verfügbare Rendergeometrie. Es wurden keine echten Benutzerkonten oder Mehrspielerserver verwendet.
- Der native 1.8.9-Vergleich derselben Flügel-Geometrie-Anfrage misst bei 80 Proben nach dem Aufwärmen p95 1,1545 ms mit 0.1.13 und 0,1424 ms mit 0.1.14. Die sieben neuen Ausgaben liegen zwischen 0,1152 und 0,1607 ms; die Probe verlangt auch nichtleere Geometrie. Dies ist kein Gesamt-FPS- oder PvP-Nachweis. Protokolle: `oneclient-unified/build/logs/cosmetic-qa-*-0.1.14.json`.

## Fortsetzung am 13.11.2026: Mod-Erkennung unter Windows

- Launcher 2.9.11 ist über den signierten HTTPS-Kanal veröffentlicht. Windows-Hidden-Attribute an aktiven JARs werden bei der Vorbereitung installierter Profile, nach Updates und vor dem Start entfernt. Die Ordner und deaktivierten JAR-Dateien bleiben ausgeblendet. Fabric 0.20.1 überspringt versteckte JARs; deshalb hatten 2.9.9/2.9.10 nur vier Basismodule geladen und normales Minecraft angezeigt.
- Das automatische Update hat die lokale Installation auf 2.9.11 angehoben. Die installierte EXE stimmt mit dem geprüften Build überein. Der echte Loader erkennt im tatsächlichen 1.8.9-Profil wieder alle 39 JARs bei weiterhin verstecktem Modordner; die Client-JAR stimmt weiterhin mit dem signierten 0.1.13-Katalog überein.
- 18 gezielte Rust-Prüfungen bestehen. Der direkte Test mit dem tatsächlich installierten Fabric Loader reproduziert null von 39 erkannten JARs und bestätigt anschließend alle 39 bei weiterhin verstecktem Modordner. Der isolierte, stumme 1.8.9-Start mit den installierten Moddateien und den ausgelieferten Abhängigkeitsregeln lädt 81 Komponenten einschließlich Badlion-Oberfläche und Fenster-Branding. Der stumme Gegentest in 26.3 lädt 65 Komponenten. Nachweis einschließlich Installer-Signatur und HTTPS-Prüfsummen: `launcher-2.9.11-release.json`. Der Mod-Katalog Revision 11 bleibt unverändert.
- Die Projektbereinigung ist abgeschlossen: 2.344 ausgewählte Ziele entfernt, 216,89 GB tatsächlicher Speicherplatz freigegeben und 22,65 GB Projektgröße zum Abschluss der Bereinigung. Keine Löschfehler oder Abweichungen der geschützten Dateien. Aktuelle Releases, je eine Rückfallversion, Quellcode, Spielstände und Prüfprotokolle blieben erhalten. Der anschließend notwendige Launcher-Neubau erzeugt wieder Release-Builddateien, ohne inkrementelle Debug-Caches.
- Die Vorabprüfung des Bereinigungsskripts verwendete irrtümlich `PSIsContainer` an über `.Parent` erhaltenen `DirectoryInfo`-Objekten und blieb dadurch unter PowerShell 5.1 vor jeder Löschung hängen. Die korrigierte Prüfung verwendet den .NET-Typ, lehnt fehlende Vorfahren ab, begrenzt die Schleife und schreibt Fortschrittsanzeigen sowie ein Protokoll. Der vollständige Prüflauf bestand in rund 50 Sekunden; der anschließende echte Bereinigungslauf bestand einschließlich Dateikontrolle.

## Fortsetzung am 13.11.2026: Chat und Discord RPC

- Client 0.1.13 ist für alle sieben Minecraft-Versionen zusammengesetzt und besteht stumme Start-, Schrift- und Anzeigeprüfungen. Er meldet tatsächliche Welt-/Serverwechsel an den Launcher. Die 1.8.9-Ausgabe behält die geprüfte Windows-Fensterklasse `LWJGL` und besteht die Rangbild-Prüfung. Der signierte Mod-Katalog Revision 11 veröffentlicht 31 Bundles und sieben Clientdateien. Nachweis: `client-0.1.13-release.json`.
- Launcher 2.9.10 ist veröffentlicht. Der öffentliche Dienst läuft auf Version 17 mit `launcherChat`; HTTP- und WebSocket-Zugriffe ohne Anmeldung werden abgewiesen. Die Installer-Signatur und die über HTTPS veröffentlichten Dateien sind geprüft.
- Die Polyfrost-Begrüßungsgruppe wird einschließlich Verlauf, ungelesenen Anzeigen und späteren Benachrichtigungen ausgeblendet. Normale Gruppen erhalten einen sichtbaren **Leave group**-Button. Die Ansicht wird nach bestätigtem Austritt geschlossen; fehlgeschlagene Anfragen lassen sie offen.
- Discord RPC nutzt ausschließlich die vom Benutzer angegebene Application-ID `1570732629475729488`. Discord bestätigt dafür den Namen **Badlion Client** und beide Bildvarianten. Auf Servern lautet die Anzeige `Playing Minecraft {Version}` / `on {Adresse}` mit Serverlogo und kleinem Badlion-Badge. Menüs und Einzelspieler verwenden das Badlion-Logo. Öffentliche Serverlogos stammen vom [mcsrvstat.us Icon-Endpunkt](https://api.mcsrvstat.us/). Private Adressen werden nicht an den Icon-Dienst gegeben.
- Der eigene Chatdienst ist als additive Erweiterung von Dienstversion 16 auf 17 aktiv: Minecraft-Nachweis über Mojang, private DMs zwischen bestätigten Freunden, Gruppen, Austritt, Verlauf, Bearbeiten/Löschen eigener Nachrichten, Blockierungen, Online-Status und authentifizierte WebSocket-Ereignisse. Die vorhandenen Party-Steuerelemente bleiben unterstützt. Bestehende Kontakte und Chats beim bisherigen Anbieter werden nicht automatisch importiert.
- 116 gezielte Prüfungen bestehen: 55 Chat-Zustandsprüfungen, ein tatsächlicher Klick auf den sichtbaren Austrittsbutton, drei RPC-Prüfungen, 48 Authentifizierungs-/Protokollprüfungen und neun Server-/Kompatibilitätsprüfungen. Hinzu kommen sieben stumme Minecraft-Starts und zwei Bestätigungen durch die laufende Discord-Anwendung. `launcher-2.9.10-release.json` bestätigt den aktiven Stand.
- Das geprüfte Serverpaket unter `integrations/titans/deploy/launcher-social` wurde nach der Terminal-Anmeldung erfolgreich installiert; `deployed.json` und die öffentlichen HTTP-/WebSocket-Prüfungen bestätigen die Aktivierung. Anschließend wurde der Launcher aus `%LOCALAPPDATA%/BadlionRelease/TitansVServer/public-launcher-2.9.10-final` veröffentlicht. Der ältere Ordner `public` enthält einen verworfenen, unveröffentlichten Kandidaten derselben Version und darf dafür nicht verwendet werden. Rücksetzskript auf dem Server: `/root/badlion-before-launcher-chat-qUkDTTOx/rollback.sh`.
- 78 alte, generierte Test-JAR-Kopien (31,18 GiB) wurden platzsparend von C: nach `D:/BadlionBuildArchive/2026-11-13-rpc-test-copies` verschoben. `original-paths.json` dokumentiert ihre ursprünglichen Orte. Quellcode, Spielstände und Prüfprotokolle wurden dabei nicht gelöscht.

## Fortsetzung am 13.11.2026: Client 0.1.12 und Launcher 2.9.9

- Der 1.8.9-Client registriert sein SDL-Fenster unter der Windows-Klasse `LWJGL`. Der getrennte, stumme Spieltest bestätigt die sichtbare Klasse, die Übereinstimmung mit dem unveränderten Titans-Fensterfilter sowie Branding, Schrift, Rangbilder und Anzeigeeinstellungen. Das Auswählen oder Injizieren im Titans Client wurde nicht getestet; dessen Quellcode wurde nicht verändert.
- Der signierte Mod-Katalog Revision 10 ist aktiv. Nur die vier 1.8.9-Bundles verwenden Client 0.1.12; die anderen 27 Bundle-Einträge bleiben unverändert. Signatur und HTTPS-Dateiprüfung sind in `client-0.1.12-release.json` dokumentiert.
- Launcher 2.9.9 beschränkt API, Storage und Developer options einschließlich Suchtreffern und direkter Navigation auf aktuell bestätigte Admins. Ohne diese Bestätigung wird die geschützte Seite nicht aufgebaut.
- Der Launcher blendet verwaltete Modordner, Cache-Unterordner und JAR-Dateien unter Windows nach Updates und vor Spielstarts aus. Metadaten bleiben beschreibbar und Verzeichnisverknüpfungen werden nicht verfolgt. Lokal ausführbare Moddateien bleiben technisch zugänglich; das Windows-Attribut ist kein Kopierschutz.
- Launcher 2.9.9 ist über den HTTPS-Update-Kanal veröffentlicht. Neun gezielte Tests bestehen: Einstellungsnavigation/-suche, versteckte Dateien mit atomarem Austausch, tatsächlicher Paketwechsel sowie sechs Identitäts-/Rangprüfungen. Installer-Signatur und veröffentlichte Dateien sind geprüft; Nachweis: `launcher-2.9.9-release.json`. Auf diesem Rechner wurden 79 vorhandene Moddateien und 111 Verzeichnisse ausgeblendet. Bereits laufende Spiele verwenden weiterhin ihre beim Start geladenen Clientdateien.

## Fortsetzung am 13.11.2026: Client 0.1.11

- MLG Cobweb prüft vor dem Absprung zwei Wege zum anvisierten Landeblock und zeigt die Fallhöhe in Blöcken. **J** hält den Zielblock fest. Die gemeinsame Berechnung prüft Kollisionen, Platzierungsreichweite und ob der Spieler das Netz vor dem Boden berühren würde. Alle vier möglichen Ergebnisse sind im Physiktest abgedeckt.
- In 1.8.9 lädt Argentum die Rangbilder in den Glyphenatlas. Der Test reproduziert das fehlende Bild mit 0.1.10 und bestätigt für 0.1.11 alle sieben Rangbilder in drei Größen. Bestätigte Ränge und öffentliche Spielerprofile werden verarbeitet, bevor der optionale Premium-Bereich und der Cosmetics-Katalog geladen sind.
- Alle sieben JARs bestehen den stummen Starttest. In einer getrennten 26.3-Welt wurden der MLG-Hinweis bei 14 Blöcken, der Admin-Nametag und der Admin-Eintrag in TAB geprüft. Der Rang stammt aus Testdaten. Echte Multiplayer-Ränge wurden in dieser Abnahme nicht geprüft.
- Der signierte Update-Katalog Revision 9 ist aktiv. Sieben Client-Dateien und 31 Bundles wurden über HTTPS geprüft. Der Nachweis steht in `client-0.1.11-release.json`.

## Fortsetzung am 13.11.2026: Client 0.1.10

- Crosshair erweitert den vorhandenen Editor um Custom, Preset und Canvas. Neun Formen, Breite, Höhe, Abstand, Dicke, Farbe, Outline, Mittelpunkt und gespeicherte Presets sind eingebunden. F3-/F1-Sichtbarkeit, Ziel-Farben, Skalierung und die vorhandenen Bogen-/Angriffsanimationen ergänzen die Einstellungen. In 1.8.9 verwendet die Angriffsanimation den Armschwung.
- Particles bietet einen gemeinsamen Hit-Multiplier mit getrennten Critical-/Sharpness-Schaltern, eigene Partikel, Farbfilter, Glow und rote Blockfragmente beim Angriff. Bruchteile werden zufallsgewichtet statt dauerhaft aufgerundet. Einstellungen je Partikeltyp bleiben verfügbar.
- MLG Cobweb zeigt eine begrenzte Fallvorhersage anhand der Blockkollisionen und eine Landefläche. Grün setzt ein gehaltenes Spinnennetz, eine passende anvisierte Oberfläche und die Minecraft-Platzierungsreichweite voraus. Das Modul wird über seine eigene Modkarte aktiviert.
- Die Cosmetics-Spielerliste wird je Tick berechnet und im Bildaufbau wiederverwendet. Pylon verwendet bei fehlender eigener Vorgabe Raw Input. Das Hitbox-Modul bietet ein PvP-Preset mit Zielfarbe, I-Frame-Farbe und den bereits vorhandenen genauen 1.8.9-Auswahlboxen.
- CrashPatch registriert den roten Verbindungshinweis nicht mehr.
- Die fünf geänderten Module bestehen die Quellbuilds für alle sieben Versionen. Die finalen JARs bestehen stumme Start-, Branding-, Font- und Visual-Settings-Prüfungen. Der Partikeltest prüft zusätzlich 20.000 Stichproben bei Faktor 1,1. Die MLG-Prüfung deckt Boden, Wände, schmale Kanten und die Arbeitsgrenze ab.
- Im normalen 1.8.9-Menü wurden Formauswahl, Breitenänderung mit Vorschau, Canvas, Partikelschalter und das MLG-Modul geprüft. „Render Own Particles“ wurde gespeichert und anhand der Datei bestätigt. Ein Mehrspieler-FPS-Benchmark wurde nicht durchgeführt.
- Client 0.1.10 ist über den signierten Update-Katalog Revision 8 verfügbar. Alle sieben Client-Dateien und 31 Bundles wurden über HTTPS vollständig gehasht. Die Abschlussprüfung bestätigt die Ed25519-Signatur und verknüpft jedes Bundle mit der getesteten JAR. Der Nachweis steht in `client-0.1.10-release.json`.

## Fortsetzung am 13.11.2026: Client 0.1.9

- Die Schildbefestigung verwendet jetzt auch die native Zentrierung und Y-/Z-Spiegelung des ursprünglichen Adin-Itempfads. Das entfernt den großen seitlichen Versatz am leeren Arm. Für gehaltene Schilde ergänzt der 1.21.1-Adapter die vom nativen Spezialrenderer erwartete Spiegelung. Ein echtes Schild in einer der beiden Hände verdrängt das zusätzliche Arm-Cosmetic, wie im Adin-Original.
- Schildgröße und „Reset size“ verwenden die 81 Prozent des Adin-Referenzprofils. Individuell gespeicherte Größen bleiben erhalten. Der Regler kann Schilde in Einerschritten skalieren.
- Hüte verwenden wieder die ursprüngliche Adin-Position samt Rüstungsabstand. Jeder Hut hat zusätzlich getrennte X-/Y-/Z-Verschiebungen von −16 bis +16 Modellpixeln, sofortige Vorschau und Reset nur dieses Huts. Anlegen, Outfits und validierter Look-Transfer erhalten diese Werte.
- Dienstversion 16 mit `hatPositions` ist über HTTPS bestätigt. Der gezielte authentifizierte HTTP-Test prüft den Austausch mehrerer Hat-Positionen und weist unbekannte Hüte, falsche Typen, Nachkommastellen und Werte außerhalb der Grenzen zurück. Die lokale Dienstsuite besteht alle 55 Tests. Das Deployment prüft gezielt diesen HTTP-Test, da andere Entwicklungstests im Produktionscontainer fehlende Repository-Fixtures voraussetzen; diese wurden nicht als bestandene Containerprüfungen ausgegeben.
- Alle sieben PolyPlus-Quellbuilds bestehen. Beide Gson-Laufzeiten bestehen die Asset-/Geometrie-/Positionsprüfung. Das Release-Audit prüft die finalen JARs anhand ihrer SHA-256 und verlangt einen stummen Starttest mit Schriftauswahl pro Version.
- Ein längerer Starttest fand zusätzlich einen 30-Sekunden-Selbstwartefehler beim initialen Zurücksetzen des Cosmetics-Texturcaches. Der Reset wird nun über die vorhandene Spielthread-Warteschlange eingeplant. Die endgültige Freigabe verlangt in allen sieben Starttests dessen erfolgreiche Ausführung; die bisherigen Zwischenbuilds werden nicht aktiviert.
- Visuell in früheren 0.1.9-Builds geprüft: Schild am Spielerarm in einer isolierten 1.8.9-Welt, Schild und Hut in 26.3 sowie originale Modelle in der 1.21.1-Studiovorschau einschließlich Laufen, Schleichen und gehaltenem Schild beim Blocken. Der transparente 512×512-PNG-Export der Blockpose wurde geöffnet und geprüft (`oneclient-unified/build/releases/client-0.1.9/evidence/shield-block-1.21.1.png`). In der 1.8.9-Oberfläche wurden Achsenänderung, Reset, voneinander getrennte Hutwerte und Speichern mit Equip geprüft. Die gespeicherte JSON bestätigt die Werte. Ein angemeldeter Austausch zwischen echten Spielern bleibt ungeprüft.
- Der signierte Update-Katalog Revision 7 ist für Client 0.1.9 aktiv. Alle 31 Bundles und sieben Client-Dateien wurden vollständig über HTTPS geprüft. Die veröffentlichten JARs bestehen jeweils den stummen Starttest und den Schriftwechsel zwischen Badlion, Minecraft und Rubik. Signatur und SHA-256 stehen in `client-0.1.9-release.json`.

## Fortsetzung am 12.11.2026: Client 0.1.8

- Der signierte Update-Katalog Revision 6 ist mit sieben Clientdateien und 31 Bundles aktiv. Alle 38 Dateien wurden vollständig über HTTPS geprüft. Die Abschlussprüfung bestätigt Ed25519-Signatur, Prüfsummen und die Bindung der Pakete an die getesteten JARs. Nachweis steht in `client-0.1.8-release.json`.
- Die Cosmetics verwenden die übernommenen Adin-Modelle, Texturen und Bewegungen. Ergänzt sind zusätzliche Begleiter, Schmuck, Materialien, Pet-Tricks, Trails, Fußspuren, Auren, Schildeffekte, Sprays und das Fotostudio mit Posen, Rüstung, Kamera-Keyframes und PNG-Export.
- Die normale 1.8.9- und 26.3-Oberfläche zeigte die Cosmetics in der Einzelspielerwelt. In beiden Versionen wurden Sprays über K ausgewählt, als Blockvorschau angezeigt und platziert. Der 26.3-Test bestätigte außerdem ihr automatisches Verschwinden. Kurze Tastendrücke werden unmittelbar verarbeitet. Die 67 Tests des internen UI-Moduls einschließlich des neuen Tastatur-/Maus-Regressionsfalls bestehen.
- In 1.21.1 wurden gehaltene Schilde, Posen und ein Kamerapfad geprüft. Der Fotoexport enthielt zunächst nur den Hintergrund. Die Korrektur rendert den Export im passenden Renderabschnitt und liest das richtige Framebuffer-Ziel. Die fertige 512×512-Datei wurde visuell geprüft. Transparente Avatar-PNGs wurden in 1.8.9, 1.21.1 und 26.3 geprüft.
- Die 26.3-Rüstungsvorschau funktioniert auch vor dem Laden einer Welt. Studio-Rüstung und Posen bleiben auf die jeweilige Vorschau begrenzt. Im Hauptmenü steht die Minecraft-Version ohne sichtbares Fabric. Die Konfigurationsseitenleiste verwendet ebenfalls die Minecraft-Version.
- Alle sieben fertigen JARs bestehen die stummen, isolierten Starttests mit Prüfung des Clientbrands und der Namens-/TAB-Dekoration. Die Sichtprüfung sämtlicher Modelle und der angemeldete Austausch zwischen echten Accounts bleiben offen. Die Ränge im Starttest stammen aus einer lokalen synthetischen Fixture.

## Fortsetzung am 12.11.2026: Client 0.1.7

- Der wiederhergestellte Adin-Quellcode unter `C:/Users/TX/Desktop/adin-0.1` ist die Referenz für die Cosmetics. Die übernommenen Kataloge, Modelle, Texturen, Rangbilder und Schriften wurden mit dieser Quelle verglichen.
- Cosmetics öffnet direkt die Adin-/Titans-Garderobe. Die frühere Kollektionsauswahl, deren Websocket-Abonnement und externe Cape-/Emote-Fallbacks sind aus dem aktiven Ablauf entfernt. Die gemeinsame Render- und Spielervorschau-Schicht wird als Versionsadapter weiterverwendet; dies ist keine Behauptung, sämtliche alten Hilfsklassen physisch gelöscht zu haben.
- Hohe Hüte erhalten in der 1.8.9-Vorschau mehr Platz. Die normale Oberfläche zeigte die vollständige hohe Kopfbedeckung und die neue einzelne Cosmetics-Auswahl.
- Der tatsächliche Minecraft-Clientbrand lautet auf allen sieben Versionen `Badlion Client`. Nametags einschließlich des eigenen Namens und Rangbilder an Namen/TAB sind fest aktiviert; gespeicherte alte Aus-Schalter werden ignoriert. Das Ausblenden fremder Cosmetics oder des eigenen geteilten Looks schaltet Rangbilder nicht ab. Rangdaten werden weiterhin serverseitig bestätigt; die vorhandene Datenschutzfreigabe bleibt maßgeblich.
- Alle sieben PolyPlus- und PolyNametag-Quellbuilds sowie 28 Integrationsprüfungen bestehen. Die fertigen 0.1.7-JARs bestehen auf allen sieben Versionen den stummen, isolierten Laufzeittest mit echtem Brand-Aufruf und beiden nativen Namensdekorationen. Der Rang für diesen Test ist ausdrücklich eine lokale synthetische Fixture, keine bestätigte Online-Anmeldung. Die protokollierten SHA-256 stehen in `artifacts-latest.json`.
- Veröffentlichung abgeschlossen: Der signierte Mod-Katalog Revision 5 mit sieben Clientdateien und 31 Bundles ist auf dem vorhandenen Update-Kanal aktiv. Alle 38 Dateien wurden nach dem Upload vollständig über HTTPS gehasht. Die unabhängige Abschlussprüfung bestätigt Katalogbytes, Ed25519-Signatur, alle sieben Versionen und die Verknüpfung jedes Bundles mit dem tatsächlich getesteten 0.1.7-Client. Nachweis: `client-0.1.7-release.json`. Die bisherigen 31 Packs sind unter `oneclient-unified/build/releases/client-0.1.7/previous-packs` gesichert.
- Die vollständige Adin-Funktionsgleichheit bleibt offen: insbesondere Sprays, zusätzliche Premium-Welteffekte und das vollständige Fotostudio sind hiermit noch nicht umgesetzt. Der angemeldete Austausch zwischen verschiedenen Spielversionen wurde nicht als bestanden markiert.

## Fortsetzung am 11.11.2026

- Cloth-Capes: Original-Simulation mit 8x12 Punkten, festem Zeitschritt, begrenzten Spielerzuständen und eigener Studio-Zeit ist in die vorhandenen Anbauteile eingebunden. Vier Geometrie-/Simulationsprüfungen mit beiden Gson-Versionen und alle sieben PolyPlus-Builds bestehen (`cloth-assets-tests.log`, `cloth-comfort-matrix-build.log`). Bewegung/Rüstung/Cloth-Darstellung müssen weiter visuell geprüft werden.
- ToolGuard und AutoRespawn: einzeln einstellbar, standardmäßig aus; normale lokale Benutzungs-/Respawn-Aktionen, Hardcore-Ausnahme. Alle sieben Builds bestehen. Ein echter Haltbarkeits-/Todes-Test fehlt.
- Profile: Löschen verschiebt die vollständigen Dateien in wiederherstellbaren lokalen Speicher. Die vorhandene Profilseite bietet „Deleted“/„Restore“, Löschzeit, Symbol/Favorit und überschreibt keine Namenskollision. Ein zusätzlicher Regressionstest fand den fälschlichen Aufruf von Erstellungs-Listenern beim Wiederherstellen: Er setzte Adapterwerte des aktiven und des archivierten Profils zurück. Der Aufruf ist entfernt; der Test schlägt vor der Korrektur fehl (`profile-recovery-regression-before.log`) und besteht danach. Nun bestehen 38 Profil-, drei Wiederherstellungs- und acht Adaptertests (`profile-recovery-tests.log`). Die abschließenden sieben OneConfig-Builds bestehen (`profile-recovery-matrix-build.log`). Die normale UI-Abnahme fehlt.
- FreeLook: Kamera-Orbit per frei belegbarer Haltetaste im vorhandenen BehindYou-Modul; Spieler-Ausrichtung bleibt unberührt. Alte Perspektive wird wiederhergestellt; Menüs, Tod und Spieler-/Weltwechsel beenden den Orbit. Alle sieben Builds einschließlich Koexistenz-Erkennung bestehen (`freelook-matrix-build.log`). Bei zusätzlich installiertem FreeLook werden die neuen Orbit-Kontrollen ausgeblendet. PolyFullBright überlässt bei vorhandenem Gamma Utils diesem die Helligkeitssteuerung; auch diese sieben Builds bestehen (`fullbright-coexistence-build.log`).
- Social: Der bestehende Social-Dialog erhält einen Titans-Anbieter mit gegenseitigen Anfragen, freiwilliger Anwesenheit, Gruppen/Einladungen, ausdrücklich geteilter Multiplayer-Position und Materialvorschau vor Veröffentlichung. Accountwechsel verwerfen Daten/Aufträge. Die gemeinsamen Modelle und tatsächlichen isolierten Dienstabläufe bestehen mit beiden Gson-Versionen jeweils 53 Prüfungen (`social-protocol-tests.log`). Alle sieben Quellbuilds bestehen (`social-matrix-build.log`); angemeldete UI-/Mehrspieler-Abnahme fehlt. Teilen aus lokalen Welten und Übernahme geteilter Punkte in die lokale Navigation bleiben offen.
- Gesamte Integrationssuite: 27 Prüfungen bestehen (`integration-tests.log`).
- Die echten Fabric-JUnit-Mixin-Audits von BehindYou bestehen auf allen sieben Zielknoten, einschließlich 1.8.9 (`freelook-mixin-audit.log`, `freelook-mixin-matrix-audit.log`). Sie prüfen die Klassen-/Hook-Transformation ohne Spielfenster und ersetzen keinen Maus-/Kameratest im Spiel.
- Start-/UI-Test 26.3: Ein echter Sound-Warteschlangenfehler beim Ressourcenwechsel wurde gefunden. Die gezielte CrashPatch-Korrektur besteht Quellbuild und erneuten stummen Start mit Blaze-Renderer, ohne kritische Diagnose oder Crashreport (`sound-race-build.log`, `ui-26.3-runtime-fixed.log`). Getestete SHA-256: `8d2d33e147e64f160b5fcca95bf4d0873fa109d17d756ee3c3778ffd12cbc1be`. Das ist keine allgemeine Garantie gegen jeden Soundfehler.
- Normale 26.3-Oberfläche beobachtet: Badlion-Menü/Benutzerlogo, Titans-Garderobe, Royal Crown 2 am Kopf, Golden-Beta-Cape am Rücken und Cloth-Schalter aus/an. Nutzer wählte die Datenschutz-/Nutzungsbedingungen selbst. Escape beendete danach die UI-Steuerung; weitere UI-Eingaben wurden unterlassen. Keine echte Anmeldung und keine Online-Spielabnahme.
- Laufzeittest-Classpath verwendet die höchste passende ASM-Version statt doppelter zwischengespeicherter Versionen. Native Blaze-Abgabe und erzeugte Crashreports fließen jetzt in die Startbewertung ein; ältere negative Renderer-Ergebnisse ohne Blaze-Erkennung sind keine verlässliche UI-Abnahme.
- Die Provenienzdatei `README.txt` der Wardrobe wird beim Packen nach META-INF verschoben, damit Minecraft keine Ressource mit ungültigem Großbuchstabenpfad erhält. Lizenz und Referenz bleiben erhalten.
- Die 26.3-spezifische Sound-Korrektur wird beim Ressourcenbau ausdrücklich versionsabhängig registriert. CrashPatch besteht den vollständigen Sieben-Versionen-Build (`sound-race-matrix-build.log`); die Mixin-Konfigurationen sind gültiges JSON. Die älteren Versionen registrieren diesen 26.3-Hook nicht.

## Implementiert und bisher geprüft

- Gemeinsamer Java-17-Dienstkern: HTTPS/Loopback, begrenzte Antworten und Zeitlimits, Microsoft-/Mojang-Challenge-Beweis, keine Weiterleitungen, UUID-Bindung und Wiederholungssteuerung. Beide verwendeten Gson-Versionen bestehen die echten HTTP-Protokolltests gegen den isolierten Referenzdienst.
- Gemeinsame Ränge und begrenzte Premium-Berechtigungsdauer; Offline-Caches dienen nur der Anzeige. Die prozessübergreifende Session-Beweissperre für Launcher/PolyPlus/Titans besteht einen echten Rust-/Java-Konkurrenztest in beiden Richtungen (`cross-language-proof-tests.log`). Der normale Minecraft-Serverlogin ist ebenfalls eingebunden; 18 Lebenszyklustests einschließlich Abbruch während laufender Mojang-Anfrage bestehen (`game-login-coordination-tests.log`). Diese isolierten Unit-Tests starten keinen Spielclient.
- Launcher: originale Rang-Icons in Header, Accountauswahl und Accountseite, Ablaufanzeige sowie getrennte Online-Freigabe. Der normale UI-Test zeigte alle sieben Icons und korrekt als unbestätigt markierte Cache-Daten. Er fand außerdem einen Fehler im bestehenden Offline-Account-Fallback. Der korrigierte Präsentationspfad besteht Rust-Check, Regressionstest und EXE-Build (`launcher-build-3.log`). Der erneute UI-Test bestätigt Rangfarben, Icons und Markierung des aktiven Accounts; die vollständige Wechsel-/Ablauf-Abnahme fehlt weiterhin, da Escape die Steuerung erneut stoppte. Es wurden ausschließlich künstliche Offline-Accounts verwendet.
- In der bestehenden Cosmetics-Seite: ausschließlich die Adin-/Titans-Garderobe mit Suche, privater Spielervorschau, Anlegen, Favoriten, Zufallsauswahl, lokalen Outfits, Rückgängig sowie validiertem Look-Import/-Export. Änderungen der Vorschau werden erst durch „Equip“ angelegt.
- In der vorhandenen Cosmetic-Render-Schicht: Hüte mit Rüstungsabstand, 23 animierte Begleiter mit Größen-/Seiten-/Positionskontrollen sowie 42 Flügeldesigns. Farben und transparente Geometrie bleiben erhalten. Keine zusätzliche Player-Render-Schicht.
- Animierte Capes einschließlich Original-/Set-Artwork, private Vorschau, Farbübernahme und lokale FPS-Steuerung. Gemeinsame CPU-Frame-Decodierung läuft begrenzt im Hintergrund; persistente GPU-Texturen verwenden die vorhandenen Versionsadapter. Cloth-Ergänzung siehe aktuellen Fortsetzungsstand oben.
- Asset-/Datenprüfungen bestehen mit Gson 2.13.2 und 2.2.4: 508 Katalogeinträge, inzwischen 1.422 PNG-Dateien, 221 OBJ-Modelle, 92 Begleiterposen, 126 Flügelframes, 120 kanonische Cape-Frames und 76 Shield-Designs. Das ersetzt keine visuelle Spielabnahme.
- Animierte Shield-Designs und Arm-Schild bei leerer Nebenhand sind in die vorhandene Render-Schicht eingebunden und damit in der Ego-Perspektive ausgeblendet. Emotes verwenden das vorhandene Auswahlrad und dieselben Pose-Hooks. Die Matrix einschließlich Session-, Premium-, Hologramm-, Farb-, Outfit- und Qualitätsänderungen besteht alle sieben Versionen (`client-matrix-build.log`). Schwert-/Bogen-Ergänzungen siehe unten; native Hand-/Spielabnahme bleibt offen.
- EvergreenHUD: kombinierte Watermark mit dem Benutzerlogo und wiederverwendetem Skin-Kopf, Block-/Himmelslicht, einstellbare Vorrats-/Inventarwarnungen sowie Sammelziel/Prozent/Fortschrittsbalken bestehen alle sieben Builds. Modul-/Tastenlisten lesen bestehende OneConfig-Schalter und Belegungen und bestehen ebenfalls alle sieben Builds (`hud-matrix-build.log`). Die normale HUD-UI-Abnahme fehlt noch.
- Authentifizierte Premium-Dashboards sind an aktuelle Account-Bestätigung gebunden. Besitz, angenommene Leihgaben und deren Ablauf werden berücksichtigt; Import und Offline-Cache erteilen keine Freigaben. Die Daten-/Besitztests bestehen mit beiden Gson-Versionen. Die Vorschau hat einen eigenen pausierbaren Zeitgeber und 50-ms-Schritte; alle sieben Clientbuilds bestehen. Das ist noch kein visueller Studio-Test.
- Hologramme: Original-Titans-Markup, HEX-/mehrfarbige Gradients und Formate werden gemeinsam validiert; beide Gson-Umgebungen bestehen die Original-Testfälle. Native Nameplate-Adapter und Editor mit Vorlagen über Outfits bestehen alle sieben Builds. Vier Farbeffekte sind auswählbar, Inline-Farben haben Vorrang. Die 1.8.9-JAR mit diesen Hooks und den neuen HUDs besteht den stummen Start-/Renderer-Test; die tatsächliche Label-Darstellung bleibt zu prüfen.
- Sechs Cosmetic-Farbkontrollen mit gemeinsamer Palette, Outfit-Wechsel per frei belegbarer Taste und Qualitätsbudget (nächste Spieler, Entfernung, Animationsrate) sind eingebunden und bestehen alle sieben Builds. Neue Presets/Importe durchlaufen strikte Farb-/Premium-Datenvalidierung vor UI und Renderer. Die Spielabnahme bleibt offen.
- Schwert-/Bogenmodelle: 221 OBJ-Modelle, 1.422 PNG-Dateien und 113 Item-/Zieh-/Animationszustände mit kanonischen Inventargrenzen bestehen die Datenprüfung mit beiden Gson-Versionen (`assets-test-latest.log`). Native Item-Adapter, Materialwahl, Bow-Pull und Entwurfsvorschau bestehen alle sieben Builds (`item-matrix-build.log`). Native Handtransformationen sowie echte Stack-Daten und Benutzung bleiben erhalten; der 26.3-Schimmer verwendet dessen eigenen kombinierten Renderer. Die visuelle Abnahme steht aus.
- Das vorhandene PolyFullBright-Modul wird für die explizit verlangte Komfortfunktion auch auf den sechs modernen Zielversionen integriert. Alle sieben Quellbuilds bestehen (`fullbright-matrix-build.log`); moderne neue Einstellungen sind standardmäßig aus, Legacy-Vorauswahl und gespeicherte Werte bleiben erhalten. Die Quellmodulzahlen steigen dort um eins. Die letzte vollständige Zusammenführung enthält auch die aktuellen Cloth-/Komfort-/Profil-/Social-/FreeLook-Ergänzungen.

## Bestätigte Grundlagen

- Ziel: Rust 1.97/Freya, bestehende Microsoft-Accountverwaltung, RequestClient, PolyPlus und eine zusammengeführte Client-JAR pro Minecraft-Version.
- Matrix aus `oneclient-unified/config/versions.json`: 1.8.9/Ornithe, 1.21.1, 1.21.10, 1.21.11, 26.1.2 (Quellknoten 26.1), 26.2 und 26.3/Fabric. Die bisherigen Laufzeitprofile verwenden Java 21 für 1.21.x und Java 25 für Legacy/26.x.
- Referenz: Titans 1.10.0+builder, ausschließlich Minecraft 26.2/Fabric, Java 25, 651 Java-Dateien einschließlich der ausgeschlossenen Automatisierungs- und Kampfmodule.
- Keine AGENTS.md im Ziel oder dessen Eltern gefunden. Die Referenz-AGENTS.md schreibt stumme Minecraft-Teststarts und getrennte Profile vor.
- EvergreenHUD besitzt FPS, gemessenen Ping, Position/Dimensionsumrechnung, Geschwindigkeit, Trankeffekte, Rüstung, Item-/Inventaranzeigen und weitere HUD-Bausteine. OneConfig/VanillaHUD besitzen bereits Editor, Positionierung und Migrationen. Diese werden erweitert.
- PolyPlus besitzt bereits Cosmetics, animierte Modelle, Emotes, Outfits, Vorschau, Freunde, Gruppen und Datenschutz. Titans-Kataloge und Dienstaktionen benötigen passende Ergänzungen an diesen Systemen.
- Die Referenz-Cosmetic-Kataloge, Modelle und Texturen sowie Dienstquellen/Tests wurden mit ihrer CC0-Lizenz nach `integrations/titans` kopiert. Die Referenz und ihre installierte Lunar-Version bleiben unverändert.

## Dienst und Identität

Die anfängliche HTTPS-Abfrage bestätigte Dienstversion 12; die additive Aktualisierung auf Version 13 ist inzwischen installiert und unten dokumentiert. Capabilities umfassen unter anderem wardrobe, premium, inlineHolograms, seasonalCosmetics, community und jetzt accountState.

Ränge: `user`, `insider`, `mod`, `srmod`, `admin`, `twitch`, `youtube`. Premium wird vom Dienst für Insider/Team oder eine gesonderte gültige Premium-Zeit entschieden. PolyPlus-Berechtigungen bleiben ein eigenständiges System.

Dienstversion 13 wurde nach der einmaligen verdeckten Terminal-Anmeldung am 10.11.2026 installiert. Sie ergänzt eine authentifizierte Account-Abfrage ohne Veröffentlichung eines Looks sowie eine begrenzte öffentliche Premium-Gültigkeit. 54 Diensttests, fünf Installer-Tests und die isolierte Prüfung im echten Dienst-Image bestehen. Das Paket `integrations/titans/deploy/account-state` verändert ausschließlich `server.mjs` und `premium.mjs` und prüft vorherige Dateihashes. Die unabhängige HTTPS-Abnahme bestätigt Version 13, Capability `accountState` und 401 ohne Anmeldung (`service-live-verification.json`). Zurücksetzen: `bash /root/titans-before-account-state-20261110-174912/rollback.sh`. Nur der Cosmetics-Container wurde neu erstellt; Daten, Zertifikate und Bot-Konfiguration wurden nicht ersetzt. Der Rücksetzweg ist vorbereitet und prüft spätere Quelländerungen; eine Rücksetzung des laufenden Dienstes wurde nicht ausgeführt. Echte Online-Abnahmen mit Minecraft-Accounts stehen noch aus.

Mojang-Beweise müssen pro UUID zwischen Launcher, PolyPlus und Titans koordiniert werden. Minecraft-Zugangstoken werden ausschließlich an den offiziellen Mojang-Sessiondienst übergeben; der Titans-Dienst erhält nur den verifizierten Challenge-Beweis. Kein administrativer Schlüssel gehört in Launcher oder Client.

## Laufende Umsetzung

1. Vollständige Funktionsbestandsliste mit Quellbelegen und getrenntem Implementierungs-/Prüfstatus.
2. Gemeinsame Rang-/Account-Verträge, Dienstergänzung, Session-Koordination und Launcher-Rangoberflächen.
3. Gemeinsamer Java-Dienstkern, stabile Kataloge und versionsabhängige Adapter innerhalb der bestehenden Clientmodule.
4. HUD-/Cosmetics-/Community-/Komfortergänzungen in den vorhandenen Menüs.
5. Builds aller sieben Versionen, normale UI-Prüfungen in stummen Testinstanzen, versionsübergreifender Austausch und Artefaktübersicht.

Neue Funktionen sind erst nach der jeweiligen Implementierung und Prüfung als abgeschlossen zu markieren. Ein reiner Quellfund, kopierte Assets oder ein erfolgreicher Build ersetzen keinen UI-/Spieltest. Online-Abnahmen und große Teile von Sprays, Premium-Effekten, Community, Studio, JSON-/Teil-Configs, Wegpunkten und Inventar-Komfortfunktionen stehen noch aus. Die Dienstbereitstellung ist erfolgt; sie ersetzt diese Abnahmen nicht.
