# Bisher verfügbare Titans-Funktionen

Dies beschreibt den aktuellen Teilstand, keine vollständige Abnahme des Auftrags. Die genauen Prüfsummen und offenen Prüfungen stehen in `ARTIFACTS.md`, `STATUS.md` und `inventory.json`.

## Client und Launcher

**Ab Client 0.1.20:** Der Schnellstart im Hauptmenü führt zum zuletzt gespielten Server oder zu einer kompatiblen Welt. Ohne Spielverlauf öffnet er die Serverliste. In **Quickplay** lassen sich über den Stern bis zu zwei Server lokal anpinnen. Das Profil bündelt Konto, bestätigten Rang und Cosmetics.

**Ab Launcher 2.9.15:** **Konto hinzufügen** öffnet die Microsoft-Anmeldung im Standardbrowser. Der Launcher zeigt den Fortschritt an und kehrt nach erfolgreicher Anmeldung in den Vordergrund zurück. **Use a sign-in code** blendet die Anmeldung per Gerätecode ein.

Ab Client **0.1.19** werden bekannte Mitspieler alle 30 Sekunden auf Änderungen ihres Cosmetic-Looks geprüft. Neue UUIDs aus der Spielerliste werden innerhalb weniger Sekunden gesammelt geladen. Kamerabewegungen und das Erscheinen eines Spielers im Bild lösen keine Abfrage aus. Kurze Emotes und Pet-Tricks werden über eine zusätzliche wartende Verbindung als Ereignisse übermittelt.

Der lokale Cache unter `badlion/cache/cosmetics-*.json` im Spielverzeichnis berücksichtigt höchstens 512 Looks mit einer Gültigkeit von zwei Minuten. Er enthält die angelegten Cosmetics mit Größen, Farben und Hutpositionen. Kurzzeitige Aktionen und Ränge werden aus aktuellen Dienstantworten verarbeitet. Die Dateien werden im Hintergrund atomar geschrieben und sind nach Dienstadresse und lokalem Konto getrennt.

**Ab Launcher 2.9.14:** Mod- und HUD-Profile im Spiel bleiben lokal auf dem jeweiligen Computer, auch beim gleichen Minecraft-Account. Automatische Cloud-Synchronisierung überträgt sie nicht mehr. Ältere Sicherungen werden vor dem Laden bereinigt; vorhandene lokale Profile bleiben erhalten. Vanilla-Optionen und UUID-gebundene Cosmetic-Erscheinungen behalten ihre bisherige Synchronisierung. Details: `LOCAL-GAME-PROFILES.md`.

**Ab Launcher 2.9.13:** **Alt+1** öffnet Home, **Alt+2** Versions und **Alt+3** Launcher settings, auch aus einem fokussierten Suchfeld. **Strg+F** fokussiert die Seitensuche. Im Versionsmenü öffnen/wechseln die Pfeiltasten die Auswahl, **Enter** übernimmt und **Escape** schließt das Menü. AltGr bleibt für Texteingaben verfügbar.

**Ab Client 0.1.16:** Cosmetic-Details und Animationsraten werden nach Entfernung abgestuft. Inaktive Modelle und Texturen werden freigegeben; Textur-Uploads und zusätzliche Partikel sind begrenzt. Unter **Performance and Rendering** stehen **Cosmetic Quality**, **Maximum Players with Cosmetics**, **Cape Animation (FPS)** und **Cloth Cape Simulation**. Die Vorgaben sind über alle sieben Versionen gleich. Das verändert weder Reichweite noch Trefferregeln des Servers.

**Ab Launcher 2.9.12:** Vor dem Spielen werden bekannte Dateiprüfsummen geprüft und beschädigte Dateien nachgeladen. Downloads mit bekannter Größe und Prüfsumme lassen sich fortsetzen; die Anzeige nennt Geschwindigkeit und Restmenge. Die Launcher-Einstellungen zeigen auf Anfrage den Speicher für Spielstände, Ressourcen und temporäre Dateien. Aktuell bestätigte Ränge werden entsprechend markiert. Wartungsfenster und Dienstprobleme erscheinen im Launcher.

**Ab Launcher 2.9.10:** DMs und Gruppen laufen auf deinem vServer. Das signierte Launcher-Update ist veröffentlicht.

