# Badlion Client

Lokaler Arbeitsstand seit 4. Dezember 2026: Quellen und Cache. Fertige JARs und alte Testausgaben sind aus dem Projekt entfernt; neue Builds erzeugen sie wieder. Aufbewahrte Releases, Cape-Bilder und Testnachweise liegen unter `D:\OneLauncher-Aufbewahrung\20261204-194515`; Details stehen im übergeordneten README. Die folgenden Build-Beschreibungen gelten weiterhin, Angaben zu bereits vorhandenen `dist/`-Ausgaben beschreiben den früheren Build-Stand.

Quellcode-Integration der Polyfrost-Komponenten aus den offiziellen OneClient-Bundles. Das Projekt ist eine lokale, inoffizielle Zusammenführung und kein offizielles Polyfrost-Release.

## Ziel und aktueller Prüfstand

Das Build-System erzeugt je Minecraft-Version eine gemeinsame Mod mit der ID `oneclient_unified`. Die Funktionen werden aus den Quellen unter `modules/` gebaut. Ihre Klassen und Ressourcen werden direkt in die gemeinsame JAR integriert, nicht als einzelne Mod-JARs hineingelegt. Es bleibt genau eine vom Loader geladene Mod-Beschreibung.

Alle 35 ausgewählten Quellcode-Projekte sind für ihre vorgesehenen Zielversionen gebaut. Unter `dist/` liegen sieben vollständige experimentelle Gesamt-JARs. Die Strukturprüfung bestätigt für jede Ausgabe genau einen Mod-Eintrag, vollständige Startklassen und Mixins sowie null eingebettete JARs. Die 20 Integrationstests und der zusätzliche JVM-Regressionstest für frische HUD-Profile bestehen.

Der genaue Laufzeitstand steht im jeweiligen `*.report.json` unter `runtimeSmoke`: Start, Renderer, verwendete Java-Version, getestete SHA-256 und Protokoll. Diese Starttests sind keine vollständigen Spiel- oder Mehrspieler-Tests. Onlinefunktionen wurden nicht mit einem angemeldeten Konto geprüft. Die Dateien bleiben deshalb als experimentelle Integration gekennzeichnet.

| Minecraft | Plattform | Ausgewählte Quellcode-Projekte |
|---|---|---:|
| 1.8.9 | Ornithe / Fabric Loader | 35 |
| 1.21.1 | Fabric | 23 |
| 1.21.10 | Fabric | 23 |
| 1.21.11 | Fabric | 24 |
| 26.1.2 | Fabric | 24 |
| 26.2 | Fabric | 24 |
| 26.3 | Fabric | 24 |

Die 26.1.2-Ausgabe verwendet die upstream als `26.1` bezeichneten Quellcode-Knoten. Optionale Polyfrost-Funktionen aus den Bundles sind in der jeweiligen Auswahl enthalten. Drittanbietermods aus den Launcher-Bundles wurden nicht in diese Auswahl aufgenommen; externe Laufzeitbibliotheken und der Modloader bleiben erforderlich.

Der spätere Titans-Port ergänzt das bereits vorhandene PolyFullBright-Modul auf allen modernen Zielversionen; dessen neuer Standard ist dort ausgeschaltet. Die ursprüngliche Legacy-Vorauswahl und gespeicherte Einstellungen bleiben erhalten. Der laufende Funktions- und Prüfstatus steht in `../docs/titans-port/STATUS.md`.

Für die Verwendung eine eigene Instanz mit passendem Loader anlegen und die Gesamt-JAR anstelle der integrierten Einzelmods installieren. Die OneConfig-Oberfläche bleibt enthalten. Für 1.8.9 wird die Ornithe-Umgebung mit ihren aktualisierten Basisbibliotheken benötigt; für 1.21.x Java 21, für 1.8.9 und 26.x Java 25. Die externen Mod-Abhängigkeiten stehen im Loader-Descriptor und werden zusätzlich in `dist/INSTALLATION.md` zusammengefasst.

## Bauen

Voraussetzungen: Node.js 22 oder neuer, JDK 25 sowie Internet für die ursprünglichen Gradle-Abhängigkeiten. Einzelne Unterprojekte verwenden zusätzlich die Java-21-Toolchain. Die Gradle-Versionen werden über die jeweiligen Wrapper bezogen.

```powershell
$env:UNIFIED_JAVA_HOME = 'C:\Program Files\Java\jdk-25'
npm ci --ignore-scripts
npm run build:runtime
npm run prepare:legacy
npm test
npm run build -- --jobs=2
```

