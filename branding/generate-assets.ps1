param([Parameter(Mandatory=$true)][string]$SourcePng)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$brandRoot = $PSScriptRoot
$workspace = Split-Path $brandRoot -Parent
$sourcePath = [IO.Path]::GetFullPath($SourcePng)
$logoPath = Join-Path $brandRoot 'logo.png'
if ($sourcePath -ne $logoPath) { [IO.File]::Copy($sourcePath, $logoPath, $true) }
$picture = [Drawing.Bitmap]::new($logoPath)
$pngs = @{}
try {
    foreach ($edge in @(16,24,32,48,64,128,256,512,1024)) {
        $bitmap = [Drawing.Bitmap]::new($edge,$edge,[Drawing.Imaging.PixelFormat]::Format32bppArgb)
        $graphics = [Drawing.Graphics]::FromImage($bitmap)
        try {
            $graphics.Clear([Drawing.Color]::Transparent)
            $graphics.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
            $graphics.PixelOffsetMode = [Drawing.Drawing2D.PixelOffsetMode]::HighQuality
            $ratio = [Math]::Min($edge / $picture.Width, $edge / $picture.Height)
            $width = [single]($picture.Width * $ratio)
            $height = [single]($picture.Height * $ratio)
            $rectangle = [Drawing.RectangleF]::new(($edge-$width)/2,($edge-$height)/2,$width,$height)
            $graphics.DrawImage($picture,$rectangle)
            $stream = [IO.MemoryStream]::new()
            try { $bitmap.Save($stream,[Drawing.Imaging.ImageFormat]::Png); $pngs[$edge] = $stream.ToArray() }
            finally { $stream.Dispose() }
        } finally { $graphics.Dispose(); $bitmap.Dispose() }
        [IO.File]::WriteAllBytes((Join-Path $brandRoot "logo-$edge.png"),$pngs[$edge])
    }

    # Lossless SVG paths for the existing SVG-only logo renderers; colors and alpha come from the supplied pixels.
    $colors = [Collections.Generic.Dictionary[string,Text.StringBuilder]]::new()
    for ($row=0; $row -lt $picture.Height; $row++) {
        $column=0
        while ($column -lt $picture.Width) {
            $pixel = $picture.GetPixel($column,$row)
            $start = $column
            do { $column++ } while ($column -lt $picture.Width -and $picture.GetPixel($column,$row).ToArgb() -eq $pixel.ToArgb())
            if ($pixel.A -eq 0) { continue }
            $key = '{0:x2}{1:x2}{2:x2}:{3}' -f $pixel.R,$pixel.G,$pixel.B,$pixel.A
            if (!$colors.ContainsKey($key)) { $colors[$key] = [Text.StringBuilder]::new() }
            $length = $column-$start
            [void]$colors[$key].Append("M$start $row h$length v1 H$start z")
        }
    }
    $svg = [Text.StringBuilder]::new()
    [void]$svg.Append('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 '+$picture.Width+' '+$picture.Height+'">')
    foreach ($entry in $colors.GetEnumerator()) {
        $parts=$entry.Key.Split(':')
        $opacity=([double]$parts[1]/255).ToString('0.######',[Globalization.CultureInfo]::InvariantCulture)
        $red=[Convert]::ToInt32($parts[0].Substring(0,2),16)
        $green=[Convert]::ToInt32($parts[0].Substring(2,2),16)
        $blue=[Convert]::ToInt32($parts[0].Substring(4,2),16)
        [void]$svg.Append('<path fill="rgb('+$red+','+$green+','+$blue+')" fill-opacity="'+$opacity+'" d="'+$entry.Value.ToString()+'"/>')
    }
    [void]$svg.Append('</svg>')
    [IO.File]::WriteAllText((Join-Path $brandRoot 'logo.svg'),$svg.ToString())
    $mark=$svg.ToString().Replace('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256">','<g transform="scale(0.25)">').Replace('</svg>','</g>')
    $wordmark='<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 420 64">'+$mark+'<text x="77" y="46" fill="rgb(46,173,208)" font-family="Arial, sans-serif" font-weight="700" font-size="42">Badlion Client</text></svg>'
    [IO.File]::WriteAllText((Join-Path $brandRoot 'client-wordmark.svg'),$wordmark)
} finally { $picture.Dispose() }

