Du arbeitest an meinem bestehenden Minecraft-Client samt Launcher.

Zielprojekt:
C:\Users\TX\Desktop\OneLauncher-main

Referenzprojekt mit den zu übernehmenden Funktionen:
C:\Users\TX\Desktop\adin-0.1

Übertrage die unten aufgeführten legitimen Funktionen und Systeme aus dem Titans-Projekt in die vorhandenen Clients und integriere das bestehende Rangsystem zusätzlich in den Launcher. Implementiere die Funktionen vollständig und prüfe sie über ihre normalen Benutzeroberflächen.

1. ZUERST DEN BESTEHENDEN CODE VERSTEHEN

Lies die geltenden AGENTS.md-Dateien und analysiere beide Projekte.

Wichtige Einstiegspunkte im Zielprojekt:
- Cargo.toml
- packages/oneclient_app
- packages/oneclient_auth
- packages/oneclient_mc
- packages/oneclient_polyplus
- oneclient-unified/README.md
- oneclient-unified/config/versions.json
- oneclient-unified/runtime
- oneclient-unified/modules
- oneclient-unified/tools
- oneclient-unified/test

Der Launcher verwendet Rust mit Freya. Verwende seine vorhandenen Komponenten, Accountverwaltung, Netzwerkabstraktionen und Datenhaltung.

Die derzeit konfigurierte Versionsmatrix enthält:
- 1.8.9 mit Ornithe/Fabric Loader
- 1.21.1 mit Fabric
- 1.21.10 mit Fabric
- 1.21.11 mit Fabric
- 26.1.2 mit Fabric
- 26.2 mit Fabric
- 26.3 mit Fabric

Überprüfe diese Angaben im aktuellen Code. Berücksichtige alle tatsächlich konfigurierten Zielversionen.

Das Zielprojekt integriert bereits zahlreiche Polyfrost-Komponenten. Ermittle für jede angeforderte Funktion, ob sie vorhanden, teilweise vorhanden oder neu ist. Erweitere vorhandene Implementierungen und vermeide doppelte Module, Einstellungsseiten, Tastenbelegungen und Render-Hooks.

Behandle das Titans-Projekt als Referenz. Änderungen an dessen normal installierter Lunar-Version gehören nicht zu diesem Auftrag.

2. PORTIERUNG UND ARCHITEKTUR

Übernimm die fachliche Funktion und das Verhalten, angepasst an die Architektur des Zielprojekts.

Nutze gemeinsame Logik für:
- Cosmetic-IDs und Kataloge
- Netzwerkprotokoll
- Ränge und Berechtigungen
- Config-Formate und Migrationen
- Freundes- und Community-Daten

Kapsle versionsabhängige Minecraft-Aufrufe, Rendering, Mixins und Eingaben in passende Adapter.

Beachte besonders:
- Unterschiedliche Mappings und Loader.
- Unterschiede zwischen Legacy- und modernen Renderern.
- Tatsächliche Java-Anforderungen der vorhandenen Build-Knoten.
- Unterschiede bei Inventar, Nebenhand, Item-Modellen und Textdarstellung.
- Bereits gespeicherte Einstellungen und bestehende Accountdaten.

Für 1.8.9 benötigst du eine passende Darstellung moderner Cosmetics. Ein kosmetisches Schild kann dort als eigenes Anbauteil dargestellt werden. Einstellungen sollen ausschließlich Funktionen anbieten, die in der jeweiligen Version tatsächlich funktionieren.

Bewahre die bestehende Struktur mit einer integrierten Client-JAR je Zielversion und den erforderlichen externen Laufzeitabhängigkeiten.

3. HUD UND ANZEIGEN

Integriere beziehungsweise vervollständige:
- FPS-Anzeige.
- Echte Server-Ping-Anzeige.
- Watermark mit Logo, Benutzername und Minecraft-Skin-Kopf.
- Koordinaten einschließlich Nether-/Overworld-Umrechnung.
- Bewegungsgeschwindigkeit.
- Trankeffekte mit Restlaufzeit.
- Haltbarkeit gehaltener Gegenstände und einzelner Rüstungsteile.
- Block- und Himmelslicht.
- Warnungen bei knappen Vorräten und vollem Inventar.
- Sammelziele mit Fortschrittsanzeige.
- Anzeige aktivierter Module und Tastenkürzel.
- Benachrichtigungen.
- Verschiebbaren HUD-Editor mit Ausrichtungshilfen.
- HUD-Layouts für verschiedene Auflösungen und GUI-Skalierungen.

