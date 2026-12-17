use freya::prelude::*;

pub(crate) struct AdminOnly {
    content: Element,
}
impl AdminOnly {
    pub fn new(content: impl IntoElement) -> Self {
        Self {
            content: content.into_element(),
        }
    }

    pub fn when(required: bool, content: impl IntoElement) -> Element {
        if required {
            Self::new(content).into_element()
        } else {
            content.into_element()
        }
    }
}
impl PartialEq for AdminOnly {
    fn eq(&self, _: &Self) -> bool {
        false
    }
}
impl Component for AdminOnly {
    fn render(&self) -> impl IntoElement {
        if crate::hooks::use_admin_access() {
            self.content.clone()
        } else {
            rect().into_element()
        }
    }
}
