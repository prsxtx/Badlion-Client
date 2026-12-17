use chrono::{DateTime, Local};
use freya::prelude::*;
use uuid::Uuid;

use crate::{AppAssets, hooks::{settled_or_loading, use_settings_snapshot, use_titans_account}, i18n::t, theme::{colors, text_size}};

#[derive(PartialEq)]
pub struct AccountRank { pub account: Option<Uuid>, pub details: bool }

impl Component for AccountRank {
    fn render(&self) -> impl IntoElement {
        let query = use_titans_account(self.account);
        let enabled = !use_settings_snapshot().settings.declined_tos;
        let mut now = use_state(|| chrono::Utc::now().timestamp_millis());
        use_hook(move || { spawn(async move {
            loop { tokio::time::sleep(std::time::Duration::from_secs(3)).await; now.set(chrono::Utc::now().timestamp_millis()); }
        }); });
        let _ = *now.read(); // Expiry and freshness update even while a refetch is pending or offline.
        let Some(account) = self.account else { return rect().into_element() };
        let view = settled_or_loading(&query).filter(|value| value.account == account);
        let current = view.as_ref().and_then(|v| v.confirmed.as_ref()).filter(|v| enabled && v.is_fresh());
        let rank = current.map(|v| v.effective_rank()).or_else(|| view.as_ref().and_then(|v| v.cached.as_ref()).map(|v| v.effective_rank(*now.read())));
        let mut row = rect().horizontal().cross_align(Alignment::Center).spacing(5.);
        if let Some(rank) = rank {
            row = rank_badge(rank, current.is_some());
        } else {
            row = row.child(label().text(if !enabled { t("badlion.rank.not_connected") } else if view.is_none() { t("badlion.rank.loading") } else { t("badlion.rank.unconfirmed") })
                .font_size(text_size(12.)).color(colors::fg_secondary()));
        }
        if !self.details { return row.into_element(); }
        let premium = match current {
            Some(value) if value.premium_confirmed() => t("badlion.rank.premium_active"),
            Some(_) => t("badlion.rank.premium_inactive"),
            None => t("badlion.rank.premium_unconfirmed"),
        };
        let mut panel = rect().vertical().spacing(5.).child(row)
            .child(label().text(premium).font_size(text_size(12.)).color(colors::fg_secondary()));
        if let Some(state) = current.map(|c| c.state()).or_else(|| view.as_ref().and_then(|v| v.cached.as_ref()).map(|v| &v.state)) {
            for (prefix, expiry) in [(t("badlion.rank.rank_until"), state.rank_expires_at), (t("badlion.rank.premium_until"), state.premium.expires_at.filter(|v| *v > 0))] {
                if let Some(date) = expiry.and_then(DateTime::from_timestamp_millis) {
                    panel = panel.child(label().text(format!("{prefix} {}", date.with_timezone(&Local).format("%d.%m.%Y %H:%M %:z")))
                        .font_size(text_size(11.)).color(colors::fg_secondary()));
                }
            }
        }
        if let Some(issue) = view.as_ref().and_then(|v| v.issue.as_ref()).filter(|_| enabled) {
            panel = panel.child(label().text(issue.clone()).font_size(text_size(11.)).color(colors::fg_secondary()));
        }
        panel.into_element()
    }
}

fn rank_badge(rank: oneclient_polyplus::titans::Rank, confirmed: bool) -> Rect {
    let mut row = rect().horizontal().cross_align(Alignment::Center).spacing(5.);
    if let Some(bytes) = AppAssets::get_bytes(rank.launcher_icon()) {
        row = row.child(ImageViewer::new((rank.launcher_icon(), bytes)).width(Size::px(18.)).height(Size::px(18.)));
    }
    let rgb = rank.color();
    row.child(label().text(format!("{}{}", rank.name(), if confirmed { t("badlion.rank.confirmed") } else { t("badlion.rank.saved_suffix") }))
        .font_size(text_size(12.)).color(colors::readable_text_color(Color::from_rgb((rgb >> 16) as u8, (rgb >> 8) as u8, rgb as u8), colors::page_elevated())))
}

#[cfg(test)]
mod rank_tests {
    use super::*;
    use freya_testing::prelude::*;
    use oneclient_polyplus::titans::Rank;

    const RANKS: [Rank; 11] = [Rank::User, Rank::Insider, Rank::Mod, Rank::Srmod, Rank::Admin,
        Rank::Twitch, Rank::Youtube, Rank::Beta, Rank::Vip, Rank::InsiderPlus, Rank::Owner];

    fn fixture() -> impl IntoElement {
        let mut rows = rect().width(Size::px(560.)).height(Size::px(380.)).padding(12.)
            .vertical().spacing(10.).background(colors::page_elevated());
        for rank in RANKS { rows = rows.child(rank_badge(rank, true)); }
        rows.child(rank_badge(Rank::InsiderPlus, false))
    }

    #[test]
    fn eleven_rank_badges_render_with_icons_and_insider_plus_label() {
        for rank in RANKS {
            let bytes = AppAssets::get_bytes(rank.launcher_icon()).expect("Missing bundled rank icon");
            let icon = image::load_from_memory(&bytes).expect("Invalid bundled rank icon");
            assert!(icon.width() > 0 && icon.height() > 0);
        }
        let (mut runner, _) = TestingRunner::new(fixture, Size2D::new(560., 380.), |_| {}, 1.0);
        runner.animation_clock().disable();
        for _ in 0..4 { runner.sync_and_update(); }
        runner.poll(std::time::Duration::from_millis(1), std::time::Duration::from_millis(500));
        runner.sync_and_update();
        assert_eq!(runner.find_many(|_, element| freya::elements::image::Image::try_downcast(element)
            .map(|_| ())).len(), 12, "Rank badges still show image loading placeholders");
        for rank in RANKS {
            let expected = format!("{}{}", rank.name(), t("badlion.rank.confirmed"));
            assert_eq!(runner.find(|node, element| Label::try_downcast(element)
                .filter(|label| label.text.as_ref() == expected)
                .map(|_| { let area = node.layout().area;
                    area.min_x() >= 0. && area.max_x() <= 560. && area.min_y() >= 0. && area.max_y() <= 380.
                    && area.width() > 0. && area.height() > 0.
                })), Some(true), "Missing or clipped rank label: {expected}");
        }
        let saved = format!("Insider+{}", t("badlion.rank.saved_suffix"));
        assert!(runner.find(|_, element| Label::try_downcast(element)
            .filter(|label| label.text.as_ref() == saved)).is_some());
        if let Some(path) = std::env::var_os("BADLION_RANK_UI_PROOF") { runner.render_to_file(path); }
    }
}
