# BAC 0.3.0-rc.1

## Änderungen gegenüber 0.2.2-rc.1

| Bereich | Ergebnis |
|---|---|
| Erkennung | Acht lokale Beobachtungen in drei Kategorien. Die vier zusätzlichen Checks sind ausdrücklich experimentell. Zustandsverlauf, Ping-Variation, Konfidenz, zeitlich abnehmende Violations sowie die flüchtige Review-Warteschlange sind begrenzt. |
| Moderation | Paper bietet `/bacreview alerts`, `player UUID`, `history UUID`, `checks`, `save UUID` und `status`. Die vorhandene Leseberechtigung bleibt erhalten. Der zentrale Dienst speichert zusätzliche Notizen und Einspruchsentscheidungen im vorhandenen Format 2. |
| Dashboard | `/v1/bac/staff/` bietet Aktivzahlen für Sperren und Einsprüche, paginierte Audit-Historie, private Fälle und Notizen. Anmeldung über einen zwei Minuten gültigen Einmalcode aus dem Launcher. Jede Anfrage prüft den aktuellen Rang erneut. Annahme eines Einspruchs dokumentiert die Entscheidung. Die globale Entsperrung bleibt eine eigene Discord-Aktion. |
| Trust | Das einfache Profil und das signierte Startprofil ergeben unterschiedliche Zugangsbedingungen. Velocity kann `ENHANCED_VERIFIED` für einzelne geschützte Backends verlangen. Der Proxy-Konsolenbefehl zum Neuladen berücksichtigt eine Widerrufsliste von Profildateien. |
| Reparatur | Der normale Launcher-Start prüft die verwaltete Client-JAR aus dem signaturgeprüften Bundle. SHA-256, Größe und SHA-1 werden vor dem Ersetzen geprüft. Ein abgelehnter Download erhält die vorherige Datei. Benutzerdaten und nicht verwaltete Mods liegen außerhalb dieses Reparaturpfads. Der bisherige signierte Rollback-Kanal bleibt bestehen. |
| Replay | Ergänzt Angriffs- und Geschwindigkeitsereignisse, interpolierte Bewegungen, drehbare Ansicht, Check-Filter sowie einen Ping- und TPS-Verlauf. Die SHA-256-Prüfung bleibt erhalten. |
| Windows | WDK-Compiler und Inf2Cat wurden in einem getrennten Ausgabeordner ausgeführt. Build und Katalogprüfung ohne Fehler oder Warnungen. Das resultierende unsignierte Paket ist ein separates Laborartefakt. |

Die Änderungen befinden sich in `integrations/badlion-anticheat/{velocity,paper}`, `integrations/titans/src/service/cosmetics`, `packages/oneclient_app`, `packages/oneclient_polyplus` und `packages/oneclient_content`. `sign-staging-release.py` erstellt und prüft das lokale Staging-Manifest.

## Tests

| Prüfung | Ergebnis |
|---|---|
| Java | 34 Tests bestanden. Darin enthalten sind Signatur und Ablauf aller sieben vorhandenen Profile, die nachgestellte Legacy-Prüflobby und sechs nachgestellte moderne Logins. Zwei saubere Maven-Builds lieferten die gleichen JAR-Prüfsummen. |
| Velocity | Ein echter Start von Velocity 4.4.0 mit BAC, sieben signierten Profilen und geschütztem Staging-Backend war erfolgreich. Der Konsolenbefehl zum Profil-Widerruf ließ sich ausführen. |
| Node-Dienst | 77 Tests bestanden. Das Dashboard weist fehlende Rollen und erneut verwendete Codes ab. Rollenentzug sperrt eine bereits offene Sitzung. Interne Falldaten, Notizen und Einspruchsentscheidungen wurden lokal getestet. |
| Rust | 229 Tests in `oneclient_content` und 20 in `oneclient_net` bestanden. Die Reparaturprüfung weist fremde Release-Origins und veränderte Dateien ab. Der Launcher besteht `cargo check`. Die verwalteten Client-JARs für alle sieben Versionen ließen sich lokal anhand von Größe, SHA-256 und SHA-1 mit den vorhandenen Bundle-Einträgen abgleichen. |
| Abhängigkeiten | CycloneDX für Maven und Node erzeugt. OSV meldete bei 31 von 901 ausgewerteten öffentlichen Paketversionen Treffer. Diese enthalten Provided-Abhängigkeiten und Einträge aus dem gesamten Cargo-Workspace. Die Reichweite im tatsächlich betriebenen Build ist separat zu bewerten. Der Node-Produktionsbaum blieb im npm-Audit ohne Befund. |
| Replay-Viewer | Ein Test im simulierten Browser-DOM prüfte Dateiintegrität, Auswahl eines Spielers und Sprung zu einem Ereignis. |
| Windows | Inf2Cat hat das lokale Paket für die im Build-Skript ausgewählten x64-Ziele verarbeitet. Der frühere Gasttest für den archivierten Testtreiber bleibt der letzte Lauf mit geladenem Treiber. |

