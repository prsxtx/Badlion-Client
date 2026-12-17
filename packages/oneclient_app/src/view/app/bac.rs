use freya::prelude::*;
use oneclient_polyplus::titans::{BacBan, BacPage, Rank, bac_appeal, bac_bans, bac_staff_code};

use crate::components::{Button, ScrollArea, TextInput};
use crate::hooks::{use_dispatch, use_settings_snapshot};
use crate::i18n::t;
use crate::theme::{colors, text_size};
use crate::ui::{centered_note, divider};

#[derive(PartialEq)]
pub struct Bac;

impl Component for Bac {
    fn render(&self) -> impl IntoElement {
        let mut page = use_state(|| 1usize);
        let mut reload = use_state(|| 0u64);
        let mut response = use_state(|| None::<(usize, u64, Option<BacPage>)>);
        let requested = (*page.read(), *reload.read());

        use_side_effect_with_deps(&requested, move |&(number, revision)| {
            spawn(async move {
                let result = crate::launcher::off_ui(async move {
                    let state = crate::launcher::state().ok()?;
                    bac_bans(&state.services.requester, number).await.ok()
                }).await;
                if (*page.peek(), *reload.peek()) == (number, revision) {
                    response.set(Some((number, revision, result)));
                }
            });
        });

        let result = response.read();
        let current = result.as_ref().filter(|(number, revision, _)| (*number, *revision) == requested);
        let data = current.and_then(|(_, _, report)| report.as_ref());
        let last = data.map(|report| report.total.div_ceil(100).max(1));
        let mut list = rect().vertical().width(Size::fill()).spacing(8.);
        if let Some(report) = data.filter(|report| !report.bans.is_empty()) {
            list = list.child(rect().horizontal().width(Size::fill()).main_align(Alignment::SpaceBetween)
                .child(label().text(t("badlion.bac.account")).color(colors::fg_secondary()))
                .child(label().text(t("badlion.bac.until")).color(colors::fg_secondary())));
            list = list.child(divider()).children(report.bans.iter().map(row));
        } else {
            let key = if data.is_some() { "badlion.bac.empty" } else if current.is_some() {
                "badlion.bac.unavailable"
            } else { "badlion.bac.loading" };
            list = list.child(centered_note(t(key)));
        }

        ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
            rect().vertical().width(Size::fill()).padding(Gaps::new(0., 40., 32., 40.)).spacing(16.)
                .child(label().text("BAC").font_size(text_size(32.)).font_weight(FontWeight::BOLD)
                    .color(colors::fg_primary()))
                .child(BacPlayMode)
                .child(divider())
                .child(label().text(t("badlion.bac.active_bans")).color(colors::fg_secondary()))
                .child(list)
                .child(rect().horizontal().width(Size::fill()).cross_align(Alignment::Center).spacing(8.)
                    .child(Button::new().secondary().small().disabled(requested.0 <= 1 || current.is_none())
                        .on_press(move |_| page.set(requested.0.saturating_sub(1))).text(t("badlion.bac.previous")))
                    .maybe_child(last.map(|total| label().text(format!("{} / {total}", requested.0)).into_element()))
                    .child(Button::new().secondary().small().disabled(last.is_none_or(|total| requested.0 >= total))
                        .on_press(move |_| page.set(requested.0 + 1)).text(t("badlion.bac.next")))
                    .child(Button::new().secondary().small().disabled(current.is_none())
                        .on_press(move |_| reload.set(requested.1 + 1)).text(t("badlion.bac.refresh"))))
                .child(divider())
                .child(Appeal)
                .child(StaffDashboard),
        )
    }
}

#[derive(PartialEq)]
struct BacPlayMode;

impl Component for BacPlayMode {
    fn render(&self) -> impl IntoElement {
        let settings = use_settings_snapshot();
        let dispatch = use_dispatch();
        let enabled = settings.settings.play_with_bac;
        let supported = cfg!(all(windows, target_arch = "x86_64"));
        let button = if enabled {
            Button::new().primary().text(t("badlion.bac.play_mode.on"))
        } else {
            Button::new().secondary().text(t("badlion.bac.play_mode.off"))
        };

        rect()
            .vertical()
            .width(Size::fill())
            .spacing(8.)
            .child(
                button
                    .disabled(
                        (!supported && !enabled)
                            || settings.status != crate::state::AsyncStatus::Ready,
                    )
                    .on_press(move |_| {
                        dispatch.edit_settings(|settings| {
                            settings.play_with_bac = !settings.play_with_bac;
                        });
                    }),
            )
            .maybe_child(supported.then(|| {
                label()
                    .text(t("badlion.bac.play_mode.description"))
                    .color(colors::fg_secondary())
                    .into_element()
            }))
            .child(
                label()
                    .text(t("badlion.bac.play_mode.requirements"))
                    .color(colors::fg_secondary()),
            )
            .maybe_child(supported.then(|| {
                label()
                    .text(t("badlion.bac.play_mode.privacy"))
                    .color(colors::fg_secondary())
                    .into_element()
            }))
            .maybe_child(settings.error.map(|error| {
                label().text(error).color(colors::fg_primary()).into_element()
            }))
    }
}

#[derive(PartialEq)]
struct StaffDashboard;

