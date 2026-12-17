# BAC 0.4.0-rc.1

Stand 15. Dezember 2026. BAC 0.4.0-rc.1 ist als signierte Vorschau verfügbar. Das Serverpaket enthält die Plugins für Velocity und Paper sowie sieben signierte Windows-x64-Startprofile. Der Downloadindex verweist auf die geprüften Client-Builds. Der aktive Launcher-Katalog und der produktive BAC-Dienst verwenden weiterhin ihre bisherigen Versionen. [Serverpaket](https://169.58.79.130/badlion/files/f91f502eddf18b290845102a2820c89d57afeafa6710bdc7f29b0bdf2c288f53/Badlion-BAC-0.4.0-rc.1-Preview.zip) · [Signierter Downloadindex](https://169.58.79.130/badlion/bac-preview.json)

Alle sieben veröffentlichten Client-Instanzen ließen sich aus der signierten Basis und den Vorschau-Downloads rekonstruieren. Die Vorschau für 26.3 startet mit dem Vanilla-Hauptmenü und ließ sich unter OpenGL und Vulkan prüfen. Die Fehlerursache im Badlion-Hauptmenü und die authentifizierten Beitrittstests stehen aus. [Staging-Nachprüfung](BAC-0.4.0-STAGING-FOLLOWUP.md)

## Änderungen gegenüber 0.3.0-rc.1

| Bereich | 0.3.0-rc.1 | 0.4.0-rc.1 |
|---|---|---|
| Paper | 8 Beobachtungen, davon 4 experimentell | 11 Beobachtungen, davon 7 experimentell. Feste Check-IDs, Reifegrad im Staff-Befehl, MSPT in den Befunden und im Replay |
| Client-Integrität | Minecraft- und Mod-JARs, JVM-Optionen und verwaltete native Bibliotheken | Zusätzlich optionale statische SHA-256-Werte für Java-Version, Java-Executable, JVM-Bibliothek und das Modul-Image. Dateimessungen prüfen Größe und Metadaten vor und nach dem Lesen. |
| Release-Freigaben | Signierte Startprofile, Widerruf anhand einer Profildatei | Überlappende Ed25519-Schlüssel für Startprofile und Widerruf anhand der Client-SHA-256 über alle Profile hinweg. Optionaler Runtime-Profilzwang pro geschütztem Backend. |
| Reparatur | Ein Reparaturpfad für die Client-JAR | Die aus dem Bundle normalisierte Client-ID erreicht den Reparaturpfad. Er prüft zusätzlich die eigene Resourcepack-Font-Fix-JAR und verwendet SHA-1 und SHA-256 aus einem Dateidurchlauf. |
| Windows | Archivierter Test auf Windows Server 2022 | Zusätzliche Eingabe- und Bereichsprüfungen im Treiber, neuer WDK-Build und manueller VM-Katalog |
| Moderation | Staff-Dashboard, Einspruch, lokales Replay und Discord-Anbindung | Die vorhandenen Befunde und Replays können MSPT enthalten. Globale Sanktionen bleiben autorisierten Staff-Entscheidungen vorbehalten. |

Der Launcher verwendet für die beiden reparierbaren Mod-Artefakte aktive Einträge aus einem bereits geprüften signierten Bundle. Er akzeptiert die unveränderliche Datei-URL am Release-Origin und prüft Größe, SHA-256 und SHA-1 vor der atomaren Cache-Ersetzung. Ein Fehler beim Laden oder Prüfen lässt die vorhandene Datei bestehen. Andere Dateien und frei installierte Mods gehören nicht zum Reparaturpfad. Ein vollständiger Reparaturdialog für Minecraft-Dateien, Java, native Bibliotheken und Startprofile steht aus.

## Sitzungsvertrauen

| Status | Voraussetzung |
|---|---|
| `UNVERIFIED` | Kein gültiger BAC-Sitzungsnachweis vorhanden |
| `VERIFYING` | Die Legacy-Prüflobby wartet auf den Sitzungsnachweis |
| `CLIENT_VERIFIED` | Minecraft-Online-Authentifizierung und ein aktueller, vom Proxy akzeptierter Profilabgleich |
| `ENHANCED_VERIFIED` | Zusätzlich gültige Signatur des abgeglichenen Startprofils |
| `DEGRADED` | Der Proxy kann den globalen BAC-Sperrstatus derzeit nicht bestätigen |
| `EXPIRED` | Abgelaufene oder inzwischen nicht mehr freigegebene Sitzung bzw. Profilfreigabe |
| `REJECTED` | Keine Minecraft-Online-Authentifizierung oder zentraler BAC-Bann für den Account |

Eine signierte Java-Dateifreigabe beschreibt die Dateiprüfung, die diese Sitzung bestanden hat. Die Prüfung umfasst keine vertrauenswürdige Attestierung des laufenden Speichers. Native Laufzeitbeobachtungen und die Treiberverfügbarkeit sind Hinweise für die Prüfung. Sie erhöhen die Vertrauensstufe nicht. Der Proxy akzeptiert zur Schlüsselrotation vorab eingebaute Schlüssel. Eine produktive Schlüsselrotation und das neue Signieren offizieller Freigaben stehen aus. [Architektur](BAC-ARCHITECTURE.md)

## Detection und Kalibrierung

| Neuer Check | Evidenz im Test | Reifegrad |
|---|---|---|
| `STABLE_TARGET_LOOK_ANGLE` | Geometrietest mit einem Ziel innerhalb der Toleranz, einem deutlichen Winkelabstand und ungültiger Eingabe | EXPERIMENTAL |
| `PLACEMENT_SUPPORT_DISTANCE` | Geometrietest der Blockgrenzen und Mock-Paper-Ereignisse mit normalem bzw. sehr großem Abstand | EXPERIMENTAL |
| `CONTAINER_CLICK_WITH_MOVEMENT` | Zwei Modelltests zu kurzem Anlaufen, normaler Bewegung, bestätigtem Zeitfenster und Kontextunterbrechung | EXPERIMENTAL |

Die drei Checks haben je null auswertbare legitime Live-Spielstichproben. Eine False-Positive-Quote lässt sich daraus nicht bestimmen. Ein zusätzlicher Bewegungstest prüft, dass hohe MSPT auch bei nominalen TPS neue Beobachtungen unterdrücken. Bestehende Beobachtungen bleiben im jeweiligen dokumentierten Reifegrad. Keiner der elf Checks hat den Status `VALIDATED`. Die serverseitige Prüfung läuft standardmäßig ausgeschaltet und ist pro Check konfigurierbar. ENFORCE ist gesperrt.

Versionsgenaue Bewegungsvorhersage, verlässliche AntiKnockback-, AimAssist-, Criticals-, AutoClicker- und KillAura-Modelle sowie ein eigenes Paket-Zustandsmodell stehen aus. Die Analyse nutzt beobachtbare Paper-Ereignisse. Reale Daten für legitime Spieltechniken, Knockback-Varianten und Versionsübersetzung fehlen. [Check-Referenz](BAC-DETECTION-CHECKS.md) [Kalibrierung und Testmatrix](BAC-STAGING.md)

## Tests

| Bereich | Ergebnis |
|---|---|
| Automatisierte Java-Tests | 43 bestanden. Die Suite prüft signierte Profile, Rotation und Widerruf, simulierte Velocity-Sitzungen, Paper-Adapter, Beobachtungsmodelle und Replay. |
| Dienst und Replay-Viewer | 77 Node-Diensttests und 1 Viewer-Test bestanden. |
| Launcher | 230 Tests in `oneclient_content` und 20 in `oneclient_net` bestanden. `cargo check` für `oneclient_app` abgeschlossen. |
| Eigenständige Java-Dateiprüfung | Temporäre Testdateien, falsches Installationsverzeichnis und leere Datei geprüft. Das tatsächlich gestartete Java 25 lieferte zehn konsistente Messungen. |
| Velocity | Echter lokaler Start von Velocity 4.4.0 mit dem Kandidaten, Reload der Profile, Status bei nicht erreichbarem Blocklistendienst und geordnetes Herunterfahren. |
| Minecraft | Sieben Client-JARs gebaut. Sechs Clients starteten im isolierten Performance-Setup bis zum OneConfig-Renderer und exportierten Java-Referenzdaten. In 26.3 startete der Renderer, der Prozess endete vor dem Export. |

Der abschließende Stand umfasst 371 bestandene automatisierte Java-, Node- und Rust-Tests ohne fehlgeschlagenen Test in diesen Suiten. Der Laufzeitprobe und den lokalen Startprüfungen liegen eigene Nachweise bei.

| Minecraft | Start mit lokalem Kandidaten | Runtime-Profilentwurf |
|---|---|---|
| 1.8.9 | Bestanden | 31 Dateifingerabdrücke |
| 1.21.1 | Bestanden | 52 Dateifingerabdrücke |
| 1.21.10 | Bestanden | 51 Dateifingerabdrücke |
| 1.21.11 | Bestanden | 53 Dateifingerabdrücke |
| 26.1.2 | Bestanden | 50 Dateifingerabdrücke |
| 26.2 | Bestanden | 52 Dateifingerabdrücke |
| 26.3 | Renderer initialisiert. Der Prozess endet mit Windows-Status `0xC0000005`, auch beim Wiederholungstest der Vorversion im selben Setup. | Offen |

Die vorhandenen sieben signierten Profile für den früheren Client wurden verifiziert und können für den bisherigen Profilabgleich weiter genutzt werden. Die neuen Entwürfe beziehen sich auf die neuen Client-Hashes. Die neue Testmatrix enthält keine authentifizierten Beitritte, realen Backend-Wechsel oder Tests mit einem echten Paper-/ViaVersion-/LuckPerms-Verbund. Verfügbare isolierte Testkonten und ein einsatzbereiter eigener Staging-Verbund sind für diese Freigabeschritte erforderlich.

## Gemessene Performance

| Prüfung | Messung |
|---|---|
| 1.000 simulierte Spieler, 2.000 Zeitschritte | 0,0670 ms p95 im kleinen Modell mit bisherigen Eingängen. Mit ergänzter Bewegung und Winkelprüfung 0,0735 ms p95. |
| Statische Runtime-Dateiprüfung auf Windows | 119,894 ms Median und 153,629 ms p95 aus zehn warmen Messungen. Das Modul-Image umfasste 142.288.106 Bytes. |

Der Modelltest misst Java-Code im Einzelprozess. Reale Paper-MSPT, Velocity-Auslastung, Netzlast, FPS, Framezeiten, Client-CPU/RAM, Launcher-Startdauer, Replay-Speicher und Backend-Latenz stehen aus. Die dokumentierte Staging-Matrix enthält die entsprechenden A/B-Läufe. [Staging-Ablauf](BAC-STAGING.md)

## Abhängigkeiten

CycloneDX-Inventare liegen für die BAC-Maven-Module, den Node-Dienst und den gesperrten Cargo-Graph für den Windows-x64-Launcher vor. Das Maven-Inventar umfasst 88 Komponenten mit Provided-Abhängigkeiten. Die ausgelieferten Plugin-JARs enthalten die BAC-Klassen und das gemeinsam genutzte BAC-Modul. Die Serverplattform stellt ihre Abhängigkeiten bereit. Das Rust-Inventar enthält 587 Komponenten im ausgewählten Buildgraph. Das produktive npm-Audit meldete für den Node-Dienst null Treffer.

Von den 31 Paketversionen aus der vorigen OSV-Erhebung liegen sechs im Maven-Abhängigkeitsbaum, 20 im normalen Windows-Launcher-Graph und fünf außerhalb des Windows-Launcher-Graphs. Die Einstufung beruht auf den Abhängigkeitsgraphen. Die Erreichbarkeit betroffener Funktionen sowie kompatible Updates der betroffenen Plattform- und Rust-Bibliotheken bleiben vor der Freigabe offen. `dependency-qualification.json` enthält die Zuordnung je Paket.

## Windows-Qualifizierung

Der aktuelle WDK-Build und Inf2Cat für die vorgesehenen Windows-x64-Ziele sind erfolgreich. Der aktuelle Treiber wurde nicht geladen. Der frühere Gasttest auf Windows Server 2022 gilt für das archivierte Binärartefakt. Für Windows 10, Windows 11, Secure Boot, HVCI, Driver Verifier sowie Installation und Deinstallation fehlen Läufe mit dem signierten Kandidaten in autorisierten VMs. [Prüfkatalog](windows-kernel/BAC-WINDOWS-QUALIFICATION.md)

## Freigabeschritte

1. Behebe den nativen Abbruch im Badlion-Hauptmenü von 26.3. Prüfe den Java-Export erneut, wenn die Korrektur den signierten Client- oder Runtime-Hash ändert.
2. Durchlaufe alle sieben Versionen mit echten Testkonten am eigenen Staging-Verbund. Prüfe dabei Login, Sitzungswechsel, Widerruf, Ausfälle, LuckPerms, Client-Reparatur und Rollback.
3. Kalibriere jede zu aktivierende Beobachtung mit belegten legitimen Sitzungen. Erfasse reale Server-, Client- und Backend-Messwerte unter vergleichbaren Bedingungen.
4. Kläre offene Abhängigkeitsbefunde, teste Moderation, Replays und Einsprüche praktisch und signiere die offiziellen Artefakte. Die Freigabeentscheidung erfolgt getrennt für Plugins und den optionalen Treiber.

Eine mandantengetrennte Netzwerkverwaltung und zentrale Replay-Beweisbibliothek sind offen. Die bestehende Replay-Aufzeichnung speichert Beweise lokal. Die vorhandene Dienstintegration wurde nicht auf den vServer übertragen.

Das ursprüngliche lokale Staging-Archiv verwendete einen temporären Ed25519-Schlüssel. Die veröffentlichte Vorschau verwendet den hinterlegten Release-Schlüssel für das Paketmanifest, den Downloadindex und die sieben Startprofile. Die Freigabeprüfungen für den regulären Launcher-Kanal bleiben offen.
