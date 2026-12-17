# Tatsächlich angebotene OneClient-Mods: Polyfrost-Quellcodes

Stand: 9. November 2026. Diese Sammlung ersetzt die zuvor zu breite Auswahl als Arbeitsgrundlage für die vom Launcher angebotenen Polyfrost-Mods.

Die Auswahl wurde aus **31 offiziellen OneClient-Bundles für 7 Minecraft-Versionen** ermittelt. Alle heruntergeladenen Bundle-Archive wurden gegen ihren SHA-1-Wert im Launcher-Katalog geprüft; gespeichert wurden ihre Manifeste. Die eigentlichen Mod-JARs wurden nicht heruntergeladen.

Enthalten sind **35 unabhängige Git-Repositories**, deren Code in den aktuellen Bundles als eigenständiger Mod bzw. als eigenständige Bibliotheks-JAR referenziert ist und deren offizieller Quellcode zu Polyfrost gehört. Optional angebotene Dateien sind ebenfalls berücksichtigt.

## Geltungsbereich

- Wie vom Nutzer ausgewählt: Polyfrost-Mods und mitgelieferte Basisbibliotheken. Die offiziellen Bundles enthalten zusätzlich Drittanbietermods; deren Download- und Quellcode-Links stehen im vollständigen Manifest-Inventar, ihre Repositories wurden hier nicht geklont.
- Alle vom Katalog angebotenen Minecraft-Versionen werden berücksichtigt. Der tatsächliche Download hängt von der gewählten Version, Bundle-Auswahl und individuellen Einstellungen ab.
- Build-Werkzeuge, Beispiele, archivierte Vorgänger und sonstige Bibliotheken aus der alten Sammlung sind ausgeschlossen, wenn keine eigenständige JAR im aktuellen Bundle-Katalog auf sie verweist.
- Compose Multiplatform und OneConfig verwenden denselben OneConfig-Quellcode: das Compose-Bundle liegt unter `OneConfig/modules/compose-bundle`.
- Die Downloads enthalten aktuelle Quellcode-Stände auf den zugeordneten Branches. Die exakten ausgelieferten JAR-Dateinamen und SHA-1-Werte sind zusätzlich dokumentiert; ein Default-Branch-Commit ist nicht automatisch der historische Build-Commit jeder JAR.
- Bei expliziten Branch-Verweisen wurden diese berücksichtigt, insbesondere `Tooltip-Scroll-Fabric/1.8.9` und `Dynamic-FPS/1.8.9`.

## Minecraft-Versionen

| Minecraft | Loader | Bundle-Anzahl | Enthaltene Polyfrost-Quellcode-Repositories |
|---|---|---:|---:|
| 1.21.1 | fabric | 4 | 22 |
| 1.21.10 | fabric | 4 | 22 |
| 1.21.11 | fabric | 4 | 23 |
| 1.8.9 | ornithe | 4 | 35 |
| 26.1.2 | fabric | 5 | 23 |
| 26.2 | fabric | 5 | 23 |
| 26.3 | fabric | 5 | 23 |

## Quellcode-Repositories

