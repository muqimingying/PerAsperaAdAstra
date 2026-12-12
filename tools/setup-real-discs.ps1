# 依据真实音乐文件夹，重建 41 张唱片的数据与音频
#
# 用法：pwsh -File tools\setup-real-discs.ps1 [-SampleRate 192000] [-MaxRate 192000] [-Quality 6] [-SkipEncode]
param(
    [string]$MusicDir  = 'C:\Users\32926\Desktop\新建文件夹',
    [string]$FfmpegBin = 'F:\ffmpeg\bin',
    [int]$MaxRate      = 192000,   # 采样率上限：源文件高于此值才降采样，低于则保留原生
    [int]$Quality      = 6,
    [switch]$SkipEncode
)

$ErrorActionPreference = 'Stop'
$Root  = Split-Path -Parent $PSScriptRoot
$mod   = 'perasperaadastra'
$res   = Join-Path $Root 'src\main\resources'
$assets= Join-Path $res "assets\$mod"
$data  = Join-Path $res "data\$mod"
$out   = Join-Path $assets 'sounds'

$ffmpeg  = Join-Path $FfmpegBin 'ffmpeg.exe'
$ffprobe = Join-Path $FfmpegBin 'ffprobe.exe'
foreach ($x in @($ffmpeg, $ffprobe)) { if (-not (Test-Path -LiteralPath $x)) { throw "找不到 $x" } }

function Ensure-Dir([string]$p) { if (-not (Test-Path -LiteralPath $p)) { New-Item -ItemType Directory -Path $p -Force | Out-Null } }
function Write-JsonOk([string]$path, $obj) {
    Ensure-Dir (Split-Path -Parent $path)
    [System.IO.File]::WriteAllText($path, (($obj | ConvertTo-Json -Depth 12) + "`n"), (New-Object System.Text.UTF8Encoding($false)))
}
function Inv([double]$v) { $v.ToString([System.Globalization.CultureInfo]::InvariantCulture) }

# ---------- 1. 扫描并按固定顺序编号 ----------
$files = [System.Collections.Generic.List[System.IO.FileInfo]]::new()
Get-ChildItem -LiteralPath $MusicDir -File |
    Where-Object { $_.Extension -in '.flac', '.wav', '.mp3', '.m4a', '.ape', '.aiff', '.ogg' } |
    ForEach-Object { $files.Add($_) }
$files.Sort([Comparison[System.IO.FileInfo]] { param($a, $b) [string]::CompareOrdinal($a.Name, $b.Name) })

if ($files.Count -ne 41) { Write-Host "注意：找到 $($files.Count) 个音频文件，Disc 清单按实际数量生成。" }

$discs = @()
$i = 0
foreach ($f in $files) {
    $i++
    $base = $f.BaseName
    $artist = ''
    $title  = $base
    $m = [regex]::Match($base, '^(?<a>.+?)\s+-\s+(?<t>.+)$')
    if ($m.Success) { $artist = $m.Groups['a'].Value.Trim(); $title = $m.Groups['t'].Value.Trim() }

    $probe = & $ffprobe -v error -select_streams a:0 -show_entries stream=sample_rate,channels -show_entries format=duration -of csv=p=0 $f.FullName
    $parts = ($probe -join ',') -split ','
    $srcRate = [int]$parts[0]
    $dur = [double]$parts[2]
    $rate = [math]::Min($srcRate, $MaxRate)

    $discs += [pscustomobject]@{
        Index    = $i
        Id       = ('disc_{0:d2}' -f $i)
        Artist   = $artist
        Title    = $title
        Source   = $f.FullName
        SrcRate  = $srcRate
        Rate     = $rate
        Seconds  = [math]::Round($dur, 2)
    }
}
Write-Host "扫描到 $($discs.Count) 首。"

