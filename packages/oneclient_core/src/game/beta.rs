use std::path::Path;

use async_tempfile::TempDir;
use oneclient_auth::MinecraftAccount;
use oneclient_content::bundles::verified_beta_payload;
use oneclient_content::packages::local_manifest::read_jar_mod_id;
use serde::Deserialize;
use tokio::io::AsyncWriteExt;

use crate::{Cluster, LauncherError, LauncherResult, LauncherState};

const CLIENT_ID: &str = "oneclient_unified";
const MAX_CATALOG_BYTES: usize = 1024 * 1024;
const MAX_JAR_BYTES: u64 = 1024 * 1024 * 1024;

#[derive(Deserialize)]
struct Catalog {
    channel: String,
    builds: Vec<Build>,
}

#[derive(Deserialize)]
struct Build {
    minecraft: String,
    loader: String,
    sha256: String,
    size: u64,
    #[serde(rename = "rolloutPercent", default = "full_rollout")]
    rollout_percent: u8,
    #[serde(rename = "rolloutSeed", default)]
    rollout_seed: Option<String>,
}

fn full_rollout() -> u8 { 100 }

fn eligible(build: &Build, owner: uuid::Uuid) -> bool {
    if build.rollout_percent == 100 { return true; }
    if build.rollout_percent == 0 { return false; }
    let mut digest = polyio::ChecksumStream::new(polyio::ChecksumAlgorithm::Sha256);
    digest.update(b"badlion-beta-rollout-v1\n");
    for part in [&build.minecraft, &build.loader, build.rollout_seed.as_ref().unwrap()] { digest.update(part.as_bytes()); digest.update(b"\n"); }
    digest.update(owner.as_bytes());
    let value = u32::from_str_radix(&digest.finish()[..8], 16).expect("SHA-256 hex");
    value % 10_000 < u32::from(build.rollout_percent) * 100
}

fn select_build(catalog: Catalog, minecraft: &str, loader: &str, owner: uuid::Uuid) -> LauncherResult<Option<Build>> {
    if catalog.channel != "badlion-client-beta-v1" || catalog.builds.len() > 64 { return Err(unavailable("Invalid beta catalog channel or size.")); }
    for build in &catalog.builds {
        if !(1..=MAX_JAR_BYTES).contains(&build.size) || build.sha256.len() != 64
            || !build.sha256.bytes().all(|byte| byte.is_ascii_digit() || matches!(byte, b'a'..=b'f'))
            || build.rollout_percent > 100
            || (1..100).contains(&build.rollout_percent) && !build.rollout_seed.as_ref().is_some_and(|seed| !seed.is_empty() && seed.len() <= 64 && seed.bytes().all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'-' | b'_' | b'.'))) {
            return Err(unavailable("Invalid beta build in the signed catalog."));
        }
    }
    // Signed catalog order supplies priority; a final 100% entry can be the verified fallback.
    Ok(catalog.builds.into_iter().find(|build| build.minecraft == minecraft && build.loader == loader && eligible(build, owner)))
}

fn unavailable(message: impl Into<String>) -> LauncherError {
    LauncherError::BetaChannel(message.into())
}

async fn fetch(
    state: &LauncherState,
    account: &MinecraftAccount,
    asset: &str,
) -> LauncherResult<reqwest::Response> {
    let response =
        oneclient_polyplus::titans::beta_client_request(&state.services.requester, account, asset)
            .await
            .map_err(unavailable)?
            .send()
            .await
            .map_err(|error| {
                unavailable(format!("Could not connect to the beta channel: {error}"))
            })?;
    match response.status() {
        reqwest::StatusCode::OK => Ok(response),
        reqwest::StatusCode::UNAUTHORIZED | reqwest::StatusCode::FORBIDDEN => Err(unavailable(
            "A verified Beta, Admin or Owner rank is required.",
        )),
        reqwest::StatusCode::NOT_FOUND => Err(unavailable("No beta client is available.")),
        status => Err(unavailable(format!("Beta channel returned HTTP {status}."))),
    }
}

async fn build_for(
    state: &LauncherState,
    account: &MinecraftAccount,
    cluster: &Cluster,
) -> LauncherResult<Option<Build>> {
    let mut response = fetch(state, account, "catalog").await?;
    let mut envelope = Vec::new();
    while let Some(chunk) = response
        .chunk()
        .await
        .map_err(|error| unavailable(format!("Could not read beta catalog: {error}")))?
    {
        if chunk.len() > MAX_CATALOG_BYTES - envelope.len() {
            return Err(unavailable("Beta catalog is too large."));
        }
        envelope.extend_from_slice(&chunk);
    }
    let payload = verified_beta_payload(&envelope)?;
    let catalog: Catalog =
        serde_json::from_str(&payload).map_err(|_| unavailable("Invalid beta catalog."))?;
    let loader = match cluster.mc_loader {
        oneclient_common::domain::GameLoader::Fabric => "fabric",
        oneclient_common::domain::GameLoader::Ornithe => "ornithe",
        _ => return Err(unavailable("This loader does not support beta clients.")),
    };
    select_build(catalog, &cluster.mc_version, loader, account.id)
}

