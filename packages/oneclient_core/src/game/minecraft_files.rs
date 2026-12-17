use std::collections::BTreeMap;
use std::io::ErrorKind;
use std::path::Path;

use crate::LauncherResult;
use oneclient_common::paths;
use tokio::io::AsyncReadExt;

const SESSION: &str = ".badlion/shared-game-session.json";
const SETTINGS: &str = ".badlion/shared-game/options.json";
const SERVERS: &str = ".badlion/shared-game/servers.dat";
const VERSION: &str = ".badlion/options-version";
const FOLDERS: &[&str] = &["resourcepacks", "shaderpacks", "screenshots"];
const MAX_FILE_BYTES: u64 = 16 * 1024 * 1024;
static SHARE_LOCK: tokio::sync::Mutex<()> = tokio::sync::Mutex::const_new(());

const COMMON_OPTIONS: &[&str] = &[
    "autoJump",
    "fov",
    "guiScale",
    "invertYMouse",
    "mouseSensitivity",
    "soundCategory_master",
    "soundCategory_music",
    "soundCategory_record",
    "soundCategory_weather",
    "soundCategory_block",
    "soundCategory_hostile",
    "soundCategory_neutral",
    "soundCategory_player",
    "soundCategory_ambient",
    "soundCategory_voice",
    "lang",
    "maxFps",
    "enableVsync",
    "chatOpacity",
    "chatScale",
    "chatWidth",
    "chatHeightFocused",
    "chatHeightUnfocused",
    "chatLinks",
    "chatLinksPrompt",
    "chatColors",
    "fullscreen",
    "bobView",
    "showSubtitles",
    "attackIndicator",
    "toggleSprint",
    "toggleCrouch",
    "renderDistance",
    "simulationDistance",
    "gamma",
    "entityDistanceScaling",
];

type Options = BTreeMap<String, String>;

#[derive(serde::Serialize, serde::Deserialize)]
struct Session {
    cluster_id: i64,
    minecraft: String,
    imported: bool,
    options: Options,
    servers: Option<String>,
}

async fn read_file(path: &Path) -> LauncherResult<Option<Vec<u8>>> {
    match tokio::fs::symlink_metadata(path).await {
        Ok(meta) if meta.is_file() && meta.len() <= MAX_FILE_BYTES => {}
        Ok(_) => {
            return Err(std::io::Error::other(format!(
                "Invalid shared game file: {}",
                path.display()
            ))
            .into());
        }
        Err(error) if error.kind() == ErrorKind::NotFound => return Ok(None),
        Err(error) => return Err(error.into()),
    }
    let mut bytes = Vec::new();
    tokio::fs::File::open(path)
        .await?
        .take(MAX_FILE_BYTES + 1)
        .read_to_end(&mut bytes)
        .await?;
    if bytes.len() as u64 > MAX_FILE_BYTES {
        return Err(std::io::Error::other(format!(
            "Shared game file is too large: {}",
            path.display()
        ))
        .into());
    }
    Ok(Some(bytes))
}

async fn backup(game: &Path, name: &str, bytes: &[u8]) -> LauncherResult<()> {
    let path = game
        .join(".badlion/minecraft-backups")
        .join(format!("{name}.{}", polyio::sha1_bytes(bytes)));
    if !tokio::fs::try_exists(&path).await? {
        polyio::write_atomic(path, bytes).await?;
    }
    Ok(())
}

fn text_options(bytes: &[u8]) -> LauncherResult<&str> {
    let bytes = bytes.strip_prefix(&[0xef, 0xbb, 0xbf]).unwrap_or(bytes);
    std::str::from_utf8(bytes)
        .map_err(|error| std::io::Error::new(ErrorKind::InvalidData, error).into())
}

