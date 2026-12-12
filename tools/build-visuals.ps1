# 生成唱片机的全部美术资源：封面、木头/黄铜贴图、耳机贴图、方块模型、方块状态、物品模型。
# 用法：pwsh -File tools\build-visuals.ps1
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root   = Split-Path -Parent $PSScriptRoot
$assets = Join-Path $root 'src\main\resources\assets\perasperaadastra'
$songs  = 'C:\Users\32926\Desktop\新建文件夹'
$ffmpeg = 'F:\ffmpeg\bin\ffmpeg.exe'
$ns     = 'perasperaadastra'

foreach ($d in 'textures\item', 'textures\block', 'textures\entity', 'textures\misc', 'models\block', 'models\item', 'blockstates') {
    New-Item -ItemType Directory -Force -Path (Join-Path $assets $d) | Out-Null
}
$utf8 = New-Object Text.UTF8Encoding $false
function Write-Json($path, $text) { [IO.File]::WriteAllText($path, $text, $utf8) }

# ---------- 1. 封面：物品图标 = 专辑封面（128×128） ----------
$lang = Get-Content -LiteralPath (Join-Path $assets 'lang\zh_cn.json') -Raw | ConvertFrom-Json -AsHashtable
$files = Get-ChildItem -LiteralPath $songs -Filter *.flac
$extra = Join-Path $PSScriptRoot 'covers'      # 没有内嵌封面的歌，手工补图放这里：<曲名拼音>.png
$missing = @()
$mapping = @{
    'disc_08' = 'nansanhuan.png'   # DOUDOU - 南三环东路（原始文件无内嵌封面）
}
foreach ($id in ($lang.Keys | Where-Object { $_ -like 'jukebox_song.perasperaadastra.disc_*' } | Sort-Object)) {
    $disc = $id.Split('.')[-1]
    $desc = $lang[$id]
    if ($desc -notmatch '^(.*) — (.*)$') { throw "无法解析歌曲描述：$desc" }
    $title = $Matches[1]; $artist = $Matches[2]
    $out = Join-Path $assets "textures\item\$disc.png"
    if ($mapping.ContainsKey($disc)) {
        $src = Join-Path $extra $mapping[$disc]
        $img = [Drawing.Image]::FromFile($src)
        $bmp = New-Object Drawing.Bitmap 128, 128
        $g = [Drawing.Graphics]::FromImage($bmp)
        $g.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $g.DrawImage($img, 0, 0, 128, 128)
        $g.Dispose(); $bmp.Save($out, [Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose(); $img.Dispose()
        "封面(补图)  $disc <- $src"
        continue
    }
    $hit = $files | Where-Object { $_.BaseName -ceq "$artist - $title" }
    if (-not $hit) { $missing += "$disc  $artist - $title"; continue }
    & $ffmpeg -y -loglevel error -i $hit.FullName -an -vf 'scale=128:128' -frames:v 1 $out
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $out)) { $missing += "$disc  封面提取失败"; continue }
    "封面        $disc <- $($hit.Name)"
}
if ($missing.Count) { $missing | ForEach-Object { "缺少封面：$_" } }

