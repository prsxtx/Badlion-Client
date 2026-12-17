# Aktuelle Client-Artefakte

## Client 0.1.56 und Launcher 2.9.20

Client 0.1.56 ist mit Katalog Revision 52 veröffentlicht. Alle sieben JARs,
31 Versionspakete, sieben Delta-Dateien, die signierte Rückfallliste 0.1.55,
der Katalog und die zugehörigen Quellen bestehen die vollständige HTTPS-Prüfung.
Alle sieben exakten Client-Dateien bestehen isolierte Starttests; native
Menüprüfungen und der lokale F5-Vergleich betreffen 26.2. Multiplayer und
Controller sind nicht vollständig praktisch abgenommen; Replay bleibt in Arbeit.

Die aktuellen Dateien liegen unter `D:\Badlion-Builds\0.1.56`, der geprüfte
Rollback unter `D:\Badlion-Builds\0.1.55`. Der Launcher 2.9.20 ist ebenfalls
veröffentlicht, mit geprüfter Installer-Signatur und übereinstimmendem Build-Binary.
Die Bereinigung erhält beide Releases, Quellen, Test-Abhängigkeiten und Nachweise.

Prüfbelege: [Client](client-0.1.56-release.json),
[Launcher](launcher-2.9.20-release.json),
[öffentliche Abschlussprüfung](expansion-60-public-verification.json).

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

## Rollback-Version 0.1.47 und Launcher 2.9.19

In Minecraft 1.8.9 hat aktiviertes KeepSprint jetzt Vorrang vor **PolySprint → Vanilla Combat Movement**. Bestätigte Admins und Owner können **KeepSprint → Enabled** direkt verwenden. Der Vanilla-Schalter kann eingeschaltet bleiben und steuert weiterhin den Sprung-Cooldown.

Die beiden neuen nativen Spielprüfungen für Admin und Owner bestätigen aktiviertes und deaktiviertes KeepSprint mit beiden Vanilla-Einstellungen, normalen Zielrückstoß, Fake FOV, Kontofreigabe und das Verhalten bei geteiltem Weltstatus sowie ohne integrierten Server. Jede Prüfung erfasst zusätzlich 600 F5-Frames. Der Multiplayer-Zustand und die Kontobestätigung stammen aus isolierten Fixtures. Die sechs übrigen Spielversionen behalten ihre verifizierten Dateien aus 0.1.46. Der signierte Katalog (Revision 43) und alle 38 referenzierten Dateien sind über HTTPS geprüft. Details stehen in `client-0.1.47-release.json`.

## Frühere Version 0.1.46

Der Eintrag **Credits** ist aus der Seitenleiste des Mod-Menüs entfernt. Die gemeinsame Registrierung der eingebauten Seiten enthält jetzt Mods, Profiles, Keybinds, Themes, Preferences und Changelog. Die Erweiterungen für Screenshots und Cosmetics verwenden weiterhin dieselbe Seitenschnittstelle.

Alle sieben Spielversionen enthalten dieselbe neu kompilierte Navigationsklasse. Die Änderung ist auf diese Klasse und die Versionskennung begrenzt. Die sieben isolierten nativen Spieltests bestanden erneut. Der signierte Katalog (Revision 42) und alle 38 Dateien sind über HTTPS geprüft. Die Freigabe steht in `client-0.1.46-release.json`.

## Frühere Version 0.1.45

Alle elf Ränge verwenden die vom Nutzer bereitgestellten PNGs aus `C:\Users\TX\Pictures\blc`. Version 0.1.45 ersetzt auch die sieben älteren Bilder für User, Insider, Mod, SrMod, Admin, Twitch und YouTube in sämtlichen Spielversionen. Beta, Owner, VIP und Insider+ waren bereits in 0.1.44 aktuell. User bleibt der Standardrang mit `badlion_user.png`.

