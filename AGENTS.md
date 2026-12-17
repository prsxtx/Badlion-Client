# Workspace cleanup after releases

After a substantial client or launcher update has been published and verified, run `./branding/cleanup-workspace.ps1` from the workspace and check its result before closing the release task. Use `-CheckOnly` to review the selected targets. Keep the current client release, its verified rollback release, the dependencies used by the runtime tests, sources, worlds, and release evidence.