# ---------- 2. 程序化贴图 ----------
function New-Bmp([int]$w, [int]$h, [scriptblock]$draw, [string]$path) {
    $bmp = New-Object Drawing.Bitmap $w, $h
    $g = [Drawing.Graphics]::FromImage($bmp)
    $g.Clear([Drawing.Color]::Transparent)
    $g.Dispose()
    & $draw $bmp
    $bmp.Save($path, [Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}
function C([int]$r, [int]$g, [int]$b) { [Drawing.Color]::FromArgb(255, [Math]::Clamp($r, 0, 255), [Math]::Clamp($g, 0, 255), [Math]::Clamp($b, 0, 255)) }
function Fill($bmp, [int]$x, [int]$y, [int]$w, [int]$h, $color) {
    $g = [Drawing.Graphics]::FromImage($bmp); $g.FillRectangle((New-Object Drawing.SolidBrush $color), $x, $y, $w, $h); $g.Dispose()
}
function Grain($bmp, [int]$r, [int]$g, [int]$b, [int]$amp, [int]$seed, [int[]]$lines, [bool]$vertical) {
    $rnd = [Random]::new($seed)
    for ($y = 0; $y -lt $bmp.Height; $y++) {
        for ($x = 0; $x -lt $bmp.Width; $x++) {
            $n = $rnd.Next(-$amp, $amp + 1)
            $bmp.SetPixel($x, $y, (C ($r + $n) ($g + $n) ($b + $n)))
        }
    }
    foreach ($l in $lines) {
        for ($i = 0; $i -lt 16; $i++) {
            $n = $rnd.Next(-5, 6)
            if ($vertical) { $bmp.SetPixel($l, $i, (C ($r - 26 + $n) ($g - 16 + $n) ($b - 10 + $n))) }
            else           { $bmp.SetPixel($i, $l, (C ($r - 26 + $n) ($g - 16 + $n) ($b - 10 + $n))) }
        }
    }
}

$blk = Join-Path $assets 'textures\block'
# 胡桃木侧板：竖向木纹 + 板缝
New-Bmp 16 16 { param($b) Grain $b 96 62 40 9 11 @(3, 8, 13) $true; Fill $b 0 0 16 1 (C 66 42 27); Fill $b 0 15 16 1 (C 66 42 27) } (Join-Path $blk 'record_player_side.png')
# 顶板：深胡桃木横向木纹
New-Bmp 16 16 { param($b) Grain $b 80 50 32 8 23 @(4, 11) $false } (Join-Path $blk 'record_player_top.png')
# 黄铜：带暗边
New-Bmp 16 16 { param($b) Grain $b 198 160 84 12 7 @() $false; Fill $b 0 0 16 1 (C 150 112 52); Fill $b 0 15 16 1 (C 150 112 52); Fill $b 0 0 1 16 (C 150 112 52); Fill $b 15 0 1 16 (C 150 112 52) } (Join-Path $blk 'brass.png')
# 前面板音孔格栅
New-Bmp 16 16 { param($b) Grain $b 34 28 26 4 5 @() $false; foreach ($x in 1, 5, 9, 13) { Fill $b $x 0 2 16 (C 62 50 44) } } (Join-Path $blk 'grille.png')
# 深色木（旋钮）
New-Bmp 16 16 { param($b) Grain $b 54 36 26 6 31 @(6, 12) $false } (Join-Path $blk 'record_player_dark.png')
# 纯白：唱臂/转盘用的"无贴图"着色底
New-Bmp 16 16 { param($b) Fill $b 0 0 16 16 (C 255 255 255) } (Join-Path $assets 'textures\misc\white.png')

# 耳机佩戴模型贴图（64×64，UV 与 HeadphonesModel 对应；造型参考 AirPods Max 的配色）
$mesh = C 226 229 234; $meshDot = C 150 156 166; $steel = C 156 161 170
$alloy = C 198 202 209; $alloyDark = C 166 171 180; $foam = C 40 42 48; $crown = C 214 218 224
New-Bmp 64 64 {
    param($b)
    Fill $b 0 0 20 4 $mesh                                       # 编织头梁：网面
    for ($y = 0; $y -lt 4; $y++) { for ($x = ($y % 2); $x -lt 20; $x += 2) { $b.SetPixel($x, $y, $meshDot) } }
    Fill $b 22 0 7 3 $steel; Fill $b 32 0 4 6 $steel; Fill $b 40 0 4 2 $crown   # 不锈钢臂、旋钮
    Fill $b 0 8 19 13 $alloy                                     # 铝合金耳罩
    Fill $b 0 8 19 1 $alloyDark; Fill $b 0 20 19 1 $alloyDark
    Fill $b 0 10 19 1 $crown                                     # 外壳上的一道高光
    Fill $b 0 24 14 11 $foam                                     # 耳垫
} (Join-Path $assets 'textures\entity\headphones.png')

# 耳机物品图标（16×16，同样的配色）
New-Bmp 16 16 {
    param($b)
    foreach ($p in @(@(5,2),@(6,2),@(7,2),@(8,2),@(9,2),@(10,2),@(4,3),@(11,3),@(3,4),@(12,4),@(3,5),@(12,5))) { $b.SetPixel($p[0], $p[1], $mesh) }
    foreach ($p in @(@(6,2),@(8,2),@(10,2),@(4,3),@(11,3),@(12,5))) { $b.SetPixel($p[0], $p[1], $meshDot) }
    $b.SetPixel(2, 5, $steel); $b.SetPixel(13, 5, $steel)
    Fill $b 1 6 2 6 $alloy; Fill $b 13 6 2 6 $alloy              # 耳罩
    Fill $b 3 7 1 4 $foam; Fill $b 12 7 1 4 $foam                # 耳垫
    $b.SetPixel(13, 5, $crown)                                   # 旋钮
} (Join-Path $assets 'textures\item\headphones.png')

# ---------- 3. 方块模型 ----------
# 朝向：默认正面朝北（-Z），唱臂转轴在东侧（BER 用同一套坐标再按 FACING 旋转）
$elements = @()
function Box([double[]]$from, [double[]]$to, [string]$tex, [string[]]$faces = @('north', 'south', 'east', 'west', 'up', 'down')) {
    $f = [ordered]@{}
    foreach ($s in $faces) { $f[$s] = @{ texture = "#$tex" } }
    $script:elements += @{ from = $from; to = $to; faces = $f }
}
Box @(1, 0, 1)        @(15, 9, 15)        'side' @('north', 'south', 'east', 'west', 'down')   # 琴体
Box @(1, 9, 1)        @(15, 11, 15)       'deck'                                                # 顶板
Box @(0.9, 0, 0.9)    @(15.1, 1.25, 15.1) 'dark'  @('north', 'south', 'east', 'west')           # 底沿
Box @(0.75, 10.5, 0.75)   @(15.25, 11.25, 1.5)   'brass' @('north', 'up', 'down')              # 黄铜包边
Box @(0.75, 10.5, 14.5)   @(15.25, 11.25, 15.25) 'brass' @('south', 'up', 'down')
Box @(0.75, 10.5, 1.5)    @(1.5, 11.25, 14.5)    'brass' @('west', 'up', 'down')
Box @(14.5, 10.5, 1.5)    @(15.25, 11.25, 14.5)  'brass' @('east', 'up', 'down')
Box @(0.75, 0, 0.75)      @(2, 10.5, 2)          'brass' @('north', 'west', 'up')              # 四角黄铜护角
Box @(14, 0, 0.75)        @(15.25, 10.5, 2)      'brass' @('north', 'east', 'up')
Box @(0.75, 0, 14)        @(2, 10.5, 15.25)      'brass' @('south', 'west', 'up')
Box @(14, 0, 14)          @(15.25, 10.5, 15.25)  'brass' @('south', 'east', 'up')
Box @(4.5, 3, 0.85)       @(11.5, 7.5, 1.0)      'grille' @('north')                           # 正面格栅
Box @(6, 7.75, 0.85)      @(10, 8.75, 1.0)       'brass' @('north')                            # 铭牌
Box @(15, 4.5, 7.25)      @(16.25, 5.75, 8.75)   'brass' @('east', 'up', 'down', 'north', 'south')  # 摇柄
Box @(16.25, 4.75, 7.5)   @(17, 5.5, 8.5)        'dark'  @('east', 'up', 'down', 'north', 'south')
$model = [ordered]@{
    credit   = 'Per Aspera Ad Astra'
    textures = [ordered]@{
        particle = "${ns}:block/record_player_side"
        side     = "${ns}:block/record_player_side"
        deck     = "${ns}:block/record_player_top"
        brass    = "${ns}:block/brass"
        grille   = "${ns}:block/grille"
        dark     = "${ns}:block/record_player_dark"
    }
    elements = $elements
} | ConvertTo-Json -Depth 8
Write-Json (Join-Path $assets 'models\block\record_player.json') $model
Remove-Item -LiteralPath (Join-Path $assets 'models\block\record_player_on.json') -ErrorAction SilentlyContinue
Remove-Item -LiteralPath (Join-Path $assets 'textures\block\record_disc.png') -ErrorAction SilentlyContinue

$state = [ordered]@{ variants = [ordered]@{
    'facing=north' = @{ model = "${ns}:block/record_player" }
    'facing=east'  = @{ model = "${ns}:block/record_player"; y = 270 }
    'facing=south' = @{ model = "${ns}:block/record_player"; y = 180 }
    'facing=west'  = @{ model = "${ns}:block/record_player"; y = 90 }
} } | ConvertTo-Json -Depth 6
Write-Json (Join-Path $assets 'blockstates\record_player.json') $state
Write-Json (Join-Path $assets 'models\item\record_player.json') "{`n  `"parent`": `"${ns}:block/record_player`"`n}`n"

# 1.21.1 不读取 assets/<ns>/items/（1.21.4 才引入），清掉避免误导
$itemsDir = Join-Path $assets 'items'
if (Test-Path $itemsDir) { Remove-Item -LiteralPath $itemsDir -Recurse -Force }
'美术资源生成完毕'