Bei der Ping-Anzeige geht es um die Darstellung der tatsächlichen Latenz.

4. COSMETICS

Übernimm die vorhandenen Kataloge, Modelle, Texturen und Animationen aus Titans:
- Animierte Capes und Cloth-Capes.
- Einstellbare Cape-Animationsgeschwindigkeit.
- Animierte Shield-Designs.
- Cosmetic-Shield am Arm bei leerer Hand.
- Ausblenden des Cosmetic-Shields in der Ego-Perspektive.
- Animierte Flügel.
- Hüte, Kronen, Hörner und weiterer Kopfschmuck.
- Animierte Schulterbegleiter.
- Größen-, Seiten- und Positionseinstellungen für Begleiter.
- Cosmetic-Modelle für Schwerter und Bögen.
- Korrekte Item-Darstellung in beiden Händen und im Inventar.
- Farbvarianten und gemeinsame Farbpaletten.
- Emotes mit Auswahlrad.
- Sprays mit Auswahlrad, Weltvorschau und Platzierung per Linksklick.
- Ablauf platzierter Sprays nach 30 Sekunden.
- Cosmetic-Sets, Favoriten und Zufallsauswahl.
- Gespeicherte Outfits und Outfit-Wechsel per Taste.
- Weihnachts- und Silvester-Kollektionen.
- Einstellbare Darstellungsqualität bei vielen sichtbaren Cosmetics.

Verwende stabile Cosmetic-IDs über alle Minecraft-Versionen hinweg.

Die kosmetischen Auswahlen und Aktionen müssen zwischen Nutzern der verschiedenen Client-Versionen sichtbar sein. Ein Nutzer auf 1.8.9 soll beispielsweise das Cape, die Flügel und das Hologramm eines Nutzers auf 26.2 sehen können.

Bewahre die serverseitige zeitgesteuerte Freischaltung der Silvester-Cosmetics. Maßgeblich ist die vorhandene Dienstlogik mit Zeitzone Europe/Berlin.

5. RÄNGE UND PREMIUM IM SPIEL

Verwende das vorhandene Titans-Rangsystem mit seinen tatsächlichen IDs:
- user
- insider
- mod
- srmod
- admin
- twitch
- youtube

Der Standardrang ist user.
Die bestehenden Premium-Berechtigungen gelten für Insider und Team entsprechend der serverseitigen Definition. Ermittle Berechtigungen aus dem Dienst.

Übernimm:
- Rang-Icons im normalen Nametag und in TAB.
- Eigenen normalen Nametag in der dritten Person.
- Getrennte Einstellungen für Icon-Seite, Größe und Abstand in TAB und Nametag.
- Hologramm-Nachrichten über dem Namen.
- HEX-Farben und mehrfarbige Gradients einschließlich der bereits unterstützten Textformate.
- Hologramm-Effekte und gespeicherte Vorlagen.
- Partikelspuren, Fußspuren, Auren und Begrüßungseffekte.
- Shield-Effekte, Materialvarianten und Anhänger.
- Pet-Namen, zweiten Schulterbegleiter, Tricks und Entwicklung.
- Gemeinsam gestartete Emotes mit Countdown.
- Team-Outfits und Einladungen.
- Verschenken und zeitweises Verleihen unterstützter Cosmetics.
- Profilkarten, Wunschlisten und Premium-Abzeichen.
- Teilbare Outfit- und Farbpaletten-Codes.

Übernimm die tatsächlich implementierten Funktionen aus dem Referenzcode. Prüfe insbesondere die dazugehörigen Dienstaktionen und Berechtigungen.

6. RÄNGE IM LAUNCHER

