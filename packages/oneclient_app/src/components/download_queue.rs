use freya::prelude::*;
use crate::{components::Button, theme::{colors, text_size}};

#[derive(PartialEq)]
pub struct DownloadQueue;
impl Component for DownloadQueue {
    fn render(&self) -> impl IntoElement {
        let mut tick = use_state(|| 0u64);
        use_hook(move || { spawn(async move { loop { tokio::time::sleep(std::time::Duration::from_millis(500)).await; let next = *tick.peek() + 1; tick.set(next); } }); });
        let _ = *tick.read();
        let mut jobs = oneclient_net::download_queue();
        jobs.sort_by_key(|job| (std::cmp::Reverse(job.priority), job.id));
        let mut panel = rect().vertical().spacing(8.)
            .child(label().text("Download queue").font_size(text_size(16.)).color(colors::fg_primary()));
        if jobs.is_empty() { panel = panel.child(label().text("No file downloads queued").color(colors::fg_secondary())); }
        for job in jobs.iter().take(30) {
            let id = job.id; let paused = job.paused; let priority = job.priority;
            let state = if paused { "Paused" } else if job.active { "Downloading" } else { "Waiting" };
            panel = panel.child(rect().horizontal().spacing(8.).cross_align(Alignment::Center)
                .child(label().text(format!("{} · {state} · {} / {} MiB · priority {priority}", job.name, job.received / 1048576, job.total / 1048576)).width(Size::flex(1.)).font_size(text_size(12.)).color(colors::fg_primary()))
                .child(Button::new().secondary().small().text(if paused { "Resume" } else { "Pause" }).on_press(move |_| oneclient_net::pause_download(id, !paused)))
                .child(Button::new().secondary().small().text("↑").on_press(move |_| oneclient_net::prioritize_download(id, priority + 1)))
                .child(Button::new().secondary().small().text("↓").on_press(move |_| oneclient_net::prioritize_download(id, priority - 1))));
        }
        if jobs.len() > 30 { panel = panel.child(label().text(format!("{} more files queued", jobs.len() - 30)).color(colors::fg_secondary())); }
        panel.into_element()
    }
}
