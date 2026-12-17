use std::{io::Cursor, path::PathBuf};
use bytes::Bytes;
use freya::prelude::*;
use freya::engine::prelude::{FontMgr, Paint, SkData, SkImage, EncodedImageFormat, raster_n32_premul, svg};
use crate::components::{Button, OverlayPopup, TextInput, OVERLAY_MAX_LEVEL};
use crate::theme::{colors, text_size};

#[derive(Clone, Copy, Debug, PartialEq)]
struct Area { x: u32, y: u32, w: u32, h: u32 }
fn area(value: &str, width: u32, height: u32) -> Result<Area, String> {
    let values = value.split(',').map(|n| n.trim().parse::<u32>()).collect::<Result<Vec<_>, _>>()
        .map_err(|_| "Use x,y,width,height in image pixels")?;
    if values.len() != 4 { return Err("Use four numbers: x,y,width,height".into()); }
    let r = Area { x: values[0], y: values[1], w: values[2], h: values[3] };
    if r.w == 0 || r.h == 0 || r.x.checked_add(r.w).is_none_or(|v| v > width) || r.y.checked_add(r.h).is_none_or(|v| v > height) {
        return Err("The rectangle must fit inside the original image".into());
    }
    Ok(r)
}
fn xml(value: &str) -> String {
    value.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;").replace('"', "&quot;").replace('\'', "&apos;")
}
fn edit(raw: &[u8], crop: &str, redactions: &str, caption: &str) -> Result<Bytes, String> {
    if raw.len() > 64 * 1024 * 1024 { return Err("Image exceeds 64 MiB".into()); }
    let reader = image::ImageReader::new(Cursor::new(raw)).with_guessed_format().map_err(|e| e.to_string())?;
    let (width, height) = reader.into_dimensions().map_err(|e| e.to_string())?;
    if u64::from(width) * u64::from(height) > 64_000_000 { return Err("Image exceeds 64 megapixels".into()); }
    let bounds = if crop.trim().is_empty() { Area { x: 0, y: 0, w: width, h: height } } else { area(crop, width, height)? };
    let areas = redactions.split(';').filter(|r| !r.trim().is_empty()).map(|r| area(r, width, height)).collect::<Result<Vec<_>, _>>()?;
    if areas.len() > 32 || caption.chars().count() > 240 || caption.lines().count() > 4 { return Err("Use at most 32 redactions and a caption of 240 characters / four lines".into()); }
    let mut image = image::load_from_memory(raw).map_err(|e| e.to_string())?.to_rgba8();
    for r in areas { for y in r.y..r.y + r.h { for x in r.x..r.x + r.w { image.put_pixel(x, y, image::Rgba([0, 0, 0, 255])); } } }
    let image = image::imageops::crop_imm(&image, bounds.x, bounds.y, bounds.w, bounds.h).to_image();
    let mut png = Cursor::new(Vec::new());
    image.write_to(&mut png, image::ImageFormat::Png).map_err(|e| e.to_string())?;
    let bytes = png.into_inner();
    if caption.trim().is_empty() { return Ok(Bytes::from(bytes)); }
    let data = unsafe { SkData::new_bytes(&bytes) };
    let raster = SkImage::from_encoded(data).ok_or("Could not decode edited image")?;
    let mut surface = raster_n32_premul((bounds.w as i32, bounds.h as i32)).ok_or("Could not allocate image")?;
    surface.canvas().draw_image(&raster, (0., 0.), Some(&Paint::default()));
    let lines = caption.lines().enumerate().map(|(i, line)| format!("<text x=\"16\" y=\"{}\" fill=\"white\" stroke=\"black\" stroke-width=\"1\" paint-order=\"stroke\" font-family=\"sans-serif\" font-size=\"24\">{}</text>", 32 + i * 30, xml(line))).collect::<String>();
    let markup = format!("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"{}\" height=\"{}\">{lines}</svg>", bounds.w, bounds.h);
    let mut dom = svg::Dom::from_bytes(markup.as_bytes(), FontMgr::default()).map_err(|_| "Could not render caption")?;
    dom.set_container_size((bounds.w as f32, bounds.h as f32)); dom.render(surface.canvas());
    let encoded = surface.image_snapshot().encode(None, EncodedImageFormat::PNG, None).ok_or("Could not encode caption")?;
    Ok(Bytes::copy_from_slice(encoded.as_bytes()))
}

