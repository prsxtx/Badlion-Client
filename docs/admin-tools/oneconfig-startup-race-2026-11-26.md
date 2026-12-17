# OneConfig HUD startup race

Observed during the isolated TickBase visual run for Minecraft 1.21.10:
`oneclient-unified/build/runtime-tests/1.21.10/runs/tab-performance-0.1.48-admin-tools-dev-1795694333253`.
The owned fixture timed out before entering a world. Its single retry passed
at `tab-performance-0.1.48-admin-tools-dev-1795694634587`.

A `jcmd Thread.print` snapshot is retained in
`oneclient-unified/build/logs/tickbase-1.21.10-startup-threads.log`.
It shows the render thread initializing `Hud`, blocked in
`Snapshot.registerApplyObserver` while acquiring the Compose snapshot monitor.
The `OneConfig-0` worker owns that monitor after updating
`ThirdPartyModCategories.revision`; its global-write observer waits for the
same `Hud` class initialization to finish. This is a circular class-initialization
wait, before TickBase runs. It is not evidence of a TickBase forecast/render stall.

The fix marshals both the category-map update and Compose revision increment to
`Platform.screen().runOnUiThread` inside the asynchronous category download
callback. JSON parsing remains on the worker. All seven OneConfig source builds
passed. The narrow ThirdPartyModCategories class delta is included in local
client development artifacts; full unrelated OneConfig changes are excluded.
Native cold starts on all seven versions reached the isolated world after this
fix. These bounded tests do not guarantee the absence of every startup race.
Release 0.1.48 includes this fix; the complete eight-module native validation passed on all seven versions.
