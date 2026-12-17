//! Bounded local diagnostic export. Authentication stores and game settings are never read.
use std::{io::{Read, Seek, SeekFrom}, path::Path, sync::LazyLock};
use regex::Regex;
use serde::{Deserialize, Serialize};
use oneclient_common::paths;
use crate::{LauncherResult, LauncherState};

const MAX_LOG_BYTES: u64 = 64 * 1024;
static SENSITIVE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"(?i)authorization|bearer|token|password|passwd|secret|credential|session.?id|cookie|private.?key|api.?key").unwrap());
static IDENTIFIER: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"(?i)\b[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\b|\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b|\b[A-Za-z0-9_=-]{32,}\b").unwrap());
static USER_PATH: LazyLock<Regex> = LazyLock::new(|| Regex::new(r#"(?i)[a-z]:[\\/]users[\\/][^\\/\s"\r\n]+|/home/[^/\s]+|/Users/[^/\s]+"#).unwrap());

pub fn redact_log(value: &str) -> String {
    value.lines().map(|line| {
        if SENSITIVE.is_match(line) { "[redacted sensitive log line]".to_string() }
        else { IDENTIFIER.replace_all(&USER_PATH.replace_all(line, "<user-home>"), "<identifier>").into_owned() }
    }).collect::<Vec<_>>().join("\n")
}
#[derive(Debug, Serialize, Deserialize)]
pub struct SupportLog { pub label: String, pub content: String }
#[derive(Debug, Serialize, Deserialize)]
pub struct SupportPackage {
    pub format: u32,
    pub created_at: String,
    pub launcher: String,
    pub os: String,
    pub architecture: String,
    pub cpu_threads: usize,
    pub versions: Vec<String>,
    pub logs: Vec<SupportLog>,
}
fn tail(path: &Path) -> std::io::Result<String> {
    let metadata = std::fs::symlink_metadata(path)?;
    if !metadata.is_file() || metadata.file_type().is_symlink() { return Ok(String::new()); }
    let mut file = std::fs::File::open(path)?;
    let offset = metadata.len().saturating_sub(MAX_LOG_BYTES);
    file.seek(SeekFrom::Start(offset))?;
    let mut bytes = Vec::new(); file.take(MAX_LOG_BYTES).read_to_end(&mut bytes)?;
    let text = String::from_utf8_lossy(&bytes);
    // Discard a partial first line so truncation cannot remove a sensitive field's name.
    let text = if offset > 0 { text.split_once('\n').map_or("", |(_, rest)| rest) } else { &text };
    Ok(redact_log(text))
}
pub async fn collect_support_package(state: &LauncherState) -> LauncherResult<SupportPackage> {
    let mut versions = state.clusters.list().await?.into_iter().map(|cluster| format!("{} / {:?}", cluster.mc_version, cluster.mc_loader)).collect::<Vec<_>>();
    versions.sort(); versions.dedup();
    let root = paths::logs_dir()?;
    let logs = tokio::task::spawn_blocking(move || {
        let mut files = std::fs::read_dir(root).into_iter().flatten().filter_map(Result::ok)
            .filter(|entry| entry.path().extension().is_some_and(|ext| ext == "log"))
            .collect::<Vec<_>>();
        files.sort_by_key(|entry| std::cmp::Reverse(entry.metadata().ok().and_then(|meta| meta.modified().ok())));
        files.into_iter().take(3).enumerate().filter_map(|(i, entry)| tail(&entry.path()).ok().map(|content| SupportLog { label: format!("launcher-log-{}", i + 1), content })).collect()
    }).await.unwrap_or_default();
    Ok(SupportPackage { format: 1, created_at: chrono::Utc::now().to_rfc3339(), launcher: env!("CARGO_PKG_VERSION").into(),
        os: std::env::consts::OS.into(), architecture: std::env::consts::ARCH.into(), cpu_threads: std::thread::available_parallelism().map_or(0, usize::from), versions, logs })
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn removes_credentials_and_identifiers_but_keeps_useful_failure_details() {
        let log = "Authorization: Bearer abc\naccessToken=secret\npassword: short\nCrash in nvoglv64.dll\nC:\\Users\\Alice\\game\\logs\\latest.log\n12345678-1234-1234-1234-123456789abc alice@example.org";
        let clean = redact_log(log);
        for secret in ["abc", "secret", "short", "Alice", "alice@example.org", "12345678-"] { assert!(!clean.contains(secret)); }
        assert!(clean.contains("nvoglv64.dll")); assert!(clean.contains("<user-home>"));
    }
}
