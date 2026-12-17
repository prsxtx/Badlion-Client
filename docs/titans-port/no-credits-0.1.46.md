# Credits aus der Seitenleiste entfernt

Client 0.1.46 entfernt die Registrierung von `oneconfig:credits` aus `BuiltinPages` in OneConfig. Die Seitenleiste erzeugt ihre Einträge aus diesem gemeinsamen Register. Die vorhandene UI-Prüfung wurde an die verbleibenden Navigationsseiten angepasst.

Das interne OneConfig-Modul wurde aus den geänderten Quellen gebaut. Die sechs weiterhin benötigten Compose-Callbacks verwenden dieselben Signaturen wie in 0.1.45. Jede der sieben Release-JARs ersetzt ausschließlich `org/polyfrost/oneconfig/internal/ui/navigation/BuiltinPages.class` und die Versionskennung in `fabric.mod.json`. Die übrigen Klassen und Ressourcen sind gegenüber der verifizierten Basis gleich.

Die nativen Spieltests liefen mit stummen, isolierten Profilen auf D:, um das Systemlaufwerk während der Release-Erstellung zu entlasten. Die Prüfungen für Ränge, Kontowechsel, Admin-/Owner-Freigaben, Cosmetics, Schriften, Skin-Layers und F5 mit jeweils 600 erfassten Frames bestanden in allen sieben Versionen. Konten und Multiplayer-Zustand stammen aus Fixtures.

Im nativen Minecraft-26.3-Fenster wurde das Mod-Menü geöffnet und die Seitenleiste visuell geprüft: Changelog ist sichtbar, Credits fehlt. Die Sichtprüfung und der SHA-256-Abgleich mit der Spieltest-Datei stehen in `no-credits-0.1.46-ui-proof.json`.

Belege stehen unter `oneclient-unified/build/logs/no-credits-*`, `frame-pacing-*-0.1.46.json` und `publish-0.1.46.log`. Die Release-Datei ist `client-0.1.46-release.json`, die verifizierte Rückfallversion ist 0.1.45.
