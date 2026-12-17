$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$workspace = Split-Path $PSScriptRoot -Parent
$distribution = Join-Path $workspace 'packages/oneclient_app/distribution'
$logo = [Drawing.Image]::FromFile((Join-Path $PSScriptRoot 'logo.png'))
$frames = @()
try {
    foreach ($scale in @(1, 2)) {
        $bitmap = [Drawing.Bitmap]::new(600 * $scale, 400 * $scale)
        $bitmap.SetResolution(72 * $scale, 72 * $scale)
        $graphics = [Drawing.Graphics]::FromImage($bitmap)
        $titleFont = [Drawing.Font]::new('Arial', 28, [Drawing.FontStyle]::Bold, [Drawing.GraphicsUnit]::Pixel)
        $bodyFont = [Drawing.Font]::new('Arial', 16, [Drawing.FontStyle]::Regular, [Drawing.GraphicsUnit]::Pixel)
        $titleBrush = [Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#d3d9f3'))
        $bodyBrush = [Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#9ca3af'))
        $boxBrush = [Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#dfe2e6'))
        $arrowBrush = [Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#2badd1'))
        $center = [Drawing.StringFormat]::new()
        $center.Alignment = [Drawing.StringAlignment]::Center
        try {
            $graphics.ScaleTransform($scale, $scale)
            $graphics.SmoothingMode = [Drawing.Drawing2D.SmoothingMode]::AntiAlias
            $graphics.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
            $graphics.TextRenderingHint = [Drawing.Text.TextRenderingHint]::AntiAliasGridFit
            $graphics.Clear([Drawing.ColorTranslator]::FromHtml('#10171b'))
            $title = 'Install Badlion Launcher'
            $titleWidth = $graphics.MeasureString($title, $titleFont).Width
            $start = (600 - $titleWidth - 52) / 2
            $graphics.DrawImage($logo, [Drawing.RectangleF]::new($start, 40, 40, 40))
            $graphics.DrawString($title, $titleFont, $titleBrush, [single]($start + 52), [single]45)
            foreach ($x in @(86, 366)) {
                $shape = [Drawing.Drawing2D.GraphicsPath]::new()
                try {
                    $shape.AddArc($x, 116, 44, 44, 180, 90)
                    $shape.AddArc($x + 104, 116, 44, 44, 270, 90)
                    $shape.AddArc($x + 104, 259, 44, 44, 0, 90)
                    $shape.AddArc($x, 259, 44, 44, 90, 90)
                    $shape.CloseFigure()
                    $graphics.FillPath($boxBrush, $shape)
                } finally { $shape.Dispose() }
            }
            $arrow = [Drawing.PointF[]]@(
                [Drawing.PointF]::new(246, 188), [Drawing.PointF]::new(339, 188),
                [Drawing.PointF]::new(339, 175), [Drawing.PointF]::new(355, 191),
                [Drawing.PointF]::new(339, 207), [Drawing.PointF]::new(339, 194),
                [Drawing.PointF]::new(246, 194))
            $graphics.FillPolygon($arrowBrush, $arrow)
            $graphics.DrawString('Drag Badlion Launcher into the Applications folder', $bodyFont, $bodyBrush,
                [Drawing.RectangleF]::new(20, 322, 560, 35), $center)
            $suffix = if ($scale -eq 1) { '' } else { '@2x' }
            $bitmap.Save((Join-Path $distribution "dmg-background$suffix.png"), [Drawing.Imaging.ImageFormat]::Png)
        } finally {
            $graphics.Dispose(); $titleFont.Dispose(); $bodyFont.Dispose(); $center.Dispose()
            $titleBrush.Dispose(); $bodyBrush.Dispose(); $boxBrush.Dispose(); $arrowBrush.Dispose()
        }
        $frames += $bitmap
    }
    $codec = [Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | Where-Object MimeType -eq 'image/tiff'
    $parameters = [Drawing.Imaging.EncoderParameters]::new(1)
    try {
        $parameters.Param[0] = [Drawing.Imaging.EncoderParameter]::new([Drawing.Imaging.Encoder]::SaveFlag, [long][Drawing.Imaging.EncoderValue]::MultiFrame)
        $frames[0].Save((Join-Path $distribution 'dmg-background.tiff'), $codec, $parameters)
        $parameters.Param[0].Dispose()
        $parameters.Param[0] = [Drawing.Imaging.EncoderParameter]::new([Drawing.Imaging.Encoder]::SaveFlag, [long][Drawing.Imaging.EncoderValue]::FrameDimensionPage)
        $frames[0].SaveAdd($frames[1], $parameters)
        $parameters.Param[0].Dispose()
        $parameters.Param[0] = [Drawing.Imaging.EncoderParameter]::new([Drawing.Imaging.Encoder]::SaveFlag, [long][Drawing.Imaging.EncoderValue]::Flush)
        $frames[0].SaveAdd($parameters)
    } finally { $parameters.Dispose() }
} finally {
    $logo.Dispose()
    foreach ($frame in $frames) { $frame.Dispose() }
}
Write-Output 'Generated Badlion Launcher installer backgrounds at 1x and 2x.'