pub(super) async fn prepare(
    state: &LauncherState,
    account: &MinecraftAccount,
    cluster: &Cluster,
    stable: &Path,
) -> LauncherResult<Option<TempDir>> {
    let Some(build) = build_for(state, account, cluster).await? else {
        tracing::info!(minecraft = %cluster.mc_version, "no eligible staged beta; keeping the verified installed client");
        return Ok(None);
    };
    let staged = stage_dependencies(cluster, stable).await?;
    let name = format!("{}.jar", build.sha256);
    let path = staged.dir_path().join(&name);
    let mut response = fetch(state, account, &name).await?;
    let mut actual_size = 0;
    let mut jar = tokio::fs::File::create_new(&path).await?;
    while let Some(chunk) = response.chunk().await.map_err(|error| unavailable(format!("Could not download beta client: {error}")))? {
        actual_size += chunk.len() as u64;
        if actual_size > build.size { return Err(unavailable("Beta client exceeds its signed size.")); }
        jar.write_all(&chunk).await?;
    }
    jar.flush().await?; drop(jar);
    if actual_size != build.size || polyio::sha256_file(&path).await? != build.sha256 {
        return Err(unavailable("Beta client checksum does not match the signed catalog."));
    }
    if !read_jar_mod_id(&path).await.is_some_and(|info| info.id == CLIENT_ID) {
        return Err(unavailable("The beta JAR does not contain a Badlion Client."));
    }
    Ok(Some(staged))
}

pub(super) async fn stage_dependencies(cluster: &Cluster, stable: &Path) -> LauncherResult<TempDir> {
    let staging_root = cluster.dir()?.join(".badlion-beta-mods");
    // Launch holds the cluster slot here, so remnants belong to a prior process.
    match tokio::fs::remove_dir_all(&staging_root).await {
        Ok(()) => {}
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
        Err(error) => return Err(error.into()),
    }
    tokio::fs::create_dir_all(&staging_root).await?;
    let staged = TempDir::new_in(staging_root)
        .await
        .map_err(|error| unavailable(format!("Could not prepare beta mods: {error}")))?;
    let mut entries = tokio::fs::read_dir(stable).await?;
    let mut clients = 0;
    while let Some(entry) = entries.next_entry().await? {
        let path = entry.path();
        if !path
            .extension()
            .is_some_and(|ext| ext.eq_ignore_ascii_case("jar"))
        {
            continue;
        }
        if read_jar_mod_id(&path)
            .await
            .is_some_and(|info| info.id == CLIENT_ID)
        {
            clients += 1;
        } else {
            tokio::fs::copy(&path, staged.dir_path().join(entry.file_name())).await?;
        }
    }
    if clients != 1 {
        return Err(unavailable(
            "The installed Badlion Client could not be identified.",
        ));
    }
    Ok(staged)
}

#[cfg(test)]
mod rollout_tests {
    use super::*;
    fn build(percent: u8, hash: &str) -> Build {
        Build { minecraft:"26.2".into(), loader:"fabric".into(), sha256:hash.repeat(64), size:1024, rollout_percent:percent, rollout_seed:Some("release-56".into()) }
    }
    #[test]
    fn cohorts_are_repeatable_and_catalog_order_falls_back_to_the_verified_build() {
        let owner = uuid::Uuid::from_u128(42);
        assert!(!eligible(&build(0, "a"), owner)); assert!(eligible(&build(100, "a"), owner));
        let sample = build(50, "a");
        let members: Vec<_> = (0..1024).map(|id| eligible(&sample, uuid::Uuid::from_u128(id))).collect();
        assert_eq!(members, (0..1024).map(|id| eligible(&sample, uuid::Uuid::from_u128(id))).collect::<Vec<_>>());
        assert!(members.iter().filter(|value| **value).count() > 400 && members.iter().filter(|value| **value).count() < 624);
        let catalog = Catalog { channel:"badlion-client-beta-v1".into(), builds:vec![build(0,"a"),build(100,"b")] };
        assert_eq!(select_build(catalog,"26.2","fabric",owner).unwrap().unwrap().sha256, "b".repeat(64));
        let catalog = Catalog { channel:"badlion-client-beta-v1".into(), builds:vec![build(0,"a")] };
        assert!(select_build(catalog,"26.2","fabric",owner).unwrap().is_none());
        let mut invalid = build(5,"a"); invalid.rollout_seed = None;
        assert!(select_build(Catalog{channel:"badlion-client-beta-v1".into(),builds:vec![invalid]},"26.2","fabric",owner).is_err());
    }
}
