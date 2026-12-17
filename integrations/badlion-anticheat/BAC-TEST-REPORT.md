# BAC-Testbericht 0.2.2-rc.1

Dieser Bericht dokumentiert den Vorgänger. [Ergebnisse von BAC 0.3.0-rc.1](BAC-0.3.0-REPORT.md)

## Ausgangslage und Änderungen

Der Audit hat die vorhandenen Client- und Proxypfade, signierte Profile, Paper-Freigaben, Replay-Queue, JSON-Falldatei, Discord-Anbindung und Windows-Komponente berücksichtigt. Vorher begann die Ablaufzeit eines Paper-Grants mit dessen Versand. Eine in Bearbeitung befindliche Antwort konnte bei verspätetem Abschluss die Proxy-Sitzung verlängern. Ein Replay wurde beim Einreihen zum Schreiben quittiert. Ein neuer Bann überschrieb den vorigen Fall desselben Kontos.

Die Änderungen liegen in `shared`, `velocity` und `paper` für Protokoll und Plugins, in `integrations/titans/src/service/cosmetics` für Dienst und Tests, in `packages/oneclient_app` und `packages/oneclient_polyplus` für den Launcher sowie in `adin-0.1/src/service/cosmetics/discord/bac_command.py` für die Discord-Befehle.

## Verifizierte Tests

| Test | Ergebnis |
|---|---|
| Maven offline, zwei saubere Builds unter Java 25 | 29 Tests ohne Fehler oder Auslassungen. Identische SHA-256-Prüfsummen für Shared, Paper und Velocity. |
| Startprofile | Ed25519-Signaturen und Ablauf der sieben vorhandenen Windows-Profile geprüft. |
| Velocity-Kompatibilität | 1.8.9-Prüflobby und sechs moderne Versionsbezeichnungen mit gemockten Verbindungen getestet. |
| Velocity 4.4.0, offizieller Build 1 | Lokaler Proxy startet mit installiertem Kandidaten und den sieben signierten Profilen. Der Dienst wurde einmal unerreichbar und einmal über lokales HTTPS mit getrennten Prüfdaten getestet. Die Konsolenabfrage unterschied gesperrte und freie Testkonten. |
| Paper Replay, Risiko und Bewegung | Begrenzte Warteschlange, Speicherlimit, ausbleibende Erfolgsbenachrichtigung ohne Datei, SHA-256, Korrelation, Zeitfenster und Bewegungsausnahmen geprüft. |
| Replay-Viewer | JavaScript-Test prüft SHA-256, Auswahl des Spielers, Ereignissprung und Ablehnung einer falschen Prüfsumme. |
| Zentraldienst | 76 Node-Tests bestanden. Beinhaltet HTTP-Integration für Rangentzug, Fallhistorie, private Gründe und kontogebundene Einsprüche. |
| Discord | discord.py 2.7.1 registrierte die sieben Befehle lokal. Der simulierte Fallabruf blieb privat und wies unberechtigte Staff-Anfragen sowie Anfragen aus einem fremden Guild ab. |
| Launcher | `cargo check --offline -p oneclient_app` und Release-Build erfolgreich. Die lokale unsignierte Windows-x64-EXE enthält die Einspruchsmaske und den zugehörigen API-Pfad. |
| Windows-Monitor | Vorhandener Bericht bestätigt Lade-, Zugriffs- und Entladetest im isolierten Windows-Server-2022-Gast für den archivierten Testtreiber. Seine SHA-256-Prüfsumme stimmt mit dem Gastartefakt überein. Das separate lokale WDK-Paket hat eine andere Prüfsumme. Der Kandidat enthält keinen Treiber. |
| Abhängigkeiten | CycloneDX-Inventar für Maven und den Node-Dienst erzeugt. `npm audit --omit=dev` meldete für den Node-Dienst 0 Befunde. OSV meldete Treffer bei 31 von 901 öffentlichen Paketversionen aus Maven-Inventar und Cargo-Lockdatei. 15 Treffer liegen in der normalen Abhängigkeitsauflösung des Windows-Launchers. Die Reichweite im konkreten Build muss separat geprüft werden. |

```powershell
mvn -o -f integrations/badlion-anticheat/pom.xml '-Dbac.testProfiles=D:/Badlion-Builds/0.1.58-bac.2/signed-profiles' clean package
node --test integrations/titans/src/service/cosmetics/test/*.test.mjs
node --test integrations/badlion-anticheat/paper/src/test/replay-viewer.test.mjs
cargo check --offline -p oneclient_app
```

Der lokale Sperrlisten-Benchmark war rund zehnmal schneller bei gleicher UUID-Menge. [Messwerte und Reproduktion](BAC-PERFORMANCE.md)

## Ausstehende Qualifikation

Für einen Produktionsrollout stehen ein echter Minecraft-Login für jede Version hinter Velocity mit Paper und ViaVersion, Prüfung der Launcher-Maske mit Testkonto, Discord-Registrierung im Test-Guild, Referenzen für weitere Plattformen und Presets sowie FPS- und Paper-Lastmessungen aus. Der Kernel-Monitor benötigt Microsoft-Signierung, Driver Verifier und Tests auf Windows 10 und 11 mit aktiver Speicherintegrität. Weitere Gameplay-Checks, automatische Installationsreparatur und eine persistente Risikowarteschlange sind noch nicht umgesetzt. Die Abhängigkeitstreffer sind mit den tatsächlich ausgeführten Bibliotheken zu vergleichen. [OSV-Abfragemethode](https://github.com/google/osv.dev/blob/master/docs/api/post-v1-querybatch.md)

Die Einrichtung des lokalen Kandidaten und Rückkehr zur vorherigen Version sind in der [Release-Prüfung](BAC-RELEASE-CHECKLIST.md) beschrieben. Automatisierte Plugin-Tests und der lokale Proxy-Start liefern eine Grundlage für das Staging. Die Produktionsfreigabe steht aus.
