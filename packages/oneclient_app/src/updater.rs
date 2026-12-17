use std::cell::Cell;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::Duration;

use base64::Engine;
use cargo_packager_updater::{Config, Update, WindowsConfig, check_update};
use oneclient_events::{Choice, EventBus, Prompt};
use tokio::sync::Semaphore;
use uuid::Uuid;

use crate::constants::{RELEASES_URL, UPDATER_ENDPOINT, UPDATER_PUBKEY};
use crate::i18n::{t, tf};

pub const UPDATE_CHOICE_INSTALL: &str = "update.install";

enum UpdateAnswer {
    Install,
}

fn update_prompt(version: &str) -> Prompt<UpdateAnswer> {
    Prompt::new(
        t("oneclient.updater.available.title"),
        tf("oneclient.updater.prompt.body", &[&version]),
    )
    .option(
        Choice::primary(UPDATE_CHOICE_INSTALL, t("oneclient.updater.prompt.install")),
        UpdateAnswer::Install,
    )
    .dismiss(t("oneclient.updater.prompt.not_now"))
}

const PROGRESS_STEP: u64 = 256 * 1024;
const CHECK_INTERVAL: Duration = Duration::from_secs(180);
static CHECK_SLOT: Semaphore = Semaphore::const_new(1);
static MODS_CHECK_SLOT: Semaphore = Semaphore::const_new(1);
static AUTOMATIC_STARTED: AtomicBool = AtomicBool::new(false);

pub fn start_automatic_updates(events: EventBus) {
    if AUTOMATIC_STARTED.swap(true, Ordering::Relaxed) {
        return;
    }
    if oneclient_content::bundles::badlion_mod_channel_configured() {
        tokio::spawn(async {
            let mut refresh = false; // Startup has already synchronized the catalog.
            loop {
                if let Ok(_check) = MODS_CHECK_SLOT.try_acquire()
                    && let Err(err) = check_mod_catalog(refresh).await
                {
                    tracing::warn!("managed mod update check failed: {err:#}");
                }
                refresh = true;
                tokio::time::sleep(CHECK_INTERVAL).await;
            }
        });
    }
    if !launcher_channel_configured() {
        return;
    }
    tokio::spawn(async move {
        let mut first_check = true;
        loop {
            let auto_install = auto_install_enabled();
            if (first_check || auto_install && can_self_update())
                && let Ok(_check) = CHECK_SLOT.try_acquire()
                && let Err(err) = run_check(auto_install, events.clone(), false).await
            {
                tracing::warn!("update check failed: {err:#}");
            }
            first_check = false;
            tokio::time::sleep(CHECK_INTERVAL).await;
        }
    });
}

fn auto_install_enabled() -> bool {
    crate::launcher::state().is_ok_and(|state| state.settings.read().auto_update)
}

pub fn spawn_update_check(auto_install: bool, events: EventBus) {
    tokio::spawn(async move {
        if let Ok(_check) = CHECK_SLOT.try_acquire()
            && let Err(err) = run_check(auto_install, events, false).await
        {
            tracing::warn!("update check failed: {err:#}");
        }
    });
}

pub fn check_now(events: EventBus) {
    tokio::spawn(async move {
        let Ok(_check) = CHECK_SLOT.try_acquire() else {
            events.notify(t("oneclient.updater.check_busy")).send();
            return;
        };
        let mods_configured = oneclient_content::bundles::badlion_mod_channel_configured();
        if !mods_configured && !launcher_channel_configured() {
            events.notify(t("oneclient.updater.no_channel")).send();
            return;
        }
        events.notify(t("oneclient.updater.checking")).send();
        if mods_configured && let Ok(_mods_check) = MODS_CHECK_SLOT.try_acquire() {
            match check_mod_catalog(true).await {
                Ok(changed) => events
                    .notify(t(if changed {
                        "oneclient.updater.mods_synced"
                    } else {
                        "oneclient.updater.mods_current"
                    }))
                    .send(),
                Err(err) => events
                    .notify(t("oneclient.updater.mods_failed"))
                    .body(err.to_string())
                    .error()
                    .send(),
            }
        } else if mods_configured {
            events.notify(t("oneclient.updater.check_busy")).send();
        }
        if launcher_channel_configured()
            && let Err(err) = run_check(auto_install_enabled(), events.clone(), true).await
        {
            events
                .notify(t("oneclient.updater.check_failed"))
                .body(err.to_string())
                .error()
                .send();
        }
    });
}

