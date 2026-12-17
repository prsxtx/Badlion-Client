# Badlion-Updates veröffentlichen

## Titans-vServer

Der Mod-Feed liegt unter [Badlion-Mod-Katalog](https://169.58.79.130/badlion/mods.json). Der Windows-Launcher verwendet denselben HTTPS-Pfad für seinen Installer-Feed.

Das SFTP-Konto `badlion-release` ist auf seinen Release-Ordner beschränkt. Der Upload-Schlüssel liegt im lokalen Windows-Benutzerprofil unter `.ssh/badlion-release`. Die Release-Arbeitskopie und beide Signierschlüssel liegen unter `%LOCALAPPDATA%\BadlionRelease\TitansVServer`. Der Upload übernimmt ausschließlich Dateien aus dem Unterordner `public`.

`branding/vserver/build-launcher.ps1` baut den Windows-Launcher mit den öffentlichen Schlüsseln und erzeugt den signierten Installer. `branding/vserver/publish.py` übernimmt den fertigen Mod- oder Launcher-Release per SFTP und prüft die veröffentlichten Dateien per HTTPS. Es lädt zuerst die versionierten Dateien hoch und veröffentlicht den Katalog danach.

## Verhalten im Launcher

Unter **Settings → Launcher → Updates** lassen sich beide Kanäle sofort prüfen. Der Launcher prüft beim Start und danach alle drei Minuten. Signierte Mod-Updates werden für bereits eingerichtete Profile im Hintergrund übernommen, sobald das Profil frei ist. Beim Spielstart werden fehlende Dateien und ausstehende Updates ergänzt. Signierte Launcher-Updates werden bei aktivierter Automatik ohne Bestätigungsdialog installiert. Ein installierter Mod-Stand kann ohne Verbindung starten, sobald der Launcher einen gültigen Katalog und die benötigten Dateien lokal hat.

## Mods hinzufügen oder ersetzen

1. Lege einen eigenen Ordner mit den aktuellen Badlion-`*.mrpack`-Paketen an. Der Katalog enthält alle sieben unterstützten Minecraft-Versionen. Als Ausgangspunkt dienen die geprüften Pakete aus dem Launcher-Cache unter `metadata/caches/bundles/bundles`. Behalte die Paketnamen bei, damit vorhandene Mod-Auswahlen zugeordnet bleiben.
2. Erzeuge einmal einen Mod-Signierschlüssel. Lege den privaten Schlüssel außerhalb des Projekt- und Upload-Ordners ab. Nur der öffentliche Schlüssel kommt in den Launcher.
3. Wähle ein Paket für die passende Minecraft-Version. `put-mod` übernimmt die JAR mit einer stabilen Mod-ID. Verwende bei der nächsten Aktualisierung dieselbe ID. Für ein vorhandenes Paket ohne diese ID kannst du den bisherigen Eintrag zusätzlich angeben, etwa `mods/AlteVersion.jar`.

```powershell
$baseUrl = 'https://dein-release-host.example/badlion/'
$output = 'C:\BadlionRelease\public'
$packs = 'C:\BadlionRelease\packs'
$privateKey = 'C:\BadlionRelease\keys\mods-private.pem'
$publicKey = 'C:\BadlionRelease\keys\mods-public.txt'
$tool = 'oneclient-unified/tools/badlion-update.mjs'

New-Item -ItemType Directory -Path 'C:\BadlionRelease\keys' -Force
node $tool keygen $privateKey $publicKey
node $tool put-mod "$packs\utility-1.21.1-fabric.mrpack" mein-mod "C:\Mods\MeinMod.jar" $baseUrl $output
node $tool mods $packs 1 $privateKey $output
```

Erhöhe die Revision für jede Veröffentlichung. Lade zuerst `files/` und `bundles/` hoch und ersetze anschließend `mods.json` am selben HTTPS-Endpunkt. Ältere oder ungültig signierte Kataloge werden abgewiesen. Nach einem fehlgeschlagenen Upload kann dieselbe lokal erstellte Revision erneut hochgeladen werden.

## Private Client-Betas

Der Launcher bietet verifizierten Beta-, Admin- und Owner-Konten bei der Versionsauswahl **Play Beta** an. Der Titans-Dienst prüft den aktuellen Rang für den Katalog und für jeden JAR-Download. Der Launcher prüft die Signatur des Katalogs und den SHA-256-Hash des Builds. Beim Beta-Start verwendet er eine eigene Mods-Kopie für dieselbe Instanz.

```powershell
node $tool beta 'C:\BadlionRelease\beta-jars' $privateKey 'C:\BadlionRelease\private-beta'
```

Das Tool verwendet den bestehenden Mod-Signierschlüssel und akzeptiert bis zu einen Client-Build pro unterstützter Minecraft-Version. Stelle den Ausgabeordner über `BETA_CLIENT_DIR` als lesbares Volume für den Titans-Dienst bereit. Der Ordner muss außerhalb des öffentlichen Release-Verzeichnisses liegen. Übertrage zuerst `files/` und ersetze dann `beta.json`.

## Launcher-Build konfigurieren

Die URLs und öffentlichen Schlüssel werden beim Kompilieren eingebettet. Für reine Mod-Updates genügen die ersten zwei Einstellungen. `BADLION_UPDATER_PUBKEY` enthält den öffentlichen cargo-packager-Schlüssel, der zum privaten Installer-Signierschlüssel gehört.

```powershell
$env:BADLION_MODS_ENDPOINT = $baseUrl + 'mods.json'
$env:BADLION_MODS_PUBKEY = (Get-Content -LiteralPath $publicKey -Raw).Trim()
$env:BADLION_UPDATER_ENDPOINT = $baseUrl + 'launcher.json'
$env:BADLION_UPDATER_PUBKEY = (Get-Content -LiteralPath 'C:\BadlionRelease\keys\launcher.pub' -Raw).Trim()

cargo +1.97.0 build --release -p oneclient_app --bin badlion_launcher
```

Setze optional `BADLION_RELEASES_URL` auf eine öffentliche HTTPS-Seite mit deinen Downloads. Installiere den ersten Build über das NSIS-Setup, damit weitere Installer denselben Launcher aktualisieren.

## Launcher-Update veröffentlichen

1. Erhöhe die Launcher-Version in `Cargo.toml` und baue den Release mit denselben öffentlichen Schlüsseln und Endpunkten.
2. Erzeuge das Windows-NSIS-Paket über `cargo packager --release --formats nsis`. Signiere das endgültige `*-setup.exe` mit dem cargo-packager-Signierschlüssel. Die entstehende `*.exe.sig` muss neben dem Installer liegen.
3. Erzeuge den Feed mit der Versionsnummer des Installers und lade erst den Installer unter `launcher/` hoch. Ersetze anschließend `launcher.json`.

```powershell
node $tool launcher 2.9.1 'C:\BadlionRelease\Badlion Launcher_2.9.1_x64-setup.exe' $baseUrl $output
```

Windows-Release-Builds installieren Pakete nach erfolgreicher Signaturprüfung. Debug-Builds können verfügbare Releases anzeigen. Der Download-Kanal für Mods funktioniert auch in Debug-Builds.
