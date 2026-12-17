use std::collections::HashSet;
use std::path::{Path, PathBuf};
use std::str::FromStr;

use base64::prelude::*;
use oneclient_common::domain::{ContentType, GameLoader};
use oneclient_common::paths;
use oneclient_db::dao::bundle as dao;
use oneclient_db::models::NewBundle;
use serde::Deserialize;
use url::Url;

use super::{Bundle, BundleFileKind, BundleManifest, polymrpack};
use crate::ctx::ContentCtx;
use crate::error::{ContentError, ContentResult};

pub(super) const ROW_PREFIX: &str = "badlion-signed/";
const MAX_CATALOG_BYTES: usize = 1024 * 1024;
const MAX_ARCHIVE_BYTES: u64 = 64 * 1024 * 1024;
const MAX_BUNDLES: usize = 256;

fn invalid(reason: impl Into<String>) -> ContentError {
    ContentError::InvalidData {
        reason: reason.into(),
    }
}

pub(super) struct Channel {
    endpoint: Url,
    public_key: &'static str,
}

pub fn configured() -> bool {
    option_env!("BADLION_MODS_ENDPOINT").is_some_and(|value| !value.trim().is_empty())
        || option_env!("BADLION_MODS_PUBKEY").is_some_and(|value| !value.trim().is_empty())
}

/// Public release assets share the configured, validated HTTPS catalog origin.
pub fn release_catalog_url() -> ContentResult<Option<Url>> { Ok(channel()?.map(|channel| channel.endpoint)) }

pub(super) fn channel() -> ContentResult<Option<Channel>> {
    if !configured() {
        return Ok(None);
    }
    let endpoint = option_env!("BADLION_MODS_ENDPOINT")
        .unwrap_or_default()
        .trim();
    let public_key = option_env!("BADLION_MODS_PUBKEY")
        .unwrap_or_default()
        .trim();
    let endpoint = Url::parse(endpoint)
        .map_err(|_| invalid("Set BADLION_MODS_ENDPOINT to the HTTPS URL of mods.json"))?;
    if endpoint.scheme() != "https"
        || endpoint.host_str().is_none()
        || !endpoint.username().is_empty()
        || endpoint.password().is_some()
        || endpoint.query().is_some()
        || endpoint.fragment().is_some()
    {
        return Err(invalid(
            "The Badlion mod channel needs an HTTPS URL without credentials",
        ));
    }
    decode_key(public_key)?;
    Ok(Some(Channel {
        endpoint,
        public_key,
    }))
}

#[derive(Debug, Deserialize)]
struct Envelope {
    payload: String,
    signature: String,
}

#[derive(Debug, Deserialize, PartialEq, Eq)]
pub(super) struct Catalog {
    channel: String,
    pub(super) revision: u64,
    bundles: Vec<Entry>,
}

#[derive(Debug, Deserialize, PartialEq, Eq)]
struct Entry {
    id: String,
    minecraft: String,
    loader: String,
    sha256: String,
    size: u64,
    mod_hashes: Vec<String>,
}

fn decode_key(key: &str) -> ContentResult<[u8; 32]> {
    BASE64_STANDARD
        .decode(key)
        .ok()
        .and_then(|key| key.try_into().ok())
        .ok_or_else(|| invalid("BADLION_MODS_PUBKEY must be a base64 Ed25519 public key"))
}

fn is_hex(value: &str, len: usize) -> bool {
    value.len() == len
        && value
            .bytes()
            .all(|c| c.is_ascii_digit() || matches!(c, b'a'..=b'f'))
}

fn verified_payload(bytes: &[u8], key: &str) -> ContentResult<String> {
    if bytes.len() > MAX_CATALOG_BYTES {
        return Err(invalid("Badlion mod catalog is too large"));
    }
    let envelope: Envelope = serde_json::from_slice(bytes)?;
    let signature = BASE64_STANDARD
        .decode(&envelope.signature)
        .map_err(|_| invalid("Invalid Badlion mod catalog signature encoding"))?;
    ring::signature::UnparsedPublicKey::new(&ring::signature::ED25519, decode_key(key)?)
        .verify(envelope.payload.as_bytes(), &signature)
        .map_err(|_| invalid("Badlion mod catalog signature verification failed"))?;
    Ok(envelope.payload)
}

