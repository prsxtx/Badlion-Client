# BAC-Monitor für Windows x64

Der Treiber zählt Windows-Image-Ladeereignisse des Prozesses, der das BAC-Gerät geöffnet hat. Der Client liest über einen festen IOCTL nur die beiden Zähler seiner eigenen Sitzung. Der Treiber gibt keine Adressen, Dateipfade oder Prozessdaten aus. Unter Windows protokolliert der Client nach der ersten Messung eine Zähleränderung als ergänzenden BAC-Hinweis. Das Startprofil berücksichtigt separat die DLLs, die die JVM bereits beim ersten BAC-Beitritt meldet. [Microsoft-Dokumentation zum Image-Load-Callback](https://learn.microsoft.com/windows-hardware/drivers/ddi/content/ntddk/nf-ntddk-pssetloadimagenotifyroutine)

Mit installiertem Windows Driver Kit und den Visual-Studio-C++-Tools für x64 erzeugt `./build-driver.ps1` den Prototyp unter `build/x64/BadlionBacMonitor.sys`. `./build-driver.ps1 -Package` legt das unsignierte INF-Paket mit Katalog unter `build/x64/package/` ab und prüft es mit `Inf2Cat` für Windows 10 ab Version 2004 und Windows 11 auf x64. Bei Bedarf wählt `-KitVersion` eine andere installierte WDK-Version aus. [Microsoft-Dokumentation zu Treiberpaketen](https://learn.microsoft.com/windows-hardware/drivers/develop/creating-a-primitive-driver)

Nach Installation eines freigegebenen Treibers lässt sich die Abfrage auf dem Windows-Client in `config/badlion-anticheat.properties` mit `windows-kernel-monitor=true` für Sitzungen mit signiertem Startprofil aktivieren. Wenn der Treiber fehlt, läuft die Prüfung der von der JVM gemeldeten Module weiter.

Der test-signierte x64-Build hat Laden, DLL-Erfassung, Zugriffsprüfung und Entladen in einer isolierten Windows Server 2022-VM bestanden. Vor der Auslieferung stehen die Prüfung unter aktivierter Speicherintegrität und die Microsoft-Treibersignierung aus. [Microsoft-Anforderungen an die Treibersignierung](https://learn.microsoft.com/windows-hardware/drivers/install/kernel-mode-code-signing-policy--windows-vista-and-later-)

`vm-probe.c` testet die Kernel-Schnittstelle im Windows-Gast. Der Test prüft die Ablehnung eines zu kleinen Ausgabepuffers, die Erfassung einer regulären System-DLL, den Zugriffsschutz für ein geerbtes Handle und die Zähler nach erneutem Öffnen. `run-vm-test.ps1` lädt den test-signierten Treiber in einer Wegwerf-VM, startet die Prüfung und schreibt `guest-test.json`. Eine Testsignatur ist für den isolierten Gast vorgesehen. [Microsoft-Dokumentation zu Testsignaturen](https://learn.microsoft.com/windows-hardware/drivers/install/test-signing-driver-packages)


## Status für 0.3.0-rc.1

Der WDK-Build und die Inf2Cat-Katalogprüfung wurden in einem getrennten Arbeitsordner erfolgreich wiederholt. Der letzte funktionelle Lauf mit geladenem Treiber betrifft das archivierte Artefakt aus dem Windows-Server-2022-Gast. Windows 10, Windows 11, Secure Boot, HVCI und Driver Verifier benötigen weitere Testläufe. [Abschlussbericht 0.3.0-rc.1](../BAC-0.3.0-REPORT.md)
