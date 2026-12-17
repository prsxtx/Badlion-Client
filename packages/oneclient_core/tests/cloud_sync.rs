#![recursion_limit = "256"]

use std::path::{Path, PathBuf};
use std::sync::Arc;

use oneclient_common::domain::{ContentType, GameLoader};
use oneclient_content::packages::PackageStore;
use oneclient_core::LauncherState;
use oneclient_core::clusters::{ClusterKind, CreateClusterOptions};
use oneclient_core::sync::{
    CloudSync, LocalSyncStore, Resolution, SyncAccount, SyncLedger, SyncOutcome, SyncStatus,
    SyncStore,
};
use uuid::Uuid;

fn jar(tag: &str) -> Vec<u8> {
    let mut bytes = b"PK\x05\x06".to_vec();
    bytes.extend([0; 16]);
    bytes.extend((tag.len() as u16).to_le_bytes());
    bytes.extend(tag.as_bytes());
    bytes
}

struct Machine {
    state: Arc<LauncherState>,
    sync: CloudSync,
}

impl Machine {
    async fn new(scratch: &Path, cloud: &Path, name: &str) -> Self {
        let state = oneclient_core::dev::ephemeral_state().await.unwrap();
        let dir = scratch.join(name);
        let sync = CloudSync::new(
            Arc::new(LocalSyncStore::new(cloud)),
            SyncLedger::at(dir.join("state.json")),
            name,
            dir.join("incoming"),
        );
        Self { state, sync }
    }

    async fn game_dir(&self, cluster_id: i64) -> PathBuf {
        self.state
            .clusters
            .get(cluster_id)
            .await
            .unwrap()
            .game_dir()
            .unwrap()
    }

    async fn write(&self, cluster_id: i64, file: &str, bytes: &[u8]) {
        let path = self.game_dir(cluster_id).await.join(file);
        std::fs::create_dir_all(path.parent().unwrap()).unwrap();
        std::fs::write(path, bytes).unwrap();
    }

    async fn read(&self, cluster_id: i64, file: &str) -> Vec<u8> {
        std::fs::read(self.game_dir(cluster_id).await.join(file)).unwrap()
    }

    async fn status(&self, account: &SyncAccount, cluster_id: i64) -> Option<SyncStatus> {
        self.sync
            .statuses(account)
            .await
            .unwrap()
            .get(&cluster_id)
            .cloned()
    }

    async fn mods(&self, cluster_id: i64) -> Vec<String> {
        let ctx = self.state.services.content();
        let mut names: Vec<String> = PackageStore::list_linked_artifacts(cluster_id, &ctx)
            .await
            .unwrap()
            .into_iter()
            .filter(|link| link.content_type == ContentType::Mod)
            .map(|link| link.cluster_file_name)
            .collect();
        names.sort();
        names
    }
}

async fn create_instance(machine: &Machine, name: &str) -> i64 {
    let global = machine.state.settings.read().global_game_settings.clone();
    let mut options = CreateClusterOptions::new(name, "1.21.1", GameLoader::Fabric)
        .kind(ClusterKind::Modded)
        .user_created(true);
    options.mc_loader_version = Some("0.16.5".into());
    machine
        .state
        .clusters
        .create(&global, options)
        .await
        .unwrap()
        .id
}

async fn add_jar(machine: &Machine, scratch: &Path, cluster_id: i64, name: &str) {
    let path = scratch.join(name);
    std::fs::write(&path, jar(name)).unwrap();
    PackageStore::import_local_files(
        &[(path, ContentType::Mod)],
        cluster_id,
        &machine.state.services.content(),
    )
    .await
    .unwrap();
}