async fn check_mod_catalog(refresh: bool) -> anyhow::Result<bool> {
    let state = crate::launcher::state()?;
    let changed = refresh && state.bundles.sync(&state.services.content()).await?;
    if changed {
        oneclient_core::clusters::ensure_from_bundles(&state).await?;
        state
            .services
            .events
            .signal(oneclient_events::Signal::ClustersChanged);
    }
    Ok(oneclient_core::managed_client::update_installed_mods(&state).await? || changed)
}

fn launcher_channel_configured() -> bool {
    !UPDATER_ENDPOINT.trim().is_empty() || !UPDATER_PUBKEY.trim().is_empty()
}

/// Debug-only drives the full auto-update UX
pub fn spawn_simulated_update() {
    tokio::spawn(async move {
        if let Err(err) = run_simulated_update().await {
            tracing::warn!("simulated update failed: {err:#}");
        }
    });
}

async fn run_simulated_update() -> anyhow::Result<()> {
    const FAKE_VERSION: &str = "9999.9999.9999";
    const FAKE_TOTAL: u64 = 48 * 1024 * 1024;

    let events = crate::launcher::state()?.services.events.clone();

    if events.ask(update_prompt(FAKE_VERSION)).await?.is_none() {
        tracing::info!("user declined simulated update");
        return Ok(());
    }

    let progress_id = Uuid::new_v4();
    let label = tf("oneclient.updater.downloading", &[&FAKE_VERSION]);

    let mut downloaded = 0u64;
    events.progress(progress_id, &label, downloaded, FAKE_TOTAL);
    while downloaded < FAKE_TOTAL {
        downloaded = (downloaded + PROGRESS_STEP * 8).min(FAKE_TOTAL);
        events.progress(progress_id, &label, downloaded, FAKE_TOTAL);
        tokio::time::sleep(std::time::Duration::from_millis(50)).await;
    }

    events.finish_progress(
        progress_id,
        t("oneclient.updater.finished.title"),
        tf("oneclient.updater.finished.body", &[&FAKE_VERSION]),
    );

    Ok(())
}

async fn run_check(auto_install: bool, events: EventBus, interactive: bool) -> anyhow::Result<()> {
    // `check_update` performs a blocking HTTP request so offload it to a thread pool
    let Some(update) = tokio::task::spawn_blocking(check_for_update).await?? else {
        tracing::info!("no update available");
        if interactive {
            events
                .notify(t("oneclient.updater.launcher_current"))
                .send();
        }
        return Ok(());
    };

    tracing::info!("update available: {}", update.version);

    // cargo-packager-updater can only replace an AppImage in place deb/rpm installs live
    // under a package-managed path that an install would fail on or clobber
    if !can_self_update() {
        tracing::info!("install is not self-updatable (non-AppImage Linux); notifying only");
        notify_manual_update(&events, &update.version);
        return Ok(());
    }

    if !auto_install && events.ask(update_prompt(&update.version)).await?.is_none() {
        tracing::info!("user declined update {}", update.version);
        return Ok(());
    }
    if minecraft_running() {
        events.notify(t("oneclient.updater.close_game")).send();
        return Ok(());
    }

    download_and_install(update, events).await
}

fn minecraft_running() -> bool {
    crate::launcher::state().is_ok_and(|state| !state.games.active_ids().is_empty())
}

fn notify_manual_update(events: &EventBus, version: &str) {
    let notice = events.notify(t("oneclient.updater.available.title"));
    if RELEASES_URL.starts_with("https://") {
        notice
            .body(tf(
                "oneclient.updater.manual.body",
                &[&version, &RELEASES_URL],
            ))
            .link(RELEASES_URL)
            .send();
    } else {
        notice
            .body(tf("oneclient.updater.manual.package", &[&version]))
            .send();
    }
}

/// Debug-only shows the notify-only toast that non-self-updatable installs get
pub fn simulate_manual_update_toast() {
    match crate::launcher::state() {
        Ok(state) => notify_manual_update(&state.services.events, "9999.9999.9999"),
        Err(err) => tracing::warn!("simulated update toast failed: {err:#}"),
    }
}

fn can_self_update() -> bool {
    if cfg!(debug_assertions) {
        return false;
    }

    if std::env::var_os("ONECLIENT_DISABLE_AUTOUPDATE")
        .is_some_and(|val| val.eq_ignore_ascii_case("1"))
    {
        return false;
    }

    #[cfg(target_os = "linux")]
    {
        std::env::var_os("APPIMAGE").is_some()
    }
    #[cfg(not(target_os = "linux"))]
    {
        true
    }
}