- Beide Spieler melden sich mit ihrem Microsoft-/Minecraft-Konto im aktualisierten Launcher an und aktivieren die Onlinedienste. Unter Freunde den Minecraft-Namen suchen und eine Anfrage senden. Der Empfänger nimmt sie an; anschließend lässt sich ein DM öffnen.
- Gruppen enthalten bis zu 16 Mitglieder. Hinzufügen setzt eine bestätigte Freundschaft voraus. **Leave group** steht direkt oberhalb der Nachrichten. Nach dem Austritt werden keine neuen Gruppennachrichten zugestellt; eine erneute Mitgliedschaft benötigt ein neues Hinzufügen durch einen Freund.
- Nachrichten dürfen bis zu 512 Zeichen lang sein. Die letzten 2.000 Nachrichten je Unterhaltung werden gespeichert. Eigene Nachrichten können bearbeitet oder gelöscht werden. Blockierungen verhindern neue direkte Nachrichten.
- Kontakte und Chats beim bisherigen Polyfrost-Dienst werden nicht automatisch übernommen. Der eigene Dienst beginnt mit seiner eigenen Kontaktliste und seinem eigenen Verlauf.
- Discord RPC zeigt beim Spielen `Playing Minecraft {Version}`. Nach einem Serverbeitritt folgen `on {Serveradresse}`, das Serverlogo und ein kleines Badlion-Logo. Ohne Server erscheint das Badlion-Logo. Dafür den Launcher geöffnet lassen und Discord RPC aktivieren. Die neue Discord-Application-ID wird ausschließlich für RPC benutzt.

Ab Launcher **2.9.9** sehen nur aktuell bestätigte Admin-Konten die Einstellungsseiten **API**, **Storage** und **Developer options**. Nach einem Konto- oder Rangwechsel passt sich der Zugriff an. Normale Nutzer erhalten dafür auch keine Suchtreffer. Ab **2.9.11** bleiben verwaltete Modordner im Windows Explorer ausgeblendet, während aktive JAR-Dateien kein eigenes Hidden-Attribut erhalten: Fabric überspringt sonst sämtliche Mods. Frühere Dateiattribute werden bei Updates und vor dem Spielstart korrigiert. Mit aktivierter Anzeige versteckter Dateien oder über Programme bleiben lokale Dateien zugänglich.

Client **0.1.14** ergänzt getrennte Cosmetics-Einstellungen pro Minecraft-UUID und entlastet den Renderthread bei animierten Cosmetics. Er ist für alle sieben unterstützten Minecraft-Versionen veröffentlicht und besteht dort die stummen Accountwechsel-Tests. Der Veröffentlichungsnachweis steht in `client-0.1.14-release.json`. Serverwechsel für Discord RPC werden weiterhin an den Launcher gemeldet. Die Ausgabe für 1.8.9 verwendet die von Titans erkannte Windows-Fensterklasse `LWJGL`. Bereits laufende Spiele nach dem Client-Update neu starten.

Client **0.1.15** ist für alle sieben Versionen über den signierten Update-Kanal veröffentlicht. Er ergänzt direkte Rangbilder in TAB, die unabhängig von der gewählten Schrift gezeichnet werden. Auch serverseitige TAB-Ersatzprofile können bekannte Spieler derselben Verbindung zuordnen. Die Stoffphysik und Modellvorbereitung beweglicher Capes laufen ebenfalls im Hintergrund; eine ungültige Nametag-Einstellungsabhängigkeit ist behoben. Alle sieben Ausgaben bestehen lokale Welt-, TAB-, Schrift-, Einstellungs- und Accountwechsel-Tests. Nachweis: `client-0.1.15-release.json`. Launcher und Spiel neu starten, um die Aktualisierung zu beziehen.

Die sieben integrierten Clientdateien liegen unter `oneclient-unified/dist`. Jede Ausgabe gehört ausschließlich zur Minecraft-Version im Dateinamen. Loader, Java und externe Abhängigkeiten stehen in `oneclient-unified/dist/INSTALLATION.md`. In einer getrennten Instanz installieren; die enthaltenen Einzelmods nicht zusätzlich laden.

