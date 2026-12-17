//! Badlion's managed distribution policy. UI visibility never supplies authorization.
use crate::{
    LauncherError, LauncherResult, LauncherState,
    clusters::{Cluster, ClusterKind},
};
use oneclient_common::domain::GameLoader;
use serde::Deserialize;
use std::collections::{HashMap, HashSet};
use std::path::{Path, PathBuf};
use std::sync::LazyLock;

#[derive(Deserialize)]
struct Target {
    minecraft: String,
}
static VERSIONS: LazyLock<HashSet<String>> = LazyLock::new(|| {
    serde_json::from_str::<Vec<Target>>(include_str!(
        "../../../oneclient-unified/config/versions.json"
    ))
    .expect("Bundled client versions")
    .into_iter()
    .map(|v| v.minecraft)
    .collect()
});

pub fn supported(version: &str, loader: GameLoader) -> bool {
    VERSIONS.contains(version)
        && (loader == GameLoader::Fabric || version == "1.8.9" && loader == GameLoader::Ornithe)
}
pub fn is_managed(cluster: &Cluster) -> bool {
    cluster.kind == ClusterKind::OneClient
        && !cluster.user_created
        && cluster.linked_modpack_hash.is_none()
        && supported(&cluster.mc_version, cluster.mc_loader)
}
pub fn title(version: &str) -> String {
    format!("Badlion {version}")
}

/// Keep stored custom instances intact, while exposing only one managed entry per supported release.
pub fn visible_clusters(clusters: Vec<Cluster>) -> Vec<Cluster> {
    let mut selected: HashMap<String, Cluster> = HashMap::new();
    for mut cluster in clusters.into_iter().filter(is_managed) {
        cluster.name = title(&cluster.mc_version);
        match selected.entry(cluster.mc_version.clone()) {
            std::collections::hash_map::Entry::Vacant(entry) => {
                entry.insert(cluster);
            }
            std::collections::hash_map::Entry::Occupied(mut entry) => {
                let old = entry.get();
                if (cluster.mc_loader == GameLoader::Ornithe
                    && old.mc_loader != GameLoader::Ornithe)
                    || cluster.mc_loader == old.mc_loader && cluster.id < old.id
                {
                    entry.insert(cluster);
                }
            }
        }
    }
    let mut result: Vec<_> = selected.into_values().collect();
    result.sort_by(|a, b| a.mc_version.cmp(&b.mc_version));
    result
}

pub async fn can_manage_mods(state: &LauncherState) -> bool {
    can_manage_mods_for(state, None).await
}

pub async fn can_manage_mods_for(state: &LauncherState, expected: Option<uuid::Uuid>) -> bool {
    if state.settings.read().declined_tos {
        return false;
    }
    let Ok(Some(account)) = state.auth.selected_account().await else {
        return false;
    };
    expected.is_none_or(|id| account.id == id)
        && account.is_microsoft()
        && !account.needs_sign_in()
        && oneclient_polyplus::titans::confirmed_account(account.id).is_some_and(|grant| {
            grant.state().name.eq_ignore_ascii_case(&account.username)
                && grant.can_manage_mods(account.id)
        })
}
pub async fn require_admin(state: &LauncherState) -> LauncherResult<()> {
    if can_manage_mods(state).await {
        Ok(())
    } else {
        Err(LauncherError::ManagedClient(
            "Adding or importing content requires a currently verified administrator account."
                .into(),
        ))
    }
}
pub fn require_managed(cluster: &Cluster) -> LauncherResult<()> {
    if is_managed(cluster) {
        Ok(())
    } else {
        Err(LauncherError::ManagedClient(
            "Only the supplied Badlion Client versions can be launched.".into(),
        ))
    }
}

