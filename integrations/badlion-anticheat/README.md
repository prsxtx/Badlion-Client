# Badlion Anti-Cheat

BAC 0.4.0-rc.1 ist der lokale Staging-Kandidat. Er erweitert die Paper-Beobachtungen, die statische Java-Dateiprüfung, den Profilwiderruf und die Reparatur eigener Mod-JARs. [Änderungen, Prüfergebnisse und Freigabestatus](BAC-0.4.0-REPORT.md)

Der lokale Kandidat 0.2.2-rc.1 ergänzt befristete Paper-Freigaben, einen optionalen Beobachtungsmodus, überprüfbare Replay-Dateien und einen verifizierten Einspruch im Launcher. [Architektur](BAC-ARCHITECTURE.md) · [Testbericht](BAC-TEST-REPORT.md) · [Release-Prüfung](BAC-RELEASE-CHECKLIST.md)

Der Badlion Client kann beim Login auf ausgewählten Velocity-Hosts einen SHA-256-Abgleich der Minecraft-JAR und der geladenen Mod-JARs durchführen. Der Client zeigt dabei „Enabling Badlion Anti-Cheat…“. Der Proxy vergleicht die Meldung mit einem freigegebenen Profil und prüft die Installation auf geschützten Backends etwa alle 30 Sekunden erneut. Eine Abweichung trennt die Verbindung und speichert die betroffenen Mod-IDs und Prüfsummen zur Prüfung durch das Serverteam.

Der Windows-Client erfasst die von der JVM gemeldeten DLLs des eigenen Minecraft-Prozesses. Ein signiertes Startprofil ermöglicht den Abgleich bereits bei der ersten Abfrage. Ohne signiertes Profil dient die erste Abfrage als Referenz für spätere DLL-Nachladungen. `/bac info` zeigt die zusammengefasste Prüfsumme des Hinweises. DLL-Dateipfade und Modulnamen bleiben lokal. Treiber und Overlays können Hinweise auslösen. Unterstützt werden Badlion 1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 und 26.3.

Minecraft 1.8.9 wird zunächst mit seinem angemeldeten Account auf den unter `verification-server` eingetragenen Velocity-Server geleitet. Diese dedizierte Prüflobby muss 1.8.9-Verbindungen annehmen, während der Prüfung „Enabling Badlion Anti-Cheat…“ anzeigen können und ihre Spieler vom eigentlichen Spielbetrieb fernhalten. Der Proxy verschickt dort eine eigene Zufallsabfrage über `Badlion|Check`. Erst nach dem erfolgreichen Abgleich verbindet er den Spieler mit dem ursprünglich ausgewählten geschützten Server. Fehlende oder ungültige Antworten trennen die Verbindung. Die Prüflobby wird außerhalb von `protected-servers` eingetragen.

## Bauen

Für den gemeinsamen lokalen Prüflauf `./integrations/badlion-anticheat/verify-local.ps1` aus dem Projektverzeichnis ausführen. `-ProfilesDirectory` prüft einen vorhandenen signierten Profilsatz. `-CheckLauncher` ergänzt die Rust-Codeprüfung.

- Server-Plugins mit `mvn package` in diesem Verzeichnis bauen. Die installierbaren JARs liegen in `velocity/target`, `paper/target` und `spigot/target`. Velocity benötigt Java 21 oder neuer. Das Spigot-Plugin läuft mit Java 8. [Einrichtung für Spigot 1.8.8](BAC-SPIGOT-1.8.8.md)
- Client mit `node tools/build-runtime.mjs` und `node tools/build.mjs --module=PolyPlus --offline` im Verzeichnis `oneclient-unified` bauen, wenn die Gradle-Abhängigkeiten bereits im Cache liegen. Mit `node tools/assemble.mjs --build-version=0.1.4` werden anschließend alle sieben Client-JARs erzeugt. Die Assemblierung verwendet die vorhandenen erfolgreichen Builds der übrigen Module.

## Einrichten