// Minecraft 1.8.9 writes LWJGL 2 codes. Modern versions use named GLFW inputs.
// Only convert inputs that have an equivalent in both formats.
fn named_key(code: i32) -> Option<String> {
    const ROWS: &[(i32, &str)] = &[
        (2, "1234567890"),
        (16, "qwertyuiop"),
        (30, "asdfghjkl"),
        (44, "zxcvbnm"),
    ];
    for (start, row) in ROWS {
        if let Some(index) = code
            .checked_sub(*start)
            .and_then(|index| usize::try_from(index).ok())
            && let Some(key) = row.as_bytes().get(index)
        {
            return Some(format!("key.keyboard.{}", char::from(*key)));
        }
    }
    if (-100..=-93).contains(&code) {
        let button = match code {
            -100 => "left".to_owned(),
            -99 => "right".to_owned(),
            -98 => "middle".to_owned(),
            _ => (code + 101).to_string(),
        };
        return Some(format!("key.mouse.{button}"));
    }
    if (59..=68).contains(&code) {
        return Some(format!("key.keyboard.f{}", code - 58));
    }
    let key = match code {
        0 => "unknown",
        1 => "escape",
        12 => "minus",
        13 => "equal",
        14 => "backspace",
        15 => "tab",
        26 => "left.bracket",
        27 => "right.bracket",
        28 => "enter",
        29 => "left.control",
        39 => "semicolon",
        40 => "apostrophe",
        41 => "grave.accent",
        42 => "left.shift",
        43 => "backslash",
        51 => "comma",
        52 => "period",
        53 => "slash",
        54 => "right.shift",
        56 => "left.alt",
        57 => "space",
        58 => "caps.lock",
        87 => "f11",
        88 => "f12",
        157 => "right.control",
        184 => "right.alt",
        199 => "home",
        200 => "up",
        201 => "page.up",
        203 => "left",
        205 => "right",
        207 => "end",
        208 => "down",
        209 => "page.down",
        210 => "insert",
        211 => "delete",
        _ => return None,
    };
    Some(format!("key.keyboard.{key}"))
}

fn legacy_key(value: &str) -> Option<String> {
    static CODES: std::sync::LazyLock<BTreeMap<String, String>> = std::sync::LazyLock::new(|| {
        (-100..=211)
            .filter_map(|code| Some((named_key(code)?, code.to_string())))
            .collect()
    });
    CODES.get(value).cloned()
}

fn extract_options(bytes: &[u8]) -> LauncherResult<Options> {
    let mut shared = Options::new();
    for (key, value) in text_options(bytes)?
        .lines()
        .filter_map(|line| line.split_once(':'))
    {
        let value = if COMMON_OPTIONS.contains(&key) {
            Some(value.to_owned())
        } else if key.starts_with("key_key.") {
            if value.starts_with("key.keyboard.") || value.starts_with("key.mouse.") {
                Some(value.to_owned())
            } else {
                value.parse().ok().and_then(named_key)
            }
        } else {
            None
        };
        if let Some(value) = value {
            shared.insert(key.to_owned(), value);
        }
    }
    Ok(shared)
}

fn apply_options(bytes: &[u8], shared: &Options, legacy: bool) -> LauncherResult<Vec<u8>> {
    let text = text_options(bytes)?;
    // The game's own version and mod data remain with its native options file.
    let mut pending = shared.clone();
    if legacy {
        pending.retain(|key, value| {
            if !key.starts_with("key_") {
                return true;
            }
            if let Some(converted) = legacy_key(value) {
                *value = converted;
                true
            } else {
                false
            }
        });
    }
    let mut output = String::new();
    for line in text.lines() {
        if let Some((key, _)) = line.split_once(':')
            && let Some(value) = pending.remove(key)
        {
            output.push_str(&format!("{key}:{value}\n"));
        } else {
            output.push_str(line);
            output.push('\n');
        }
    }
    for (key, value) in pending {
        output.push_str(&format!("{key}:{value}\n"));
    }
    Ok(output.into_bytes())
}

async fn seed_file(
    root: &Path,
    game: &Path,
    name: &str,
    vanilla: Option<&Path>,
) -> LauncherResult<Option<Vec<u8>>> {
    if let Some(bytes) = read_file(&root.join(name)).await? {
        return Ok(Some(bytes));
    }
    if root != game
        && let Some(bytes) = read_file(&game.join(name)).await?
    {
        return Ok(Some(bytes));
    }
    if let Some(vanilla) = vanilla {
        return read_file(&vanilla.join(name)).await;
    }
    Ok(None)
}

pub(super) async fn prepare(
    game: &Path,
    minecraft: &str,
    cluster_id: i64,
    imported: bool,
) -> LauncherResult<()> {
    let root = paths::shared_minecraft_dir()?;
    let vanilla = crate::migration::vanilla::old_root();
    prepare_in(
        &root,
        game,
        minecraft,
        cluster_id,
        imported,
        vanilla.as_deref(),
    )
    .await
}

