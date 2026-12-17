use crate::bundles::types::BundleFileKind;
use crate::ctx::ContentCtx;
use crate::error::{ContentError, ContentResult};
use crate::packages::store::{cache_file_path, relative_cache_path};
use crate::packages::types::ExternalFile;
use oneclient_common::domain::{ContentType, ProviderId};
use oneclient_db::dao::artifact as artifact_dao;
use oneclient_events::{GroupedProgressSession, TaskCategory, TaskPhase};
use std::io::ErrorKind;
use std::path::Path;
use url::Url;

static REPAIR_LOCK: tokio::sync::Mutex<()> = tokio::sync::Mutex::const_new(());

fn invalid(reason: impl Into<String>) -> ContentError {
    ContentError::InvalidData { reason: reason.into() }
}

#[derive(Clone, Copy)]
pub(super) enum ManagedJar {
    Client,
    ServerPackFontFix,
}

impl ManagedJar {
    pub(super) fn from_bundle(kind: &BundleFileKind) -> Option<(Self, &ExternalFile)> {
        let BundleFileKind::External { file, id: Some(id), .. } = kind else { return None };
        let component = match id.as_str() {
            "ext:badlion-client" | "badlion-client" => Self::Client,
            "ext:badlion-server-pack-font-fix" | "badlion-server-pack-font-fix" => Self::ServerPackFontFix,
            _ => return None,
        };
        Some((component, file))
    }

    fn valid_filename(self, file: &str, minecraft: &str, loader: &str) -> bool {
        match self {
            Self::Client => {
                let prefix = format!("Badlion-Client-{minecraft}-{loader}-");
                file.strip_prefix(&prefix).and_then(|name| name.strip_suffix(".jar")).is_some_and(|version| {
                    !version.is_empty() && version.len() <= 60
                        && version.bytes().all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'.' | b'-'))
                })
            }
            Self::ServerPackFontFix => {
                file.ends_with(".jar") && file.len() <= 120
                    && file.bytes().all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'.' | b'-' | b'_' | b'+'))
                    && file.as_bytes().first().is_some_and(u8::is_ascii_alphanumeric)
            }
        }
    }
}

fn signed_mod_digest(
    base: &Url,
    component: ManagedJar,
    file: &ExternalFile,
    minecraft: &str,
    loader: &str,
) -> ContentResult<String> {
    let url = Url::parse(&file.url)?;
    let files = base.join("files/")?;
    let (digest, name) = url.path().strip_prefix(files.path()).and_then(|path| path.split_once('/'))
        .ok_or_else(|| invalid("Expected an immutable signed Badlion mod"))?;
    if files.scheme() != "https" || url.origin() != files.origin() || !url.username().is_empty()
        || url.password().is_some() || url.query().is_some() || url.fragment().is_some()
        || !component.valid_filename(&file.name, minecraft, loader) || name != file.name || file.content_type != ContentType::Mod
        || !polyio::Checksum::sha256(digest).is_well_formed() || !polyio::Checksum::sha1(&file.sha1).is_well_formed()
        || !(1..=1024 * 1024 * 1024).contains(&file.size)
    {
        return Err(invalid("Invalid signed Badlion mod"));
    }
    Ok(digest.to_owned())
}

async fn regular_file(path: &Path) -> ContentResult<bool> {
    match tokio::fs::symlink_metadata(path).await {
        Ok(metadata) if metadata.is_file() => Ok(true),
        Ok(_) => Err(invalid("Badlion client cache entry must be a regular file")),
        Err(error) if error.kind() == ErrorKind::NotFound => Ok(false),
        Err(error) => Err(polyio::IOError::PathIOError { source: error, path: path.display().to_string() }.into()),
    }
}

pub(super) async fn repair_signed_mod_cache(
    ctx: &ContentCtx,
    component: ManagedJar,
    file: &ExternalFile,
    version: &str,
    loader: &str,
    progress: Option<&GroupedProgressSession>,
) -> ContentResult<()> {
    let Some(base) = super::release_catalog_url()? else { return Ok(()); };
    let digest = signed_mod_digest(&base, component, file, version, loader)?;
    let short = &file.sha1[..16];
    let destination = cache_file_path(ContentType::Mod, ProviderId::Local, "external", short, &file.name)?;
    let parent = destination.parent().ok_or_else(|| invalid("Invalid Badlion cache path"))?;
    let cache = oneclient_common::paths::packages_cache_dir()?;
    let _guard = REPAIR_LOCK.lock().await;
    let relative_parent = parent.strip_prefix(&cache).map_err(|_| invalid("Invalid Badlion cache path"))?;
    let mut existing = parent;
    loop {
        match tokio::fs::symlink_metadata(existing).await {
            Ok(_) => break,
            Err(error) if error.kind() == ErrorKind::NotFound && existing != cache => {
                existing = existing.parent().ok_or_else(|| invalid("Invalid parent for Badlion client cache"))?;
            }
            Err(error) if error.kind() == ErrorKind::NotFound => break,
            Err(error) => return Err(polyio::IOError::PathIOError { source: error, path: existing.display().to_string() }.into()),
        }
    }
    polyio::create_dir_all(&cache).await?;
    let root = polyio::canonicalize(&cache)?;
    if !polyio::canonicalize(existing)?.starts_with(&root) {
        return Err(invalid("Badlion client repair destination is outside the package cache"));
    }
    polyio::create_dir_all(root.join(relative_parent)).await?;
    if !polyio::canonicalize(parent)?.starts_with(root) {
        return Err(invalid("Badlion client repair destination is outside the package cache"));
    }

    let present = regular_file(&destination).await?;
    if !present || !file_matches(&destination, file, &digest).await? {
        let child = progress.map(|session| session.child(format!("Verifying and repairing {}", file.name), file.size, TaskCategory::Packages));
        if let Some(child) = &child { child.set_phase(TaskPhase::Downloading); }
        let staged = destination.with_extension(format!("{digest}.repair"));
        let result: ContentResult<()> = async {
            let staged_exists = regular_file(&staged).await?;
            if !staged_exists || !file_matches(&staged, file, &digest).await? {
                let client = ctx.net.without_redirects()?;
                oneclient_net::download_verified(
                    &client, &ctx.events, &file.url, &staged, Some(&polyio::Checksum::sha256(&digest)), file.size,
                    child.clone().map(oneclient_net::ResponseNotifyOptions::grouped),
                ).await?;
            }
            install_verified_repair(&staged, &destination, file, &digest).await?;
            Ok(())
        }.await;
        if let Some(child) = &child { child.finish(); }
        result?;
        tracing::info!(%version, file = %file.name, "verified replacement for managed Badlion mod installed");
    }
    let stored = relative_cache_path(&destination)?;
    let current = artifact_dao::get_artifact_by_hash(&ctx.db, &file.sha1).await?;
    if current.as_ref().is_none_or(|entry| entry.path != stored || entry.size_bytes != Some(file.size as i64)) {
        artifact_dao::insert_artifact(&ctx.db, &file.sha1, file.content_type as i64, &stored, &file.name, Some(file.size as i64)).await?;
    }
    Ok(())
}

