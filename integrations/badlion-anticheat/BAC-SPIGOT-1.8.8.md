# BAC für Spigot 1.8.8

Das Paket enthält das Spigot-Backend-Plugin für Java 8 sowie das passende BAC-Plugin für Velocity. Velocity prüft den Badlion-Client und die globale Sperrliste. Spigot erhält die bestätigte Sitzung, zeigt einen grünen Haken und kann eine optionale, befristete Berechtigung vergeben. Für die Legacy-Verbindung ist der geprüfte Minecraft-Client 1.8.9 vorgesehen.

1. Installiere `badlion-anticheat-spigot-0.4.0-rc.2.jar` im Ordner `plugins` des Spigot-Servers. Ersetze die bisherige BAC-JAR auf Velocity durch `badlion-anticheat-velocity-0.4.0-rc.2.jar`. Behalte bei einem Update die vorhandenen BAC-Konfigurationen und Profile.
2. Registriere den Spigot-Server in Velocity. Trage denselben Servernamen in `plugins/badlion-anticheat/config.properties` unter `protected-servers` und `legacy-backend-servers` ein. Die vorhandene Prüflobby für 1.8.9 bleibt ein separater Server.
3. Hinterlege einen privaten Schlüssel aus 32 zufälligen Bytes als 64 Kleinbuchstaben-Hexzeichen in beiden Konfigurationen unter `backend-key`. Auf Spigot liegt die Datei unter `plugins/BadlionAntiCheat/config.yml`. Lass den Schlüssel bei einem bestehenden, funktionsfähigen Setup auf Velocity und im Backend übereinstimmen.
4. Stelle das Velocity-Forwarding für dieses Netzwerk auf Legacy oder BungeeGuard ein und aktiviere auf Spigot `settings.bungeecord: true` in `spigot.yml`. Der Spigot-Port muss ausschließlich für den Proxy erreichbar sein. [Velocity-Forwarding](https://docs.papermc.io/velocity/player-information-forwarding/) · [Absicherung der Backends](https://docs.papermc.io/velocity/security/)
5. Lade die signierten Client-Referenzprofile auf Velocity. Trage den BAC-Host im Client unter `servers=` in `config/badlion-anticheat.properties` ein. Starte die Komponenten neu und melde dich mit einer freigegebenen Badlion-1.8.9-Instanz an.

`allowed-permission` erlaubt genau den entsprechenden Node aus der bestätigten Velocity-Sitzung. `luckperms-permission` vergibt mit installiertem LuckPerms v5 einen lokalen temporären Node. Beide Einträge sind standardmäßig leer. BAC räumt seine Berechtigungen bei Ablauf, Logout und Deaktivierung auf. Der Haken am Namensschild setzt das Standard-Scoreboard und einen freien Team-Eintrag voraus.

Replay-Aufnahmen und die Paper-Beobachtungschecks stehen für Spigot 1.8.8 noch aus. Globale Banns werden weiterhin zentral verwaltet und von Velocity durchgesetzt.
