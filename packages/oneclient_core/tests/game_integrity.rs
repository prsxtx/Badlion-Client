use interfrost::api::minecraft::{AssetsIndex, VersionInfo};
use oneclient_common::paths;
use oneclient_events::{EventBus, GroupedProgressSession};

/// Uses an isolated launcher directory; no installed game or user files are touched.
#[tokio::test]
async fn preflight_detects_same_size_corruption_and_accepts_repaired_bytes() {
    let root = polyio::testing::ScratchDir::new("badlion-game-integrity");
    paths::set_launcher_dir(root.path().to_path_buf());
    let bytes = b"correct game bytes";
    let hash = polyio::sha1_bytes(bytes);
    let asset = paths::assets_object_dir()
        .unwrap()
        .join(&hash[..2])
        .join(&hash);
    let library = paths::libraries_dir()
        .unwrap()
        .join("example/test/1/test-1.jar");
    let client = paths::versions_dir()
        .unwrap()
        .join("integrity-test/integrity-test.jar");
    for file in [&asset, &library, &client] {
        std::fs::create_dir_all(file.parent().unwrap()).unwrap();
        std::fs::write(file, bytes).unwrap();
    }
    let version: VersionInfo = serde_json::from_value(serde_json::json!({
        "assetIndex": {"id":"test", "sha1":"", "size":0, "totalSize":0, "url":""},
        "assets":"test", "id":"integrity-test",
        "downloads":{"client":{"sha1":hash, "size":bytes.len(), "url":"https://example.invalid/client"}},
        "libraries":[{"name":"example:test:1", "downloads":{"artifact":{
            "sha1":hash, "size":bytes.len(), "url":"https://example.invalid/lib"}}}],
        "mainClass":"test.Main", "minimumLauncherVersion":0,
        "releaseTime":"2026-01-01T00:00:00Z", "time":"2026-01-01T00:00:00Z", "type":"release"
    })).unwrap();
    let assets = || {
        serde_json::from_value::<AssetsIndex>(serde_json::json!({
            "objects":{"test.bin":{"hash":hash,"size":bytes.len()}}
        }))
        .unwrap()
    };
    let (events, _receiver) = EventBus::channel();
    let progress = GroupedProgressSession::start(&events, "Integrity test");
    let (good, _) = oneclient_mc::verify_game_files(&progress, &version, assets(), "x86_64", false)
        .await
        .unwrap();
    assert_eq!((good.checked, good.corrupt, good.missing), (3, 0, 0));
    for file in [&asset, &library, &client] {
        std::fs::write(file, vec![0; bytes.len()]).unwrap();
    }
    let (bad, _) = oneclient_mc::verify_game_files(&progress, &version, assets(), "x86_64", false)
        .await
        .unwrap();
    assert_eq!((bad.corrupt, bad.missing), (3, 0));
    for file in [&asset, &library, &client] {
        assert!(!file.exists());
    }
    let (missing, _) =
        oneclient_mc::verify_game_files(&progress, &version, assets(), "x86_64", false)
            .await
            .unwrap();
    assert_eq!(missing.missing, 3);
    for file in [&asset, &library, &client] {
        std::fs::write(file, bytes).unwrap();
    }
    let (repaired, _) =
        oneclient_mc::verify_game_files(&progress, &version, assets(), "x86_64", false)
            .await
            .unwrap();
    assert_eq!((repaired.corrupt, repaired.missing), (0, 0));
}
