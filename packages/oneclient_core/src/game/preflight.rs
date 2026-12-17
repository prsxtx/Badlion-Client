//! Read-only checks before launching. Loader resolution remains the authority for complex constraints.
use std::{collections::{BTreeMap, HashSet}, path::Path};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use oneclient_common::domain::GameLoader;
use oneclient_content::packages::{fabric_version, read_jar_bundled_mod_ids};

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
pub struct PreflightReport { pub checked_jars: usize, pub errors: Vec<String>, pub warnings: Vec<String> }
#[derive(Clone)]
struct Mod { file: String, id: String, value: Value }

fn parse_fabric_descriptor(bytes: &[u8]) -> serde_json::Result<Value> {
    let strict = serde_json::from_slice(bytes);
    if strict.is_ok() || !bytes.contains(&b'\n') && !bytes.contains(&b'\r') {
        return strict;
    }

    // Fabric accepts literal line breaks in quoted strings, including mod descriptions.
    // Escape only those line breaks so other syntax errors still fail preflight.
    let mut normalized = Vec::with_capacity(bytes.len());
    let mut in_string = false;
    let mut escaped = false;
    let mut changed = false;
    for &byte in bytes {
        if escaped {
            escaped = false;
        } else if in_string && byte == b'\\' {
            escaped = true;
        } else if byte == b'"' {
            in_string = !in_string;
        } else if in_string && matches!(byte, b'\n' | b'\r') {
            normalized.extend_from_slice(if byte == b'\n' { b"\\n" } else { b"\\r" });
            changed = true;
            continue;
        }
        normalized.push(byte);
    }
    if changed { serde_json::from_slice(&normalized) } else { strict }
}

fn predicate(version: &str, expression: &str) -> Option<bool> {
    let expression = expression.trim();
    if expression.is_empty() || expression == "*" { return Some(true); }
    let mut result = true;
    for term in expression.split_whitespace() {
        if term == "||" { return None; }
        let (operator, bound) = [">=", "<=", ">", "<", "=", "~", "^"].into_iter().find_map(|op| term.strip_prefix(op).map(|bound| (op, bound))).unwrap_or(("=", term));
        if bound.contains('*') || bound.contains('x') || bound.contains('X') {
            if operator != "=" || bound.split('.').any(|part| part != "*" && part != "x" && part != "X" && !part.bytes().all(|c| c.is_ascii_digit())) { return None; }
            let prefix = bound.trim_end_matches(['*', 'x', 'X']).trim_end_matches('.');
            result &= version == prefix || version.starts_with(&format!("{prefix}.")); continue;
        }
        if !bound.chars().next().is_some_and(|c| c.is_ascii_digit()) || version.contains("${") { return None; }
        let ordering = fabric_version::compare(version, bound);
        result &= match operator {
            ">=" => !ordering.is_lt(), "<=" => !ordering.is_gt(), ">" => ordering.is_gt(), "<" => ordering.is_lt(),
            "~" | "^" => {
                let mut numbers = bound.split('.').map(str::parse::<u64>).collect::<Result<Vec<_>, _>>().ok()?;
                if numbers.is_empty() { return None; }
                let index = if operator == "~" { if numbers.len() > 1 { 1 } else { 0 } } else { numbers.iter().position(|v| *v != 0).unwrap_or(numbers.len() - 1) };
                numbers[index] = numbers[index].checked_add(1)?; for v in &mut numbers[index+1..] { *v = 0; }
                let upper = numbers.iter().map(ToString::to_string).collect::<Vec<_>>().join(".");
                !ordering.is_lt() && fabric_version::compare(version, &upper).is_lt()
            }
            _ => ordering.is_eq(),
        };
    }
    Some(result)
}
fn matches(version: &str, requirement: &Value) -> Option<bool> {
    match requirement {
        Value::String(value) => predicate(version, value),
        Value::Array(values) => { let mut unknown = false; for value in values { match matches(version, value) { Some(true) => return Some(true), None => unknown = true, _ => {} } } if unknown { None } else { Some(false) } },
        _ => None,
    }
}

pub async fn inspect(directory: &Path, minecraft: &str, loader: GameLoader, loader_version: Option<&str>, java: Option<u32>, dependency_overrides: Option<&Path>) -> PreflightReport {
    inspect_impl(directory, minecraft, loader, loader_version, java, dependency_overrides, true).await
}

/// Keep launch checks inexpensive. Nested resolution is advisory until the user runs the full scan.
pub async fn inspect_before_launch(directory: &Path, minecraft: &str, loader: GameLoader, loader_version: Option<&str>, java: Option<u32>, dependency_overrides: Option<&Path>) -> PreflightReport {
    inspect_impl(directory, minecraft, loader, loader_version, java, dependency_overrides, false).await
}

