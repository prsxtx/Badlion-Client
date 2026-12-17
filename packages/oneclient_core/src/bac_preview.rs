use std::collections::{BTreeMap, HashSet};
use std::io::{Cursor, Read, Write};
use std::path::{Path, PathBuf};

use oneclient_content::bundles::{release_catalog_url, verified_release_payload};
use oneclient_events::{GroupedProgressSession, TaskCategory};
use oneclient_net::{RequestClient, ResponseNotifyOptions, download_verified};
use polyio::{Checksum, ChecksumAlgorithm, ChecksumStream};
use serde::{Deserialize, Serialize};
use url::Url;

use crate::{LauncherError, LauncherResult, LauncherState};

pub const VERSIONS: [&str; 7] = [
    "1.8.9", "1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3",
];
const MAX_FILE: u64 = 1024 * 1024 * 1024;
const MAX_BLOCK: u64 = 4 * 1024 * 1024;
const MAX_INDEX: usize = 64 * 1024;
static INSTALL: tokio::sync::Mutex<()> = tokio::sync::Mutex::const_new(());

#[derive(Debug, Clone, Deserialize)]
pub struct Catalog {
    channel: String,
    pub version: String,
    pub clients: Vec<Client>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Client {
    pub minecraft: String,
    client: String,
    client_sha256: String,
    dependencies: BTreeMap<String, String>,
    patch: Asset,
    profile: String,
    profile_sha256: String,
}

#[derive(Debug, Clone, Deserialize)]
struct Asset {
    url: Url,
    bytes: u64,
    sha256: String,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Installed {
    pub version: String,
    patch: String,
    directory: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Instance {
    minecraft: String,
    client: String,
    dependencies: BTreeMap<String, String>,
    base_url: Url,
    files: Vec<Dependency>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Dependency {
    path: String,
    downloads: Vec<Url>,
    file_size: u64,
    hashes: Hashes,
}

#[derive(Deserialize)]
struct Hashes {
    sha1: String,
    sha512: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Patch {
    format: u8,
    source_sha1: String,
    source_sha256: String,
    source_size: u64,
    target_sha256: String,
    target_size: u64,
    operations: Vec<Operation>,
}

#[derive(Deserialize)]
struct Operation {
    kind: OperationKind,
    offset: u64,
    length: u64,
    sha256: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "lowercase")]
enum OperationKind {
    Copy,
    Range,
}

fn invalid(message: impl Into<String>) -> LauncherError {
    LauncherError::BacPreview(message.into())
}

fn hex(text: &str, len: usize) -> bool {
    text.len() == len
        && text
            .bytes()
            .all(|byte| matches!(byte, b'0'..=b'9' | b'a'..=b'f'))
}

fn filename(text: &str) -> bool {
    text.len() <= 150
        && text
            .as_bytes()
            .first()
            .is_some_and(u8::is_ascii_alphanumeric)
        && !text.ends_with('.')
        && text
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'.' | b'+' | b'-' | b'_'))
}

fn https(url: &Url) -> bool {
    url.scheme() == "https"
        && url.host_str().is_some()
        && url.username().is_empty()
        && url.password().is_none()
        && url.fragment().is_none()
}

fn immutable(url: &Url, origin: &Url, digest: &str, name: &str) -> LauncherResult<()> {
    let expected = origin.join(&format!("files/{digest}/{name}"))?;
    if !hex(digest, 64) || !filename(name) || !https(url) || *url != expected {
        return Err(invalid("Invalid immutable BAC download URL."));
    }
    Ok(())
}

fn origin() -> LauncherResult<Url> {
    release_catalog_url()?.ok_or_else(|| invalid("The signed BAC channel is unavailable."))
}

fn root(minecraft: &str) -> LauncherResult<PathBuf> {
    if !VERSIONS.contains(&minecraft) {
        return Err(invalid("Unsupported BAC preview version."));
    }
    Ok(oneclient_common::paths::data_dir()?
        .join("bac-preview")
        .join(minecraft))
}

impl Installed {
    pub fn path(&self, minecraft: &str) -> LauncherResult<PathBuf> {
        uuid::Uuid::parse_str(&self.directory).map_err(|_| invalid("Invalid BAC directory."))?;
        if !filename(&self.directory) {
            return Err(invalid("Invalid BAC directory."));
        }
        Ok(root(minecraft)?.join(&self.directory))
    }

