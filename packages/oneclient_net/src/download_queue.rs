use std::sync::{Arc, LazyLock, Mutex, atomic::{AtomicU64, Ordering}};
use tokio::sync::Notify;

const ACTIVE_LIMIT: usize = 6;
static NEXT: AtomicU64 = AtomicU64::new(1);
static QUEUE: LazyLock<Arc<Queue>> = LazyLock::new(|| Arc::new(Queue { jobs: Mutex::new(Vec::new()), wake: Notify::new() }));
struct Queue { jobs: Mutex<Vec<DownloadJob>>, wake: Notify }
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct DownloadJob {
    pub id: u64, pub name: String, pub total: u64, pub received: u64,
    pub priority: i32, pub paused: bool, pub active: bool,
}
pub fn download_queue() -> Vec<DownloadJob> { QUEUE.jobs.lock().unwrap().clone() }
pub fn pause_download(id: u64, paused: bool) {
    if let Some(job) = QUEUE.jobs.lock().unwrap().iter_mut().find(|job| job.id == id) { job.paused = paused; if paused { job.active = false; } }
    QUEUE.wake.notify_waiters();
}
pub fn prioritize_download(id: u64, priority: i32) {
    if let Some(job) = QUEUE.jobs.lock().unwrap().iter_mut().find(|job| job.id == id) { job.priority = priority.clamp(-10, 10); }
    QUEUE.wake.notify_waiters();
}
pub(crate) struct DownloadLease { id: u64, queue: Arc<Queue> }
impl DownloadLease {
    pub fn new(url: &str, total: u64) -> Self {
        let name = url::Url::parse(url).ok().and_then(|u| u.path_segments().and_then(|mut segments| segments.next_back().map(str::to_string)))
            .filter(|s| !s.is_empty()).unwrap_or_else(|| "Download".into()).chars().take(96).collect();
        Self::register(QUEUE.clone(), name, total)
    }
    fn register(queue: Arc<Queue>, name: String, total: u64) -> Self {
        let id = NEXT.fetch_add(1, Ordering::Relaxed);
        queue.jobs.lock().unwrap().push(DownloadJob { id, name, total, received: 0, priority: 0, paused: false, active: false });
        queue.wake.notify_waiters(); Self { id, queue }
    }
    pub fn progress(&self, received: u64) {
        if let Some(job) = self.queue.jobs.lock().unwrap().iter_mut().find(|job| job.id == self.id) { job.received = received; }
    }
    pub async fn checkpoint(&self) {
        loop {
            let notified = self.queue.wake.notified();
            tokio::pin!(notified);
            notified.as_mut().enable();
            let ready = {
                let mut jobs = self.queue.jobs.lock().unwrap();
                let active = jobs.iter().filter(|job| job.active).count();
                let next = jobs.iter().filter(|job| !job.paused && !job.active).max_by_key(|job| (job.priority, std::cmp::Reverse(job.id))).map(|job| job.id);
                let job = jobs.iter_mut().find(|job| job.id == self.id).expect("registered lease");
                if job.active && !job.paused { true }
                else if !job.paused && active < ACTIVE_LIMIT && next == Some(self.id) { job.active = true; true }
                else { false }
            };
            if ready { self.queue.wake.notify_waiters(); return; }
            notified.await;
        }
    }
}
impl Drop for DownloadLease {
    fn drop(&mut self) {
        self.queue.jobs.lock().unwrap().retain(|job| job.id != self.id); self.queue.wake.notify_waiters();
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[tokio::test]
    async fn cancellation_releases_a_slot_and_priority_controls_the_next_job() {
        let queue = Arc::new(Queue { jobs: Mutex::new(Vec::new()), wake: Notify::new() });
        let mut active = Vec::new();
        for i in 0..ACTIVE_LIMIT {
            let lease = DownloadLease::register(queue.clone(), i.to_string(), 100); lease.checkpoint().await; active.push(lease);
        }
        let low = DownloadLease::register(queue.clone(), "low".into(), 100);
        let high = DownloadLease::register(queue.clone(), "high".into(), 100);
        queue.jobs.lock().unwrap().iter_mut().find(|j| j.id == high.id).unwrap().priority = 5;
        assert!(tokio::time::timeout(std::time::Duration::from_millis(10), high.checkpoint()).await.is_err());
        active.pop();
        assert!(tokio::time::timeout(std::time::Duration::from_secs(1), high.checkpoint()).await.is_ok());
        assert!(tokio::time::timeout(std::time::Duration::from_millis(10), low.checkpoint()).await.is_err());
        queue.jobs.lock().unwrap().iter_mut().find(|j| j.id == high.id).unwrap().paused = true;
        assert!(tokio::time::timeout(std::time::Duration::from_millis(10), high.checkpoint()).await.is_err());
        drop(high); low.checkpoint().await;
    }
}
