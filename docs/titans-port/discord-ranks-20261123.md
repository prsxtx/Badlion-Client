# Discord-Ränge vom 23. November 2026

Der bestehende Bot und Rangdienst auf dem vServer unterstützen nun User, Insider, Mod, SrMod, Admin, Twitch, YouTube, Beta, VIP, Insider+ und Owner. Der interne Schlüssel von Insider+ bleibt `insiderplus`.

Der Anzeigename wurde im gemeinsamen Rangkatalog, im Launcher-Quellcode sowie in beiden Bot-Quellkopien aktualisiert. Der anschließende Launcher-Release 2.9.19 veröffentlicht die elf Rangnamen und Abzeichen einschließlich Insider+. Die Client-JARs bleiben auf Release 0.1.43.

Auf dem vServer wurden ausschließlich `ranks.mjs` und `discord/rank_command.py` ersetzt. Beide Container wurden neu gebaut und gestartet. Bestehende Daten, Konfigurationen und Zugangsdaten wurden beibehalten. Der Installer sichert die beiden bisherigen Quellen und kann bei einem Fehler die vorherigen Container-Images wieder einsetzen.

Die Offline-Prüfungen verwenden die installierte discord.py-Version und bestätigen elf Choices, die Bezeichnung Insider+, private Antworten, Serverbindung und Berechtigungen. Der Rangdiensttest prüft Zuweisung, Speicherung, erneutes Laden, Ablauf und ungültige Eingaben in einem temporären Datensatz. Die anschließende Discord-API-Prüfung bestätigt alle elf Choices und unveränderte IDs der Befehle `/rang`, `/titans` und `/premium`. Der öffentliche Rangkatalog und Health-Endpunkt sowie die Prüfsummen beider Live-Quellen sind geprüft.

Der Nachweis steht in `integrations/titans/deploy/discord-ranks-20261123/deployed.json`, die registrierten Choices in `discord-after.json` im selben Verzeichnis.
