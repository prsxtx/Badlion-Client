# Original-Rangbilder in Client 0.1.45

Die Prüfung der veröffentlichten Version 0.1.44 zeigte, dass Beta, Owner, VIP und Insider+ bereits die neuen Bilder verwendeten. Die sieben ursprünglichen Ränge enthielten noch frühere 50-Pixel-Grafiken. In den Quellen und im Launcher 2.9.19 waren alle elf Originalbilder bereits vorhanden.

Version 0.1.45 ersetzt diese sieben PNGs in allen sieben Spielversionen. Die Änderungen sind auf PNG-Ressourcen und `fabric.mod.json` begrenzt; es werden keine Klassen ausgetauscht. Die Rang-IDs und Berechtigungen bleiben erhalten.

| Rang-ID | Originaldatei in `C:\Users\TX\Pictures\blc` |
| --- | --- |
| user | badlion_user.png |
| insider | badlion insider.png |
| mod | badlion moderator.png |
| srmod | badlion srmod.png |
| admin | badlion admin.png |
| twitch | badlion twitch.png |
| youtube | badlion youtube.png |
| beta | badlion beta.png |
| owner | badlion owner.png |
| vip | badlion_vip.png |
| insiderplus | badlion insiderplus.png |

User bleibt der Standardrang. Der gemeinsame Katalog setzt `defaultRank` auf `user`, das Launcher-Modell verwendet `User` als Standard und der Dienst liefert bei fehlendem oder abgelaufenem Sonderrang `user` zurück.

`verify-rank-icons-0.1.45.py` vergleicht alle elf Originaldateien mit den Quellen und mit den Einträgen jeder Release-JAR. Der Launcher verwendet komprimierte RustEmbed-Assets; deshalb werden dort die eingebetteten SHA-256-Metadaten der Originalbilder geprüft. Die geprüfte EXE stimmt zusätzlich mit der verifizierten Release-Prüfsumme von 2.9.19 überein. Die installierte EXE wurde ebenfalls auf die elf Bild-Prüfsummen geprüft.

Die sieben nativen, stumm gestarteten Spieltests prüfen PNG-Dekodierung sowie TAB-/Nametag-Schriftpfade bei 4, 8 und 16 Pixeln. Die bisherigen Owner-/Admin-, Combat-, Cosmetics-, Skin-Layers- und F5-Prüfungen mit 600 Frames bestanden ebenfalls. Konten und Multiplayer-Zustand stammen aus isolierten Fixtures. Die Ergebnisse sind keine Zusicherung einer unveränderten Bildrate auf fremden Servern.

Nachweise: `oneclient-unified/build/logs/rank-icons-exact-input-0.1.45.json`, `frame-pacing-*-0.1.45.json`, `rank-icons-0.1.45-tested.log`, `publish-0.1.45.log` und `docs/titans-port/client-0.1.45-release.json`. Die verifizierte Rückfallversion ist 0.1.44.