Der gebaute Launcher liegt unter `target/release/badlion_launcher.exe`. Rang-Icons und Ablaufanzeigen befinden sich im Accountbereich und in der Accountauswahl. Veraltete Offline-Anzeigen bestätigen keinen aktuellen Rang oder Premium-Zugriff. Online-Bestätigung ist gesondert aktivierbar.

## Crosshair, Particles und MLG Cobweb ab 0.1.10

Mit **Right Shift** das Client-Menü öffnen und die jeweilige Modkarte suchen.

- **Crosshair → Normal** bietet **Custom**, **Preset** und **Canvas**. Custom zeigt die Vorschau und Regler für Form, Breite, Höhe, Abstand, Dicke, Farbe, Outline und Mittelpunkt. Preset enthält die neun Formen und gespeicherte Favoriten. Canvas öffnet den vorhandenen Pixel-Editor. Die Einstellungen sind auch für die weiteren Crosshair-Profile verfügbar. Unter General und den Profileinstellungen stehen Ziel-Farben, Skalierung, F3-/F1-Sichtbarkeit sowie Bogen- und Angriffsanimation zur Verfügung.
- **Particles → General** bietet kritische Trefferpartikel, Always Sharpness, den gemeinsamen Particle Multiplier und getrennte Affect-Sharpness-/Affect-Criticals-Schalter. Die Partikeltypen unter **Customise Particles** behalten eigene Regler. **Render Own Particles**, Farbfilter, Glow und Blood Particles sind separat einstellbar. Der Gesamtfaktor wird mit dem Faktor des Partikeltyps kombiniert und auf höchstens 10 begrenzt; sehr hohe Partikelzahlen können die Bildrate senken.
- **Badlion Hitbox → General → Apply PvP preset** zeigt die Hitboxen von Spielern und hebt das aktuelle Ziel sowie Spieler in kurzzeitigen Unverwundbarkeitsphasen farblich hervor.
- **MLG Cobweb** über seine eigene Modkarte aktivieren. Beim Fallen zeigt es die vorhergesagte Landefläche und optional den Weg dorthin. Standardmäßig erscheint es nur mit einem Spinnennetz in der Hand. Grün setzt außerdem ein passendes anvisiertes Blockfeld und Platzierungsreichweite voraus. Das Spinnennetz wird mit der normalen Benutzungstaste selbst platziert.
- Ab **0.1.11** an einer Kante auf die Oberseite des gewünschten Landeblocks zielen. Das HUD zeigt die Fallhöhe und **Walk only**, **Jump only**, **Walk or jump** oder **Neither**. Mit **J** lässt sich der Zielblock festhalten oder freigeben. Die Taste ist unter **Lock Landing Block** änderbar. Die Anzeige schätzt die möglichen Wege mit der aktuellen Laufgeschwindigkeit und dem verfügbaren Platz zum Setzen des Netzes.

Die Cosmetics-Spielerliste wird für mehrere Bilder desselben Spielticks wiederverwendet. In 1.8.9 ist Raw Input bei noch fehlender eigener Einstellung vorausgewählt; gespeicherte Einstellungen bleiben erhalten. Eine gemessene FPS- oder Trefferverbesserung im Mehrspielerbetrieb wurde nicht bestätigt.

## Cosmetics

Im Badlion-Hauptmenü **Cosmetics** öffnen. Seit Client 0.1.7 erscheint direkt der Adin-Katalog. Der veröffentlichte eigene Katalog ist kostenlos. Der Launcher führt seit Version 2.9.5 direkt zu Home und Versions.

Ab **0.1.14** erhält jede Minecraft-UUID eigene angelegte Cosmetics, Größen und Hutpositionen, Outfits, Favoriten, Farbverknüpfungen, Spray-Auswahl und Kamerapfade. Der bisherige lokale Look wird einmalig dem zuerst verwendeten Konto zugeordnet. Weitere Konten beginnen ohne angelegte Cosmetics; beim Zurückwechseln wird ihr eigener Stand wiederhergestellt. Der kostenlose Katalog bleibt für alle Konten verfügbar. Die lokale Trennung funktioniert auch ohne Onlinedienste; geteilte Looks sind auf dem Dienst bereits an die bestätigte Minecraft-UUID gebunden.