async fn prepare_in(
    root: &Path,
    game: &Path,
    minecraft: &str,
    cluster_id: i64,
    imported: bool,
    vanilla: Option<&Path>,
) -> LauncherResult<()> {
    let _guard = SHARE_LOCK.lock().await;
    let settings = root.join(SETTINGS);
    let common = match read_file(&settings).await? {
        Some(bytes) => serde_json::from_slice(&bytes)?,
        None => {
            let bytes = if imported {
                read_file(&game.join("options.txt")).await?
            } else {
                seed_file(root, game, "options.txt", vanilla).await?
            }
            .unwrap_or_default();
            let common = extract_options(&bytes)?;
            polyio::write_json_atomic(&settings, &common).await?;
            common
        }
    };
    let options = game.join("options.txt");
    let previous = read_file(&options).await?;
    let legacy = minecraft == "1.8.9";
    let native = if imported || previous.is_none() {
        previous.clone()
    } else {
        let last = read_file(&game.join(VERSION)).await?;
        if last.as_deref() == Some(minecraft.as_bytes()) {
            previous.clone()
        } else if last.is_none()
            && let Some(previous) = &previous
            && text_options(previous)?
                .lines()
                .find_map(|line| line.strip_prefix("key_key.attack:"))
                .is_none_or(|value| value.parse::<i32>().is_ok() == legacy)
        {
            Some(previous.clone())
        } else {
            read_file(&native_options_path(game, minecraft)).await?
        }
    };
    let updated = apply_options(native.as_deref().unwrap_or_default(), &common, legacy)?;
    let server_list = root.join(SERVERS);
    let server_bytes = match read_file(&server_list).await? {
        Some(bytes) => Some(bytes),
        None => {
            let bytes = seed_file(root, game, "servers.dat", vanilla).await?;
            if let Some(bytes) = &bytes {
                polyio::write_atomic(&server_list, bytes).await?;
            }
            bytes
        }
    };
    // Persist the values actually staged for this session. A second running
    // profile only publishes settings it changed itself.
    let session = Session {
        cluster_id,
        minecraft: minecraft.to_owned(),
        imported,
        options: extract_options(&updated)?,
        servers: server_bytes.as_deref().map(polyio::sha1_bytes),
    };
    if previous.as_deref() != Some(&updated) && !updated.is_empty() {
        if let Some(bytes) = previous.as_deref() {
            backup(game, "options.txt", bytes).await?;
        }
        polyio::write_atomic(&options, updated).await?;
    } else if previous.is_some() && native.is_none() {
        // The replacement version has no native options yet. Do not feed a
        // newer options file into an older game to create its defaults.
        if let Some(bytes) = previous.as_deref() {
            backup(game, "options.txt", bytes).await?;
        }
        tokio::fs::remove_file(&options).await?;
    }
    if !imported {
        polyio::write_atomic(game.join(VERSION), minecraft).await?;
    }
    if let Some(bytes) = server_bytes {
        let local = game.join("servers.dat");
        let previous = read_file(&local).await?;
        if previous.as_deref() != Some(&bytes) {
            if let Some(previous) = previous {
                backup(game, "servers.dat", &previous).await?;
            }
            polyio::write_atomic(&local, bytes).await?;
        }
    }
    polyio::write_json_atomic(game.join(SESSION), &session).await?;
    Ok(())
}

fn native_options_path(game: &Path, minecraft: &str) -> std::path::PathBuf {
    game.join(".badlion/version-options")
        .join(format!("{minecraft}.txt"))
}

pub(super) async fn update_from_import(bytes: &[u8]) -> LauncherResult<()> {
    let _guard = SHARE_LOCK.lock().await;
    let settings = paths::shared_minecraft_dir()?.join(SETTINGS);
    let mut common: Options = match read_file(&settings).await? {
        Some(bytes) => serde_json::from_slice(&bytes)?,
        None => Options::new(),
    };
    common.extend(extract_options(bytes)?);
    polyio::write_json_atomic(settings, &common).await?;
    Ok(())
}

pub(super) async fn finish(game: &Path, cluster_id: Option<i64>) -> LauncherResult<()> {
    finish_in(&paths::shared_minecraft_dir()?, game, cluster_id).await
}

