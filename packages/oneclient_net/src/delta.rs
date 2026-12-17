//! Optional raw-byte reuse. The signed release's full checksum remains authoritative.
use std::{io::SeekFrom, path::Path};
use polyio::{Checksum, ChecksumAlgorithm, ChecksumStream};
use serde::Deserialize;
use tokio::io::{AsyncReadExt, AsyncSeekExt, AsyncWriteExt};
use crate::{RequestClient, RequestError, ResponseNotifyOptions};
use crate::download_queue::DownloadLease;

const MAX_FILE: u64 = 1024 * 1024 * 1024;
const MAX_PLAN: usize = 8 * 1024 * 1024;
const MAX_BLOCK: u64 = 4 * 1024 * 1024;

#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DeltaPlan {
    format: u32, source_sha1: String, source_sha256: String, source_size: u64,
    target_sha1: String, target_sha256: String, target_size: u64, operations: Vec<Operation>,
}
#[derive(Clone, Debug, Deserialize)]
struct Operation { kind: String, offset: u64, length: u64, sha256: String }
fn hex(value: &str, len: usize) -> bool { value.len() == len && value.bytes().all(|v| v.is_ascii_digit() || matches!(v,b'a'..=b'f')) }
fn invalid(message: &str) -> RequestError { io(std::io::Error::new(std::io::ErrorKind::InvalidData, message)) }
fn io(error: std::io::Error) -> RequestError { RequestError::IOError(error.into()) }
fn block_sha256(bytes: &[u8]) -> String { let mut hash = ChecksumStream::new(ChecksumAlgorithm::Sha256); hash.update(bytes); hash.finish() }

impl DeltaPlan {
    pub fn source_sha1(&self) -> &str { &self.source_sha1 }
    fn validate(&self, url: &url::Url, expected: &Checksum, size: u64) -> bool {
        let parts: Vec<_> = url.path_segments().map(Iterator::collect).unwrap_or_default();
        if self.format != 1 || self.target_size != size || !(1..=MAX_FILE).contains(&size)
            || !(1..=MAX_FILE).contains(&self.source_size) || self.operations.len() > 65536
            || !hex(&self.source_sha1,40) || !hex(&self.source_sha256,64) || !hex(&self.target_sha1,40) || !hex(&self.target_sha256,64)
            || !expected.is_well_formed() || !expected.matches(match expected.algorithm { ChecksumAlgorithm::Sha1 => &self.target_sha1, ChecksumAlgorithm::Sha256 => &self.target_sha256 })
            || parts.len() < 3 || parts[parts.len()-3] != "files" || parts[parts.len()-2] != self.target_sha256
            || !parts.last().is_some_and(|name| name.starts_with("Badlion-Client-") && name.ends_with(".jar")) { return false; }
        let mut total = 0u64; let mut reused = 0u64;
        for operation in &self.operations {
            if !(1..=MAX_BLOCK).contains(&operation.length) || !hex(&operation.sha256,64) { return false; }
            match operation.kind.as_str() {
                "copy" => { if operation.offset.checked_add(operation.length).is_none_or(|end| end > self.source_size) { return false; } reused += operation.length; }
                "range" => { if operation.offset != total { return false; } }
                _ => return false,
            }
            total += operation.length;
            if total > size { return false; }
        }
        total == size && reused >= size / 10
    }
}

/// A bounded sidecar on the exact artifact origin. Missing plans simply use full downloads.
pub async fn fetch_delta_plan(client: &RequestClient, url: &str, expected: &Checksum, size: u64) -> Option<DeltaPlan> {
    let url = url::Url::parse(url).ok()?;
    if url.scheme() != "https" || url.query().is_some() || url.fragment().is_some() || !url.username().is_empty() || url.password().is_some()
        || !url.path_segments()?.next_back()?.starts_with("Badlion-Client-") { return None; }
    let mut sidecar = url.clone(); sidecar.set_path(&format!("{}.delta.json",url.path()));
    let client = client.without_redirects().ok()?;
    let mut response = client.send(reqwest::Request::new(reqwest::Method::GET,sidecar)).await.ok()?;
    if response.status() != reqwest::StatusCode::OK { return None; }
    let mut bytes = Vec::new();
    while let Some(chunk) = response.chunk().await.ok()? { if chunk.len() > MAX_PLAN - bytes.len() { return None; } bytes.extend_from_slice(&chunk); }
    let plan: DeltaPlan = serde_json::from_slice(&bytes).ok()?;
    plan.validate(&url,expected,size).then_some(plan)
}

struct Scratch(std::path::PathBuf);
impl Drop for Scratch { fn drop(&mut self) { let _ = std::fs::remove_file(&self.0); } }

