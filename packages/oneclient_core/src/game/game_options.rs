//! The game's own `options.txt` is the source of truth for the settings the
//! launcher exposes, so the game's crash fallback can still rewrite them

use std::io::ErrorKind;
use std::path::{Path, PathBuf};

use oneclient_cluster::{Cluster, ClusterError};
use oneclient_common::domain::GraphicsBackend;
use oneclient_content::modpacks::MAX_SETTING_FILE_BYTES;
use serde::{Deserialize, Serialize};
use tokio::io::AsyncReadExt;

use crate::game::GameError;
use crate::{LauncherResult, LauncherState};

const OPTIONS_NAME: &str = "options.txt";
const GRAPHICS_BACKEND_KEY: &str = "preferredGraphicsBackend:";
const IMPORT: &str = ".badlion/options-import/options.txt";
const SESSION: &str = ".badlion/options-session.json";
const SESSION_LIMIT: u64 = MAX_SETTING_FILE_BYTES * 4 + 1024;

#[derive(Deserialize, Serialize)]
struct OptionsSession {
    cluster_id: i64,
    previous: Option<Vec<u8>>,
    applied: bool,
}

async fn read_bounded(path: &Path, limit: u64) -> LauncherResult<Option<Vec<u8>>> {
    let metadata = match tokio::fs::symlink_metadata(path).await {
        Ok(metadata) => metadata,
        Err(error) if error.kind() == ErrorKind::NotFound => return Ok(None),
        Err(error) => return Err(error.into()),
    };
    if !metadata.is_file() || metadata.len() > limit {
        return Err(GameError::InvalidOptionsFile.into());
    }
    let mut bytes = Vec::new();
    tokio::fs::File::open(path)
        .await?
        .take(limit + 1)
        .read_to_end(&mut bytes)
        .await?;
    if bytes.len() as u64 > limit {
        return Err(GameError::InvalidOptionsFile.into());
    }
    Ok(Some(bytes))
}

fn validate_options(bytes: &[u8]) -> LauncherResult<&[u8]> {
    let bytes = bytes.strip_prefix(&[0xef, 0xbb, 0xbf]).unwrap_or(bytes);
    let text = std::str::from_utf8(bytes).map_err(|_| GameError::InvalidOptionsFile)?;
    let mut settings = 0;
    for line in text.lines().filter(|line| !line.trim().is_empty()) {
        let Some((key, value)) = line.split_once(':') else {
            return Err(GameError::InvalidOptionsFile.into());
        };
        if key.trim().is_empty()
            || key.chars().any(char::is_control)
            || value.chars().any(|c| c.is_control() && c != '\t')
        {
            return Err(GameError::InvalidOptionsFile.into());
        }
        settings += 1;
    }
    if settings == 0 {
        return Err(GameError::InvalidOptionsFile.into());
    }
    Ok(bytes)
}

/// Import authorization is checked at the write boundary as well as in the launcher UI.
pub async fn import_options(
    state: &LauncherState,
    cluster_id: i64,
    source: &Path,
) -> LauncherResult<()> {
    crate::managed_client::require_admin(state).await?;
    let cluster = state.clusters.get(cluster_id).await?;
    crate::managed_client::require_managed(&cluster)?;
    let cluster_dir = cluster.dir()?;
    let game_dir = cluster.game_dir()?;
    let _sync = state
        .games
        .begin_sync(cluster_id, &cluster_dir, &game_dir)
        .map_err(|_| GameError::OptionsBusy)?;
    let _mods = super::lock_mods_sync(cluster_id).await;
    if crate::clusters::is_resetting(cluster_id) || cluster.stage.is_busy() {
        return Err(GameError::OptionsBusy.into());
    }
    let bytes = read_bounded(source, MAX_SETTING_FILE_BYTES)
        .await?
        .ok_or(GameError::InvalidOptionsFile)?;
    let bytes = validate_options(&bytes)?;
    crate::managed_client::require_admin(state).await?;
    restore_import(state, &game_dir, None).await?;
    install_options(&cluster_dir, &game_dir, bytes).await?;
    super::minecraft_files::update_from_import(bytes).await
}

async fn install_options(cluster_dir: &Path, game_dir: &Path, bytes: &[u8]) -> LauncherResult<()> {
    let destination = cluster_dir.join(IMPORT);
    let old = match read_bounded(&destination, MAX_SETTING_FILE_BYTES).await? {
        Some(old) => Some(old),
        None => read_bounded(&game_dir.join(OPTIONS_NAME), MAX_SETTING_FILE_BYTES).await?,
    };
    if let Some(old) = old.filter(|old| old != bytes) {
        let backup =
            destination.with_file_name(format!("options.txt.{}.bak", polyio::sha1_bytes(&old)));
        polyio::write_atomic(backup, &old).await?;
    }
    polyio::write_atomic(destination, bytes).await?;
    Ok(())
}