Die elf PNGs stimmen in allen sieben Release-JARs bytegenau mit den Originalen überein. Die komprimierten Launcher-Assets in 2.9.19 enthalten bereits die Original-Prüfsummen aller elf Icons. Das Update ändert ausschließlich sieben PNG-Ressourcen und die Client-Versionskennung; die Klassen bleiben gleich. Die sieben nativen Spieltests mit Rangtexturen, TAB-/Nametag-Schriften und F5 bestanden erneut. Der signierte Katalog (Revision 41) und seine 38 Dateien sind über HTTPS geprüft. Details stehen in `client-0.1.45-release.json` und `rank-icons-0.1.45.md`.

## Frühere Version 0.1.44

Alle sieben Spielversionen enthalten jetzt elf Ränge, einschließlich Beta, VIP, Insider+ und Owner. TAB und Nametags verwenden die zugehörigen Symbole, Namen und Farben. Der Legacy-Schriftpfad berücksichtigt elf statt sieben Abzeichen pro Schriftgröße.

Owner verwendet dieselbe zentrale Freigabe wie Admin. Sie gilt für die Admin-Funktionen und die privaten Cosmetics. Premium und die zugehörigen Rollenprüfungen auf dem vServer berücksichtigen Owner ebenfalls. Abgelaufene Ränge, veraltete Bestätigungen oder abweichende Kontodaten geben keine Admin-Rechte frei.

Die sieben isolierten nativen Spieltests bestätigen alle elf Rangtexturen, TAB-/Nametag-Schriftpfade bei 4, 8 und 16 Pixeln, Owner-/Admin-Freigaben und die bisherigen Funktionsprüfungen mit jeweils 600 F5-Frames. Multiplayer-Zustand und Kontobestätigungen stammen aus Test-Fixtures. Serverseitig bestanden zusätzlich HTTP-Tests für alle elf Ränge, Kontorechte, Premium, private Auswahl, Bildabruf, fremde Looks und Rangablauf. Der signierte Katalog (Revision 40) und alle 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.44-release.json` und `rank-owner-0.1.44.md`.

Launcher 2.9.19 zeigt alle elf Badlion-Ränge mit Namen, Farbe und Symbol im Kontowechsel, im Kontrollzentrum und in den Kontoeinstellungen. Beta, VIP, Insider+ und Owner verwenden dieselben IDs wie der Rangdienst und der Discord-Befehl `/rang`. Acht Prüfungen bestätigen Rangdaten, Ablaufzeiten und Kontobindung. Die native Darstellungsprüfung bestätigt alle elf Abzeichen sowie den gespeicherten Zustand von Insider+. Installer-Signatur, enthaltener EXE-Build und öffentliche Downloads sind geprüft. Details stehen in `launcher-2.9.19-release.json`.

## Frühere Version 0.1.43

Bestätigte Admins erhalten zusätzliche Reach- und Velocity-Filter, Hold-/Toggle-Tasten, Status-, Distanz- und Impulsanzeigen sowie bis zu 32 lokale Einstellungsprofile. Reach bietet Waffen-, Sprint-, Bewegungs-, Zieltyp-, Team- und Freundesfilter. Velocity ergänzt einzelne Waffen, Boden-/Luftbedingungen, einen Mindestimpuls und eigene Prozentwerte für Explosionen. Neue Filter und Anzeigen sind zunächst ausgeschaltet.

Reach Combo Mode startet nach einer Schadensmeldung für ein gerade angegriffenes Ziel und erneuert das Zeitfenster bei weiteren bestätigten Treffern. Die Dauer ist von 100 bis 3000 ms einstellbar und beträgt zunächst 750 ms. Neuere Versionen prüfen die Angreifer-ID. Auf 1.8.9 ist nur die Zuordnung eines Hurt-Ereignisses zum kürzlich angegriffenen Ziel möglich; gleichzeitige fremde Treffer sind dabei nicht sicher unterscheidbar. Bedienung und Grenzen stehen in `admin-combat-options.md`.

Alle sieben Versionen bestanden die isolierten nativen Prüfungen für Combo, Tasten, Filter, Bewegungs- und Explosionspakete, Profile und Kontofreigabe sowie die bisherigen Combat-, F5- und Cosmetics-Prüfungen mit jeweils 600 erfassten Frames. Der Multiplayer-Zustand wurde im Test gesetzt. Der signierte Katalog (Revision 39) und seine 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.43-release.json`.

