param([switch]$SkipCompile)
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
$project = Join-Path $taskRoot 'modules\PolyPlus'
$java = 'C:\Program Files\Java\jdk-25\bin\java.exe'
if (-not (Test-Path -LiteralPath $java)) { throw 'The native test JDK 25 is missing.' }
if (-not $SkipCompile) {
    $runtime = (Get-Content -LiteralPath (Join-Path $taskRoot 'build\runtime\classpath.json') -Raw | ConvertFrom-Json).jar
    Push-Location $project
    try {
        & $java -Xmx64m -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain `
            :26.3-fabric:compileTestKotlin --offline --console=plain --no-daemon --max-workers=2 `
            '-Dorg.gradle.jvmargs=-Xmx2G' '-Dfabric.loom.ci=true' '-Pkotlin.compiler.execution.strategy=in-process' `
            -I ..\..\gradle\unified.init.gradle "-Doneclient.unified.runtime=$runtime" `
            *> (Join-Path $taskRoot 'build\logs\admin-tools-unit-compile.log')
        if ($LASTEXITCODE -ne 0) { throw 'Port test compilation failed; see admin-tools-unit-compile.log.' }
    } finally { Pop-Location }
}
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$dependencies = @('org.jetbrains.kotlin\kotlin-stdlib', 'org.joml\joml', 'it.unimi.dsi\fastutil',
    'org.junit.jupiter\junit-jupiter-api', 'org.junit.platform\junit-platform-commons',
    'org.opentest4j\opentest4j', 'org.apiguardian\apiguardian-api')
$jars = foreach ($dependency in $dependencies) {
    $jar = Get-ChildItem -LiteralPath (Join-Path $cache $dependency) -Recurse -File -Filter '*.jar' |
        Where-Object { $_.Name -notmatch '(sources|javadoc)' } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($null -eq $jar) { throw "Missing cached test dependency: $dependency" }
    $jar.FullName
}
$agent = Join-Path (Split-Path $taskRoot -Parent) 'integrations\liquidbounce\minecraft-agent\common\build\libs\minecraft-agent-common-1.0.0-SNAPSHOT.jar'
if (-not (Test-Path -LiteralPath $agent)) { throw 'Pinned navigation dependency is missing.' }
$classpath = (@($agent,(Join-Path $project 'versions\26.3-fabric\build\classes\kotlin\main'),
    (Join-Path $project 'versions\26.3-fabric\build\classes\kotlin\test')) + $jars) -join ';'
$runner = Join-Path $taskRoot 'build\inspection\StandaloneClickPlanTests.java'
if (-not (Test-Path -LiteralPath $runner)) { throw 'The standalone JUnit assertion runner is missing.' }
$suites = @(
    @('clicking.ClickPlanTest', 10), @('clicking.AttackClickerTest', 5), @('clicking.CrosshairAttackPlanTest', 4),
    @('clicking.CriticalDecisionTest', 4), @('combat.ServerAttackClockTest', 2), @('input.ModuleBindStateTest', 4),
    @('inventory.HotbarPlanTest', 5), @('AutoToolSettingsTest', 4), @('aiming.AngleSmoothingTest', 4),
    @('aiming.AimGeometryTest', 4), @('aiming.AimPointTrackerTest', 5), @('aiming.AimRaytraceTest', 3), @('aiming.AimbotEngineTest', 5),
    @('aiming.TargetMarkerTest', 7), @('backtrack.BacktrackStateTest', 8), @('backtrack.BacktrackWireframeTest', 3),
    @('timing.TimerLedgerTest', 8), @('tickbase.TickBaseEngineTest', 7), @('tpaura.TpAuraEngineTest', 10),
    @('aiming.CombatRotationModelTest', 5), @('aiming.PrivateRotationsTest', 5), @('scaffold.ScaffoldGeometryTest', 8), @('scaffold.ScaffoldEngineTest', 8), @('visual.VisualGeometryTest', 7)
)
foreach ($suite in $suites) {
    $name = 'org.polyfrost.polyplus.client.admin.' + $suite[0]
    $log = Join-Path $taskRoot ('build\logs\admin-tools-unit-' + $suite[0] + '.log')
    & $java -cp $classpath $runner $name $suite[1] | Tee-Object -FilePath $log
    if ($LASTEXITCODE -ne 0) { throw "Port test suite failed: $name" }
}
