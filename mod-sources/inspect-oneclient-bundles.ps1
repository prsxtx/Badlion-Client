param([int]$ThrottleLimit = 5)

$ErrorActionPreference = 'Stop'
$metadataRoot = Join-Path $PSScriptRoot 'metadata/launcher-bundles'
New-Item -ItemType Directory -Path $metadataRoot -Force | Out-Null
$baseUrl = 'https://data-v2.polyfrost.org'
$catalogUrl = "$baseUrl/oneclient/bundles/metadata.json"
$catalog = Invoke-RestMethod -Uri $catalogUrl
ConvertTo-Json -InputObject $catalog -Depth 30 |
    Set-Content -LiteralPath (Join-Path $metadataRoot 'catalog.json') -Encoding utf8
$jobs = foreach ($version in $catalog.versions.PSObject.Properties) {
    foreach ($loader in $version.Value.PSObject.Properties) {
        foreach ($entry in $loader.Value) {
            [pscustomobject]@{
                mc_version = $version.Name
                loader = $loader.Name
                url = "$baseUrl$($entry.path)"
                path = $entry.path
                sha1 = $entry.sha1
                file_name = [IO.Path]::GetFileNameWithoutExtension($entry.path)
            }
        }
    }
}
$results = @($jobs | ForEach-Object -ThrottleLimit $ThrottleLimit -Parallel {
    $job = $_
    $metadataRoot = $using:metadataRoot
    $scratch = Join-Path $metadataRoot "$($job.file_name).mrpack.tmp"
    $archive = $null
    $reader = $null
    try {
        Invoke-WebRequest -Uri $job.url -OutFile $scratch -TimeoutSec 90
        $actual = (Get-FileHash -LiteralPath $scratch -Algorithm SHA1).Hash.ToLowerInvariant()
        if ($actual -ne $job.sha1) { throw "Bundle SHA-1 mismatch: $($job.file_name)" }
        $archive = [IO.Compression.ZipFile]::OpenRead($scratch)
        $entry = $archive.GetEntry('modrinth.index.json')
        if (!$entry) { throw "No modrinth.index.json in $($job.url)" }
        $reader = [IO.StreamReader]::new($entry.Open())
        $json = $reader.ReadToEnd()
        $manifest = $json | ConvertFrom-Json
        $json | Set-Content -LiteralPath (Join-Path $metadataRoot "$($job.file_name).json") -Encoding utf8
        [pscustomobject]@{
            mc_version = $job.mc_version; loader = $job.loader
            bundle_name = $manifest.name; category = $manifest.category
            bundle_enabled = $manifest.enabled; version_id = $manifest.versionId
            url = $job.url; expected_sha1 = $job.sha1; actual_sha1 = $actual
            manifest = $manifest; status = 'verified'
        }
    } finally {
        if ($reader) { $reader.Dispose() }
        if ($archive) { $archive.Dispose() }
        if (Test-Path -LiteralPath $scratch) { Remove-Item -LiteralPath $scratch -Force }
    }
})
ConvertTo-Json -InputObject $results -Depth 40 |
    Set-Content -LiteralPath (Join-Path $metadataRoot 'bundle-results.json') -Encoding utf8
$fileRows = foreach ($bundle in $results) {
    foreach ($file in $bundle.manifest.files) {
        if ($file.path -notmatch '^mods/.+\.jar$') { continue }
        $projectId = $null
        $sourceRepo = $null
        foreach ($download in $file.downloads) {
            if ($download -match '^https://cdn\.modrinth\.com/data/([^/]+)/') {
                $projectId = $Matches[1]
            } elseif ($download -match '^https://(?:github\.com|raw\.githubusercontent\.com)/([^/]+/[^/]+)/') {
                $sourceRepo = "https://github.com/$($Matches[1])"
            }
        }
        [pscustomobject]@{
            mc_version = $bundle.mc_version; loader = $bundle.loader
            bundle_name = $bundle.bundle_name; category = $bundle.category
            bundle_enabled = $bundle.bundle_enabled
            file_enabled = $file.enabled; hidden = $file.hidden; file_type = $file.type
            path = $file.path; sha1 = $file.hashes.sha1
            project_id = $projectId; source_repo = $sourceRepo
            id = $file.id; display_name = $file.overrides.name
            authors = $file.overrides.authors; downloads = $file.downloads
        }
    }
}
ConvertTo-Json -InputObject @($fileRows) -Depth 15 |
    Set-Content -LiteralPath (Join-Path $metadataRoot 'mod-files.json') -Encoding utf8
Write-Output "Verified bundles: $($results.Count)"
Write-Output "Version/loader pairs: $(@($results | ForEach-Object { "$($_.mc_version)/$($_.loader)" } | Sort-Object -Unique).Count)"
Write-Output "Mod file entries: $(@($fileRows).Count)"
Write-Output "Modrinth projects: $(@($fileRows.project_id | Where-Object { $_ } | Sort-Object -Unique).Count)"
Write-Output "GitHub repositories:"
$fileRows.source_repo | Where-Object { $_ } | Sort-Object -Unique
