# BAC-Protokoll

- **Minecraft 1.8.9.** Der Proxy führt den angemeldeten Spieler in die getrennte Prüflobby und sendet die Challenge über `Badlion|Check`. Der Zielserver folgt nach erfolgreicher Antwort.
- **Moderne Versionen.** Der Client erhält die Challenge im Login und beantwortet regelmäßige Play-Nachprüfungen. Der Bericht enthält Spielversion und begrenzte Schlüssel-Hash-Paare. Die serverseitige Sitzung hält höchstens eine offene Challenge.
- **Ablauf.** Nach rund 30 Sekunden wird erneut geprüft. Die Sitzung endet spätestens 45 Sekunden nach dem letzten Erfolg oder früher mit Ablauf des Profils. Beim Anwenden einer schon empfangenen Antwort gilt die ursprüngliche Frist.
- **Backend.** Der HMAC-SHA-256-Grant enthält UUID, Ablauf und Bedeutung. Paper erhält Freigaben innerhalb der noch gültigen Velocity-Sitzung und Frischefrist der Sperrliste. Replay-Speicherbestätigungen mit `badlion.replay.saved.` kommen vom aktuell verbundenen Backend. Für diese Bestätigung beide Plugins gemeinsam aktualisieren.
- **Sperrliste.** Der HTTPS-Endpunkt liefert kanonische UUID-Zeilen. Velocity akzeptiert höchstens 740.000 Byte und sieben Sekunden für den vollständigen Abruf.
- **HTTP.** Die öffentlichen Abfragen `GET /v1/bac/blocklist` und `GET /v1/bac/bans` bleiben kompatibel. `POST /v1/bac/appeals` bindet den Einspruch an das bestätigte Minecraft-Konto. Die internen Aktionen `ban`, `unban`, `info`, `case` und `history` laufen über `POST /v1/admin/bac`.


## Trust Levels im Proxy

Velocity zeigt UNVERIFIED, VERIFYING, CLIENT_VERIFIED, ENHANCED_VERIFIED, DEGRADED, EXPIRED oder REJECTED an. Die Einstufung berücksichtigt Minecraft-Identität, offene Legacy-Prüfung, aktuelle Freigabe und Frische der Sperrliste. ENHANCED_VERIFIED setzt ein gültiges signiertes Startprofil voraus. `enhanced-trust-servers` beschränkt Backends auf diese Stufe. Die Kernel-Meldung erhöht die Stufe nicht.

`bac reload-profiles` lädt als Proxy-Konsolenbefehl freigegebene Profile und die Liste `revoked-profiles` erneut. Beim nächsten Zugang oder Prüfdurchlauf gelten die neuen Freigaben.
