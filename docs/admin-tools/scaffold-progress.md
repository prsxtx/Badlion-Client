# Scaffold port status — 2026-11-26

Published client 0.1.48 implements and registers Scaffold for all seven supported
versions. Publication status and exact hashes are recorded in
`../titans-port/client-0.1.48-release.json` with the verified public release.

The port includes the original Scaffold modes/options schema and face/linear
geometry algorithms, four bridging techniques, SameY modes, towers, block
selection, prediction, rotations, native placement contexts, input, safe walk,
timer sharing, Blink, silent hotbar leases and placement rendering. The grouped
settings form retains bounded options and Toggle/Hold/Smart private bindings.
Optional separate modules such as KillAura and Clutch are not added by this
eight-module port. Native APIs and rendering require version-specific adapters.

Eight geometry and eight engine tests pass within the 128-test focused suite.
The final candidate's native fixtures passed on 1.8.9, 1.21.1, 1.21.10,
1.21.11, 26.1.2, 26.2 and 26.3. They check placement prediction, all four
technique plans, eight face factories, private selection, independent timer,
strict movement correction, sprint-jump correction, Eagle input and role denial.
Legacy terrain treats air as empty and verifies the native placement position
against the planned block. Blink retains each buffered packet's rotation and
flushes its owned queue before yielding to TpAura.

Exact final rendering, GUI and regression evidence is recorded separately in
`release-0.1.48-native-validation.json`. The tests prove local native prediction
and hooks, not acceptance of placement by arbitrary external servers.
