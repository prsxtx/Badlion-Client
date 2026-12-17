# Release-Prüfung

Für 0.3.0-rc.1 die [Kandidatenprüfung](BAC-0.3.0-REPORT.md) verwenden. In Staging wird das Dashboard über den Launcher-Einmalcode aufgerufen. Kopplung, Rollenentzug und Einspruchsentscheidung vor einer Produktionseinführung mit Testkonten prüfen. Für Builds mit Produktionstrust ist der offizielle Release-Schlüssel erforderlich.

1. Maven-Build und Diensttests aus [BAC-TEST-REPORT.md](BAC-TEST-REPORT.md) ausführen. Die zwei Plugin-JARs stammen aus demselben Build. SHA-256-Werte sichern.
2. Den zentralen Dienst mit einer Kopie der Falldatei auf einer Testinstanz starten. Aktive Fälle und private Historie vor und nach dem ersten Schreibzugriff abgleichen. Alte Dienstversion und Falldatei gemeinsam sichern. Der Vorgänger liest nur Format 1. Ein Rollback nach der Migration benötigt die Sicherung und eine eigene Übernahme für seither entstandene Entscheidungen.
3. Beide Plugin-JARs in einer isolierten Velocity-/Paper-Umgebung aktualisieren. Konfiguration, Geheimnisse, Fälle und Replays behalten. Den aktiven Profile-Satz laden. [Einrichtung](README.md)
4. 1.8.9-Lobby und moderne Logins einschließlich Serverwechsel, Ausfall der Sperrliste, Neustarts und Ablauf der Berechtigungen prüfen. Den Beobachtungsmodus bei Bedarf auf dem Testserver aktivieren.
5. Discord-Bot im Test-Guild mit separatem Schlüssel und verifizierter Staff-Zuordnung registrieren. Ban- und Unban-Versuche für Admin, Owner und normale Rollen ausführen. Webhook und Launcher-Einspruch mit eigenen Testkonten prüfen.
6. Einen Kernel-Build erst nach erfolgreicher Prüfung unter den vorgesehenen Windows-Versionen und nach Microsoft-Signierung verteilen. [Microsoft-Signierungsoptionen](https://learn.microsoft.com/windows-hardware/drivers/dashboard/driver-signing-offerings)
7. Mit ausdrücklicher Freigabe ausrollen und die vorigen Artefakte sowie ihre Daten sichern. Der aktuelle Stand ist ein lokaler Entwicklungsbuild.
