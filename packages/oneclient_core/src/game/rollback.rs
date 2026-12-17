//! An explicit, signed previous client release staged beside the current installation.
use std::{collections::HashSet, path::Path};
use serde::Deserialize;
use async_tempfile::TempDir;
use oneclient_content::bundles::{release_catalog_url, verified_release_payload};
use crate::{Cluster, LauncherError, LauncherResult, LauncherState};

const MAX_FEED: usize = 1024 * 1024;
#[derive(Deserialize)]
struct Catalog { channel: String, revision: u64, reviewed: bool, builds: Vec<Build> }
#[derive(Clone, Deserialize)]
struct Build { minecraft: String, loader: String, version: String, sha256: String, size: u64, file: String }
fn invalid(message: impl Into<String>) -> LauncherError { LauncherError::ManagedClient(message.into()) }

fn select(catalog: Catalog, minecraft: &str, loader: &str) -> LauncherResult<Build> {
    if catalog.channel != "badlion-client-rollback-v1" || !catalog.reviewed || catalog.revision == 0 || catalog.builds.len() > 7 {
        return Err(invalid("The rollback catalog has not been approved."));
    }
    let mut targets = HashSet::new();
    for build in &catalog.builds {
        let version: Vec<_> = build.version.split('.').collect();
        if !matches!(build.minecraft.as_str(), "1.8.9" | "1.21.1" | "1.21.10" | "1.21.11" | "26.1.2" | "26.2" | "26.3")
            || build.loader != if build.minecraft == "1.8.9" { "ornithe" } else { "fabric" }
            || !targets.insert(build.minecraft.clone()) || !(1..=1024*1024*1024).contains(&build.size)
            || build.sha256.len() != 64 || !build.sha256.bytes().all(|byte| byte.is_ascii_digit() || matches!(byte,b'a'..=b'f'))
            || build.version.len() > 40 || version.len() != 3 || version.iter().any(|part| part.is_empty() || !part.bytes().all(|byte| byte.is_ascii_digit()))
            || build.file != format!("Badlion-Client-{}-{}-{}.jar", build.minecraft, build.loader, build.version) {
            return Err(invalid("The signed rollback catalog contains an invalid build."));
        }
    }
    catalog.builds.into_iter().find(|build| build.minecraft == minecraft && build.loader == loader)
        .ok_or_else(|| invalid("No reviewed rollback is published for this Minecraft version. Choose the current client in Launcher settings."))
}

pub(super) async fn prepare(state: &LauncherState, cluster: &Cluster, stable: &Path) -> LauncherResult<TempDir> {
    let base = release_catalog_url()?.ok_or_else(|| invalid("The signed release channel is not configured."))?;
    let net = state.services.requester.without_redirects()?;
    let mut response = net.send(reqwest::Request::new(reqwest::Method::GET, base.join("rollback.json").map_err(|error| invalid(error.to_string()))?)).await?;
    if !response.status().is_success() { return Err(invalid("A reviewed rollback is currently unavailable. Choose the current client in Launcher settings.")); }
    let mut bytes = Vec::new();
    while let Some(chunk) = response.chunk().await.map_err(oneclient_net::RequestError::from)? {
        if bytes.len() + chunk.len() > MAX_FEED { return Err(invalid("Rollback catalog exceeds its size limit.")); }
        bytes.extend_from_slice(&chunk);
    }
    let payload = verified_release_payload(&bytes)?;
    let loader = if cluster.mc_version == "1.8.9" { "ornithe" } else { "fabric" };
    let build = select(serde_json::from_str(&payload).map_err(|_| invalid("Invalid rollback catalog."))?, &cluster.mc_version, loader)?;
    let cache = oneclient_common::paths::data_dir()?.join("caches/rollback-clients").join(&build.minecraft);
    tokio::fs::create_dir_all(&cache).await?;
    let file = cache.join(format!("{}.jar", build.sha256));
    let matches = tokio::fs::symlink_metadata(&file).await.is_ok_and(|meta| meta.file_type().is_file() && meta.len() == build.size)
        && polyio::sha256_file(&file).await.is_ok_and(|hash| hash == build.sha256);
    if !matches {
        let url = base.join(&format!("files/{}/{}",build.sha256,build.file)).map_err(|error| invalid(error.to_string()))?;
        oneclient_net::download_verified(&net,&state.services.events,url.as_str(),&file,Some(&polyio::Checksum::sha256(&build.sha256)),build.size,None).await?;
    }
    let manifest = polyio::read_zip_file_entries(&file, |name| name == "fabric.mod.json").await?;
    let metadata = manifest.first().and_then(|(_,bytes)| serde_json::from_slice::<serde_json::Value>(bytes).ok()).ok_or_else(|| invalid("Rollback client metadata is missing."))?;
    if metadata.get("id").and_then(|v|v.as_str()) != Some("oneclient_unified")
        || metadata.pointer("/custom/oneclient-unified/minecraft").and_then(|v|v.as_str()) != Some(build.minecraft.as_str())
        || metadata.pointer("/custom/oneclient-unified/loader").and_then(|v|v.as_str()) != Some(build.loader.as_str())
        || metadata.pointer("/custom/oneclient-unified/buildVersion").and_then(|v|v.as_str()) != Some(build.version.as_str()) {
        return Err(invalid("The rollback JAR does not match its signed target."));
    }
    let staged = super::beta::stage_dependencies(cluster, stable).await?;
    let destination = staged.dir_path().join(&build.file);
    if tokio::fs::hard_link(&file,&destination).await.is_err() { tokio::fs::copy(&file,&destination).await?; }
    tracing::info!(minecraft = %build.minecraft, version = %build.version, "staged explicitly selected verified rollback client");
    Ok(staged)
}

#[cfg(test)]
mod tests {
    use super::*;
    fn catalog() -> Catalog { Catalog { channel:"badlion-client-rollback-v1".into(),revision:1,reviewed:true,builds:vec![Build{minecraft:"26.2".into(),loader:"fabric".into(),version:"0.1.55".into(),sha256:"a".repeat(64),size:1024,file:"Badlion-Client-26.2-fabric-0.1.55.jar".into()}] } }
    #[test]
    fn only_reviewed_exact_targets_and_safe_signed_filenames_can_be_selected() {
        assert_eq!(select(catalog(),"26.2","fabric").unwrap().version,"0.1.55");
        assert!(select(catalog(),"26.3","fabric").is_err());
        let mut bad = catalog(); bad.reviewed=false; assert!(select(bad,"26.2","fabric").is_err());
        let mut bad = catalog(); bad.builds[0].file="../escape.jar".into(); assert!(select(bad,"26.2","fabric").is_err());
        let mut bad = catalog(); bad.builds.push(bad.builds[0].clone()); assert!(select(bad,"26.2","fabric").is_err());
        let mut bad = catalog(); bad.builds[0].sha256="wrong".into(); assert!(select(bad,"26.2","fabric").is_err());
    }
}
