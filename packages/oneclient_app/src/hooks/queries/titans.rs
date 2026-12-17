use std::time::Duration;

use freya::query::{Query, QueryCapability, UseQuery, use_query};
use oneclient_polyplus::titans::{self, AccountLookup};
use uuid::Uuid;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct TitansAccountKeys { pub id: Uuid, pub enabled: bool }

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct TitansAccountQuery;

impl QueryCapability for TitansAccountQuery {
    type Ok = AccountLookup;
    type Err = String;
    type Keys = TitansAccountKeys;
    async fn run(&self, keys: &Self::Keys) -> Result<Self::Ok, Self::Err> {
        let state = crate::launcher::state().map_err(|_| "Launcher is not ready".to_string())?;
        Ok(titans::lookup_account(&state.auth, &state.services.requester, keys.id, keys.enabled).await)
    }
}

pub fn use_titans_account(id: Option<Uuid>) -> UseQuery<TitansAccountQuery> {
    let enabled = !crate::hooks::use_settings_snapshot().settings.declined_tos;
    use_query(Query::new(id.map(|id| TitansAccountKeys { id, enabled }), TitansAccountQuery)
        .stale_time(Duration::from_secs(15))
        .interval_time(Duration::from_secs(20))
        .clean_time(Duration::from_secs(300)))
}

pub fn use_admin_access() -> bool {
    use freya::prelude::*;
    let selected = super::settled_or_loading(&super::use_selected_account()).flatten();
    let account = selected.as_ref().map(|a| a.id);
    let lookup = super::settled_or_loading(&use_titans_account(account));
    let enabled = !crate::hooks::use_settings_snapshot().settings.declined_tos;
    let mut tick = use_state(|| 0u64);
    use_hook(move || { spawn(async move { loop {
        tokio::time::sleep(Duration::from_secs(1)).await;
        let next = (*tick.peek()).wrapping_add(1);
        tick.set(next);
    } }); });
    let _ = *tick.read();
    selected.is_some_and(|a| a.is_microsoft() && !a.needs_sign_in() && enabled
        && lookup.as_ref().is_some_and(|v| v.account == a.id)
        && titans::confirmed_account(a.id).is_some_and(|grant| {
            grant.state().name.eq_ignore_ascii_case(&a.username) && grant.can_manage_mods(a.id)
        }))
}
