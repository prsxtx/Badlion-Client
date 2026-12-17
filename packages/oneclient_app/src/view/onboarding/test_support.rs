use std::time::Duration;

use oneclient_common::domain::{GameLoader, ProviderId};
use oneclient_core::clusters::{Cluster, ClusterKind, ClusterStage, DirTarget};
use oneclient_core::{Bundle, BundleArchive, BundleFile, BundleFileKind, BundleManifest};

pub fn cluster(id: i64) -> Cluster {
    Cluster {
        id,
        name: format!("Cluster {id}"),
        folder_name: format!("cluster-{id}"),
        setting_profile_name: None,
        mc_version: "1.21.11".into(),
        mc_loader: GameLoader::Fabric,
        mc_loader_version: Some("0.18.0".into()),
        stage: ClusterStage::Ready,
        created_at: None,
        last_played: None,
        overall_played: Duration::ZERO,
        linked_modpack_hash: None,
        kind: ClusterKind::OneClient,
        user_created: false,
        description: None,
        tags: Vec::new(),
        cover_path: None,
        dir_target: DirTarget::Shared(None),
    }
}

pub fn archive(category: &str, enabled: bool, files: Vec<BundleFile>) -> BundleArchive {
    let manifest = BundleManifest {
        name: format!("Badlion Launcher 1.21.11 Fabric [{category}]"),
        version_id: "1.0.0".into(),
        category: category.into(),
        mc_version: "1.21.11".into(),
        loader: GameLoader::Fabric,
        loader_version: "0.18.0".into(),
        enabled,
        java_version_override: None,
        files,
    };
    BundleArchive {
        bundle: Bundle {
            remote_path: format!("{category}.mrpack"),
            mc_version: manifest.mc_version.clone(),
            loader: manifest.loader,
            file_name: format!("{category}.mrpack"),
            name: manifest.name.clone(),
            version_id: manifest.version_id.clone(),
            category: manifest.category.clone(),
            loader_version: manifest.loader_version.clone(),
            path: format!("{category}.mrpack").into(),
            hidden: false,
        },
        manifest,
    }
}

pub fn file(id: &str, enabled: bool, hidden: bool) -> BundleFile {
    BundleFile {
        enabled,
        hidden,
        path: format!("mods/{id}.jar"),
        size: 1,
        file_type: Default::default(),
        kind: BundleFileKind::Managed {
            provider: ProviderId::Modrinth,
            project_id: id.into(),
            version_id: format!("{id}-v1"),
            sha1: format!("{id}-sha1"),
        },
    }
}
