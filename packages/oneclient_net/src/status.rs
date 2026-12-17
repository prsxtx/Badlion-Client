use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{OnceLock, RwLock};
use std::time::Duration;

use tokio::sync::{Notify, watch};

use crate::service::RequestClient;

const CONNECTIVITY_URL: &str = "https://cp.cloudflare.com/generate_204";
const MC_AUTH_URL: &str = "https://api.minecraftservices.com/";
const HEALTH_URL: &str = concat!("https://169.58.79.130", "/health");
const MAINTENANCE_URL: &str = concat!("https://169.58.79.130", "/badlion/status.json");

const PROBE_TIMEOUT: Duration = Duration::from_secs(8);
const PROBE_INTERVAL: Duration = Duration::from_secs(120);

#[derive(Clone, Copy, Debug, PartialEq, Eq, serde::Deserialize)]
pub struct MaintenanceWindow {
    pub starts_at: i64,
    pub ends_at: i64,
}

impl MaintenanceWindow {
    fn visible(self, now: i64) -> bool {
        self.starts_at <= now.saturating_add(7 * 86_400)
            && self.ends_at > now
            && (1..=7 * 86_400).contains(&self.ends_at.saturating_sub(self.starts_at))
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct ServiceStatus {
    pub online: bool,
    pub mc_auth_up: bool,
    pub badlion_up: bool,
    pub maintenance: Option<MaintenanceWindow>,
}

impl Default for ServiceStatus {
    fn default() -> Self {
        Self {
            online: true,
            mc_auth_up: true,
            badlion_up: true,
            maintenance: None,
        }
    }
}

struct Connectivity {
    tx: watch::Sender<ServiceStatus>,
    rx: watch::Receiver<ServiceStatus>,
    notify: Notify,
    started: AtomicBool,
    /// While set probe results are never published so the forced status
    /// survives a recheck
    forced: RwLock<Option<ServiceStatus>>,
}

fn connectivity() -> &'static Connectivity {
    static CONNECTIVITY: OnceLock<Connectivity> = OnceLock::new();
    CONNECTIVITY.get_or_init(|| {
        let (tx, rx) = watch::channel(ServiceStatus::default());
        Connectivity {
            tx,
            rx,
            notify: Notify::new(),
            started: AtomicBool::new(false),
            forced: RwLock::new(None),
        }
    })
}

/// Pins the reported status to `status` or releases the pin with `None` and
/// re-probes
pub fn force(status: Option<ServiceStatus>) {
    let conn = connectivity();
    *conn.forced.write().unwrap_or_else(|e| e.into_inner()) = status;

    match status {
        Some(status) => {
            let _ = conn.tx.send(status);
        }
        None => request_recheck(),
    }
}

#[must_use]
pub fn forced() -> Option<ServiceStatus> {
    *connectivity()
        .forced
        .read()
        .unwrap_or_else(|e| e.into_inner())
}

pub fn subscribe() -> watch::Receiver<ServiceStatus> {
    connectivity().rx.clone()
}

pub fn current() -> ServiceStatus {
    *connectivity().rx.borrow()
}

pub fn request_recheck() {
    connectivity().notify.notify_one();
}

pub fn note_request_result(success: bool) {
    let online = connectivity().rx.borrow().online;
    if !success || !online {
        request_recheck();
    }
}

/// Idempotent later calls are ignored so the client handed in on the first
/// call is used for the process lifetime
pub fn start(client: RequestClient) {
    let conn = connectivity();
    if conn.started.swap(true, Ordering::SeqCst) {
        return;
    }

    tokio::spawn(async move {
        loop {
            let probed = check_service_status(&client).await;
            if forced().is_none() {
                let _ = conn.tx.send(probed);
            }
            let _ = tokio::time::timeout(PROBE_INTERVAL, conn.notify.notified()).await;
            // A burst of failed downloads can request a recheck for each file.
            tokio::time::sleep(Duration::from_secs(15)).await;
        }
    });
}

async fn reachable(client: &reqwest::Client, url: &str) -> bool {
    client.get(url).timeout(PROBE_TIMEOUT).send().await.is_ok()
}

pub async fn check_service_status(requester: &RequestClient) -> ServiceStatus {
    let client = requester.http();

    if !reachable(client, CONNECTIVITY_URL).await {
        return ServiceStatus {
            online: false,
            mc_auth_up: false,
            badlion_up: false,
            maintenance: None,
        };
    }

    let badlion = async {
        if oneclient_common::consent::blocks_url(HEALTH_URL) {
            return (true, None);
        }
        let (health, maintenance) = tokio::join!(
            status_json(client, HEALTH_URL),
            status_json(client, MAINTENANCE_URL),
        );
        let up = health
            .and_then(|data| {
                data.get("service")
                    .and_then(|name| name.as_str())
                    .map(|name| name == "titans-cosmetics")
            })
            .unwrap_or(false);
        let now = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap_or_default()
            .as_secs() as i64;
        let maintenance = maintenance
            .and_then(|data| serde_json::from_value::<MaintenanceWindow>(data).ok())
            .filter(|window| window.visible(now));
        (up, maintenance)
    };
    let (mc_auth_up, (badlion_up, maintenance)) =
        tokio::join!(reachable(client, MC_AUTH_URL), badlion);

    ServiceStatus {
        online: true,
        mc_auth_up,
        badlion_up,
        maintenance,
    }
}

async fn status_json(client: &reqwest::Client, url: &str) -> Option<serde_json::Value> {
    let mut response = client.get(url).timeout(PROBE_TIMEOUT).send().await.ok()?;
    if !response.status().is_success() || response.url().as_str() != url {
        return None;
    }
    let mut body = Vec::new();
    while let Some(chunk) = response.chunk().await.ok()? {
        if body.len() + chunk.len() > 8192 {
            return None;
        }
        body.extend_from_slice(&chunk);
    }
    serde_json::from_slice(&body).ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn maintenance_accepts_current_and_near_future_but_hides_expired_or_unbounded_windows() {
        let now = 2_000_000;
        assert!(
            MaintenanceWindow {
                starts_at: now - 60,
                ends_at: now + 60
            }
            .visible(now)
        );
        assert!(
            MaintenanceWindow {
                starts_at: now + 3600,
                ends_at: now + 7200
            }
            .visible(now)
        );
        for (start, end) in [
            (now - 100, now),
            (now + 1, now + 1),
            (now + 2, now + 1),
            (now + 8 * 86_400, now + 9 * 86_400),
            (now, now + 8 * 86_400),
            (i64::MIN, i64::MAX),
        ] {
            assert!(
                !MaintenanceWindow {
                    starts_at: start,
                    ends_at: end
                }
                .visible(now)
            );
        }
        assert!(serde_json::from_str::<MaintenanceWindow>("{}").is_err());
    }
}
