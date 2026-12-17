//! Shared by the launcher services and the Java client. Files contain no credentials.
use std::collections::HashMap;
use std::fs::{File, OpenOptions};
use std::io;
use std::path::PathBuf;
use std::sync::{Arc, LazyLock, Mutex};
use std::time::{Duration, Instant};

use tokio::sync::{Mutex as AsyncMutex, OwnedMutexGuard};
use uuid::Uuid;

static LOCAL: LazyLock<Mutex<HashMap<Uuid, Arc<AsyncMutex<()>>>>> = LazyLock::new(Default::default);

pub struct SessionJoinGuard {
    _file: File,
    _local: OwnedMutexGuard<()>,
}

fn directory() -> io::Result<PathBuf> {
    let root = std::env::var_os("LOCALAPPDATA").map(PathBuf::from)
        .or_else(|| std::env::var_os("HOME").map(|home| PathBuf::from(home).join(".cache")))
        .ok_or_else(|| io::Error::other("No session coordination directory"))?;
    Ok(root.join("badlion-client").join("session-joins"))
}

/// Hold through BOTH Mojang join and the receiving service's proof verification.
pub async fn session_join_guard(account: Uuid, timeout: Duration) -> io::Result<SessionJoinGuard> {
    let timeout = timeout.min(Duration::from_secs(60));
    let started = Instant::now();
    let gate = LOCAL.lock().map_err(|_| io::Error::other("Session coordination unavailable"))?
        .entry(account).or_default().clone();
    let local = tokio::time::timeout(timeout, gate.lock_owned()).await
        .map_err(|_| io::Error::new(io::ErrorKind::TimedOut, "Another account proof is still running"))?;
    let root = directory()?;
    std::fs::create_dir_all(&root)?;
    let file = OpenOptions::new().create(true).truncate(false).read(true).write(true)
        .open(root.join(format!("{account}.lock")))?;
    loop {
        if try_lock(&file)? { return Ok(SessionJoinGuard { _file: file, _local: local }); }
        if started.elapsed() >= timeout {
            return Err(io::Error::new(io::ErrorKind::TimedOut, "Another Minecraft session proof is still running"));
        }
        tokio::time::sleep(Duration::from_millis(25)).await;
    }
}

#[cfg(windows)]
fn try_lock(file: &File) -> io::Result<bool> {
    match file.try_lock() {
        Ok(()) => Ok(true),
        Err(std::fs::TryLockError::WouldBlock) => Ok(false),
        Err(std::fs::TryLockError::Error(error)) => Err(error),
    }
}

// Java FileChannel uses POSIX record locks, whereas std::fs uses flock on Unix.
#[cfg(unix)]
fn try_lock(file: &File) -> io::Result<bool> {
    use std::os::fd::AsRawFd;
    let mut lock: libc::flock = unsafe { std::mem::zeroed() };
    lock.l_type = libc::F_WRLCK as _;
    lock.l_whence = libc::SEEK_SET as _;
    if unsafe { libc::fcntl(file.as_raw_fd(), libc::F_SETLK, &lock) } != -1 { return Ok(true); }
    let error = io::Error::last_os_error();
    if matches!(error.raw_os_error(), Some(libc::EAGAIN) | Some(libc::EACCES)) { Ok(false) } else { Err(error) }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[tokio::test]
    async fn same_account_is_serialized_different_accounts_are_independent_and_drop_releases() {
        let account = Uuid::new_v4();
        let first = session_join_guard(account, Duration::from_secs(1)).await.unwrap();
        let second = session_join_guard(account, Duration::from_millis(30)).await;
        assert!(matches!(second, Err(ref error) if error.kind() == io::ErrorKind::TimedOut));
        let other = session_join_guard(Uuid::new_v4(), Duration::from_millis(100)).await.unwrap();
        drop(first);
        let next = session_join_guard(account, Duration::from_millis(100)).await.unwrap();
        drop((other, next));
    }
}
