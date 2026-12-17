use std::collections::HashMap;
use std::time::{Duration, Instant};

use serde::{Deserialize, Serialize};
use uuid::Uuid;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Rank {
    Insider,
    Mod,
    Srmod,
    Admin,
    Twitch,
    Youtube,
    Beta,
    Owner,
    Vip,
    InsiderPlus,
    #[default]
    #[serde(other)]
    User,
}

impl Rank {
    pub fn id(self) -> &'static str {
        match self {
            Self::User => "user", Self::Insider => "insider", Self::Mod => "mod",
            Self::Srmod => "srmod", Self::Admin => "admin", Self::Twitch => "twitch", Self::Youtube => "youtube",
            Self::Beta => "beta", Self::Owner => "owner", Self::Vip => "vip", Self::InsiderPlus => "insiderplus",
        }
    }
    pub fn name(self) -> &'static str {
        match self {
            Self::User => "User", Self::Insider => "Insider", Self::Mod => "Mod",
            Self::Srmod => "SrMod", Self::Admin => "Admin", Self::Twitch => "Twitch", Self::Youtube => "YouTube",
            Self::Beta => "Beta", Self::Owner => "Owner", Self::Vip => "VIP", Self::InsiderPlus => "Insider+",
        }
    }
    pub fn color(self) -> u32 {
        #[derive(Deserialize)]
        struct Catalog { ranks: Vec<Entry> }
        #[derive(Deserialize)]
        struct Entry { id: String, color: String }
        static COLORS: std::sync::LazyLock<HashMap<String, u32>> = std::sync::LazyLock::new(|| {
            let catalog: Catalog = serde_json::from_str(include_str!("../../../../integrations/titans/protocol/ranks.json")).expect("Bundled rank catalog");
            catalog.ranks.into_iter().map(|entry| (entry.id, u32::from_str_radix(&entry.color, 16).expect("Bundled rank color"))).collect()
        });
        *COLORS.get(self.id()).unwrap_or(&0xBFC7D5)
    }
    pub fn launcher_icon(self) -> &'static str {
        match self {
            Self::User => "titans/ranks/user.png", Self::Insider => "titans/ranks/insider.png",
            Self::Mod => "titans/ranks/mod.png", Self::Srmod => "titans/ranks/srmod.png",
            Self::Admin => "titans/ranks/admin.png", Self::Twitch => "titans/ranks/twitch.png",
            Self::Youtube => "titans/ranks/youtube.png",
            Self::Beta => "titans/ranks/beta.png", Self::Owner => "titans/ranks/owner.png",
            Self::Vip => "titans/ranks/vip.png", Self::InsiderPlus => "titans/ranks/insiderplus.png",
        }
    }

    pub fn can_access_beta(self) -> bool {
        matches!(self, Self::Beta | Self::Admin | Self::Owner)
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PremiumState {
    pub eligible: bool,
    pub pass_until: i64,
    #[serde(deserialize_with = "required_expiry")]
    pub expires_at: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountState {
    pub uuid: Uuid,
    pub name: String,
    pub now: i64,
    pub rank: Rank,
    #[serde(deserialize_with = "required_expiry")]
    pub rank_expires_at: Option<i64>,
    pub premium: PremiumState,
    pub valid_for_seconds: u32,
}

fn required_expiry<'de, D: serde::Deserializer<'de>>(deserializer: D) -> Result<Option<i64>, D::Error> {
    Option::<i64>::deserialize(deserializer)
}

impl AccountState {
    pub fn validate(&self, expected: Uuid, name: &str) -> Result<(), &'static str> {
        if self.uuid != expected || !self.name.eq_ignore_ascii_case(name) { return Err("Account identity mismatch"); }
        if self.now < 0 || self.valid_for_seconds == 0 || self.valid_for_seconds > 30
            || self.rank_expires_at.is_some_and(|v| v < 0) || self.premium.pass_until < 0
            || self.premium.expires_at.is_some_and(|v| v < 0) {
            return Err("Invalid account expiry");
        }
        Ok(())
    }
    pub fn rank_at(&self, now: i64) -> Rank {
        if self.rank_expires_at.is_some_and(|expiry| expiry <= now) { Rank::User } else { self.rank }
    }
}

/// Only a live, validated response can construct this type. Cache files cannot deserialize it.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ConfirmedAccount {
    state: AccountState,
    received: Instant,
}

impl ConfirmedAccount {
    pub(super) fn new(state: AccountState) -> Self { Self { state, received: Instant::now() } }
    pub fn state(&self) -> &AccountState { &self.state }
    pub fn is_fresh(&self) -> bool { self.received.elapsed() < Duration::from_secs(self.state.valid_for_seconds as u64) }
    pub fn server_now(&self) -> i64 { self.state.now.saturating_add(self.received.elapsed().as_millis().min(i64::MAX as u128) as i64) }
    pub fn effective_rank(&self) -> Rank { self.state.rank_at(self.server_now()) }
    pub fn premium_confirmed(&self) -> bool {
        self.is_fresh() && self.state.premium.eligible
            && self.state.premium.expires_at.is_none_or(|expiry| expiry > self.server_now())
    }
    pub fn can_manage_mods(&self, account: Uuid) -> bool {
        self.state.uuid == account && self.is_fresh()
            && matches!(self.effective_rank(), Rank::Admin | Rank::Owner)
    }
}

/// Last-known presentation only: this type intentionally has no permission-granting API.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CachedAccount {
    pub state: AccountState,
    pub saved_at: i64,
}

