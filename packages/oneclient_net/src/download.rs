use std::hash::{DefaultHasher, Hash, Hasher};
use std::path::Path;
use std::sync::LazyLock;

use futures_util::StreamExt;
use oneclient_events::{EventBus, GroupedProgressChild, TaskPhase};
use polyio::{Checksum, ChecksumAlgorithm, ChecksumStream, normalize_hash};
use reqwest::{Method, StatusCode, header};
use tokio::io::AsyncWriteExt;
use tokio::sync::Mutex;

use crate::error::RequestError;
use crate::response::{ResponseExt, ResponseNotifyOptions, ResponseOptions};
use crate::service::RequestClient;

/// [`RequestClient::send`] only retries failures before the response headers
/// land this covers failures mid-body which would otherwise silently leave an
/// install incomplete
const MAX_DOWNLOAD_ATTEMPTS: u32 = 3;
static DESTINATIONS: LazyLock<[Mutex<()>; 128]> =
    LazyLock::new(|| std::array::from_fn(|_| Mutex::new(())));

/// Only errors meaning the bytes arrived wrong are retried a 404 bad URL or
/// full disk fails identically every time
fn worth_retrying(err: &RequestError) -> bool {
    matches!(
        err,
        RequestError::ReqwestError(_)
            | RequestError::HashMismatch { .. }
            | RequestError::IncompleteBody { .. }
    )
}

fn known_size(expected_size: u64, reported: Option<u64>) -> Option<u64> {
    if expected_size > 0 { Some(expected_size) } else { reported }
}

fn retry_delay(attempt: u32) -> std::time::Duration {
    std::time::Duration::from_millis(300 * u64::from(attempt))
}

/// Returns `false` when the file is missing or unreadable
pub async fn matches_on_disk(path: &Path, expected_sha1: &str) -> bool {
    if !path.is_file() {
        return false;
    }

    match polyio::sha1_file(path).await {
        Ok(actual) => normalize_hash(&actual) == normalize_hash(expected_sha1),
        Err(err) => {
            tracing::debug!("could not hash {}: {err}", path.display());
            false
        }
    }
}

/// `dest` is only created once the hash matches so a failed attempt leaves
/// nothing behind for a later `exists()` check to trip over
#[tracing::instrument(level = "debug", skip(client, events, notify), fields(%url))]
pub async fn download_verified(
    client: &RequestClient,
    events: &EventBus,
    url: &str,
    dest: &Path,
    expected: Option<&Checksum>,
    expected_size: u64,
    notify: Option<ResponseNotifyOptions>,
) -> Result<(), RequestError> {
    download_verified_with_delta(client,events,url,dest,expected,expected_size,notify,None).await
}

/// A delta is optional: absent/corrupt sources and unsupported ranges fall back to
/// the same resumable full download. Both paths hold the same destination lock.
#[allow(clippy::too_many_arguments)]
pub async fn download_verified_with_delta(
    client: &RequestClient, events: &EventBus, url: &str, dest: &Path,
    expected: Option<&Checksum>, expected_size: u64, notify: Option<ResponseNotifyOptions>,
    delta: Option<(&Path,&crate::DeltaPlan)>,
) -> Result<(), RequestError> {
    // Callers fanning out over thousands of files pre-create the tree so this
    // stat avoids a blocking-pool round trip per file
    if let Some(parent) = dest.parent()
        && !parent.is_dir()
    {
        polyio::create_dir_all(parent).await?;
    }

    // Needs a fixed id up front or each retry opens a new UI entry
    let notify = notify.map(ResponseNotifyOptions::pinned);
    let mut destination = DefaultHasher::new();
    dest.hash(&mut destination);
    let _guard = DESTINATIONS[destination.finish() as usize % DESTINATIONS.len()]
        .lock()
        .await;

    let mut attempt = 1;
    let lease = crate::download_queue::DownloadLease::new(url, expected_size);
    if let Some(((base,plan),expected)) = delta.zip(expected) {
        lease.checkpoint().await;
        match crate::delta::reconstruct(client,url,dest,expected,expected_size,base,plan,notify.as_ref(),&lease).await {
            Ok(()) => { if let Some(child) = notify.as_ref().and_then(ResponseNotifyOptions::child) { child.finish(); } return Ok(()); }
            Err(error) => { tracing::debug!(%error,"client delta unavailable; using verified full download"); lease.progress(0); }
        }
    }
    loop {
        lease.checkpoint().await;
        match download_attempt(
            client,
            events,
            url,
            dest,
            expected,
            expected_size,
            notify.as_ref(),
            &lease,
        )
        .await
        {
            Ok(()) => break,
            Err(err) if attempt < MAX_DOWNLOAD_ATTEMPTS && worth_retrying(&err) => {
                tracing::warn!(
                    attempt,
                    %url,
                    "download failed, retrying: {err}"
                );
                tokio::time::sleep(retry_delay(attempt)).await;
                attempt += 1;
            }
            Err(err) => return Err(err),
        }
    }

    if let Some(child) = notify.as_ref().and_then(ResponseNotifyOptions::child) {
        child.finish();
    }

    Ok(())
}

