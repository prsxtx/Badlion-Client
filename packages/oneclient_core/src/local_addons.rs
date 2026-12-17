//! Optional private addons stay outside the public mod catalogue and cloud snapshots.
use crate::{Cluster, LauncherError, LauncherResult, LauncherState};
use sha2::{Digest, Sha256};
use std::path::{Path, PathBuf};
use tokio::io::AsyncReadExt;

const SHA256: &str = "3b668a283f05cacc67af40f3a2de22a234459fc03ac7a59eafad1db99766ef20";
const SIZE: u64 = 951_771;
static CHANGE: tokio::sync::Mutex<()> = tokio::sync::Mutex::const_new(());

fn sha256(bytes: &[u8]) -> String {
    Sha256::digest(bytes)
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect()
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct LocalAddon {
    pub enabled: bool,
    pub problem: Option<String>,
}

fn addon_dir(cluster: &Cluster) -> LauncherResult<Option<PathBuf>> {
    if !crate::managed_client::is_managed(cluster)
        || cluster.mc_version != "1.8.9"
        || cluster.mc_loader != oneclient_common::domain::GameLoader::Ornithe
    {
        return Ok(None);
    }
    Ok(Some(cluster.game_dir()?.join(".badlion/admin-mods/1.8.9")))
}

fn paths(dir: &Path) -> (PathBuf, PathBuf) {
    (
        dir.join("sativa-v10.jar"),
        dir.join("sativa-v10.jar.disabled"),
    )
}

fn invalid(message: &str) -> LauncherError {
    LauncherError::ManagedClient(message.into())
}

async fn verified(path: &Path, size: u64, hash: &str) -> LauncherResult<()> {
    let meta = tokio::fs::symlink_metadata(path).await?;
    if !meta.is_file() || meta.len() != size {
        return Err(invalid(
            "Sativa could not be verified. Restore the original local file.",
        ));
    }
    let mut bytes = Vec::new();
    tokio::fs::File::open(path)
        .await?
        .take(size + 1)
        .read_to_end(&mut bytes)
        .await?;
    if bytes.len() as u64 != size || sha256(&bytes) != hash {
        return Err(invalid(
            "Sativa could not be verified. Restore the original local file.",
        ));
    }
    Ok(())
}

async fn inspect(dir: &Path, size: u64, hash: &str) -> LauncherResult<Option<LocalAddon>> {
    let (on, off) = paths(dir);
    let enabled = tokio::fs::try_exists(&on).await?;
    let disabled = tokio::fs::try_exists(&off).await?;
    if !enabled && !disabled {
        return Ok(None);
    }
    let problem = if enabled && disabled {
        Some(
            "Two Sativa copies were found. Keep only one local copy before changing its status."
                .into(),
        )
    } else {
        verified(if enabled { &on } else { &off }, size, hash)
            .await
            .err()
            .map(|e| e.to_string())
    };
    Ok(Some(LocalAddon { enabled, problem }))
}

pub async fn sativa_status(
    state: &LauncherState,
    cluster_id: i64,
) -> LauncherResult<Option<LocalAddon>> {
    let cluster = state.clusters.get(cluster_id).await?;
    let Some(dir) = addon_dir(&cluster)? else {
        return Ok(None);
    };
    let _change = CHANGE.lock().await;
    inspect(&dir, SIZE, SHA256).await
}

async fn change(dir: &Path, enabled: bool, size: u64, hash: &str) -> LauncherResult<()> {
    let current = inspect(dir, size, hash)
        .await?
        .ok_or_else(|| invalid("The local Sativa file was not found."))?;
    if let Some(problem) = current.problem {
        return Err(invalid(&problem));
    }
    if current.enabled == enabled {
        return Ok(());
    }
    let (on, off) = paths(dir);
    // The bridge only discovers the exact .jar name; remapped caches are never launch inputs.
    let (source, destination) = if enabled { (off, on) } else { (on, off) };
    tokio::fs::rename(source, destination).await?;
    Ok(())
}

pub async fn set_sativa_enabled(
    state: &LauncherState,
    cluster_id: i64,
    enabled: bool,
) -> LauncherResult<()> {
    crate::managed_client::require_admin(state).await?;
    let cluster = state.clusters.get(cluster_id).await?;
    let dir = addon_dir(&cluster)?
        .ok_or_else(|| invalid("Sativa is available only for Badlion 1.8.9."))?;
    let _change = CHANGE.lock().await;
    let _mods_sync = crate::game::lock_mods_sync(cluster_id).await;
    if state.games.is_active(cluster_id) {
        return Err(invalid("Close Minecraft before enabling or disabling Sativa."));
    }
    // Recheck after waiting for another change, rather than relying on UI visibility.
    crate::managed_client::require_admin(state).await?;
    change(&dir, enabled, SIZE, SHA256).await
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn toggle_round_trip_survives_fresh_reads_and_preserves_bytes() {
        let dir = polyio::testing::ScratchDir::new("sativa-toggle");
        let bytes = b"reviewed local addon fixture";
        let hash = sha256(bytes);
        let (on, off) = paths(dir.path());
        tokio::fs::write(&on, bytes).await.unwrap();
        change(dir.path(), false, bytes.len() as u64, &hash)
            .await
            .unwrap();
        assert!(!on.exists());
        assert_eq!(tokio::fs::read(&off).await.unwrap(), bytes);
        assert!(
            !inspect(dir.path(), bytes.len() as u64, &hash)
                .await
                .unwrap()
                .unwrap()
                .enabled
        );
        change(dir.path(), false, bytes.len() as u64, &hash)
            .await
            .unwrap();
        change(dir.path(), true, bytes.len() as u64, &hash)
            .await
            .unwrap();
        assert!(!off.exists());
        assert_eq!(tokio::fs::read(&on).await.unwrap(), bytes);
    }

    #[tokio::test]
    async fn duplicate_or_modified_files_are_never_overwritten() {
        let dir = polyio::testing::ScratchDir::new("sativa-invalid");
        let (on, off) = paths(dir.path());
        assert!(inspect(dir.path(), SIZE, SHA256).await.unwrap().is_none());
        tokio::fs::write(&on, b"changed").await.unwrap();
        assert!(change(dir.path(), false, SIZE, SHA256).await.is_err());
        assert_eq!(tokio::fs::read(&on).await.unwrap(), b"changed");
        tokio::fs::write(&off, b"other copy").await.unwrap();
        assert!(change(dir.path(), true, SIZE, SHA256).await.is_err());
        assert_eq!(tokio::fs::read(&on).await.unwrap(), b"changed");
        assert_eq!(tokio::fs::read(&off).await.unwrap(), b"other copy");
    }
}