    pub fn matches(&self, client: &Client) -> bool {
        self.patch == client.patch.sha256
    }
}

pub async fn installed(minecraft: &str) -> LauncherResult<Option<Installed>> {
    let text = match tokio::fs::read(root(minecraft)?.join("current.json")).await {
        Ok(text) => text,
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => return Ok(None),
        Err(error) => return Err(error.into()),
    };
    let installed: Installed = serde_json::from_slice(&text)?;
    let path = installed.path(minecraft)?;
    Ok(
        (path.join("mods").is_dir() && path.join("config/badlion-bac-profiles").is_dir())
            .then_some(installed),
    )
}

pub async fn catalog(state: &LauncherState) -> LauncherResult<Catalog> {
    let (_, catalog) = fetch_catalog(state).await?;
    Ok(catalog)
}

async fn fetch_catalog(state: &LauncherState) -> LauncherResult<(Vec<u8>, Catalog)> {
    let origin = origin()?;
    let net = state.services.requester.without_redirects()?;
    let mut response = net
        .send(reqwest::Request::new(
            reqwest::Method::GET,
            origin.join("bac-preview.json")?,
        ))
        .await?
        .error_for_status()
        .map_err(oneclient_net::RequestError::from)?;
    let mut bytes = Vec::new();
    while let Some(chunk) = response
        .chunk()
        .await
        .map_err(oneclient_net::RequestError::from)?
    {
        if chunk.len() > MAX_INDEX - bytes.len() {
            return Err(invalid("The BAC preview index is too large."));
        }
        bytes.extend_from_slice(&chunk);
    }
    let catalog = parse_catalog(&bytes, &origin)?;
    Ok((bytes, catalog))
}

fn parse_catalog(bytes: &[u8], origin: &Url) -> LauncherResult<Catalog> {
    if bytes.len() > MAX_INDEX {
        return Err(invalid("The BAC preview index is too large."));
    }
    let mut catalog: Catalog = serde_json::from_str(&verified_release_payload(bytes)?)?;
    let mut seen = HashSet::new();
    if catalog.channel != "bac-preview" || !filename(&catalog.version) || catalog.clients.is_empty()
    {
        return Err(invalid("Invalid BAC preview index."));
    }
    for client in &catalog.clients {
        let version = &client.minecraft;
        if !VERSIONS.contains(&version.as_str())
            || !seen.insert(version)
            || !hex(&client.client_sha256, 64)
            || !hex(&client.profile_sha256, 64)
            || !filename(&client.client)
            || !client.client.ends_with(".jar")
            || !filename(&client.profile)
            || !client.profile.ends_with(".bac")
            || !(1..=16 * 1024 * 1024).contains(&client.patch.bytes)
        {
            return Err(invalid("Invalid BAC preview client."));
        }
        immutable(
            &client.patch.url,
            origin,
            &client.patch.sha256,
            &format!("Badlion-BAC-Preview-{version}-Client.zip"),
        )?;
    }
    catalog.clients.sort_by_key(|client| {
        VERSIONS
            .iter()
            .position(|version| *version == client.minecraft)
            .unwrap_or(VERSIONS.len())
    });
    Ok(catalog)
}

pub async fn install(state: &LauncherState, minecraft: &str) -> LauncherResult<Installed> {
    if !cfg!(all(windows, target_arch = "x86_64")) {
        return Err(invalid("The published BAC preview requires Windows x64."));
    }
    let _lock = INSTALL.lock().await;
    let (envelope, catalog) = fetch_catalog(state).await?;
    let client = catalog
        .clients
        .iter()
        .find(|client| client.minecraft == minecraft)
        .ok_or_else(|| invalid("This Minecraft version has no BAC preview."))?;
    if let Some(current) = installed(minecraft).await?
        && current.matches(client)
        && polyio::sha256_file(current.path(minecraft)?.join("mods").join(&client.client))
            .await
            .is_ok_and(|hash| hash == client.client_sha256)
    {
        return Ok(current);
    }
    let root = root(minecraft)?;
    let net = state.services.requester.without_redirects()?;
    let progress = GroupedProgressSession::start(
        &state.services.events,
        format!("Installing BAC preview {minecraft}"),
    );
    let result = install_client(
        state,
        &net,
        &progress,
        &root,
        client,
        catalog.version,
        envelope,
    )
    .await;
    progress.finish();
    result
}

async fn install_client(
    state: &LauncherState,
    net: &RequestClient,
    progress: &GroupedProgressSession,
    root: &Path,
    client: &Client,
    version: String,
    envelope: Vec<u8>,
) -> LauncherResult<Installed> {
    tokio::fs::create_dir_all(root).await?;
    let temporary = async_tempfile::TempDir::new_in(root)
        .await
        .map_err(|error| invalid(error.to_string()))?;
    let staging = temporary.dir_path();
    let archive = staging.join("patch.zip");
    let patch = &client.patch;
    download(
        state,
        net,
        progress,
        &patch.url,
        &archive,
        Checksum::sha256(&patch.sha256),
        patch.bytes,
    )
    .await?;
    let mut entries = BTreeMap::new();
    for (name, data) in polyio::read_zip_file_entries(&archive, |name| {
        matches!(name, "instance.json" | "plan.json" | "payload.bin")
            || name.starts_with("overrides/config/")
    })
    .await?
    {
        if entries.insert(name, data).is_some() {
            return Err(invalid("Duplicate file in the BAC package."));
        }
    }
    let mut entry = |name| {
        entries
            .remove(name)
            .ok_or_else(|| invalid("A required BAC package file is missing."))
    };
    let instance: Instance = serde_json::from_slice(&entry("instance.json")?)?;
    let plan: Patch = serde_json::from_slice(&entry("plan.json")?)?;
    let payload = entry("payload.bin")?;
    if instance.minecraft != client.minecraft
        || instance.client != client.client
        || instance.dependencies != client.dependencies
        || plan.target_sha256 != client.client_sha256
        || plan.format != 1
        || !hex(&plan.source_sha1, 40)
        || !(1..=MAX_FILE).contains(&plan.source_size)
        || !(1..=MAX_FILE).contains(&plan.target_size)
        || instance.files.len() > 160
        || plan.operations.len() > 4096
    {
        return Err(invalid(
            "The BAC package does not match the signed release.",
        ));
    }
    let base_name = instance
        .base_url
        .path_segments()
        .and_then(Iterator::last)
        .ok_or_else(|| invalid("Missing BAC base filename."))?;
    immutable(
        &instance.base_url,
        &origin()?,
        &plan.source_sha256,
        base_name,
    )?;
    let target = staging.join("instance");
    let mods = target.join("mods");
    tokio::fs::create_dir_all(&mods).await?;
    let base = download_base(
        state,
        net,
        progress,
        staging,
        &instance.base_url,
        base_name,
        &plan,
    )
    .await?;
    let output = mods.join(&client.client);
    let expected = plan.target_sha256.clone();
    let build_target = output.clone();
    tokio::task::spawn_blocking(move || reconstruct(&base, payload, &build_target, &plan))
        .await
        .map_err(|error| invalid(error.to_string()))??;
    if polyio::sha256_file(&output).await? != expected {
        return Err(invalid(
            "The reconstructed BAC Client has the wrong checksum.",
        ));
    }
    let mut files = HashSet::from([client.client.to_ascii_lowercase()]);
    let dependencies = state.services.requester.with_https_redirects()?;
    let previous = installed(&client.minecraft)
        .await?
        .and_then(|current| current.path(&client.minecraft).ok())
        .map(|path| path.join("mods"));
    for dependency in instance.files {
        let name = dependency
            .path
            .strip_prefix("mods/")
            .filter(|name| filename(name) && name.ends_with(".jar"))
            .ok_or_else(|| invalid("Invalid BAC dependency filename."))?;
        if !files.insert(name.to_ascii_lowercase())
            || !hex(&dependency.hashes.sha1, 40)
            || !hex(&dependency.hashes.sha512, 128)
        {
            return Err(invalid("Invalid or duplicate BAC dependency."));
        }
        let url = dependency
            .downloads
            .first()
            .ok_or_else(|| invalid("Missing BAC dependency download."))?;
        let file = mods.join(name);
        let cached = match oneclient_db::dao::artifact::get_artifact_by_hash(
            &state.services.db,
            &dependency.hashes.sha1,
        )
        .await?
        {
            Some(artifact) => {
                oneclient_content::packages::store::artifact_absolute_path(&artifact.path)?
            }
            None => package_cache(name, &dependency.hashes.sha1)?,
        };
        let prior = previous.as_ref().map(|directory| directory.join(name));
        if let Some(prior) = prior
            && matches_file(
                &prior,
                dependency.file_size,
                &dependency.hashes.sha512,
                true,
            )
            .await
        {
            tokio::fs::copy(prior, &file).await?;
        } else if matches_file(
            &cached,
            dependency.file_size,
            &dependency.hashes.sha512,
            true,
        )
        .await
        {
            tokio::fs::copy(cached, &file).await?;
        } else {
            download(
                state,
                &dependencies,
                progress,
                url,
                &file,
                Checksum::sha1(&dependency.hashes.sha1),
                dependency.file_size,
            )
            .await?;
        }
        if !matches_file(&file, dependency.file_size, &dependency.hashes.sha512, true).await {
            return Err(invalid(format!(
                "BAC dependency checksum failed for {name}."
            )));
        }
    }
    let profile = format!("config/badlion-bac-profiles/{}", client.profile);
    for (name, data) in entries {
        let relative = name.strip_prefix("overrides/").unwrap_or_default();
        if relative != profile
            && !matches!(
                relative,
                "config/badlion-anticheat.properties"
                    | "config/polyplus-mainmenu.json"
                    | "config/fabric_loader_dependencies.json"
            )
        {
            return Err(invalid("Unsupported BAC configuration file."));
        }
        polyio::write_atomic(target.join(relative), data).await?;
    }
    if polyio::sha256_file(target.join(&profile)).await? != client.profile_sha256
        || !target.join("config/badlion-anticheat.properties").is_file()
    {
        return Err(invalid(
            "The BAC start profile is incomplete or does not match the release.",
        ));
    }
    let installed = Installed {
        version,
        patch: client.patch.sha256.clone(),
        directory: uuid::Uuid::new_v4().to_string(),
    };
    tokio::fs::write(target.join("signed-index.json"), envelope).await?;
    tokio::fs::rename(archive, target.join("signed-patch.zip")).await?;
    tokio::fs::rename(target, root.join(&installed.directory)).await?;
    polyio::write_json_atomic(root.join("current.json"), &installed).await?;
    Ok(installed)
}

pub(crate) struct LaunchFiles {
    pub mods: PathBuf,
    pub loader_version: String,
}

pub fn game_directory(minecraft: &str) -> LauncherResult<PathBuf> {
    Ok(root(minecraft)?.join("game"))
}

pub(crate) async fn recovered_directory(minecraft: &str, started_at: &str) -> Option<PathBuf> {
    let path = game_directory(minecraft).ok()?;
    let marker = tokio::fs::read_to_string(path.join(".bac-session"))
        .await
        .ok()?;
    (marker == started_at).then_some(path)
}

pub(crate) async fn launch_files(minecraft: &str, game_dir: &Path) -> LauncherResult<LaunchFiles> {
    let installed = installed(minecraft)
        .await?
        .ok_or_else(|| invalid("Download the BAC preview first."))?;
    let directory = installed.path(minecraft)?;
    let mods = directory.join("mods");
    let catalog = parse_catalog(
        &tokio::fs::read(directory.join("signed-index.json")).await?,
        &origin()?,
    )?;
    let release = catalog
        .clients
        .iter()
        .find(|release| release.minecraft == minecraft && installed.matches(release))
        .ok_or_else(|| invalid("The installed BAC preview does not match the signed release."))?;
    let patch = directory.join("signed-patch.zip");
    if !matches_file(&patch, release.patch.bytes, &release.patch.sha256, false).await
        || polyio::sha256_file(mods.join(&release.client)).await? != release.client_sha256
    {
        return Err(invalid("The installed BAC preview is incomplete."));
    }
    let mut entries: BTreeMap<_, _> = polyio::read_zip_file_entries(&patch, |name| {
        name == "instance.json" || name.starts_with("overrides/config/")
    })
    .await?
    .into_iter()
    .collect();
    let instance: Instance = serde_json::from_slice(
        &entries
            .remove("instance.json")
            .ok_or_else(|| invalid("Missing signed BAC instance metadata."))?,
    )?;
    let mut expected = HashSet::from([release.client.clone()]);
    for dependency in instance.files {
        let name = dependency
            .path
            .strip_prefix("mods/")
            .filter(|name| filename(name))
            .ok_or_else(|| invalid("Invalid BAC dependency filename."))?;
        if !matches_file(
            &mods.join(name),
            dependency.file_size,
            &dependency.hashes.sha512,
            true,
        )
        .await
        {
            return Err(invalid(format!(
                "The installed BAC dependency {name} has been modified."
            )));
        }
        expected.insert(name.to_owned());
    }
    let mut files = tokio::fs::read_dir(&mods).await?;
    while let Some(file) = files.next_entry().await? {
        let name = file.file_name();
        if !file.file_type().await?.is_file() || !expected.remove(&*name.to_string_lossy()) {
            return Err(invalid("The BAC preview contains an unmanaged mod."));
        }
    }
    if !expected.is_empty() {
        return Err(invalid("The BAC preview is missing mods."));
    }
    let profile = format!("config/badlion-bac-profiles/{}", release.profile);
    let profile_data = entries
        .remove(&format!("overrides/{profile}"))
        .ok_or_else(|| invalid("The signed BAC start profile is missing."))?;
    let mut digest = ChecksumStream::new(ChecksumAlgorithm::Sha256);
    digest.update(&profile_data);
    if digest.finish() != release.profile_sha256 {
        return Err(invalid(
            "The installed BAC start profile has been modified.",
        ));
    }
    polyio::write_atomic(game_dir.join(profile), profile_data).await?;
    for name in [
        "config/badlion-anticheat.properties",
        "config/polyplus-mainmenu.json",
        "config/fabric_loader_dependencies.json",
    ] {
        let destination = game_dir.join(name);
        if name == "config/badlion-anticheat.properties" && destination.is_file() {
            continue;
        }
        if let Some(data) = entries.remove(&format!("overrides/{name}")) {
            polyio::write_atomic(destination, data).await?;
        }
    }
    Ok(LaunchFiles {
        mods,
        loader_version: release
            .dependencies
            .get(if minecraft == "1.8.9" {
                "ornithe"
            } else {
                "fabric-loader"
            })
            .filter(|version| filename(version))
            .ok_or_else(|| invalid("Missing BAC loader version."))?
            .clone(),
    })
}

pub(crate) async fn java(state: &LauncherState) -> LauncherResult<oneclient_java::JavaRuntime> {
    fn compatible(runtime: &oneclient_java::JavaRuntime) -> bool {
        runtime.major == 25
            && runtime.vendor == oneclient_java::JavaVendor::Oracle
            && matches!(runtime.os_arch.as_str(), "x86_64" | "amd64")
            && Path::new(&runtime.absolute_path).is_file()
    }
    for rescan in [false, true] {
        if rescan {
            state.java.rescan().await?;
        }
        for runtime in state
            .java
            .list_runtimes()
            .await?
            .into_iter()
            .filter(compatible)
        {
            let home = Path::new(&runtime.absolute_path)
                .parent()
                .and_then(Path::parent);
            if let Some(home) = home
                && let Ok(release) = tokio::fs::read_to_string(home.join("release")).await
                && release
                    .lines()
                    .any(|line| line == "JAVA_RUNTIME_VERSION=\"25+36-3489\"")
            {
                return Ok(runtime);
            }
        }
    }
    Err(invalid(
        "Install Oracle OpenJDK 25+36-3489 and add it in Launcher Settings → Java.",
    ))
}

#[cfg(all(windows, target_arch = "x86_64"))]
pub(crate) async fn verify_device(
    state: &LauncherState,
    account: &oneclient_auth::MinecraftAccount,
) -> LauncherResult<()> {
    use sha2::{Digest, Sha256};
    use windows_sys::Win32::System::Registry::{
        HKEY_LOCAL_MACHINE, RRF_RT_REG_SZ, RRF_SUBKEY_WOW6464KEY, RegGetValueW,
    };

    let subkey: Vec<u16> = "SOFTWARE\\Microsoft\\Cryptography\0"
        .encode_utf16()
        .collect();
    let name: Vec<u16> = "MachineGuid\0".encode_utf16().collect();
    let mut buffer = [0u16; 64];
    let mut bytes = std::mem::size_of_val(&buffer) as u32;
    // The string buffer and byte count remain valid until RegGetValueW returns.
    let result = unsafe {
        RegGetValueW(
            HKEY_LOCAL_MACHINE,
            subkey.as_ptr(),
            name.as_ptr(),
            RRF_RT_REG_SZ | RRF_SUBKEY_WOW6464KEY,
            std::ptr::null_mut(),
            buffer.as_mut_ptr().cast(),
            &mut bytes,
        )
    };
    if result != 0 || bytes % 2 != 0 || bytes < 4 || bytes as usize > std::mem::size_of_val(&buffer)
    {
        return Err(invalid(
            "BAC could not read the Windows installation identity.",
        ));
    }
    let guid = String::from_utf16(&buffer[..bytes as usize / 2 - 1])
        .ok()
        .and_then(|value| uuid::Uuid::parse_str(&value).ok())
        .filter(|guid| !guid.is_nil())
        .ok_or_else(|| invalid("BAC could not read the Windows installation identity."))?;
    let mut fingerprint = Sha256::new();
    fingerprint.update(b"Badlion/BAC/WindowsInstallation/v1\0");
    fingerprint.update(guid.as_bytes());
    let fingerprint: String = fingerprint
        .finalize()
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect();
    let cores = std::thread::available_parallelism().map_or(1, |count| count.get().min(1024));
    oneclient_polyplus::titans::bac_device(&state.services.requester, account, &fingerprint, cores)
        .await
        .map_err(invalid)
}

#[cfg(not(all(windows, target_arch = "x86_64")))]
pub(crate) async fn verify_device(
    _: &LauncherState,
    _: &oneclient_auth::MinecraftAccount,
) -> LauncherResult<()> {
    Err(invalid("The published BAC preview requires Windows x64."))
}

fn package_cache(name: &str, sha1: &str) -> LauncherResult<PathBuf> {
    use oneclient_common::domain::{ContentType, ProviderId};
    Ok(oneclient_content::packages::store::cache_file_path(
        ContentType::Mod,
        ProviderId::Local,
        "external",
        &sha1[..16],
        name,
    )?)
}

async fn matches_file(path: &Path, size: u64, hash: &str, sha512: bool) -> bool {
    if !tokio::fs::symlink_metadata(path)
        .await
        .is_ok_and(|metadata| metadata.is_file() && metadata.len() == size)
    {
        return false;
    }
    let actual = if sha512 {
        polyio::sha512_file(path).await
    } else {
        polyio::sha256_file(path).await
    };
    actual.is_ok_and(|actual| actual == hash)
}

async fn download_base(
    state: &LauncherState,
    net: &RequestClient,
    progress: &GroupedProgressSession,
    staging: &Path,
    url: &Url,
    name: &str,
    plan: &Patch,
) -> LauncherResult<PathBuf> {
    let cache = package_cache(name, &plan.source_sha1)?;
    if matches_file(&cache, plan.source_size, &plan.source_sha256, false).await {
        return Ok(cache);
    }
    let path = staging.join("base.jar");
    download(
        state,
        net,
        progress,
        url,
        &path,
        Checksum::sha256(&plan.source_sha256),
        plan.source_size,
    )
    .await?;
    Ok(path)
}

async fn download(
    state: &LauncherState,
    net: &RequestClient,
    progress: &GroupedProgressSession,
    url: &Url,
    path: &Path,
    checksum: Checksum,
    size: u64,
) -> LauncherResult<()> {
    if !https(url) || !(1..=MAX_FILE).contains(&size) {
        return Err(invalid("Invalid BAC download."));
    }
    let task = progress.child(
        format!(
            "Downloading {}",
            path.file_name().unwrap_or_default().to_string_lossy()
        ),
        size,
        TaskCategory::Packages,
    );
    let result = download_verified(
        net,
        &state.services.events,
        url.as_str(),
        path,
        Some(&checksum),
        size,
        Some(ResponseNotifyOptions::grouped(task.clone())),
    )
    .await;
    task.finish();
    Ok(result?)
}

fn reconstruct(base: &Path, payload: Vec<u8>, output: &Path, plan: &Patch) -> LauncherResult<()> {
    use std::io::{Seek, SeekFrom};
    let mut base = std::fs::File::open(base)?;
    let mut payload = Cursor::new(payload);
    let mut output = std::fs::File::create_new(output)?;
    let mut total = 0;
    let mut block = vec![0; MAX_BLOCK as usize];
    for op in &plan.operations {
        if !(1..=MAX_BLOCK).contains(&op.length) || total + op.length > plan.target_size {
            return Err(invalid("BAC patch block exceeds the target."));
        }
        let data = &mut block[..op.length as usize];
        match op.kind {
            OperationKind::Copy => {
                if op.offset > plan.source_size || op.length > plan.source_size - op.offset {
                    return Err(invalid("BAC patch block exceeds the base file."));
                }
                base.seek(SeekFrom::Start(op.offset))?;
                base.read_exact(data)?;
            }
            OperationKind::Range => payload.read_exact(data)?,
        }
        let mut digest = ChecksumStream::new(ChecksumAlgorithm::Sha256);
        digest.update(data);
        if digest.finish() != op.sha256 {
            return Err(invalid("A BAC patch block failed verification."));
        }
        output.write_all(data)?;
        total += op.length;
    }
    if total != plan.target_size || payload.position() != payload.get_ref().len() as u64 {
        return Err(invalid("The BAC patch has the wrong length."));
    }
    Ok(())
}

#[cfg(all(test, windows, target_arch = "x86_64"))]
mod tests {
    use super::*;