Integriere dieselben Ränge sichtbar in die vorhandene Launcher-Oberfläche:
- Rang-Icon und Rangname beim aktuell ausgewählten Minecraft-Account.
- Rang-Anzeige in der Accountauswahl.
- Rang und Premium-Status auf der Account-/Profilseite.
- Rangdarstellung bei Freundes- oder Profilansichten, soweit diese vorhanden sind.
- Anzeige einer befristeten Rangdauer beziehungsweise eines Ablaufdatums.
- Passende Rangfarben und dieselben Icons wie im Spiel.
- Aktualisierung nach Accountwechsel und nach einer Rangänderung.
- Verständlicher Lade-, Fehler- und Offlinezustand.

Verknüpfe Ränge mit der verifizierten Minecraft-UUID.

Trenne einen zuletzt gespeicherten Anzeigestand von einer aktuell bestätigten Berechtigung. Ein Accountwechsel muss laufende Anfragen und zwischengespeicherte Ansichten korrekt dem jeweiligen Account zuordnen. Befristete Berechtigungen müssen ablaufen.

Prüfe, wie die vorhandene PolyPlus-Integration mit dem Titans-Dienst zusammenspielen kann. Die Bedeutung bestehender PolyPlus-Berechtigungen muss dabei erhalten bleiben.

Rangänderungen erfolgen weiterhin über die vorhandene autorisierte Administration und den Discord-Bot. In Client- oder Launcher-Binaries dürfen keine administrativen Schlüssel liegen.

7. GEMEINSAMER DIENST UND ANMELDUNG

Nutze den bestehenden Dienst und die implementierten Protokolle im Referenzprojekt:
C:\Users\TX\Desktop\adin-0.1\src\service\cosmetics

Der bekannte vServer ist:
169.58.79.130

Prüfe die aktuell konfigurierte HTTPS-Adresse und die tatsächlichen Endpunkte im Referenzcode.

Übernimm insbesondere:
- Identitätsprüfung.
- Lesen und Veröffentlichen von Cosmetic-Profilen.
- Ränge einschließlich Ablaufzeit.
- Freunde, Sprays, Emotes und Premium-Daten.
- Community-Configs.
- Saisonale Freischaltungen.
- Zeitlimits, begrenzte Wiederholungen und Backoff.

Nutze die vorhandene Microsoft-Anmeldung des Launchers und die bestehende Mojang-Session-Verifikation. Minecraft- und Microsoft-Zugangstoken dürfen ausschließlich an die dafür vorgesehenen offiziellen Dienste gelangen.

Koordiniere Launcher- und Spielanfragen so, dass parallele Anmeldungen oder Session-Challenges einander nicht unkontrolliert verdrängen.

Falls eine additive Dienstanpassung erforderlich ist, bereite sie mit Tests, Sicherung und Rücksetzweg vor. Bewahre vorhandene Nutzer, Ränge, Daten, Zertifikate und Bot-Konfigurationen.

Wenn Serverzugriff erforderlich wird, verwende den bereits vorhandenen Ablauf mit höchstens einer verdeckten Passworteingabe und automatischer Diagnose, Übertragung und Installation. Passwörter und Tokens ausschließlich im vorgesehenen Terminal eingeben lassen.

8. FREUNDE, CONFIGS UND COMMUNITY

Übernimm:
- Gegenseitige Freundschaftsanfragen.
- Freundesliste mit freiwilligem Online-Status.
- Temporäre Gruppen und Einladungen.
- Ausdrückliches Teilen von Wegpunkten und Materiallisten.
- Profilkarten.
- Einstellbare Discord Rich Presence.

Für Configs:
- Erstellen, Speichern, Umbenennen und Duplizieren.
- Löschen und Wiederherstellen.
- JSON-Import und -Export.
- Vorschau vor dem Anwenden.
- Getrennte Übernahme von HUD, Farben, Cosmetics, Tasten und Moduleinstellungen.
- Sicherheitsbackups und Rückgängigmachen eines Ladevorgangs.
- Öffentliche Community-Bibliothek.
- Hochladen, Aktualisieren und Teilen per Code.
- Versionsverlauf.
- Bewertungen, Kommentare und Meldungen.
- Offizielle Vorlagen.
- Vorhandene Premium-Cloudbackups.

Configs müssen ihre Minecraft-Version und unterstützten Funktionen berücksichtigen. Gemeinsam nutzbare Werte sollen übertragen werden können. Versionsspezifische Einstellungen brauchen nachvollziehbare Kompatibilitätsregeln.