pub(super) async fn imported_options(cluster: &Cluster) -> LauncherResult<Option<Vec<u8>>> {
    read_bounded(&cluster.dir()?.join(IMPORT), MAX_SETTING_FILE_BYTES).await
}

async fn save_session(game_dir: &Path, session: &OptionsSession) -> LauncherResult<()> {
    polyio::write_atomic(game_dir.join(SESSION), serde_json::to_vec(session)?).await?;
    Ok(())
}

/// A shared game directory is claimed for the entire session. Save its previous options
/// before installing the profile's file so a cut-off launch can be recovered.
pub(super) async fn stage_import(
    game_dir: &Path,
    cluster_id: i64,
    options: &[u8],
) -> LauncherResult<()> {
    let path = game_dir.join(OPTIONS_NAME);
    let previous = read_bounded(&path, MAX_SETTING_FILE_BYTES).await?;
    let mut session = OptionsSession {
        cluster_id,
        previous,
        applied: false,
    };
    save_session(game_dir, &session).await?;
    polyio::write_atomic(&path, options).await?;
    session.applied = true;
    save_session(game_dir, &session).await
}

pub(crate) async fn restore_import(
    state: &LauncherState,
    game_dir: &Path,
    expected_cluster: Option<i64>,
) -> LauncherResult<()> {
    let Some(bytes) = read_bounded(&game_dir.join(SESSION), SESSION_LIMIT).await? else {
        return Ok(());
    };
    let session: OptionsSession = serde_json::from_slice(&bytes)?;
    if expected_cluster.is_some_and(|id| id != session.cluster_id) {
        return Ok(());
    }
    let profile = if session.applied {
        match state.clusters.get(session.cluster_id).await {
            Ok(cluster) => Some(cluster.dir()?.join(IMPORT)),
            Err(ClusterError::NotFound(_)) => None,
            Err(error) => return Err(error.into()),
        }
    } else {
        None
    };
    restore_session(game_dir, session, profile.as_deref()).await
}

async fn restore_session(
    game_dir: &Path,
    mut session: OptionsSession,
    profile: Option<&Path>,
) -> LauncherResult<()> {
    let path = game_dir.join(OPTIONS_NAME);
    if session.applied
        && let Some(profile) = profile
        && read_bounded(profile, MAX_SETTING_FILE_BYTES)
            .await?
            .is_some()
        && let Some(current) = read_bounded(&path, MAX_SETTING_FILE_BYTES).await?
        && let Ok(current) = validate_options(&current)
    {
        polyio::write_atomic(profile, current).await?;
    }
    // Once the profile is saved, a retry must only restore the previous shared file.
    if session.applied {
        session.applied = false;
        save_session(game_dir, &session).await?;
    }
    if let Some(previous) = session.previous {
        polyio::write_atomic(&path, previous).await?;
    } else {
        match tokio::fs::remove_file(&path).await {
            Ok(()) => {}
            Err(error) if error.kind() == ErrorKind::NotFound => {}
            Err(error) => return Err(error.into()),
        }
    }
    tokio::fs::remove_file(game_dir.join(SESSION)).await?;
    Ok(())
}

async fn effective_path(cluster: &Cluster) -> LauncherResult<PathBuf> {
    let imported = cluster.dir()?.join(IMPORT);
    match tokio::fs::symlink_metadata(&imported).await {
        Ok(metadata) if metadata.is_file() => Ok(imported),
        Ok(_) => Err(GameError::InvalidOptionsFile.into()),
        Err(error) if error.kind() == ErrorKind::NotFound => {
            Ok(cluster.game_dir()?.join(OPTIONS_NAME))
        }
        Err(error) => Err(error.into()),
    }
}

/// `None` until a game that has the option saves the file
pub async fn read_graphics_backend(cluster: &Cluster) -> Option<GraphicsBackend> {
    let options = polyio::read_to_string(effective_path(cluster).await.ok()?)
        .await
        .ok()?;
    serde_json::from_str(find_graphics_backend(&options)?).ok()
}

/// Only replaces a line the game wrote itself, the game resets the option
/// in any file it has not upgraded yet
pub async fn write_graphics_backend(
    state: &LauncherState,
    cluster_id: i64,
    backend: GraphicsBackend,
) -> LauncherResult<()> {
    let cluster = state.clusters.get(cluster_id).await?;
    let game_dir = cluster.game_dir()?;
    let _sync = state
        .games
        .begin_sync(cluster_id, &cluster.dir()?, &game_dir)
        .map_err(|_| GameError::OptionsBusy)?;
    restore_import(state, &game_dir, None).await?;
    let path = effective_path(&cluster).await?;
    let options = polyio::read_to_string(&path).await.unwrap_or_default();
    let Some(current) = find_graphics_backend(&options) else {
        return Err(GameError::OptionsOutdated.into());
    };

    let updated = options.replacen(
        &format!("{GRAPHICS_BACKEND_KEY}{current}"),
        &format!("{GRAPHICS_BACKEND_KEY}{}", serde_json::to_string(&backend)?),
        1,
    );
    polyio::write_atomic(&path, updated).await?;
    Ok(())
}

