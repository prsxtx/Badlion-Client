# Badlion Anti-Cheat

## Ziel und aktueller Stand

BAC prüft, ob der Minecraft-Client einer freigegebenen Installation entspricht. Client und optionaler Windows-Treiber erfassen die Prüfdaten lokal. Velocity entscheidet über den Zutritt zu BAC-geschützten Servern. Globale Sperren verwaltet der zentrale BAC-Dienst anhand von Entscheidungen der Launcher-Admins und Owner.

Der zentrale Dienst und das Serverpaket **0.2.1** wurden am 14. Dezember 2026 veröffentlicht. Die öffentliche API ist über HTTPS geprüft. Es gibt sieben signierte Windows-Referenzprofile für den Client-Build **0.1.58-bac.2**. Der Live-Beitritt über ein eigenes Velocity-/Paper-Netzwerk, die produktive Discord-Anbindung und die automatische Launcher-Auslieferung stehen aus. Der Kernel-Monitor hat den Basistest in einer Windows-Server-2022-VM bestanden. [Serverpaket 0.2.1](https://169.58.79.130/badlion/files/24967639a0d0a117715a91f8416ef4be2b7823a02a84a065cc2df9b150cb/Badlion-BAC-Server-0.2.1.zip)

## Aufbau

Der neuere Kandidat 0.3.0-rc.1 dokumentiert die Detection Engine, Trust Levels, das Staff-Dashboard und die Launcher-Reparatur im [Abschlussbericht 0.3.0-rc.1](BAC-0.3.0-REPORT.md).

Für den lokalen Kandidaten **0.2.2-rc.1** gelten zusätzlich die [Architektur](BAC-ARCHITECTURE.md), die [Check-Dokumentation](BAC-DETECTION-CHECKS.md) und der [Testbericht](BAC-TEST-REPORT.md). Die Einführung ist in der [Release-Prüfung](BAC-RELEASE-CHECKLIST.md) beschrieben.

```mermaid
flowchart LR
    R[Release-Station] -->|Signierte Referenzprofile| C[Minecraft-Client]
    R -->|Signierte Referenzprofile| V[Velocity-Proxy]
    K[Optionaler Windows-Kernel-Monitor] -->|DLL-Ladezähler| C
    V -->|Prüfanfrage| C
    C -->|Version und Prüfsummen| V
    V -->|Befristete Sitzungsfreigabe| P[Paper-Backend]
    D[Discord-Bot für Staff] -->|Moderationsentscheidung| B[Zentraler BAC-Dienst]
    B -->|Aktive Sperren| V
    B -->|Öffentliche Bannliste| L[Launcher-Reiter BAC]
    B -->|Bannmeldung| W[Discord-Webhook]
```

Die Verschlüsselung der öffentlichen API läuft über HTTPS. Für die Integrität der Referenzprofile dient eine Ed25519-Signatur. Client und Proxy haben den öffentlichen Prüfschlüssel. Der private Signierschlüssel gehört auf die Release-Station. Die Sitzungsfreigaben zwischen Velocity und Paper verwenden einen eigenen gemeinsamen Schlüssel. Der Discord-Bot hat wiederum einen separaten Schlüssel für Moderationsanfragen. [Konfiguration der Komponenten](README.md)

## Beitritt und laufende Prüfung

1. **BAC-Server auswählen.** Der Client beantwortet Prüfungen für konfigurierte BAC-Adressen. Velocity authentifiziert den Minecraft-Account im Online-Modus und prüft vor dem Zutritt zu geschützten Backends dessen UUID gegen die zentrale Sperrliste.
2. **Beim Login prüfen.** Bei modernen Minecraft-Versionen fordert Velocity den Bericht im Login an. In **1.8.9** führt der Proxy den Spieler zuerst in eine dedizierte Prüflobby. Nach erfolgreicher Prüfung leitet er ihn auf das ursprünglich gewählte Backend weiter. Die Prüflobby nimmt nicht am eigentlichen Spielbetrieb teil.
3. **Prüfbericht erstellen.** Der Client erfasst SHA-256-Prüfsummen der Minecraft- und geladenen Mod-JARs. Mit einem signierten Profil deckt die Prüfung zusätzlich ausgewählte JVM-Startoptionen, explizite Agentdateien und die nativen Dateien im Launcher-Verzeichnis ab. Unter Windows vergleicht der Client die von der JVM gemeldeten DLLs bereits beim ersten Beitritt mit der Referenz. Die Dateiprüfung läuft in einem Hintergrundthread.
4. **Prüfbericht bewerten.** Bei einem passenden Bericht und einer verfügbaren Sperrliste eröffnet Velocity eine befristete BAC-Sitzung. Jede Anfrage gilt nur für den entsprechenden Prüfvorgang. Paper kann die vom Proxy bestätigte Sitzung mit einem grünen Haken anzeigen.
5. **Etwa alle 30 Sekunden nachprüfen.** Auf geschützten Backends fragt Velocity den Client erneut ab. Für die Antwort sind 15 Sekunden vorgesehen. Eine gültige Antwort verlängert die Sitzung, und Paper erneuert gegebenenfalls Haken und Berechtigung. Bei Abmeldung oder Ablauf endet die Freigabe. [Client-Implementierung](../../oneclient-unified/modules/PolyPlus/src/main/kotlin/org/polyfrost/polyplus/client/serverapi/BadlionIntegrity.kt) · [Velocity-Implementierung](velocity/src/main/java/org/badlion/anticheat/velocity/BadlionAntiCheat.java)

| Ergebnis | Folge |
| --- | --- |
| Profil passt und Account ist zugelassen | Der Spieler darf das geschützte Backend betreten. Die Sitzung wird regelmäßig erneuert. |
| Datei fehlt, wurde verändert oder passt zu keinem freigegebenen Profil | Die Verifikation schlägt fehl. Eine beim Proxy eingegangene Profilabweichung wird als Fall festgehalten. |
| Bericht fehlt, ist ungültig oder kommt zu spät | Velocity verweigert den Zutritt oder beendet die laufende BAC-Sitzung. |
| Unbekannte Windows-DLL oder ein zusätzlicher Ladehinweis | Der Proxy kann einen zusammengefassten Hinweis speichern. Ein solcher Hinweis allein löst keinen Kick und keinen globalen Bann aus. |
| Eine globale Sperre ist aktiv | Velocity verweigert den BAC-Zutritt. Wird die Sperre während des Spiels erkannt, wird die geschützte Sitzung beendet. |
| Die zentrale Liste konnte seit rund 60 Sekunden nicht erfolgreich aktualisiert werden | Der BAC-Zutritt bleibt gesperrt, bis wieder eine frische Liste vorliegt. Velocity versucht normalerweise alle 15 Sekunden, die Liste neu zu laden. |

Die Prüfregeln betreffen die Client-Installation. Bewegungen und Treffer werden im BAC-Prüfablauf nicht bewertet. Eine freigegebene Sitzung bestätigt den erfolgreichen Abgleich. Sie ist kein vollständiger Nachweis für den Zustand des Arbeitsspeichers oder die Abwesenheit sämtlicher Manipulationen. Ein DLL-Hinweis kann auch von einem legitimen Treiber oder Overlay stammen.

## Signierte Referenzprofile und Client-Updates

Eine Referenz beschreibt einen konkreten freigegebenen Build samt Mod-Auswahl und Startumgebung. Die sieben vorhandenen Profile gehören zu **1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 und 26.3**. Sie wurden unter **Windows x64 mit Java 25** für die geprüfte **Performance-Variante** erstellt. Auf modernen Versionen enthält die Prüfinstallation die Pflichtabhängigkeit Not Enough Crashes. Die 26.3-Referenz enthält wegen eines Startfehlers kein Iris 1.11.7. Andere Presets, Mod-Sätze und Plattformen müssen mit ihren eigenen Referenzen geprüft werden.

1. Freigegebenes Clientpaket und dessen Mod-Dateien anhand der Release-Prüfsummen kontrollieren.
2. Den Client isoliert mit der vorgesehenen Java-Version und dem exakten Mod-Satz starten. Den Entwurf und das Startprotokoll erfassen.
3. Den Entwurf prüfen, mit dem Release-Schlüssel signieren und seine Gültigkeit festlegen. Bei den vorhandenen Profilen wurden 90 Tage verwendet.
4. Dasselbe `.bac`-Profil für den Client und Velocity bereitstellen. Auf dem Client liegt es in `config/badlion-bac-profiles/`, auf Velocity in `plugins/badlion-anticheat/profiles/`.
5. Beim Update das neue Profil vor dem neuen Client aktivieren. Während der Umstellung können beide explizit freigegebenen Versionen gültig sein. Vor Ablauf oder bei Änderungen an geprüften Dateien ein neues Profil erzeugen. Das letzte verifizierte Paket und Profil für die Rückkehr zur vorherigen Version aufheben.

Für eine strikte Freigabe werden `require-signed-profile=true` im Client und `require-signed-profiles=true` in Velocity gesetzt, sobald die benötigten Profile verteilt und getestet sind. Ältere `.properties`-Profile unterstützen den Übergang. [Profilverwaltung und Signierung](README.md#signierte-startprofile)

## Windows-Kernel-Monitor

Der optionale x64-Treiber beobachtet Image-Ladeereignisse des eigenen Minecraft-Prozesses ab dem Öffnen seines Geräts. Er liefert Zähler für geladene Images und DLLs. Der Zugriff ist auf den Prozess begrenzt, der das Gerät geöffnet hat. Der Client behandelt einen Anstieg seit der ersten Messung als zusätzlichen Hinweis. Bereits vor dem Öffnen geladene DLLs deckt der JVM-Abgleich ab, soweit die JVM sie meldet. Bei fehlendem Treiber läuft die Prüfung im normalen Windows-Client weiter.

Im VM-Test haben Laden, Zählen einer regulären DLL-Nachladung, Ablehnen eines fremden Prozesses mit geerbtem Handle und Entladen funktioniert. Vor der Auslieferung folgen Windows-Tests mit aktivierter Speicherintegrität, ein Test des optionalen Java-Anschlusses mit geladenem Treiber sowie die Microsoft-Signierung. Die Freigabe umfasst auch Start, Deaktivierung und saubere Deinstallation. [Treiber und VM-Test](windows-kernel/README.md) · [Microsoft-Anforderungen an Signierung](https://learn.microsoft.com/windows-hardware/drivers/install/driver-signing) · [Microsoft-Hinweise zur Speicherintegrität](https://learn.microsoft.com/windows-hardware/drivers/driversecurity/implement-hvci-compatible-code)

## Rollen, Sperren und Daten

| Beteiligter | Zugriff und Aufgabe |
| --- | --- |
| Spieler | Sehen im Launcher-Reiter **BAC** die öffentlichen aktiven Sperren. Die API liefert Minecraft-Namen, UUID, Erstellungszeit und Ablaufdatum. |
| Betreiber eines BAC-Netzwerks | Legen geschützte Backends fest und prüfen lokale Fälle mit `/bac info <UUID>`. Paper kann über LuckPerms einen temporären, ausdrücklich konfigurierten Node vergeben. Die Berechtigung läuft mit der BAC-Sitzung ab. |
| Launcher-Admin oder Owner | Können nach Freischaltung der Discord-Anbindung mit `/bac ban` und `/bac unban` globale Fälle bearbeiten. Der Dienst prüft die Discord-Zuordnung und bei jeder Aktion den aktuellen Launcher-Rang. |
| Zentraler Dienst | Speichert Moderationsfälle und veröffentlicht aktive Sperren. Der Bann gilt in der aktuellen Implementierung für 365 Tage, sofern er nicht vorher aufgehoben wird. Ein konfigurierter Discord-Webhook erhält den Bann-Grund und das Ende der Sperre. |

Der globale Eintrag entsteht durch eine autorisierte Moderationsaktion. Dem lokalen Proxy stehen Mod-IDs, betroffene Prüfsummen und zusammengefasste DLL-Hinweise zur Verfügung. Lokale DLL-Dateipfade bleiben auf dem Client. Interne Moderationsdaten und Bann-Gründe bleiben außerhalb der öffentlichen Liste. Eine fehlerhafte Installation kann repariert werden, ohne dafür einen globalen Bann zurücknehmen zu müssen. [Öffentliche BAC-Liste](https://169.58.79.130/v1/bac/bans?page=1) · [Moderationslogik](../titans/src/service/cosmetics/bac.mjs)

**Replay ist in Arbeit.** Das optionale Paper-Modul kann auf dem eigenen Backend einen kurzen Verlauf von Positionen und ausgewählten Spielereignissen puffern. Erkennt Velocity einen neuen globalen Bann für einen dort aktiven Spieler, kann es die lokale Speicherung anfragen. Der erzeugte Fall lässt sich mit dem mitgelieferten Viewer öffnen. Eine Replay-Anfrage und eine erfolgreich geschriebene Datei sind getrennte Prüfpunkte. Das Replay dient der Nachprüfung und ist für die Client-Verifikation optional. [Replay-Anleitung](README.md#lokale-replay-beweise)

## Plan für die vollständige Freigabe

| Phase | Umsetzung | Abnahme |
| --- | --- | --- |
| 1. Zentraler Dienst | BAC-API auf dem vServer betreiben und Serverpaket bereitstellen. | Erledigt. Die Sperr-Endpunkte antworten per HTTPS, externe Moderationsanfragen werden abgewiesen, und das Serverpaket ist per SHA-256 geprüft. |
| 2. Testnetz anbinden | Velocity-Plugin installieren, Online-Modus und geschützte Backends konfigurieren, 1.8.9-Prüflobby einrichten sowie das Paper-Plugin und dessen gemeinsamen Sitzungsschlüssel hinterlegen. | Erfolgreicher moderner Login und 1.8.9-Lobbyablauf. Backends sind nur über den Proxy erreichbar. Haken und optionale LuckPerms-Berechtigung verschwinden nach Sitzungsende. |
| 3. Discord freischalten | Bot-Key hinterlegen, genehmigte Discord-IDs den Minecraft-UUIDs der Launcher-Admins und Owner zuordnen und den Webhook für den Moderationskanal konfigurieren. | Autorisierter Testbann und Entbannung eines eigenen Testkontos werden in Discord, in der öffentlichen Liste und auf dem geschützten Testserver korrekt sichtbar. Der normale Benutzer und der lokale Betreiber können keine globale Sperre auslösen. |
| 4. Client-Rollout | Die sieben signierten Profile für die vorgesehenen Startvarianten ausliefern und den Launcher-Reiter BAC im Release-Build prüfen. Weitere Presets nur mit passenden Referenzen freigeben. | Alle sieben Versionen bestehen echten Beitritt, Folgeprüfung und Serverwechsel. Geänderte oder abgelaufene Profile werden korrekt abgewiesen. Legitime Overlays bleiben im Test spielbar. Die Rückkehr zum vorherigen Paket funktioniert. |
| 5. Kernel separat qualifizieren | Windows 10 und Windows 11 auf x64 mit aktivierter Speicherintegrität testen, Kompatibilität und Stabilität prüfen und die Microsoft-Treibersignierung abschließen. | Der signierte Treiber lädt unter regulären Windows-Sicherheitseinstellungen. Client mit und ohne Treiber, sauberes Deinstallieren und längere Spielsitzungen bestehen den Test. |
| 6. Betrieb und Fehlerfälle | Fehlgründe verständlich anzeigen, Ablauf der Profile überwachen, Rollenänderungen und Sperrlisten-Ausfall testen. Sollwerte für Startzeit, Prüfdauer und Framezeiten aus dem Testnetz festhalten. | Support kann Installationsfehler, vorübergehende Dienstprobleme, globale Sperren und bloße DLL-Hinweise unterscheiden. Die Auslieferung hat nachvollziehbare Freigabe- und Rückrollnachweise. |

Der nächste offene Schritt ist ein kontrollierter End-to-End-Test auf dem vorgesehenen Minecraft-Netzwerk. Für das Forwarding gelten die Einstellungen der eingesetzten Serverversion. [Velocity-Forwarding](https://docs.papermc.io/velocity/player-information-forwarding/)
