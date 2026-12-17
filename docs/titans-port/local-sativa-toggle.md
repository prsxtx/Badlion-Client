# Sativa in the local mod list

Launcher 2.9.17 adds the existing private Sativa v10 installation to Badlion 1.8.9 → Mods → Local, and to All. Search and the enabled/disabled filter include this entry. It is visible only to currently verified administrators, like the rest of the local mod manager.

The switch renames `sativa-v10.jar` to `sativa-v10.jar.disabled` and back in the selected profile's game directory, under `.badlion/admin-mods/1.8.9`. Close Minecraft before switching; the next launch applies the change. Changes hold the launch mod synchronization lock and reject active sessions to avoid racing the Forge bridge during startup. The bridge discovers only the enabled filename and still checks fresh administrator authorization. Previously remapped caches do not independently enable the addon.

No private JAR is included in the launcher, public client downloads, or cloud snapshots. Both switch directions check the reviewed original size (951771 bytes) and SHA-256 (`3b668a283f05cacc67af40f3a2de22a234459fc03ac7a59eafad1db99766ef20`). Missing, modified, or conflicting copies produce an error without replacing any file. Concurrent launcher changes are serialized and authorization is rechecked after waiting. The normal local mod manager remains unchanged.

Core regression coverage checks a persisted round trip, repeated requests, unchanged bytes, missing files, modified files, and conflicting enabled/disabled copies. A native Freya fixture renders the enabled, disabled, and invalid-file states. Release evidence is recorded alongside the launcher release receipt after verification.

The signed 2.9.17 installer and public HTTPS download are verified in `launcher-2.9.17-release.json`. The existing local Range module is configured on this computer with its 4.5 setting, All Items mode, and Combo Mode disabled. `oneclient-unified/build/logs/sativa-range-1.8.9-0.1.27.json` records a native, isolated test: a test entity beyond vanilla attack range was missed with the module off and targeted with it on. This tests client targeting; multiplayer hit acceptance remains controlled by the server.

The previous Modules.txt and Values.txt are preserved in `oneclient-unified/build/logs/sativa-config-backup-20261116-154037`. The applied hashes are recorded in `oneclient-unified/build/logs/sativa-config-applied.json`. Restart Minecraft to load these values. Workspace cleanup completed without errors; current client 0.1.27, verified rollback 0.1.26, runtime test dependencies, worlds, sources, and release evidence remain available.
