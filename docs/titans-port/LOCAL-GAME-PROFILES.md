# Lokale Mod- und HUD-Profile

Auftrag: Mod- und HUD-Profile im Spiel werden ausschließlich auf dem jeweiligen Computer gespeichert. Der Minecraft-Account darf diese Einstellungen nicht automatisch auf andere Computer übertragen.

Ab Launcher 2.9.14 gelten diese Regeln für alle angebotenen Minecraft-Versionen:

- Die automatische Cloud-Synchronisierung berücksichtigt als Einstellungsdateien nur noch `options.txt`, `optionsof.txt` und `optionsshaders.txt`.
- Mod-Konfigurationen, HUD-Layouts, Profilnamen und Profildateien aus `config`, `oneconfig` und `profiles` werden nicht automatisch hochgeladen oder wiederhergestellt. Änderungen daran lösen keinen neuen Cloud-Snapshot aus.
- Alte Cloud-Archive werden nach der Prüfsummenprüfung gefiltert, bevor eine Wiederherstellung stattfindet. Dabei wird die bereinigte Sicherung mit einer geprüften Revision auf den Server zurückgeschrieben. Noch nicht abgerufene alte Sicherungen können bis zur nächsten Synchronisierung bestehen bleiben.
- Lokale Dateien werden dabei nicht gelöscht oder zurückgesetzt. Bereits auf einem anderen Computer heruntergeladene Profile bleiben dort lokal vorhanden.
- UUID-gebundene Cosmetic-Erscheinungen werden weiterhin über den Cosmetic-Dienst geteilt. Der kostenlose Katalog, Ränge, DMs und Gruppen bleiben erhalten.
- Bewusster manueller Profil-Export/-Import wird weiterhin unterstützt.

Geprüft: zwei getrennte Rechnerzustände mit derselben Minecraft-UUID, unveränderte lokale HUD-/Mod-Dateien, kein Upload allein wegen lokaler Profiländerung, weiterhin synchronisierte Vanilla-Optionen, Bereinigung einer alten Sicherung samt Profilnamen und unveränderte lokale Einstellungen nach dem Abruf. Vier gezielte Prüfungen sind bestanden.

Zwei ältere allgemeine Custom-Instanz-Tests setzen einen inzwischen erforderlichen Admin-Nachweis nicht auf. Sie gehören nicht zum erfolgreichen gezielten Prüflauf; die Zugriffsregel wurde nicht gelockert.

Prüfprotokoll: `oneclient-unified/build/logs/local-profiles-privacy-2.9.14.log`. Die Freigabe wird in `launcher-2.9.14-release.json` dokumentiert.
