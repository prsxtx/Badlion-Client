use std::collections::HashMap;
use std::sync::LazyLock;
use std::time::{Duration, Instant};

use oneclient_auth::{AuthService, MinecraftAccount};
use oneclient_net::RequestClient;
use reqwest::{Method, StatusCode, Url};
use serde::Deserialize;
use serde_json::{Value, json};
use sha1::{Digest, Sha1};
use tokio::sync::Mutex;
use uuid::Uuid;

use super::{AccountState, CachedAccount, ConfirmedAccount, endpoint};

const HTTP_TIMEOUT: Duration = Duration::from_secs(8);
const MAX_RESPONSE: usize = 64 * 1024;

#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BacBan {
    pub uuid: Uuid,
    pub name: String,
    pub created_at: i64,
    pub expires_at: i64,
}

#[derive(Clone, Debug, Deserialize)]
pub struct BacPage {
    pub bans: Vec<BacBan>,
    pub total: usize,
    pub page: usize,
}

pub async fn bac_bans(net: &RequestClient, page: usize) -> Result<BacPage, String> {
    let root = service_url(&endpoint()).map_err(|error| error.to_string())?;
    if oneclient_common::consent::blocks_url(root.as_str()) {
        return Err("Online services are disabled".into());
    }
    let client = net.without_redirects().map_err(|error| error.to_string())?;
    let response = request(&client, &root, Method::GET, &format!("v1/bac/bans?page={page}"), None, None)
        .await.map_err(|error| error.to_string())?;
    let data: BacPage = serde_json::from_value(response).map_err(|_| Failure::Protocol.to_string())?;
    if data.page != page || data.total > 20_000 || data.bans.len() > 100
        || data.bans.iter().any(|entry| entry.name.is_empty() || entry.name.len() > 16
            || !entry.name.bytes().all(|byte| byte.is_ascii_alphanumeric() || byte == b'_')
            || entry.created_at <= 0 || entry.expires_at <= entry.created_at) {
        return Err(Failure::Protocol.to_string());
    }
    Ok(data)
}

pub async fn bac_appeal(net: &RequestClient, account: &MinecraftAccount, message: &str) -> Result<Uuid, String> {
    #[derive(Deserialize)]
    #[serde(rename_all = "camelCase")]
    struct Receipt { case_id: Uuid }

    let response = service_request(net, account, Method::POST, "v1/bac/appeals", "").await?
        .timeout(HTTP_TIMEOUT).json(&json!({"message": message})).send().await
        .map_err(|error| error.without_url().to_string())?;
    if response.status() == StatusCode::CONFLICT {
        return Err("The account has no active ban or already submitted an appeal.".into());
    }
    if response.status() != StatusCode::CREATED {
        return Err("The BAC service could not accept the appeal.".into());
    }
    let mut response = response;
    let mut bytes = Vec::new();
    while let Some(chunk) = response.chunk().await.map_err(|_| Failure::Network.to_string())? {
        if bytes.len() + chunk.len() > 4096 {
            return Err(Failure::Protocol.to_string());
        }
        bytes.extend_from_slice(&chunk);
    }
    let receipt: Receipt = serde_json::from_slice(&bytes).map_err(|_| Failure::Protocol.to_string())?;
    Ok(receipt.case_id)
}

pub async fn bac_staff_code(net: &RequestClient, account: &MinecraftAccount) -> Result<(String, String), String> {
    if oneclient_common::consent::declined() || !account.is_microsoft() || account.needs_sign_in() {
        return Err("Sign in and enable online services to use the BAC dashboard.".into());
    }
    let root = service_url(&endpoint()).map_err(|error| error.to_string())?;
    let client = net.without_redirects().map_err(|error| error.to_string())?;
    let token = token_for(&client, &root, account).await.map_err(|error| error.to_string())?;
    let value = request(&client, &root, Method::POST, "v1/bac/staff-code", Some(json!({})), Some(&token))
        .await.map_err(|error| error.to_string())?;
    let code = value.get("code").and_then(Value::as_str)
        .filter(|code| url_token(code, 22)).ok_or_else(|| Failure::Protocol.to_string())?;
    let browser = root.join("v1/bac/staff/").map_err(|error| error.to_string())?;
    Ok((code.to_owned(), browser.into()))
}

