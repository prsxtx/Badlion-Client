# Client-Erweiterungen

Diese Anleitung beschreibt die im Repository vorhandene OneConfig-Seiten-API. Ihre UI-Verträge sind als `ExperimentalOneConfigUiApi` markiert. Eine Erweiterung wird gegen den konkreten ausgelieferten Clientstand gebaut und für jede unterstützte Minecraft-Version geprüft. Die Anleitung ist kein Versprechen einer unveränderlichen Binärschnittstelle.

## Eine eigene Menüseite registrieren

Einmal aus dem Client-Initialisierungspfad registrieren. Die folgenden Typen liegen unter `org.polyfrost.oneconfig.api.ui.v1.page`; `OneConfigUI` liegt unter `org.polyfrost.oneconfig.api.ui.v1`.

```kotlin
@OptIn(ExperimentalOneConfigUiApi::class)
object ExamplePage : OneConfigPage(
    "example:dashboard",
    PageText.literal("Example"),
    "assets/example/icons/dashboard.svg",
    PageGroup.MODS_AND_OPTIONS,
) {
    override val order: Int get() = 220

    @Composable
    override fun Content() {
        BasicText("Example dashboard")
    }
}

fun registerExample() {
    if (OneConfigPages.byId(ExamplePage.id) == null) {
        OneConfigPages.register(ExamplePage)
    }
}

fun openExample() = OneConfigUI.open("example:dashboard")
```

`BasicText` stammt aus `androidx.compose.foundation.text`; `Composable` aus `androidx.compose.runtime`. Die Opt-in-Annotation stammt aus `org.polyfrost.oneconfig.api.ui.v1`. Die Funktionen, die experimentelle Typen verwenden, benötigen ebenfalls das Opt-in, beispielsweise als Dateiannotation. Das SVG muss als eigene Ressource mitgeliefert werden.

Seiten-IDs müssen einen Namensraum besitzen und dem Muster `[a-z0-9_.-]+:[a-z0-9_./-]+` entsprechen. Doppelte IDs werden abgewiesen. `unregister(id)` entfernt eine Seite. `PageText.translatable(key, fallback)` ergänzt Übersetzungen. Eigene Gruppen entstehen über `PageGroup.create`; die vorhandenen Gruppen heißen `MODS_AND_OPTIONS`, `PERSONALIZATION` und `ONECONFIG`. `showInSidebar`, `order` und `searchPlaceholder` steuern die Darstellung.

Die tatsächliche Integration steht in `oneclient-unified/modules/PolyPlus/src/main/kotlin/org/polyfrost/polyplus/client/gui/PolyPlusOneConfigIntegration.kt`. Dort werden unter anderem Performance, Notizen und die Rang-Vorschau mit diesem Vertrag registriert.

## Versionsabhängiger Code

`oneclient-unified/config/versions.json` legt die sieben Zielversionen und ihre Quellversionen fest. Stonecutter verzweigt Minecraft-Aufrufe im Quellcode, etwa `//? if >1.8.9` oder `//? if >=26.1`. Die gemeinsame Compose-Seite kann dabei unverändert bleiben. Native HUD-, Eingabe-, Resourcepack- und Renderaufrufe gehören in die jeweilige Versionsverzweigung. Ein Client-Build darf nur Minecraft-Klassen seiner Zielversion enthalten.

Nach Änderungen an gemeinsamen Laufzeitklassen zuerst `node tools/build-runtime.mjs`, danach beispielsweise `node tools/build.mjs --module=PolyPlus --offline` im Verzeichnis `oneclient-unified` ausführen. Die Buildberichte unter `build/source-builds-<Modul>-all.json` müssen sämtliche angeforderten Ziele als erfolgreich ausweisen. `--offline` benötigt die bereits vorhandenen Abhängigkeiten.

## Lebensdauer, Daten und Berechtigungen

Compose-Zustand bleibt in `remember`; Ressourcen und laufende Aufzeichnungen werden mit `DisposableEffect` aufgeräumt. Datei- und Netzwerkarbeit läuft außerhalb des Renderpfads. Minecraft-Objekte und Resourcepack-Änderungen werden auf dem Client-Hauptthread angefasst. Benutzereingaben und Verbindungswechsel müssen laufende Vorgänge abbrechen beziehungsweise ihre Ergebnisse dem richtigen Account zuordnen.

Die Sichtbarkeit einer Seite verleiht keine Berechtigung. Private Funktionen prüfen am eigentlichen Ausführungspunkt die frische, an den Account gebundene Freigabe. Ein lokal gesetzter Schalter, ein Rang-Vorschaubild oder ein gespeicherter Profilname ersetzt diese Prüfung nicht. Erweiterungen verwenden die vorhandenen verifizierten Service-Verträge und speichern keine Minecraft-Zugangstoken in ihren Einstellungen.

## Prüfung vor einer Veröffentlichung

Quellcode-Builds prüfen die Versionsadapter. Anschließend folgen isolierte Starts jeder Zielversion und Interaktionstests der betroffenen Oberflächen. `tools/check-expansion-matrix.mjs` prüft die lokalen Erweiterungs-Testpakete; `tools/check-expansion-ui.mjs` führt die echte Menü- und Benchmark-Interaktion unter 26.2 aus. Beide erzeugen lokale Prüfnachweise und veröffentlichen kein Update. Ein erfolgreicher Start belegt weder Multiplayer-Synchronisierung noch eine bestimmte Bildrate.
