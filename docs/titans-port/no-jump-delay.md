# NoJumpDelay

Seit Client 0.1.34 verwendet 1.8.9 standardmäßig den normalen Sprung-Cooldown. Bestätigte Admins können NoJumpDelay über **PolySprint → Vanilla Combat Movement** wieder aktivieren, indem sie den Schalter ausschalten.

Client 0.1.26 (Katalogrevision 24) entfernt den Wiederholungs-Cooldown beim Springen
für die eigene Spielfigur ausschließlich bei frisch bestätigten Admin-Konten.
Die Funktion benötigt keine zusätzliche Mod-Installation. Die Autorisierung und
die Kontrollen für normale Konten stehen in `admin-features-and-mouse-tweaks.md`.
Die Sativa-Brücke behält ihre separate Admin-Prüfung.

Unterstützte Versionen: 1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 und 26.3.

`Mixin_NoJumpDelay` im PolySprint-Quellprojekt setzt `LivingEntity.noJumpDelay`
am Anfang und am Ende von `aiStep` auf null, wenn das Objekt ein `LocalPlayer`
ist und `AdminFeatures.enabled()` den aktuellen Admin-Rang bestätigt. Die normalen Sprungvoraussetzungen und die Sprungkraft werden weiterhin
von Minecraft berechnet. Die Ornithe-Mappings ordnen den 1.8.9-Timer
`f_72766308` demselben Feldnamen zu. Der Mixin steht in der Client-Liste.

Alle sieben Versionen wurden in isolierten, stummgeschalteten Welten mit echten
Minecraft-Spielerobjekten und der nativen Bewegungsmethode geprüft:

- Lokaler Spieler am Boden mit vorgegebenem Cooldown 7: sofortiger Sprung,
  vertikale Geschwindigkeit 0,33319999 und verbleibender Cooldown 0.
- Lokaler Spieler in der Luft: vertikale Geschwindigkeit -0,07840000.
- Entfernter Spieler mit Cooldown 7: verbleibender normaler Wert 6.
- Gegenproben mit Client 0.1.24 in 1.8.9 und 26.3: Cooldown 6 und kein Sprung.
- 1.8.9 zusätzlich mit vollständig aktiver ForgeCompat-/Sativa-Brücke:
  Sprungprüfung, Initialisierung der 38 Module und Menü bestanden.

Capes, Schriftwechsel und Cosmetics-Kontowechsel bestanden in allen sieben
Versionen. Der 26.2-Schrifttest wartet auf die geladene Welt; sein früherer Lauf
vor Abschluss des Ressourcenladens ist separat als
`jump-delay-26.2-0.1.25-startup-font-race.json` archiviert.

Die ursprünglichen Gegenproben der Version 0.1.25 bleiben als Nachweis erhalten.
Die neue Release-Prüfung liegt unter `oneclient-unified/build/verify-release-0.1.26.py`;
native Ergebnisse liegen unter `oneclient-unified/build/logs/jump-delay-*-0.1.26.json`.