/// Beta releases use the same Ed25519 release key as the stable mod catalog.
pub fn verified_beta_payload(bytes: &[u8]) -> ContentResult<String> {
    let key = option_env!("BADLION_MODS_PUBKEY").unwrap_or_default().trim();
    verified_payload(bytes, key)
}

fn verify(bytes: &[u8], key: &str) -> ContentResult<Catalog> {
    let catalog: Catalog = serde_json::from_str(&verified_payload(bytes, key)?)?;
    let mut ids = HashSet::new();
    if catalog.channel != "badlion-mods-v1"
        || catalog.revision == 0
        || catalog.bundles.is_empty()
        || catalog.bundles.len() > MAX_BUNDLES
        || catalog.bundles.iter().any(|entry| {
            entry.id.is_empty()
                || entry.id.len() > 120
                || !entry.id.bytes().all(|c| {
                    c.is_ascii_lowercase() || c.is_ascii_digit() || matches!(c, b'-' | b'_')
                })
                || !ids.insert(&entry.id)
                || entry.minecraft.is_empty()
                || entry.minecraft.len() > 24
                || !entry
                    .minecraft
                    .bytes()
                    .all(|c| c.is_ascii_digit() || c == b'.')
                || !matches!(entry.loader.as_str(), "fabric" | "ornithe")
                || !is_hex(&entry.sha256, 64)
                || !(1..=MAX_ARCHIVE_BYTES).contains(&entry.size)
                || entry.mod_hashes.iter().any(|hash| !is_hex(hash, 40))
        })
    {
        return Err(invalid("Invalid Badlion mod catalog"));
    }
    Ok(catalog)
}

impl Channel {
    pub(super) async fn installed(&self, ctx: &ContentCtx) -> ContentResult<Option<Catalog>> {
        dao::signed_catalog(&ctx.db, self.public_key)
            .await?
            .map(|bytes| verify(&bytes, self.public_key))
            .transpose()
    }

    pub(super) async fn fetch(&self, ctx: &ContentCtx) -> ContentResult<(Vec<u8>, Catalog)> {
        let net = ctx.net.without_redirects()?;
        let mut response = net
            .send(reqwest::Request::new(
                reqwest::Method::GET,
                self.endpoint.clone(),
            ))
            .await?;
        if !response.status().is_success() {
            return Err(invalid(format!(
                "Mod update feed returned HTTP {}",
                response.status()
            )));
        }
        let mut bytes = Vec::new();
        while let Some(chunk) = response
            .chunk()
            .await
            .map_err(oneclient_net::RequestError::from)?
        {
            if chunk.len() > MAX_CATALOG_BYTES - bytes.len() {
                return Err(invalid("Badlion mod catalog is too large"));
            }
            bytes.extend_from_slice(&chunk);
        }
        let catalog = verify(&bytes, self.public_key)?;
        Ok((bytes, catalog))
    }

