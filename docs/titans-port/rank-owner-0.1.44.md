# Ränge und Owner-Berechtigungen in Client 0.1.44

Der Client enthält denselben Katalog mit elf IDs wie Launcher 2.9.19 und der Discord-Rangdienst. `insiderplus` heißt in der Oberfläche **Insider+**. Die bisherigen sieben Enum-Positionen bleiben erhalten; Beta, Owner, VIP und Insider+ ergänzen den Katalog. Die Schriftdateien und Rangtexturen liegen in jeder Release-JAR. In 1.8.9 berechnet der Schriftpfad seine Bereiche anhand der tatsächlichen Ranganzahl.

`Rank.isAdministrator()` gilt für Admin und Owner. `AdminFeatures` prüft zusätzlich die aktuelle Dienstbestätigung, deren Ablauf, Datenschutzfreigabe und die Übereinstimmung von UUID und Kontonamen. Die vorhandenen Admin-Module verwenden diese gemeinsame Freigabe. Die Update-JARs ersetzen ausschließlich die Rang-, Freigabe- und Badge-/Staff-Cosmetics-Klassen sowie ihre Ressourcen auf Basis der verifizierten Version 0.1.43.

| Berechtigung | Ränge |
| --- | --- |
| Admin-Funktionen | Admin, Owner |
| Private Cosmetics | SrMod, Admin, Owner, VIP |
| Premium durch Rang | Insider, Insider+, Mod, SrMod, Admin, Owner, VIP |

Der Dienst verwendet für Premium, Hologramm-Rollenprüfung und private Cosmetics gemeinsame Ranghelfer. Das Deployment ersetzte vier Quelldateien nach Vergleich ihrer SHA-256-Prüfsummen. Die bisherigen Quelldateien und das Dienstimage bleiben als Rückfallkopie erhalten. Die Deployment-Prüfung und der Backup-Pfad stehen in `integrations/titans/deploy/rank-owner-20261123/deployed.json`.

## Prüfung

Alle sieben Versionen bestanden `RankOwnerProbe`: elf Rangtexturen, Übernahme fremder Rangprofile, TAB- und Nametag-Glyphen bei 4/8/16 Pixeln, lokale Owner-Anzeige und gleiche Freigabe für Admin/Owner. Die Prüfung verweigert Admin-Rechte bei falscher UUID, falschem Namen, Ablauf oder veralteter Bestätigung sowie für Beta, VIP und Insider+. Zusätzlich läuft die vorhandene native Multiplayer-Funktionsprüfung mit Owner. Diese Tests verwenden isolierte Kontobestätigungen und einen gesetzten Multiplayer-Zustand; sie sind kein Test mit einem echten Konto auf einem fremden Server.

Die bisherigen Combat-, Cosmetics-, Kontowechsel-, Schrift- und Skin-Layers-Prüfungen bestanden ebenfalls, mit 600 erfassten F5-Frames je Version. Die Tests starteten stumm und mit eigenen Profilen. WaveyCapes wurde auf 26.2 und 26.3 mitgeprüft.

Die serverseitigen Fixtures starteten einen eigenen Dienst mit synthetischen Konten und ausschließlich flüchtigen Daten. Sie prüften alle elf Ränge über Konto-, Premium- und private Cosmetics-Routen, einschließlich Auswahl, Bild-Prüfsumme, Betrachter-/Trägerrechten und Rangablauf. Die Tests bestanden vor und nach dem Containerwechsel. Öffentliche Gesundheit, Rangkatalog und Ablehnung nicht angemeldeter privater Abrufe wurden getrennt geprüft.

Release-Belege: `client-0.1.44-release.json`, `oneclient-unified/build/logs/rank-owner-0.1.44-tested.log`, `frame-pacing-*-0.1.44.json`, `rank-owner-service-deploy.log` und `publish-0.1.44.log`. Aktuell ist 0.1.44, die verifizierte Rückfallversion ist 0.1.43.