pub async fn bac_device(net: &RequestClient, account: &MinecraftAccount, device: &str, cores: usize) -> Result<(), String> {
    let root = service_url(super::DEFAULT_ENDPOINT).map_err(|error| error.to_string())?;
    if service_url(&endpoint()).map_err(|error| error.to_string())? != root || oneclient_common::consent::declined()
        || !account.is_microsoft() || account.needs_sign_in() {
        return Err("The BAC preview requires a signed-in Minecraft account and the official BAC service.".into());
    }
    let client = net.without_redirects().map_err(|error| error.to_string())?;
    let token = token_for(&client, &root, account).await.map_err(|error| error.to_string())?;
    let result = request(&client, &root, Method::POST, "v1/bac/device-check", Some(json!({
        "device": device, "platform": "Windows", "architecture": "x86_64", "cores": cores,
    })), Some(&token)).await.map_err(|error| error.to_string())?;
    match (result.get("allowed").and_then(Value::as_bool), result.get("scope").and_then(Value::as_str)) {
        (Some(true), None) => Ok(()),
        (Some(false), Some("account" | "device")) => {
            let detail = if result.get("scope").and_then(Value::as_str) == Some("account") {
                "This Minecraft account has an active BAC ban."
            } else {
                "This Windows installation has an active BAC device ban."
            };
            Err(detail.into())
        }
        _ => Err(Failure::Protocol.to_string()),
    }
}

// This cache is memory-only. Neither Minecraft tokens nor service tokens are written to rank caches.
struct Session { token: String, expires: Instant }
static SESSIONS: LazyLock<Mutex<HashMap<(String, Uuid), Session>>> = LazyLock::new(Default::default);
struct Backoff { failures: u32, next: Instant, issue: String }
static BACKOFF: LazyLock<Mutex<HashMap<(String, Uuid), Backoff>>> = LazyLock::new(Default::default);
static AUTHORITY: LazyLock<std::sync::RwLock<HashMap<(String, Uuid), ConfirmedAccount>>> = LazyLock::new(Default::default);

