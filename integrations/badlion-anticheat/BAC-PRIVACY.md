# BAC-Datenverarbeitung

- **Öffentlich.** Die Sperrliste umfasst aktive Minecraft-Kontonamen, UUIDs und Laufzeiten. Im privaten Discord-Moderationskanal zeigt BAC zusätzlich den Bann-Grund, den Zeitpunkt und grobe PC-Angaben. Einsprüche bleiben in internen Fallabfragen.
- **Gerätesperre.** Beim Start der Windows-Vorschau prüft Launcher 2.9.22 den Account und eine BAC-spezifische Kennung der Windows-Installation. Der Server speichert einen zusätzlich geschützten Fingerabdruck sowie Plattform, Architektur und die Anzahl logischer CPU-Kerne. Discord erhält nur die groben PC-Angaben und die Zahl der mit dem Fall verbundenen Installationen. Die Kennung bezieht sich auf die Windows-Installation. MAC-Adressen und physische Seriennummern gehören nicht zu den erfassten Daten.
- **Installationsprüfung.** BAC erfasst IDs und Hashwerte relevanter Spiel- und Moddateien. Der DLL-Hinweis geht als zusammengefasste Prüfsumme an Velocity. Dateipfade oder Modulnamen erscheinen nicht im Hinweis.
- **Paper.** Beobachtungen halten bis zu 60 Sekunden lang UUID, Messwert, Grenzwert, Ping und TPS. Optionale Replays enthalten Positions- und Netzwerkwerte sowie Ereignisse von Spielern, die im Aufnahmefenster in der Nähe waren. Der gespeicherte Beobachtungsverlauf gilt für das untersuchte Konto. Chat, private Dateien, Zugangsdaten, fremde Prozesse und Tastatureingaben sind außerhalb des Formats. Der Viewer arbeitet lokal.
- **Aufbewahrung.** Zeitfenster und Höchstgröße für Aufnahme und Replay-Speicher sind konfigurierbar. Bestehende Beweise bleiben erhalten und können privat archiviert werden. Nach Erreichen des Limits können neue Aufnahmen fehlschlagen. Ein automatisches Löschverfahren für die persistente Moderationshistorie steht aus.


## Staff-Dashboard

Die interne Historie enthält kontogebundene Notizen und Einspruchsentscheidungen. Die Dashboard-Anmeldung verwendet kurzlebige Kopplungsdaten im Arbeitsspeicher. Rohdaten laufender Proxy-Sitzungen und Replay-Dateien bleiben auf dem jeweiligen Server.