async fn finish_in(root: &Path, game: &Path, cluster_id: Option<i64>) -> LauncherResult<()> {
    let _guard = SHARE_LOCK.lock().await;
    let marker = game.join(SESSION);
    let Some(bytes) = read_file(&marker).await? else {
        return Ok(());
    };
    let session: Session = serde_json::from_slice(&bytes)?;
    if cluster_id.is_some_and(|id| session.cluster_id != id) {
        return Ok(());
    }
    let settings = root.join(SETTINGS);
    if let Some(local) = read_file(&game.join("options.txt")).await? {
        if !session.imported
            && crate::managed_client::supported(
                &session.minecraft,
                oneclient_common::domain::GameLoader::Fabric,
            )
        {
            polyio::write_atomic(native_options_path(game, &session.minecraft), &local).await?;
        }
        let changed = extract_options(&local)?
            .into_iter()
            .filter(|(key, value)| session.options.get(key) != Some(value));
        let mut common: Options = match read_file(&settings).await? {
            Some(bytes) => serde_json::from_slice(&bytes)?,
            None => Options::new(),
        };
        let mut modified = false;
        for (key, value) in changed {
            // A legacy client can report controls with no modern equivalent.
            if session.minecraft == "1.8.9"
                && key.starts_with("key_")
                && let Some(current) = common.get(&key)
                && legacy_key(current).is_none()
                && value == "key.keyboard.unknown"
            {
                continue;
            }
            if common.get(&key) != Some(&value) {
                common.insert(key, value);
                modified = true;
            }
        }
        if modified {
            polyio::write_json_atomic(&settings, &common).await?;
        }
    }
    let server_list = root.join(SERVERS);
    if let Some(local) = read_file(&game.join("servers.dat")).await? {
        let hash = polyio::sha1_bytes(&local);
        if session.servers.as_deref() != Some(&hash) {
            let latest = read_file(&server_list).await?;
            if let Some(latest) = latest.as_deref().filter(|latest| *latest != local) {
                backup(root, "servers.dat", latest).await?;
            }
            if latest.as_deref() != Some(&local) {
                polyio::write_atomic(server_list, local).await?;
            }
        }
    }
    tokio::fs::remove_file(marker).await?;
    Ok(())
}

pub(super) fn is_shared_folder(path: &Path, name: &str) -> bool {
    let Ok(root) = paths::shared_minecraft_dir() else {
        return false;
    };
    match (
        polyio::canonicalize(path),
        polyio::canonicalize(root.join(name)),
    ) {
        (Ok(current), Ok(shared)) => current == shared,
        _ => false,
    }
}

pub(super) async fn share_folders(game: &Path) -> LauncherResult<()> {
    let _guard = SHARE_LOCK.lock().await;
    let root = paths::shared_minecraft_dir()?;
    if let Some(vanilla) = crate::migration::vanilla::old_root() {
        import_vanilla_resource_packs(&vanilla.join("resourcepacks"), &root.join("resourcepacks"))
            .await?;
    }
    for name in FOLDERS {
        share_folder(&root, game, name).await?;
    }
    Ok(())
}

