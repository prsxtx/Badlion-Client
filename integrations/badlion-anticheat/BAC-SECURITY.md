# Sicherheitsregeln

- Velocity prüft Minecraft-Identität, Frische der Sperrliste und das freigegebene Installationsprofil. DLL- und Kernel-Hinweise bleiben Hinweise. Defekte Installationen können den Zutritt verhindern. Globale Sanktionen brauchen eine autorisierte Entscheidung.
- Der öffentliche Ed25519-Schlüssel prüft Releaseprofile. Der private Schlüssel verbleibt auf der Release-Station. Das Netz verwendet getrennte Geheimnisse für Minecraft-Weiterleitung, BAC-Backend-Grants und den Discord-Bot. Rotation des BAC-Grants erfordert aktuell ein abgestimmtes Update von Velocity und Paper.
- Geschützte Backends akzeptieren Verbindungen ausschließlich vom vorgesehenen Proxy. [PaperMC-Dokumentation zur Weiterleitung](https://docs.papermc.io/velocity/player-information-forwarding/)
- Globale Änderungen verlangen eine authentifizierte Discord-Anbindung, ein zugeordnetes Minecraft-Konto und bei jeder Aktion den aktuellen Rang Admin oder Owner. Die Paper-Berechtigung `badlion.anticheat.review` öffnet nur die lokale Prüfliste.
- Der vorhandene Windows-Monitor bleibt optional. Er erfasst Ladezähler des eigenen registrierten Prozesses. Das Java-Signal bleibt beratend. Ein separater privilegierter Dienst würde für das vorhandene Vertrauensmodell keinen eigenständigen Nachweis liefern. Microsoft-Signierung, Driver Verifier und ein Lauf mit aktiver Speicherintegrität stehen für einen Produktionstreiber aus. [Microsoft zur Treibersignierung](https://learn.microsoft.com/windows-hardware/drivers/dashboard/driver-signing-offerings) · [Microsoft zu HVCI](https://learn.microsoft.com/windows-hardware/test/hlk/testref/driver-compatibility-with-device-guard)

Die JSON-Falldatei gehört genau einer Dienstinstanz. Sie wird über eine begrenzte Warteschlange aktualisiert. Gleichzeitig schreibende Replikate erfordern eine transaktionale Datenbank. Die Replay-SHA-256-Datei erkennt Abweichungen zwischen Datei und Referenz. Ihre Aussagekraft hängt von der Aufbewahrung der Prüfsumme ab.


## Dashboard und Reparatur in 0.3.0-rc.1

Das Dashboard tauscht einen zweiminütigen Einmalcode gegen ein 15 Minuten gültiges HttpOnly-, Secure- und SameSite=Strict-Cookie. Der Dienst fragt die aktuelle Launcher-Rolle bei jedem privaten Zugriff erneut ab. Änderungen verlangen den Dashboard-Header. Der Launcher erhält den Einmalcode nach bestätigter Minecraft-Anmeldung.

Eine Reparatur verwendet die verwaltete Client-JAR aus einem signaturgeprüften Bundle. Der Download bleibt auf dem konfigurierten HTTPS-Release-Origin. Erst nach SHA-256-, SHA-1- und Größenprüfung wird die Datei im Paketcache ersetzt. Der Staging-Schlüssel besitzt keine Produktionsautorität.