Die Modellmessung für 10 bis 1.000 simulierte Spieler steht in [BAC-PERFORMANCE.md](BAC-PERFORMANCE.md). Gemessen wurden reine Java-Modelle ohne Client, Paper-Welt oder Netz. Die Tests für normales Verhalten prüfen unter anderem wiederholte Treffer auf ein einziges Ziel, gewöhnliche Bodenbewegung sowie Ausschlüsse für Eis, Knockback, Teleport und niedrige TPS. Für Butterfly Clicking, Jitter Clicking, echtes 1.8.9-PvP, Legitim-Overlays und ViaVersion gibt es noch keine gemessenen Fehlerraten.

## Grenzen und Voraussetzungen

- Die acht Checks beobachten Signale. Vier davon sind experimentell. Die ausstehenden Kategorien und der Kalibrierungsstatus sind in [BAC-DETECTION-CHECKS.md](BAC-DETECTION-CHECKS.md) dokumentiert. `ENFORCE` lässt sich mit diesem Build nicht aktivieren.
- Die Kontrolloberfläche enthält zentrale Fall- und Einspruchsdaten. Eine registrierte Netzwerkliste, Live-Ansicht sämtlicher Proxy-Sitzungen, dauerhaft gespeicherte Check-Statistiken und eine zentrale Replay-Bibliothek stehen aus.
- Die bestehende Referenz deckt den freigegebenen Windows-Performance-Client ab. Zusätzliche Runtime- und Preset-Referenzen sowie separate Java-Runtime-Attestierung stehen aus. Auch ein signiertes Profil deckt nur den Vergleich der empfangenen Prüfwerte mit den freigegebenen Sollwerten ab.
- Client-FPS, Framezeiten, Launcher-Startzeit, echte Netzwerkbelastung, MSPT und ein vollständiger Durchlauf aller sieben Minecraft-Versionen mit Paper, ViaVersion und Testkonten stehen aus. Discord-Bot und Launcher-Dashboard-Kopplung wurden nicht gemeinsam in einem echten Test-Guild ausgeführt.
- Der Kandidat enthält die aktualisierten Launcher-Quellen mit erfolgreicher Typprüfung. Ein neuer signierter Windows-Installer ist Teil des späteren Rollouts.
- Windows 10, Windows 11, Secure Boot, HVCI mit aktivierter Speicherintegrität, Driver Verifier und Microsoft-Signierung sind offen. Die vorhandene Windows-Server-2022-VM mit dem alten Testtreiber deckt diese Konfigurationen nicht ab. [Microsoft zu HVCI](https://learn.microsoft.com/en-us/windows-hardware/test/hlk/testref/driver-compatibility-with-device-guard)

## Staging und Rollback

Velocity und Paper gemeinsam in einer eigenen Staging-Umgebung aktualisieren. Die vorhandenen Konfigurationen und Datenverzeichnisse beibehalten. Das Dashboard braucht HTTPS mit gültigem Zertifikat und denselben Dienst wie der Launcher. Für einen Rollback zuerst alte JARs und eine Kopie der Falldatei sichern. Neue Dashboard-Audit-Einträge vor einem Rückwechsel exportieren. Der frühere Web-Dienst kennt deren zusätzliche Aktionstypen nicht. [Einrichtung](README.md) · [Release-Prüfung](BAC-RELEASE-CHECKLIST.md)

Das Paket hat eine lokale Ed25519-Staging-Signatur. Eine Veröffentlichung und eine mit dem Produktionsschlüssel signierte Freigabe stehen aus.
