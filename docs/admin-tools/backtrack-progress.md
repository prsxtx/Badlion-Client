# Backtrack port progress

Development only. No 0.1.48 client release has been published.

The port adapts LiquidBounce 0.43.0 ModuleBacktrack, TrackedEntityPosition and
Blink ESP to the host's live Admin/Owner authorization. It includes Attack/Range
selection, range, delay, next-backtrack delay, tracking buffer, chance, all six
requirements, pause-on-hurt-time and the recent-attack window. Separate settings
are retained for Box, Model, Wireframe and None, including model light and
per-mode fill/outline colors. The private sidebar card includes Toggle/Hold/Smart
keyboard and mouse bindings.

Incoming packets are intercepted before ordinary native dispatch. A bounded
FIFO belongs to the exact connection, listener and world. Expiry and disable
replay same-world packets on the client thread; disconnect/world changes cannot
replay an old queue into a new listener. Chat and the player's hurt sound pass;
teleport, disconnect, respawn and death flush the queue. Position tracking uses
each version's native move/teleport/sync packet mapping.

On 2026-11-25, all seven supported versions passed the isolated native packet
fixture. `backtrack-native-packets-2026-11-25.json` retains exact hashes and logs
for attack selection, Netty interception, actual server position, expiry,
vanilla replay, disable flush and ordinary-account rejection. The fixture ages
specific entries and checks their removal: ongoing native traffic can add fresh
entries, so an empty queue is not a valid expiry assertion. These are offline
fixtures, not external multiplayer validation.

Eight state/connection tests and three pose/geometry tests passed as part of the
77-test algorithm suite. Wireframe geometry covers standing, crouching, swimming,
rotation and precision near the world border. Box and Wireframe use the shared
world overlay. Modern Model renders an independent native render state; legacy
adapters use the entity renderer and private outline buffers, preserving vanilla
spectator/outline rendering. Resource reload releases the private shaders and
targets; the next model frame recreates them. Native reload checks passed on
1.8.9 and 1.21.1, alongside screenshot inspection of normal models and colored
outlines on the legacy, early-modern and current renderers.

The final development artifacts passed native packet, input and all four ESP
mode checks on every supported version (1.8.9, 1.21.1, 1.21.10, 1.21.11,
26.1.2, 26.2, 26.3). `backtrack-native-rendering-2026-11-25.json` retains
the exact artifact hashes, logs and screenshots: five appearances per version,
plus the post-reload model on 1.8.9 and 1.21.1. The runs also passed the existing
AutoTool, FastBreak, TriggerBot, Aimbot, binding and role regression fixtures.

The native UI check also found and fixed a sidebar invalidation issue: its
visibility now reads the observable main-thread authorization state. Content,
settings saves, bindings and gameplay hooks retain their direct live checks.
`backtrack-ui-validation-2026-11-25.json` records the manually reviewed native
sidebar and expanded settings screenshot. The test driver reads each native
mouse-button code; 26.3's SDL primary-button value is 1, not the older value 0.

Scaffold, TickBase and TpAura remain unimplemented. This document does not claim
completion of all eight requested modules or publication of an update.
