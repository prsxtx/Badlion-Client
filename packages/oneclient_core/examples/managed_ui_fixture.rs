//! Seed an isolated launcher UI profile without touching a normal launcher database.
use std::path::{Path, PathBuf};

use oneclient_common::{domain::GameLoader, paths::DATABASE_FILE};
use oneclient_core::clusters::{ClusterKind, ClusterStage};
use oneclient_db::{dao::cluster, models::NewCluster};

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let root = dunce::canonicalize(Path::new("oneclient-unified/build/launcher-ui-tests"))?;
    let requested = PathBuf::from(
        std::env::args_os()
            .nth(1)
            .ok_or("Supply the test profile path")?,
    );
    let profile = dunce::canonicalize(requested)?;
    let database = profile.join(DATABASE_FILE);
    if profile == root || !profile.starts_with(root) || database.exists() {
        return Err("Use a fresh, isolated launcher UI profile".into());
    }
    let pool = oneclient_db::connect(&database).await?;
    let targets: Vec<serde_json::Value> = serde_json::from_str(include_str!(
        "../../../oneclient-unified/config/versions.json"
    ))?;
    for target in targets {
        let version = target["minecraft"].as_str().ok_or("Missing version")?;
        let loader = if version == "1.8.9" {
            GameLoader::Ornithe
        } else {
            GameLoader::Fabric
        };
        cluster::insert(
            &pool,
            &NewCluster {
                name: &format!("Old {version} {loader}"),
                folder_name: &format!("fixture-{version}"),
                mc_version: version,
                mc_loader: loader as i64,
                mc_loader_version: None,
                setting_profile_name: None,
                stage: ClusterStage::NotReady as i64,
                kind: ClusterKind::OneClient as i64,
                user_created: 0,
                description: None,
                tags: "[]",
                cover_path: None,
            },
        )
        .await?;
    }
    cluster::insert(
        &pool,
        &NewCluster {
            name: "Custom fixture must be hidden",
            folder_name: "fixture-custom",
            mc_version: "26.3",
            mc_loader: GameLoader::Fabric as i64,
            mc_loader_version: None,
            setting_profile_name: None,
            stage: ClusterStage::NotReady as i64,
            kind: ClusterKind::Modded as i64,
            user_created: 1,
            description: None,
            tags: "[]",
            cover_path: None,
        },
    )
    .await?;
    pool.close().await;
    Ok(())
}