9. VORSCHAU, SCREENSHOTS UND PRIVATSPHÄRE

Übernimm:
- Drehbare und zoombare Cosmetic-Vorschau.
- Vorschau bei Bewegung, Schleichen, Blocken und Emotes.
- Rüstungsvorschau pro Ausrüstungsteil.
- Pausieren und schrittweises Abspielen von Animationen.
- Cosmetic- und Fotostudio.
- Vorschau neben einem Freund.
- Posen, Rahmen und gespeicherte Kamerafahrten.
- Transparenten Avatar-PNG-Export.
- Copy-Button neben der Screenshot-Nachricht im Chat.
- Screenshot-Galerie mit Öffnen, Filtern und Kopieren.
- Optionale Zuordnung zu Server und Outfit.
- Minecraft-Schrift für normalen Spieltext mit passender Symbol-/Emoji-Unterstützung.
- Streamer-Modus und NameProtect.
- Datenschutzoptionen für Online-Status, Screenshots und Discord Presence.

10. WEITERE LEGITIME FUNKTIONEN

Übernimm oder vervollständige:
- Eigene Wegpunkte mit Namen, Farbe, Symbol und Notiz.
- Todesorte mit Verlauf.
- Trennung nach Server, Account und Dimension.
- Wegpunkt-Kompass mit Entfernung und Höhenunterschied.
- Bauvorschau und Materiallisten.
- Modulmenü mit Suche, Favoriten und verständlichen Erklärungen.
- Suchsynonyme.
- Helles/dunkles Design, Akzentfarben und GUI-Skalierung.
- Zoom.
- ViewModel-Einstellungen.
- Schlaganimationen und Item-Physik.
- Markierung des anvisierten Blocks.
- Treffergeräusche und dekorative Partikel.
- Lokale Tageszeit- und Wetterdarstellung.
- Chunk-Animationen bei unterstütztem Renderer.
- Dienststatus, Diagnosevorschau und Berichtsexport.
- Cosmetic-Asset-Prüfung.

Führe FreeLook, Fullbright, AutoText, Shulker-Vorschau, Inventarsortierung, QuickDeposit, ItemScroller, ToolGuard und AutoRespawn als einzeln einstellbare Komfortfunktionen.

Der Portierungsumfang umfasst die hier aufgeführten Funktionen. Kampf-, Bewegungs- und Paketmanipulation sowie automatische Bau- und Farmmodule aus dem Titans-Projekt gehören nicht dazu.

11. QUALITÄT UND ABNAHME

Arbeite bis zu überprüfbaren Builds für alle konfigurierten Zielversionen.

- Erhalte vorhandene Funktionen, Einstellungen, Accounts und Herkunftsangaben.
- Bewahre Lizenz- und NOTICE-Dateien der integrierten Projekte.
- Teste die Funktionen über Launcher und Spielmenüs.
- Starte jeden Minecraft-Testclient stumm. Setze vor dem Start soundCategory_master:0.0 in seiner eigenen options.txt und bewahre die übrigen Optionen.
- Verwende getrennte Testinstanzen.
- Prüfe insbesondere Accountwechsel, Rangablauf, Offlinezustand und Wiederverbindung.
- Prüfe die gemeinsame Anzeige von Cosmetics und Hologrammen zwischen unterschiedlichen Minecraft-Versionen.
- Prüfe, dass HUD, Texte und Rang-Icons korrekt gerendert werden.
- Unterscheide nachweislich getestete Funktionen von noch ungeprüften Funktionen.
- Melde verbleibende Fehler und Einschränkungen konkret.

Liefere am Ende:
- Den gebauten Launcher.
- Eine passende integrierte Client-JAR je Zielversion.
- Eine kompakte Versions-/Funktionsübersicht mit Prüfstatus.
- Die genauen Artefaktpfade und eine kurze Bedienanleitung.
- Bei Dienständerungen den geprüften Installations- und Rücksetzweg.

Beginne mit der Codeanalyse und der Bestandsaufnahme. Setze danach die Implementierung fort. Triff normale technische Entscheidungen selbstständig und stelle nur Fragen, deren Antwort aus dem vorhandenen Code und Projektkontext nicht ermittelt werden kann.