Die CPU-Geometrie für animierte Flügel, Begleiter, zusätzliche Effekte und Schilde wird in begrenzten Hintergrundwarteschlangen vorbereitet. Der Renderthread verwendet die zuletzt fertige Geometrie weiter. Ein isolierter 1.8.9-Vergleich mit denselben Flügeln ergab für die Geometrie-Anfrage ein 95. Perzentil von 1,1545 ms vorher und 0,1424 ms danach. Das misst diesen Teil der Darstellung; eine entsprechende Verbesserung der gesamten FPS oder ein echter PvP-Test ist damit nicht belegt.

- Die Karten zeigen eine Vorschau, den Namen und bei Animationen ein Wiedergabesymbol. Der Stern markiert Favoriten. Eine ausgewählte Karte öffnet die große Vorschau. Mit **Equip** den Look übernehmen.
- Hüte, Begleiter, Flügel, Capes, Schilde, Schwerter, Bögen, Emotes und Hologramme besitzen eigene Kategorien. Favoriten, Suche und Zufallsauswahl sind vorhanden.
- Bei **Capes** lassen sich **Cloth simulation** und die Animationsrate einstellen. Die Cloth-Option ist zunächst aus.
- Farbfelder erwarten sechs HEX-Zeichen. **Linked palette** verbindet die Cosmetic-Farben.
- **Outfits** speichert benannte Looks lokal. Look-Import/-Export verwendet die Zwischenablage und validiert die Daten.
- **Pause**, **-50 ms**, **+50 ms** und **Reset** steuern die Zeit der Vorschau. Das verändert keine Spielzeit oder Serverdaten.
- Die Dienstverbindung startet im Rahmen der vorhandenen Datenschutzfreigabe automatisch. **Look sharing** entscheidet gesondert, ob der angelegte Look veröffentlicht wird. Die Vorschau wird nicht automatisch veröffentlicht.
- **Size (%)** speichert die Größe für das ausgewählte Cosmetic. **Reset size** setzt Schilde auf 81 Prozent, passend zum Adin-Referenzprofil. Andere Cosmetics werden auf 100 Prozent zurückgesetzt. Mit **Equip** übernehmen.
- Ab Client 0.1.9 besitzt jeder Hut eigene **Position X/Y/Z (px)**-Regler. Im rechten Einstellungsbereich unter **Size (%)** nach unten scrollen. Positive Y-Werte heben den Hut an; jede Achse erlaubt −16 bis +16 Modellpixel. **Reset position** setzt nur den ausgewählten Hut zurück. Mit **Equip** speichern. Die Positionen bleiben beim Hutwechsel und in Outfits erhalten und werden bei freigegebenem Look mit anderen Spielern synchronisiert.
- Hologramme, zusätzliche Effekte und die veröffentlichten Designs stehen auch regulären Accounts kostenlos zur Verfügung. Für das Teilen mit anderen Spielern ist eine angemeldete Dienstverbindung erforderlich.
- Ab Client 0.1.8 öffnet **K** das Spray-Rad. Ein Motiv auswählen, auf einen Block in Reichweite zielen und mit Linksklick platzieren. Rechtsklick bricht die Vorschau ab. Das Spray bleibt 30 Sekunden sichtbar.
- Unter **Effects** lassen sich unter anderem Spuren, Aura, Begleiter und Schildeffekte für den Look einstellen. **Photo Studio** bietet Posen, Rüstung und Kamerapfade. **Avatar PNG** exportiert die Figur mit transparentem Hintergrund in den Screenshot-Ordner der Instanz.

In 1.8.9 und 26.3 wurden Cosmetics in der Einzelspielerwelt und das Platzieren von Sprays geprüft. Der 26.3-Test bestätigte außerdem die Rüstungsvorschau und den transparenten Avatar-Export.

F3 zeigt seit Client 0.1.7 **Badlion Client**. Die eigenen Nametags und die Rangbilder an Spielernamen sowie in TAB sind aktiviert und besitzen keinen Aus-Schalter. Ein Rangbild benötigt eine gültige Bestätigung des eigenen Dienstes; fremde Standardclients erhalten dadurch kein erfundenes Badlion-Abzeichen.

## Freunde und Gruppen

