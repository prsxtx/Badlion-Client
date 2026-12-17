# TpAura port status — 2026-11-26

Published client 0.1.48 implements and registers TpAura for all seven supported
versions. Publication status and exact hashes are recorded in
`../titans-port/client-0.1.48-release.json` with the verified public release.

The LiquidBounce 0.43.0 six-phase engagement state machine retains Return/Stay,
hold duration, arrival/click prediction, dispatch wait, retries, reach/movement
margins, detour limit, unreachable-target exclusion and failure/setback rests.
Steps retain Length, Batches/Burst/Instant and PerTick. Disable undoes only the
owned trip, with world/connection checks. The module has private bindings, target
priorities, shared native attacks, full rotation settings and route rendering.

The pinned Minecraft Agent common library supplies route search. Native terrain
queries use a main-thread time budget rather than querying the live world from
an upstream worker. Position rewriting, block-update invalidation, rotation-only
packets, correction setbacks and 26.3 position-packet separators are connected
to the native network hooks. AI rotation models use the original parameter
files through a tested CPU evaluator; no runtime model download is required.
Optional independent upstream modules are not added by this eight-module port.
Version-specific native adapters and rendering replace upstream framework APIs;
this is not a claim that the entire upstream client's behavior or pixels match.

The final candidate passed native fixtures on 1.8.9, 1.21.1, 1.21.10, 1.21.11,
26.1.2, 26.2 and 26.3. The fixtures check all dispatch modes, arrival/attack
transitions, native attack hooks, Return/Stay, rotation-only packets, disable
cleanup, bindings and role denial. Ten deterministic engine tests are part of
the 128-test focused suite. Exact final rendering, GUI and regression evidence
is recorded separately in `release-0.1.48-native-validation.json`.

These are disposable offline native-client fixtures, not external multiplayer
server acceptance or anti-cheat compatibility tests.