## Frühere Version 0.1.42

Unter **PolyPlus → Admin Combat** verwenden Reach und Through Blocks im Multiplayer den normalen Angriffspfad des Clients. No Hit Delay setzt beim nächsten Klick den lokalen Fehlschlagtimer zurück. Velocity verarbeitet eingehende Bewegungs- und Explosionspakete mit den gewählten Prozentwerten und den Filtern Weapons, Only Clicking und Only Target. Alle Funktionen benötigen eine aktuelle Admin-Bestätigung.

Die sieben nativen Spieltests bestanden mit echten Paket-Handlern und einem im Test gesetzten Multiplayer-Zustand. Geprüft wurden Angriffsziel, Reichweite, Blocksicht, Eingabefilter, Prozentwerte und Kontofreigabe. Die F5-, Skin-Layers- und bisherigen lokalen Combat-Prüfungen bestanden ebenfalls. Der Server prüft eingehende Treffer weiterhin selbst. Der signierte Katalog (Revision 38) und seine 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.42-release.json`.

## Frühere Version 0.1.41

Minecraft 1.8.9 verwendet für KeepSprint wieder dieselben drei kompilierten Klassen wie Client 0.1.37. Bestätigte Admins aktivieren **KeepSprint → Enabled** und schalten **PolySprint → Vanilla Combat Movement** aus. Damit steht das damalige Verhalten auch im Multiplayer zur Verfügung.

Der Referenztest bestand mit 0.1.37 und der neue F5-Spieltest mit 0.1.41. Die Prüfungen simulierten geteilten Weltstatus und einen fehlenden integrierten Server. Die Admin-Freigabe wurde im isolierten Test gesetzt. Der signierte Katalog (Revision 37) und seine 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.41-release.json`.

## Frühere Version 0.1.40

In Minecraft 1.8.9 steuert **KeepSprint → Enabled** das Sprintverhalten nach einem Treffer in privaten Einzelspielerwelten. Die Funktion braucht eine aktuelle Admin-Bestätigung. **Vanilla Combat Movement** steuert dort weiterhin den Sprung-Cooldown.

Der lokale Spieltest reproduzierte den Fehler mit 0.1.37 und bestätigte die Korrektur mit 0.1.40. Er prüfte zusätzlich die normalen Treffereffekte bei geteiltem Weltstatus, fehlendem lokalem Server und fehlender Admin-Freigabe. Der signierte Katalog (Revision 36) referenziert für die sechs anderen Versionen die Dateien aus 0.1.37. Details stehen in `client-0.1.40-release.json`.

## Frühere Version 0.1.37

Bestätigte Admins können in privaten Einzelspielerwelten Reach mit Through Blocks, No Hit Delay und Velocity nutzen. Velocity bietet die zuschaltbaren Filter Weapons, Only Clicking und Only Target. In Minecraft 1.8.9 ergänzt Eagle die Option Look Down ab 45°. Die Garderobe bietet unter **Equipped** einen **Unequip**-Button je ausgerüstetem Teil.

Alle sieben Release-JARs haben die gezielten isolierten Spieltests bestanden. Die Signatur von Katalogrevision 35 und alle 38 veröffentlichten Dateien wurden über HTTPS geprüft. Die SHA-256-Prüfsummen stehen in `client-0.1.37-release.json`.

## Frühere Version 0.1.35

In der Garderobe legt **Unequip** das ausgerüstete Teil der ausgewählten Kategorie ab. Die übrige Ausrüstung und eine abweichende Vorschau bleiben erhalten. Der Client sperrt die zusätzlichen 3D Skin Layers für jedes Konto und verwendet die normalen Minecraft-Skin-Schichten.