async fn inspect_impl(directory: &Path, minecraft: &str, loader: GameLoader, loader_version: Option<&str>, java: Option<u32>, dependency_overrides: Option<&Path>, scan_bundled: bool) -> PreflightReport {
    let mut report = PreflightReport::default();
    if !matches!(loader, GameLoader::Fabric | GameLoader::Ornithe) {
        report.warnings.push("Detailed metadata checks currently apply to Fabric and Ornithe; this loader performs its own resolution.".into()); return report;
    }
    let Ok(mut entries) = tokio::fs::read_dir(directory).await else { return report; };
    let overridden = match dependency_overrides {
        Some(path) => tokio::fs::try_exists(path).await.unwrap_or(true),
        None => false,
    };
    if overridden { report.warnings.push("Fabric dependency overrides are present. Dependency conflicts are resolved by the loader; archive and duplicate-ID checks still apply.".into()); }
    let mut mods = Vec::new(); let mut versions = BTreeMap::new(); let mut ambiguous = HashSet::new();
    let mut unresolved_bundled = false;
    versions.insert("minecraft".to_string(), minecraft.to_string());
    if let Some(version) = loader_version { versions.insert("fabricloader".into(), version.to_string()); versions.insert("ornitheloader".into(), version.to_string()); }
    if let Some(java) = java { versions.insert("java".into(), java.to_string()); }
    while let Ok(Some(entry)) = entries.next_entry().await {
        if !entry.path().extension().is_some_and(|ext| ext == "jar") { continue; }
        report.checked_jars += 1;
        let name = entry.file_name().to_string_lossy().to_string();
        let manifest = polyio::read_zip_file_entries(&entry.path(), |name| name == "fabric.mod.json").await;
        let raw = match manifest {
            Ok(entries) => entries,
            Err(_) => { report.errors.push(format!("{name}: unreadable mod archive")); continue; }
        };
        let Some((_, bytes)) = raw.first() else { report.warnings.push(format!("{name}: no Fabric metadata; check the loader")); continue; };
        if bytes.len() > 1024 * 1024 { report.errors.push(format!("{name}: oversized mod descriptor")); continue; }
        let value = match parse_fabric_descriptor(bytes) { Ok(value) => value, Err(_) => { report.errors.push(format!("{name}: invalid mod descriptor")); continue; } };
        if value.get("environment").and_then(Value::as_str) == Some("server") { continue; }
        let Some(id) = value.get("id").and_then(Value::as_str) else { continue; };
        let version = value.get("version").and_then(Value::as_str).unwrap_or("unknown").to_string();
        if mods.iter().any(|m: &Mod| m.id == id) { report.errors.push(format!("Duplicate mod ID {id} in {name}")); }
        versions.insert(id.to_string(), version.clone());
        if let Some(provides) = value.get("provides").and_then(Value::as_array) {
            for alias in provides.iter().filter_map(Value::as_str) { versions.entry(alias.to_string()).or_insert(version.clone()); }
        }
        unresolved_bundled |= !scan_bundled && value.get("jars").and_then(Value::as_array).is_some_and(|jars| !jars.is_empty());
        for nested in if scan_bundled { read_jar_bundled_mod_ids(&entry.path()).await } else { Vec::new() } {
            if let Some(version) = nested.version {
                if versions.get(&nested.id).is_some_and(|previous| *previous != version) { ambiguous.insert(nested.id.clone()); }
                versions.entry(nested.id).or_insert(version);
            }
        }
        mods.push(Mod { id: id.into(), file: name, value });
    }
    for item in &mods {
        if overridden { continue; }
        if let Some(dependencies) = item.value.get("depends").and_then(Value::as_object) {
            for (id, requirement) in dependencies {
                if ambiguous.contains(id) { report.warnings.push(format!("{}: multiple bundled versions of {id}; the loader will resolve them", item.file)); continue; }
                let Some(version) = versions.get(id) else {
                    if id == "java" || id == "fabricloader" || id == "ornitheloader" { continue; }
                    let message = format!("{} requires missing mod {id}", item.file);
                    if unresolved_bundled { report.warnings.push(format!("{message}; nested libraries are checked by the loader or the full compatibility scan")); }
                    else { report.errors.push(message); }
                    continue;
                };
                match matches(version, requirement) {
                    Some(false) => { let message = format!("{} requires {id} {requirement}; found {version}", item.file); if unresolved_bundled { report.warnings.push(message); } else { report.errors.push(message); } },
                    None => report.warnings.push(format!("{}: the loader must resolve {id} {requirement}", item.file)), _ => {}
                }
            }
        }
        if let Some(breaks) = item.value.get("breaks").and_then(Value::as_object) {
            for (id, requirement) in breaks {
                if let Some(version) = versions.get(id) && !ambiguous.contains(id) && matches(version, requirement) == Some(true) {
                    let message = format!("{} conflicts with {id} {version}", item.file);
                    if unresolved_bundled { report.warnings.push(message); } else { report.errors.push(message); }
                }
            }
        }
    }
    report.errors.truncate(128); report.warnings.truncate(128); report
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fabric_descriptor_accepts_unescaped_line_breaks_inside_strings() {
        let bytes = b"{\n\"id\":\"entity_model_features\",\"description\":\"first \\\"quoted\\\" line\r\nsecond \\\\ line\nthird\",\"depends\":{\"minecraft\":\"~26.2\"}}";
        let parsed = parse_fabric_descriptor(bytes).unwrap();
        assert_eq!(parsed["id"], "entity_model_features");
        assert_eq!(parsed["description"], "first \"quoted\" line\r\nsecond \\ line\nthird");
        assert_eq!(parsed["depends"]["minecraft"], "~26.2");
    }

    #[test]
    fn fabric_descriptor_still_rejects_malformed_metadata() {
        assert!(parse_fabric_descriptor(b"{\"description\":\"two\nlines\",}").is_err());
        assert!(parse_fabric_descriptor(b"{\"description\":\"first\nsecond\\q\"}").is_err());
        assert!(parse_fabric_descriptor(b"{\"description\":\"first\\\nsecond\"}").is_err());
    }

    #[test]
    fn constraints_cover_ranges_wildcards_caret_and_alternatives() {
        assert_eq!(predicate("1.21.1", ">=1.21 <1.22"), Some(true));
        assert_eq!(predicate("26.2", "1.21.*"), Some(false));
        assert_eq!(predicate("0.2.9", "^0.2.1"), Some(true));
        assert_eq!(predicate("0.3.0", "^0.2.1"), Some(false));
        assert_eq!(predicate("1.4.0", "~1.3.2"), Some(false));
        assert_eq!(matches("26.2", &serde_json::json!(["1.21.*", ">=26.1"])), Some(true));
        assert_eq!(predicate("26.2", "*"), Some(true));
        assert_eq!(predicate("26.2", "${version}"), None);
        assert_eq!(predicate("1.21", ">=1.20.x"), None);
        assert_eq!(predicate("26.2", "example"), None);
    }

    #[tokio::test]
    #[ignore = "requires BLC_PREFLIGHT_RELEASE_DIR with the seven verified release JARs"]
    async fn verified_seven_version_release_passes_preflight() {
        let release = std::env::var_os("BLC_PREFLIGHT_RELEASE_DIR").expect("set BLC_PREFLIGHT_RELEASE_DIR");
        let inputs = std::env::var_os("BLC_PREFLIGHT_RUNTIME_INPUTS").expect("set BLC_PREFLIGHT_RUNTIME_INPUTS");
        for version in ["1.8.9", "1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3"] {
            let directory = polyio::testing::ScratchDir::new("preflight_verified_release");
            std::fs::create_dir_all(directory.path()).unwrap();
            let loader = if version == "1.8.9" { "ornithe" } else { "fabric" };
            let file = std::fs::read_dir(&release).unwrap().filter_map(Result::ok)
                .find(|entry| entry.file_name().to_string_lossy().starts_with(&format!("Badlion-Client-{version}-{loader}-")) && entry.path().extension().is_some_and(|ext| ext == "jar"))
                .unwrap_or_else(|| panic!("missing release for {version}"));
            std::fs::copy(file.path(), directory.join("badlion.jar")).unwrap();
            let dependencies = std::path::Path::new(&inputs).join(version).join("mods");
            let mut dependency_count = 0;
            for entry in std::fs::read_dir(dependencies).unwrap().filter_map(Result::ok) {
                if entry.path().extension().is_some_and(|ext| ext == "jar") && !entry.file_name().to_string_lossy().contains("unified") {
                    std::fs::hard_link(entry.path(), directory.join(entry.file_name())).unwrap(); dependency_count += 1;
                }
            }
            assert!(dependency_count > 0, "missing runtime dependencies for {version}");
            let report = inspect(directory.path(), version, if version == "1.8.9" { GameLoader::Ornithe } else { GameLoader::Fabric }, Some("0.19.5"), Some(25), None).await;
            assert_eq!(report.checked_jars, dependency_count + 1);
            assert!(report.errors.is_empty(), "{version}: {:?}", report.errors);
            std::fs::remove_dir_all(directory.path()).unwrap();
        }
    }
}
