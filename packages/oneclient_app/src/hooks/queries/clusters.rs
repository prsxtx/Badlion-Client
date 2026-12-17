use freya::query::{Query, QueryCapability, UseQuery, use_query};
use oneclient_common::domain::GraphicsBackend;
use oneclient_core::LauncherError;
use oneclient_core::clusters::Cluster;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct ListClustersQuery;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct ListClustersKeys;

impl QueryCapability for ListClustersQuery {
    type Ok = Vec<Cluster>;
    type Err = LauncherError;
    type Keys = ListClustersKeys;

    async fn run(&self, _keys: &Self::Keys) -> Result<Self::Ok, Self::Err> {
        let state = crate::launcher::state()?;
        let visible = oneclient_core::managed_client::visible_clusters(state.clusters.list().await?);
        Ok(crate::utils::sort_clusters_for_home(visible))
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct SharedGroupsQuery;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct SharedGroupsKeys;

impl QueryCapability for SharedGroupsQuery {
    type Ok = Vec<String>;
    type Err = LauncherError;
    type Keys = SharedGroupsKeys;

    async fn run(&self, _keys: &Self::Keys) -> Result<Self::Ok, Self::Err> {
        let state = crate::launcher::state()?;
        Ok(state.clusters.list_shared_groups().await?)
    }
}

pub fn use_shared_groups() -> UseQuery<SharedGroupsQuery> {
    use_query(Query::new(SharedGroupsKeys, SharedGroupsQuery))
}

pub fn use_clusters() -> UseQuery<ListClustersQuery> {
    use_query(Query::new(ListClustersKeys, ListClustersQuery).stale_time(std::time::Duration::from_secs(30)))
}

/// A lookup not a fetch there is no per-cluster query the list is always
/// loaded and small A hook because it subscribes to the list
pub fn use_cluster(cluster_id: i64) -> Option<Cluster> {
    let clusters = super::state::settled_or_loading(&use_clusters()).unwrap_or_default();
    clusters.into_iter().find(|c| c.id == cluster_id)
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct GraphicsBackendQuery;

impl QueryCapability for GraphicsBackendQuery {
    type Ok = Option<GraphicsBackend>;
    type Err = LauncherError;
    type Keys = i64;

    async fn run(&self, cluster_id: &Self::Keys) -> Result<Self::Ok, Self::Err> {
        let state = crate::launcher::state()?;
        let cluster = state.clusters.get(*cluster_id).await?;
        Ok(oneclient_core::game::read_graphics_backend(&cluster).await)
    }
}

pub fn use_graphics_backend(cluster_id: i64) -> Option<GraphicsBackend> {
    let query = use_query(Query::new(cluster_id, GraphicsBackendQuery));
    super::state::settled_or_loading(&query).flatten()
}