#[test]
fn mod_and_hud_profiles_stay_local_between_two_computers_with_the_same_account() {
    std::thread::Builder::new()
        .stack_size(64 * 1024 * 1024)
        .spawn(|| {
            tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .unwrap()
                .block_on(async {
                    let scratch = polyio::testing::ScratchDir::new("badlion-local-two-computers");
                    let cloud = scratch.path().join("cloud");
                    let a = Machine::new(scratch.path(), &cloud, "local-a").await;
                    let b = Machine::new(scratch.path(), &cloud, "local-b").await;
                    let account = SyncAccount {
                        id: Uuid::new_v4(),
                        name: "Same Minecraft UUID".into(),
                        token: None,
                    };
                    let mut profiles = Vec::new();
                    for (machine, name) in [(&a, "local-a"), (&b, "local-b")] {
                        let global = machine.state.settings.read().global_game_settings.clone();
                        let profile = machine
                            .state
                            .clusters
                            .create(
                                &global,
                                CreateClusterOptions::new(
                                    format!("{name}-{}", Uuid::new_v4()),
                                    "1.21.1",
                                    GameLoader::Fabric,
                                ),
                            )
                            .await
                            .unwrap();
                        machine
                            .state
                            .clusters
                            .set_dir_target(
                                profile.id,
                                &oneclient_cluster::DirTarget::Dedicated,
                                false,
                            )
                            .await
                            .unwrap();
                        machine
                            .write(profile.id, "config/huds/layout.json", name.as_bytes())
                            .await;
                        machine
                            .write(profile.id, "oneconfig/profiles.json", name.as_bytes())
                            .await;
                        profiles.push(profile.id);
                    }
                    let (on_a, on_b) = (profiles[0], profiles[1]);
                    a.write(on_a, "options.txt", b"fov:a").await;
                    a.sync.enable(&a.state, &account, on_a).await.unwrap();
                    let report = b.sync.sync_managed(&b.state, &account).await.unwrap();
                    assert!(report.failed.is_empty(), "{report:?}");
                    assert_eq!(report.created, vec![on_b]);
                    assert_eq!(b.read(on_b, "config/huds/layout.json").await, b"local-b");
                    assert_eq!(b.read(on_b, "oneconfig/profiles.json").await, b"local-b");
                    assert_eq!(b.read(on_b, "options.txt").await, b"fov:a");
                    a.write(on_a, "config/huds/layout.json", b"new local layout")
                        .await;
                    assert_eq!(
                        a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap(),
                        SyncOutcome::Unchanged
                    );
                    let record = a.sync.store().list(&account).await.unwrap().remove(0);
                    let downloaded = scratch.path().join("cloud.mrpack");
                    a.sync
                        .store()
                        .download(&account, &record.id, &downloaded)
                        .await
                        .unwrap();
                    let names = polyio::zip_entry_names(downloaded).await.unwrap();
                    assert!(
                        !names
                            .iter()
                            .any(|name| name.starts_with("overrides/config/")
                                || name.starts_with("overrides/oneconfig/"))
                    );
                });
        })
        .unwrap()
        .join()
        .unwrap();
}

#[test]
fn managed_cloud_keeps_mod_settings_local() {
    std::thread::Builder::new()
        .stack_size(64 * 1024 * 1024)
        .spawn(|| {
            tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .unwrap()
                .block_on(managed_cloud_restores_settings());
        })
        .unwrap()
        .join()
        .unwrap();
}