1. Die Velocity-JAR in `plugins/` installieren und den Proxy einmal starten. In `plugins/badlion-anticheat/config.properties` die öffentlichen BAC-Hostnamen unter `protected-hosts` und die registrierten Velocity-Servernamen unter `protected-servers` hinterlegen. Der jeweilige BAC-Hostname muss im Proxy auf ein geschütztes Backend führen.
2. Einen sauberen Badlion Client mit `-Dbadlion.integrity.exportProfile=true` starten. Die erzeugte Datei `config/badlion-anticheat-profile.properties` aus dem Spielverzeichnis in `plugins/badlion-anticheat/profiles/` kopieren. Je freigegebenem Clientpaket eine eigene `.properties`-Datei hinterlegen. Das Serverteam erstellt diese Dateien aus den von ihm ausgelieferten Paketen. Vor einem Mod-Update das neue Profil hinterlegen und den Proxy neu starten.
3. In der Minecraft-Instanz `config/badlion-anticheat.properties` anlegen und unter `servers=bac.example.org:25565` die gewünschten BAC-Adressen eintragen. Die Liste unterstützt mehrere durch Kommas getrennte Adressen. Der Client übermittelt die Minecraft-Version, die Mod-IDs und die Prüfsummen an die eingetragenen Server.
4. `enabled=true` setzen und Velocity neu starten. Velocity muss mit Online-Authentifizierung laufen. Geschützte Backends und Prüflobby nur für Velocity erreichbar machen und das zur Serverversion passende Velocity-Forwarding aktivieren. Für 1.8.9 ist Legacy-Forwarding oder BungeeGuard erforderlich. `blocklist-url` verweist auf den zentralen HTTPS-Endpunkt. Einträge werden etwa alle 15 Sekunden aktualisiert. Eine separate Support-Adresse für den Bannhinweis kann unter `appeal-host` stehen. [Velocity-Forwarding](https://docs.papermc.io/velocity/player-information-forwarding/)

Beim Betreten eines geschützten Backends erhalten verifizierte Spieler die grüne, fette Nachricht **Thanks for using Badlion Client!**

Das BAC-Logo neben der Spielerzahl in der Multiplayer-Liste braucht eine Client- und eine Velocity-Version mit Unterstützung für das Logo. Bei aktiviertem BAC sendet Velocity die Kennung automatisch für die Adressen unter `protected-hosts`. Die Anzeige zeigt an, was der Server beim Ping meldet.

## Signierte Startprofile

1. Das freigegebene Clientpaket pro Minecraft-Version und unterstützter Installationsvariante mit `-Dbadlion.integrity.exportStartProfile=true` starten. Der Client schreibt nach 15 Sekunden einen Entwurf nach `config/badlion-bac-start-profile.properties`. Enthalten sind SHA-256-Werte der geladenen JARs, ausgewählter JVM-Startoptionen, expliziter JVM-Agentdateien, nativer Dateien im Launcher-Verzeichnis und der bisher geladenen Windows-DLLs.
2. Den Entwurf auf der Release-Station prüfen und signieren. Die Station verwendet einen Ed25519-Privatschlüssel im PKCS#8-PEM-Format, der zum öffentlichen Release-Schlüssel im Client und Proxy gehört. Die Gültigkeit kann zwischen 1 und 365 Tagen liegen.

   ```powershell
   java -cp shared/target/badlion-anticheat-shared-0.4.0-rc.1.jar org.badlion.anticheat.SignedStartProfile $draftPath $privateKeyPath 90 $profilePath
   ```

3. Die signierten `.bac`-Dateien unter `config/badlion-bac-profiles/` im Client und unter `plugins/badlion-anticheat/profiles/` in Velocity hinterlegen. Nach einem Update auf die neue Client-Version `require-signed-profile=true` in der Clientkonfiguration und `require-signed-profiles=true` in Velocity setzen. Profile müssen bei Änderungen an den geprüften Dateien und vor Ablauf aktualisiert werden. Während des Rollouts kann der Proxy signierte und ältere Profile gemeinsam verwenden.

Datei- und Startabweichungen verhindern eine erfolgreiche BAC-Verifikation. Neue oder unbekannte DLLs erscheinen als Hinweise zur Moderation. Unterschiede in Grafiktreibern und Overlays auf Spielerrechnern sind erwartbar. Ein Hinweis erfasst die Dateiprüfsummen sichtbarer Module und ist kein Nachweis für eine Manipulation im Speicher. Die Erfassung findet im Client statt. Velocity prüft die Meldung und verwaltet den BAC-Zugangsstatus.

`oneclient-unified/tools/capture-bac-profiles.mjs` erstellt Windows-Referenzen aus einem lokalen Client-Release-Kandidaten und einem verifizierten Mod-Katalog. Das Skript startet die Performance-Varianten isoliert und speichert für jede Version die Client-Prüfsumme, den Profilentwurf und das Startprotokoll. Für den Kandidaten `0.1.58-bac.2` ist Java 25 erforderlich. Auf modernen Versionen ergänzt das Skript die im Performance-Paket fehlende Pflichtabhängigkeit Not Enough Crashes aus dem signierten Utility-Paket. In 26.3 startet die Referenz wegen eines VerifyError ohne `iris-fabric-1.11.7+mc26.3.jar`. Andere Paketvarianten benötigen eigene Referenzen.

Der [optionale Windows-Kernel-Prototyp](windows-kernel/README.md) ergänzt diese Prüfung durch einen Zähler für DLL-Nachladungen im eigenen Minecraft-Prozess.

## Paper, Haken und optionale Berechtigung

Für den grünen Haken in der Tabliste und am Namensschild die Paper-JAR auf den geschützten Backends installieren. In Velocity unter `backend-key` und in Papers `plugins/BadlionAntiCheat/config.yml` denselben privaten Schlüssel aus 32 zufälligen Bytes als 64 Kleinbuchstaben-Hexzeichen eintragen. Namensschilder funktionieren mit dem Standard-Scoreboard. Ein bereits zugewiesenes Scoreboard-Team behält seine eigene Anzeige.

Paper kann unter `luckperms-permission` eine lokale LuckPerms-Berechtigung vergeben. Der Eintrag ist standardmäßig leer. Sobald der Proxy die BAC-Sitzung bestätigt, fügt das Plugin den konfigurierten Node zum flüchtigen LuckPerms-Speicher hinzu. Das Plugin entfernt seinen Eintrag bei Ablauf, Logout oder Deaktivierung. Der Wert sollte dem vom Serverbetreiber gewählten Berechtigungsnode entsprechen. [LuckPerms API](https://github.com/LuckPerms/wiki/blob/master/pages/Developer-API-Usage.md)

Die bestehenden Optionen `permission`, `permission-players` und `allowed-permission` unterstützen weiterhin eine vom Proxy konfigurierte Sitzungsberechtigung. `permission-players` kann sie auf einzelne Account-UUIDs beschränken.

## Moderation

Auf Velocity zeigt `/bac info <UUID> [Seite]` mit `badlion.anticheat.admin` die zuletzt gemeldeten Abweichungen, den globalen Status und die lokale Replay-Anfrage. Die Fälle bleiben unter `plugins/badlion-anticheat/cases/` erhalten. Eine Abweichung im Dateiprofil löst einen Verbindungsabbruch aus. Launcher-Admins und Owner entscheiden anhand der Befunde über die globale Sperre.

Im offiziellen Discord verwalten `/bac ban <user> <grund> <dauer>` und `/bac unban <user>` die globale Liste. `user` ist der Minecraft-Java-Name. Für die Dauer funktionieren Angaben wie `30m`, `12h`, `7d`, `2w` oder `dauerhaft`. Admins und Owner erzeugen im Launcher-Reiter BAC einen Einmalcode und geben ihn mit `/bac link <code>` ein. Der Dienst prüft bei jeder Moderationsaktion den aktuellen Launcher-Rang. Lokale Serverrechte geben Zugriff auf die eigenen Prüfbefunde. Die öffentliche Launcher-Seite **BAC** zeigt aktive Sperren mit Minecraft-Namen und Ablaufdatum.

Den Dienst und Discord-Bot mit derselben separaten BAC-Bot-Schlüsseldatei über `BAC_BOT_KEY_FILE` verbinden. `BAC_STAFF_FILE` kann bestehende Discord-Zuordnungen laden. `BAC_WEBHOOK_FILE` verweist auf die Datei mit dem Discord-Webhook. `BAC_DISCORD_PRIVATE_LOG=1` ergänzt Grund und grobe PC-Angaben für einen privaten Moderationskanal. Bann und Entbannung werden mit Skin-Avatar, Datum, Uhrzeit und Links zu Profil und Fall gemeldet. Die Schlüssel und den Webhook nur in der Dienstumgebung hinterlegen. [Discord-Webhooks](https://docs.discord.com/developers/resources/webhook#execute-webhook)

Die Windows-Vorschau im Launcher prüft ab Version 2.9.22 auch bekannte Windows-Installationen. Ein Bann übernimmt bis zu vier in den vergangenen 90 Tagen mit dem Konto verwendete Installationen. Der Dienst benötigt dafür einen eigenen, dauerhaft erhaltenen Schlüssel über `BAC_DEVICE_KEY_FILE`. Der reguläre Velocity-Abgleich älterer Clients prüft weiterhin die Minecraft-UUID. [BAC-Datenverarbeitung](BAC-PRIVACY.md)

## Lokale Replay-Beweise

Auf eigenen Paper-Backends kann `replay.enabled: true` aktiviert werden. Velocity und Paper benötigen dafür die neue Plugin-Version und denselben Backend-Schlüssel. Der Recorder hält bis zu 60 Sekunden (einstellbar: 10–120) mit fünf Positionsaufnahmen pro Sekunde im Arbeitsspeicher. Er erfasst höchstens 128 Spieler und 2.000 Ereignisse. Sobald Velocity einen neuen globalen Bann für einen Spieler auf einem geschützten Backend erkennt, fordert es eine Aufnahme an und wartet höchstens eine Sekunde auf die Bestätigung der erfassten Momentaufnahme.

Die Datei liegt nach erfolgreichem Schreiben unter `plugins/BadlionAntiCheat/replays/<Fall-ID>.json`. Bei einem bestätigten Schreibvorgang können Velocity und Paper ab 0.2.2-rc.1 den Status `saved` melden. Die begleitende Datei `<Fall-ID>.json.sha256` lässt sich im Viewer auswählen. Bei einer verspäteten Bestätigung prüft das Team die Datei direkt auf Paper. Für bereits abgemeldete Spieler entsteht keine neue Aufnahme.

Mit `detection.enabled: true` in Papers Konfiguration kann ein Testserver die lokalen Beobachtungen aktivieren. `/bacreview [UUID]` zeigt sie mit der Berechtigung `badlion.anticheat.review`. Wenn auch `replay.enabled` aktiv ist, kann `/bacreview save <UUID>` für einen anwesenden Spieler eine lokale Aufnahme mit dessen aktuellen Beobachtungen speichern. [Prüfregeln](BAC-DETECTION-CHECKS.md)

`replays/viewer.html` im Browser öffnen und die JSON-Datei auswählen. Der Viewer arbeitet lokal und bietet Zeitleiste, Wiedergabe, Geschwindigkeit und Zoom. Er rekonstruiert Positionen, Blickrichtung, Leben sowie Schaden-, Block- und Teleport-Ereignisse. Weltblöcke, Chat, Pakete, Mausbewegungen und die tatsächliche Clientansicht werden nicht aufgezeichnet. Es handelt sich somit um eine serverseitige Bewegungs- und Ereignisaufzeichnung.

Gespeichert werden nur Spieler derselben Welt im Umkreis von 64 Blöcken um den Betroffenen. Standardmäßig endet das Speichern bei 512 MiB oder 2.000 Fällen; vorhandene Beweise bleiben erhalten und müssen vom Betreiber archiviert werden. `replay.max-storage-mib` kann zwischen 32 und 8.192 MiB eingestellt werden. Die Installation auf einem Minecraft-Server wurde noch nicht durchgeführt; dafür ist dessen Serverpfad erforderlich.
