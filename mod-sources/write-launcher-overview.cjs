const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, '..', 'oneclient-mod-sources');
const read = name => JSON.parse(fs.readFileSync(path.join(root, 'metadata', name), 'utf8').replace(/^\uFEFF/, ''));
const repos = read('repositories.json').sort((a, b) => a.name.localeCompare(b.name));
const catalog = read('catalog.json');
const bundles = read('bundle-results.json');
const mods = read('all-bundle-mods.json');
const versions = Object.keys(catalog.versions);
const escape = s => String(s ?? '').replaceAll('|', '\\|').replaceAll('\n', ' ');
const versionSort = arr => versions.filter(v => arr.includes(v));
const lines = [
  '# Tatsächlich angebotene OneClient-Mods: Polyfrost-Quellcodes', '',
  'Stand: 9. November 2026. Diese Sammlung ersetzt die zuvor zu breite Auswahl als Arbeitsgrundlage für die vom Launcher angebotenen Polyfrost-Mods.', '',
  `Die Auswahl wurde aus **${bundles.length} offiziellen OneClient-Bundles für ${versions.length} Minecraft-Versionen** ermittelt. Alle heruntergeladenen Bundle-Archive wurden gegen ihren SHA-1-Wert im Launcher-Katalog geprüft; gespeichert wurden ihre Manifeste. Die eigentlichen Mod-JARs wurden nicht heruntergeladen.`, '',
  `Enthalten sind **${repos.length} unabhängige Git-Repositories**, deren Code in den aktuellen Bundles als eigenständiger Mod bzw. als eigenständige Bibliotheks-JAR referenziert ist und deren offizieller Quellcode zu Polyfrost gehört. Optional angebotene Dateien sind ebenfalls berücksichtigt.`, '',
  '## Geltungsbereich', '',
  '- Wie vom Nutzer ausgewählt: Polyfrost-Mods und mitgelieferte Basisbibliotheken. Die offiziellen Bundles enthalten zusätzlich Drittanbietermods; deren Download- und Quellcode-Links stehen im vollständigen Manifest-Inventar, ihre Repositories wurden hier nicht geklont.',
  '- Alle vom Katalog angebotenen Minecraft-Versionen werden berücksichtigt. Der tatsächliche Download hängt von der gewählten Version, Bundle-Auswahl und individuellen Einstellungen ab.',
  '- Build-Werkzeuge, Beispiele, archivierte Vorgänger und sonstige Bibliotheken aus der alten Sammlung sind ausgeschlossen, wenn keine eigenständige JAR im aktuellen Bundle-Katalog auf sie verweist.',
  '- Compose Multiplatform und OneConfig verwenden denselben OneConfig-Quellcode: das Compose-Bundle liegt unter `OneConfig/modules/compose-bundle`.',
  '- Die Downloads enthalten aktuelle Quellcode-Stände auf den zugeordneten Branches. Die exakten ausgelieferten JAR-Dateinamen und SHA-1-Werte sind zusätzlich dokumentiert; ein Default-Branch-Commit ist nicht automatisch der historische Build-Commit jeder JAR.',
  '- Bei expliziten Branch-Verweisen wurden diese berücksichtigt, insbesondere `Tooltip-Scroll-Fabric/1.8.9` und `Dynamic-FPS/1.8.9`.', '',
  '## Minecraft-Versionen', '',
  '| Minecraft | Loader | Bundle-Anzahl | Enthaltene Polyfrost-Quellcode-Repositories |',
  '|---|---|---:|---:|',
];
for (const version of versions) {
  const loaders = Object.keys(catalog.versions[version]);
  const found = repos.filter(r => r.occurrences.some(o => o.mc_version === version));
  lines.push(`| ${version} | ${loaders.join(', ')} | ${bundles.filter(b => b.mc_version === version).length} | ${found.length} |`);
}
lines.push('', '## Quellcode-Repositories', '', '| Quellcode | Offizielle Quelle | Branch | Commit | Minecraft-Versionen |', '|---|---|---|---|---|');
for (const repo of repos) {
  const supported = versionSort([...new Set(repo.occurrences.map(o => o.mc_version))]);
  lines.push(`| [${escape(repo.name)}](sources/${repo.name}/) | [${escape(repo.full_name)}](${repo.url}) | ${escape(repo.branch)} | \`${repo.commit.slice(0, 12)}\` | ${supported.join(', ')} |`);
}
lines.push('', '## Nachweise und Prüfung', '',
  '- [Offizieller Bundle-Katalog](https://data-v2.polyfrost.org/oneclient/bundles/metadata.json)',
  '- [Bundle-Definitionen und Generierung](https://github.com/Polyfrost/DataStorageV2/tree/main/data/oneclient/bundles)',
  '- [Geprüfte Bundle-Manifeste](metadata/bundle-results.json)',
  '- [Vollständiges Mod-Inventar, einschließlich Drittanbietern](metadata/all-bundle-mods.json)',
  '- [Ausgewählte Repositories und Git-Prüfergebnisse](metadata/repositories.json)',
  '- [Ausgelieferte Polyfrost-Dateien je Version, CSV](metadata/polyfrost-mod-files.csv)', '',
  `${repos.length} Git-Repositories wurden auf korrekte Branches, Git-Konnektivität und unveränderte Arbeitsverzeichnisse geprüft. Die Klone sind unabhängig von der älteren Sammlung und verwenden keine Git-Alternates. Es wurden keine Build-Skripte ausgeführt. Die jeweiligen Lizenzdateien sind enthalten.`, '',
  'Die ältere, umfassendere Sammlung bleibt unter `../mod-sources` bestehen. Dieser Ordner hier enthält ausschließlich die abgeglichene Auswahl.', '');
fs.writeFileSync(path.join(root, 'README.md'), lines.join('\n'));
const csv = [['Minecraft', 'Loader', 'Bundle', 'BundleStandardAktiv', 'DateiStandardAktiv', 'Versteckt', 'Dateityp', 'Datei', 'Projekt', 'Quellcode', 'SHA1']];
for (const f of mods.filter(f => f.selected_polyfrost)) csv.push([f.mc_version, f.loader, f.bundle_name, f.bundle_enabled, f.file_enabled, f.hidden, f.file_type, f.path, f.project_title, f.source_repository, f.sha1]);
const csvCell = v => `"${String(v ?? '').replaceAll('"', '""')}"`;
fs.writeFileSync(path.join(root, 'metadata', 'polyfrost-mod-files.csv'), '\uFEFF' + csv.map(r => r.map(csvCell).join(';')).join('\r\n'));
console.log(`Created README and inventory for ${repos.length} repositories; all verified: ${repos.every(r => r.verified)}`);
