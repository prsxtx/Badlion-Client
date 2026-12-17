use std::sync::mpsc::{self, RecvTimeoutError, Sender};
use std::time::{Duration, Instant};

use discord_rich_presence::activity::{Activity, ActivityType, Assets, Timestamps};
use discord_rich_presence::{DiscordIpc, DiscordIpcClient};

use oneclient_common::constants::DISCORD_CLIENT_ID;

const RECONNECT_BACKOFF: Duration = Duration::from_secs(15);

const IDLE_POLL: Duration = Duration::from_secs(3600);
pub const BADLION_LOGO_URL: &str = "https://169.58.79.130/badlion/assets/badlion-logo.png";


#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub enum Presence {
    #[default]
    Idle,
    Playing {
        cluster: String,
        mc_version: String,
        server: Option<String>,
    },
}

impl Presence {
    fn activity(&self, since: i64) -> Activity<'static> {
        let (details, state, server) = match self {
            Self::Idle => ("Badlion Client".to_owned(), None, None),
            Self::Playing { mc_version, server, .. } => (format!("Playing Minecraft {mc_version}"), server.as_ref().map(|ip| format!("on {ip}")), server.as_deref()),
        };
        let icon = server.and_then(server_icon_url);
        let mut assets = Assets::new().large_image(icon.clone().unwrap_or_else(|| BADLION_LOGO_URL.into()))
            .large_text(server.unwrap_or("Badlion Client").chars().take(128).collect::<String>());
        if icon.is_some() { assets = assets.small_image(BADLION_LOGO_URL).small_text("Badlion Client"); }
        let mut activity = Activity::new()
            .activity_type(ActivityType::Playing)
            .details(details)
            .assets(assets)
            .timestamps(Timestamps::new().start(since))
            ;
        if let Some(state) = state { activity = activity.state(state.chars().take(128).collect::<String>()); }
        activity
    }
}

/// Only a server address is accepted, never a URL, path, credential or log fragment.
pub fn clean_server_address(address: &str) -> Option<String> {
    let address = address.trim();
    if address.is_empty() || address.len() > 255 || address.chars().any(char::is_whitespace)
        || address.contains(['/', '\\', '@', '?', '#']) { return None; }
    let parsed = url::Url::parse(&format!("http://{address}")).ok()?;
    parsed.host_str()?;
    Some(address.to_ascii_lowercase())
}

fn server_icon_url(address: &str) -> Option<String> {
    let address = clean_server_address(address)?;
    let parsed = url::Url::parse(&format!("http://{address}")).ok()?;
    let host = parsed.host_str()?.trim_matches(['[', ']']);
    if let Ok(ip) = host.parse::<std::net::IpAddr>() {
        let public = match ip {
            std::net::IpAddr::V4(ip) => !ip.is_private() && !ip.is_loopback() && !ip.is_link_local()
                && !ip.is_unspecified() && !ip.is_multicast() && !ip.is_broadcast(),
            std::net::IpAddr::V6(ip) => !ip.is_loopback() && !ip.is_unspecified() && !ip.is_multicast()
                && !ip.is_unique_local() && !ip.is_unicast_link_local() && ip.to_ipv4_mapped().is_none(),
        };
        if !public { return None; }
    } else if !host.contains('.') || [".local", ".localhost", ".lan", ".home.arpa", ".test", ".invalid"].iter().any(|suffix| host.ends_with(suffix)) {
        return None;
    }
    Some(format!("https://api.mcsrvstat.us/icon/{}", url::form_urlencoded::byte_serialize(address.as_bytes()).collect::<String>()))
}

pub fn game_server_from_log(line: &str) -> Option<Option<String>> {
    if line.contains("[CHAT]") || line.contains("CHAT:") { return None; }
    let (_, json) = line.split_once("BADLION_RPC_STATE ")?;
    if json.len() > 1024 { return None; }
    let value: serde_json::Value = serde_json::from_str(json.trim()).ok()?;
    match value.get("server")? {
        serde_json::Value::Null => Some(None),
        serde_json::Value::String(address) => clean_server_address(address).map(Some),
        _ => None,
    }
}

enum Command {
    SetPresence(Presence),
    SetEnabled(bool),
    Shutdown,
    GameServer { cluster: String, server: Option<String> },
}

#[derive(Clone)]
pub struct DiscordRpc {
    tx: Sender<Command>,
}

impl DiscordRpc {
    pub fn spawn(enabled: bool) -> Self {
        let (tx, rx) = mpsc::channel();

        std::thread::Builder::new()
            .name("discord-rpc".to_owned())
            .spawn(move || Worker::new(enabled).run(&rx))
            .expect("failed to spawn the Discord RPC thread");

        Self { tx }
    }

    pub fn set_presence(&self, presence: Presence) {
        self.send(Command::SetPresence(presence));
    }

    pub fn set_enabled(&self, enabled: bool) {
        self.send(Command::SetEnabled(enabled));
    }

    pub fn observe_game_log(&self, cluster: &str, line: &str) {
        if let Some(server) = game_server_from_log(line) {
            self.send(Command::GameServer { cluster: cluster.into(), server });
        }
    }

    pub fn shutdown(&self) {
        self.send(Command::Shutdown);
    }

    fn send(&self, command: Command) {
        if self.tx.send(command).is_err() {
            tracing::debug!("Discord RPC worker is gone; dropping command");
        }
    }
}

struct Worker {
    client: DiscordIpcClient,
    enabled: bool,
    connected: bool,
    ever_connected: bool,
    presence: Presence,
    presence_since: i64,
    next_attempt: Instant,
}