async fn install_verified_repair(staged: &Path, destination: &Path, file: &ExternalFile, digest: &str) -> ContentResult<()> {
    if !regular_file(staged).await? || !file_matches(staged, file, digest).await? {
        return Err(invalid("Badlion repair download did not match the signed release"));
    }
    polyio::rename(staged, destination).await?;
    Ok(())
}

async fn file_matches(path: &Path, file: &ExternalFile, digest: &str) -> ContentResult<bool> {
    if polyio::stat(path).await?.len() != file.size {
        return Ok(false);
    }
    let (sha1, sha256) = polyio::sha1_and_sha256_file(path).await?;
    Ok(sha256 == digest && sha1.eq_ignore_ascii_case(&file.sha1))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn repair_source_is_pinned_to_the_release_origin_and_digest_path() {
        let root = Url::parse("https://release.example/badlion/").unwrap();
        let name = "Badlion-Client-26.2-fabric-0.1.57.jar";
        let digest = "a".repeat(64);
        let mut file = ExternalFile {
            name: name.into(),
            url: format!("https://release.example/badlion/files/{digest}/{name}"),
            sha1: "b".repeat(40),
            size: 15,
            content_type: ContentType::Mod,
        };
        assert_eq!(signed_mod_digest(&root, ManagedJar::Client, &file, "26.2", "fabric").unwrap(), digest);
        assert!(signed_mod_digest(&root, ManagedJar::Client, &file, "1.8.9", "ornithe").is_err());
        file.url = file.url.replace("release.example", "different.example");
        assert!(signed_mod_digest(&root, ManagedJar::Client, &file, "26.2", "fabric").is_err());
    }

    #[test]
    fn repair_selects_normalized_pack_ids_and_rejects_unmanaged_files() {
        let root = Url::parse("https://release.example/badlion/").unwrap();
        let name = "badlion-server-pack-font-fix+26.2.jar";
        let digest = "a".repeat(64);
        let file = ExternalFile {
            name: name.into(),
            url: format!("https://release.example/badlion/files/{digest}/{name}"),
            sha1: "b".repeat(40),
            size: 15,
            content_type: ContentType::Mod,
        };
        let bundle_entry = |id: &str| BundleFileKind::External { file: file.clone(), id: Some(id.into()), meta: None };
        let normalized = bundle_entry("ext:badlion-server-pack-font-fix");
        let (component, file) = ManagedJar::from_bundle(&normalized).unwrap();
        assert_eq!(signed_mod_digest(&root, component, file, "26.2", "fabric").unwrap(), digest);
        assert!(ManagedJar::from_bundle(&bundle_entry("ext:unmanaged")).is_none());
        assert!(matches!(ManagedJar::from_bundle(&bundle_entry("ext:badlion-client")), Some((ManagedJar::Client, _))));
    }

    #[tokio::test]
    async fn damaged_staging_file_preserves_the_existing_client() {
        let directory = std::env::temp_dir().join(format!("bac-client-repair-{}", uuid::Uuid::new_v4()));
        polyio::create_dir_all(&directory).await.unwrap();
        let staged = directory.join("client.repair");
        let active = directory.join("client.jar");
        tokio::fs::write(&active, b"old client").await.unwrap();
        tokio::fs::write(&staged, b"good replacement").await.unwrap();
        let digest = polyio::sha256_file(&staged).await.unwrap();
        let file = ExternalFile {
            name: "client.jar".into(),
            url: String::new(),
            sha1: polyio::sha1_file(&staged).await.unwrap(),
            size: 16,
            content_type: ContentType::Mod,
        };
        tokio::fs::write(&staged, b"evil replacement").await.unwrap();
        assert!(install_verified_repair(&staged, &active, &file, &digest).await.is_err());
        assert_eq!(tokio::fs::read(&active).await.unwrap(), b"old client");
        tokio::fs::write(&staged, b"good replacement").await.unwrap();
        install_verified_repair(&staged, &active, &file, &digest).await.unwrap();
        assert_eq!(tokio::fs::read(&active).await.unwrap(), b"good replacement");
    }
}