/// The progress child is shared across attempts and reports absolute byte
/// counts so a restarted attempt rewinds its bar rather than double-counting
#[allow(clippy::too_many_arguments)]
async fn download_attempt(
    client: &RequestClient,
    events: &EventBus,
    url: &str,
    dest: &Path,
    expected: Option<&Checksum>,
    expected_size: u64,
    notify: Option<&ResponseNotifyOptions>,
    lease: &crate::download_queue::DownloadLease,
) -> Result<(), RequestError> {
    let child = notify.and_then(ResponseNotifyOptions::child);
    if let Some(child) = child {
        child.set_phase(TaskPhase::Downloading);
    }
    if let Some(checksum) = expected.filter(|sum| sum.is_well_formed() && expected_size > 0) {
        return download_resumable(client, events, url, dest, checksum, expected_size, notify, lease)
            .await;
    }

    let request = reqwest::Request::new(Method::GET, url.parse()?);
    let response = client.send(request).await?;

    // Without this an error body is written to disk under the requested file's name
    let status = response.status();
    if !status.is_success() {
        let bytes = response.bytes().await?;
        return Err(RequestError::HttpStatus {
            status: status.as_u16(),
            url: url.to_string(),
            snippet: crate::error::body_snippet(&bytes),
        });
    }

    // Prefer the manifest size Content-Length is absent for compressed or chunked bodies
    let declared = known_size(expected_size, response.content_length());
    let total = declared.unwrap_or(0).max(1);

    let options = ResponseOptions {
        notify: notify.cloned().map(|n| n.progress_from(0, total)),
    };
    let stream = response.stream(options, events).await?;
    let stream = futures_util::StreamExt::then(stream, |item| async move { lease.checkpoint().await; item });

    let candidate = polyio::temp_sibling(dest);
    let mut hasher = expected.map(|expected| ChecksumStream::new(expected.algorithm));
    let mut received = 0u64;
    {
        let stream = futures_lite::StreamExt::map(stream, |item| {
            if let Ok(chunk) = &item {
                received += chunk.len() as u64;
                lease.progress(received);
                if let Some(hasher) = hasher.as_mut() {
                    hasher.update(chunk);
                }
            }
            item
        });
        let stream = std::pin::pin!(stream);
        // Writes to a scratch sibling and renames so `dest` is never truncated
        polyio::write_stream(&candidate, stream, Some(total)).await?;
    }

    if let Some(declared) = declared
        && received != declared
    {
        let _ = polyio::remove_file(&candidate).await;
        return Err(incomplete(dest, declared, received));
    }
    if let (Some(expected), Some(hasher)) = (expected, hasher) {
        if let Some(child) = child {
            child.set_phase(TaskPhase::Verifying);
        }

        let actual = hasher.finish();
        if !expected.matches(&actual) {
            let _ = polyio::remove_file(&candidate).await;
            return Err(RequestError::HashMismatch {
                source_desc: dest.display().to_string(),
                expected: format!("{} {}", expected.algorithm.name(), expected.hex),
                actual,
            });
        }
    }

    if let Err(err) = polyio::rename(&candidate, dest).await {
        let _ = polyio::remove_file(&candidate).await;
        return Err(err.into());
    }
    Ok(())
}