/// Only live service responses enter this map; persisted rank display data is never consulted.
pub fn confirmed_account(id: Uuid) -> Option<ConfirmedAccount> {
    let base = service_url(&endpoint()).ok()?;
    // Development endpoints may display test ranks, but cannot grant launcher administration.
    if base != service_url(super::DEFAULT_ENDPOINT).ok()? { return None; }
    if oneclient_common::consent::blocks_url(base.as_str()) { return None; }
    AUTHORITY.read().ok()?.get(&(base.to_string(), id)).filter(|grant| grant.is_fresh()).cloned()
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AccountLookup {
    pub account: Uuid,
    pub cached: Option<CachedAccount>,
    pub confirmed: Option<ConfirmedAccount>,
    pub issue: Option<String>,
}

#[derive(Debug, thiserror::Error)]
enum Failure {
    #[error("Cosmetics service unavailable (HTTP {0})")]
    Http(u16),
    #[error("Cosmetics service connection failed")]
    Network,
    #[error("Invalid cosmetics service response")]
    Protocol,
    #[error("Cosmetics service needs the account-state update")]
    UpdateRequired,
    #[error("Minecraft identity could not be verified")]
    Identity,
    #[error("Another Minecraft sign-in is in progress; retry shortly")]
    Busy,
}

pub async fn reset_account(id: Uuid) {
    if let Ok(mut grants) = AUTHORITY.write() { grants.retain(|(_, account), _| *account != id); }
    SESSIONS.lock().await.retain(|(_, account), _| *account != id);
}

pub async fn lookup_account(auth: &AuthService, net: &RequestClient, id: Uuid, enabled: bool) -> AccountLookup {
    let mut view = AccountLookup { account: id, cached: read_cache(id).await, confirmed: None, issue: None };
    if !enabled { reset_account(id).await; view.issue = Some("Cosmetics service is disabled".into()); return view; }
    let base = match service_url(&endpoint()) {
        Ok(base) => base,
        Err(_) => { view.issue = Some("Invalid cosmetics service address".into()); return view; }
    };
    if oneclient_common::consent::blocks_url(base.as_str()) {
        view.issue = Some("Online services are disabled in privacy settings".into()); return view;
    }
    let key = (base.to_string(), id);
    if let Some(previous) = BACKOFF.lock().await.get(&key).filter(|entry| entry.next > Instant::now()) {
        view.issue = Some(previous.issue.clone()); return view;
    }
    let account = match auth.account_for_launch(id).await {
        Ok(account) if account.is_microsoft() && !account.needs_sign_in() && !account.access_token.is_empty() => account,
        _ => { reset_account(id).await; view.issue = Some("Sign in with Microsoft to verify this rank".into()); return view; }
    };
    // Cached display values can never grant authority and cannot cross UUIDs or renamed identities.
    if view.cached.as_ref().is_some_and(|cache| cache.state.validate(id, &account.username).is_err()) { view.cached = None; }
    let client = match net.without_redirects() {
        Ok(client) => client,
        Err(_) => { view.issue = Some(Failure::Network.to_string()); return view; }
    };
    match tokio::time::timeout(Duration::from_secs(50), account_state(&client, &base, &account)).await {
        Ok(Ok(state)) => {
            BACKOFF.lock().await.remove(&key);
            let cache = CachedAccount { state: state.clone(), saved_at: chrono::Utc::now().timestamp_millis() };
            write_cache(&cache).await;
            view.cached = Some(cache);
            let confirmed = ConfirmedAccount::new(state);
            if let Ok(mut grants) = AUTHORITY.write() { grants.insert(key.clone(), confirmed.clone()); }
            view.confirmed = Some(confirmed);
        }
        Ok(Err(error)) => view.issue = Some(error.to_string()),
        Err(_) => view.issue = Some("Cosmetics service timed out; last saved rank is unconfirmed".into()),
    }
    if let Some(issue) = view.issue.as_ref() {
        if let Ok(mut grants) = AUTHORITY.write() { grants.remove(&key); }
        let mut backoff = BACKOFF.lock().await;
        let failures = backoff.get(&key).map_or(1, |entry| entry.failures.saturating_add(1)).min(5);
        let seconds = (5u64 << failures).min(120);
        backoff.insert(key, Backoff { failures, next: Instant::now() + Duration::from_secs(seconds), issue: issue.clone() });
    }
    view
}

fn service_url(value: &str) -> Result<Url, Failure> {
    let mut root = Url::parse(value.trim()).map_err(|_| Failure::Protocol)?;
    let local = matches!(root.host_str(), Some("localhost" | "127.0.0.1" | "[::1]" | "::1"));
    if root.host_str().is_none() || !root.username().is_empty() || root.password().is_some()
        || root.query().is_some() || root.fragment().is_some()
        || !(root.scheme() == "https" || root.scheme() == "http" && local) {
        return Err(Failure::Protocol);
    }
    root.set_path(&format!("{}/", root.path().trim_end_matches('/')));
    Ok(root)
}

async fn account_state(net: &RequestClient, root: &Url, account: &MinecraftAccount) -> Result<AccountState, Failure> {
    for attempt in 0..2 {
        let token = token_for(net, root, account).await?;
        match request(net, root, Method::GET, "v1/account", None, Some(&token)).await {
            Ok(value) => {
                let state: AccountState = serde_json::from_value(value).map_err(|_| Failure::Protocol)?;
                state.validate(account.id, &account.username).map_err(|_| Failure::Identity)?;
                return Ok(state);
            }
            Err(Failure::Http(401)) if attempt == 0 => reset_account(account.id).await,
            Err(Failure::Http(404)) => return Err(Failure::UpdateRequired),
            Err(error) => return Err(error),
        }
    }
    Err(Failure::Identity)
}

/// The private sync API uses the same verified Minecraft session as rank lookup.
pub async fn private_sync_request(
    net: &RequestClient,
    account: &MinecraftAccount,
    method: Method,
    suffix: &str,
) -> Result<reqwest::RequestBuilder, String> {
    service_request(net, account, method, "v1/private-sync", suffix).await
}

pub async fn beta_client_request(
    net: &RequestClient,
    account: &MinecraftAccount,
    asset: &str,
) -> Result<reqwest::RequestBuilder, String> {
    Ok(service_request(net, account, Method::GET, "v1/beta-client", asset)
        .await?
        .timeout(Duration::from_secs(600)))
}

async fn service_request(
    net: &RequestClient,
    account: &MinecraftAccount,
    method: Method,
    route: &str,
    suffix: &str,
) -> Result<reqwest::RequestBuilder, String> {
    if oneclient_common::consent::declined() || !account.is_microsoft() || account.needs_sign_in() {
        return Err("Sign in and enable online services to use this feature".into());
    }
    let root = service_url(&endpoint()).map_err(|err| err.to_string())?;
    let net = net.without_redirects().map_err(|err| err.to_string())?;
    let token = token_for(&net, &root, account).await.map_err(|err| err.to_string())?;
    let mut url = root.join(route).map_err(|err| err.to_string())?;
    if !suffix.is_empty() {
        let mut segments = url.path_segments_mut().map_err(|()| "Invalid cloud endpoint".to_string())?;
        for segment in suffix.split('/') { segments.push(segment); }
    }
    Ok(net.http().request(method, url).bearer_auth(token).timeout(Duration::from_secs(60)))
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Challenge { challenge_id: String, server_id: String, expires_at: i64 }
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Proof { token: String, expires_at: i64 }

async fn token_for(net: &RequestClient, root: &Url, account: &MinecraftAccount) -> Result<String, Failure> {
    let key = (root.to_string(), account.id);
    let mut sessions = SESSIONS.lock().await;
    if let Some(session) = sessions.get(&key).filter(|s| s.expires > Instant::now() + Duration::from_secs(60)) {
        return Ok(session.token.clone());
    }
    // A shared OS lock covers challenge -> Mojang proof -> verification across launcher and game.
    let _guard = oneclient_auth::session_join_guard(account.id, Duration::from_secs(20)).await.map_err(|_| Failure::Busy)?;
    let challenge: Challenge = serde_json::from_value(request(net, root, Method::POST, "v1/auth/challenge",
        Some(json!({"uuid":account.id,"name":account.username})), None).await?).map_err(|_| Failure::Protocol)?;
    validate_challenge(&challenge)?;
    let joined = net.http().post("https://sessionserver.mojang.com/session/minecraft/join")
        .timeout(HTTP_TIMEOUT).json(&json!({"accessToken":account.access_token,
            "selectedProfile":account.id.simple().to_string(),"serverId":challenge.server_id}))
        .send().await.map_err(|_| Failure::Network)?;
    if joined.status() != StatusCode::NO_CONTENT { return Err(Failure::Identity); }
    let proof: Proof = serde_json::from_value(request(net, root, Method::POST, "v1/auth/verify",
        Some(json!({"challengeId":challenge.challenge_id})), None).await?).map_err(|_| Failure::Protocol)?;
    if !url_token(&proof.token, 43) { return Err(Failure::Protocol); }
    let ttl = proof.expires_at.saturating_sub(chrono::Utc::now().timestamp_millis());
    if !(60_000..=86_400_000).contains(&ttl) { return Err(Failure::Protocol); }
    sessions.insert(key, Session { token: proof.token.clone(), expires: Instant::now() + Duration::from_millis(ttl as u64) });
    Ok(proof.token)
}

fn url_token(value: &str, size: usize) -> bool {
    value.len() == size && value.bytes().all(|v| v.is_ascii_alphanumeric() || v == b'_' || v == b'-')
}

fn validate_challenge(challenge: &Challenge) -> Result<(), Failure> {
    if !url_token(&challenge.challenge_id, 32) { return Err(Failure::Protocol); }
    let expected = polyio::to_hex(&Sha1::digest(format!("adin-cosmetics:v1:{}", challenge.challenge_id).as_bytes()));
    let ttl = challenge.expires_at.saturating_sub(chrono::Utc::now().timestamp_millis());
    if challenge.server_id != expected || !(1..=120_000).contains(&ttl) { return Err(Failure::Identity); }
    Ok(())
}

async fn request(net: &RequestClient, root: &Url, method: Method, route: &str, body: Option<Value>, token: Option<&str>) -> Result<Value, Failure> {
    let url = root.join(route).map_err(|_| Failure::Protocol)?;
    let mut builder = net.http().request(method, url).timeout(HTTP_TIMEOUT).header("Accept", "application/json");
    if let Some(body) = body { builder = builder.json(&body); }
    if let Some(token) = token { builder = builder.bearer_auth(token); }
    let mut response = builder.send().await.map_err(|_| Failure::Network)?;
    if !response.status().is_success() { return Err(Failure::Http(response.status().as_u16())); }
    if response.content_length().is_some_and(|size| size > MAX_RESPONSE as u64) { return Err(Failure::Protocol); }
    let mut bytes = Vec::new();
    while let Some(chunk) = response.chunk().await.map_err(|_| Failure::Network)? {
        if bytes.len() + chunk.len() > MAX_RESPONSE { return Err(Failure::Protocol); }
        bytes.extend_from_slice(&chunk);
    }
    serde_json::from_slice(&bytes).map_err(|_| Failure::Protocol)
}

fn cache_file(id: Uuid) -> Option<std::path::PathBuf> {
    Some(oneclient_common::paths::config_dir().ok()?.join("titans-ranks").join(format!("{id}.json")))
}
async fn read_cache(id: Uuid) -> Option<CachedAccount> {
    let file = cache_file(id)?;
    if tokio::fs::metadata(&file).await.ok()?.len() > MAX_RESPONSE as u64 { return None; }
    let bytes = tokio::fs::read(file).await.ok()?;
    if bytes.len() > MAX_RESPONSE { return None; }
    let cache: CachedAccount = serde_json::from_slice(&bytes).ok()?;
    (cache.state.uuid == id && cache.saved_at > 0).then_some(cache)
}
async fn write_cache(cache: &CachedAccount) {
    let Some(file) = cache_file(cache.state.uuid) else { return };
    let temporary = file.with_extension(format!("{}.tmp", Uuid::new_v4()));
    let Ok(bytes) = serde_json::to_vec(cache) else { return };
    if let Some(parent) = file.parent() { if tokio::fs::create_dir_all(parent).await.is_err() { return; } }
    if tokio::fs::write(&temporary, bytes).await.is_ok() {
        if tokio::fs::rename(&temporary, &file).await.is_err() { let _ = tokio::fs::remove_file(temporary).await; }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn challenge_cannot_approve_an_unrelated_minecraft_login_hash() {
        let mut challenge = Challenge { challenge_id: "a".repeat(32), server_id: "b".repeat(40), expires_at: chrono::Utc::now().timestamp_millis() + 60_000 };
        assert!(validate_challenge(&challenge).is_err());
        challenge.server_id = polyio::to_hex(&Sha1::digest(format!("adin-cosmetics:v1:{}", challenge.challenge_id).as_bytes()));
        assert!(validate_challenge(&challenge).is_ok());
    }
    #[test]
    fn public_cleartext_credentials_and_redirect_urls_are_rejected() {
        for invalid in ["http://169.58.79.130", "https://user:secret@example.com", "https://example.com/?key=x", "file:///tmp/a", "https://example.com/#x"] {
            assert!(service_url(invalid).is_err());
        }
        assert!(service_url("https://169.58.79.130").is_ok());
        assert!(service_url("http://127.0.0.1:12345").is_ok());
    }
}
