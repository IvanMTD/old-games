# Генерирует иконку и образы мастера установки из логотипа Old Games.
# Запускать из любого каталога: powershell -File installer/make-branding.ps1
param(
    [string]$Root = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$branding = Join-Path $Root 'installer/branding'
$logoPath = Join-Path $branding 'logo.png'
if (-not (Test-Path $logoPath)) {
    throw "Не найден логотип: $logoPath"
}

$logo = [System.Drawing.Image]::FromFile($logoPath)
try {
    $parchment = $logo.GetPixel(8, 8)
    $ink = [System.Drawing.Color]::FromArgb(255, 58, 32, 18)

    function New-Canvas([int]$width, [int]$height) {
        $bmp = New-Object System.Drawing.Bitmap($width, $height, [System.Drawing.Imaging.PixelFormat]::Format24bppRgb)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
        $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
        $g.Clear($parchment)
        return @($bmp, $g)
    }

    function Draw-Logo($g, [int]$x, [int]$y, [int]$size) {
        $ratio = [Math]::Min($size / $logo.Width, $size / $logo.Height)
        $w = [int]($logo.Width * $ratio)
        $h = [int]($logo.Height * $ratio)
        $dx = $x + [int](($size - $w) / 2)
        $dy = $y + [int](($size - $h) / 2)
        $g.DrawImage($logo, $dx, $dy, $w, $h)
    }

    # Большой образ мастера: 164x314 (стандарт Inno Setup, modern style).
    $largePath = Join-Path $branding 'wizard-large.bmp'
    $pair = New-Canvas 164 314
    $bmp = $pair[0]; $g = $pair[1]
    try {
        $gold = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(255, 140, 96, 36), 1)
        $g.DrawRectangle($gold, 5, 5, 153, 303)
        Draw-Logo $g 12 18 140
        $titleFont = New-Object System.Drawing.Font('Georgia', 14, [System.Drawing.FontStyle]::Bold)
        $subFont = New-Object System.Drawing.Font('Georgia', 7, [System.Drawing.FontStyle]::Regular)
        $fmt = New-Object System.Drawing.StringFormat
        $fmt.Alignment = [System.Drawing.StringAlignment]::Center
        $g.DrawString('OLD GAMES', $titleFont, (New-Object System.Drawing.SolidBrush($ink)), (New-Object System.Drawing.RectangleF(4, 170, 156, 24)), $fmt)
        $g.DrawString('КЛАССИЧЕСКИЕ АРКАДЫ', $subFont, (New-Object System.Drawing.SolidBrush($ink)), (New-Object System.Drawing.RectangleF(4, 194, 156, 16)), $fmt)
        $g.DrawLine($gold, 30, 220, 134, 220)
        $g.DrawString('СРЕДНЕВЕКОВЫЙ ЗАЛ', $subFont, (New-Object System.Drawing.SolidBrush($ink)), (New-Object System.Drawing.RectangleF(4, 228, 156, 16)), $fmt)
        $bmp.Save($largePath, [System.Drawing.Imaging.ImageFormat]::Bmp)
        $titleFont.Dispose(); $subFont.Dispose(); $fmt.Dispose(); $gold.Dispose()
    } finally {
        $g.Dispose(); $bmp.Dispose()
    }

    # Малый образ для верхнего правого угла: 55x55.
    $smallPath = Join-Path $branding 'wizard-small.bmp'
    $pair = New-Canvas 55 55
    $bmp = $pair[0]; $g = $pair[1]
    try {
        $pen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(255, 140, 96, 36), 1)
        $g.DrawRectangle($pen, 1, 1, 52, 52)
        Draw-Logo $g 3 3 49
        $bmp.Save($smallPath, [System.Drawing.Imaging.ImageFormat]::Bmp)
        $pen.Dispose()
    } finally {
        $g.Dispose(); $bmp.Dispose()
    }

    # Многоразмерная иконка (PNG-записи внутри .ico, Vista+).
    $sizes = @(16, 24, 32, 48, 64, 128, 256)
    $frames = @()
    foreach ($size in $sizes) {
        $bmp = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        try {
            $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
            $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
            $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
            $g.Clear([System.Drawing.Color]::Transparent)
            $inset = [Math]::Max(1, [int]($size * 0.04))
            Draw-Logo $g $inset $inset ($size - 2 * $inset)
        } finally {
            $g.Dispose()
        }
        $ms = New-Object System.IO.MemoryStream
        $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
        $frames += [pscustomobject]@{ Size = $size; Bytes = $ms.ToArray() }
        $ms.Dispose(); $bmp.Dispose()
    }

    $icoPath = Join-Path $branding 'old-games.ico'
    $fs = [System.IO.File]::Create($icoPath)
    $bw = New-Object System.IO.BinaryWriter($fs)
    try {
        $bw.Write([uint16]0)                 # reserved
        $bw.Write([uint16]1)                 # type: icon
        $bw.Write([uint16]$frames.Count)     # image count
        $offset = 6 + 16 * $frames.Count
        foreach ($frame in $frames) {
            $s = $frame.Size
            $bw.Write([byte]($(if ($s -ge 256) { 0 } else { $s })))
            $bw.Write([byte]($(if ($s -ge 256) { 0 } else { $s })))
            $bw.Write([byte]0)               # palette colors
            $bw.Write([byte]0)               # reserved
            $bw.Write([uint16]1)             # color planes
            $bw.Write([uint16]32)            # bits per pixel
            $bw.Write([uint32]$frame.Bytes.Length)
            $bw.Write([uint32]$offset)
            $offset += $frame.Bytes.Length
        }
        foreach ($frame in $frames) {
            $bw.Write($frame.Bytes)
        }
    } finally {
        $bw.Dispose(); $fs.Dispose()
    }

    Write-Host "Готово: $icoPath, $largePath, $smallPath"
} finally {
    $logo.Dispose()
}