# ---------- 2. Disc.java ----------
$sb = [System.Text.StringBuilder]::new()
[void]$sb.AppendLine('package com.perasperaadastra;')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('import java.util.List;')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('/**')
[void]$sb.AppendLine(' * 唱片清单（由 tools/setup-real-discs.ps1 自动生成，勿手改）。')
[void]$sb.AppendLine(' * <p>')
[void]$sb.AppendLine(' * 时长取自音频文件的真实长度，必须一致，否则音乐会被提前掐断或空转。')
[void]$sb.AppendLine(' * 音频文件位于 {@code assets/perasperaadastra/sounds/<id>.ogg}。')
[void]$sb.AppendLine(' */')
[void]$sb.AppendLine('public record Disc(String id, String title, String artist, float seconds) {')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('    public static final List<Disc> ALL = List.of(')
for ($k = 0; $k -lt $discs.Count; $k++) {
    $d = $discs[$k]
    $t = $d.Title.Replace('\', '\\').Replace('"', '\"')
    $a = $d.Artist.Replace('\', '\\').Replace('"', '\"')
    $comma = if ($k -lt $discs.Count - 1) { ',' } else { '' }
    [void]$sb.AppendLine(('            new Disc("{0}", "{1}", "{2}", {3}F){4}' -f $d.Id, $t, $a, (Inv $d.Seconds), $comma))
}
[void]$sb.AppendLine('    );')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('    /** 物品名：唱片 · 曲名 */')
[void]$sb.AppendLine('    public String itemNameKey() { return "item.perasperaadastra." + this.id; }')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('    /** 播放时的曲名提示：曲名 — 艺人 */')
[void]$sb.AppendLine('    public String songNameKey() { return "jukebox_song.perasperaadastra." + this.id; }')
[void]$sb.AppendLine('}')
$javaPath = Join-Path $Root 'src\main\java\com\perasperaadastra\Disc.java'
[System.IO.File]::WriteAllText($javaPath, $sb.ToString(), (New-Object System.Text.UTF8Encoding($false)))
Write-Host "已写入 Disc.java"

# ---------- 3. sounds.json / jukebox_song / lang ----------
$sounds = [ordered]@{}
$langZh = [ordered]@{}
$langEn = [ordered]@{}
$langZh["itemGroup.$mod"] = '循此苦旅 以达天际'
$langEn["itemGroup.$mod"] = 'Per Aspera Ad Astra'
$langZh["block.$mod.record_player"] = '黑胶唱片机'
$langEn["block.$mod.record_player"] = 'Record Player'
$langZh["item.$mod.headphones"] = '耳机'
$langEn["item.$mod.headphones"] = 'Headphones'

foreach ($d in $discs) {
    # stream=true：走流式解码，192 kHz 长曲也不会整首进内存
    $sounds[$d.Id] = @{ sounds = @(@{ name = $d.Id; stream = $true }) }

    Write-JsonOk (Join-Path $data "jukebox_song\$($d.Id).json") ([ordered]@{
        sound_event       = "$mod`:$($d.Id)"
        description       = @{ translate = "jukebox_song.$mod.$($d.Id)" }
        length_in_seconds = $d.Seconds
        comparator_output = (($d.Index - 1) % 15) + 1
    })

    $titleIt = if ($d.Artist) { "《$($d.Title)》" } else { "《$($d.Title)》" }
    $langZh["item.$mod.$($d.Id)"] = "唱片 · $($d.Title)"
    $langZh["jukebox_song.$mod.$($d.Id)"] = if ($d.Artist) { "$($d.Title) — $($d.Artist)" } else { $d.Title }
    $langEn["item.$mod.$($d.Id)"] = "Disc · $($d.Title)"
    $langEn["jukebox_song.$mod.$($d.Id)"] = if ($d.Artist) { "$($d.Title) — $($d.Artist)" } else { $d.Title }
}
Write-JsonOk (Join-Path $assets 'sounds.json') $sounds
Write-JsonOk (Join-Path $assets 'lang\zh_cn.json') $langZh
Write-JsonOk (Join-Path $assets 'lang\en_us.json') $langEn
Write-Host "已写入 sounds.json / lang / $($discs.Count) 个 jukebox_song"

# ---------- 4. 编码 ----------
if (-not $SkipEncode) {
    Ensure-Dir $out
    $total = 0L
    foreach ($d in $discs) {
        $dst = Join-Path $out "$($d.Id).ogg"
        & $ffmpeg -y -hide_banner -loglevel error -i $d.Source -vn -map_metadata -1 `
            -ac 2 -ar $d.Rate -c:a libvorbis -q:a $Quality $dst
        if ($LASTEXITCODE -ne 0) { throw "编码失败：$($d.Source)" }
        $len = (Get-Item -LiteralPath $dst).Length
        $total += $len
        $realDur = & $ffprobe -v error -show_entries format=duration -of default=noprint_wrappers=1:nokey=1 $dst
        Write-Host ("{0}  {1,6:N1}s  {2,5} Hz  {3,7:N1} MB" -f $d.Id, [double]$realDur, $d.Rate, ($len / 1MB))
    }
    Write-Host ("合计 {0:N1} MB" -f ($total / 1MB))
}
Write-Host '完成。下一步：gradlew.bat build'