    #[tokio::test]
    #[ignore = "requires the signed public BAC channel and reviewed base JARs"]
    async fn published_preview_installs_and_reuses_all_seven_packages() {
        let fixtures = PathBuf::from(std::env::var_os("BADLION_PREVIEW_TEST_FIXTURES").unwrap());
        let bases = PathBuf::from(std::env::var_os("BADLION_PREVIEW_TEST_BASES").unwrap());
        let parent = PathBuf::from(std::env::var_os("BADLION_PREVIEW_TEST_OUTPUT").unwrap());
        let scratch = async_tempfile::TempDir::new_in(parent.as_path())
            .await
            .unwrap();
        oneclient_common::paths::set_launcher_dir(scratch.dir_path().to_path_buf());
        let (events, _receiver) = oneclient_events::EventBus::channel();
        let state = LauncherState::new(events).await.unwrap();
        let catalog = catalog(&state).await.unwrap();
        assert_eq!(catalog.clients.len(), VERSIONS.len());

        for release in catalog.clients {
            let minecraft = &release.minecraft;
            let archive = fixtures.join(format!("Badlion-BAC-Preview-{minecraft}-Client.zip"));
            let entries: BTreeMap<_, _> = polyio::read_zip_file_entries(&archive, |name| {
                matches!(name, "instance.json" | "plan.json")
            })
            .await
            .unwrap()
            .into_iter()
            .collect();
            let instance: Instance = serde_json::from_slice(&entries["instance.json"]).unwrap();
            let patch: Patch = serde_json::from_slice(&entries["plan.json"]).unwrap();
            let basename = instance.base_url.path_segments().unwrap().last().unwrap();
            let base_cache = package_cache(basename, &patch.source_sha1).unwrap();
            tokio::fs::create_dir_all(base_cache.parent().unwrap())
                .await
                .unwrap();
            tokio::fs::hard_link(bases.join(basename), &base_cache)
                .await
                .unwrap();
            for file in &instance.files {
                let name = file.path.strip_prefix("mods/").unwrap();
                let cache = package_cache(name, &file.hashes.sha1).unwrap();
                tokio::fs::create_dir_all(cache.parent().unwrap())
                    .await
                    .unwrap();
                if !cache.is_file() {
                    tokio::fs::hard_link(
                        fixtures
                            .join("install-verification")
                            .join(minecraft)
                            .join(&file.path),
                        cache,
                    )
                    .await
                    .unwrap();
                }
            }

            let result = install(&state, minecraft).await.unwrap();
            assert!(result.matches(&release));
            let repeated = install(&state, minecraft).await.unwrap();
            assert_eq!(repeated.directory, result.directory);
            let game_dir = game_directory(minecraft).unwrap();
            let files = launch_files(minecraft, &game_dir).await.unwrap();
            assert!(files.mods.join(&release.client).is_file());
            assert!(
                game_dir
                    .join("config/badlion-anticheat.properties")
                    .is_file()
            );
            let loader = if minecraft == "1.8.9" {
                oneclient_common::domain::GameLoader::Ornithe
            } else {
                oneclient_common::domain::GameLoader::Fabric
            };
            let preflight = crate::game::preflight::inspect_before_launch(
                &files.mods,
                minecraft,
                loader,
                Some(&files.loader_version),
                Some(25),
                Some(&game_dir.join("config/fabric_loader_dependencies.json")),
            )
            .await;
            assert_eq!(preflight.checked_jars, instance.files.len() + 1);
            assert!(preflight.errors.is_empty(), "{minecraft}: {:?}", preflight.errors);
            if minecraft == "26.3" {
                let options = game_dir.join("options.txt");
                tokio::fs::write(&options, b"fov:0.71").await.unwrap();
                let mut previous = repeated.clone();
                previous.patch = "0".repeat(64);
                polyio::write_json_atomic(root(minecraft).unwrap().join("current.json"), &previous)
                    .await
                    .unwrap();
                let update = install(&state, minecraft).await.unwrap();
                assert_ne!(update.directory, previous.directory);
                assert!(update.matches(&release));
                assert_eq!(tokio::fs::read(options).await.unwrap(), b"fov:0.71");
                let updated = launch_files(minecraft, &game_dir).await.unwrap();
                tokio::fs::write(updated.mods.join("foreign.jar"), b"unmanaged")
                    .await
                    .unwrap();
                assert!(launch_files(minecraft, &game_dir).await.is_err());
            }
            println!("Verified native preview installation for {minecraft}");
        }
    }
}