pub(crate) async fn reconstruct(client: &RequestClient, url: &str, dest: &Path, expected: &Checksum, size: u64,
    base: &Path, plan: &DeltaPlan, notify: Option<&ResponseNotifyOptions>, lease: &DownloadLease) -> Result<(), RequestError> {
    let url = url::Url::parse(url)?;
    if !plan.validate(&url,expected,size) || base == dest { return Err(invalid("Invalid delta plan or source")); }
    let mut source = tokio::fs::File::open(base).await.map_err(io)?;
    if source.metadata().await.map_err(io)?.len() != plan.source_size || polyio::sha256_file(base).await? != plan.source_sha256 {
        return Err(invalid("Cached delta source differs from the published baseline"));
    }
    let scratch_path = dest.with_file_name(format!(".badlion-delta-{}.tmp",uuid::Uuid::new_v4()));
    let created = tokio::fs::File::create_new(&scratch_path).await.map_err(io)?;
    let scratch = Scratch(scratch_path);
    let mut output = created;
    if let Some(child) = notify.and_then(ResponseNotifyOptions::child) { child.set_phase(oneclient_events::TaskPhase::Downloading); }
    let net = client.without_redirects()?;
    let mut sha1 = ChecksumStream::new(ChecksumAlgorithm::Sha1);
    let mut sha256 = ChecksumStream::new(ChecksumAlgorithm::Sha256);
    let mut total = 0u64; let mut network = 0u64;
    for operation in &plan.operations {
        lease.checkpoint().await;
        let mut block = Vec::with_capacity(operation.length as usize);
        if operation.kind == "copy" {
            source.seek(SeekFrom::Start(operation.offset)).await.map_err(io)?;
            block.resize(operation.length as usize,0); source.read_exact(&mut block).await.map_err(io)?;
        } else {
            let end = operation.offset + operation.length - 1;
            let mut request = reqwest::Request::new(reqwest::Method::GET,url.clone());
            request.headers_mut().insert(reqwest::header::RANGE, format!("bytes={}-{}",operation.offset,end).parse()?);
            request.headers_mut().insert(reqwest::header::ACCEPT_ENCODING,reqwest::header::HeaderValue::from_static("identity"));
            let mut response = net.send(request).await?;
            let range = format!("bytes {}-{}/{}",operation.offset,end,size);
            if response.status() != reqwest::StatusCode::PARTIAL_CONTENT || response.headers().get(reqwest::header::CONTENT_RANGE).and_then(|v|v.to_str().ok()) != Some(range.as_str()) {
                return Err(invalid("Server does not support exact delta ranges"));
            }
            while let Some(chunk) = response.chunk().await? {
                lease.checkpoint().await;
                if block.len() as u64 + chunk.len() as u64 > operation.length { return Err(invalid("Delta range exceeds the requested block")); }
                block.extend_from_slice(&chunk); network += chunk.len() as u64;
            }
        }
        if block.len() as u64 != operation.length || block_sha256(&block) != operation.sha256 { return Err(invalid("Delta block checksum mismatch")); }
        sha1.update(&block); sha256.update(&block);
        output.write_all(&block).await.map_err(io)?; total += block.len() as u64;
        lease.progress(total);
        if let Some(child) = notify.and_then(ResponseNotifyOptions::child) { child.set_progress(total,Some(size)); }
    }
    if let Some(child) = notify.and_then(ResponseNotifyOptions::child) { child.set_phase(oneclient_events::TaskPhase::Verifying); }
    if total != size || sha1.finish() != plan.target_sha1 || sha256.finish() != plan.target_sha256 { return Err(invalid("Reconstructed client checksum mismatch")); }
    output.flush().await.map_err(io)?; output.sync_all().await.map_err(io)?; drop(output);
    polyio::rename(&scratch.0,dest).await?;
    tracing::info!(reused_bytes = size-network, downloaded_bytes = network, "verified client delta completed");
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::{Arc,atomic::{AtomicU64,Ordering}};
    fn fixture(old: &[u8], new: &[u8]) -> DeltaPlan {
        DeltaPlan { format:1,source_sha1:polyio::sha1_bytes(old),source_sha256:block_sha256(old),source_size:old.len() as u64,
            target_sha1:polyio::sha1_bytes(new),target_sha256:block_sha256(new),target_size:new.len() as u64,
            operations:vec![Operation{kind:"copy".into(),offset:0,length:65536,sha256:block_sha256(&old[..65536])},
                Operation{kind:"range".into(),offset:65536,length:(new.len()-65536) as u64,sha256:block_sha256(&new[65536..])}] }
    }
    #[test]
    fn plans_reject_gaps_oversized_blocks_wrong_targets_and_out_of_bounds_sources() {
        let old=vec![5;131072]; let new=vec![5;98304]; let plan=fixture(&old,&new);
        let url=url::Url::parse(&format!("https://example.test/badlion/files/{}/Badlion-Client-test.jar",plan.target_sha256)).unwrap();
        let checksum=Checksum::sha1(&plan.target_sha1);
        assert!(plan.validate(&url,&checksum,new.len() as u64));
        let mut bad=plan.clone();bad.operations[1].offset+=1;assert!(!bad.validate(&url,&checksum,new.len() as u64));
        let mut bad=plan.clone();bad.operations[0].length=MAX_BLOCK+1;assert!(!bad.validate(&url,&checksum,new.len() as u64));
        let mut bad=plan.clone();bad.operations[0].offset=u64::MAX;assert!(!bad.validate(&url,&checksum,new.len() as u64));
        assert!(!plan.validate(&url,&Checksum::sha1("a".repeat(40)),new.len() as u64));
        let mut bad=plan.clone();bad.target_sha256="a".repeat(64);assert!(!bad.validate(&url,&checksum,new.len() as u64));
    }

    async fn transfer(mode: &str) {
        let old=vec![5;131072]; let mut new=old[..98304].to_vec();new[65536..].fill(7);
        let mut plan=fixture(&old,&new);
        if mode=="corrupt-plan" { plan.operations[0].sha256="a".repeat(64); }
        let listener=tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let url=format!("http://{}/badlion/files/{}/Badlion-Client-test.jar",listener.local_addr().unwrap(),plan.target_sha256);
        let sent=Arc::new(AtomicU64::new(0));let server_sent=sent.clone();let payload=new.clone();let behavior=mode.to_string();
        let server=tokio::spawn(async move {
            loop {
                let (mut socket,_)=listener.accept().await.unwrap();
                let mut bytes=Vec::new();let mut buffer=[0;1024];
                while !bytes.ends_with(b"\r\n\r\n") { let n=socket.read(&mut buffer).await.unwrap(); if n==0 {break;} bytes.extend_from_slice(&buffer[..n]);assert!(bytes.len()<8192); }
                let request=String::from_utf8_lossy(&bytes).to_lowercase();
                let range=request.lines().find_map(|line|line.strip_prefix("range: bytes=")).and_then(|v|v.split_once('-'));
                let (start,end,partial)=if let Some((start,end))=range.filter(|_|behavior!="no-ranges") {(start.parse::<usize>().unwrap(),end.parse::<usize>().unwrap()+1,true)}else{(0,payload.len(),false)};
                let mut body=payload[start..end].to_vec();
                if partial && behavior=="corrupt-network" {body[0]^=1;}
                let header=if partial {format!("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes {}-{}/{}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",start,end-1,payload.len(),body.len())}
                    else {format!("HTTP/1.1 200 OK\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",body.len())};
                if socket.write_all(header.as_bytes()).await.is_ok() && socket.write_all(&body).await.is_ok() {server_sent.fetch_add(body.len() as u64,Ordering::Relaxed);}
            }
        });
        let scratch=polyio::testing::ScratchDir::new(&format!("delta_{mode}"));tokio::fs::create_dir_all(scratch.path()).await.unwrap();
        let base=scratch.join("base.jar");let dest=scratch.join("new.jar");tokio::fs::write(&base,&old).await.unwrap();
        if mode=="corrupt-base" {tokio::fs::write(&base,vec![9;old.len()]).await.unwrap();}
        let before=tokio::fs::read(&base).await.unwrap();let net=RequestClient::new(crate::NetConfig::default()).unwrap();let (events,_)=oneclient_events::EventBus::channel();
        let checksum=Checksum::sha1(&plan.target_sha1);
        tokio::time::timeout(std::time::Duration::from_secs(10),crate::download_verified_with_delta(&net,&events,&url,&dest,Some(&checksum),new.len() as u64,None,Some((&base,&plan)))).await.unwrap().unwrap();
        assert_eq!(tokio::fs::read(&dest).await.unwrap(),new);assert_eq!(tokio::fs::read(&base).await.unwrap(),before);
        if mode=="success" {assert!(sent.load(Ordering::Relaxed)<new.len() as u64,"delta must save network bytes");}
        let mut entries=tokio::fs::read_dir(scratch.path()).await.unwrap();let mut count=0;while entries.next_entry().await.unwrap().is_some(){count+=1;}assert_eq!(count,2,"no unverified scratch files may remain");
        server.abort();
    }
    #[tokio::test] async fn real_http_delta_reuses_local_bytes_and_verifies_the_complete_target(){transfer("success").await;}
    #[tokio::test] async fn real_http_delta_falls_back_when_ranges_are_unavailable(){transfer("no-ranges").await;}
    #[tokio::test] async fn real_http_delta_falls_back_from_a_corrupt_local_source(){transfer("corrupt-base").await;}
    #[tokio::test] async fn real_http_delta_falls_back_from_a_corrupt_copy_instruction(){transfer("corrupt-plan").await;}
    #[tokio::test] async fn real_http_delta_falls_back_from_corrupt_network_bytes(){transfer("corrupt-network").await;}
}