Eine bestimmte Version oder ein einzelnes Quellcode-Projekt kann gezielt gebaut werden:

```powershell
npm run build -- --version=26.3 --jobs=2
npm run build -- --version=26.3 --module=PolyBlur --jobs=1
npm run assemble
```

Ein Einzelprojekt-Build erzeugt noch keine vollständige Badlion-Client-Gesamtmod. Eine Gesamt-JAR wird erst geschrieben, wenn die Quellen aller zu dieser Minecraft-Version gehörenden Projekte erfolgreich gebaut wurden und die Zusammenführung keine ungelösten Konflikte findet.

`npm run assemble` verwendet die erfolgreichen vollständigen Builds und gezielten Wiederholungen unter `build/source-builds*.json`, ohne die Kompilierung erneut zu starten. Fehlgeschlagene Projekte werden dabei nicht durch offizielle fertige Mod-Dateien ersetzt.

Dateinamen der vollständigen Ausgaben: `dist/Badlion-Client-<Minecraft>-<Plattform>-0.1.0.jar`. Jeder Ausgabe liegt ein Bericht mit den integrierten Komponenten und Prüfsummen bei. Die Datei ersetzt die integrierten Einzelmods und darf nicht zusätzlich zu denselben Einzelmods installiert werden.

## Aufbau

- `modules/`: die ausgewählten Java-/Kotlin-Projekte mit ihren ursprünglichen Versionsanpassungen und Lizenzdateien.
- `runtime/`: gemeinsame Kompatibilitätsschicht und Sprachadapter. Der echte Loader lädt eine Mod; integrierte Funktionen erhalten weiterhin die passenden Namen, Versionen, Symbole und Konfigurationseigentümer ihrer Komponenten.
- `tools/build.mjs`: baut die ursprünglichen Quellcode-Knoten mit einer gemeinsamen Compile-Abhängigkeit auf die Kompatibilitätsschicht und sammelt ausschließlich Produktionsartefakte.
- `tools/merge.mjs`: führt Klassen, Ressourcen, Startpunkte, Mixins, ServiceLoader-Einträge und Zugriffsregeln zusammen. Widersprüchliche Klassendefinitionen führen zu einem Fehler statt zu einem stillschweigenden Überschreiben.
- `config/versions.json`: die sieben Zielversionen und ihre Komponenten.
- `config/upstreams.json`: Herkunft, Branches und ursprüngliche Commit-Stände.
- `test/`, `runtime/src/test/`: Prüfungen der Zusammenführung und der Komponenten-API, einschließlich der älteren Gson-API von Legacy-Minecraft.

Die ursprünglichen Paketnamen und Funktionskonfigurationen bleiben erhalten, um Mixins, gespeicherte Einstellungen und bestehende Ressourcenpfade weiterverwenden zu können. Der OneConfig-Bildschirm bleibt die gemeinsame Einstellungsoberfläche. Die virtuelle Komponenten-Metadatenansicht wird nur vom integrierten Quellcode verwendet; sie registriert keine zusätzlichen Mods im echten Loader.

## Anpassungen der Upstream-Builds

Die Zugriffe `FabricLoader.getInstance()` im integrierten Quellcode werden auf `UnifiedPlatform.loader()` umgestellt. So beziehen sich beispielsweise Versionsabfragen und OneConfig-Konfigurationen auf die ursprüngliche Funktion, obwohl die Klassen nun in derselben Mod liegen.

In OneConfig wurden zwei nicht erreichbare `nexus.prsm.wtf`-Spiegeladressen entfernt. Die übrigen offiziellen Maven-Repositories bleiben bestehen.

Der private Mod-Menu-API-Adapter von OneConfig wird als einzelne Klassenressourcen integriert. Der angepasste Ladeweg stellt diese nur dann in einem lokalen Klassenverzeichnis bereit, wenn kein echtes Mod Menu installiert ist; eine eingebettete Hilfs-JAR entfällt.

Für die älteren Fabric-Versionen werden auch diese Hilfsklassen mit Loom in die Produktionsnamen von Minecraft umbenannt. Die bewusst aus den 1.8.9-Quellen ausgeschlossenen modernen Mod-Menu- und Voicechat-Startpunkte werden dort nicht als ladbare Klassen deklariert.