#[derive(PartialEq)]
pub struct ScreenshotEditor { pub path: PathBuf, pub on_close: EventHandler<()> }
impl Component for ScreenshotEditor {
    fn render(&self) -> impl IntoElement {
        let crop = use_state(String::new);
        let redactions = use_state(String::new);
        let caption = use_state(String::new);
        let mut preview = use_state(|| None::<(String, Bytes)>);
        let mut status = use_state(String::new);
        let mut busy = use_state(|| false);
        let path = self.path.clone();
        let save_path = self.path.clone();
        let close = self.on_close.clone();
        let cancel = self.on_close.clone();
        let mut panel = rect().vertical().width(Size::window_percent(84.)).height(Size::window_percent(86.)).padding(20.).spacing(10.)
            .background(colors::page_elevated())
            .child(label().text("Screenshot editor").font_size(text_size(22.)).color(colors::fg_primary()))
            .child(label().text("Coordinates refer to the original image. Redactions use solid black. The original stays intact.").color(colors::fg_secondary()))
            .child(TextInput::new(crop).placeholder("Crop: x,y,width,height (empty = full image)"))
            .child(TextInput::new(redactions).placeholder("Hide areas: x,y,width,height; x,y,width,height"))
            .child(TextInput::new(caption).placeholder("Caption (up to four lines)").multiline(true));
        if let Some((key, bytes)) = preview.read().clone() {
            panel = panel.child(ImageViewer::new((key, bytes)).width(Size::fill()).height(Size::flex(1.0)));
        }
        panel = panel.child(label().text(status.read().clone()).color(colors::fg_secondary()))
            .child(rect().horizontal().spacing(8.)
                .child(Button::new().secondary().text("Preview").on_press(move |_| {
                    if *busy.peek() { return; }
                    busy.set(true);
                    let path = path.clone(); let crop = crop.peek().clone(); let redactions = redactions.peek().clone(); let caption = caption.peek().clone();
                    spawn(async move {
                        let result = crate::launcher::off_ui_blocking(move || {
                            let raw = oneclient_core::load_screenshot(&path, None).map_err(|e| e.to_string())?;
                            edit(&raw, &crop, &redactions, &caption)
                        }).await;
                        match result {
                            Ok(bytes) => { preview.set(Some((format!("screenshot-edit:{}", uuid::Uuid::new_v4()), bytes))); status.set("Preview ready".into()); }
                            Err(error) => status.set(error),
                        }
                        busy.set(false);
                    });
                }))
                .child(Button::new().text("Save preview as copy").on_press(move |_| {
                    if *busy.peek() { return; }
                    let Some((_, bytes)) = preview.peek().clone() else { status.set("Create a preview first".into()); return; };
                    busy.set(true); let path = save_path.clone();
                    spawn(async move {
                        let result = crate::launcher::off_ui_blocking(move || oneclient_core::save_screenshot_edit(&path, &bytes).map_err(|e| e.to_string())).await;
                        match result {
                            Ok(path) => { status.set(format!("Saved {}", path.file_name().unwrap_or_default().to_string_lossy())); crate::hooks::invalidate_screenshots_queries().await; }
                            Err(error) => status.set(error),
                        }
                        busy.set(false);
                    });
                }))
                .child(Button::new().secondary().text("Close").on_press(move |_| cancel.call(()))));
        OverlayPopup::new().overlay_level(OVERLAY_MAX_LEVEL).on_close(move |_| close.call(())).child(panel).into_element()
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn crop_and_redaction_change_only_the_copy_and_reject_bad_bounds() {
        let mut source = Cursor::new(Vec::new());
        image::RgbaImage::from_pixel(8, 8, image::Rgba([255, 0, 0, 255])).write_to(&mut source, image::ImageFormat::Png).unwrap();
        let raw = source.into_inner();
        let result = edit(&raw, "2,2,4,4", "3,3,1,1", "").unwrap();
        let decoded = image::load_from_memory(&result).unwrap().to_rgba8();
        assert_eq!(decoded.dimensions(), (4, 4));
        assert_eq!(decoded.get_pixel(1, 1).0, [0, 0, 0, 255]);
        assert_eq!(decoded.get_pixel(0, 0).0, [255, 0, 0, 255]);
        assert_eq!(image::load_from_memory(&raw).unwrap().to_rgba8().get_pixel(3, 3).0, [255, 0, 0, 255]);
        assert!(edit(&raw, "0,0,9,8", "", "").is_err());
        assert!(edit(&raw, "0,0,0,0", "", "").is_err());
        assert!(edit(&raw, "4294967295,0,2,1", "", "").is_err());
        assert_eq!(xml("<x>&\"'"), "&lt;x&gt;&amp;&quot;&apos;");
    }
}
