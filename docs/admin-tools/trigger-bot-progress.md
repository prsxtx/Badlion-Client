# TriggerBot port validation

Status: local development only; not a published client release.

The LiquidBounce 0.43.0 TriggerBot/CrosshairAttacker options are implemented:
Human/Constant, CPS 1–30, MaxPerTick 1–5, ItemCooldown 0–2,
MissCooldown, OnItemUse Wait/Stop/Ignore, all ten weapon choices,
Criticals Smart/Ignore/Always, DelayPostStopUse 0–20 ticks.
Combat target categories are shared by the new combat ports.
The module queues native attack-key presses and leaves consumption to Minecraft.

On 2026-11-25, 15 focused tests passed after `:26.3-fabric:compileTestKotlin`:

- AttackClickerTest: 5/5 (cooldown/miss gates, manual-input replacement, boundary click, limits).
- CrosshairAttackPlanTest: 4/4 (Wait/Stop/Ignore, post-use delay, reset).
- CriticalDecisionTest: 4/4 (critical conditions, landing/cooldown timing, sprint cancellation).
- ServerAttackClockTest: 2/2 (real-time cooldown and 15-sample server tick estimate).

Tests ran through `StandaloneClickPlanTests.java` with JUnit assertions, without
the unavailable Fabric JUnit launcher. The Gradle test task was not reported as passing.

Native isolated offline fixtures passed on all seven supported versions:
1.21.1, 1.21.10, 1.21.11, 1.8.9, 26.1.2, 26.2 and 26.3. The successful snapshot
is retained in `native-bindings-validation-2026-11-25.json`, with exact hashes
of the development jars retained in each test run. Later edits require their
own validation and do not inherit those results. Native checks cover input queue,
target/weapon/miss filters, Admin/Owner access, immediate revocation and a
fall forecast that does not move the actual player or change the live blocks.
These fixtures do not prove behavior on an external multiplayer server.

The full eight-module request remains in progress. Do not treat this document,
the imported upstream references, or a successful build as completion of all ports.