$icoStream=[IO.MemoryStream]::new()
$ico=[IO.BinaryWriter]::new($icoStream)
$icoSizes=@(16,24,32,48,64,128,256)
$ico.Write([UInt16]0); $ico.Write([UInt16]1); $ico.Write([UInt16]$icoSizes.Count)
$offset=6+16*$icoSizes.Count
foreach ($edge in $icoSizes) {
    $byteEdge=if($edge -eq 256){0}else{$edge}
    $ico.Write([byte]$byteEdge); $ico.Write([byte]$byteEdge); $ico.Write([byte]0); $ico.Write([byte]0)
    $ico.Write([UInt16]1); $ico.Write([UInt16]32); $ico.Write([UInt32]$pngs[$edge].Length); $ico.Write([UInt32]$offset)
    $offset += $pngs[$edge].Length
}
foreach ($edge in $icoSizes) { $ico.Write([byte[]]$pngs[$edge]) }
$ico.Flush(); [IO.File]::WriteAllBytes((Join-Path $brandRoot 'icon.ico'),$icoStream.ToArray()); $ico.Dispose(); $icoStream.Dispose()

function Write-BigEndian([IO.BinaryWriter]$Writer,[UInt32]$Value) {
    $bytes=[BitConverter]::GetBytes($Value); [Array]::Reverse($bytes); $Writer.Write($bytes)
}
$chunks=@(@('icp4',16),@('icp5',32),@('icp6',64),@('ic07',128),@('ic08',256),@('ic09',512),@('ic10',1024))
$total=8
foreach ($chunk in $chunks) { $total += 8+$pngs[$chunk[1]].Length }
$icnsStream=[IO.MemoryStream]::new(); $icns=[IO.BinaryWriter]::new($icnsStream)
$icns.Write([Text.Encoding]::ASCII.GetBytes('icns')); Write-BigEndian $icns ([UInt32]$total)
foreach ($chunk in $chunks) { $icns.Write([Text.Encoding]::ASCII.GetBytes($chunk[0])); Write-BigEndian $icns ([UInt32](8+$pngs[$chunk[1]].Length)); $icns.Write([byte[]]$pngs[$chunk[1]]) }
$icns.Flush(); [IO.File]::WriteAllBytes((Join-Path $brandRoot 'icon.icns'),$icnsStream.ToArray()); $icns.Dispose(); $icnsStream.Dispose()

$app=Join-Path $workspace 'packages/oneclient_app'
foreach ($edge in @(32,64,128,512)) { [IO.File]::WriteAllBytes((Join-Path $app "icons/${edge}x${edge}.png"),$pngs[$edge]) }
foreach ($name in @('128x128@2x.png','icon.png','StoreLogo.png','tray.png')) { [IO.File]::WriteAllBytes((Join-Path $app "icons/$name"),$pngs[256]) }
foreach ($name in @('icon.ico','icon.icns')) { [IO.File]::Copy((Join-Path $brandRoot $name),(Join-Path $app "icons/$name"),$true) }
[IO.File]::Copy($logoPath,(Join-Path $app 'assets/logo.png'),$true)
[IO.File]::Copy((Join-Path $brandRoot 'logo.svg'),(Join-Path $app 'assets/icons/icon-logo.svg'),$true)
& (Join-Path $brandRoot 'generate-dmg-background.ps1')
Write-Output 'Generated transparent PNG sizes, Windows ICO, macOS ICNS and color SVG from the supplied logo.'
