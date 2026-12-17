use freya::{
    prelude::*,
    router::{RouterContext, use_route},
};

use crate::{
    Route,
    components::{Avatar, Button, Icon, IconType},
    hooks::{
        settled_or_loading, try_default_account, use_active_cluster_id, use_browser_type,
        use_chat_allowed, use_chat_unread, use_clusters, use_current_account, use_dispatch,
        use_notifications_snapshot,
    },
    i18n::t,
    theme::{colors, rounded, text_size},
    utils::default_cluster,
};

const CYAN: Color = Color::from_rgb(39, 203, 236);
const RAIL: Color = Color::from_rgb(22, 22, 22);
const MUTED: Color = Color::from_rgb(151, 151, 151);
pub(crate) const APP_TITLEBAR_HEIGHT: f32 = 36.;

#[derive(PartialEq)]
pub struct Navbar {
    pub(crate) compact: State<bool>,
}

impl Component for Navbar {
    fn render(&self) -> impl IntoElement {
        let route = use_route::<Route>();
        let admin = crate::hooks::use_admin_access();
        let browse = browse_target();
        let mut compact = self.compact;
        let compact_now = *compact.read();
        let left = if compact_now { 54. } else { 184. };

        let mut rail = rect()
            .vertical()
            .width(Size::fill())
            .padding(Gaps::new(0., 12., 12., 12.))
            .spacing(4.)
            .child(
                rect()
                    .width(Size::fill())
                    .height(Size::px(89.))
                    .center()
                    .child(Icon::new(IconType::IconLogo).size(if compact_now { 29. } else { 48. }))
                    .child(
                        rect()
                            .position(Position::new_absolute().top(0.).right(0.))
                            .child(
                                Button::new()
                                    .ghost()
                                    .icon()
                                    .width(Size::px(22.))
                                    .height(Size::px(22.))
                                    .alt(if compact_now {
                                        "Expand navigation"
                                    } else {
                                        "Collapse navigation"
                                    })
                                    .on_press(move |_| compact.set(!compact_now))
                                    .child(
                                        Icon::new(if compact_now {
                                            IconType::ArrowRight
                                        } else {
                                            IconType::ArrowLeft
                                        })
                                        .size(12.),
                                    ),
                            ),
                    ),
            )
            .child(nav_route(
                t("oneclient.home.play"),
                IconType::Play,
                Route::Home {},
                route == Route::Home {},
                compact_now,
            ))
            .child(nav_route(
                "News",
                IconType::Announcement01,
                Route::SettingsChangelog {},
                route == Route::SettingsChangelog {},
                compact_now,
            ))
            .child(nav_url(
                "Premium+",
                IconType::IconLogo,
                "https://store.badlion.net/",
                compact_now,
            ))
            .child(nav_route(
                "Store",
                IconType::Brush01,
                Route::Wardrobe {},
                route == Route::Wardrobe {},
                compact_now,
            ))
            .child(nav_url(
                "Help",
                IconType::HelpCircle,
                "https://support.lunarclient.com/",
                compact_now,
            ))
            .child(nav_url(
                "Report",
                IconType::AlertCircle,
                "https://support.lunarclient.com/",
                compact_now,
            ))
            .child(nav_route(
                "Settings",
                IconType::Settings01,
                Route::SettingsMinecraft {},
                matches!(
                    route,
                    Route::SettingsMinecraft {}
                        | Route::SettingsLauncher {}
                        | Route::SettingsAppearance {}
                        | Route::SettingsThemeEditor {}
                        | Route::SettingsAccounts {}
                        | Route::SettingsJava {}
                        | Route::SettingsStorage {}
                        | Route::SettingsLanguage {}
                        | Route::SettingsApis {}
                        | Route::SettingsDeveloper {}
                ),
                compact_now,
            ))
            .child(nav_route(
                t("oneclient.routes.clusters"),
                IconType::DotsGrid,
                Route::Clusters {},
                route == Route::Clusters {},
                compact_now,
            ))
            .child(nav_route(
                "BAC",
                IconType::ClipboardCheck,
                Route::Bac {},
                route == Route::Bac {},
                compact_now,
            ));
        if admin {
            rail = rail.child(nav_route(
                t("oneclient.components.navbar.browse"),
                IconType::SearchMd,
                browse,
                matches!(route, Route::Browser { .. }),
                compact_now,
            ));
        }
        rect()
            .width(Size::px(left))
            .height(Size::fill())
            .layer(Layer::OverlayLevel(2))
            .background(RAIL)
            .child(
                ScrollView::new()
                    .width(Size::fill())
                    .height(Size::fill())
                    .child(rail),
            )
    }
}

pub(crate) fn app_titlebar() -> impl IntoElement {
    rect()
        .width(Size::fill())
        .height(Size::px(APP_TITLEBAR_HEIGHT))
        .layer(Layer::OverlayLevel(2))
        .background(RAIL)
        .horizontal()
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .child(
            rect()
                .window_drag()
                .width(Size::flex(1.))
                .height(Size::fill()),
        )
        .child(super::window_controls_with(Some(Color::WHITE)))
}

