use std::path::Path;

use crate::{LauncherResult, sharing::SharingError};

/// Module profiles require explicit opt-in on each computer. Only supported bundled JSON configs qualify.
pub(super) fn cloud_setting(path: &str, include_profiles: bool) -> bool {
    if matches!(
        path.to_ascii_lowercase().as_str(),
        "options.txt" | "optionsof.txt" | "optionsshaders.txt"
    ) { return true; }
    if !include_profiles || path.contains('\\') || !oneclient_content::modpacks::is_setting_path(path) { return false; }
    let parts: Vec<_> = path.split('/').collect();
    let file = match parts.as_slice() {
        ["config", file] => *file,
        ["profiles", name, file] if !name.is_empty() && name.len() <= 128 => *file,
        ["config", "huds", file] => return file.ends_with(".json"),
        ["profiles", name, "huds", file] if !name.is_empty() && name.len() <= 128 => return file.ends_with(".json"),
        _ => return false,
    };
    matches!(file, "behindyouv3.json" | "chatting.json" | "chattweaks.json" | "colorsaturation.json" | "damagetint.json"
        | "evergreenhud.json" | "fullbright.json" | "hud-registry.json" | "minecraft-keybinds.json" | "nametag.json"
        | "overflowanimations.json" | "overflowparticles.json" | "polyblur.json" | "polycrosshair.json" | "polyhitbox.json"
        | "polysprint.json" | "polytime.json" | "polyweather.json" | "redaction.json" | "smartsearch.json" | "soundtweaks.json" | "vanillahud.json")
}

fn safe_json(bytes: &[u8]) -> bool {
    fn clean(value: &serde_json::Value, depth: usize) -> bool {
        if depth > 64 { return false; }
        match value {
            serde_json::Value::Object(values) => values.iter().all(|(key, value)| {
                let key = key.to_ascii_lowercase().replace(['_', '-'], "");
                !["password", "passwd", "token", "secret", "credential", "apikey", "sessionid", "cookie", "account"].iter().any(|marker| key.contains(marker)) && clean(value, depth + 1)
            }),
            serde_json::Value::Array(values) => values.iter().all(|value| clean(value, depth + 1)),
            _ => true,
        }
    }
    serde_json::from_slice::<serde_json::Value>(bytes).is_ok_and(|value| clean(&value, 0))
}

pub(super) async fn collect(
    game_dir: &Path,
    include_profiles: bool,
) -> LauncherResult<oneclient_content::modpacks::SettingsScan> {
    use oneclient_content::modpacks::{MAX_SETTING_FILE_BYTES, SettingFile, SettingsScan};
    let mut scan = SettingsScan::default();
    if include_profiles {
        let candidates = oneclient_content::modpacks::collect_settings(game_dir).await?;
        for file in candidates.files {
            if !cloud_setting(&file.path, true) || !file.path.ends_with(".json") { continue; }
            if safe_json(&tokio::fs::read(&file.source).await?) { scan.bytes += file.size; scan.files.push(file); }
            else { scan.skipped.push(file.path); }
        }
    }
    for name in ["options.txt", "optionsof.txt", "optionsshaders.txt"] {
        let source = game_dir.join(name);
        let Ok(meta) = tokio::fs::symlink_metadata(&source).await else {
            continue;
        };
        if !meta.is_file() {
            continue;
        }
        if meta.len() > MAX_SETTING_FILE_BYTES {
            scan.skipped.push(name.to_string());
            continue;
        }
        scan.bytes += meta.len();
        scan.files.push(SettingFile {
            path: name.to_string(),
            source,
            size: meta.len(),
        });
    }
    Ok(scan)
}

fn cloud_file(path: &str, include_profiles: bool) -> bool {
    cloud_setting(path, include_profiles)
        || !path.contains('\\')
            && path.split_once('/').is_some_and(|(dir, file)| {
                matches!(dir, "mods" | "resourcepacks" | "shaderpacks")
                    && !file.is_empty()
                    && !file.contains('/')
                    && !file.contains(':')
                    && !file.contains('\0')
                    && !matches!(file, "." | "..")
            })
}