/// Apply the verified catalogue to installed, idle profiles. Launch still
/// performs its own installation for new profiles and any deferred updates.
pub async fn update_installed_mods(state: &LauncherState) -> LauncherResult<bool> {
    let content = state.services.content();
    let mut changed = false;
    for cluster in visible_clusters(state.clusters.list().await?) {
        if cluster.stage != crate::ClusterStage::Ready {
            continue;
        }
        let Some(_launch) = state.games.try_launch_slot() else {
            break;
        };
        let _sync = crate::game::lock_mods_sync(cluster.id).await;
        if state.games.is_active(cluster.id)
            || crate::clusters::is_resetting(cluster.id)
            || crate::clusters::reset_unfinished(state, cluster.id).await?
        {
            continue;
        }
        let Ok(cluster) = state.clusters.get(cluster.id).await else {
            continue;
        };
        if cluster.stage != crate::ClusterStage::Ready || !is_managed(&cluster) {
            continue;
        }

        if let Ok(path) = oneclient_common::paths::cluster_mods_dir(&cluster.folder_name) {
            hide_mod_folder(&path).await;
        }
        if !matches!(
            oneclient_content::bundles::published_mod_hashes(
                &content, &cluster.mc_version, cluster.mc_loader,
            ).await,
            Ok(Some(_)),
        ) {
            continue;
        }
        let result = oneclient_content::bundles::apply_bundle_updates_with(
            cluster.id, &state.bundles, &content, None, None,
        )
        .await;
        match result {
            Ok(report) => {
                for error in report.failures() {
                    tracing::warn!(cluster_id = cluster.id, %error, "managed mod update will be retried");
                }
                changed |= !report.updates_applied.is_empty()
                    || !report.additions_applied.is_empty()
                    || !report.removals_applied.is_empty();
            }
            Err(error) => tracing::warn!(cluster_id = cluster.id, %error, "managed mod update will be retried"),
        }
        if let Ok(path) = oneclient_common::paths::cluster_mods_dir(&cluster.folder_name) {
            hide_mod_folder(&path).await;
        }
    }
    if let Ok(cache) = oneclient_common::paths::packages_cache_dir() {
        hide_mod_folder(&cache).await;
    }
    if changed {
        state.services.events.signal(oneclient_events::Signal::ClustersChanged);
    }
    Ok(changed)
}

pub(crate) async fn hide_mod_folder(path: &Path) {
    #[cfg(windows)]
    {
        use std::os::windows::fs::MetadataExt;
        use windows_sys::Win32::Storage::FileSystem::FILE_ATTRIBUTE_REPARSE_POINT;

        let mut pending = vec![path.to_path_buf()];
        while let Some(path) = pending.pop() {
            let metadata = match tokio::fs::symlink_metadata(&path).await {
                Ok(metadata) => metadata,
                Err(error) if error.kind() == std::io::ErrorKind::NotFound => continue,
                Err(error) => {
                    tracing::warn!(path = %path.display(), %error, "could not inspect managed mod path");
                    continue;
                }
            };
            // Never follow a directory junction or symbolic link out of this managed tree.
            if metadata.file_attributes() & FILE_ATTRIBUTE_REPARSE_POINT != 0 {
                continue;
            }
            let result = if metadata.is_dir() {
                match tokio::fs::read_dir(&path).await {
                    Ok(mut entries) => loop {
                        match entries.next_entry().await {
                            Ok(Some(entry)) => pending.push(entry.path()),
                            Ok(None) => break,
                            Err(error) => {
                                tracing::warn!(path = %path.display(), %error, "could not list managed mod directory");
                                break;
                            }
                        }
                    },
                    Err(error) => tracing::warn!(path = %path.display(), %error, "could not list managed mod directory"),
                }
                polyio::hide_directory(&path).await
            } else {
                let name = path.file_name().unwrap_or_default().to_string_lossy().to_ascii_lowercase();
                if name.ends_with(".jar") {
                    // Fabric ignores individual files with the Windows Hidden bit,
                    // even when explicitly supplied through fabric.addMods. Keep
                    // the enclosing directories hidden, and repair older installs.
                    polyio::show_file(&path).await
                } else if name.contains(".jar.") {
                    polyio::hide_file(&path).await
                } else {
                    continue;
                }
            };
            if let Err(error) = result {
                tracing::warn!(path = %path.display(), %error, "could not hide managed mod path");
            }
        }
    }
    #[cfg(not(windows))]
    let _ = path;
}
pub fn restrict_launch_settings(profile: &mut crate::settings::GameSettingsProfile) {
    profile.launch_args = None;
    profile.game_args = None;
    profile.hook_wrapper = None;
    profile.hook_pre = None;
    profile.hook_post = None;
}

