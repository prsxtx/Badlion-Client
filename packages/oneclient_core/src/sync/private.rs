use std::{path::Path, sync::Arc};

use async_trait::async_trait;
use base64::{Engine, engine::general_purpose::URL_SAFE_NO_PAD};
use oneclient_auth::AuthService;
use oneclient_net::RequestClient;
use reqwest::{Method, RequestBuilder, Response, StatusCode};
use serde::de::DeserializeOwned;
use sha2::{Digest, Sha512};

use super::{SyncAccount, SyncError, SyncRecord, SyncStore, SyncUpload};
use crate::sharing::{ShareCode, SharingError};

const MAX_BYTES: u64 = 8 * 1024 * 1024;

pub struct PrivateSyncStore {
    auth: Arc<AuthService>,
    net: RequestClient,
}

fn unavailable(error: impl std::fmt::Display) -> SyncError {
    SyncError::Unavailable(error.to_string())
}

impl PrivateSyncStore {
    pub fn new(auth: Arc<AuthService>, net: RequestClient) -> Self {
        Self { auth, net }
    }

    async fn request(
        &self,
        account: &SyncAccount,
        method: Method,
        path: &str,
    ) -> Result<RequestBuilder, SyncError> {
        let player = self
            .auth
            .account_for_launch(account.id)
            .await
            .map_err(unavailable)?;
        if player.id != account.id || player.needs_sign_in() || !player.is_microsoft() {
            return Err(SyncError::NotSignedIn);
        }
        oneclient_polyplus::titans::private_sync_request(&self.net, &player, method, path)
            .await
            .map_err(unavailable)
    }

    async fn send_upload(
        &self,
        account: &SyncAccount,
        target: Option<(&ShareCode, u64)>,
        payload: &Path,
        upload: SyncUpload<'_>,
    ) -> Result<SyncRecord, SyncError> {
        if upload.meta.size > MAX_BYTES {
            return Err(SharingError::TooLarge {
                size: upload.meta.size,
                limit: MAX_BYTES,
            }
            .into());
        }
        let (method, path) =
            target.map_or((Method::POST, ""), |(id, _)| (Method::PUT, id.as_str()));
        let header = URL_SAFE_NO_PAD.encode(serde_json::to_vec(&serde_json::json!({
            "meta": upload.meta, "device": upload.device,
        }))?);
        let bytes = polyio::read(payload).await?;
        if bytes.len() as u64 != upload.meta.size {
            return Err(unavailable("Snapshot length changed"));
        }
        let mut request = self
            .request(account, method, path)
            .await?
            .header("content-type", "application/octet-stream")
            .header("x-badlion-sync", header)
            .body(bytes);
        if let Some((_, revision)) = target {
            request = request.header("if-match", format!("\"r{revision}\""));
        }
        read_json(request, target.map(|(id, _)| id)).await
    }
}

async fn send(request: RequestBuilder, id: Option<&ShareCode>) -> Result<Response, SyncError> {
    let response = request.send().await.map_err(unavailable)?;
    let status = response.status();
    if status.is_success() {
        return Ok(response);
    }
    match (status, id) {
        (StatusCode::UNAUTHORIZED, _) => Err(SyncError::NotSignedIn),
        (StatusCode::NOT_FOUND, Some(id)) => Err(SyncError::NotFound(id.clone())),
        (StatusCode::PRECONDITION_FAILED, Some(id)) => {
            let bytes = bounded(response, 8192).await?;
            let payload: serde_json::Value = serde_json::from_slice(&bytes)?;
            let revision = payload
                .get("revision")
                .and_then(serde_json::Value::as_u64)
                .unwrap_or(0);
            Err(SyncError::Conflict {
                id: id.clone(),
                revision,
            })
        }
        _ => Err(unavailable(format!(
            "Badlion cloud service returned HTTP {status}"
        ))),
    }
}

async fn bounded(mut response: Response, limit: u64) -> Result<Vec<u8>, SyncError> {
    if response
        .content_length()
        .is_some_and(|length| length > limit)
    {
        return Err(unavailable("Cloud response exceeds its size limit"));
    }
    let mut data = Vec::new();
    while let Some(chunk) = response.chunk().await.map_err(unavailable)? {
        if data.len() as u64 + chunk.len() as u64 > limit {
            return Err(unavailable("Cloud response exceeds its size limit"));
        }
        data.extend_from_slice(&chunk);
    }
    Ok(data)
}

async fn read_json<T: DeserializeOwned>(
    request: RequestBuilder,
    id: Option<&ShareCode>,
) -> Result<T, SyncError> {
    Ok(serde_json::from_slice(
        &bounded(send(request, id).await?, 64 * 1024).await?,
    )?)
}

#[async_trait]
impl SyncStore for PrivateSyncStore {
    fn name(&self) -> &'static str {
        "badlion"
    }

    async fn list(&self, account: &SyncAccount) -> Result<Vec<SyncRecord>, SyncError> {
        read_json(self.request(account, Method::GET, "").await?, None).await
    }

    async fn get(&self, account: &SyncAccount, id: &ShareCode) -> Result<SyncRecord, SyncError> {
        read_json(
            self.request(account, Method::GET, id.as_str()).await?,
            Some(id),
        )
        .await
    }

    async fn create(
        &self,
        account: &SyncAccount,
        payload: &Path,
        upload: SyncUpload<'_>,
    ) -> Result<SyncRecord, SyncError> {
        self.send_upload(account, None, payload, upload).await
    }

    async fn put(
        &self,
        account: &SyncAccount,
        id: &ShareCode,
        if_match: u64,
        payload: &Path,
        upload: SyncUpload<'_>,
    ) -> Result<SyncRecord, SyncError> {
        self.send_upload(account, Some((id, if_match)), payload, upload)
            .await
    }

    async fn download(
        &self,
        account: &SyncAccount,
        id: &ShareCode,
        dest: &Path,
    ) -> Result<SyncRecord, SyncError> {
        let record = self.get(account, id).await?;
        if record.deleted {
            return Err(SyncError::Deleted(id.clone()));
        }
        let response = send(
            self.request(account, Method::GET, &format!("{}/payload", id.as_str()))
                .await?,
            Some(id),
        )
        .await?;
        let bytes = bounded(response, MAX_BYTES).await?;
        if bytes.len() as u64 != record.meta.size
            || polyio::to_hex(&Sha512::digest(&bytes)) != record.meta.sha512
        {
            return Err(unavailable("Cloud snapshot changed while downloading"));
        }
        polyio::write_atomic(dest, bytes).await?;
        Ok(record)
    }

    async fn delete(
        &self,
        account: &SyncAccount,
        id: &ShareCode,
        if_match: Option<u64>,
    ) -> Result<(), SyncError> {
        let mut request = self.request(account, Method::DELETE, id.as_str()).await?;
        if let Some(revision) = if_match {
            request = request.header("if-match", format!("\"r{revision}\""));
        }
        send(request, Some(id)).await?;
        Ok(())
    }
}
