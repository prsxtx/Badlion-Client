# Launcher-Ränge in 2.9.19

User, Insider, Mod, SrMod, Admin, Twitch, YouTube, Beta, VIP, Insider+ und Owner werden mit Namen, Farbe und Symbol dargestellt. Die gemeinsame Darstellung wird im Kontowechsel, im Kontrollzentrum und in den Kontoeinstellungen verwendet. Die interne ID von Insider+ bleibt `insiderplus`.

Acht Rust-Prüfungen bestätigen die Zuordnung zum gemeinsamen Rangkatalog, stabile JSON-IDs, Farben, Kontobindung, Ablaufzeiten und die Trennung von gespeicherter Anzeige und aktueller Freigabe. Die native Freya-Prüfung lädt elf Rangbilder, rendert alle Namen ohne Abschneiden und prüft zusätzlich die unbestätigte Insider+-Anzeige. Der Screenshot steht unter `oneclient-unified/build/logs/launcher-2.9.19-rank-badges.png`.

Der mit dem bestehenden Update-Schlüssel signierte NSIS-Installer enthält dieselbe EXE wie der geprüfte Build. Der veröffentlichte Feed, der vollständige Installer-Download und der öffentliche Rangkatalog wurden anschließend über HTTPS geprüft. Das automatische Update installierte 2.9.19 auf diesem Rechner. Die installierte EXE stimmt per SHA-256 mit dem Build überein; das erneut geöffnete Launcher-Hauptfenster wurde beobachtet. Eine neue Anmeldung mit einem echten Microsoft-Konto wurde für diese Freigabe nicht durchgeführt.

Build- und Testnachweise stehen unter `oneclient-unified/build/logs/launcher-2.9.19-*`, die Freigabe in `launcher-2.9.19-release.json`. Der erste Release-Build und die Testbibliotheken wurden wegen des freien Speicherplatzes im Build-Verzeichnis `D:\CodexBuild\OneLauncher-main\launcher-2.9.19` erzeugt. Die vorherige EXE ist unter `%LOCALAPPDATA%\BadlionRelease\TitansVServer\checks\launcher-2.9.18-rollback.exe` gesichert; der zuvor veröffentlichte Installer bleibt ebenfalls erhalten.