fn check_for_update() -> anyhow::Result<Option<Update>> {
    // A local branded build must not install the upstream OneClient application over itself.
    if !launcher_channel_configured() {
        return Ok(None);
    }
    anyhow::ensure!(
        !UPDATER_PUBKEY.trim().is_empty(),
        "Set BADLION_UPDATER_PUBKEY to the installer signing key"
    );
    let endpoint: url::Url = UPDATER_ENDPOINT.trim().parse()?;
    anyhow::ensure!(
        endpoint.scheme() == "https"
            && endpoint.username().is_empty()
            && endpoint.password().is_none(),
        "The launcher update channel needs an HTTPS URL without credentials"
    );
    let current = env!("CARGO_PKG_VERSION").parse()?;
    let config = Config {
        endpoints: vec![endpoint],
        pubkey: UPDATER_PUBKEY.trim().into(),
        // The NSIS installer recreates the desktop and start menu shortcuts on every passive
        // install unless told not to, which brings back a shortcut the user deleted
        windows: Some(WindowsConfig {
            installer_args: Some(vec!["/NS".into()]),
            ..Default::default()
        }),
        ..Default::default()
    };

    let update = check_update(current, config)?;
    anyhow::ensure!(
        update
            .as_ref()
            .is_none_or(|update| update.download_url.scheme() == "https"),
        "The launcher update package must use HTTPS"
    );
    Ok(update)
}

async fn download_and_install(update: Update, events: EventBus) -> anyhow::Result<()> {
    let progress_id = Uuid::new_v4();
    let version = update.version.clone();
    let label = tf("oneclient.updater.downloading", &[&version]);

    events.progress(progress_id, &label, 0, 0);

    let progress_events = events.clone();
    let result: anyhow::Result<()> = async {
        let bytes = if let Some((size, checksum)) = installer_content_identity(&update) {
            let state = crate::launcher::state()?;
            let file = oneclient_common::paths::caches_dir()?.join("launcher-update").join(&checksum.hex);
            let notify = oneclient_net::ResponseNotifyOptions::standalone(&label).with_id(progress_id);
            oneclient_net::download_verified(
                &state.services.requester, &events, update.download_url.as_str(), &file,
                Some(&checksum), size, Some(notify),
            ).await?;
            let bytes = tokio::fs::read(&file).await?;
            let signature = base64::engine::general_purpose::STANDARD.decode(&update.signature)?;
            let key = base64::engine::general_purpose::STANDARD.decode(&update.config.pubkey)?;
            let signature = minisign_verify::Signature::decode(std::str::from_utf8(&signature)?)?;
            let key = minisign_verify::PublicKey::decode(std::str::from_utf8(&key)?)?;
            key.verify(&bytes, &signature, true)?;
            polyio::remove_file(&file).await?;
            bytes
        } else {
            let update = update.clone();
            tokio::task::spawn_blocking(move || -> anyhow::Result<_> {
        let downloaded = Cell::new(0u64);
        let last_sent = Cell::new(0u64);

        let bytes = update.download_extended(
            |chunk, total| {
                let now = downloaded.get() + chunk as u64;
                downloaded.set(now);
                let total = total.unwrap_or(0);

                if now == chunk as u64
                    || (total > 0 && now >= total)
                    || now - last_sent.get() >= PROGRESS_STEP
                {
                    last_sent.set(now);
                    progress_events.progress(progress_id, &label, now, total);
                }
            },
            || {},
        )?;

        let total = downloaded.get().max(1);
        progress_events.progress(progress_id, &label, total, total);

                Ok(bytes)
            }).await??
        };
        let state = crate::launcher::state().ok();
        let _launch = if let Some(state) = &state {
            let launch = state.games.launch_slot().await;
            anyhow::ensure!(state.games.active_ids().is_empty(), t("oneclient.updater.close_game"));
            Some(launch)
        } else {
            None
        };
        tokio::task::spawn_blocking(move || update.install(bytes)).await??;

        // Converts the same download card into its finished state rather than adding a second
        events.finish_progress(
            progress_id,
            t("oneclient.updater.finished.title"),
            tf("oneclient.updater.finished.body", &[&version]),
        );
        Ok(())
    }
    .await;
    if let Err(err) = result {
        events.fail_progress(
            progress_id,
            t("oneclient.updater.check_failed"),
            err.to_string(),
        );
        return Err(err);
    }

    tracing::info!("update installed; restart to apply");
    Ok(())
}

fn installer_content_identity(update: &Update) -> Option<(u64, polyio::Checksum)> {
    let name = update.download_url.path_segments()?.next_back()?.strip_suffix("-setup.exe")?;
    let (stem, digest) = name.rsplit_once('-')?;
    let (_, size) = stem.rsplit_once('-')?;
    let size: u64 = size.parse().ok()?;
    let checksum = polyio::Checksum::sha256(digest);
    (checksum.is_well_formed() && (1..=256 * 1024 * 1024).contains(&size))
        .then_some((size, checksum))
}
