pub const WINDOW_APP_ID: &str = "badlion_launcher";
pub const WINDOW_TITLE: &str = "Badlion Launcher";

pub const UPDATER_PUBKEY: &str = match option_env!("BADLION_UPDATER_PUBKEY") {
    Some(value) => value,
    None => "",
};
pub const UPDATER_ENDPOINT: &str = match option_env!("BADLION_UPDATER_ENDPOINT") {
    Some(value) => value,
    None => "",
};
pub const RELEASES_URL: &str = match option_env!("BADLION_RELEASES_URL") {
    Some(value) => value,
    None => "",
};
