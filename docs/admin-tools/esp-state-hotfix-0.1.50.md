# ESP/Chams render-state hotfix (0.1.50)

The 2026-11-26 Badlion 1.8.9 crash reached `GL11C.glDrawArrays` from
`VisualModels.render`, through Argentum's model display-list compilation, and
terminated in `nvoglv64.dll` while reading address `0x4`.

Fullscreen effect passes left their private shader/vertex-array object active
when the next entity model started. Resource setup and each model/composite pair
now have balanced cache-aware OpenGL state scopes. The legacy implementation's
attribute-stack snapshots are captured and restored exactly once each.

Image review also identified an existing legacy Glow defect. Its horizontal
distance-field pass stores valid covered pixels with zero alpha, which the
Minecraft 1.8.9 alpha test discarded. Fullscreen legacy effect passes now disable
alpha testing, with the previous game state restored by the enclosing scope.

The isolated old-release control fails the VAO boundary assertion before native
drawing. The final legacy candidate passes all 18 visual modes with four avatars,
at least 42,500 model-boundary checks, at least 64,000 effect alpha-state checks,
and nonempty distance-field pixels for all ten Glow styles. Screenshots confirm
visible legacy Glow and Chams. The six other exact-hash candidates each pass
their 18 native visual scenes; their hashes remained unchanged by the legacy-only
alpha fix and their successful runs are reused. All seven role-gate checks pass.

Only `NativeVisualRenderer.class`, legacy `VisualGl.class`, and client version/
source metadata change from 0.1.49. Other compressed ZIP entries are preserved.
GPU readback is used by the regression fixture only, not production rendering.

Evidence is under `oneclient-unified/build/esp-crash`: `crash-evidence.json`,
`native-validation.json`, `visual-review.json`, and the publication receipt.
The corresponding source archive includes the renderer changes and pinned
0.1.49 baseline download hashes. Stable rollback 0.1.48 and the 0.1.49 build
baseline are retained.

Tests use disposable, muted offline game worlds on the local NVIDIA GPU.
They do not establish authenticated external multiplayer acceptance or guarantee
frame timing on all machines. Publication is complete only when the signed
0.1.50 release receipt and final HTTPS verification exist.
