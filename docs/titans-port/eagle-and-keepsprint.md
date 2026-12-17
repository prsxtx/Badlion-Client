# Eagle und KeepSprint für Badlion 1.8.9

Seit Client 0.1.47 aktivieren bestätigte Admins und Owner **KeepSprint → Enabled**. KeepSprint erhält beim Sprinten nach Treffern Vorrang vor **PolySprint → Vanilla Combat Movement**. Der Vanilla-Schalter kann eingeschaltet bleiben und steuert weiterhin den normalen Sprung-Cooldown. Deaktiviertes KeepSprint verwendet die normale Abbremsung nach Treffern.

In Client 0.1.41 bis 0.1.46 waren die drei zuständigen Klassen bytegleich mit 0.1.37; damals musste Vanilla Combat Movement zusätzlich ausgeschaltet werden. Diese Sperre entfällt in 0.1.47. Die isolierten nativen Prüfungen prüfen beide Schalterkombinationen, Admin und Owner sowie Treffer bei geteiltem Weltstatus und ohne integrierten Server.

Client 0.1.28 bildet beide Funktionen als eigene Module nach. Sie benötigen weder die Sativa-Datei noch deren Klassen. Im Badlion-Modmenü lassen sich **Eagle** und **KeepSprint** getrennt einschalten. Beide sind anfangs ausgeschaltet und folgen der bestehenden Freigabe für frisch bestätigte Admin-Konten. Die Implementierung wird ausschließlich in die 1.8.9-Variante eingebaut.

Grundlage der Untersuchung ist die lokale Sativa-v10-JAR mit SHA-256 `3b668a283f05cacc67af40f3a2de22a234459fc03ac7a59eafad1db99766ef20`. Untersucht wurden `ModuleEagle`, `ModuleKeepSprint`, `MixinEntityPlayer` und `MixinAbstractClientPlayer`. Die Disassemblierungen bleiben unter `oneclient-unified/build/inspection/sativa-*.txt`; die neue Implementierung übernimmt keine Sativa-Klassen und ersetzt nicht die gesamte Angriffsmethode.

Eagle prüft im Original, ob die Position `(x, y - 1, z)` unter dem Spieler Luft enthält. Die Blockposition verwendet Minecrafts normale Abrundung, auch bei negativen Koordinaten. Bei offenem Menü wird kein automatisches Schleichen angefordert. Die ursprüngliche Gegenstandsprüfung akzeptiert Block-Items, ausgenommen Schneeschichten und Spinnweben. Im neuen Modul ist diese Prüfung über **Block Check** schaltbar. Ausgeschaltet erlaubt sie auch andere Gegenstände oder eine leere Hand.

| Eagle-Einstellung | Standard | Wirkung |
| --- | --- | --- |
| Block Check | An | Eagle arbeitet nur mit einem geeigneten Baublock in der Hand. |
| Sneak Press | Aus | Eingeschaltet übernimmt Eagle die Kantensteuerung nur, solange die echte Schleich-Taste gehalten wird. Auf sicherem Block löst es das Schleichen, über Luft aktiviert es das Schleichen. |

Sind beide Checks eingeschaltet, müssen beide Bedingungen erfüllt sein. Beim Loslassen der Taste, Ausschalten des Moduls, Öffnen eines Menüs oder Verlust der Freigabe übernimmt die normale Eingabe wieder. Die Implementierung verändert keine globalen Tastenzustände. Außerhalb der aktiven Kantensteuerung bleiben manuelles Schleichen und Toggle-Sneak erhalten.

KeepSprint greift in denselben Zweig ein wie Sativa: Nach einem erfolgreichen Treffer mit Rückstoß werden normalerweise die eigene X- und Z-Geschwindigkeit mit `0.6` multipliziert und Sprint ausgeschaltet. Das neue Modul setzt gezielt diese Faktoren auf `1.0` und überspringt den Sprint-Stopp, ausschließlich für den lokalen Spieler. Zielrückstoß, Schadensberechnung und die übrige Angriffsmethode bleiben erhalten. Die optionale Einstellung **Fake FOV** reproduziert einmalig den Faktor `0.9` auf den FOV-Modifikator nach dem Treffer. Der Impuls ist an den aktuellen Spieler gebunden und verfällt nach 250 ms, damit er nicht nach einem Weltwechsel nachgeholt wird.

Die Klassen liegen in `modules/PolySprint/src/main/kotlin/org/polyfrost/polysprint/client/LegacyMovement.kt`, `Mixin_KeepSprint.java`, `Mixin_KeepSprintFov.java` und der bestehenden Sneak-Eingabeverarbeitung. Die Einstellungen werden als `badlion-eagle.json` und `badlion-keep-sprint.json` gespeichert. Sie sind unabhängig von den Einstellungen in Sativas eigenem Menü.

Die nativen Prüfungen verwenden echte Minecraft-Eingaben, Blockzustände, Gegenstände, die Angriffsmethode und den FOV-Modifikator. Sie prüfen beide Checks einzeln und kombiniert, Halten und Loslassen, Menüs, unpassende Gegenstände, manuelle Eingabe sowie normale, abgelaufene, veraltete oder fremde Konten und abgelehnte Online-Dienste. KeepSprint wird gegen die normale Abbremsung verglichen; der Rückstoß des Ziels muss gleich bleiben. Diese Prüfung besteht ohne Sativa und zusätzlich mit aktivierter ForgeCompat-/Sativa-Brücke. Nur die separate Test-JAR simuliert dabei die physische Taste und die Admin-Bestätigung.

Nachweise: `oneclient-unified/build/logs/movement-standalone-0.1.28.json`, `movement-forge-0.1.28.json` und die nativen Regressionsergebnisse für alle sieben Versionen. `oneclient-unified/build/verify-release-0.1.28.py` prüft die Archivänderungen, Quellen, unveränderten verschachtelten Mods, signierten Pakete und den öffentlichen Katalog vor dem Abschluss der Veröffentlichung.