impl Component for StaffDashboard {
    fn render(&self) -> impl IntoElement {
        use crate::hooks::{settled_or_loading, use_selected_account, use_titans_account};

        let account = settled_or_loading(&use_selected_account()).flatten();
        let rank = settled_or_loading(&use_titans_account(account.as_ref().map(|account| account.id)));
        let mut pending = use_state(|| false);
        let mut issued = use_state(|| None::<(uuid::Uuid, Result<(String, String), String>)>);
        let mut panel = rect().vertical().spacing(8.);
        let Some(account) = account.filter(|account| {
            rank.as_ref().and_then(|lookup| lookup.confirmed.as_ref()).is_some_and(|grant| {
                grant.state().uuid == account.id && grant.is_fresh()
                    && matches!(grant.effective_rank(), Rank::Admin | Rank::Owner)
            })
        }) else { return panel; };
        let id = account.id;
        if let Some((_, result)) = issued.read().as_ref().filter(|(owner, _)| *owner == id) {
            panel = match result {
                Ok((code, url)) => {
                    let copy_code = code.clone();
                    let dashboard = url.clone();
                    panel.child(label().text(format!("{} {code}", t("badlion.bac.staff_code"))).color(colors::fg_primary()))
                        .child(rect().horizontal().spacing(8.)
                            .child(Button::new().secondary().small().on_press(move |_| {
                                if let Ok(mut clipboard) = arboard::Clipboard::new() {
                                    let _ = clipboard.set_text(copy_code.clone());
                                }
                            }).text(t("badlion.bac.staff_copy")))
                            .child(Button::new().secondary().small().on_press(move |_| {
                                crate::platform::open_url(&dashboard);
                            }).text(t("badlion.bac.staff_open"))))
                }
                Err(error) => panel.child(label().text(error.clone()).color(colors::fg_secondary())),
            };
        }
        panel.child(Button::new().secondary().small().disabled(*pending.read()).on_press(move |_| {
            if *pending.peek() { return; }
            let account = account.clone();
            issued.set(None);
            pending.set(true);
            spawn(async move {
                let result = crate::launcher::off_ui(async move {
                    let state = crate::launcher::state().map_err(|_| "The launcher is unavailable.".to_string())?;
                    bac_staff_code(&state.services.requester, &account).await
                }).await;
                issued.set(Some((id, result)));
                pending.set(false);
            });
        }).text(t("badlion.bac.staff_generate")))
    }
}

#[derive(PartialEq)]
struct Appeal;

impl Component for Appeal {
    fn render(&self) -> impl IntoElement {
        use crate::hooks::{settled_or_loading, use_selected_account};

        let account = settled_or_loading(&use_selected_account()).flatten()
            .filter(|account| account.is_microsoft() && !account.needs_sign_in());
        let mut draft = use_state(String::new);
        let mut pending = use_state(|| false);
        let mut result = use_state(|| None::<(uuid::Uuid, String)>);
        let text = draft.read();
        let disabled = text.trim().is_empty() || text.encode_utf16().count() > 600
            || text.chars().any(char::is_control) || *pending.read();
        let mut form = rect().vertical().width(Size::fill()).spacing(8.)
            .child(label().text(t("badlion.bac.appeal")).font_weight(FontWeight::BOLD).color(colors::fg_primary()));
        let Some(account) = account else {
            return form.child(label().text(t("badlion.bac.appeal_signin")).color(colors::fg_secondary()));
        };
        let id = account.id;
        if let Some((_, status)) = result.read().as_ref().filter(|(account, _)| *account == id) {
            form = form.child(label().text(status.clone()).color(colors::fg_secondary()));
        }
        form.child(label().text(account.username.clone()).color(colors::fg_secondary()))
            .child(TextInput::new(draft).placeholder(t("badlion.bac.appeal_reason")))
            .child(Button::new().secondary().small().disabled(disabled)
                .on_press(move |_| {
                    if *pending.peek() { return; }
                    let message = draft.peek().trim().to_owned();
                    let account = account.clone();
                    pending.set(true);
                    result.set(None);
                    spawn(async move {
                        let reply = crate::launcher::off_ui(async move {
                            let state = crate::launcher::state().map_err(|_| "The launcher is unavailable.".to_string())?;
                            bac_appeal(&state.services.requester, &account, &message).await
                        }).await;
                        let status = match reply {
                            Ok(case) => {
                                draft.set(String::new());
                                format!("{} {case}", t("badlion.bac.appeal_sent"))
                            }
                            Err(error) => error,
                        };
                        result.set(Some((id, status)));
                        pending.set(false);
                    });
                }).text(t("badlion.bac.appeal_send")))
    }
}

fn row(ban: &BacBan) -> Element {
    let expiry = chrono::DateTime::from_timestamp_millis(ban.expires_at)
        .map(|date| date.with_timezone(&chrono::Local).format("%d.%m.%Y %H:%M").to_string())
        .unwrap_or_else(|| "—".into());
    rect().horizontal().width(Size::fill()).main_align(Alignment::SpaceBetween)
        .padding(Gaps::new_symmetric(5., 0.))
        .child(label().text(ban.name.clone()).color(colors::fg_primary()))
        .child(label().text(expiry).color(colors::fg_secondary()))
        .into_element()
}