| Quellcode | Offizielle Quelle | Branch | Commit | Minecraft-Versionen |
|---|---|---|---|---|
| [Argentum](sources/Argentum/) | [Polyfrost/Argentum](https://github.com/Polyfrost/Argentum) | main | `98fd5913f1db` | 1.8.9 |
| [AutoText](sources/AutoText/) | [Polyfrost/AutoText](https://github.com/Polyfrost/AutoText) | main | `0d70993cb71f` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [BehindYouV3](sources/BehindYouV3/) | [Polyfrost/BehindYouV3](https://github.com/Polyfrost/BehindYouV3) | 3.x | `44f3689a4f7d` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [Blur](sources/Blur/) | [Polyfrost/Blur](https://github.com/Polyfrost/Blur) | ornithe-1.8.9 | `ee20a8288113` | 1.8.9 |
| [Chatting](sources/Chatting/) | [Polyfrost/Chatting](https://github.com/Polyfrost/Chatting) | main | `6a3128517d46` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [ChatTweaks](sources/ChatTweaks/) | [Polyfrost/ChatTweaks](https://github.com/Polyfrost/ChatTweaks) | master | `529a1c1b4387` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [ColorSaturation](sources/ColorSaturation/) | [Polyfrost/ColorSaturation](https://github.com/Polyfrost/ColorSaturation) | main | `a7cbe15e6af1` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [CrashPatch](sources/CrashPatch/) | [Polyfrost/CrashPatch](https://github.com/Polyfrost/CrashPatch) | main | `1b8d0921dd92` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [DamageTint](sources/DamageTint/) | [Polyfrost/DamageTint](https://github.com/Polyfrost/DamageTint) | main | `60882209800f` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [Dynamic-FPS](sources/Dynamic-FPS/) | [Polyfrost/Dynamic-FPS](https://github.com/Polyfrost/Dynamic-FPS) | 1.8.9 | `99f3c3921041` | 1.8.9 |
| [EvergreenHUD](sources/EvergreenHUD/) | [Polyfrost/EvergreenHUD](https://github.com/Polyfrost/EvergreenHUD) | oneconfig | `b5277751eea8` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [ForgeCompat](sources/ForgeCompat/) | [Polyfrost/ForgeCompat](https://github.com/Polyfrost/ForgeCompat) | main | `e688d4f5ba2b` | 1.8.9 |
| [GlintColorizer](sources/GlintColorizer/) | [Polyfrost/GlintColorizer](https://github.com/Polyfrost/GlintColorizer) | main | `9d09f37e8e5c` | 1.8.9 |
| [LegacySkinLayers](sources/LegacySkinLayers/) | [Polyfrost/LegacySkinLayers](https://github.com/Polyfrost/LegacySkinLayers) | master | `b811d887a474` | 1.8.9 |
| [LegacyWaveyCapes](sources/LegacyWaveyCapes/) | [Polyfrost/LegacyWaveyCapes](https://github.com/Polyfrost/LegacyWaveyCapes) | master | `6794db719cf6` | 1.8.9 |
| [OneConfig](sources/OneConfig/) | [Polyfrost/OneConfig](https://github.com/Polyfrost/OneConfig) | v1 | `c2181c6ddd31` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [OverflowAnimationsV2](sources/OverflowAnimationsV2/) | [Polyfrost/OverflowAnimationsV2](https://github.com/Polyfrost/OverflowAnimationsV2) | stonecutter | `d18446d55294` | 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [OverflowParticles](sources/OverflowParticles/) | [Polyfrost/OverflowParticles](https://github.com/Polyfrost/OverflowParticles) | main | `c04d92a6fc19` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyBlur](sources/PolyBlur/) | [Polyfrost/PolyBlur](https://github.com/Polyfrost/PolyBlur) | main | `3decac4975cb` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyCrosshair](sources/PolyCrosshair/) | [Polyfrost/PolyCrosshair](https://github.com/Polyfrost/PolyCrosshair) | main | `11081ace5b10` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyFullBright](sources/PolyFullBright/) | [Polyfrost/PolyFullBright](https://github.com/Polyfrost/PolyFullBright) | master | `6b11db9c880f` | 1.8.9 |
| [PolyHitbox](sources/PolyHitbox/) | [Polyfrost/PolyHitbox](https://github.com/Polyfrost/PolyHitbox) | main | `ac776dc19d67` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyNametag](sources/PolyNametag/) | [Polyfrost/PolyNametag](https://github.com/Polyfrost/PolyNametag) | main | `095579d9346e` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyPlus](sources/PolyPlus/) | [Polyfrost/PolyPlus](https://github.com/Polyfrost/PolyPlus) | main | `c68c30a41c43` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolySprint](sources/PolySprint/) | [Polyfrost/PolySprint](https://github.com/Polyfrost/PolySprint) | main | `52752ec8a3d0` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyTime](sources/PolyTime/) | [Polyfrost/PolyTime](https://github.com/Polyfrost/PolyTime) | main | `04f9005b91e7` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyWeather](sources/PolyWeather/) | [Polyfrost/PolyWeather](https://github.com/Polyfrost/PolyWeather) | main | `33844b1ce54d` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [PolyZoom](sources/PolyZoom/) | [Polyfrost/PolyZoom](https://github.com/Polyfrost/PolyZoom) | main | `1dfcbdc00356` | 1.8.9 |
| [REDACTION](sources/REDACTION/) | [Polyfrost/REDACTION](https://github.com/Polyfrost/REDACTION) | main | `fd5845a19038` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [Sarcio](sources/Sarcio/) | [Polyfrost/Sarcio](https://github.com/Polyfrost/Sarcio) | main | `d7c541093b93` | 1.8.9 |
| [SmartSearch](sources/SmartSearch/) | [Polyfrost/SmartSearch](https://github.com/Polyfrost/SmartSearch) | master | `bbdf050364d6` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [SoundTweaks](sources/SoundTweaks/) | [Polyfrost/SoundTweaks](https://github.com/Polyfrost/SoundTweaks) | master | `08b2789292bb` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |
| [spark](sources/spark/) | [Polyfrost/spark](https://github.com/Polyfrost/spark) | legacy-1.8.9 | `5f4d25aaa1d5` | 1.8.9 |
| [Tooltip-Scroll-Fabric](sources/Tooltip-Scroll-Fabric/) | [Polyfrost/Tooltip-Scroll-Fabric](https://github.com/Polyfrost/Tooltip-Scroll-Fabric) | 1.8.9 | `2288d7de37bc` | 1.8.9 |
| [VanillaHUD](sources/VanillaHUD/) | [Polyfrost/VanillaHUD](https://github.com/Polyfrost/VanillaHUD) | main | `3f5ad1c3ef40` | 1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2, 26.3 |

## Nachweise und Prüfung

- [Offizieller Bundle-Katalog](https://data-v2.polyfrost.org/oneclient/bundles/metadata.json)
- [Bundle-Definitionen und Generierung](https://github.com/Polyfrost/DataStorageV2/tree/main/data/oneclient/bundles)
- [Geprüfte Bundle-Manifeste](metadata/bundle-results.json)
- [Vollständiges Mod-Inventar, einschließlich Drittanbietern](metadata/all-bundle-mods.json)
- [Ausgewählte Repositories und Git-Prüfergebnisse](metadata/repositories.json)
- [Ausgelieferte Polyfrost-Dateien je Version, CSV](metadata/polyfrost-mod-files.csv)

35 Git-Repositories wurden auf korrekte Branches, Git-Konnektivität und unveränderte Arbeitsverzeichnisse geprüft. Die Klone sind unabhängig von der älteren Sammlung und verwenden keine Git-Alternates. Es wurden keine Build-Skripte ausgeführt. Die jeweiligen Lizenzdateien sind enthalten.

Die ältere, umfassendere Sammlung bleibt unter `../mod-sources` bestehen. Dieser Ordner hier enthält ausschließlich die abgeglichene Auswahl.
