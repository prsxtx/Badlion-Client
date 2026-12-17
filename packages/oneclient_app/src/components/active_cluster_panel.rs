use freya::prelude::*;
use freya::router::RouterContext;
use oneclient_core::clusters::Cluster;
use oneclient_events::LaunchStage;

use crate::components::{AssetImage, Button, Dropdown, Icon, IconType, OverlayPopup};
use crate::hooks::{
    settled_or_loading, use_active_cluster_id, use_clusters, use_dispatch, use_game_snapshot,
    use_launcher,
};
use crate::i18n::{t, tf};
use crate::routes::Route;
use crate::theme::{colors, rounded, text_size};
use crate::utils::version_sort_key;
use crate::view::app::{launch_button_state, launch_syncing, shared_dir_taken};

#[derive(PartialEq)]
pub struct ActiveClusterPanel;

impl Component for ActiveClusterPanel {
    fn render(&self) -> impl IntoElement {
        let clusters_query = use_clusters();
        let mut active_id = use_active_cluster_id();
        let dispatch = use_dispatch();
        let game = use_game_snapshot();
        let launcher = use_launcher();

        let clusters = settled_or_loading(&clusters_query).unwrap_or_default();
        let chosen = *active_id.read();
        let active = chosen
            .and_then(|id| clusters.iter().find(|cluster| cluster.id == id))
            .or_else(|| clusters.first());
        let stage = active
            .and_then(|cluster| game.stage(cluster.id))
            .filter(|stage| stage.is_busy());
        let mut hidden = use_state(|| false);
        let busy = stage.is_some();
        use_side_effect_with_deps(&busy, move |&busy| {
            if !busy {
                hidden.set(false);
            }
        });

        let Some(cluster) = active else {
            return launch_card().child(
                label()
                    .text(t("oneclient.components.active_cluster_panel.empty"))
                    .font_size(text_size(18.))
                    .color(colors::fg_secondary()),
            );
        };
        if chosen != Some(cluster.id) {
            active_id.set(Some(cluster.id));
        }

        let cluster_id = cluster.id;
        let syncing = launch_syncing(&launcher, cluster.uses_bundles());
        let shared_dir_taken = shared_dir_taken(&game, &clusters, cluster_id);
        let (status, enabled) = launch_button_state(&game, cluster_id, syncing, shared_dir_taken);
        let launch = t("oneclient.app.launch.launch");
        let play = if syncing && status == launch {
            t("oneclient.app.launch.syncing")
        } else if status == launch {
            t("oneclient.home.play")
        } else {
            status
        };

        let versions = picker_versions(&clusters);
        let ids: Vec<_> = versions.iter().map(|version| version.id).collect();
        let current = ids.iter().position(|&id| id == cluster_id).unwrap_or(0);
        let labels = versions
            .iter()
            .enumerate()
            .map(|(index, version)| {
                if index == 0 {
                    tf("oneclient.home.latest_version", &[&version.mc_version])
                } else {
                    version.mc_version.clone()
                }
            })
            .collect();

        launch_card()
            .child(
                rect()
                    .horizontal()
                    .width(Size::fill())
                    .content(Content::Flex)
                    .spacing(8.)
                    .cross_align(Alignment::Center)
                    .child(
                        Dropdown::new(cluster.mc_version.clone(), labels)
                            .caption(t("oneclient.home.version"))
                            .selected_index(current)
                            .outlined()
                            .width(Size::flex(1.0))
                            .height(Size::px(38.))
                            .on_select(move |index: usize| {
                                if let Some(&id) = ids.get(index) {
                                    active_id.set(Some(id));
                                }
                            }),
                    )
                    .child(
                        Button::new()
                            .secondary()
                            .icon()
                            .width(Size::px(38.))
                            .height(Size::px(38.))
                            .tooltip(t("oneclient.components.active_cluster_panel.settings"))
                            .on_press(move |_| {
                                let _ = RouterContext::get()
                                    .push(Route::ClusterSettings { cluster_id });
                            })
                            .child(Icon::new(IconType::Settings01).size(18.)),
                    ),
            )
            .child(
                Button::new()
                    .primary()
                    .width(Size::fill())
                    .height(Size::px(64.))
                    .corner_radius(rounded(10.))
                    .font_size(text_size(if enabled { 33. } else { 23. }))
                    .font_weight(FontWeight::BOLD)
                    .foreground(Some(Color::WHITE))
                    .enabled(enabled || busy)
                    .on_press(move |_| {
                        if busy {
                            hidden.set(false);
                        } else if enabled {
                            dispatch.launch_cluster(cluster_id);
                        }
                    })
                    .text(play.to_uppercase()),
            )
            .maybe_child(stage.filter(|_| !*hidden.read()).map(|phase| {
                launch_status(phase, status, &cluster.mc_version, hidden).into_element()
            }))
    }
}

fn launch_card() -> Rect {
    rect()
        .vertical()
        .width(Size::fill())
        .max_width(Size::px(346.))
        .spacing(8.)
}

const CYAN: Color = Color::from_rgb(39, 203, 236);

