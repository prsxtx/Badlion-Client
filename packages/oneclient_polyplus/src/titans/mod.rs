//! Titans is an additional service. Its authority never substitutes for PolyPlus entitlements.
mod client;
mod model;

pub use client::{AccountLookup, BacBan, BacPage, bac_appeal, bac_bans, bac_device, bac_staff_code, beta_client_request, lookup_account, reset_account, confirmed_account, private_sync_request};
pub use model::{AccountState, CachedAccount, ConfirmedAccount, PremiumState, Rank};

pub const DEFAULT_ENDPOINT: &str = "https://169.58.79.130";

pub fn endpoint() -> String {
    #[cfg(debug_assertions)]
    if let Ok(value) = std::env::var("BADLION_TITANS_URL") {
        return value;
    }
    DEFAULT_ENDPOINT.to_owned()
}