#[derive(Deserialize)]
struct ApprovedFile {
    mc_version: String,
    path: String,
    sha1: String,
}
#[derive(Deserialize)]
struct ApprovedClient {
    minecraft: String,
    sha1: String,
}
static MODS: LazyLock<HashMap<String, HashSet<String>>> = LazyLock::new(|| {
    let mut files: HashMap<String, HashSet<String>> = HashMap::new();
    for file in serde_json::from_str::<Vec<ApprovedFile>>(include_str!(
        "../../../oneclient-unified/config/bundle-mods.json"
    ))
    .expect("Bundled mod catalog")
    {
        if file.path.starts_with("mods/") {
            files
                .entry(file.mc_version)
                .or_default()
                .insert(file.sha1.to_ascii_lowercase());
        }
    }
    for file in serde_json::from_str::<Vec<ApprovedClient>>(include_str!(
        "../../../oneclient-unified/config/managed-client-artifacts.json"
    ))
    .expect("Bundled client catalog")
    {
        files.entry(file.minecraft).or_default().insert(file.sha1);
    }
    files
});

pub(crate) async fn is_approved_mod_file(
    ctx: &oneclient_content::ContentCtx,
    cluster: &Cluster,
    path: &Path,
) -> bool {
    let version = &cluster.mc_version;
    match oneclient_content::bundles::published_mod_hashes(ctx, version, cluster.mc_loader).await {
        Ok(Some(approved)) => {
            return polyio::sha1_file(path).await.is_ok_and(|hash| approved.contains(&hash));
        }
        Err(_) => return false,
        Ok(None) => {}
    }
    let Some(approved) = MODS.get(version) else {
        return false;
    };
    polyio::sha1_file(path).await.is_ok_and(|hash| approved.contains(&hash))
}