/// A partial belongs to a specific content identity, so a refreshed URL or
/// another mirror can resume it. Only the final digest can publish the file.
#[allow(clippy::too_many_arguments)]
async fn download_resumable(
    client: &RequestClient,
    events: &EventBus,
    url: &str,
    dest: &Path,
    expected: &Checksum,
    total: u64,
    notify: Option<&ResponseNotifyOptions>,
    lease: &crate::download_queue::DownloadLease,
) -> Result<(), RequestError> {
    let mut identity = ChecksumStream::new(ChecksumAlgorithm::Sha256);
    identity.update(dest.file_name().unwrap_or_default().as_encoded_bytes());
    identity.update(expected.hex.as_bytes());
    identity.update(&total.to_le_bytes());
    let partial = dest.with_file_name(format!(".badlion-{}.part", identity.finish()));
    let mut current = match tokio::fs::symlink_metadata(&partial).await {
        Ok(meta) if meta.is_file() && meta.len() <= total => meta.len(),
        Ok(_) => {
            polyio::remove_file(&partial).await?;
            0
        }
        Err(err) if err.kind() == std::io::ErrorKind::NotFound => 0,
        Err(err) => return Err(polyio::IOError::from(err).into()),
    };

    if current < total {
        let mut request = reqwest::Request::new(Method::GET, url.parse()?);
        request.headers_mut().insert(
            header::ACCEPT_ENCODING,
            header::HeaderValue::from_static("identity"),
        );
        if current > 0 {
            request
                .headers_mut()
                .insert(header::RANGE, format!("bytes={current}-").parse()?);
        }
        let response = client.send(request).await?;
        let status = response.status();
        if status == StatusCode::RANGE_NOT_SATISFIABLE && current > 0 {
            polyio::remove_file(&partial).await?;
            return Err(incomplete(dest, total, current));
        }
        if status == StatusCode::PARTIAL_CONTENT {
            let range = response
                .headers()
                .get(header::CONTENT_RANGE)
                .and_then(|value| value.to_str().ok());
            if current == 0 || !matching_range(range, current, total) {
                if current > 0 {
                    polyio::remove_file(&partial).await?;
                }
                return Err(incomplete(dest, total, current));
            }
        } else if status == StatusCode::OK {
            current = 0;
        } else {
            return Err(RequestError::HttpStatus {
                status: status.as_u16(),
                url: url.to_string(),
                snippet: crate::error::body_snippet(&response.bytes().await?),
            });
        }

        let mut output = tokio::fs::OpenOptions::new()
            .create(true)
            .write(true)
            .truncate(current == 0)
            .append(current != 0)
            .open(&partial)
            .await
            .map_err(polyio::IOError::from)?;
        let options = ResponseOptions {
            notify: notify.cloned().map(|n| n.progress_from(current, total)),
        };
        let mut stream = std::pin::pin!(response.stream(options, events).await?);
        let result = async {
            while let Some(chunk) = stream.next().await {
                lease.checkpoint().await;
                let chunk = chunk?;
                let end = current.saturating_add(chunk.len() as u64);
                if end > total {
                    return Err(incomplete(dest, total, end));
                }
                output
                    .write_all(&chunk)
                    .await
                    .map_err(polyio::IOError::from)?;
                current = end;
                lease.progress(current);
            }
            if current != total {
                return Err(incomplete(dest, total, current));
            }
            Ok(())
        }
        .await;
        output.flush().await.map_err(polyio::IOError::from)?;
        drop(output);
        if matches!(&result, Err(RequestError::IncompleteBody { actual, .. }) if *actual > total) {
            polyio::remove_file(&partial).await?;
        }
        result?;
    }

    if let Some(child) = notify.and_then(ResponseNotifyOptions::child) {
        child.set_progress(total, Some(total));
        child.set_phase(TaskPhase::Verifying);
    }
    let actual = match expected.algorithm {
        ChecksumAlgorithm::Sha1 => polyio::sha1_file(&partial).await?,
        ChecksumAlgorithm::Sha256 => polyio::sha256_file(&partial).await?,
    };
    if !expected.matches(&actual) {
        polyio::remove_file(&partial).await?;
        return Err(RequestError::HashMismatch {
            source_desc: dest.display().to_string(),
            expected: format!("{} {}", expected.algorithm.name(), expected.hex),
            actual,
        });
    }
    polyio::rename(&partial, dest).await?;
    Ok(())
}

fn matching_range(range: Option<&str>, start: u64, total: u64) -> bool {
    range.is_some_and(|value| value == format!("bytes {start}-{}/{total}", total - 1))
}

