# Zoom compatibility with Titans Gameplay

The 26.2 gameplay edition's CameraHooks used a cancellable RETURN injection for calculateFov.
It called setReturnValue even when CameraSettings was disabled. This returned before Zoomify's
return modifier could run: Zoomify reported a divisor of 4 while the actual camera stayed at 70 degrees.

CameraHooks now uses ModifyReturnValue, allowing both camera modifiers to compose. The source change is
in C:/Users/TX/Desktop/adin-0.1/src/client/java/dev/koifih/client/mixin/rich/CameraHooks.java.
The normal source staging script for the gameplay edition copies this source too.

Compile that project's compileClientJava task with JDK 25, then use build.py with the verified gameplay
baseline, build/classes/java/client, the updated CameraHooks.java and an output JAR path. Only that class
and fabric.mod.json change; the source patch is embedded in the resulting 1.10.1+gameplay JAR.

Native offline checks are recorded in oneclient-unified/build/zoom-compat. They reproduce the failure
with the old gameplay module, then verify native C input, 70 -> 17.5 degree zoom, release, disabling
during zoom, and re-enabling with the complete installed 26.2 mod set. Core client JARs remain unchanged.
The 26.3 keyboard/zoom checks also pass; its full bundle check excludes an independently incompatible
Iris build which fails verification during startup, before the zoom test can run.

install.ps1 validates the candidate and baseline checksums, then atomically replaces the installed
26.2 gameplay JAR and verifies the rollback copy. Its existing filename is retained so launcher mod
preferences stay associated with the same file; fabric.mod.json identifies version 1.10.1+gameplay.
Use -CheckOnly to inspect it. -WaitForProcessId waits for the current game session to exit first.
The installation receipt records waiting/installed/failed; a waiting receipt means the active game
still has the original loaded code. The running installer is hidden and does not close Minecraft.
