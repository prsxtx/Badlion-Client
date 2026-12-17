# Optional admin Forge addon for Minecraft 1.8.9

The ForgeCompat bridge accepts the reviewed local `sativa v10.jar` (951771 bytes,
SHA-256 `3b668a283f05cacc67af40f3a2de22a234459fc03ac7a59eafad1db99766ef20`).
The addon is not included in public client downloads. Stage it with
`branding/install-admin-forge-mod.ps1`; `-CheckOnly` verifies the file and destination.

At each game start the bridge validates the Microsoft/Minecraft launch identity
through Mojang's join proof and the fixed Titans HTTPS service, then requires a
fresh admin rank for that exact UUID and name. Credentials remain in memory.
Offline, declined online services, invalid sessions, other ranks and expired ranks
cannot activate the addon. Persisted rank display files and previous remapping
caches do not grant access. This controls the supplied launcher/client; local file
access does not make the user's computer an independent trust boundary.

The bridge removes bundled legacy Mixin/ASM implementations, remaps the addon and
its refmap to Ornithe, provides Forge's FOV event adapter and assigns Sativa mixins
priority 900 so Badlion's higher-priority injections remain valid. The initial
Sativa menu binding is Right Control (157). Existing saved custom bindings win.
The original addon JAR is never modified, and licensing checks are not removed.

The provided v9 JAR failed Java verification even without the bridge. It is not
enabled. This is compatibility for the reviewed v10 build on 1.8.9, not a general
implementation of every Forge API or support for arbitrary Forge mods.

Validation uses a separate offline, muted game directory: all 93 addon classes,
38 initialized modules, the rendered Sativa menu, native capes, client fonts,
cosmetic account switching, and denial with a stale remapping cache. The positive
run also activates ForgeCompat's global transformers and resource-pack registration.
The positive
compatibility probe directly loads the reviewed addon in a separate test artifact;
that test entrypoint is never shipped. A signed-in production admin session is not
part of the offline test and must still pass the live service check at startup.
