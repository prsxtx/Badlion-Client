# BAC-Bedrohungsmodell

| Risiko | Schutz im Kandidaten | Verbleibende Grenze |
|---|---|---|
| Manipulierter oder falscher Clientbericht | Freigegebene Dateiprofile, frische Challenges, unabhängige Ereignisse aus Paper | Clientberichte bleiben ein Signal des Clients. Hardwaregestützte Attestierung ist unimplementiert. |
| Veraltete Verifikation | Frist für Berichte, Profilablauf bei der Freigabe, Ablaufzeit für Paper und LuckPerms | Änderungen an zugelassenen Profilen werden beim Proxy-Neustart geladen. |
| Ausfall der zentralen Sperrliste | Vollständiger Abruf unter Zeit- und Größenlimit. Nur gültige Abrufe ersetzen den Snapshot. | Ausfall kann den Zugang zu geschützten Backends unterbrechen. |
| Falsche Moderationsrolle | Getrenntes Bot-Geheimnis, Zuordnung des Kontos, aktuelle Rangprüfung und persistente Fallhistorie | Betreiber pflegen Zuordnungen und Geheimnisse. Die Historie hat keine externe Signatur. |
| Fehlklassifikation legitimen Spielverhaltens | Mindest-TPS, Ping-Grenze, Teleportpause, zeitlicher Abbau und manuelle Prüfung | Paper-Ereignisse bilden Position und Trefferzeit bei Netzverzögerungen nur näherungsweise ab. |
| Replay beschädigt oder fehlt | Paper bestätigt nach Speicherung und erzeugt eine SHA-256-Datei. Der Proxy speichert eine bestätigte Rückmeldung separat. | Bei vorheriger Trennung ist der Paper-Ordner die maßgebliche Quelle zum Speicherstatus. |


## Ergänzende Grenzen in 0.3.0-rc.1

Ein Rollenentzug sperrt weitere sensible Dashboard-Anfragen sofort. Zuvor berechtigt gelesene Daten können bereits kopiert worden sein. Der Reparaturpfad prüft die Quelladresse und Dateiintegrität vor dem Ersetzen der verwalteten Client-JAR.
