# KeepSprint hat Vorrang vor Vanilla Combat Movement

In Client 0.1.46 konnte KeepSprint trotz aktivierter Einstellung wirkungslos bleiben, wenn gleichzeitig `PolySprint.vanillaCombatMovement` eingeschaltet war. Genau diese Kombination war im normalen Spielprofil gespeichert. Client 0.1.47 entfernt den Vanilla-Schalter aus der KeepSprint-Freigabe. KeepSprint benötigt weiterhin die aktivierte eigene Einstellung, den lokalen Spieler und eine aktuelle, zum Konto passende Admin-/Owner-Bestätigung.

Der Vanilla-Schalter steuert weiterhin den Sprung-Cooldown. Nach Treffern entscheidet aktiviertes KeepSprint über das Beibehalten von Sprint und eigener horizontaler Geschwindigkeit. Deaktiviertes KeepSprint verwendet bei beiden Vanilla-Einstellungen die normalen Faktoren `0.6` und den normalen Sprint-Stopp. Fake FOV sowie Zielrückstoß und eingehender Rückstoß sind ebenfalls Bestandteil der Prüfung.

Die Beschreibung der beiden Einstellungen erklärt die Priorität. Das Update ersetzt ausschließlich die drei kompilierten Klassen `LegacyMovement`, `KeepSprintConfig` und `PolySprintConfig` in der 1.8.9-JAR sowie deren Versionskennung. Ihre Schnittstellen bleiben gleich. Die übrigen sechs Client-JARs und Modpakete bleiben gegenüber der verifizierten Basis unverändert.

Die bestehende native Bewegungsprüfung wurde an das gewünschte Verhalten angepasst. Sie läuft mit synthetisch bestätigtem Admin und Owner, prüft beide Vanilla-Werte bei aktiviertem/deaktiviertem KeepSprint sowie geteilten Weltstatus und fehlenden integrierten Server. Abgelaufene oder veraltete Bestätigungen, fremde Kontodaten und normale Konten geben die Funktion nicht frei. Beide stummen, isolierten Läufe prüfen zusätzlich die bisherigen Combat-, Cosmetics-, Schrift-, Skin-Layers- und F5-Pfade mit jeweils 600 Frames. Ein Test mit einem echten Konto auf einem öffentlichen Server wurde nicht durchgeführt.

Nachweise: `oneclient-unified/build/logs/keepsprint-audit-20261124-1.8.9-0.1.47-{admin,owner}.json`, `keepsprint-priority-0.1.47-scope.json`, `publish-0.1.47.log` und `docs/titans-port/client-0.1.47-release.json`.
