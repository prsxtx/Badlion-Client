use freya::prelude::*;
use crate::{components::Button, theme::colors};
#[derive(PartialEq)]
pub struct ModPreflight { pub cluster_id: i64 }
impl Component for ModPreflight {
    fn render(&self) -> impl IntoElement {
        let id = self.cluster_id;
        let mut status = use_state(String::new);
        let mut busy = use_state(|| false);
        rect().vertical().spacing(6.)
            .child(Button::new().secondary().small().text("Check mod compatibility").on_press(move |_| {
                if *busy.peek() { return; }
                busy.set(true); status.set("Reading installed mod metadata…".into());
                spawn(async move {
                    let result = async {
                        let state = crate::launcher::state().map_err(|e| e.to_string())?;
                        let cluster = state.clusters.get(id).await.map_err(|e| e.to_string())?;
                        let directory = oneclient_common::paths::cluster_mods_dir(&cluster.folder_name).map_err(|e| e.to_string())?;
                        let dependency_overrides = directory.parent().unwrap_or(&directory).join("config/fabric_loader_dependencies.json");
                        let report = oneclient_core::game::preflight::inspect(&directory, &cluster.mc_version, cluster.mc_loader, cluster.mc_loader_version.as_deref(), None, Some(&dependency_overrides)).await;
                        Ok::<_, String>(format!("{} JARs · {} blocking problems · {} warnings\n{}", report.checked_jars, report.errors.len(), report.warnings.len(), report.errors.into_iter().chain(report.warnings).take(20).collect::<Vec<_>>().join("\n")))
                    }.await;
                    status.set(result.unwrap_or_else(|e| format!("Check unavailable: {e}"))); busy.set(false);
                });
            }))
            .child(label().text(status.read().clone()).color(colors::fg_secondary()))
            .into_element()
    }
}