async fn share_folder(root: &Path, game: &Path, name: &str) -> LauncherResult<()> {
    let source = game.join(name);
    let target = root.join(name);
    tokio::fs::create_dir_all(&target).await?;
    if polyio::canonicalize(&source)
        .ok()
        .zip(polyio::canonicalize(&target).ok())
        .is_some_and(|(source, target)| source == target)
    {
        return Ok(());
    }
    let backup = match tokio::fs::symlink_metadata(&source).await {
        Ok(meta) if meta.is_dir() || meta.file_type().is_symlink() => {
            let backup = game
                .join(".badlion/shared-folder-backups")
                .join(uuid::Uuid::new_v4().to_string())
                .join(name);
            tokio::fs::create_dir_all(backup.parent().expect("backup has a parent")).await?;
            tokio::fs::rename(&source, &backup).await?;
            Some((backup, meta.is_dir() && !meta.file_type().is_symlink()))
        }
        Ok(_) => {
            return Err(std::io::Error::other(format!(
                "Expected a directory at {}",
                source.display()
            ))
            .into());
        }
        Err(error) if error.kind() == ErrorKind::NotFound => None,
        Err(error) => return Err(error.into()),
    };
    if let Err(error) = polyio::symlink_dir(&target, &source).await {
        if let Some((backup, _)) = &backup {
            tokio::fs::rename(backup, &source).await?;
        }
        return Err(error.into());
    }
    if let Some((backup, true)) = backup {
        let mut entries = tokio::fs::read_dir(&backup).await?;
        while let Some(entry) = entries.next_entry().await? {
            let dest = target.join(entry.file_name());
            let original = entry.path();
            match tokio::fs::symlink_metadata(&dest).await {
                Err(error) if error.kind() == ErrorKind::NotFound => {
                    if let Err(error) = tokio::fs::rename(&original, &dest).await {
                        tracing::warn!(file = %original.display(), %error, "could not move file to shared folder; keeping original");
                    }
                }
                Ok(meta)
                    if meta.is_file()
                        && entry.file_type().await?.is_file()
                        && meta.len() == entry.metadata().await?.len()
                        && let (Ok(original_hash), Ok(shared_hash)) = (
                            polyio::sha256_file(&original).await,
                            polyio::sha256_file(&dest).await,
                        )
                        && original_hash == shared_hash =>
                {
                    // This is a materialized copy of the exact same pack.
                    let _ = tokio::fs::remove_file(&original).await;
                }
                _ => {}
            }
        }
        // Only removes a now-empty folder. Conflicting entries remain backed up.
        let _ = tokio::fs::remove_dir(&backup).await;
        if let Some(parent) = backup.parent() {
            let _ = tokio::fs::remove_dir(parent).await;
        }
    }
    Ok(())
}