fn incomplete(path: &Path, expected: u64, actual: u64) -> RequestError {
    RequestError::IncompleteBody {
        source_desc: path.display().to_string(),
        expected,
        actual,
    }
}

#[tracing::instrument(level = "debug", skip(client, events, progress), fields(%url))]
pub async fn fetch_verified(
    client: &RequestClient,
    events: &EventBus,
    url: &str,
    expected_sha1: &str,
    progress: Option<GroupedProgressChild>,
) -> Result<Vec<u8>, RequestError> {
    let request = reqwest::Request::new(Method::GET, url.parse()?);
    let response = client.send(request).await?;

    let options = ResponseOptions {
        notify: progress.clone().map(ResponseNotifyOptions::grouped),
    };
    let stream = response.stream(options, events).await?;

    use futures_util::StreamExt;
    let mut stream = std::pin::pin!(stream);
    let mut bytes = Vec::new();
    while let Some(chunk) = stream.next().await {
        bytes.extend_from_slice(&chunk?);
    }

    if let Some(child) = &progress {
        child.set_phase(TaskPhase::Verifying);
    }

    let actual = polyio::sha1_bytes(&bytes);
    if normalize_hash(&actual) != normalize_hash(expected_sha1) {
        return Err(RequestError::HashMismatch {
            source_desc: url.to_string(),
            expected: expected_sha1.to_string(),
            actual,
        });
    }

    if let Some(child) = progress {
        child.finish();
    }

    Ok(bytes)
}

#[cfg(test)]
mod queue_integration_tests {
    use super::*;
    use tokio::{io::{AsyncReadExt, AsyncWriteExt}, net::TcpListener};
    use std::time::Duration;

    #[tokio::test]
    async fn pausing_a_real_http_download_keeps_it_unpublished_and_resume_verifies_all_bytes() {
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let url = format!("http://{}/queue-pause-fixture.jar", listener.local_addr().unwrap());
        let payload = vec![0x5a; 512 * 1024];
        let server_data = payload.clone();
        let server = tokio::spawn(async move {
            let (mut socket, _) = listener.accept().await.unwrap();
            let mut request = vec![0; 8192]; socket.read(&mut request).await.unwrap();
            socket.write_all(format!("HTTP/1.1 200 OK\r\nContent-Length: {}\r\nConnection: close\r\n\r\n", server_data.len()).as_bytes()).await.unwrap();
            for chunk in server_data.chunks(32 * 1024) {
                socket.write_all(chunk).await.unwrap(); socket.flush().await.unwrap();
                tokio::time::sleep(Duration::from_millis(40)).await;
            }
        });
        let scratch = polyio::testing::ScratchDir::new("http_queue_pause");
        tokio::fs::create_dir_all(scratch.path()).await.unwrap();
        let destination = scratch.join("result.jar"); let task_destination = destination.clone();
        let checksum = Checksum::sha1(polyio::sha1_bytes(&payload));
        let client = RequestClient::new(crate::NetConfig::default()).unwrap();
        let (events, _receiver) = EventBus::channel();
        let download = tokio::spawn(async move { download_verified(&client, &events, &url, &task_destination, Some(&checksum), 512 * 1024, None).await });
        let job = tokio::time::timeout(Duration::from_secs(3), async {
            loop {
                if let Some(job) = crate::download_queue::download_queue().into_iter().find(|job| job.name == "queue-pause-fixture.jar" && job.received >= 32 * 1024) { break job; }
                tokio::time::sleep(Duration::from_millis(5)).await;
            }
        }).await.unwrap();
        crate::download_queue::pause_download(job.id, true);
        tokio::time::sleep(Duration::from_millis(100)).await;
        let paused = crate::download_queue::download_queue().into_iter().find(|entry| entry.id == job.id).unwrap();
        tokio::time::sleep(Duration::from_millis(100)).await;
        let still_paused = crate::download_queue::download_queue().into_iter().find(|entry| entry.id == paused.id).unwrap();
        assert_eq!(paused.received, still_paused.received);
        assert!(!destination.exists(), "unverified partial data must not be published");
        crate::download_queue::pause_download(paused.id, false);
        tokio::time::timeout(Duration::from_secs(5), download).await.unwrap().unwrap().unwrap();
        server.await.unwrap();
        assert_eq!(tokio::fs::read(destination).await.unwrap(), payload);
        assert!(crate::download_queue::download_queue().iter().all(|entry| entry.id != paused.id));
    }
}