Alle sieben Minecraft-Versionen bestanden die isolierten Prüfungen für einzelnes Ablegen, Kontowechsel, 3D-Skin-Renderpfade und F5. Auf 26.2 und 26.3 lief der Test zusätzlich mit WaveyCapes. Die Tests verwendeten lokale Konten und Rollen-Fixtures. Der signierte Katalog (Revision 34) und seine 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.35-release.json`.

## Frühere Version 0.1.34

Client 0.1.34 aktiviert in Minecraft 1.8.9 standardmäßig **Vanilla Combat Movement** unter **PolySprint**. Der normale Sprung-Cooldown und die normale Sprint-Abbremsung nach einem Treffer gelten mit dieser Einstellung für jedes Konto. KeepSprint und NoJumpDelay greifen nur bei bestätigten Admins, die den Schalter ausschalten.

Im lokalen Spieltest hatten beide Kontotypen denselben Sprung-Cooldown und dieselbe Bewegung nach einem Treffer. Der eingehende Rückstoß war bei identischem Treffer gleich. Der signierte Katalog (Revision 33) und seine 38 Dateien wurden über HTTPS geprüft. Die restlichen Versionen beziehen ihre geprüften Dateien aus 0.1.33. Details stehen in `client-0.1.34-release.json`.

## Frühere Version 0.1.33

Client 0.1.33 fragt nahe Spieler unabhängig vom Darstellungsbudget beim Cosmetics-Dienst ab. Das Budget berücksichtigt anschließend Spieler mit einem sichtbaren Look. Der lokale Cape-Renderer behält die registrierte Textur beim Wechsel der Animationsrate. In der Welt verwenden gebündelte Capes bei automatischer oder niedriger Qualität einen 512 × 256 großen Texturatlas. Die fünf neueren Minecraft-Versionen übergeben einfache Anbauteile direkt mit der vorbereiteten Pose an den Renderer.

Alle sieben Versionen bestanden den lokalen F5-Test. Der Test mit mehreren Spielern ohne Cosmetics reproduzierte den Fehler auf 26.2 mit 0.1.32 und bestand mit 0.1.33 auf allen fünf neueren Versionen. Auf 26.2 und 26.3 lief er zusätzlich mit WaveyCapes. Im separaten F5-Vergleich auf 26.2 sanken die Frames über 20 ms von 146 auf 107 von jeweils 600. Der signierte Katalog (Revision 32) und seine 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.33-release.json`.

## Frühere Version 0.1.32

Client 0.1.32 übergibt WaveyCapes die Cape-Textur aus dem Renderzustand. Der frühere Abruf von der Spielfigur konnte das ursprüngliche Cape liefern. Der Spieltest ruft jetzt den Renderer von WaveyCapes für die eigene und eine fremde Spielfigur auf. Der Fehler wurde auf 26.2 mit 0.1.31 reproduziert. Die Korrektur bestand auf 26.2 und 26.3 mit WaveyCapes 1.11.3 sowie in den regulären F5-Tests auf 1.21.10, 1.21.11 und 26.1.2. 1.8.9 und 1.21.1 verwenden die geprüften Dateien aus 0.1.31. Der signierte Katalog (Revision 31) und seine 38 Dateien wurden über HTTPS verifiziert. Details stehen in `client-0.1.32-release.json`.

## Frühere Version 0.1.31

Client 0.1.31 übernimmt Adins Ablauf für Cosmetics. Die fünf Versionen ab Minecraft 1.21.10 ordnen Cape und Anbauteile beim Erstellen des Renderzustands direkt ihrer Spielfigur zu. Alle sieben Client-Versionen berücksichtigen beim Laden fremder Looks auch Spieler in der Nähe ohne Eintrag in der Spielerliste.

Alle sieben Versionen bestanden die lokalen F5- und Staff-Cosmetics-Tests. In den fünf neueren Versionen wurde zusätzlich der Wechsel zwischen dem eigenen Look und einem fremden Cape samt Hut sowie das Entfernen eines zurückgezogenen Looks geprüft. Auf 26.2 lief dieser Test mit WaveyCapes 1.11.3. Im separaten F5-Vergleich auf 26.2 lagen 227 von 600 Frames über 20 ms, zuvor waren es 246. Der langsamste Prozentbereich schwankte weiterhin. Der signierte Katalog (Revision 30) und seine 38 Dateien wurden über HTTPS verifiziert. Details stehen in `client-0.1.31-release.json`.

## Frühere Version 0.1.30

