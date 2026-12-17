use freya::prelude::*;
use freya::router::RouterContext;
use oneclient_core::settings::LauncherSettings;

use super::settings_page;
use crate::Route;
use crate::components::{Button, IconType, link_button, toggle};
use crate::hooks::{
    BROWSER_COMPAT_DEFAULT, use_browser_compat, use_dispatch, use_settings_snapshot,
};
use crate::i18n::t;
use crate::view::app::settings::{resettable, section_header, settings_row};
use crate::view::console::open_log_console;

#[derive(PartialEq)]
pub struct SettingsDeveloper;

impl Component for SettingsDeveloper {
    fn render(&self) -> impl IntoElement {
        let settings = use_settings_snapshot().settings;
        let defaults = LauncherSettings::default();
        let dispatch = use_dispatch();

        let log_debug = use_state({
            let v = settings.log_debug;
            move || v
        });

        let mut first = use_state(|| true);
        use_side_effect(move || {
            let enabled = *log_debug.read();
            if *first.peek() {
                first.set(false);
                return;
            }
            dispatch.edit_settings(|settings| settings.log_debug = enabled);
        });

        let browser_compat = use_browser_compat();
        let mut support_status = use_state(String::new);
        let mut support_busy = use_state(|| false);

        settings_page()
            .child(settings_row(IconType::File02, "Support package", format!("Export version information and redacted launcher log excerpts as a local JSON file. {}", support_status.read()),
                Button::new().secondary().small().text("Export locally").on_press(move |_| {
                    if *support_busy.peek() { return; }
                    support_busy.set(true);
                    spawn(async move {
                        let result = async {
                            let Some(file) = rfd::AsyncFileDialog::new().set_file_name("Badlion-support.json").add_filter("JSON", &["json"]).save_file().await else { return Ok::<_, String>("Cancelled".to_string()); };
                            let state = crate::launcher::state().map_err(|error| error.to_string())?;
                            let package = oneclient_core::support::collect_support_package(&state).await.map_err(|error| error.to_string())?;
                            let bytes = serde_json::to_vec_pretty(&package).map_err(|error| error.to_string())?;
                            tokio::fs::write(file.path(), bytes).await.map_err(|error| error.to_string())?;
                            Ok("Exported; review the file before sharing it".to_string())
                        }.await;
                        support_status.set(result.unwrap_or_else(|error| format!("Export failed: {error}")));
                        support_busy.set(false);
                    });
                })))
            .child(section_header(t(
                "oneclient.settings.developer.section.browser",
            )))
            .child(settings_row(
                IconType::SearchMd,
                t("oneclient.settings.developer.compat_only.title"),
                t("oneclient.settings.developer.compat_only.description"),
                resettable(
                    toggle(browser_compat),
                    browser_compat,
                    BROWSER_COMPAT_DEFAULT,
                ),
            ))
            .child(section_header(t(
                "oneclient.settings.developer.section.dev_tools",
            )))
            .child(settings_row(
                IconType::Sliders04,
                t("oneclient.settings.developer.log_debug.title"),
                t("oneclient.settings.developer.log_debug.description"),
                resettable(toggle(log_debug), log_debug, defaults.log_debug),
            ))
            .child(settings_row(
                IconType::Terminal,
                t("oneclient.settings.developer.log_console.title"),
                t("oneclient.settings.developer.log_console.description"),
                link_button().on_press(move |_| open_log_console()),
            ))
            .child(settings_row(
                IconType::CodeSnippet02,
                t("oneclient.settings.developer.debug_page.title"),
                t("oneclient.settings.developer.debug_page.description"),
                link_button().on_press(move |_| {
                    let _ = RouterContext::get().push(Route::Debug {});
                }),
            ))
            .into_element()
    }
}