PolyBlurs Kameraberechnung verwendet für 1.8.9 den vorhandenen `MathHelper` mit derselben Grad-Normalisierung, für moderne Versionen weiterhin `Mth`. Der ursprüngliche unbedingte Import ließ den aktuellen Upstream-Stand für 1.8.9 nicht kompilieren.

Die gemeinsame MixinSquared-Abhängigkeit ist auf `0.3.7-beta.3` vereinheitlicht. Doppelte Adventure- und Hypixel-Datenklassen werden anhand genau geprüfter SHA-256-Paare behandelt; die Begründungen stehen in `config/reviewed-class-duplicates.json`. Beim neueren Hypixel-Datenmodell verhindert eine zusätzliche Prüfung Verweise auf den entfernten alten Rangnamen. Andere abweichende Klassendefinitionen bleiben ein Fehler.

Windows-Zeilenenden werden für OverflowParticles und OverflowAnimations normalisiert, damit die ursprünglichen Stonecutter-Ersetzungen und Formatprüfungen greifen. PolyHitbox baut gegen die hier verwendete OneConfig-API 1.6.2 und verwendet denselben Mapping-Helfer wie die übrigen Mods. Spark erhält im Quellcode-Archiv eine ausdrücklich auf den ursprünglichen Commit bezogene Versionsnummer.

Die Shader der alten GUI-Blur-Mod haben eigene Programmnamen, damit sie die OneConfig-Shader nicht überschreiben. Die gemeinsame Ressourcenbeschreibung verwendet das Format der jeweiligen Minecraft-Version. Native MoltenVK-Prüfsummen werden gegen die tatsächlich integrierten Binärdateien geprüft; Nettys modul- und plattformspezifische Diagnosemetadaten bleiben erhalten.

VanillaHUD führt in einem neuen Profil keine Migration nicht vorhandener HUDs aus. So entstehen keine unvollständigen Konfigurationsdateien vor der Registrierung der HUD-Anbieter. Dafür liegt ein gesonderter Regressionstest unter `patches/HudFreshProfileTest.kt`.

Ceras Quellcode erwartet `com.ventooth.swansong:uniforms:dev`, `shaderpack:dev` und `gl:dev` ausschließlich in Maven Local. Das Bootstrap-Werkzeug entnimmt genau diese externen Bibliotheks-JARs dem per SHA-1 geprüften offiziellen Cera-Build und stellt sie im projektlokalen Cache bereit. Ceras eigener Funktionscode wird dabei weiterhin aus Quellcode kompiliert. Die Herkunft und SHA-256-Werte stehen in `build/legacy-libraries.json`.

Looms CI-Modus überspringt die für IDEs gedachte Aufbereitung von Abhängigkeits-Quelltexten. Die eigenen Produktionsklassen werden weiterhin kompiliert und für die passende Minecraft-Version umbenannt.

## Lokale Starttests

`tools/prepare-runtime-test.mjs <Version>` bereitet eine getrennte Entwicklungsinstanz aus offiziellen Metadaten vor. `tools/run-runtime-test.mjs <Version> <JAR> <Sekunden>` startet für jeden Test ein neues Profil unter `build/runtime-tests/`, schaltet sämtliche Minecraft-Soundkategorien aus und protokolliert die genaue geprüfte Datei. Bestehende Launcher-Profile und Konten werden nicht verwendet. Zustimmung zu Nutzungsbedingungen und Datenschutz wird nicht automatisch erteilt.

## Lizenzen

Die ursprünglichen Lizenzdateien und Urheberangaben liegen in den jeweiligen Modulen. Lizenz- und NOTICE-Dateien aus den kompilierten Abhängigkeiten werden in der Gesamt-JAR unter `META-INF/licenses/<Komponente>/` aufbewahrt. Insbesondere gelten für OneConfig zusätzlich zu LGPL die im ursprünglichen LICENSE-Dokument enthaltenen zusätzlichen Bedingungen. Dieses Integrationsprojekt ersetzt keine Upstream-Lizenz durch eine gemeinsame neue Lizenz.

## Herkunft

Die Auswahl beruht auf dem offiziellen [OneClient-Bundle-Katalog](https://data-v2.polyfrost.org/oneclient/bundles/metadata.json), abgeglichen am 9. November 2026. Die Quellen wurden zuvor unter `../oneclient-mod-sources/` dokumentiert. Der Arbeitsstand hier enthält Kopien der Quellen, keine Änderungen an den ursprünglichen Git-Klonen.
