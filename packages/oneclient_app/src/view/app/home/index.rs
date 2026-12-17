use bytes::Bytes;
use freya::prelude::*;
use freya::router::RouterContext;

use crate::components::{ActiveClusterPanel, Button, Icon, IconType, LobbyHeroChip};
use crate::i18n::t;
use crate::layout::ParallaxArt;
use crate::routes::Route;
use crate::theme::{rounded, text_size};

#[derive(PartialEq)]
pub struct Home;

impl Component for Home {
    fn render(&self) -> impl IntoElement {
        let window_height = Platform::get().current_window().root_size.read().height;
        let controls_top = ((window_height - 385.) * 0.76).clamp(155., 520.);
        let art = Bytes::from_static(include_bytes!(
            "../../../../assets/reference/portal-background.webp"
        ));

        rect()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .child(ParallaxArt {
                art_bytes: art,
                fade_opacity: 1.,
                parallax_enabled: false,
                horizontal_anchor: 1.,
            })
            .child(
                ScrollView::new()
                    .width(Size::fill())
                    .height(Size::fill())
                    .child(
                        rect()
                            .vertical()
                            .width(Size::fill())
                            .cross_align(Alignment::Center)
                            .padding(Gaps::new(controls_top, 24., 36., 24.))
                            .spacing(22.)
                            .child(ActiveClusterPanel)
                            .child(VersionShortcuts)
                            .child(LobbyHeroChip),
                    ),
            )
    }
}

#[derive(PartialEq)]
struct VersionShortcuts;

impl Component for VersionShortcuts {
    fn render(&self) -> impl IntoElement {
        use crate::components::DynamicArt;
        use crate::hooks::{settled_or_loading, use_active_cluster_id, use_clusters};
        let clusters = settled_or_loading(&use_clusters()).unwrap_or_default();
        let mut active = use_active_cluster_id();
        let selected = *active.read();
        rect()
            .horizontal()
            .cross_align(Alignment::Center)
            .spacing(8.)
            .children(clusters.into_iter().take(7).map(|cluster| {
                let id = cluster.id;
                rect()
                    .key(id)
                    .width(Size::px(60.))
                    .height(Size::px(60.))
                    .corner_radius(rounded(8.))
                    .overflow(Overflow::Clip)
                    .a11y_role(AccessibilityRole::Button)
                    .a11y_alt(cluster.mc_version.clone())
                    .cursor(CursorIcon::Pointer)
                    .on_press(move |_| active.set(Some(id)))
                    .border(crate::ui::border_all_color(
                        2.,
                        if selected == Some(id) {
                            Color::from_rgb(39, 203, 236)
                        } else {
                            Color::from_rgb(65, 65, 65)
                        },
                    ))
                    .child(DynamicArt::for_cluster(&cluster))
                    .child(
                        rect()
                            .width(Size::fill())
                            .position(Position::new_absolute().bottom(0.).left(0.))
                            .background(Color::from_argb(190, 0, 0, 0))
                            .center()
                            .child(
                                label()
                                    .text(cluster.mc_version)
                                    .font_size(text_size(11.))
                                    .color(Color::WHITE),
                            ),
                    )
            }))
            .child(
                Button::new()
                    .secondary()
                    .width(Size::px(60.))
                    .height(Size::px(60.))
                    .alt(t("oneclient.routes.clusters"))
                    .on_press(|_| {
                        let _ = RouterContext::get().push(Route::Clusters {});
                    })
                    .child(Icon::new(IconType::Settings01).size(20.)),
            )
    }
}