Client 0.1.30 vermeidet den doppelten Erst-Upload von Cape-Texturen, kopiert HD-Pixel blockweise und verteilt große Textur-Uploads über mehrere Frames. Während neue Animationsbilder dekodiert werden, rendert der Client das zuletzt hochgeladene Bild weiter. In der lokalen 26.2-Szene mit mehreren Cosmetics sank p95 für die HD-Texturkopie von 6,44 auf 0,19 ms. Im Vergleich liefen 103 statt 146 von 600 Frames länger als 20 ms. Alle sieben Versionen bestanden die nativen F5- und Staff-Cosmetics-Tests. Der signierte Katalog (Revision 29) und seine 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.30-release.json`.

## Frühere Version 0.1.29

Client 0.1.29 behebt die doppelten Präfixe und Dateiendungen in den registrierten Cape- und Skin-Texturpfaden von 1.21.10, 1.21.11, 26.1.2, 26.2 und 26.3. Die sechs angefragten Minecraft-Versionen bestanden den nativen Cape- und Staff-Cosmetics-Test. Auf 26.2 wurde der Fehler zusätzlich mit WaveyCapes 1.11.3 reproduziert und die Korrektur im selben Szenario geprüft. 1.21.1 bestand mit 0.1.28. Die Pakete für 1.8.9 und 1.21.1 referenzieren weiterhin die unveränderten JARs aus 0.1.28. Der signierte Katalog (Revision 28) und seine 38 Dateien wurden über HTTPS geprüft. Details stehen in `client-0.1.29-release.json`.

Launcher 2.9.18 ergänzt **Import options.txt** unter Einstellungen → Spiel für bestätigte Admins. Der Launcher sichert die bisherige Datei und lädt das importierte Profil beim nächsten Start der gewählten Version. Änderungen im Spiel bleiben dem Profil zugeordnet. Die Spieltests, die Installersignatur und der öffentliche Download sind geprüft. Details stehen in `launcher-2.9.18-release.json`.

## Frühere Version 0.1.28

Revision 27 ergänzt Eagle und KeepSprint für Badlion 1.8.9 als eigene Module ohne Sativa-Abhängigkeit. Eagle bietet die getrennten Einstellungen Block Check und Sneak Press. Beide Module sind standardmäßig aus und für bestätigte Admins freigegeben. Die nativen Tests bestanden mit und ohne Sativa sowie auf allen sieben unterstützten Minecraft-Versionen. Der signierte Katalog mit sieben Clients und 31 Paketen wurde über HTTPS geprüft. Details stehen in `eagle-and-keepsprint.md` und `client-0.1.28-release.json`.

Launcher 2.9.17 zeigt die vorhandene Sativa-Datei unter Mods → Lokal in Badlion 1.8.9. Dort können bestätigte Admins die Datei für den nächsten Spielstart aktivieren oder deaktivieren. Details stehen in `local-sativa-toggle.md` und `launcher-2.9.17-release.json`.

## Frühere Version 0.1.27

Revision 26 ergänzt die private Foto-/Art-Sammlung: 52 Motive mit jeweils Foto-Cape, Art-Cape, Foto-Schild und Art-Schild, insgesamt 208 Einträge. Nur bestätigte Admins und SrMods können diese Sammlung auswählen und die Motive im Spiel sehen. Die Bilddateien werden vom geschützten Cosmetics-Dienst v19 ausgeliefert und sind nicht im öffentlichen Client enthalten.

Alle sieben Minecraft-Versionen bestanden die nativen Rollen-, GPU-, Ablauf-, Kontowechsel- und Cache-Sperrprüfungen. Die bisherigen Admin-Funktionen und Mouse Tweaks bestanden weiterhin; auch die Sativa-Brücke in 1.8.9 ist geprüft. 65 lokale Diensttests, die HTTP-Prüfungen mit modernem und altem Gson sowie 28 Prüfungen im Servercontainer bestanden. Die sieben Clients und 31 Pakete sind über HTTPS verifiziert und veröffentlicht. Details stehen in `private-photo-cosmetics.md` und `client-0.1.27-release.json`.

## Frühere Version 0.1.26

Revision 24 enthält Mouse Tweaks für alle sieben Minecraft-Versionen. NoJumpDelay und die normale Sichtbarkeit schleichender Mitspieler-Nametags sind ausschließlich für frisch bestätigte Admin-Konten aktiv. Der Launcher zeigt Admins bei jeder Version den Reiter Mods für passende lokale JAR-Dateien; diese bleiben dem jeweiligen Versionsprofil zugeordnet und werden nicht in dessen Cloud-Snapshot aufgenommen.

Alle sieben Versionen bestanden die nativen Inventar-, Sprung-, Sneak-Nametag-, Cape-, Schrift- und UUID-Wechseltests. Normale Konten, falsche Identitäten und abgelaufene oder veraltete Admin-Bestätigungen wurden gesperrt. In 1.8.9 bestand derselbe Ablauf zusätzlich mit aktiver Sativa-Brücke. Die sieben Clients und 31 Pakete sind über HTTPS verifiziert. Auch Installer, Signatur und aktiver Launcher-Feed sind geprüft. Details stehen in `admin-features-and-mouse-tweaks.md`, `client-0.1.26-release.json` und `launcher-2.9.16-release.json`.

## Frühere Version 0.1.25

Revision 23 entfernt den Wiederholungs-Cooldown beim Springen für die eigene Spielfigur in allen sieben Minecraft-Versionen. NoJumpDelay ist dauerhaft für alle Konten aktiv. Die normalen Sprungvoraussetzungen und die Sprungkraft bleiben erhalten.

Alle sieben Versionen bestanden die nativen Sprung-, Cape-, Schrift- und Cosmetics-Kontowechseltests in isolierten, stummgeschalteten Welten. Gegenproben mit 0.1.24 in 1.8.9 und 26.3 bestätigen den Unterschied. In 1.8.9 bestand die Sprungprüfung zusätzlich mit der aktiven ForgeCompat-/Sativa-Brücke. Die sieben Client-Dateien und 31 Modpakete wurden über HTTPS geprüft; der signierte Katalog ist veröffentlicht. Details stehen in `no-jump-delay.md` und `client-0.1.25-release.json`.

## Frühere Version 0.1.24

Revision 22 ergänzt in Minecraft 1.8.9 eine ForgeCompat-Brücke für die geprüfte lokale Sativa-v10-Datei. Sie lädt das Addon nach einer aktuellen, an Minecraft-UUID und Namen gebundenen Admin-Prüfung. Ohne Freigabe bleibt es auch bei vorhandenem altem Cache ungeladen. Die Sativa-JAR ist nicht Teil der öffentlichen Downloads. Die Standardtaste für ihr Menü ist Rechts-Strg; gespeicherte eigene Belegungen bleiben erhalten.

Im isolierten, stummgeschalteten Spieltest wurden 93 Addon-Klassen geprüft, 38 Module initialisiert und das Sativa-Menü dargestellt. Capes, Minecraft-Schrift und Cosmetics-Kontowechsel bestanden weiterhin. Der separate Sperrtest bestand ebenfalls. Eine Anmeldung mit einem echten Admin-Konto war nicht Teil der Offline-Tests; diese Prüfung erfolgt beim nächsten Spielstart.

Die sechs anderen Minecraft-Versionen enthalten dieselben kompilierten Klassen wie 0.1.23. Alle sieben Client-Dateien und 31 Modpakete wurden über HTTPS geprüft. Details stehen in `forge-bridge.md` und `client-0.1.24-release.json`.

## Frühere Version 0.1.23

Revision 21 des signierten Update-Katalogs ordnet die eigene Spielfigur auch dann dem lokalen Cosmetics-Profil zu, wenn ein Server eine abweichende Spieler-UUID verwendet. Die Kontoauswahl verwendet weiterhin die angemeldete Minecraft-UUID. Minecraft ist wieder die Standardschrift im Spiel. Die bisherige Badlion-Standardschrift wird einmalig migriert.

Der normale Cape-Renderer wurde in allen sieben Versionen mit einer abweichenden Spieler-UUID geprüft. In 1.8.9 wurden zusätzlich ein animiertes Cape mit Stoffsimulation, das Hauptmenü und die Darstellung im Screenshot geprüft. Alle Tests liefen stumm in isolierten Welten. Die sieben Client-Dateien und 31 Modpakete sind über HTTPS verifiziert. Der Freigabenachweis steht in `client-0.1.23-release.json`.

## Frühere Version 0.1.22

Revision 20 des signierten Update-Katalogs vergrößert das Hauptmenü und verwendet Poppins für die Menütexte sowie Outfit für den Schriftzug. Bei 1302 × 678 Pixeln ist der Hauptbutton 404 Pixel breit. Die Darstellung wurde zusätzlich in einem Fenster mit 854 × 480 Pixeln geprüft.

Alle sieben Minecraft-Versionen haben die stummen Welt-, F5-, TAB-, Schrift-, Einstellungs- und UUID-Wechseltests bestanden. Die sieben Client-Dateien und 31 Modpakete sind über HTTPS verifiziert. Die aktuellen Prüfsummen und Fenstergrößen stehen in `client-0.1.22-release.json`.

## Frühere Version 0.1.21

Revision 19 des signierten Update-Katalogs enthält 1.363 neue Capes, davon 909 mit Animation. Alle sieben Client-Dateien und 31 Modpakete wurden über HTTPS geprüft. Der vServer hat die neuen Cape-IDs bestätigt. Der Freigabenachweis mit den aktuellen Dateiprüfsummen steht in `client-0.1.21-release.json`.

Die Vorschauen wurden für den gesamten Cosmetics-Katalog geprüft. In allen sieben Minecraft-Versionen wurde ein neues animiertes Cape in einer isolierten, stummgeschalteten Welt gerendert. In 1.8.9 wurde zusätzlich das klassische 64×32-Texturformat getestet.

## Frühere Version 0.1.20

Client 0.1.20 wurde für alle sieben Minecraft-Versionen in Revision 18 des signierten Update-Katalogs veröffentlicht. Das Hauptmenü enthält einen Schnellstart, lokal anpinnbare Server und eine gemeinsame Ansicht für Konto, Rang und Cosmetics. Der PolyPlus-Quellbuild wurde mit der anhand der veröffentlichten Prüfsummen bestätigten Basis 0.1.19 integriert.

| Minecraft | Loader | Quellprojekte | Dateiinhalt/Logo/Hooks | Welt/F5/TAB | SHA-256 |
|---|---|---:|---|---|---|
| 1.21.1 | fabric | 23 | PASS | PASS | `4e8af11013acec6276b39be48af03f1730f619527eea9081681ac6e0176236e7` |
| 1.21.10 | fabric | 23 | PASS | PASS | `319985b25561b91bd9d1a5fb030bdc1c79636f516d6c5b38629c23cc1d613105` |
| 1.21.11 | fabric | 24 | PASS | PASS | `72c421330b011144d695e37c6851517bf020acb52808ac85b599446a2fb7cea0` |
| 1.8.9 | ornithe | 35 | PASS | PASS | `4f38fdc7bc1ebe8f775ad3c2464b50d24113f781a6c7c2da3e9cb6bfb43cd83b` |
| 26.1.2 | fabric | 24 | PASS | PASS | `a9a833355d48c564418e3ec6b588fd08772b6e3678765b36f06673a1367ca87f` |
| 26.2 | fabric | 24 | PASS | PASS | `6854a6b1acadef13fda45433f509fc903a684ac233f8419f58ee572c9bf9b073` |
| 26.3 | fabric | 24 | PASS | PASS | `fd96d5ac7612000af5cd401a4009daf50aeb62537b0270f0e64f2148bab3ec31` |

Alle sieben Welt-, F5-, TAB-, Schrift-, Einstellungs- und UUID-Wechseltests liefen stumm in isolierten Welten. Das neue Hauptmenü wurde in 1.8.9 und 1.21.1 sichtbar geprüft. Die Prüfsummen der sieben Clients und 31 Modpakete sind über HTTPS bestätigt. Die Freigabe steht in `client-0.1.20-release.json`.
