# 从歌曲 flac 中取出内嵌封面原图，并与高清封面文件夹做相似度比对，输出 tools\covers\cover-map.txt
# 只读歌曲源文件，不改任何原始素材。
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$ffprobe = 'F:\ffmpeg\bin\ffprobe.exe'
$ffmpeg = 'F:\ffmpeg\bin\ffmpeg.exe'
$root = Split-Path -Parent $PSScriptRoot
$songs = 'C:\Users\32926\Desktop\新建文件夹'
$hd = 'C:\Users\32926\Desktop\新建文件夹 (5)'
$embedded = Join-Path $PSScriptRoot 'covers\embedded'
New-Item -ItemType Directory -Force -Path $embedded | Out-Null

$discs = Import-Csv -LiteralPath (Join-Path $root '唱片清单.csv') -Encoding UTF8
$files = Get-ChildItem -LiteralPath $songs -Filter *.flac -File

function Sig([System.Drawing.Image]$img) {
    $small = New-Object System.Drawing.Bitmap 8, 8
    $g = [System.Drawing.Graphics]::FromImage($small)
    $g.InterpolationMode = 'HighQualityBicubic'
    $g.DrawImage($img, 0, 0, 8, 8)
    $g.Dispose()
    $v = New-Object double[] 64
    for ($i = 0; $i -lt 64; $i++) {
        $c = $small.GetPixel($i % 8, [int][Math]::Floor($i / 8))
        $v[$i] = 0.299 * $c.R + 0.587 * $c.G + 0.114 * $c.B
    }
    $small.Dispose()
    return ,$v
}
function GrayDiff($a, $b) {
    $s = 0.0
    for ($i = 0; $i -lt 64; $i++) { $s += [Math]::Abs($a[$i] - $b[$i]) }
    return $s / 64
}

$report = New-Object System.Collections.Generic.List[string]
$embSig = @{}
foreach ($d in $discs) {
    $title = $d.曲名
    $cands = @($files | Where-Object { $_.Name.Contains($title) })
    if ($cands.Count -eq 0) { $report.Add("$($d.编号)`t未找到源文件`t$title"); continue }
    $file = $cands | Sort-Object Name.Length | Select-Object -First 1
    $out = Join-Path $embedded "$($d.编号).png"
    if (-not (Test-Path -LiteralPath $out)) {
        & $ffmpeg -hide_banner -loglevel error -y -i $file.FullName -an -frames:v 1 $out 2>$null
    }
    if (Test-Path -LiteralPath $out) {
        $img = [System.Drawing.Image]::FromFile($out)
        $embSig[$d.编号] = Sig $img
        $report.Add("$($d.编号)`t内嵌 $($img.Width)x$($img.Height)`t$title")
        $img.Dispose()
    } else {
        $report.Add("$($d.编号)`t无内嵌封面`t$title")
    }
}

$report.Add('')
$report.Add('--- 高清封面与内嵌封面的相似度（差值越小越像，<6 基本是同一张图） ---')
foreach ($f in Get-ChildItem -LiteralPath $hd -File) {
    $img = [System.Drawing.Image]::FromFile($f.FullName)
    $s = Sig $img
    $size = "$($img.Width)x$($img.Height)"
    $img.Dispose()
    $best = $embSig.Keys | ForEach-Object { [pscustomobject]@{ id = $_; diff = (GrayDiff $s $embSig[$_]) } } | Sort-Object diff | Select-Object -First 4
    $line = ($best | ForEach-Object { "$($_.id)=$([Math]::Round($_.diff, 1))" }) -join '  '
    $report.Add("$($f.Name)`t$size`t$line")
}
$report | Set-Content -LiteralPath (Join-Path $PSScriptRoot 'covers\cover-map.txt') -Encoding UTF8
$report