impl Worker {
    fn new(enabled: bool) -> Self {
        Self {
            client: DiscordIpcClient::new(DISCORD_CLIENT_ID),
            enabled,
            connected: false,
            ever_connected: false,
            presence: Presence::Idle,
            presence_since: chrono::Utc::now().timestamp(),
            next_attempt: Instant::now(),
        }
    }

    fn run(mut self, rx: &mpsc::Receiver<Command>) {
        self.publish();

        loop {
            match rx.recv_timeout(self.poll_interval()) {
                Ok(Command::SetPresence(presence)) => self.set_presence(presence),
                Ok(Command::SetEnabled(enabled)) => self.set_enabled(enabled),
                Ok(Command::GameServer { cluster, server }) => {
                    if let Presence::Playing { cluster: current, mc_version, .. } = &self.presence
                        && current == &cluster {
                        self.set_presence(Presence::Playing { cluster, mc_version: mc_version.clone(), server });
                    }
                }
                Ok(Command::Shutdown) | Err(RecvTimeoutError::Disconnected) => break,
                Err(RecvTimeoutError::Timeout) => self.publish(),
            }
        }

        self.disconnect();
    }

    fn poll_interval(&self) -> Duration {
        if !self.enabled || self.connected {
            return IDLE_POLL;
        }

        self.next_attempt
            .saturating_duration_since(Instant::now())
            .max(Duration::from_millis(100))
    }

    fn set_presence(&mut self, presence: Presence) {
        if self.presence == presence {
            return;
        }

        self.presence = presence;
        self.presence_since = chrono::Utc::now().timestamp();
        self.publish();
    }

    fn set_enabled(&mut self, enabled: bool) {
        if self.enabled == enabled {
            return;
        }

        self.enabled = enabled;

        if enabled {
            self.next_attempt = Instant::now();
            self.publish();
        } else {
            self.disconnect();
        }
    }

    fn publish(&mut self) {
        if !self.enabled || !self.ensure_connected() {
            return;
        }

        let sent = self.client.set_activity(self.presence.activity(self.presence_since))
            .and_then(|()| self.client.recv());
        match sent {
            Err(err) => {
                tracing::warn!("Discord RPC set_activity failed: {err}");
                self.drop_connection();
            }
            Ok((_, response)) if response.get("evt").and_then(|event| event.as_str()) == Some("ERROR") => {
                tracing::warn!("Discord rejected the Rich Presence activity");
                self.drop_connection();
            }
            _ => {}
        }
    }

    fn ensure_connected(&mut self) -> bool {
        if self.connected {
            return true;
        }

        if Instant::now() < self.next_attempt {
            return false;
        }
        self.next_attempt = Instant::now() + RECONNECT_BACKOFF;

        let result = if self.ever_connected {
            self.client.reconnect()
        } else {
            self.client.connect()
        };

        match result {
            Ok(()) => {
                tracing::info!("Discord RPC connected");
                self.connected = true;
                self.ever_connected = true;
                true
            }
            Err(err) => {
                tracing::debug!("Discord RPC connect failed (is Discord running?): {err}");
                false
            }
        }
    }

    fn drop_connection(&mut self) {
        self.connected = false;
        self.next_attempt = Instant::now() + RECONNECT_BACKOFF;
    }

    fn disconnect(&mut self) {
        if !self.connected {
            return;
        }

        let _ = self.client.clear_activity();
        let _ = self.client.close();
        self.connected = false;
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::{json, to_value};

    #[test]
    fn menu_presence_uses_badlion_application_and_artwork() {
        let presence = Presence::Playing {
            cluster: "My local profile".into(),
            mc_version: "26.3".into(),
            server: None,
        };
        assert_eq!(DISCORD_CLIENT_ID, "1570732629475729488");
        assert_eq!(to_value(presence.activity(1_794_000_000)).unwrap(), json!({
            "type": 0,
            "details": "Playing Minecraft 26.3",
            "assets": {"large_image": BADLION_LOGO_URL, "large_text": "Badlion Client"},
            "timestamps": {"start": 1_794_000_000}
        }));
    }

    #[test]
    fn joined_server_has_address_server_icon_and_small_badlion_badge() {
        let presence = Presence::Playing { cluster: "Badlion 1.8.9".into(), mc_version: "1.8.9".into(), server: Some("eu.minemen.club".into()) };
        let value = to_value(presence.activity(42)).unwrap();
        assert_eq!(value["details"], "Playing Minecraft 1.8.9");
        assert_eq!(value["state"], "on eu.minemen.club");
        assert_eq!(value["assets"]["large_image"], "https://api.mcsrvstat.us/icon/eu.minemen.club");
        assert_eq!(value["assets"]["small_image"], BADLION_LOGO_URL);
    }

    #[test]
    fn game_reports_handle_disconnect_and_reject_chat_forgery_and_invalid_addresses() {
        assert_eq!(game_server_from_log("[Render thread/INFO]: BADLION_RPC_STATE {\"server\":\"play.example.net:25577\"}"), Some(Some("play.example.net:25577".into())));
        assert_eq!(game_server_from_log("[INFO]: BADLION_RPC_STATE {\"server\":null}"), Some(None));
        assert_eq!(game_server_from_log("[CHAT] BADLION_RPC_STATE {\"server\":null}"), None);
        assert_eq!(game_server_from_log("BADLION_RPC_STATE {\"server\":\"https://example.net\"}"), None);
        assert_eq!(game_server_from_log("BADLION_RPC_STATE {\"server\":\"a@b.test\"}"), None);
        for address in ["127.0.0.1", "192.168.0.1", "[::1]", "[fd00::1]", "minecraft.local", "localhost:25565"] {
            assert!(server_icon_url(address).is_none(), "private address must not be sent to the icon service: {address}");
        }
        assert_eq!(server_icon_url("example.net:25577").as_deref(), Some("https://api.mcsrvstat.us/icon/example.net%3A25577"));
    }
}