Im bestehenden **Social**-Fenster den Reiter **Titans** wählen. Eine echte Microsoft-/Minecraft-Anmeldung und die erlaubte Dienstverbindung sind erforderlich. Offline-Testaccounts können diese Funktionen nicht bestätigen.

- **Add friend** sendet eine Anfrage an den eingegebenen Minecraft-Namen. Die andere Person muss bereits beim Titans-Dienst verifiziert sein und die Anfrage annehmen.
- **Share online status** aktiviert die freiwillige Anwesenheit für akzeptierte Freunde. **Go offline** nimmt diese Freigabe zurück. Ohne Freigabe wird kein Online-Status veröffentlicht.
- **Create group** legt eine temporäre Gruppe für bis zu acht Personen an. Der Leiter kann akzeptierte Freunde einladen; Einladungen müssen angenommen werden. Gruppen laufen nach 24 Stunden ab.
- **Share position** verlangt eine ausdrückliche Bestätigung und teilt die aktuelle Blockposition mit der ausgewählten Gruppe. Dies unterstützt bisher Multiplayer-Welten. Es erfolgt keine laufende Standortübertragung.
- Materiallisten werden zunächst aus der Zwischenablage eingelesen und angezeigt. Erst **Share materials** mit Bestätigung ersetzt die gemeinsame Liste. Fortschritt lässt sich über **+1** aktualisieren.

Beispiel für eine Materialliste:

```json
[
  { "item": "minecraft:stone", "count": 64, "done": 12 },
  { "item": "minecraft:oak_planks", "count": 32, "done": 0 }
]
```

Es sind höchstens 32 Zeilen möglich. Gleichzeitige Änderungen werden über Revisionen abgeglichen; bei einem Konflikt zuerst aktualisieren. Die echte Spiel-UI-/Mehrspieler-Abnahme dieser neuen Oberfläche steht aus.

## Profile und Komfort

Die bestehende OneConfig-Profilseite verwaltet Erstellen, Speichern, Umbenennen und Duplizieren. Löschen verschiebt ein Profil jetzt in **Deleted**. **Restore** stellt die vollständigen Einstellungen, das Symbol und den Favoriten wieder her. Ein bereits vorhandener gleichnamiger Eintrag wird nicht überschrieben. Der bisherige Profil-Dateiaustausch ist ZIP; JSON-/Teilimport und Community-Bibliothek sind noch offen.

Das vorhandene **BehindYou**-Modul einschalten, darin **FreeLook** aktivieren und **Hold to FreeLook** belegen. Die Taste im Spiel gedrückt halten, um die Kamera unabhängig vom Spieler zu drehen. Loslassen stellt die vorige Perspektive wieder her. Der Modul-Hauptschalter beendet auch FreeLook. Bei zusätzlich installiertem externem FreeLook bleiben dessen Bedienelemente zuständig.

Unter **PolyPlus → Comfort** lassen sich **ToolGuard**, Resthaltbarkeit, **AutoRespawn** und Verzögerung einzeln einstellen. Beide Funktionen sind zunächst aus. ToolGuard verhindert die normale Benutzung eines nahezu kaputten gehaltenen Gegenstands; AutoRespawn verwendet nach der Verzögerung einmal die normale Respawn-Aktion. Hardcore bleibt manuell.

**Fullbright** verwendet das vorhandene PolyFullBright-Modul; moderne neue Einstellungen sind aus. Ist Gamma Utils zusätzlich installiert, bleibt dessen Helligkeitssteuerung zuständig. Gespeicherte Legacy-Einstellungen bleiben erhalten.

Neue HUDs wie **Watermark**, **Light**, **Enabled Modules** und **Keybind List** befinden sich im vorhandenen HUD-Menü/Editor. Vorratswarnungen und Sammelziele werden im Item Counter konfiguriert; die volle Inventarwarnung im Inventory HUD.

## Noch nicht vollständig

Weitere Freigabeabläufe, Community-/Teil-Configs, lokale Wegpunktnavigation sowie Inventarsortierung, QuickDeposit und ItemScroller benötigen weitere Umsetzung. Der angemeldete Austausch zwischen verschiedenen Versionen und die Sichtprüfung aller Modelle und Animationen stehen aus. Alle bisherigen gestarteten Testinstanzen waren getrennt und stumm.