#[test]
fn opted_in_profiles_sync_and_conflict_while_an_opted_out_receiver_keeps_them_local() {
    std::thread::Builder::new().stack_size(64*1024*1024).spawn(|| {
        tokio::runtime::Builder::new_current_thread().enable_all().build().unwrap().block_on(async {
            let scratch=polyio::testing::ScratchDir::new("opt-in-cloud-three-machines");let cloud=scratch.path().join("cloud");
            let a=Machine::new(scratch.path(),&cloud,"a").await;
            let b=Machine::new(scratch.path(),&cloud,"b").await;
            let c=Machine::new(scratch.path(),&cloud,"c").await;
            a.state.settings.write().sync_module_profiles=true;b.state.settings.write().sync_module_profiles=true;
            assert!(!c.state.settings.read().sync_module_profiles);
            let account=SyncAccount{id:Uuid::new_v4(),name:"Profile fixture".into(),token:None};
            let mut profiles=Vec::new();
            for (machine,name) in [(&a,"Opt-in A"),(&b,"Opt-in B"),(&c,"Opt-in C")] {
                let global=machine.state.settings.read().global_game_settings.clone();
                let profile=machine.state.clusters.create(&global,CreateClusterOptions::new(name,"1.21.1",GameLoader::Fabric)).await.unwrap();
                machine.state.clusters.set_dir_target(profile.id,&oneclient_cluster::DirTarget::Dedicated,false).await.unwrap();
                profiles.push(profile.id);
            }
            let (on_a,on_b,on_c)=(profiles[0],profiles[1],profiles[2]);
            a.write(on_a,"options.txt",b"fov:0.5").await;
            a.write(on_a,"config/polysprint.json",br#"{"enabled":true}"#).await;
            a.write(on_a,"profiles/PvP/huds/fps.json",br#"{"x":12}"#).await;
            a.write(on_a,"config/polyplus.json",br#"{"acceptedLegalTerms":true}"#).await;
            a.write(on_a,"config/evergreenhud.json",br#"{"access_token":"must-stay-local"}"#).await;
            a.sync.enable(&a.state,&account,on_a).await.unwrap();
            let report=b.sync.sync_managed(&b.state,&account).await.unwrap();assert!(report.failed.is_empty(),"{report:?}");assert_eq!(report.created,vec![on_b]);
            assert_eq!(b.read(on_b,"config/polysprint.json").await,br#"{"enabled":true}"#);
            assert_eq!(b.read(on_b,"profiles/PvP/huds/fps.json").await,br#"{"x":12}"#);
            assert!(!b.game_dir(on_b).await.join("config/polyplus.json").exists());
            assert!(!b.game_dir(on_b).await.join("config/evergreenhud.json").exists());
            let report=c.sync.sync_managed(&c.state,&account).await.unwrap();assert!(report.failed.is_empty(),"{report:?}");assert_eq!(report.created,vec![on_c]);
            assert_eq!(c.read(on_c,"options.txt").await,b"fov:0.5");
            assert!(!c.game_dir(on_c).await.join("config/polysprint.json").exists());
            assert!(!c.game_dir(on_c).await.join("profiles/PvP/huds/fps.json").exists());
            assert_eq!(c.sync.sync_cluster(&c.state,&account,on_c).await.unwrap(),SyncOutcome::Unchanged);
            a.write(on_a,"config/polysprint.json",br#"{"enabled":false,"fixture":"a"}"#).await;
            b.write(on_b,"config/polysprint.json",br#"{"enabled":true,"fixture":"b"}"#).await;
            assert!(matches!(a.sync.sync_cluster(&a.state,&account,on_a).await.unwrap(),SyncOutcome::Pushed{..}));
            assert!(matches!(b.sync.sync_cluster(&b.state,&account,on_b).await.unwrap(),SyncOutcome::Conflict{..}));
            b.sync.resolve(&b.state,&account,on_b,Resolution::KeepCloud).await.unwrap();
            assert_eq!(b.read(on_b,"config/polysprint.json").await,br#"{"enabled":false,"fixture":"a"}"#);
            // Opting out also protects an already existing local configuration on pull.
            c.write(on_c,"config/polysprint.json",br#"{"fixture":"local-c"}"#).await;
            c.sync.sync_cluster(&c.state,&account,on_c).await.unwrap();
            assert_eq!(c.read(on_c,"config/polysprint.json").await,br#"{"fixture":"local-c"}"#);
        });
    }).unwrap().join().unwrap();
}

async fn managed_cloud_restores_settings() {
    let scratch = polyio::testing::ScratchDir::new("badlion-managed-cloud");
    let cloud = scratch.path().join("cloud");
    let first = Machine::new(scratch.path(), &cloud, "first").await;
    let second = CloudSync::new(
        Arc::new(LocalSyncStore::new(&cloud)),
        SyncLedger::at(scratch.path().join("second/state.json")),
        "second",
        scratch.path().join("second/incoming"),
    );
    let account = SyncAccount {
        id: Uuid::new_v4(),
        name: "Steve".into(),
        token: None,
    };
    let global = first.state.settings.read().global_game_settings.clone();
    let profile = first
        .state
        .clusters
        .create(
            &global,
            CreateClusterOptions::new(
                format!("Legacy local {}", Uuid::new_v4()),
                "1.21.1",
                GameLoader::Fabric,
            ),
        )
        .await
        .unwrap();
    first
        .state
        .clusters
        .set_dir_target(profile.id, &oneclient_cluster::DirTarget::Dedicated, false)
        .await
        .unwrap();
    let loader_rules = "config/fabric_loader_dependencies.json";
    first
        .write(profile.id, "config/settings.json", b"{\"enabled\":true}")
        .await;
    first
        .write(profile.id, loader_rules, b"first loader rules")
        .await;
    first.write(profile.id, "options.txt", b"fov:first").await;
    first
        .sync
        .enable(&first.state, &account, profile.id)
        .await
        .unwrap();
    first
        .write(profile.id, "config/settings.json", b"{\"enabled\":false}")
        .await;
    first
        .write(profile.id, loader_rules, b"second loader rules")
        .await;
    first.write(profile.id, "options.txt", b"fov:second").await;
    let report = second.sync_managed(&first.state, &account).await.unwrap();
    assert_eq!(report.created, vec![profile.id], "{report:?}");
    assert_eq!(
        first.read(profile.id, "config/settings.json").await,
        b"{\"enabled\":false}"
    );
    assert_eq!(
        first.read(profile.id, loader_rules).await,
        b"second loader rules"
    );
    assert_eq!(first.read(profile.id, "options.txt").await, b"fov:first");
}

#[test]
fn legacy_cloud_profiles_are_removed_without_overwriting_local_mods_or_huds() {
    std::thread::Builder::new()
        .stack_size(64 * 1024 * 1024)
        .spawn(|| {
            tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .unwrap()
                .block_on(legacy_local_profiles());
        })
        .unwrap()
        .join()
        .unwrap();
}

async fn legacy_local_profiles() {
    use oneclient_core::clusters::{ExportMode, ExportOptions, export_cluster_with};
    use oneclient_core::sync::SyncUpload;
    let scratch = polyio::testing::ScratchDir::new("badlion-legacy-local-profiles");
    let cloud = scratch.path().join("cloud");
    let first = Machine::new(scratch.path(), &cloud, "first").await;
    let second = CloudSync::new(
        Arc::new(LocalSyncStore::new(&cloud)),
        SyncLedger::at(scratch.path().join("second.json")),
        "second",
        scratch.path().join("incoming"),
    );
    let account = SyncAccount {
        id: Uuid::new_v4(),
        name: "Same account".into(),
        token: None,
    };
    let global = first.state.settings.read().global_game_settings.clone();
    let profile = first
        .state
        .clusters
        .create(
            &global,
            CreateClusterOptions::new("Badlion 1.21.1", "1.21.1", GameLoader::Fabric),
        )
        .await
        .unwrap();
    first
        .state
        .clusters
        .set_dir_target(profile.id, &oneclient_cluster::DirTarget::Dedicated, false)
        .await
        .unwrap();
    let private = [
        "config/mod.json",
        "config/huds/hotbar.json",
        "oneconfig/profiles/My Private HUD/layout.json",
    ];
    for path in private {
        first.write(profile.id, path, b"private old computer").await;
    }
    first.write(profile.id, "options.txt", b"fov:cloud").await;
    let payload = scratch.path().join("legacy.mrpack");
    export_cluster_with(
        &first.state,
        profile.id,
        &payload,
        ExportOptions::new(ExportMode::OneClient).with_settings(true),
        None,
    )
    .await
    .unwrap();
    let meta = oneclient_core::sharing::describe_payload(&payload)
        .await
        .unwrap();
    let remote = first
        .sync
        .store()
        .create(
            &account,
            &payload,
            SyncUpload {
                meta: &meta,
                provisioned: true,
                device: "old launcher",
            },
        )
        .await
        .unwrap();
    for path in private {
        first
            .write(profile.id, path, b"local current computer")
            .await;
    }
    first.write(profile.id, "options.txt", b"fov:local").await;
    let report = second.sync_managed(&first.state, &account).await.unwrap();
    assert!(report.failed.is_empty(), "{report:?}");
    assert_eq!(report.created, vec![profile.id]);
    for path in private {
        assert_eq!(
            first.read(profile.id, path).await,
            b"local current computer"
        );
    }
    assert_eq!(first.read(profile.id, "options.txt").await, b"fov:cloud");
    let cleaned = scratch.path().join("cleaned.mrpack");
    let record = first
        .sync
        .store()
        .download(&account, &remote.id, &cleaned)
        .await
        .unwrap();
    assert_eq!(
        record.revision, 2,
        "the old private cloud copy was not cleaned"
    );
    let names = polyio::zip_entry_names(&cleaned).await.unwrap();
    assert!(
        names
            .iter()
            .all(|name| !name.starts_with("overrides/config/")
                && !name.starts_with("overrides/oneconfig/"))
    );
    let metadata = oneclient_content::modpacks::read_cluster_share(&cleaned)
        .await
        .unwrap()
        .unwrap();
    assert!(metadata.settings.iter().all(|path| path == "options.txt"));
    assert!(
        !metadata
            .left_out_settings
            .iter()
            .any(|path| path.contains("Private HUD"))
    );
    first
        .write(
            profile.id,
            "config/huds/hotbar.json",
            b"changed locally only",
        )
        .await;
    assert_eq!(
        second
            .sync_cluster(&first.state, &account, profile.id)
            .await
            .unwrap(),
        SyncOutcome::Unchanged
    );
    assert_eq!(
        first
            .sync
            .store()
            .get(&account, &remote.id)
            .await
            .unwrap()
            .revision,
        2
    );
}

#[tokio::test]
async fn the_local_store_checks_revisions() {
    let scratch = polyio::testing::ScratchDir::new("sync-store-revisions");
    let store = LocalSyncStore::new(scratch.path().join("cloud"));
    let account = SyncAccount {
        id: Uuid::new_v4(),
        name: "Steve".into(),
        token: None,
    };
    let payload = scratch.path().join("a.mrpack");
    std::fs::write(&payload, b"one").unwrap();
    let meta = oneclient_core::sharing::ShareMeta {
        format: 1,
        name: "Pack".into(),
        mc_version: "1.21.1".into(),
        mc_loader: GameLoader::Fabric,
        kind: ClusterKind::Modded,
        size: 3,
        sha512: "00".into(),
        created_at: None,
    };
    let upload = oneclient_core::sync::SyncUpload {
        meta: &meta,
        provisioned: false,
        device: "test",
    };

    let created = store.create(&account, &payload, upload).await.unwrap();
    assert_eq!(created.revision, 1);
    let updated = store
        .put(&account, &created.id, 1, &payload, upload)
        .await
        .unwrap();
    assert_eq!(updated.revision, 2);
    assert!(matches!(
        store.put(&account, &created.id, 1, &payload, upload).await,
        Err(oneclient_core::sync::SyncError::Conflict { revision: 2, .. })
    ));

    let stranger = SyncAccount {
        id: Uuid::new_v4(),
        name: "Alex".into(),
        token: None,
    };
    assert!(store.list(&stranger).await.unwrap().is_empty());
    assert_eq!(store.list(&account).await.unwrap().len(), 1);

    store.delete(&account, &created.id, Some(2)).await.unwrap();
    let listed = store.list(&account).await.unwrap();
    assert!(listed[0].deleted);
    assert!(matches!(
        store
            .download(&account, &created.id, &scratch.path().join("out.mrpack"))
            .await,
        Err(oneclient_core::sync::SyncError::Deleted(_))
    ));
}

#[test]
fn instances_sync_between_two_machines() {
    std::thread::Builder::new()
        .stack_size(64 * 1024 * 1024)
        .spawn(|| {
            tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .unwrap()
                .block_on(two_machines());
        })
        .unwrap()
        .join()
        .unwrap();
}

async fn two_machines() {
    let scratch = polyio::testing::ScratchDir::new("sync-two-machines");
    let cloud = scratch.path().join("cloud");
    let a = Machine::new(scratch.path(), &cloud, "machine-a").await;
    let b = Machine::new(scratch.path(), &cloud, "machine-b").await;
    let account = SyncAccount {
        id: Uuid::new_v4(),
        name: "Steve".into(),
        token: None,
    };

    let on_a = create_instance(&a, "Sync Pack").await;
    add_jar(&a, scratch.path(), on_a, "first.jar").await;
    a.write(on_a, "options.txt", b"fov:0.5").await;
    a.write(on_a, "config/polysprint/main.json", b"{\"on\":true}")
        .await;
    a.write(on_a, "config/session-token.json", b"secret").await;
    a.write(on_a, "saves/World A/level.dat", b"a-world").await;

    assert_eq!(
        a.sync.enable(&a.state, &account, on_a).await.unwrap(),
        SyncOutcome::Pushed { revision: 1 }
    );
    assert_eq!(
        a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap(),
        SyncOutcome::Unchanged,
        "an untouched instance exports the same way twice"
    );

    let report = b.sync.sync_all(&b.state, &account).await.unwrap();
    assert!(report.failed.is_empty(), "{:?}", report.failed);
    assert_eq!(report.created.len(), 1);
    let on_b = report.created[0];
    let pulled = b.state.clusters.get(on_b).await.unwrap();
    assert_eq!(pulled.name, "Sync Pack");
    assert_eq!(pulled.mc_loader, GameLoader::Fabric);
    assert_eq!(pulled.mc_loader_version.as_deref(), Some("0.16.5"));
    assert_eq!(b.mods(on_b).await, vec!["first.jar".to_string()]);
    assert_eq!(b.read(on_b, "options.txt").await, b"fov:0.5");
    let b_dir = b.game_dir(on_b).await;
    assert!(!b_dir.join("config/polysprint/main.json").exists());
    b.write(on_b, "config/polysprint/main.json", b"local-machine-b")
        .await;
    assert!(!b_dir.join("config/session-token.json").exists());
    assert!(!b_dir.join("saves/World A").exists());
    assert_eq!(b.status(&account, on_b).await, Some(SyncStatus::Synced));
    assert_eq!(
        b.sync.sync_cluster(&b.state, &account, on_b).await.unwrap(),
        SyncOutcome::Unchanged
    );

    b.write(on_b, "saves/World B/level.dat", b"b-world").await;
    a.write(on_a, "config/polysprint/main.json", b"{\"on\":false}")
        .await;
    add_jar(&a, scratch.path(), on_a, "second.jar").await;
    assert_eq!(
        a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap(),
        SyncOutcome::Pushed { revision: 2 }
    );
    let report = b.sync.sync_all(&b.state, &account).await.unwrap();
    assert_eq!(report.pulled, vec![on_b]);
    assert!(report.created.is_empty());
    assert_eq!(
        b.mods(on_b).await,
        vec!["first.jar".to_string(), "second.jar".to_string()]
    );
    assert_eq!(
        b.read(on_b, "config/polysprint/main.json").await,
        b"local-machine-b"
    );
    assert_eq!(b.read(on_b, "saves/World B/level.dat").await, b"b-world");

    a.write(on_a, "options.txt", b"fov:a").await;
    b.write(on_b, "options.txt", b"fov:b").await;
    assert_eq!(
        a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap(),
        SyncOutcome::Pushed { revision: 3 }
    );
    assert_eq!(
        b.sync.sync_cluster(&b.state, &account, on_b).await.unwrap(),
        SyncOutcome::Conflict { revision: 3 }
    );
    assert_eq!(
        b.status(&account, on_b).await,
        Some(SyncStatus::Conflict { revision: 3 })
    );
    assert_eq!(b.read(on_b, "options.txt").await, b"fov:b");

    let SyncOutcome::Copied {
        copy_cluster_id: copy,
    } = b
        .sync
        .resolve(&b.state, &account, on_b, Resolution::KeepBoth)
        .await
        .unwrap()
    else {
        panic!("keeping both makes a copy");
    };
    assert_ne!(copy, on_b);
    assert_eq!(b.read(on_b, "options.txt").await, b"fov:b");
    assert_eq!(b.read(copy, "options.txt").await, b"fov:a");
    assert_eq!(b.status(&account, on_b).await, Some(SyncStatus::Synced));
    assert_eq!(b.status(&account, copy).await, Some(SyncStatus::Synced));

    let report = a.sync.sync_all(&a.state, &account).await.unwrap();
    assert!(report.failed.is_empty(), "{:?}", report.failed);
    assert!(report.pulled.is_empty());
    assert_eq!(report.created.len(), 1, "B's copy shows up on A");
    let b_copy_on_a = report.created[0];
    assert_eq!(a.read(b_copy_on_a, "options.txt").await, b"fov:b");
    assert_eq!(a.read(on_a, "options.txt").await, b"fov:a");

    a.write(on_a, "options.txt", b"fov:a2").await;
    b.write(copy, "options.txt", b"fov:b2").await;
    a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap();
    assert!(matches!(
        b.sync.sync_cluster(&b.state, &account, copy).await.unwrap(),
        SyncOutcome::Conflict { .. }
    ));
    assert!(matches!(
        b.sync
            .resolve(&b.state, &account, copy, Resolution::KeepCloud)
            .await
            .unwrap(),
        SyncOutcome::Pulled { .. }
    ));
    assert_eq!(b.read(copy, "options.txt").await, b"fov:a2");

    a.write(on_a, "options.txt", b"fov:a3").await;
    b.write(copy, "options.txt", b"fov:b3").await;
    a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap();
    assert!(matches!(
        b.sync.sync_cluster(&b.state, &account, copy).await.unwrap(),
        SyncOutcome::Conflict { .. }
    ));
    assert!(matches!(
        b.sync
            .resolve(&b.state, &account, copy, Resolution::KeepLocal)
            .await
            .unwrap(),
        SyncOutcome::Pushed { .. }
    ));
    assert!(matches!(
        a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap(),
        SyncOutcome::Pulled { .. }
    ));
    assert_eq!(a.read(on_a, "options.txt").await, b"fov:b3");

    a.sync.disable(&account, b_copy_on_a).await.unwrap();
    assert_eq!(a.status(&account, b_copy_on_a).await, None);
    let report = b.sync.sync_all(&b.state, &account).await.unwrap();
    assert_eq!(report.removed, vec![on_b]);
    assert!(
        b.state.clusters.get(on_b).await.is_ok(),
        "the local copy stays"
    );
    assert_eq!(b.status(&account, on_b).await, None);

    a.sync.cluster_deleted(Some(&account), on_a).await.unwrap();
    let report = b.sync.sync_all(&b.state, &account).await.unwrap();
    assert_eq!(report.removed, vec![copy]);
    assert!(b.sync.statuses(&account).await.unwrap().is_empty());
}

#[test]
fn left_out_settings_stay_on_each_machine() {
    std::thread::Builder::new()
        .stack_size(64 * 1024 * 1024)
        .spawn(|| {
            tokio::runtime::Builder::new_current_thread()
                .enable_all()
                .build()
                .unwrap()
                .block_on(left_out_settings());
        })
        .unwrap()
        .join()
        .unwrap();
}

async fn left_out_settings() {
    let scratch = polyio::testing::ScratchDir::new("sync-left-out");
    let cloud = scratch.path().join("cloud");
    let a = Machine::new(scratch.path(), &cloud, "machine-a").await;
    let b = Machine::new(scratch.path(), &cloud, "machine-b").await;
    let account = SyncAccount {
        id: Uuid::new_v4(),
        name: "Steve".into(),
        token: None,
    };

    let on_a = create_instance(&a, "Left Out").await;
    a.write(on_a, "options.txt", b"fov:a").await;
    a.write(on_a, "optionsof.txt", b"{\"v\":1}").await;
    a.sync.enable(&a.state, &account, on_a).await.unwrap();
    let report = b.sync.sync_all(&b.state, &account).await.unwrap();
    let on_b = report.created[0];
    assert_eq!(b.read(on_b, "options.txt").await, b"fov:a");

    let left_out: std::collections::BTreeSet<String> =
        ["options.txt".to_string()].into_iter().collect();
    assert_eq!(
        a.sync
            .set_left_out(&a.state, &account, on_a, left_out.clone())
            .await
            .unwrap(),
        SyncOutcome::Pushed { revision: 2 }
    );
    let report = b.sync.sync_all(&b.state, &account).await.unwrap();
    assert_eq!(report.pulled, vec![on_b]);
    assert_eq!(
        b.sync.left_out(on_b).await.unwrap(),
        left_out,
        "the choice follows the instance to other computers"
    );

    b.write(on_b, "options.txt", b"fov:b").await;
    assert_eq!(
        b.sync.sync_cluster(&b.state, &account, on_b).await.unwrap(),
        SyncOutcome::Unchanged
    );
    a.write(on_a, "options.txt", b"fov:a2").await;
    a.write(on_a, "optionsof.txt", b"{\"v\":2}").await;
    assert_eq!(
        a.sync.sync_cluster(&a.state, &account, on_a).await.unwrap(),
        SyncOutcome::Pushed { revision: 3 }
    );
    let report = b.sync.sync_all(&b.state, &account).await.unwrap();
    assert_eq!(report.pulled, vec![on_b]);
    assert_eq!(b.read(on_b, "optionsof.txt").await, b"{\"v\":2}");
    assert_eq!(b.read(on_b, "options.txt").await, b"fov:b");
    assert_eq!(a.read(on_a, "options.txt").await, b"fov:a2");
}