fn launch_status(
    stage: LaunchStage,
    status: &'static str,
    version: &str,
    mut hidden: State<bool>,
) -> impl IntoElement {
    let phases = [
        ("oneclient.app.launch.waiting", LaunchStage::Waiting),
        ("oneclient.app.launch.checking", LaunchStage::Checking),
        ("oneclient.app.launch.downloading", LaunchStage::Downloading),
        ("oneclient.app.launch.launching", LaunchStage::Launching),
    ];
    let current = phases.iter().position(|(_, phase)| *phase == stage);
    let close_text = t("oneclient.common.close");
    let banner = rect()
        .width(Size::fill())
        .height(Size::px(172.))
        .overflow(Overflow::Clip)
        .child(AssetImage::new("reference/launch-landscape.webp", 172.).wide())
        .child(
            rect()
                .position(Position::new_absolute().top(46.).left(24.))
                .vertical()
                .spacing(8.)
                .child(Icon::new(IconType::Rocket02).color(CYAN).size(24.))
                .child(
                    label()
                        .text(t("oneclient.app.launch.launching_minecraft"))
                        .font_size(text_size(25.))
                        .font_weight(FontWeight::BOLD)
                        .color(Color::WHITE),
                )
                .child(
                    label()
                        .text(format!("Minecraft {version}"))
                        .font_size(text_size(14.))
                        .color(Color::from_rgb(204, 229, 241)),
                ),
        )
        .child(
            rect()
                .position(Position::new_absolute().right(10.).top(9.))
                .child(
                    Button::new()
                        .ghost()
                        .icon()
                        .alt(close_text)
                        .foreground(Some(Color::WHITE))
                        .on_press(move |_| hidden.set(true))
                        .child(Icon::new(IconType::XClose).size(20.)),
                ),
        );
    let phase_track = rect()
        .horizontal()
        .width(Size::fill())
        .content(Content::Flex)
        .spacing(8.)
        .children(phases.into_iter().enumerate().map(|(index, (key, _))| {
            let reached = current.is_some_and(|active| index <= active);
            let active = Some(index) == current;
            rect()
                .vertical()
                .width(Size::flex(1.))
                .spacing(7.)
                .child(
                    rect()
                        .width(Size::fill())
                        .height(Size::px(4.))
                        .corner_radius(rounded(2.))
                        .background(if reached {
                            CYAN
                        } else {
                            colors::component_border()
                        }),
                )
                .child(
                    label()
                        .text(t(key))
                        .max_lines(1)
                        .font_size(text_size(12.))
                        .color(if active {
                            colors::fg_primary()
                        } else {
                            colors::fg_secondary()
                        }),
                )
        }));

    OverlayPopup::new()
        .on_close(move |_| hidden.set(true))
        .child(
            rect()
                .width(Size::window_percent(100.))
                .height(Size::window_percent(100.))
                .center()
                .child(
                    rect()
                        .vertical()
                        .width(Size::px(640.))
                        .max_width(Size::window_percent(90.))
                        .background(colors::page_elevated())
                        .border(crate::ui::border_all_color(1., colors::component_border()))
                        .corner_radius(rounded(14.))
                        .overflow(Overflow::Clip)
                        .child(banner)
                        .child(
                            rect()
                                .vertical()
                                .width(Size::fill())
                                .padding(22.)
                                .spacing(16.)
                                .child(
                                    rect()
                                        .horizontal()
                                        .width(Size::fill())
                                        .content(Content::Flex)
                                        .cross_align(Alignment::Center)
                                        .child(
                                            label()
                                                .text(status)
                                                .width(Size::flex(1.))
                                                .font_size(text_size(17.))
                                                .font_weight(FontWeight::SEMI_BOLD)
                                                .color(colors::fg_primary()),
                                        )
                                        .child(
                                            Button::new()
                                                .secondary()
                                                .on_press(move |_| hidden.set(true))
                                                .text(t("oneclient.app.launch.hide_progress")),
                                        ),
                                )
                                .child(phase_track),
                        ),
                ),
        )
}

fn picker_versions(clusters: &[Cluster]) -> Vec<&Cluster> {
    let mut versions: Vec<_> = clusters.iter().collect();
    versions.sort_by_key(|cluster| version_sort_key(&cluster.mc_version));
    if versions.len() > 1 {
        versions.rotate_right(1);
    }
    versions
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::view::onboarding::test_support::cluster;

    #[test]
    fn the_version_picker_shows_latest_then_oldest_to_newest() {
        let versions = [
            "26.2", "1.21.10", "26.3", "1.8.9", "26.1.2", "1.21.1", "1.21.11",
        ];
        let clusters = versions.map(|version| Cluster {
            mc_version: version.into(),
            ..cluster(1)
        });
        let shown: Vec<_> = picker_versions(&clusters)
            .into_iter()
            .map(|cluster| cluster.mc_version.as_str())
            .collect();
        assert_eq!(
            shown,
            [
                "26.3", "1.8.9", "1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2"
            ]
        );
    }
}