    pub(super) async fn stage(
        &self,
        ctx: &ContentCtx,
        catalog: &Catalog,
    ) -> ContentResult<Vec<Staged>> {
        let net = ctx.net.without_redirects()?;
        let mut staged = Vec::new();
        let mut bundle_names = HashSet::new();
        for entry in &catalog.bundles {
            let path = entry.cache_path()?;
            if !entry.matches_file(&path).await {
                let url = self
                    .endpoint
                    .join(&format!("bundles/{}.mrpack", entry.sha256))?;
                let hash = polyio::Checksum::sha256(&entry.sha256);
                oneclient_net::download_verified(
                    &net,
                    &ctx.events,
                    url.as_str(),
                    &path,
                    Some(&hash),
                    entry.size,
                    None,
                )
                .await?;
            }
            if tokio::fs::metadata(&path).await?.len() != entry.size {
                return Err(invalid(format!(
                    "Badlion bundle {} has the wrong size",
                    entry.id
                )));
            }
            let mut manifest = polymrpack::read_manifest_from_archive(&path).await?;
            let loader = GameLoader::from_str(&entry.loader)
                .map_err(|_| invalid("Unknown loader in the Badlion mod catalog"))?;
            if entry.minecraft == "1.8.9"
                && loader == GameLoader::Ornithe
                && manifest.loader == GameLoader::Fabric
            {
                manifest.loader = loader;
            }
            let hashes: HashSet<_> = manifest
                .files
                .iter()
                .filter(|file| file.content_type() == ContentType::Mod)
                .map(|file| match &file.kind {
                    BundleFileKind::Managed { sha1, .. } => sha1.as_str(),
                    BundleFileKind::External { file, .. } => file.sha1.as_str(),
                })
                .collect();
            if manifest.mc_version != entry.minecraft
                || manifest.loader != loader
                || manifest.files.iter().any(|file| {
                    matches!(
                        &file.kind, BundleFileKind::External { file, .. }
                            if !Url::parse(&file.url).is_ok_and(|url| url.scheme() == "https")
                    )
                })
                || hashes != entry.mod_hashes.iter().map(String::as_str).collect()
                || !bundle_names.insert((entry.minecraft.clone(), loader, manifest.name.clone()))
            {
                return Err(invalid(format!(
                    "Badlion bundle {} does not match its catalog entry",
                    entry.id
                )));
            }
            let root = paths::data_dir()?;
            let relative_path = path
                .strip_prefix(root)
                .map_err(|_| invalid("Invalid bundle cache path"))?;
            staged.push(Staged {
                remote_path: entry.row_path(),
                file_name: format!("{}.mrpack", entry.id),
                sha256: entry.sha256.clone(),
                disk_path: relative_path.to_string_lossy().into_owned(),
                manifest,
            });
        }
        Ok(staged)
    }

    pub(super) async fn publish(
        &self,
        ctx: &ContentCtx,
        bytes: &[u8],
        staged: &[Staged],
    ) -> ContentResult<()> {
        let rows = staged.iter().map(|bundle| bundle.row()).collect();
        dao::publish_signed_catalog(&ctx.db, self.public_key, bytes, rows).await?;
        Ok(())
    }
}

impl Entry {
    fn row_path(&self) -> String {
        format!("{ROW_PREFIX}{}", self.id)
    }

    fn cache_path(&self) -> ContentResult<PathBuf> {
        Ok(paths::bundles_dir()?
            .join("badlion")
            .join(format!("{}.mrpack", self.sha256)))
    }

    async fn matches_file(&self, path: &Path) -> bool {
        tokio::fs::metadata(path)
            .await
            .is_ok_and(|meta| meta.len() == self.size)
            && polyio::sha256_file(path)
                .await
                .is_ok_and(|actual| actual == self.sha256)
    }
}

impl Catalog {
    fn mod_hashes(&self, version: &str, loader: GameLoader) -> Option<HashSet<String>> {
        let entries: Vec<_> = self
            .bundles
            .iter()
            .filter(|entry| entry.minecraft == version)
            .filter(|entry| GameLoader::from_str(&entry.loader).ok() == Some(loader))
            .collect();
        (!entries.is_empty()).then(|| {
            entries
                .into_iter()
                .flat_map(|entry| entry.mod_hashes.iter().cloned())
                .collect()
        })
    }

    pub(super) async fn verify_archive(&self, bundle: &Bundle) -> ContentResult<()> {
        let Some(entry) = self
            .bundles
            .iter()
            .find(|entry| entry.row_path() == bundle.remote_path)
        else {
            return Err(invalid("Bundle is absent from the signed Badlion catalog"));
        };
        if bundle.path != entry.cache_path()?
            || bundle.mc_version != entry.minecraft
            || GameLoader::from_str(&entry.loader).ok() != Some(bundle.loader)
            || !entry.matches_file(&bundle.path).await
        {
            return Err(invalid(format!(
                "Badlion bundle {} failed verification",
                entry.id
            )));
        }
        Ok(())
    }
}

pub async fn published_mod_hashes(
    ctx: &ContentCtx,
    version: &str,
    loader: GameLoader,
) -> ContentResult<Option<HashSet<String>>> {
    let Some(channel) = channel()? else {
        return Ok(None);
    };
    let catalog = channel.installed(ctx).await?.ok_or_else(|| {
        invalid("Connect to the Badlion update channel to download the first verified mod catalog")
    })?;
    catalog
        .mod_hashes(version, loader)
        .map(Some)
        .ok_or_else(|| {
            invalid(format!(
                "The Badlion mod catalog has no release for {version} ({loader})"
            ))
        })
}