fn local_entry(name: &str, include_profiles: bool) -> bool {
    let name = name.replace('\\', "/").to_ascii_lowercase();
    for prefix in ["overrides/", "client-overrides/", "server-overrides/"] {
        if let Some(path) = name.strip_prefix(prefix) {
            return !cloud_file(path, include_profiles);
        }
    }
    !matches!(
        name.as_str(),
        "oneclient.cluster.json"
            | "modrinth.index.json"
            | "icon.png"
            | "icon.jpg"
            | "icon.jpeg"
            | "icon.webp"
            | "icon.gif"
    )
}

/// Filters unsupported files before any settings are installed. The receiving
/// computer's opt-in is also enforced at the actual managed-settings write.
pub(super) async fn sanitize(path: &Path, include_profiles: bool) -> LauncherResult<bool> {
    let mut cursor = polyio::ZipEntryCursor::open(path, |_| true).await?;
    let mut names: Vec<_> = cursor.names().cloned().collect();
    names.sort();
    let mut changed = false;
    let mut retained = Vec::new();
    let mut remaining = 64 * 1024 * 1024u64;
    for name in names {
        if local_entry(&name, include_profiles) {
            changed = true;
            continue;
        }
        let mut bytes = cursor.read_bounded(&name, remaining).await?;
        remaining = remaining.saturating_sub(bytes.len() as u64);
        let normalized_name = name.replace('\\', "/").to_ascii_lowercase();
        if ["overrides/", "client-overrides/", "server-overrides/"].iter().any(|prefix| normalized_name.strip_prefix(prefix).is_some_and(|path| cloud_setting(path, true) && path.ends_with(".json"))) && !safe_json(&bytes) {
            changed = true; continue;
        }
        if name == oneclient_content::modpacks::SHARE_ENTRY || name == "modrinth.index.json" {
            let mut value: serde_json::Value = serde_json::from_slice(&bytes)?;
            let mut edited = false;
            for field in ["settings", "left_out_settings"] {
                if let Some(items) = value.get_mut(field).and_then(|v| v.as_array_mut()) {
                    let before = items.len();
                    items.retain(|item| item.as_str().is_some_and(|path| cloud_setting(path, include_profiles)));
                    edited |= before != items.len();
                }
            }
            for field in ["downloads", "files"] {
                if let Some(items) = value.get_mut(field).and_then(|v| v.as_array_mut()) {
                    let before = items.len();
                    items.retain(|item| {
                        item.get("path")
                            .and_then(|v| v.as_str())
                            .is_some_and(|path| cloud_file(path, include_profiles))
                    });
                    edited |= before != items.len();
                }
            }
            if edited {
                bytes = serde_json::to_vec(&value)?;
                changed = true;
            }
        }
        retained.push((name, bytes));
    }
    drop(cursor);
    // A permitted filename can still have been dropped for invalid/sensitive
    // JSON. Do not retain metadata claiming that the discarded setting exists.
    let present: std::collections::HashSet<String> = retained.iter().filter_map(|(name,_)|
        ["overrides/", "client-overrides/", "server-overrides/"].iter().find_map(|prefix|name.strip_prefix(prefix).map(str::to_string))).collect();
    for (name,bytes) in &mut retained {
        if name != oneclient_content::modpacks::SHARE_ENTRY && name != "modrinth.index.json" { continue; }
        let mut metadata: serde_json::Value = serde_json::from_slice(bytes)?;
        if let Some(settings) = metadata.get_mut("settings").and_then(|value|value.as_array_mut()) {
            let before=settings.len();settings.retain(|value|value.as_str().is_some_and(|path|present.contains(path)));
            if settings.len()!=before { *bytes=serde_json::to_vec(&metadata)?;changed=true; }
        }
    }
    if !changed {
        return Ok(false);
    }
    let staging = polyio::temp_sibling(path);
    let result: LauncherResult<()> = async {
        let file = tokio::fs::File::create(&staging).await?;
        let mut zip = async_zip::tokio::write::ZipFileWriter::with_tokio(file);
        for (name, bytes) in retained {
            let entry =
                async_zip::ZipEntryBuilder::new(name.into(), async_zip::Compression::Deflate);
            zip.write_entry_whole(entry, &bytes)
                .await
                .map_err(|e| SharingError::Corrupt(e.to_string()))?;
        }
        zip.close()
            .await
            .map_err(|e| SharingError::Corrupt(e.to_string()))?;
        polyio::rename(&staging, path).await?;
        Ok(())
    }
    .await;
    if result.is_err() {
        let _ = polyio::remove_file(&staging).await;
    }
    result?;
    Ok(true)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn module_settings_require_opt_in_and_cannot_include_identity_files_or_escape_paths() {
        for path in ["config/evergreenhud.json", "config/huds/fps.json", "profiles/PvP/polysprint.json", "profiles/PvP/huds/ping.json"] {
            assert!(!cloud_setting(path, false), "{path}");
            assert!(cloud_setting(path, true), "{path}");
        }
        for path in ["profiles/../polysprint.json", "profiles/PvP/../../accounts.json", "config/polyplus.json", "config/polyplus-cosmetics.json", "config/accounts.json", "config/autotext.json", "config/unknown-mod.json", "saves/world/level.dat", "profiles/PvP/executable.jar", "config\\polysprint.json"] {
            assert!(!cloud_setting(path, true), "{path}");
        }
        assert!(cloud_setting("options.txt", false));
        assert!(!safe_json(br#"{"hud":{"access_token":"private"}}"#));
        assert!(!safe_json(br#"{"settings":[{"api-key":"private"}]}"#));
        assert!(safe_json(br#"{"hud":{"x":12,"enabled":true,"keybind":"C"}}"#));
    }

    #[tokio::test]
    async fn collect_keeps_named_huds_only_when_enabled_and_skips_sensitive_json() {
        let directory = polyio::testing::ScratchDir::new("opt_in_profiles");
        for folder in ["config", "profiles/PvP/huds"] { tokio::fs::create_dir_all(directory.join(folder)).await.unwrap(); }
        tokio::fs::write(directory.join("options.txt"), b"fov:0.0").await.unwrap();
        tokio::fs::write(directory.join("config/polysprint.json"), br#"{"enabled":true}"#).await.unwrap();
        tokio::fs::write(directory.join("profiles/PvP/huds/fps.json"), br#"{"x":12,"y":24}"#).await.unwrap();
        tokio::fs::write(directory.join("config/evergreenhud.json"), br#"{"password":"do-not-upload"}"#).await.unwrap();
        tokio::fs::write(directory.join("config/polyplus.json"), br#"{"acceptedLegalTerms":true}"#).await.unwrap();
        let default = collect(directory.path(), false).await.unwrap();
        assert_eq!(default.files.iter().map(|file| file.path.as_str()).collect::<Vec<_>>(), vec!["options.txt"]);
        let enabled = collect(directory.path(), true).await.unwrap();
        let paths: std::collections::BTreeSet<_> = enabled.files.iter().map(|file| file.path.as_str()).collect();
        assert_eq!(paths, ["options.txt", "config/polysprint.json", "profiles/PvP/huds/fps.json"].into_iter().collect());
        assert!(enabled.skipped.contains(&"config/evergreenhud.json".to_string()));
    }

    #[tokio::test]
    async fn archive_case_differences_cannot_bypass_sensitive_field_filtering() {
        let directory=polyio::testing::ScratchDir::new("mixed_case_profile_archive");tokio::fs::create_dir_all(directory.path()).await.unwrap();
        let path=directory.join("profile.mrpack");let file=tokio::fs::File::create(&path).await.unwrap();
        let mut zip=async_zip::tokio::write::ZipFileWriter::with_tokio(file);
        for (name,bytes) in [("overrides/Config/EvergreenHUD.json",br#"{"access_token":"must-stay-local"}"#.as_slice()),("overrides/config/polysprint.json",br#"{"enabled":true}"#.as_slice())] {
            zip.write_entry_whole(async_zip::ZipEntryBuilder::new(name.into(),async_zip::Compression::Deflate),bytes).await.unwrap();
        }
        zip.close().await.unwrap();
        assert!(sanitize(&path,true).await.unwrap());
        let names=polyio::zip_entry_names(path).await.unwrap();
        assert_eq!(names,vec!["overrides/config/polysprint.json"]);
    }
}
