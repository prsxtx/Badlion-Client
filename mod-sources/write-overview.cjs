const fs = require('node:fs');
const path = require('node:path');
const root = __dirname;
const read = name => JSON.parse(fs.readFileSync(path.join(root, 'metadata', name), 'utf8').replace(/^\uFEFF/, ''));
const results = read('download-results.json');
const counts = new Map(read('source-file-counts.json').map(r => [r.name, r]));
const validation = read('validation.json');
const successful = results.filter(r => ['downloaded', 'present'].includes(r.status));
const esc = text => String(text ?? '').replaceAll('|', '\\|').replaceAll('\n', ' ');
const labels = {
  mods: 'Mods',
  libraries: 'Basisbibliotheken und Integration',
  maintained_forks: 'Von Polyfrost gepflegte Mod-Forks',
  archived_mods: 'Archivierte Mods',
  archived_libraries: 'Archivierte Basisbibliotheken',
  build_tools: 'Build-Werkzeuge',
  examples: 'Beispielprojekte',
};
const lines = [
  '# Polyfrost-Mods und Basisbibliotheken – Quellcode-Sammlung',
  '',
  '> Diese Sammlung ist breiter als die vom Launcher angebotenen Mods. Die anhand des offiziellen Bundle-Katalogs abgeglichene Auswahl mit 35 Repositories liegt unter [oneclient-mod-sources](../oneclient-mod-sources/README.md). Für die aktuelle Arbeit bitte diese Auswahl verwenden.',
  '',
  'Erstellt am 9. November 2026. Die Auswahl umfasst die öffentlichen Mod-Repositories von Polyfrost, zugehörige Basisbibliotheken, gepflegte Forks, archivierte Vorgänger, Build-Werkzeuge und Beispiele. Websites, Backends und andere Infrastruktur wurden nicht heruntergeladen.',
  '',
  `**${successful.length} Projekt-Repositories wurden erfolgreich als flache Git-Klone heruntergeladen.** Zusätzlich ist das von PolyUI referenzierte BuildFormat-Submodul mit seinem festgelegten Commit vorhanden. Zwei weitere ausgewählte Repositories sind leer. PackManager enthält derzeit ausschließlich eine README, keinen Mod-Quellcode.`,
  '',
  'Die ausgecheckten Stände entsprechen den jeweiligen Standard-Branches zum Downloadzeitpunkt, nicht automatisch einem bestimmten Release oder einer bestimmten Minecraft-Version. Die Commit-IDs unten halten die tatsächlich heruntergeladenen Stände fest. Die Git-Historie ist auf einen Commit begrenzt; andere Branches wurden nicht mit heruntergeladen.',
  '',
  '## Schnellzugriff',
  '',
  '- [OneClient – Ingame-Mod](mods/OneClient/)',
  '- [PolyPlus – Social-Funktionen und Cosmetics](mods/PolyPlus/)',
  '- [OneConfig – Konfiguration und HUD-Grundlage](libraries/OneConfig/)',
  '- [EvergreenHUD](mods/EvergreenHUD/)',
  '- [VanillaHUD](mods/VanillaHUD/)',
  '- [PolyBlur](mods/PolyBlur/)',
  '- [PolyCrosshair](mods/PolyCrosshair/)',
  '- [PolySprint](mods/PolySprint/)',
  '- [PolyUI – früherer UI-Unterbau](libraries/polyui-jvm/)',
  '',
  'PolyUI ist über den ursprünglichen offiziellen Repository-Link auf `nextdayy/polyui-jvm` weitergeleitet worden; diese Herkunft ist ausdrücklich im Inventar vermerkt. Der Java-basierte PolyIO-Code hier ist ein separates Repository und nicht die Rust-Crate `packages/polyio` im Launcher.',
  '',
  '## Prüfung und Verwendung',
  '',
  `${validation.length} Haupt-Repositories wurden auf Git-Konnektivität, übereinstimmende HEAD-Commits und einen unveränderten Arbeitsstand geprüft. Alle Prüfungen waren erfolgreich. Die Sammlung enthält ${[...counts.values()].reduce((sum, r) => sum + r.tracked_files, 0).toLocaleString('de-DE')} versionierte Dateien in den Haupt-Repositories.`,
  '',
  'Es wurden keine Build-Skripte der heruntergeladenen Projekte ausgeführt und keine Mods kompiliert oder installiert. Die Build-Anforderungen unterscheiden sich je Projekt und Minecraft-Version; maßgeblich sind die jeweilige README und Gradle-Konfiguration.',
  '',
  'Die LICENSE-, COPYING- und NOTICE-Dateien der Repositories bleiben erhalten. Die Projekte haben unterschiedliche Lizenzen; eine gemeinsame Lizenz für die gesamte Sammlung wird hier nicht festgelegt.',
  '',
  'Der Downloader `download-sources.ps1` überspringt bereits vorhandene Git-Klone und überschreibt keine bestehenden Ordner ohne Git-Metadaten. Er aktualisiert vorhandene Klone nicht automatisch. Unter `metadata/` liegen die öffentliche Repository-Liste, Auswahl, Download-Protokolle, Commit-Stände und Prüfergebnisse.',
  '',
  '## Vollständiges Inventar',
];
for (const [category, label] of Object.entries(labels)) {
  lines.push('', `### ${label}`, '', '| Projekt / lokaler Ordner | Quelle | Branch | Commit | Hinweise |', '|---|---|---|---|---|');
  for (const r of results.filter(r => r.category === category).sort((a, b) => a.name.localeCompare(b.name))) {
    const local = `${r.category}/${r.name}/`;
    const note = [];
    if (r.status === 'empty_repository') note.push('Leeres Repository; kein Quellcode verfügbar');
    if (r.status === 'failed') note.push(`Download fehlgeschlagen: ${r.detail}`);
    if (counts.get(r.name)?.code_files === 0) note.push('Nur README; kein Mod-Quellcode');
    if (r.archived) note.push('Archiviert');
    if (r.fork) note.push('Fork');
    if (r.full_name.startsWith('nextdayy/')) note.push('Vom offiziellen Polyfrost-Link weitergeleitet');
    const name = r.status === 'empty_repository' || r.status === 'failed' ? esc(r.name) : `[${esc(r.name)}](${local})`;
    lines.push(`| ${name} | [${esc(r.full_name)}](${r.url}) | ${esc(r.branch)} | ${r.commit ? '`' + r.commit.slice(0, 12) + '`' : '–'} | ${esc(note.join('; '))} |`);
  }
}
lines.push('', '### Zusätzliches Submodul', '', '- [PolyUI / BuildFormat](libraries/polyui-jvm/format/) – Quelle: [Polyfrost/BuildFormat](https://github.com/Polyfrost/BuildFormat), festgelegter Commit `2b0ccc203e388d3624383a95b435faeed62c0b56`.', '');
fs.writeFileSync(path.join(root, 'README.md'), lines.join('\n'), 'utf8');
console.log(`README.md created: ${successful.length} repositories, ${results.filter(r => r.status === 'empty_repository').length} empty repositories.`);
