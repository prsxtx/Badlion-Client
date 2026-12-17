# Badlion Anti-Cheat 0.4.0-rc.1

Das Paket enthält Velocity- und Paper-Plugins und sieben signierte Windows-x64-Startprofile. Die BAC-Instanzen verwenden den veröffentlichten Badlion-Client und die standardmäßig aktiven Mods der gewählten Minecraft-Version. Der Launcher verwaltet BAC-Instanzen separat.

## Client

Aktiviere im Windows-Launcher ab **2.9.26** unter **BAC** den Schalter **Play with BAC**. Wähle die gewünschte Minecraft-Version und klicke **Play**. Der Launcher lädt die passende signierte BAC-Instanz automatisch. Für den geprüften Start muss Oracle OpenJDK `25+36-3489` installiert sein. Der Launcher erkennt diese Java-Version automatisch oder über die Java-Einstellungen.

Minecraft-Einstellungen und Welten der Vorschau liegen im separaten Spielordner und bleiben bei Vorschau-Updates verfügbar. Die Serveradresse für BAC trägst du im Spielordner unter `config/badlion-anticheat.properties` ein.

### Installation außerhalb des Launchers

Wähle deine Version in `client-downloads.json`. Das mitgelieferte Skript rekonstruiert den geprüften Client aus der bereits veröffentlichten Basis und dem kleineren Vorschau-Download. Es prüft die Release-Signatur, die Prüfsummen der Basis und der Ausgabe sowie die Mod-Dateien. Es schreibt ausschließlich in ein neues Instanzverzeichnis und benötigt Python ab Version 3.11 mit dem Paket `cryptography`.

```powershell
python install-preview-client.py 26.3 "D:/Badlion BAC Preview 26.3" --manifest bac-preview.json --public-key release-public.txt
```

`bac-preview.json` ist der signierte Downloadindex aus der Vorschau. Die Option `--base` verwendet eine vorhandene, passende Client-JAR aus dem Cache. Im erzeugten Ordner steht die geprüfte Loader-Version in `bac-instance.json`. Verwende die erzeugten Ordner `mods` und `config` in einer separaten Launcher-Instanz mit diesen Versionsangaben. Die sieben Builds wurden mit Oracle OpenJDK `25+36-3489` unter Windows x64 aufgenommen. Setze in der Testinstanz denselben Java-Build. Zusätzliche Mods oder ein anderer Java-Build benötigen eine eigene geprüfte Referenz.

Für Minecraft 1.8.9 verwende den Badlion-Launcher mit Ornithe-Unterstützung. Die übrigen Pakete verwenden Fabric.

Minecraft 26.3 verwendet in der BAC-Instanz das Minecraft-Hauptmenü, um einen nativen Absturz beim Start des Badlion-Hauptmenüs zu vermeiden. Die übrigen Versionen behalten das Badlion-Hauptmenü.

Für einen BAC-Test trage den autorisierten Velocity-Host mit Port in `config/badlion-anticheat.properties` unter `servers=` ein. Die mitgelieferten Profile liegen unter `config/badlion-bac-profiles/`. Die Dateiliste und die Prüfsummen im Archiv werden durch das signierte `release.json` gebunden. Vergleiche den öffentlichen Schlüssel mit dem in der bestehenden BAC-Installation hinterlegten Schlüssel.

## Server

Kopiere beide Plugin-JARs in die zugehörigen Plugin-Ordner deiner Testinstanz. Lege die sieben Profile aus dem aktuellen Serverpaket unter `plugins/badlion-anticheat/profiles/` auf Velocity ab. Die Profile für die sechs Fabric-Versionen enthalten die aktualisierte Mod-Liste ohne MacOS Input Fixes. Aktualisiere diese Profile auch auf bereits eingerichteten Servern. Richte eine Legacy-Prüflobby für 1.8.9 sowie die vorgesehenen geschützten Paper-Backends ein. Die Vorlagen unter `config/` deaktivieren neue Beobachtungen standardmäßig. Weitere Schritte stehen unter [Staging](docs/BAC-STAGING.md).

Die sieben aktuellen Profile und ihre zugehörigen Client-Downloads wurden lokal verifiziert. Authentifizierte Beitritte mit diesen Profilen stehen noch aus. Der Kernel-Treiber ist wegen der offenen Windows-Qualifizierung aus dem Paket ausgeschlossen.
