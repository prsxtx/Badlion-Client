use std::path::Path;

const RENAMES: &[(&str, &str)] = &[
    (".oneclient", ".badlion"),
    (".oneclient-materialized.json", ".badlion-materialized.json"),
    (".oneclient-mods.json", ".badlion-mods.json"),
    (".oneclient-global.json", ".badlion-global.json"),
];

async fn migrate_directory(root: &Path) {
    for &(old, new) in RENAMES {
        let (old, new) = (root.join(old), root.join(new));
        if tokio::fs::symlink_metadata(&old).await.is_ok()
            && matches!(tokio::fs::symlink_metadata(&new).await, Err(e) if e.kind() == std::io::ErrorKind::NotFound)
            && let Err(error) = polyio::rename(&old, &new).await
        {
            tracing::warn!(path = %old.display(), %error, "could not rename the legacy metadata");
        }
    }
}

pub(crate) async fn migrate() {
    use oneclient_common::paths;
    if let Ok(root) = paths::shared_minecraft_dir() {
        migrate_directory(&root).await;
    }
    for root in [paths::clusters_dir(), paths::shared_groups_dir()].into_iter().flatten() {
        let Ok(mut children) = tokio::fs::read_dir(&root).await else { continue };
        while let Ok(Some(child)) = children.next_entry().await {
            if child.file_type().await.is_ok_and(|kind| kind.is_dir() && !kind.is_symlink()) {
                migrate_directory(&child.path()).await;
            }
        }
    }
}
