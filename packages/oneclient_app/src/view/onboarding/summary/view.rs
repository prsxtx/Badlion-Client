use freya::prelude::*;
use freya::router::RouterContext;
use oneclient_core::Cluster;

use crate::components::{ART_PREVIEW_EDGE, Button, DynamicArt, Icon, IconType, ScrollArea};
use crate::i18n::t;
use crate::routes::Route;
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;
use crate::view::onboarding::{onboarding_illustration, onboarding_slide, step_heading};

pub(super) struct SummaryView<'a> {
    pub clusters: &'a [Cluster],
    pub language: &'a str,
    pub theme: String,
    pub reduce_motion: bool,
    pub parallax: bool,
    pub account_name: String,
    pub migration: Option<(String, String, String)>,
    pub ready: bool,
    pub finishing: bool,
}

pub(super) fn summary_view(
    view: SummaryView<'_>,
    on_finish: impl FnMut(Event<PressEventData>) + 'static,
) -> impl IntoElement {
    let SummaryView {
        clusters,
        language,
        theme,
        reduce_motion,
        parallax,
        account_name,
        migration,
        ready,
        finishing,
    } = view;

    let version_rows: Vec<Element> = clusters
        .iter()
        .map(|cluster| summary_line(&cluster.name, ""))
        .collect();

    let migration_section: Element = match migration {
        Some((source, folder, target)) => {
            let mut rows = vec![
                summary_line(t("oneclient.onboarding.summary.migration.from"), &source),
                summary_line(t("oneclient.onboarding.summary.migration.files"), &folder),
            ];
            if !target.is_empty() {
                rows.push(summary_line(
                    t("oneclient.onboarding.summary.migration.destination"),
                    &target,
                ));
            }
            summary_section(
                t("oneclient.onboarding.summary.migration.title"),
                None,
                rows,
            )
            .into_element()
        }
        None => rect().into_element(),
    };

    let content = rect()
        .vertical()
        .width(Size::fill())
        .height(Size::flex(1.0))
        .content(Content::Flex)
        .spacing(20.)
        .child(step_heading(
            t("oneclient.onboarding.summary.title"),
            t("oneclient.onboarding.summary.subtitle"),
        ))
        .child(
            ScrollArea::new()
                .width(Size::fill())
                .height(Size::flex(1.0))
                .spacing(20.)
                .child(summary_section(
                    t("oneclient.onboarding.summary.general.title"),
                    None,
                    vec![
                        summary_line(t("oneclient.onboarding.summary.general.language"), language),
                        summary_line(
                            t("oneclient.onboarding.summary.general.account"),
                            &account_name,
                        ),
                    ],
                ))
                .child(migration_section)
                .child(summary_section(
                    t("oneclient.onboarding.summary.accessibility.title"),
                    None,
                    vec![
                        summary_line(
                            t("oneclient.onboarding.summary.accessibility.theme"),
                            &theme,
                        ),
                        summary_line(
                            t("oneclient.onboarding.summary.accessibility.animations"),
                            if reduce_motion {
                                t("oneclient.common.off")
                            } else {
                                t("oneclient.common.on")
                            },
                        ),
                        summary_line(
                            t("oneclient.onboarding.summary.accessibility.parallax"),
                            if parallax {
                                t("oneclient.common.on")
                            } else {
                                t("oneclient.common.off")
                            },
                        ),
                    ],
                ))
                .child(summary_section(
                    t("oneclient.onboarding.summary.versions.title"),
                    Some(t("oneclient.onboarding.summary.versions.note")),
                    if version_rows.is_empty() {
                        vec![summary_line(
                            t("oneclient.onboarding.summary.versions.empty"),
                            "",
                        )]
                    } else {
                        version_rows
                    },
                )),
        );

    rect()
        .vertical()
        .width(Size::fill())
        .height(Size::fill())
        .content(Content::Flex)
        .child(onboarding_slide(
            rect()
                .horizontal()
                .width(Size::fill())
                .height(Size::fill())
                .content(Content::Flex)
                .child(
                    rect()
                        .width(Size::flex(1.0))
                        .height(Size::fill())
                        .center()
                        .padding(Gaps::new_all(48.))
                        .child(onboarding_illustration(IconType::OnboardingComplete)),
                )
                .child(
                    rect()
                        .vertical()
                        .width(Size::flex(1.0))
                        .height(Size::fill())
                        .content(Content::Flex)
                        .padding(Gaps::new(48., 80., 24., 24.))
                        .child(content),
                ),
        ))
        .child(
            rect()
                .horizontal()
                .width(Size::fill())
                .main_align(Alignment::End)
                .cross_align(Alignment::Center)
                .spacing(12.)
                .padding(Gaps::new(0., 40., 32., 40.))
                .child(
                    Button::new()
                        .secondary()
                        .width(Size::px(128.))
                        .enabled(!finishing)
                        .on_press(move |_| {
                            let _ = RouterContext::get().replace(Route::OnboardingPreferences {});
                        })
                        .text(t("oneclient.common.back")),
                )
                .child(
                    Button::new()
                        .primary()
                        .width(Size::px(160.))
                        .enabled(ready && !finishing)
                        .on_press(on_finish)
                        .text(t("oneclient.onboarding.summary.finish"))
                        .child(Icon::new(IconType::Check).size(16.)),
                ),
        )
        .child(prefetch_art(clusters))
}

fn prefetch_art(clusters: &[Cluster]) -> impl IntoElement {
    rect()
        .horizontal()
        .width(Size::fill())
        .height(Size::px(1.))
        .overflow(Overflow::Clip)
        .opacity(0.)
        .interactive(false)
        .children(clusters.iter().map(|cluster| {
            rect()
                .width(Size::px(1.))
                .height(Size::px(1.))
                .child(DynamicArt::for_cluster(cluster).max_edge(ART_PREVIEW_EDGE))
                .into_element()
        }))
        .into_element()
}

fn summary_section(title: &str, note: Option<&str>, rows: Vec<Element>) -> impl IntoElement {
    rect()
        .vertical()
        .width(Size::fill())
        .spacing(8.)
        .child(
            label()
                .text(title.to_string())
                .font_size(text_size(13.))
                .font_weight(FontWeight::SEMI_BOLD)
                .color(colors::fg_secondary()),
        )
        .maybe_child(note.map(|text| {
            label()
                .text(text.to_string())
                .font_size(text_size(11.))
                .color(colors::fg_secondary())
                .into_element()
        }))
        .child(
            rect()
                .vertical()
                .width(Size::fill())
                .spacing(2.)
                .corner_radius(rounded(12.))
                .background(colors::page_elevated())
                .border(border_all_color(1., colors::component_border()))
                .padding(Gaps::new_symmetric(6., 4.))
                .children(rows),
        )
        .into_element()
}

fn summary_line(label_text: &str, value: &str) -> Element {
    rect()
        .horizontal()
        .width(Size::fill())
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .padding(Gaps::new_symmetric(10., 12.))
        .child(
            rect().width(Size::flex(1.0)).child(
                label()
                    .text(label_text.to_string())
                    .font_size(text_size(14.))
                    .color(colors::fg_primary()),
            ),
        )
        .child(
            label()
                .text(value.to_string())
                .font_size(text_size(14.))
                .font_weight(FontWeight::MEDIUM)
                .color(colors::fg_primary()),
        )
        .into_element()
}