fn nav_route(
    label: &'static str,
    icon: IconType,
    route: Route,
    active: bool,
    compact: bool,
) -> Button {
    nav_button(label, icon, active, compact).on_press(move |_| {
        let _ = RouterContext::get().push(route.clone());
    })
}

fn nav_url(label: &'static str, icon: IconType, url: &'static str, compact: bool) -> Button {
    nav_button(label, icon, false, compact).on_press(move |_| crate::platform::open_url(url))
}

fn nav_button(label: &'static str, icon: IconType, active: bool, compact: bool) -> Button {
    let fg = if active { Color::WHITE } else { MUTED };
    let button = Button::new()
        .ghost()
        .width(Size::fill())
        .height(Size::px(42.))
        .main_align(Alignment::Start)
        .padding(Gaps::new_symmetric(0., if compact { 4. } else { 8. }))
        .spacing(10.)
        .font_size(text_size(14.))
        .foreground(Some(fg))
        .alt(label)
        .child(
            Icon::new(icon)
                .color(if active { CYAN } else { Color::WHITE })
                .size(19.),
        );
    if compact {
        button.tooltip(label)
    } else {
        button.text(label)
    }
}

fn browse_target() -> Route {
    let clusters = settled_or_loading(&use_clusters()).unwrap_or_default();
    let active = *use_active_cluster_id().read();
    let package_type = use_browser_type().read().clone();
    match default_cluster(clusters, active) {
        Some(cluster) => Route::Browser {
            cluster_id: cluster.id,
            package_type: crate::view::app::browser::browsable_type(&package_type, &cluster),
            pick_cluster: true,
        },
        None => Route::Clusters {},
    }
}

#[derive(PartialEq)]
pub(crate) struct SocialRail;

impl Component for SocialRail {
    fn render(&self) -> impl IntoElement {
        let current_account = use_current_account();
        let dispatch = use_dispatch();
        let unread = use_notifications_snapshot().unread_count();
        let unread_chats = use_chat_unread();
        let chat_allowed = use_chat_allowed();
        let account_uuid = try_default_account(&current_account)
            .map(|account| account.id.to_string())
            .unwrap_or_else(|| uuid::Uuid::nil().to_string());
        let socials = dispatch.clone();
        let notifs = dispatch.clone();
        rect()
            .vertical()
            .width(Size::px(86.))
            .height(Size::fill())
            .layer(Layer::OverlayLevel(2))
            .cross_align(Alignment::Center)
            .padding(Gaps::new(4., 0., 18., 0.))
            .spacing(8.)
            .background(RAIL)
            .child(
                super::navbar_button(Some(Color::WHITE))
                    .height(Size::px(52.))
                    .width(Size::px(52.))
                    .alt(t("oneclient.components.account_switcher.title"))
                    .tooltip(t("oneclient.components.account_switcher.title"))
                    .padding(0.)
                    .on_press(move |_| dispatch.toggle_account_switcher())
                    .child(
                        Avatar::new(account_uuid)
                            .width(Size::px(44.))
                            .height(Size::px(44.)),
                    ),
            )
            .child(
                super::navbar_button(Some(Color::WHITE))
                    .alt(t("oneclient.components.navbar.notifications"))
                    .tooltip(t("oneclient.components.navbar.notifications"))
                    .child(notification_bell(unread))
                    .on_press(move |_| notifs.toggle_notification_center()),
            )
            .maybe_child(chat_allowed.then(|| {
                super::navbar_button(Some(Color::WHITE))
                    .tooltip(t("oneclient.components.navbar.social"))
                    .child(social_icon(unread_chats))
                    .on_press(move |_| socials.toggle_social())
            }))
            .maybe_child(chat_allowed.then(|| {
                super::navbar_button(Some(Color::WHITE))
                    .alt("Chat")
                    .child(Icon::new(IconType::MessageTextSquare01).size(20.))
                    .on_press(|_| crate::view::chat::open_chat_window())
            }))
    }
}

fn social_icon(unread: bool) -> impl IntoElement {
    rect()
        .width(Size::px(20.))
        .height(Size::px(20.))
        .child(Icon::new(IconType::Users01).size(20.))
        .maybe_child(unread.then(|| {
            rect()
                .position(Position::new_absolute().top(-2.).right(-2.))
                .width(Size::px(8.))
                .height(Size::px(8.))
                .corner_radius(rounded(4.))
                .background(colors::brand())
                .layer(Layer::Relative(3))
                .into_element()
        }))
}

fn notification_bell(unread: usize) -> impl IntoElement {
    rect()
        .width(Size::px(20.))
        .height(Size::px(20.))
        .child(Icon::new(IconType::Bell01).size(20.))
        .maybe_child((unread > 0).then(|| {
            rect()
                .position(Position::new_absolute().top(-4.).right(-4.))
                .width(Size::px(16.))
                .height(Size::px(16.))
                .corner_radius(rounded(8.))
                .background(colors::danger())
                .layer(Layer::Relative(3))
                .center()
                .child(
                    label()
                        .text(if unread > 9 {
                            "9+".to_string()
                        } else {
                            unread.to_string()
                        })
                        .font_size(text_size(10.))
                        .font_weight(FontWeight::SEMI_BOLD)
                        .color(colors::fg_primary()),
                )
                .into_element()
        }))
}
