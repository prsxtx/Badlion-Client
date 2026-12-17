# Polyfrost-Mods und Basisbibliotheken – Quellcode-Sammlung

> Diese Sammlung ist breiter als die vom Launcher angebotenen Mods. Die anhand des offiziellen Bundle-Katalogs abgeglichene Auswahl mit 35 Repositories liegt unter [oneclient-mod-sources](../oneclient-mod-sources/README.md). Für die aktuelle Arbeit bitte diese Auswahl verwenden.

Erstellt am 9. November 2026. Die Auswahl umfasst die öffentlichen Mod-Repositories von Polyfrost, zugehörige Basisbibliotheken, gepflegte Forks, archivierte Vorgänger, Build-Werkzeuge und Beispiele. Websites, Backends und andere Infrastruktur wurden nicht heruntergeladen.

**104 Projekt-Repositories wurden erfolgreich als flache Git-Klone heruntergeladen.** Zusätzlich ist das von PolyUI referenzierte BuildFormat-Submodul mit seinem festgelegten Commit vorhanden. Zwei weitere ausgewählte Repositories sind leer. PackManager enthält derzeit ausschließlich eine README, keinen Mod-Quellcode.

Die ausgecheckten Stände entsprechen den jeweiligen Standard-Branches zum Downloadzeitpunkt, nicht automatisch einem bestimmten Release oder einer bestimmten Minecraft-Version. Die Commit-IDs unten halten die tatsächlich heruntergeladenen Stände fest. Die Git-Historie ist auf einen Commit begrenzt; andere Branches wurden nicht mit heruntergeladen.

## Schnellzugriff

- [OneClient – Ingame-Mod](mods/OneClient/)
- [PolyPlus – Social-Funktionen und Cosmetics](mods/PolyPlus/)
- [OneConfig – Konfiguration und HUD-Grundlage](libraries/OneConfig/)
- [EvergreenHUD](mods/EvergreenHUD/)
- [VanillaHUD](mods/VanillaHUD/)
- [PolyBlur](mods/PolyBlur/)
- [PolyCrosshair](mods/PolyCrosshair/)
- [PolySprint](mods/PolySprint/)
- [PolyUI – früherer UI-Unterbau](libraries/polyui-jvm/)

PolyUI ist über den ursprünglichen offiziellen Repository-Link auf `nextdayy/polyui-jvm` weitergeleitet worden; diese Herkunft ist ausdrücklich im Inventar vermerkt. Der Java-basierte PolyIO-Code hier ist ein separates Repository und nicht die Rust-Crate `packages/polyio` im Launcher.

## Prüfung und Verwendung

104 Haupt-Repositories wurden auf Git-Konnektivität, übereinstimmende HEAD-Commits und einen unveränderten Arbeitsstand geprüft. Alle Prüfungen waren erfolgreich. Die Sammlung enthält 13.111 versionierte Dateien in den Haupt-Repositories.

Es wurden keine Build-Skripte der heruntergeladenen Projekte ausgeführt und keine Mods kompiliert oder installiert. Die Build-Anforderungen unterscheiden sich je Projekt und Minecraft-Version; maßgeblich sind die jeweilige README und Gradle-Konfiguration.

Die LICENSE-, COPYING- und NOTICE-Dateien der Repositories bleiben erhalten. Die Projekte haben unterschiedliche Lizenzen; eine gemeinsame Lizenz für die gesamte Sammlung wird hier nicht festgelegt.

Der Downloader `download-sources.ps1` überspringt bereits vorhandene Git-Klone und überschreibt keine bestehenden Ordner ohne Git-Metadaten. Er aktualisiert vorhandene Klone nicht automatisch. Unter `metadata/` liegen die öffentliche Repository-Liste, Auswahl, Download-Protokolle, Commit-Stände und Prüfergebnisse.

## Vollständiges Inventar

### Mods

| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |
|---|---|---|---|---|
| [AutoText](mods/AutoText/) | [Polyfrost/AutoText](https://github.com/Polyfrost/AutoText) | main | `0d70993cb71f` |  |
| [BehindYouV3](mods/BehindYouV3/) | [Polyfrost/BehindYouV3](https://github.com/Polyfrost/BehindYouV3) | 3.x | `44f3689a4f7d` |  |
| [BetterScreens](mods/BetterScreens/) | [Polyfrost/BetterScreens](https://github.com/Polyfrost/BetterScreens) | main | `15e8620a75a8` |  |
| [BlockOverlay](mods/BlockOverlay/) | [Polyfrost/BlockOverlay](https://github.com/Polyfrost/BlockOverlay) | main | `3a6924edcb8e` |  |
| [Chatting](mods/Chatting/) | [Polyfrost/Chatting](https://github.com/Polyfrost/Chatting) | main | `6a3128517d46` |  |
| [ChatTweaks](mods/ChatTweaks/) | [Polyfrost/ChatTweaks](https://github.com/Polyfrost/ChatTweaks) | master | `529a1c1b4387` |  |
| [ColoredBedsDataModV1](mods/ColoredBedsDataModV1/) | [Polyfrost/ColoredBedsDataModV1](https://github.com/Polyfrost/ColoredBedsDataModV1) | modern-fabric | `0ad9d324a8e3` |  |
| [ColorSaturation](mods/ColorSaturation/) | [Polyfrost/ColorSaturation](https://github.com/Polyfrost/ColorSaturation) | main | `a7cbe15e6af1` |  |
| [ConfirmDisconnect](mods/ConfirmDisconnect/) | [Polyfrost/ConfirmDisconnect](https://github.com/Polyfrost/ConfirmDisconnect) | main | `e281e1506c20` |  |
| [CrashPatch](mods/CrashPatch/) | [Polyfrost/CrashPatch](https://github.com/Polyfrost/CrashPatch) | main | `1b8d0921dd92` |  |
| [DamageTint](mods/DamageTint/) | [Polyfrost/DamageTint](https://github.com/Polyfrost/DamageTint) | main | `60882209800f` |  |
| [DroppedItemTweaks](mods/DroppedItemTweaks/) | [Polyfrost/DroppedItemTweaks](https://github.com/Polyfrost/DroppedItemTweaks) | main | `54ff7ffb5e30` |  |
| [EvergreenHUD](mods/EvergreenHUD/) | [Polyfrost/EvergreenHUD](https://github.com/Polyfrost/EvergreenHUD) | oneconfig | `b5277751eea8` |  |
| [flashback-legacy](mods/flashback-legacy/) | [Polyfrost/flashback-legacy](https://github.com/Polyfrost/flashback-legacy) | main | `9c9eada08cbb` |  |
| [ForgeCompat](mods/ForgeCompat/) | [Polyfrost/ForgeCompat](https://github.com/Polyfrost/ForgeCompat) | main | `e688d4f5ba2b` |  |
| [FPSLimiter](mods/FPSLimiter/) | [Polyfrost/FPSLimiter](https://github.com/Polyfrost/FPSLimiter) | master | `fed4fbfee1fb` |  |
| [GlintColorizer](mods/GlintColorizer/) | [Polyfrost/GlintColorizer](https://github.com/Polyfrost/GlintColorizer) | main | `9d09f37e8e5c` |  |
| [Hytils-Reborn](mods/Hytils-Reborn/) | [Polyfrost/Hytils-Reborn](https://github.com/Polyfrost/Hytils-Reborn) | main | `c226d52f1cc1` |  |
| [Legacy-Crafty-Crashes](mods/Legacy-Crafty-Crashes/) | [Polyfrost/Legacy-Crafty-Crashes](https://github.com/Polyfrost/Legacy-Crafty-Crashes) | main | `2d0de72cce49` |  |
| [Legacy-Starlight](mods/Legacy-Starlight/) | [Polyfrost/Legacy-Starlight](https://github.com/Polyfrost/Legacy-Starlight) | main | `ed5214d0f9ff` |  |
| [LegacySkinLayers](mods/LegacySkinLayers/) | [Polyfrost/LegacySkinLayers](https://github.com/Polyfrost/LegacySkinLayers) | master | `b811d887a474` |  |
| [LegacyTweaks](mods/LegacyTweaks/) | [Polyfrost/LegacyTweaks](https://github.com/Polyfrost/LegacyTweaks) | master | `cd83264793da` |  |
| [LegacyWaveyCapes](mods/LegacyWaveyCapes/) | [Polyfrost/LegacyWaveyCapes](https://github.com/Polyfrost/LegacyWaveyCapes) | master | `6794db719cf6` |  |
| [MountOpacity](mods/MountOpacity/) | [Polyfrost/MountOpacity](https://github.com/Polyfrost/MountOpacity) | main | `26534991d88b` |  |
| [NumericalEnchantments](mods/NumericalEnchantments/) | [Polyfrost/NumericalEnchantments](https://github.com/Polyfrost/NumericalEnchantments) | main | `95fedf045287` |  |
| [OneClient](mods/OneClient/) | [Polyfrost/OneClient](https://github.com/Polyfrost/OneClient) | main | `6866470cf88f` |  |
| [OverflowAnimationsV2](mods/OverflowAnimationsV2/) | [Polyfrost/OverflowAnimationsV2](https://github.com/Polyfrost/OverflowAnimationsV2) | stonecutter | `d18446d55294` |  |
| [OverflowParticles](mods/OverflowParticles/) | [Polyfrost/OverflowParticles](https://github.com/Polyfrost/OverflowParticles) | main | `c04d92a6fc19` |  |
| [OverlayTweaks](mods/OverlayTweaks/) | [Polyfrost/OverlayTweaks](https://github.com/Polyfrost/OverlayTweaks) | main | `533fce27c087` |  |
| [PackManager](mods/PackManager/) | [Polyfrost/PackManager](https://github.com/Polyfrost/PackManager) | main | `0b1ed0500ff3` | Nur README; kein Mod-Quellcode |
| [PolyBlur](mods/PolyBlur/) | [Polyfrost/PolyBlur](https://github.com/Polyfrost/PolyBlur) | main | `3decac4975cb` |  |
| [PolyCrosshair](mods/PolyCrosshair/) | [Polyfrost/PolyCrosshair](https://github.com/Polyfrost/PolyCrosshair) | main | `11081ace5b10` |  |
| [PolyDebug](mods/PolyDebug/) | [Polyfrost/PolyDebug](https://github.com/Polyfrost/PolyDebug) | master | `162ad13d583c` |  |
| [Polydium](mods/Polydium/) | [Polyfrost/Polydium](https://github.com/Polyfrost/Polydium) | main | `27328449a84a` |  |
| [PolyFullBright](mods/PolyFullBright/) | [Polyfrost/PolyFullBright](https://github.com/Polyfrost/PolyFullBright) | master | `6b11db9c880f` |  |
| [PolyHitbox](mods/PolyHitbox/) | [Polyfrost/PolyHitbox](https://github.com/Polyfrost/PolyHitbox) | main | `ac776dc19d67` |  |
| [PolyNametag](mods/PolyNametag/) | [Polyfrost/PolyNametag](https://github.com/Polyfrost/PolyNametag) | main | `095579d9346e` |  |
| [PolyPatcher](mods/PolyPatcher/) | [Polyfrost/PolyPatcher](https://github.com/Polyfrost/PolyPatcher) | main | `e96a179939b6` | Fork |
| [PolyPlus](mods/PolyPlus/) | [Polyfrost/PolyPlus](https://github.com/Polyfrost/PolyPlus) | main | `c68c30a41c43` |  |
| [PolyReflex](mods/PolyReflex/) | [Polyfrost/PolyReflex](https://github.com/Polyfrost/PolyReflex) | main | `ff654ac980bf` |  |
| PolySnapper | [Polyfrost/PolySnapper](https://github.com/Polyfrost/PolySnapper) | main | – | Leeres Repository; kein Quellcode verfügbar |
| [PolySprint](mods/PolySprint/) | [Polyfrost/PolySprint](https://github.com/Polyfrost/PolySprint) | main | `52752ec8a3d0` | Fork |
| [PolyTime](mods/PolyTime/) | [Polyfrost/PolyTime](https://github.com/Polyfrost/PolyTime) | main | `04f9005b91e7` |  |
| PolyWaypoints | [Polyfrost/PolyWaypoints](https://github.com/Polyfrost/PolyWaypoints) | main | – | Leeres Repository; kein Quellcode verfügbar |
| [PolyWeather](mods/PolyWeather/) | [Polyfrost/PolyWeather](https://github.com/Polyfrost/PolyWeather) | main | `33844b1ce54d` |  |
| [PolyZoom](mods/PolyZoom/) | [Polyfrost/PolyZoom](https://github.com/Polyfrost/PolyZoom) | main | `1dfcbdc00356` |  |
| [REDACTION](mods/REDACTION/) | [Polyfrost/REDACTION](https://github.com/Polyfrost/REDACTION) | main | `fd5845a19038` |  |
| [RenderTweaks](mods/RenderTweaks/) | [Polyfrost/RenderTweaks](https://github.com/Polyfrost/RenderTweaks) | main | `e63007ada343` |  |
| [ScrollTweaks](mods/ScrollTweaks/) | [Polyfrost/ScrollTweaks](https://github.com/Polyfrost/ScrollTweaks) | main | `ebf5edf43938` |  |
| [ShakeTweaks](mods/ShakeTweaks/) | [Polyfrost/ShakeTweaks](https://github.com/Polyfrost/ShakeTweaks) | main | `7ad287aad4b8` |  |
| [SmartSearch](mods/SmartSearch/) | [Polyfrost/SmartSearch](https://github.com/Polyfrost/SmartSearch) | master | `bbdf050364d6` |  |
| [SoundTweaks](mods/SoundTweaks/) | [Polyfrost/SoundTweaks](https://github.com/Polyfrost/SoundTweaks) | master | `08b2789292bb` |  |
| [Spice](mods/Spice/) | [Polyfrost/Spice](https://github.com/Polyfrost/Spice) | master | `2d9d82908e9e` |  |
| [VanillaHUD](mods/VanillaHUD/) | [Polyfrost/VanillaHUD](https://github.com/Polyfrost/VanillaHUD) | main | `3f5ad1c3ef40` |  |
| [WindowedFullscreen](mods/WindowedFullscreen/) | [Polyfrost/WindowedFullscreen](https://github.com/Polyfrost/WindowedFullscreen) | master | `f8b93a284efd` |  |

### Basisbibliotheken und Integration

| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |
|---|---|---|---|---|
| [isolated-lwjgl3-loader](libraries/isolated-lwjgl3-loader/) | [Polyfrost/isolated-lwjgl3-loader](https://github.com/Polyfrost/isolated-lwjgl3-loader) | develop | `86eac89d8700` |  |
| [JTokens](libraries/JTokens/) | [Polyfrost/JTokens](https://github.com/Polyfrost/JTokens) | master | `b794a63b2afd` |  |
| [lwjgl3-repacked](libraries/lwjgl3-repacked/) | [Polyfrost/lwjgl3-repacked](https://github.com/Polyfrost/lwjgl3-repacked) | main | `b273a017b15e` |  |
| [OneConfig](libraries/OneConfig/) | [Polyfrost/OneConfig](https://github.com/Polyfrost/OneConfig) | v1 | `c2181c6ddd31` |  |
| [OneConfigLoader](libraries/OneConfigLoader/) | [Polyfrost/OneConfigLoader](https://github.com/Polyfrost/OneConfigLoader) | modern | `3eb69d46b944` |  |
| [plusrenderer](libraries/plusrenderer/) | [Polyfrost/plusrenderer](https://github.com/Polyfrost/plusrenderer) | main | `914ddf8cae38` |  |
| [PolyIO](libraries/PolyIO/) | [Polyfrost/PolyIO](https://github.com/Polyfrost/PolyIO) | develop | `9c991b99af32` |  |
| [PolyMixin](libraries/PolyMixin/) | [Polyfrost/PolyMixin](https://github.com/Polyfrost/PolyMixin) | 0.8.4 | `d5b78b0321de` | Fork |
| [polyui-jvm](libraries/polyui-jvm/) | [nextdayy/polyui-jvm](https://github.com/nextdayy/polyui-jvm) | master | `d0b50fae1f48` | Vom offiziellen Polyfrost-Link weitergeleitet |
| [pylon](libraries/pylon/) | [Polyfrost/pylon](https://github.com/Polyfrost/pylon) | main | `7c7cb32d4780` | Fork |
| [Server-API](libraries/Server-API/) | [Polyfrost/Server-API](https://github.com/Polyfrost/Server-API) | master | `24f825540462` |  |
| [skiko](libraries/skiko/) | [Polyfrost/skiko](https://github.com/Polyfrost/skiko) | master | `a19525e86d13` | Fork |
| [SkyblockAPI](libraries/SkyblockAPI/) | [Polyfrost/SkyblockAPI](https://github.com/Polyfrost/SkyblockAPI) | 4.0 | `f4a429e475b6` | Fork |
| [UniversalCraft](libraries/UniversalCraft/) | [Polyfrost/UniversalCraft](https://github.com/Polyfrost/UniversalCraft) | new-main | `12a52e0afcc4` | Fork |
| [ursa-minor](libraries/ursa-minor/) | [Polyfrost/ursa-minor](https://github.com/Polyfrost/ursa-minor) | master | `77cb53523ce5` | Fork |

### Von Polyfrost gepflegte Mod-Forks

| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |
|---|---|---|---|---|
| [Argentum](maintained_forks/Argentum/) | [Polyfrost/Argentum](https://github.com/Polyfrost/Argentum) | main | `98fd5913f1db` | Fork |
| [betterhurtcam](maintained_forks/betterhurtcam/) | [Polyfrost/betterhurtcam](https://github.com/Polyfrost/betterhurtcam) | ornithe-1.8.9 | `545607d7dac9` | Fork |
| [Blur](maintained_forks/Blur/) | [Polyfrost/Blur](https://github.com/Polyfrost/Blur) | ornithe-1.8.9 | `ee20a8288113` | Fork |
| [Dynamic-FPS](maintained_forks/Dynamic-FPS/) | [Polyfrost/Dynamic-FPS](https://github.com/Polyfrost/Dynamic-FPS) | 1.8.9 | `99f3c3921041` | Fork |
| [packed_packs](maintained_forks/packed_packs/) | [Polyfrost/packed_packs](https://github.com/Polyfrost/packed_packs) | mc/1.8.9 | `daed0844f4d4` | Fork |
| [quick-pack](maintained_forks/quick-pack/) | [Polyfrost/quick-pack](https://github.com/Polyfrost/quick-pack) | main | `1750636ae4b9` | Fork |
| [Sarcio](maintained_forks/Sarcio/) | [Polyfrost/Sarcio](https://github.com/Polyfrost/Sarcio) | main | `d7c541093b93` | Fork |
| [Snapper](maintained_forks/Snapper/) | [Polyfrost/Snapper](https://github.com/Polyfrost/Snapper) | multiversion | `5276d58dfd6e` | Fork |
| [sodium](maintained_forks/sodium/) | [Polyfrost/sodium](https://github.com/Polyfrost/sodium) | dev | `27bbd7f157a0` | Fork |
| [spark](maintained_forks/spark/) | [Polyfrost/spark](https://github.com/Polyfrost/spark) | legacy-1.8.9 | `5f4d25aaa1d5` | Fork |
| [Tooltip-Scroll-Fabric](maintained_forks/Tooltip-Scroll-Fabric/) | [Polyfrost/Tooltip-Scroll-Fabric](https://github.com/Polyfrost/Tooltip-Scroll-Fabric) | 26.1 | `3af15051d0a6` | Fork |
| [View-Model](maintained_forks/View-Model/) | [Polyfrost/View-Model](https://github.com/Polyfrost/View-Model) | 26.2.x | `2035b867143c` | Fork |

### Archivierte Mods

| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |
|---|---|---|---|---|
| [Canelex-KeyStrokes-Revamp](archived_mods/Canelex-KeyStrokes-Revamp/) | [Polyfrost/Canelex-KeyStrokes-Revamp](https://github.com/Polyfrost/Canelex-KeyStrokes-Revamp) | main | `e4b2ecec6e3c` | Archiviert |
| [ColoredBedsDataMod](archived_mods/ColoredBedsDataMod/) | [Polyfrost/ColoredBedsDataMod](https://github.com/Polyfrost/ColoredBedsDataMod) | main | `6f835ee19b64` | Archiviert |
| [CrosshairV2](archived_mods/CrosshairV2/) | [Polyfrost/CrosshairV2](https://github.com/Polyfrost/CrosshairV2) | main | `d8a0876dd873` | Archiviert |
| [Easeify](archived_mods/Easeify/) | [Polyfrost/Easeify](https://github.com/Polyfrost/Easeify) | main | `26f1846b4d86` | Archiviert |
| [FOVTweaks](archived_mods/FOVTweaks/) | [Polyfrost/FOVTweaks](https://github.com/Polyfrost/FOVTweaks) | master | `95355b54c2b3` | Archiviert |
| [Keystrokes-Reborn](archived_mods/Keystrokes-Reborn/) | [Polyfrost/Keystrokes-Reborn](https://github.com/Polyfrost/Keystrokes-Reborn) | main | `78c8c8bc16ed` | Archiviert |
| [OverflowAnimations](archived_mods/OverflowAnimations/) | [Polyfrost/OverflowAnimations](https://github.com/Polyfrost/OverflowAnimations) | main | `d97de23940dd` | Archiviert |
| [PolyPack](archived_mods/PolyPack/) | [Polyfrost/PolyPack](https://github.com/Polyfrost/PolyPack) | main | `26b0a4c37147` | Archiviert |
| [PolyZoomOld](archived_mods/PolyZoomOld/) | [Polyfrost/PolyZoomOld](https://github.com/Polyfrost/PolyZoomOld) | main | `fefb78a9bec7` | Archiviert |
| [Tabulous](archived_mods/Tabulous/) | [Polyfrost/Tabulous](https://github.com/Polyfrost/Tabulous) | main | `cc6fc2f1c4c1` | Archiviert |
| [VintageFix](archived_mods/VintageFix/) | [Polyfrost/VintageFix](https://github.com/Polyfrost/VintageFix) | main | `4237a588d15b` | Archiviert; Fork |

### Archivierte Basisbibliotheken

| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |
|---|---|---|---|---|
| [Crashylizer](archived_libraries/Crashylizer/) | [Polyfrost/Crashylizer](https://github.com/Polyfrost/Crashylizer) | main | `85f178202996` | Archiviert |
| [Elementa](archived_libraries/Elementa/) | [Polyfrost/Elementa](https://github.com/Polyfrost/Elementa) | main | `d4b78400bc26` | Archiviert; Fork |
| [interlaced](archived_libraries/interlaced/) | [Polyfrost/interlaced](https://github.com/Polyfrost/interlaced) | main | `5c90fb3d1679` | Archiviert |
| [keventbus-forge](archived_libraries/keventbus-forge/) | [Polyfrost/keventbus-forge](https://github.com/Polyfrost/keventbus-forge) | master | `5d1127a9200e` | Archiviert; Fork |
| [OmniCore](archived_libraries/OmniCore/) | [Polyfrost/OmniCore](https://github.com/Polyfrost/OmniCore) | main | `e6a1e2bcf6c8` | Archiviert |
| [OneConfig-Bootstrap](archived_libraries/OneConfig-Bootstrap/) | [Polyfrost/OneConfig-Bootstrap](https://github.com/Polyfrost/OneConfig-Bootstrap) | main | `1a60f363f56c` | Archiviert |
| [OneConfigWrapper](archived_libraries/OneConfigWrapper/) | [Polyfrost/OneConfigWrapper](https://github.com/Polyfrost/OneConfigWrapper) | main | `df2a14472d4d` | Archiviert |

### Build-Werkzeuge

| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |
|---|---|---|---|---|
| [architectury-loom](build_tools/architectury-loom/) | [Polyfrost/architectury-loom](https://github.com/Polyfrost/architectury-loom) | dev/1.6-polyfrost | `3da8c1b210ba` | Archiviert; Fork |
| [blossom](build_tools/blossom/) | [Polyfrost/blossom](https://github.com/Polyfrost/blossom) | master | `6b08693f8df5` | Archiviert; Fork |
| [polyfrost-gradle-toolkit](build_tools/polyfrost-gradle-toolkit/) | [Polyfrost/polyfrost-gradle-toolkit](https://github.com/Polyfrost/polyfrost-gradle-toolkit) | polyfrost | `d63097e13989` | Archiviert; Fork |
| [PolySigner](build_tools/PolySigner/) | [Polyfrost/PolySigner](https://github.com/Polyfrost/PolySigner) | main | `a89942558f4c` | Archiviert |

### Beispielprojekte

| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |
|---|---|---|---|---|
| [ExamplePolyUIMod](examples/ExamplePolyUIMod/) | [Polyfrost/ExamplePolyUIMod](https://github.com/Polyfrost/ExamplePolyUIMod) | main | `526c5975d8f2` | Archiviert |
| [OneConfigExampleMod](examples/OneConfigExampleMod/) | [Polyfrost/OneConfigExampleMod](https://github.com/Polyfrost/OneConfigExampleMod) | v0 | `4c80e1690249` |  |

### Zusätzliches Submodul

- [PolyUI / BuildFormat](libraries/polyui-jvm/format/) – Quelle: [Polyfrost/BuildFormat](https://github.com/Polyfrost/BuildFormat), festgelegter Commit `2b0ccc203e388d3624383a95b435faeed62c0b56`.