fn find_graphics_backend(options: &str) -> Option<&str> {
    options
        .lines()
        .find_map(|line| line.strip_prefix(GRAPHICS_BACKEND_KEY))
}

#[cfg(test)]
mod tests {
    use super::*;
    use polyio::testing::ScratchDir;

    #[test]
    fn accepts_legacy_and_modern_options_without_changing_values() {
        let legacy =
            b"mouseSensitivity:0.45\r\nkey_key.attack:-100\r\nkey_Open Mod Configuration:54\r\nlastServer:example.test:25565\r\n";
        let modern = b"version:4440\nresourcePacks:[\"vanilla\",\"file/example.zip\"]\nkey_key.jump:key.keyboard.space\n";
        assert_eq!(validate_options(legacy).unwrap(), legacy);
        assert_eq!(validate_options(modern).unwrap(), modern);
        let with_bom = [b"\xef\xbb\xbf".as_slice(), legacy].concat();
        assert_eq!(validate_options(&with_bom).unwrap(), legacy);
        for invalid in [
            b"".as_slice(),
            b"unrelated text",
            b"guiScale:\0",
            b"fov:\xff",
        ] {
            assert!(validate_options(invalid).is_err());
        }
    }

    #[tokio::test]
    async fn imports_stay_with_their_version_after_a_shared_game_session() {
        let root = ScratchDir::new("options-import");
        let game = root.join("shared");
        let legacy = root.join("1.8.9");
        let modern = root.join("26.3");
        let shared = b"fov:0.1\n";
        let old_file = game.join(OPTIONS_NAME);
        polyio::write_atomic(&old_file, shared).await.unwrap();
        install_options(&legacy, &game, b"fov:0.7\nkey_key.attack:-100\n")
            .await
            .unwrap();
        install_options(&modern, &game, b"fov:0.2\nkey_key.attack:key.mouse.left\n")
            .await
            .unwrap();
        let legacy_path = legacy.join(IMPORT);
        let modern_path = modern.join(IMPORT);

        let legacy_bytes = tokio::fs::read(&legacy_path).await.unwrap();
        stage_import(&game, 1, &legacy_bytes).await.unwrap();
        assert_eq!(tokio::fs::read(&old_file).await.unwrap(), legacy_bytes);
        polyio::write_atomic(&old_file, b"fov:0.8\nkey_key.attack:-100\n")
            .await
            .unwrap();
        let session =
            serde_json::from_slice(&tokio::fs::read(game.join(SESSION)).await.unwrap()).unwrap();
        restore_session(&game, session, Some(&legacy_path))
            .await
            .unwrap();

        assert_eq!(tokio::fs::read(&old_file).await.unwrap(), shared);
        assert_eq!(
            tokio::fs::read(&legacy_path).await.unwrap(),
            b"fov:0.8\nkey_key.attack:-100\n"
        );
        assert_eq!(
            tokio::fs::read(&modern_path).await.unwrap(),
            b"fov:0.2\nkey_key.attack:key.mouse.left\n"
        );
        assert!(!game.join(SESSION).exists());

        install_options(&legacy, &game, b"fov:0.9\n").await.unwrap();
        let previous = b"fov:0.8\nkey_key.attack:-100\n";
        let backup =
            legacy_path.with_file_name(format!("options.txt.{}.bak", polyio::sha1_bytes(previous)));
        assert_eq!(tokio::fs::read(backup).await.unwrap(), previous);
    }

    #[tokio::test]
    async fn interrupted_staging_restores_the_shared_file_without_replacing_the_import() {
        let root = ScratchDir::new("options-interrupted");
        let game = root.join("shared");
        let profile = root.join("profile").join(IMPORT);
        let imported = b"guiScale:2\n";
        polyio::write_atomic(&profile, imported).await.unwrap();
        let session = OptionsSession {
            cluster_id: 1,
            previous: None,
            applied: false,
        };
        save_session(&game, &session).await.unwrap();
        polyio::write_atomic(game.join(OPTIONS_NAME), b"guiScale:3\n")
            .await
            .unwrap();
        restore_session(&game, session, Some(&profile))
            .await
            .unwrap();
        assert_eq!(tokio::fs::read(&profile).await.unwrap(), imported);
        assert!(!game.join(OPTIONS_NAME).exists());
        assert!(!game.join(SESSION).exists());
    }
}