pub(super) struct Staged {
    remote_path: String,
    file_name: String,
    sha256: String,
    disk_path: String,
    manifest: BundleManifest,
}

impl Staged {
    fn row(&self) -> NewBundle<'_> {
        NewBundle {
            remote_path: &self.remote_path,
            mc_version: &self.manifest.mc_version,
            mc_loader: self.manifest.loader as i64,
            file_name: &self.file_name,
            name: Some(&self.manifest.name),
            version_id: Some(&self.manifest.version_id),
            category: Some(&self.manifest.category),
            loader_version: Some(&self.manifest.loader_version),
            disk_path: &self.disk_path,
            hidden: false,
            etag: Some(&self.sha256),
            synced_at: None,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::HashMap;
    use std::sync::{Arc, RwLock};

    use crate::bundles::BundlesManager;
    use crate::packages::provider::PackageProviderRegistry;
    use oneclient_events::EventBus;
    use oneclient_net::{NetConfig, RequestClient};
    use ring::signature::{Ed25519KeyPair, KeyPair};
    use serde_json::json;
    use tokio::io::{AsyncBufReadExt, AsyncWriteExt, BufReader};

    async fn archive(path: &Path, version: u64, hashes: &[&str]) -> (String, Vec<u8>) {
        let file = tokio::fs::File::create(path).await.unwrap();
        let mut writer = async_zip::tokio::write::ZipFileWriter::with_tokio(file);
        let entry = async_zip::ZipEntryBuilder::new(
            "modrinth.index.json".to_owned().into(),
            async_zip::Compression::Stored,
        );
        let files: Vec<_> = hashes
            .iter()
            .enumerate()
            .map(|(id, hash)| {
                json!({
                    "path": format!("mods/fixture-{id}.jar"),
                    "hashes": { "sha1": hash },
                    "downloads": [format!("https://updates.example.test/fixture-{id}.jar")],
                    "fileSize": 123, "enabled": true, "id": format!("fixture-{id}"),
                })
            })
            .collect();
        let manifest = serde_json::to_vec(&json!({
            "category": "", "enabled": true, "versionId": version.to_string(),
            "name": "Fixture", "dependencies": { "minecraft": "1.21.1", "fabric-loader": "0.18.0" },
            "files": files,
        }))
        .unwrap();
        writer.write_entry_whole(entry, &manifest).await.unwrap();
        writer.close().await.unwrap();
        (
            polyio::sha256_file(path).await.unwrap(),
            tokio::fs::read(path).await.unwrap(),
        )
    }

    fn release(
        signer: &Ed25519KeyPair,
        revision: u64,
        sha256: &str,
        size: usize,
        hashes: &[&str],
    ) -> Vec<u8> {
        let payload = json!({
            "channel": "badlion-mods-v1", "revision": revision,
            "bundles": [{
                "id": "fixture", "minecraft": "1.21.1", "loader": "fabric",
                "sha256": sha256, "size": size, "mod_hashes": hashes,
            }],
        })
        .to_string();
        let signature = BASE64_STANDARD.encode(signer.sign(payload.as_bytes()).as_ref());
        serde_json::to_vec(&json!({ "payload": payload, "signature": signature })).unwrap()
    }

    #[tokio::test]
    async fn publishes_only_complete_signed_revisions_and_preserves_the_previous_install() {
        let root = polyio::testing::ScratchDir::new("signed-catalog");
        paths::set_launcher_dir(root.path().to_path_buf());
        let db = sqlx::SqlitePool::connect("sqlite::memory:").await.unwrap();
        sqlx::migrate!("../oneclient_db/migrations")
            .run(&db)
            .await
            .unwrap();
        let (events, _receiver) = EventBus::channel();
        let ctx = ContentCtx::new(
            db,
            RequestClient::new(NetConfig::default()).unwrap(),
            events,
            PackageProviderRegistry::new(),
        );
        let signer = Ed25519KeyPair::from_pkcs8(
            Ed25519KeyPair::generate_pkcs8(&ring::rand::SystemRandom::new())
                .unwrap()
                .as_ref(),
        )
        .unwrap();
        let public_key: &'static str = BASE64_STANDARD.encode(signer.public_key().as_ref()).leak();
        let first_hash = "1111111111111111111111111111111111111111";
        let second_hashes = [
            "2222222222222222222222222222222222222222",
            "3333333333333333333333333333333333333333",
        ];
        let (first_sha, first_zip) = archive(&root.join("first.mrpack"), 1, &[first_hash]).await;
        let (second_sha, second_zip) =
            archive(&root.join("second.mrpack"), 2, &second_hashes).await;
        let first = release(&signer, 1, &first_sha, first_zip.len(), &[first_hash]);
        let second = release(&signer, 2, &second_sha, second_zip.len(), &second_hashes);

        let first_path = format!("/bundles/{first_sha}.mrpack");
        let second_path = format!("/bundles/{second_sha}.mrpack");
        let responses = Arc::new(RwLock::new(HashMap::from([
            ("/mods.json".to_string(), first.clone()),
            (first_path, first_zip),
        ])));
        let listener = tokio::net::TcpListener::bind(("127.0.0.1", 0))
            .await
            .unwrap();
        let endpoint = Url::parse(&format!(
            "http://{}/mods.json",
            listener.local_addr().unwrap()
        ))
        .unwrap();
        let server_responses = Arc::clone(&responses);
        let server = tokio::spawn(async move {
            while let Ok((mut socket, _)) = listener.accept().await {
                let mut reader = BufReader::new(&mut socket);
                let mut request = String::new();
                reader.read_line(&mut request).await.unwrap();
                let mut header = String::new();
                while reader.read_line(&mut header).await.unwrap_or(0) > 0 && header != "\r\n" {
                    header.clear();
                }
                let body = request
                    .split_whitespace()
                    .nth(1)
                    .and_then(|path| server_responses.read().unwrap().get(path).cloned());
                let (status, body) =
                    body.map_or(("404 Not Found", Vec::new()), |body| ("200 OK", body));
                let header = format!(
                    "HTTP/1.1 {status}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                    body.len()
                );
                let _ = socket.write_all(header.as_bytes()).await;
                let _ = socket.write_all(&body).await;
            }
        });

        let manager = Arc::new(BundlesManager::new());
        let channel = || Channel {
            endpoint: endpoint.clone(),
            public_key,
        };
        assert!(manager.sync_signed(&ctx, channel()).await.unwrap());
        assert!(!manager.sync_signed(&ctx, channel()).await.unwrap());
        assert_eq!(
            channel().installed(&ctx).await.unwrap().unwrap().revision,
            1
        );

        let mut tampered: serde_json::Value = serde_json::from_slice(&second).unwrap();
        tampered["signature"] = json!(BASE64_STANDARD.encode([0u8; 64]));
        responses
            .write()
            .unwrap()
            .insert("/mods.json".into(), serde_json::to_vec(&tampered).unwrap());
        assert!(
            manager
                .sync_signed(&ctx, channel())
                .await
                .unwrap_err()
                .to_string()
                .contains("signature")
        );

        responses
            .write()
            .unwrap()
            .insert("/mods.json".into(), second);
        assert!(manager.sync_signed(&ctx, channel()).await.is_err());
        assert_eq!(
            channel().installed(&ctx).await.unwrap().unwrap().revision,
            1
        );
        assert_eq!(manager.catalog_revision(), 1);

        responses.write().unwrap().insert(second_path, second_zip);
        assert!(manager.sync_signed(&ctx, channel()).await.unwrap());
        let active = channel().installed(&ctx).await.unwrap().unwrap();
        assert_eq!(active.revision, 2);
        assert_eq!(
            active.mod_hashes("1.21.1", GameLoader::Fabric).unwrap(),
            second_hashes.map(str::to_string).into_iter().collect(),
        );
        let bundles = manager
            .list_for(&ctx, "1.21.1", GameLoader::Fabric)
            .await
            .unwrap();
        assert_eq!(bundles.len(), 1);
        assert_eq!(bundles[0].version_id, "2");
        active.verify_archive(&bundles[0]).await.unwrap();

        responses
            .write()
            .unwrap()
            .insert("/mods.json".into(), first);
        assert!(
            manager
                .sync_signed(&ctx, channel())
                .await
                .unwrap_err()
                .to_string()
                .contains("older")
        );
        assert_eq!(
            channel().installed(&ctx).await.unwrap().unwrap().revision,
            2
        );
        server.abort();
    }
}
