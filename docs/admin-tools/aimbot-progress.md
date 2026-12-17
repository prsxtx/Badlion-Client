# Aimbot port progress

Local development only. No 0.1.48 client release has been published.

The port contains LiquidBounce 0.43.0's target priorities, FOV and hurt-time
filters, range/wall range, lazy rotation, crystal selection, requirements,
axis and screen/container selections, point processors and all three smoothing
modes. Private Toggle/Hold/Smart bindings use the existing live Admin/Owner gate.

The TargetRenderer port includes Legacy, Circle, Image, GlowingCircle, Ghost,
Hearts, Text2D and Arrow, separate per-mode heights, colors, image source,
curve animation, orbit and heart settings. Marker textures are unchanged
upstream assets. Hearts tessellate the analytic boundary of the original SDF
for the shared legacy/modern rendering adapter; they do not use the original
fragment shader's per-fragment antialiasing. Custom images decode off-thread
once per selection, with bounded file/dimension sizes and stale upload checks.
Native rendering checks cover all eight appearances on seven versions, with
separate screenshot evidence; manual image review also checked representative
image, circle, heart and text output. These are development fixtures, not a
claim of pixel-identical original shaders or external multiplayer validation.

All 66 focused algorithm tests passed on 2026-11-25, including seven target-marker
tests for appearance defaults, height modes, curve timing, gradients, health and
absorption fill, depth selection, images and Ghost alpha decay.
The native Aimbot fixture and eight-mode drawing fixture passed on all seven
supported versions. `aimbot-native-validation-2026-11-25.json` records exact
artifact hashes, run directories, eight screenshots per version and successful
AutoTool/FastBreak/TriggerBot/binding regression checks. Functions tested include
native target acquisition, rotation, mouse input, axes, FOV, requirements,
target filters and immediate role revocation. The drawing fixture uses fixed
Linear rotation speed so a world's saved starting rotation cannot make a
marker remain behind the camera while the default smoothing settles.

The broader focused suite now has 77 passing tests, including eight Backtrack
state/connection tests and three wireframe/pose tests. Backtrack's native packet
adapter and all ESP modes passed isolated native checks on all seven versions.
Its private settings and visible sidebar also have reviewed native UI evidence.

The full request also requires Scaffold, Backtrack, TickBase and TpAura.
Scaffold, TickBase and TpAura have no functional switches yet.
