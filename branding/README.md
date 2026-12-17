# Badlion Client / Badlion Launcher

Lokale, angepasste Builds auf Basis von OneClient/OneLauncher und den ausgewählten Polyfrost-Mods. Die ursprünglichen Lizenzen und Urheberangaben bleiben in den Quellen erhalten.

`logo.png` ist die unveränderte, vom Nutzer bereitgestellte PNG-Datei. `generate-assets.ps1` erzeugt daraus transparente PNG-Größen, eine Windows-ICO mit mehreren Auflösungen, eine macOS-ICNS und farberhaltende SVG-Pfade. Das Launcher-Menü und das Client-Hauptmenü zeigen die PNG direkt an. `generate-dmg-background.ps1` erstellt zusätzlich den umbenannten macOS-Installationshintergrund mit Logo in normaler und Retina-Auflösung.

```powershell
.\branding\generate-assets.ps1 -SourcePng .\branding\logo.png
node branding\apply-branding.mjs
cargo +1.97.0 build -p oneclient_app --bin badlion_launcher
```

Die ausführbare Datei heißt `target/debug/badlion_launcher.exe`; `--release` erzeugt die optimierte Ausgabe unter `target/release/`. Der Cargo-Paketname bleibt `oneclient_app`.

Die zusammengeführten Client-Dateien werden unter `oneclient-unified/dist/Badlion-Client-<Minecraft>-<Loader>-0.1.0.jar` gebaut. Ihre Ressourcen enthalten das Logo; Hauptmenü, Fenstertitel und Fenstericon werden durch den angepassten PolyPlus-Quellcode gesetzt. Intern vorhandene Mod-IDs, APIs und Konfigurationsschlüssel bleiben kompatibel mit den bisherigen Einstellungen.

Sind die übrigen Komponenten bereits gebaut, lassen sich reine Branding-Änderungen an den Clients so übernehmen:

```powershell
cd oneclient-unified
node tools/build.mjs --module=PolyPlus --jobs=1
npm run assemble
```

`build-verification.json` hält die Prüfung der sieben fertigen JARs fest: Anzeigename, unverändertes Logo, kompilierte Fensteranpassung, Prüfsummen und genau ein Mod-Eintrag ohne eingebettete JARs. Bei den stummen Starttests wurden Fenstertitel und Icon für 1.8.9, 1.21.1, 1.21.11 und 26.3 bestätigt. Die Renderer-Prüfung bestand für 1.8.9 und 1.21.1; für 1.21.11 und 26.3 blieb sie innerhalb der Testdauer unbestätigt. Die Clients bleiben experimentelle Integrationen.

Für diesen lokalen Launcher-Fork sind Updates aus dem ursprünglichen OneClient-Releasekanal deaktiviert. Ein eigener, signierter Kanal kann beim Kompilieren über `BADLION_UPDATER_ENDPOINT` und `BADLION_UPDATER_PUBKEY` eingerichtet werden.