impl CachedAccount {
    pub fn effective_rank(&self, local_now: i64) -> Rank {
        if local_now < self.saved_at { return Rank::User; }
        self.state.rank_at(self.state.now.saturating_add(local_now - self.saved_at))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    fn state() -> AccountState {
        AccountState { uuid: Uuid::nil(), name: "Alice".into(), now: 1000, rank: Rank::Insider,
            rank_expires_at: Some(2000), premium: PremiumState { eligible: true, pass_until: 0, expires_at: Some(2000) }, valid_for_seconds: 30 }
    }
    #[test]
    fn server_expiry_downgrades_rank_and_premium_without_network() {
        let mut confirmed = ConfirmedAccount::new(state());
        assert!(confirmed.premium_confirmed());
        confirmed.received -= Duration::from_millis(1001);
        assert_eq!(confirmed.effective_rank(), Rank::User);
        assert!(!confirmed.premium_confirmed());
    }
    #[test]
    fn stale_confirmation_never_grants_premium_and_cache_is_only_display() {
        let mut confirmed = ConfirmedAccount::new(state());
        confirmed.state.premium.expires_at = None;
        confirmed.received -= Duration::from_secs(31);
        assert!(!confirmed.premium_confirmed());
        let cache = CachedAccount { state: state(), saved_at: 100_000 };
        assert_eq!(cache.effective_rank(101_001), Rank::User);
        assert_eq!(cache.effective_rank(99_999), Rank::User);
    }
    #[test]
    fn only_fresh_uuid_bound_unexpired_admin_authority_can_manage_mods() {
        let mut account=state();account.rank=Rank::Admin;
        let mut confirmed=ConfirmedAccount::new(account);
        assert!(confirmed.can_manage_mods(Uuid::nil()));
        assert!(!confirmed.can_manage_mods(Uuid::new_v4()));
        for rank in [Rank::User,Rank::Insider,Rank::Mod,Rank::Srmod,Rank::Twitch,Rank::Youtube,Rank::Beta,Rank::Vip,Rank::InsiderPlus] {
            confirmed.state.rank=rank;assert!(!confirmed.can_manage_mods(Uuid::nil()));
        }
        confirmed.state.rank=Rank::Owner;
        assert!(confirmed.can_manage_mods(Uuid::nil()));
        confirmed.received-=Duration::from_millis(1001);
        assert!(!confirmed.can_manage_mods(Uuid::nil()));
        confirmed.state.rank_expires_at=None;confirmed.received-=Duration::from_secs(30);
        assert!(!confirmed.can_manage_mods(Uuid::nil()));
    }
    #[test]
    fn identity_mismatch_and_unbounded_confirmation_are_rejected() {
        let mut s = state();
        assert!(s.validate(Uuid::new_v4(), "Alice").is_err());
        assert!(s.validate(Uuid::nil(), "Bob").is_err());
        s.valid_for_seconds = 3600;
        assert!(s.validate(Uuid::nil(), "Alice").is_err());
    }
    #[test]
    fn actual_rank_ids_roundtrip_and_unknown_rank_is_user() {
        for id in ["user", "insider", "mod", "srmod", "admin", "twitch", "youtube", "beta", "owner", "vip", "insiderplus"] {
            let rank: Rank = serde_json::from_str(&format!("\"{id}\"")).unwrap();
            assert_eq!(rank.id(), id);
        }
        assert_eq!(serde_json::from_str::<Rank>("\"future_rank\"").unwrap(), Rank::User);
    }
    #[test]
    fn rank_labels_match_the_shared_catalog_without_changing_wire_ids() {
        let catalog: serde_json::Value = serde_json::from_str(include_str!("../../../../integrations/titans/protocol/ranks.json")).unwrap();
        let entries = catalog["ranks"].as_array().unwrap();
        assert_eq!(entries.len(), 11);
        let mut seen = std::collections::HashSet::new();
        for entry in entries {
            let id = entry["id"].as_str().unwrap();
            let rank: Rank = serde_json::from_value(entry["id"].clone()).unwrap();
            assert!(seen.insert(rank.id()));
            assert_eq!(rank.id(), id);
            assert_eq!(rank.name(), entry["name"].as_str().unwrap());
            assert_eq!(rank.color(), u32::from_str_radix(entry["color"].as_str().unwrap(), 16).unwrap());
            assert_eq!(serde_json::to_value(rank).unwrap(), entry["id"]);
        }
        assert_eq!(Rank::InsiderPlus.name(), "Insider+");
        assert_eq!(Rank::InsiderPlus.id(), "insiderplus");
    }
    #[test]
    fn added_ranks_follow_expiry_and_account_binding_rules() {
        for rank in [Rank::Beta, Rank::Vip, Rank::InsiderPlus, Rank::Owner] {
            let mut account = state();
            account.rank = rank;
            assert!(account.validate(Uuid::nil(), "Alice").is_ok());
            assert_eq!(account.rank_at(1_999), rank);
            assert_eq!(account.rank_at(2_000), Rank::User);
            assert!(account.validate(Uuid::new_v4(), "Alice").is_err());
            let mut cached = CachedAccount { state: account, saved_at: 10_000 };
            assert_eq!(cached.effective_rank(10_999), rank);
            assert_eq!(cached.effective_rank(11_000), Rank::User);
            cached.state.rank_expires_at = None;
            assert_eq!(cached.effective_rank(11_000), rank);
        }
    }
    #[test]
    fn missing_expiry_is_not_treated_as_a_permanent_grant() {
        let mut value = serde_json::to_value(state()).unwrap();
        value.as_object_mut().unwrap().remove("rankExpiresAt");
        assert!(serde_json::from_value::<AccountState>(value).is_err());
        let mut value = serde_json::to_value(state()).unwrap();
        value["premium"].as_object_mut().unwrap().remove("expiresAt");
        assert!(serde_json::from_value::<AccountState>(value).is_err());
    }
}
