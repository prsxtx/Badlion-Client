use std::sync::LazyLock;

static ENTRIES: LazyLock<Vec<ChangelogEntry>> = LazyLock::new(|| {
    serde_json::from_str(include_str!("../../../branding/CHANGELOG.json"))
        .expect("Bundled Badlion Launcher release notes")
});

#[derive(Debug, Clone, PartialEq, Eq, serde::Deserialize)]
pub struct ChangelogEntry {
    pub version: String,
    pub body: String,
}

pub fn changelog_entries() -> &'static [ChangelogEntry] {
    &ENTRIES
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_changelog_starts_with_this_release() {
        let entries = changelog_entries();
        assert_eq!(entries[0].version, env!("CARGO_PKG_VERSION"));
        assert!(entries.iter().all(|entry| !entry.body.trim().is_empty()));
    }
}
