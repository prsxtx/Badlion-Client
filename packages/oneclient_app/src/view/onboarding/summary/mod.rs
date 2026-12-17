use freya::prelude::*;
use freya::router::RouterContext;
use oneclient_core::clusters::Cluster;
use oneclient_core::images::BACKGROUND_IMAGE_EDGE;
use oneclient_core::{ImportTarget, MigrationSource};

use crate::components::ART_PREVIEW_EDGE;
use crate::hooks::{
    Actions, cluster_art_url, invalidate_cluster_queries, migration_detection, settled_or_loading,
    try_default_account, use_clusters, use_current_account, use_dispatch, use_migration,
    use_onboarding_selection, use_settings_snapshot,
};
use crate::i18n::t;
use crate::routes::Route;
use crate::theme::theme_display_name;
use crate::utils::{home_cluster, sort_clusters_for_home};
use crate::view::onboarding::matching_new_cluster_id;

mod view;
use view::{SummaryView, summary_view};

#[derive(PartialEq)]
pub struct OnboardingSummary;

impl Component for OnboardingSummary {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let clusters_query = use_clusters();
        let migration_query = use_migration();
        let selection = use_onboarding_selection();
        let settings = use_settings_snapshot().settings;
        let account_query = use_current_account();

        let mut finishing = use_state(|| false);
        let loaded = settled_or_loading(&clusters_query);
        let ready = loaded.is_some();
        let clusters = loaded.unwrap_or_default();
        let language = selection.language.read().clone();
        let reduce_motion = *selection.reduce_motion.read();
        let account_name = try_default_account(&account_query)
            .map(|account| account.username.clone())
            .unwrap_or_else(|| t("oneclient.onboarding.summary.not_signed_in").to_string());

        let import_dispatch = dispatch.clone();
        let import_folder = selection.import_folder;
        let import_dedicated = selection.import_dedicated;
        let import_detection = migration_detection(&migration_query);

        let migration_summary = import_detection.as_ref().map(|detection| {
            let source_name = detection.source.display_name().to_string();
            let is_vanilla = detection.source == MigrationSource::Vanilla;
            match import_folder.read().clone() {
                Some(folder) => {
                    let dedicated = !is_vanilla
                        && *import_dedicated.read()
                        && detection
                            .instances
                            .iter()
                            .find(|c| c.folder_name == folder)
                            .and_then(|inst| matching_new_cluster_id(inst, &clusters))
                            .is_some();
                    let target = if dedicated {
                        t("oneclient.onboarding.migration.target.dedicated.title")
                    } else {
                        t("oneclient.onboarding.migration.target.shared.title")
                    };
                    let files = if is_vanilla {
                        t("oneclient.onboarding.summary.minecraft_folder").to_string()
                    } else {
                        folder
                    };
                    (source_name, files, target.to_string())
                }
                None => (
                    source_name,
                    t("oneclient.onboarding.summary.no_files").to_string(),
                    String::new(),
                ),
            }
        });

        let finish_clusters = clusters.clone();
        let finish_versions: Vec<_> = clusters.iter().map(|cluster| cluster.mc_version.clone()).collect();

        summary_view(
            SummaryView {
                clusters: &clusters,
                language: &language,
                theme: theme_display_name(&settings.theme),
                reduce_motion,
                parallax: settings.dynamic_background_enabled,
                account_name,
                migration: migration_summary,
                ready,
                finishing: *finishing.read(),
            },
            move |_| {
                if *finishing.peek() {
                    return;
                }

                finishing.set(true);
                if let (Some(detection), Some(folder)) =
                    (import_detection.as_ref(), import_folder.peek().clone())
                {
                    let target = if detection.source != MigrationSource::Vanilla
                        && *import_dedicated.peek()
                    {
                        detection
                            .instances
                            .iter()
                            .find(|cluster| cluster.folder_name == folder)
                            .and_then(|instance| matching_new_cluster_id(instance, &finish_clusters))
                            .map(|new_cluster_id| ImportTarget::Dedicated { new_cluster_id })
                            .unwrap_or(ImportTarget::Shared)
                    } else {
                        ImportTarget::Shared
                    };
                    import_dispatch.import_launcher(detection.source, folder, target);
                }
                finish_setup(finish_versions.clone(), dispatch.clone());
            },
        )
        .into_element()
    }
}

fn finish_setup(versions: Vec<String>, dispatch: Actions) {
    spawn(async move {
        invalidate_cluster_queries().await;

        let _ = tokio::time::timeout(std::time::Duration::from_secs(30), warm_home_art()).await;

        for version in versions {
            dispatch.record_seen_version(version);
        }

        dispatch.mark_onboarding_seen();
        let _ = RouterContext::get().replace(Route::Home {});
    });
}

const HOME_ART_CLUSTERS: usize = 3;

async fn warm_home_art() {
    let Ok(state) = crate::launcher::state() else {
        return;
    };
    let clusters = match state.clusters.list().await {
        Ok(clusters) => oneclient_core::managed_client::visible_clusters(clusters),
        Err(err) => {
            tracing::debug!("could not list clusters to warm home art: {err}");
            return;
        }
    };

    let meta_url_base = &state.services.requester.config().meta_url_base;
    let (list, arts) = tokio::join!(
        state.versions.metadata(meta_url_base),
        state.versions.arts(meta_url_base),
    );
    let art_url = |cluster: &Cluster| {
        cluster
            .cover_file()
            .is_none()
            .then(|| cluster_art_url(cluster, &list, &arts))
            .flatten()
    };

    let background = home_cluster(&clusters, None).and_then(art_url);
    let mut warms: Vec<(String, &[u32])> = sort_clusters_for_home(clusters.clone())
        .iter()
        .take(HOME_ART_CLUSTERS)
        .filter_map(art_url)
        .filter(|url| Some(url) != background.as_ref())
        .map(|url| (url, &[ART_PREVIEW_EDGE][..]))
        .collect();
    warms.sort();
    warms.dedup();
    warms.extend(background.map(|url| (url, &[ART_PREVIEW_EDGE, BACKGROUND_IMAGE_EDGE][..])));

    let net = &state.services.requester;
    let results = futures_util::future::join_all(
        warms
            .iter()
            .map(|(url, edges)| state.images.prefetch(net, url, edges)),
    )
    .await;
    for ((url, _), result) in warms.iter().zip(results) {
        if let Err(err) = result {
            tracing::debug!("home art warm failed for {url}: {err}");
        }
    }
}

