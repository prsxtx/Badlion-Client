use crate::components::{Icon, IconType, toggle_controlled};
use crate::hooks::{query_error, settled_or_loading};
use crate::theme::{colors, rounded, text_size};
use freya::prelude::*;
use freya::query::{QueriesStorage, Query, QueryCapability, UseQuery, use_query};
use oneclient_core::local_addons::LocalAddon;
use std::time::Duration;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub(super) struct SativaQuery;

impl QueryCapability for SativaQuery {
    type Ok = Option<LocalAddon>;
    type Err = String;
    type Keys = i64;
    async fn run(&self, cluster_id: &i64) -> Result<Self::Ok, Self::Err> {
        let state = crate::launcher::state().map_err(|e| e.to_string())?;
        oneclient_core::local_addons::sativa_status(&state, *cluster_id)
            .await
            .map_err(|e| e.to_string())
    }
}

pub(super) fn use_sativa(cluster_id: Option<i64>) -> UseQuery<SativaQuery> {
    use_query(
        Query::new(cluster_id, SativaQuery)
            .stale_time(Duration::from_secs(1))
            .interval_time(Duration::from_secs(3)),
    )
}

pub(super) fn sativa_item(query: &UseQuery<SativaQuery>) -> Option<LocalAddon> {
    query_error(query)
        .map(|problem| LocalAddon {
            enabled: false,
            problem: Some(problem),
        })
        .or_else(|| settled_or_loading(query).flatten())
}

#[derive(PartialEq)]
pub(super) struct SativaRow {
    pub cluster_id: i64,
    pub addon: LocalAddon,
    pub locked: bool,
}

impl Component for SativaRow {
    fn render(&self) -> impl IntoElement {
        let cluster_id = self.cluster_id;
        let enabled = self.addon.enabled;
        let mut busy = use_state(|| false);
        let mut error = use_state(|| None::<String>);
        let blocked = self.locked || self.addon.problem.is_some() || *busy.read();
        let problem = self.addon.problem.clone().or_else(|| error.read().clone());
        rect().horizontal().width(Size::fill()).padding(Gaps::new_all(14.))
            .content(Content::Flex)
            .spacing(14.).cross_align(Alignment::Center).corner_radius(rounded(8.))
            .background(colors::page_elevated())
            .child(Icon::new(IconType::File02).size(28.).color(colors::fg_secondary()))
            .child(rect().vertical().width(Size::flex(1.)).spacing(4.)
                .child(label().text("Sativa v10").font_size(text_size(14.)).font_weight(FontWeight::SEMI_BOLD).color(colors::fg_primary()))
                .child(label().text(problem.unwrap_or_else(|| "Local add-on · Minecraft 1.8.9 · Close the game before changing".into()))
                    .width(Size::fill()).max_lines(2).font_size(text_size(12.)).color(colors::fg_secondary())))
            .child(toggle_controlled(enabled, (move |()| {
                if blocked || *busy.peek() { return; }
                busy.set(true);
                error.set(None);
                spawn_in_window(async move {
                    let result = async {
                        let state = crate::launcher::state().map_err(|e| e.to_string())?;
                        oneclient_core::local_addons::set_sativa_enabled(&state, cluster_id, !enabled)
                            .await.map_err(|e| e.to_string())
                    }.await;
                    if let Err(problem) = result { error.set(Some(problem)); }
                    QueriesStorage::<SativaQuery>::invalidate_matching(cluster_id).await;
                    busy.set(false);
                });
            }).into()).disabled(blocked))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use freya_testing::prelude::*;

    fn fixture() -> impl IntoElement {
        rect()
            .vertical()
            .width(Size::px(760.))
            .height(Size::px(260.))
            .spacing(8.)
            .child(SativaRow {
                cluster_id: 1,
                addon: LocalAddon {
                    enabled: true,
                    problem: None,
                },
                locked: false,
            })
            .child(SativaRow {
                cluster_id: 2,
                addon: LocalAddon {
                    enabled: false,
                    problem: None,
                },
                locked: false,
            })
            .child(SativaRow {
                cluster_id: 3,
                addon: LocalAddon {
                    enabled: false,
                    problem: Some(
                        "Sativa could not be verified. Restore the original local file.".into(),
                    ),
                },
                locked: false,
            })
    }

    #[test]
    fn sativa_row_renders_both_states_and_file_errors() {
        let (mut test, _) = TestingRunner::new(fixture, Size2D::new(760., 260.), |_| {}, 1.0);
        test.animation_clock().disable();
        for _ in 0..4 {
            std::thread::sleep(Duration::from_millis(10));
            test.sync_and_update();
        }
        if let Some(path) = std::env::var_os("BADLION_SATIVA_UI_PROOF") {
            test.render_to_file(path);
        }
        for expected in [
            "Sativa v10",
            crate::i18n::t("oneclient.common.on"),
            crate::i18n::t("oneclient.common.off"),
            "Sativa could not be verified. Restore the original local file.",
        ] {
            assert!(
                test.find(|node, element| Label::try_downcast(element)
                    .filter(|label| label.text.as_ref() == expected)
                    .map(|_| {
                        let area = node.layout().area;
                        area.min_x() >= 0. && area.max_x() <= 760.
                            && area.min_y() >= 0. && area.max_y() <= 260.
                            && area.width() > 0. && area.height() > 0.
                    })) == Some(true),
                "Missing label: {expected}"
            );
        }
    }
}
