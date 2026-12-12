# 为每首歌生成两个版本：
#   disc_NN.ogg          单声道（默认，保留空间感）
#   disc_NN_stereo.ogg   立体声（戴上耳机后播放）
#
# 用法：pwsh -File tools\build-audio.ps1 [-MaxRate 192000] [-Quality 6]
param(
    [string]$MusicDir  = 'C:\Users\32926\Desktop\新建文件夹',
    [string]$FfmpegBin = 'F:\ffmpeg\bin',
    [int]$MaxRate      = 192000,
    [int]$Quality      = 6
)

$ErrorActionPreference = 'Stop'
$Root  = Split-Path -Parent $PSScriptRoot
$mod   = 'perasperaadastra'
$res   = Join-Path $Root 'src\main\resources'
$assets= Join-Path $res "assets\$mod"
$out   = Join-Path $assets 'sounds'
$data  = Join-Path $res "data\$mod"

$ffmpeg  = Join-Path $FfmpegBin 'ffmpeg.exe'
$ffprobe = Join-Path $FfmpegBin 'ffprobe.exe'
foreach ($x in @($ffmpeg, $ffprobe)) { if (-not (Test-Path -LiteralPath $x)) { throw "找不到 $x" } }
if (-not (Test-Path -LiteralPath $out)) { New-Item -ItemType Directory -Path $out -Force | Out-Null }

function Write-JsonOk([string]$path, $obj) {
    if (-not (Test-Path -LiteralPath (Split-Path -Parent $path))) {
        New-Item -ItemType Directory -Path (Split-Path -Parent $path) -Force | Out-Null
    }
    [System.IO.File]::WriteAllText($path, (($obj | ConvertTo-Json -Depth 12) + "`n"), (New-Object System.Text.UTF8Encoding($false)))
}
function Inv([double]$v) { $v.ToString([System.Globalization.CultureInfo]::InvariantCulture) }

# 与 setup-real-discs.ps1 相同的排序规则，保证编号稳定
$files = [System.Collections.Generic.List[System.IO.FileInfo]]::new()
Get-ChildItem -LiteralPath $MusicDir -File |
    Where-Object { $_.Extension -in '.flac', '.wav', '.mp3', '.m4a', '.ape', '.aiff', '.ogg' } |
    ForEach-Object { $files.Add($_) }
$files.Sort([Comparison[System.IO.FileInfo]] { param($a, $b) [string]::CompareOrdinal($a.Name, $b.Name) })

$sounds = [ordered]@{}
$i = 0
foreach ($f in $files) {
    $i++
    $id = 'disc_{0:d2}' -f $i
    $probe = (& $ffprobe -v error -select_streams a:0 -show_entries stream=sample_rate -of csv=p=0 $f.FullName) -join ''
    $rate = [math]::Min([int]$probe, $MaxRate)

    # 单声道：左右混为一路，引擎才能把它当作点声源做声像定位
    $mono = Join-Path $out "$id.ogg"
    & $ffmpeg -y -hide_banner -loglevel error -i $f.FullName -vn -map_metadata -1 `
        -ac 1 -ar $rate -c:a libvorbis -q:a $Quality $mono
    if ($LASTEXITCODE -ne 0) { throw "单声道编码失败：$($f.Name)" }

    # 立体声：原样保留左右声像
    $stereo = Join-Path $out "$($id)_stereo.ogg"
    & $ffmpeg -y -hide_banner -loglevel error -i $f.FullName -vn -map_metadata -1 `
        -ac 2 -ar $rate -c:a libvorbis -q:a $Quality $stereo
    if ($LASTEXITCODE -ne 0) { throw "立体声编码失败：$($f.Name)" }

    $dur = [math]::Round([double](& $ffprobe -v error -show_entries format=duration `
            -of default=noprint_wrappers=1:nokey=1 $mono), 2)

    # sounds.json：两个版本都必须 stream=true
    $sounds[$id]              = @{ sounds = @(@{ name = "perasperaadastra:$id";              stream = $true }) }
    $sounds["$($id)_stereo"]  = @{ sounds = @(@{ name = "perasperaadastra:$($id)_stereo"; stream = $true }) }

    # 时长以单声道版为准，写回数据与清单
    $jp = Join-Path $data "jukebox_song\$id.json"
    if (Test-Path -LiteralPath $jp) {
        $raw = Get-Content -LiteralPath $jp -Raw
        $raw = $raw -replace '"length_in_seconds":\s*[\d.]+', ('"length_in_seconds": ' + (Inv $dur))
        [System.IO.File]::WriteAllText($jp, $raw, (New-Object System.Text.UTF8Encoding($false)))
    }

    Write-Host ("{0}  {1,7:N1}s  {2,6} Hz  mono {3,6:N2} MB / stereo {4,6:N2} MB" -f `
        $id, $dur, $rate, ((Get-Item $mono).Length / 1MB), ((Get-Item $stereo).Length / 1MB))
}

Write-JsonOk (Join-Path $assets 'sounds.json') $sounds
$total = (Get-ChildItem -LiteralPath $out -Filter *.ogg | Measure-Object Length -Sum).Sum
Write-Host ("完成：{0} 个文件，合计 {1:N1} MB" -f (Get-ChildItem -LiteralPath $out -Filter *.ogg).Count, ($total / 1MB))
Write-Host '下一步：gradlew.bat build'