/// Read-only: unapproved files prevent launch; they are never deleted or silently imported.
pub async fn check_mod_folders(
    version: &str,
    folders: &[PathBuf],
    published: Option<&HashSet<String>>,
) -> LauncherResult<()> {
    let approved = published.or_else(|| MODS.get(version)).ok_or_else(|| {
        LauncherError::ManagedClient("No approved mod catalog for this Badlion version.".into())
    })?;
    for folder in folders {
        validate_folder(folder, approved).await?;
    }
    Ok(())
}
/// Before a shared directory is rebuilt, it may still contain another managed release's files.
pub async fn check_shared_staging_folder(folder: &Path) -> LauncherResult<()> {
    let approved: HashSet<String> = MODS
        .values()
        .flat_map(|values| values.iter().cloned())
        .collect();
    validate_folder(folder, &approved).await
}
async fn validate_folder(folder: &Path, approved: &HashSet<String>) -> LauncherResult<()> {
    let mut entries = match tokio::fs::read_dir(folder).await {
        Ok(entries) => entries,
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => return Ok(()),
        Err(error) => return Err(error.into()),
    };
    let mut loaded = HashSet::new();
    while let Some(entry) = entries.next_entry().await? {
        let path = entry.path();
        let metadata = tokio::fs::metadata(&path).await?;
        if metadata.is_dir() {
            // No exploded or nested mod trees in the managed directory.
            if !entry.file_name().to_string_lossy().starts_with('.') {
                return Err(LauncherError::ManagedClient(
                    "An additional mod folder was found. Only supplied Badlion mods are allowed."
                        .into(),
                ));
            }
            continue;
        }
        if !path
            .extension()
            .is_some_and(|e| e.eq_ignore_ascii_case("jar"))
        {
            continue;
        }
        let hash = polyio::sha1_file(&path).await?;
        if !approved.contains(&hash) || !loaded.insert(hash) {
            return Err(LauncherError::ManagedClient(format!(
                "Unapproved, changed or duplicate mod: {}. Only supplied Badlion mods are allowed; no files were removed.",
                entry.file_name().to_string_lossy()
            )));
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[cfg(windows)]
    #[tokio::test]
    async fn managed_mod_folders_stay_hidden_while_active_jars_remain_discoverable() {
        use std::os::windows::fs::MetadataExt;
        use windows_sys::Win32::Storage::FileSystem::FILE_ATTRIBUTE_HIDDEN;

        let root = polyio::testing::ScratchDir::new("hidden-managed-cache");
        let cache = root.join("mods/hash");
        tokio::fs::create_dir_all(&cache).await.unwrap();
        let jar = cache.join("client.jar");
        let disabled = cache.join("optional.jar.disabled");
        let manifest = cache.join("manifest.json");
        tokio::fs::write(&jar, b"old").await.unwrap();
        tokio::fs::write(&disabled, b"optional").await.unwrap();
        tokio::fs::write(&manifest, b"metadata").await.unwrap();
        // Reproduce the broken visibility flags from launchers 2.9.9 and 2.9.10.
        polyio::hide_file(&jar).await.unwrap();
        hide_mod_folder(root.path()).await;
        for path in [root.path(), cache.as_path(), disabled.as_path()] {
            assert_ne!(std::fs::metadata(path).unwrap().file_attributes() & FILE_ATTRIBUTE_HIDDEN, 0);
        }
        assert_eq!(std::fs::metadata(&jar).unwrap().file_attributes() & FILE_ATTRIBUTE_HIDDEN, 0);
        assert_eq!(std::fs::metadata(&manifest).unwrap().file_attributes() & FILE_ATTRIBUTE_HIDDEN, 0);
        let new = root.join("new.jar");
        tokio::fs::write(&new, b"new").await.unwrap();
        oneclient_content::packages::store::link_or_copy(&new, &jar).await.unwrap();
        hide_mod_folder(root.path()).await;
        assert_eq!(tokio::fs::read(&jar).await.unwrap(), b"new");
        assert_eq!(std::fs::metadata(&jar).unwrap().file_attributes() & FILE_ATTRIBUTE_HIDDEN, 0);
        tokio::fs::write(&manifest, b"updated metadata").await.unwrap();
    }
    use crate::clusters::{ClusterStage, DirTarget};
    use std::time::Duration;
    fn cluster(id: i64, version: &str, loader: GameLoader) -> Cluster {
        Cluster {
            id,
            name: "old launcher name".into(),
            folder_name: format!("policy-{id}"),
            setting_profile_name: None,
            mc_version: version.into(),
            mc_loader: loader,
            mc_loader_version: None,
            stage: ClusterStage::Ready,
            created_at: None,
            last_played: None,
            overall_played: Duration::ZERO,
            linked_modpack_hash: None,
            kind: ClusterKind::OneClient,
            user_created: false,
            description: None,
            tags: vec![],
            cover_path: None,
            dir_target: DirTarget::default(),
        }
    }
    #[test]
    fn only_configured_managed_versions_are_visible_and_names_are_consistent() {
        let good = cluster(1, "26.3", GameLoader::Fabric);
        let mut custom = good.clone();
        custom.id = 2;
        custom.user_created = true;
        let mut pack = good.clone();
        pack.id = 3;
        pack.linked_modpack_hash = Some("pack".into());
        let mut vanilla = good.clone();
        vanilla.id = 4;
        vanilla.kind = ClusterKind::Vanilla;
        let result = visible_clusters(vec![
            custom,
            pack,
            vanilla,
            cluster(5, "1.20.1", GameLoader::Fabric),
            cluster(6, "26.3", GameLoader::Forge),
            good.clone(),
        ]);
        assert_eq!(result.len(), 1);
        assert_eq!(result[0].name, "Badlion 26.3");
        assert_eq!(
            good.name, "old launcher name",
            "listing must not rename or delete saved user data"
        );
        assert_eq!(VERSIONS.len(), 7);
    }
    #[test]
    fn legacy_aliases_do_not_produce_two_identically_named_versions() {
        let result = visible_clusters(vec![
            cluster(1, "1.8.9", GameLoader::Fabric),
            cluster(2, "1.8.9", GameLoader::Ornithe),
        ]);
        assert_eq!(result.len(), 1);
        assert_eq!(result[0].mc_loader, GameLoader::Ornithe);
        assert_eq!(result[0].name, "Badlion 1.8.9");
    }
    #[test]
    fn normal_launch_cannot_override_mod_discovery_or_run_a_wrapper() {
        let mut profile = crate::settings::GameSettingsProfile::default_global_profile();
        profile.launch_args =
            Some("-Dfabric.addMods=unapproved.jar -javaagent:unapproved.jar".into());
        profile.game_args = Some("--gameDir somewhere-else".into());
        profile.hook_wrapper = Some("other-java".into());
        profile.hook_pre = Some("copy mods".into());
        profile.hook_post = Some("copy mods".into());
        let memory = profile.mem_max;
        restrict_launch_settings(&mut profile);
        assert!(
            profile.launch_args.is_none()
                && profile.game_args.is_none()
                && profile.hook_wrapper.is_none()
                && profile.hook_pre.is_none()
                && profile.hook_post.is_none()
        );
        assert_eq!(profile.mem_max, memory);
    }
    #[tokio::test]
    async fn renamed_changed_and_duplicate_mods_are_rejected_without_removing_files() {
        let root = polyio::testing::ScratchDir::new("managed-mods");
        let path = root.join("official.jar");
        let approved_bytes = b"approved test fixture";
        tokio::fs::write(&path, approved_bytes).await.unwrap();
        let approved = HashSet::from([polyio::sha1_bytes(approved_bytes)]);
        validate_folder(root.path(), &approved).await.unwrap();
        tokio::fs::write(root.join("renamed-badlion.jar"), b"unapproved fixture")
            .await
            .unwrap();
        assert!(validate_folder(root.path(), &approved).await.is_err());
        assert!(root.join("renamed-badlion.jar").exists());
        tokio::fs::remove_file(root.join("renamed-badlion.jar"))
            .await
            .unwrap();
        tokio::fs::write(root.join("duplicate.jar"), approved_bytes)
            .await
            .unwrap();
        assert!(validate_folder(root.path(), &approved).await.is_err());
        tokio::fs::remove_file(root.join("duplicate.jar"))
            .await
            .unwrap();
        tokio::fs::write(&path, b"changed approved file")
            .await
            .unwrap();
        assert!(validate_folder(root.path(), &approved).await.is_err());
        assert_eq!(
            tokio::fs::read(&path).await.unwrap(),
            b"changed approved file"
        );
    }
    #[tokio::test]
    async fn nested_mod_directories_are_rejected_and_absent_folders_are_harmless() {
        let root = polyio::testing::ScratchDir::new("managed-nested");
        let approved = HashSet::new();
        validate_folder(&root.join("missing"), &approved)
            .await
            .unwrap();
        tokio::fs::create_dir(root.join("extra-mods"))
            .await
            .unwrap();
        assert!(validate_folder(root.path(), &approved).await.is_err());
    }
    #[test]
    fn every_configured_client_has_a_bundled_approved_mod_catalog() {
        for version in VERSIONS.iter() {
            assert!(!MODS.get(version).unwrap().is_empty(), "{version}");
        }
    }
}