async fn import_vanilla_resource_packs(source: &Path, destination: &Path) -> LauncherResult<()> {
    let Ok(mut entries) = tokio::fs::read_dir(source).await else {
        return Ok(());
    };
    tokio::fs::create_dir_all(destination).await?;
    if polyio::canonicalize(source)? == polyio::canonicalize(destination)? {
        return Ok(());
    }
    while let Some(entry) = entries.next_entry().await? {
        let target = destination.join(entry.file_name());
        if !matches!(tokio::fs::symlink_metadata(&target).await, Err(e) if e.kind() == ErrorKind::NotFound)
        {
            continue;
        }
        let kind = entry.file_type().await?;
        if kind.is_file() {
            if polyio::symlink_file(entry.path(), &target).await.is_err() {
                polyio::copy(entry.path(), target).await?;
            }
        } else if kind.is_dir() {
            polyio::symlink_dir(entry.path(), target).await?;
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use polyio::testing::ScratchDir;

    #[tokio::test]
    async fn all_versions_and_bac_share_settings_servers_and_folders() {
        let scratch = ScratchDir::new("badlion-shared-files");
        let shared = scratch.join("shared");
        polyio::write_atomic(
            shared.join("options.txt"),
            b"fov:0.25\nkey_key.jump:key.keyboard.space\n",
        )
        .await
        .unwrap();
        polyio::write_atomic(shared.join("servers.dat"), b"servers")
            .await
            .unwrap();
        let versions = [
            "1.8.9", "1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3",
        ];
        for (index, version) in versions.into_iter().enumerate() {
            for mode in ["regular", "bac"] {
                let game = scratch.join(mode).join(version);
                tokio::fs::create_dir_all(&game).await.unwrap();
                for name in FOLDERS {
                    share_folder(&shared, &game, name).await.unwrap();
                    assert_eq!(
                        polyio::canonicalize(game.join(name)).unwrap(),
                        polyio::canonicalize(shared.join(name)).unwrap()
                    );
                }
                let id = index as i64;
                prepare_in(&shared, &game, version, id, false, None)
                    .await
                    .unwrap();
                let options = tokio::fs::read_to_string(game.join("options.txt"))
                    .await
                    .unwrap();
                assert!(options.contains("fov:0.25\n"));
                let jump = if version == "1.8.9" {
                    "57"
                } else {
                    "key.keyboard.space"
                };
                assert!(options.contains(&format!("key_key.jump:{jump}\n")));
                assert_eq!(
                    tokio::fs::read(game.join("servers.dat")).await.unwrap(),
                    b"servers"
                );
                finish_in(&shared, &game, Some(id)).await.unwrap();
            }
        }
    }

    #[tokio::test]
    async fn switching_versions_keeps_native_options_and_merges_changes_only() {
        let scratch = ScratchDir::new("badlion-shared-options");
        let modern_game = scratch.join("shared");
        let legacy_game = scratch.join("bac-legacy");
        polyio::write_atomic(
            modern_game.join("options.txt"),
            b"version:4903\nfov:0.25\nkey_key.jump:key.keyboard.space\nrenderClouds:\"fast\"\n",
        )
        .await
        .unwrap();
        polyio::write_atomic(
            legacy_game.join("options.txt"),
            b"fov:0.3\nkey_key.jump:57\nuseVbo:true\n",
        )
        .await
        .unwrap();
        prepare_in(&modern_game, &modern_game, "26.2", 1, false, None)
            .await
            .unwrap();
        prepare_in(&modern_game, &legacy_game, "1.8.9", 2, false, None)
            .await
            .unwrap();
        let legacy = tokio::fs::read_to_string(legacy_game.join("options.txt"))
            .await
            .unwrap();
        assert!(legacy.contains("useVbo:true\n"));
        polyio::write_atomic(
            legacy_game.join("options.txt"),
            legacy.replace("jump:57", "jump:42"),
        )
        .await
        .unwrap();
        polyio::write_atomic(legacy_game.join("servers.dat"), b"new server list")
            .await
            .unwrap();
        finish_in(&modern_game, &legacy_game, Some(2))
            .await
            .unwrap();
        let modern = tokio::fs::read_to_string(modern_game.join("options.txt"))
            .await
            .unwrap();
        polyio::write_atomic(
            modern_game.join("options.txt"),
            modern.replace("fov:0.25", "fov:0.8"),
        )
        .await
        .unwrap();
        finish_in(&modern_game, &modern_game, Some(1))
            .await
            .unwrap();
        prepare_in(&modern_game, &modern_game, "1.8.9", 3, false, None)
            .await
            .unwrap();
        let options = tokio::fs::read_to_string(modern_game.join("options.txt"))
            .await
            .unwrap();
        assert!(options.contains("key_key.jump:42\n"));
        assert!(!options.contains("version:4903"));
        finish_in(&modern_game, &modern_game, Some(3))
            .await
            .unwrap();
        prepare_in(&modern_game, &modern_game, "26.2", 1, false, None)
            .await
            .unwrap();
        let options = tokio::fs::read_to_string(modern_game.join("options.txt"))
            .await
            .unwrap();
        assert!(options.contains("version:4903\n"));
        assert!(options.contains("renderClouds:\"fast\"\n"));
        assert!(options.contains("fov:0.8\n"));
        assert!(options.contains("key_key.jump:key.keyboard.left.shift\n"));
        assert_eq!(
            tokio::fs::read(modern_game.join("servers.dat"))
                .await
                .unwrap(),
            b"new server list"
        );
        assert_eq!(named_key(i32::MIN), None);
    }

    #[tokio::test]
    async fn sharing_a_folder_keeps_existing_content_on_name_collision() {
        let scratch = ScratchDir::new("badlion-share-packs");
        let shared = scratch.join("shared");
        let game = scratch.join("game");
        polyio::write_atomic(shared.join("resourcepacks/same.zip"), b"shared")
            .await
            .unwrap();
        polyio::write_atomic(game.join("resourcepacks/same.zip"), b"local")
            .await
            .unwrap();
        polyio::write_atomic(game.join("resourcepacks/only-local.zip"), b"unique")
            .await
            .unwrap();
        polyio::write_atomic(game.join("saves/world/level.dat"), b"world")
            .await
            .unwrap();
        share_folder(&shared, &game, "resourcepacks").await.unwrap();
        share_folder(&shared, &game, "resourcepacks").await.unwrap();
        assert_eq!(
            tokio::fs::read(game.join("resourcepacks/same.zip"))
                .await
                .unwrap(),
            b"shared"
        );
        assert_eq!(
            tokio::fs::read(shared.join("resourcepacks/only-local.zip"))
                .await
                .unwrap(),
            b"unique"
        );
        let mut backups = tokio::fs::read_dir(game.join(".badlion/shared-folder-backups"))
            .await
            .unwrap();
        let backup = backups.next_entry().await.unwrap().unwrap();
        assert_eq!(
            tokio::fs::read(backup.path().join("resourcepacks/same.zip"))
                .await
                .unwrap(),
            b"local"
        );
        assert!(backups.next_entry().await.unwrap().is_none());
        assert_eq!(
            tokio::fs::read(game.join("saves/world/level.dat"))
                .await
                .unwrap(),
            b"world"
        );
    }
}
