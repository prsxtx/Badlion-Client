# Admin-Funktionen und Mouse Tweaks

Client 0.1.26 enthält Mouse Tweaks für alle sieben unterstützten Minecraft-Versionen.
Die sechs modernen Versionen verwenden unveränderte, anhand der veröffentlichten
SHA-512-Werte geprüfte Originaldateien. Für 1.8.9 ist der dokumentierte Legacy-Port
an die Ornithe-Namen angepasst. Jede Variante liegt als eigenständige verschachtelte
Mod mit ihren Lizenzangaben im Client-Archiv.

NoJumpDelay und normale Sichtbarkeit der Nametags schleichender Mitspieler sind
ausschließlich für bestätigte Admin-Konten aktiv. `AdminFeatures` verwendet den
aktuellen, vom Dienst geprüften `ServerAccount` und vergleicht dessen UUID und Namen
mit dem aktuellen Minecraft-Konto. Der Rang muss frisch, unbefristet oder noch nicht
abgelaufen sein. Ohne erlaubte Online-Dienste bleibt der Zugriff gesperrt. Öffentliche
Profil-Ränge, gespeicherte Dateien und JVM-Parameter erteilen keine Berechtigung.
Die bestehende Dienst-Anbindung aktualisiert den Kontostand regelmäßig; in der
Render- oder Sprungmethode wird keine Netzwerkanfrage ausgelöst.

Die Sprungänderung gilt nur für den lokalen Spieler. Sprungkraft, normale
Sprungvoraussetzungen, entfernte Spieler und Sprünge in der Luft behalten ihr
Minecraft-Verhalten. Die Nametag-Hooks beeinflussen ausschließlich die
Namensdarstellung anderer Spieler; der tatsächliche Sneak-Zustand und die
Cosmetics-Animationen bleiben erhalten.

Launcher 2.9.16 zeigt bestätigten Admins unter der jeweiligen Version den Reiter
**Mods**. Dort können passende lokale JARs über **Add from file** importiert,
aktiviert, deaktiviert und entfernt werden. Ein Spielneustart übernimmt Änderungen.
Die vorhandenen Import- und Startprüfungen kontrollieren die Admin-Berechtigung
zusätzlich zur Oberfläche. Die Zuordnung verwendet die jeweilige Cluster-ID und
deren Mod-Verzeichnis. Automatische Cloud-Snapshots verwalteter Badlion-Versionen
enthalten keine eigenen Mod-Dateien oder deren Download-Einträge.

Die isolierten Spieltests prüfen in jeder Version:

- Linkes Ziehen sammelt zwei Stapel zu 16 Gegenständen.
- Rechtes Ziehen setzt bei erneutem Überfahren weitere Gegenstände; der getestete
  Ablauf setzt genau drei Gegenstände und behält einen auf dem Mauszeiger.
- Das Mausrad verschiebt einen Gegenstand und holt ihn wieder zurück.
- Ein normaler Spieler behält den Sprung-Cooldown; ein bestätigter Admin springt
  trotz vorgegebenem Cooldown sofort. Luftsprünge bleiben ausgeschlossen.
- Ein schleichender Mitspieler in 40 Blöcken Entfernung erhält für Admins die
  normale Namensdarstellung. Normale Konten behalten die Sneak-Darstellung.
- Falsche UUID, falscher Name, abgelaufener Rang, veraltete Dienstbestätigung,
  Abmeldung und abgelehnte Online-Dienste sperren die Admin-Funktionen.
- Capes, Schrift, visuelle Einstellungen und UUID-Wechsel funktionieren weiter.

Die Test-Inventare werden vor der Rückkehr aus der Prüfung wiederhergestellt.
In 1.8.9 bestand derselbe Ablauf zusätzlich mit der aktiven ForgeCompat-/Sativa-Brücke;
93 Addon-Klassen wurden verknüpft, 38 Module initialisiert und das Menü dargestellt.
Alle Autorisierungs-Testdaten bleiben in separaten Test-JARs; der veröffentlichte
Client enthält diese Testklassen nicht.

Nachweise liegen in `oneclient-unified/build/logs/jump-delay-*-0.1.26.json`.
`oneclient-unified/build/verify-release-0.1.26.py` kontrolliert zusätzlich die
Quellbuilds, die verschachtelten Mods, unveränderte Archivbestandteile und den
signierten Update-Katalog.
