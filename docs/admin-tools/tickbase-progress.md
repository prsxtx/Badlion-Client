# TickBase port progress

Client 0.1.48 is published and verified. Publication status is recorded in
`../titans-port/client-0.1.48-release.json` with the verified public release.

The neutral Timer ledger and TickBase engine adapt LiquidBounce 0.43.0 Timer,
RequestHandler, ModuleTickBase and its Timer/HoldFirst/BurstFirst modes. Coroutine
waits are explicit game-tick stages; held frames do not advance those stages.
HoldFirst replans while incoming packets continue to be processed. Timer boosts
spend saved balance, BurstFirst can borrow within its limit and repay by holding.
Provider revocation, world changes and disable cancel pending speed/hold requests.

On 2026-11-26, the focused suite passed 102 tests: the preceding 77, eight Timer
ledger cases, seven TickBase planning cases and ten TpAura engagement cases. Cases cover real-time balance,
within-frame bursts, hold-before-burst ordering, priority/expiry/revocation,
hold history, lost targets, critical preference and independent mode delays.
The initial 26.3 native frame-loop fixture passed; its exact snapshot is retained
in `timer-native-initial-2026-11-26.json`. This precedes the full module adapter.

The native adapter now contains cached local/remote player forecasts, server
hitboxes, crosshair/Aimbot selection, line of sight, attack cooldown, inferred
remote movement, knockback/armor resistance, hurt-time and enemy-cooldown checks.
The sidebar form retains all upstream options, independent mode delays/max ticks,
requirements, balance reset, Advantage and Visuals. Native visual geometry covers
balance ring, route, landing player/strike and fading afterimage.

The original default requirement is KillAura. KillAura itself is not among the
eight requested modules and is not installed by this port; that requirement
must be deselected to spend balance without it. A distinct optional cooperation
interface retains that original dependency instead of treating Aimbot as KillAura.

The adapter compiled for all seven versions. Separate native timing and visual
fixtures passed on 1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3.
`tickbase-native-validation-2026-11-26.json` retains seven timing/rendering pairs,
the exact artifact/probe hashes and four screenshots per version. Native timing
checks exercise accelerated local-player ticks, held frames that continue packet
phases, balance-funded bursts, held interpolation and immediate role revocation.
Module checks cover all three modes, unchanged live player during prediction,
invulnerable enemies, modern landing cooldown, requirements and binding actions.
The visual fixture requires a future landing in Timer/HoldFirst and separately
checks the shared native mesh for Timer/HoldFirst/BurstFirst/Hidden. Its camera
turn happens after the forecast; turning it before forecasting would miss the
test target and show only a balance ring.

The native renderer replaces the old synthetic cloth benchmark for 1.21.10,
1.21.11, 26.1.2 and 26.2, whose capes now follow the native rendering path.
The timer fixture retains a hold across the entire observed frame, including
low-frame-rate catch-up; a three-tick hold may legitimately expire mid-frame.
No runtime timing semantics were changed to accommodate that test correction.

A separate pre-world OneConfig HUD initialization deadlock was captured during
the 1.21.10 visual run; its single retry passed. See
`oneconfig-startup-race-2026-11-26.md`. The resolution is included in the final candidate.
That startup race has been fixed by moving the category-map and Compose revision
updates onto the UI thread. All seven source builds and final-candidate cold
starts pass after that fix. TpAura and Scaffold are now complete native modules;
their adapters, bindings, rendering and grouped settings are installed.

The final focused suite has 128 passing cases. Final-candidate functional tests
on all seven versions include TickBase's three modes, the real native frame
timer and its independent Scaffold participant. The original KillAura default
requirement remains explicit; a user who does not install KillAura must deselect
that requirement. See `release-0.1.48-native-validation.json` for exact final
artifact hashes and regression runs. Isolated offline fixtures do not prove
external multiplayer acceptance, perfect frame pacing or pixel-identical visuals.
