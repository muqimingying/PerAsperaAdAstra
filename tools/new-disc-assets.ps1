# 生成 41 张唱片 + 唱片机方块的全部资源文件
# 用法：pwsh -File tools/new-disc-assets.ps1
param(
    [string]$Root = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$mod  = 'perasperaadastra'
$main = Join-Path $Root 'src\main\resources'
$assets = Join-Path $main "assets\$mod"
$data   = Join-Path $main "data\$mod"

function Ensure-Dir([string]$p) {
    if (-not (Test-Path -LiteralPath $p)) { New-Item -ItemType Directory -Path $p -Force | Out-Null }
}

function Write-Json([string]$path, $obj) {
    Ensure-Dir (Split-Path -Parent $path)
    $json = $obj | ConvertTo-Json -Depth 12
    [System.IO.File]::WriteAllText($path, $json + "`n", (New-Object System.Text.UTF8Encoding($false)))
}

function Hsv([double]$h, [double]$s, [double]$v) {
    $i = [math]::Floor($h / 60.0) % 6
    $f = $h / 60.0 - [math]::Floor($h / 60.0)
    $p = $v * (1 - $s)
    $q = $v * (1 - $f * $s)
    $t = $v * (1 - (1 - $f) * $s)
    $r = 0.0; $g = 0.0; $b = 0.0
    switch ($i) {
        0 { $r = $v; $g = $t; $b = $p }
        1 { $r = $q; $g = $v; $b = $p }
        2 { $r = $p; $g = $v; $b = $t }
        3 { $r = $p; $g = $q; $b = $v }
        4 { $r = $t; $g = $p; $b = $v }
        5 { $r = $v; $g = $p; $b = $q }
    }
    return [System.Drawing.Color]::FromArgb(
        [int][math]::Round($r * 255), [int][math]::Round($g * 255), [int][math]::Round($b * 255))
}

function Save-Bmp($bmp, [string]$path) {
    Ensure-Dir (Split-Path -Parent $path)
    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}

# ---------- 贴图 ----------
function New-SideTexture([string]$path) {
    $bmp = [System.Drawing.Bitmap]::new(16, 16)
    for ($y = 0; $y -lt 16; $y++) {
        for ($x = 0; $x -lt 16; $x++) {
            $c = [System.Drawing.Color]::FromArgb(75, 53, 39)   # 胡桃木
            if ($x % 4 -eq 0 -or $x % 7 -eq 3) { $c = [System.Drawing.Color]::FromArgb(59, 40, 27) }
            if ($y -eq 0 -or $y -eq 1) { $c = [System.Drawing.Color]::FromArgb(92, 67, 48) }
            if ($y -ge 13) { $c = [System.Drawing.Color]::FromArgb(201, 162, 75) }   # 黄铜饰条
            if ($y -eq 14) { $c = [System.Drawing.Color]::FromArgb(227, 201, 122) }
            if ($y -eq 15) { $c = [System.Drawing.Color]::FromArgb(150, 118, 54) }
            $bmp.SetPixel($x, $y, $c)
        }
    }
    Save-Bmp $bmp $path
}

function New-TopTexture([string]$path) {
    $bmp = [System.Drawing.Bitmap]::new(16, 16)
    $cx = 7.5; $cy = 7.5
    for ($y = 0; $y -lt 16; $y++) {
        for ($x = 0; $x -lt 16; $x++) {
            $d = [math]::Sqrt(($x - $cx) * ($x - $cx) + ($y - $cy) * ($y - $cy))
            $c = [System.Drawing.Color]::FromArgb(75, 53, 39)
            if ($d -lt 7.2) { $c = [System.Drawing.Color]::FromArgb(30, 22, 16) }
            if ($d -lt 6.4) { $c = [System.Drawing.Color]::FromArgb(22, 22, 26) }   # 唱盘
            if ($d -lt 6.0 -and $d -gt 5.2) { $c = [System.Drawing.Color]::FromArgb(44, 44, 52) }
            if ($d -lt 4.6 -and $d -gt 4.0) { $c = [System.Drawing.Color]::FromArgb(36, 36, 44) }
            if ($d -lt 0.9) { $c = [System.Drawing.Color]::FromArgb(186, 190, 198) }  # 唱针轴
            $bmp.SetPixel($x, $y, $c)
        }
    }
    Save-Bmp $bmp $path
}

function New-DiscTexture([string]$path, [System.Drawing.Color]$label, [bool]$block) {
    $bmp = [System.Drawing.Bitmap]::new(16, 16)
    $cx = 7.5; $cy = 7.5
    $outer = if ($block) { 3.7 } else { 7.2 }   # 方块上的唱片只露出一小圈
    for ($y = 0; $y -lt 16; $y++) {
        for ($x = 0; $x -lt 16; $x++) {
            $d = [math]::Sqrt(($x - $cx) * ($x - $cx) + ($y - $cy) * ($y - $cy))
            if ($d -gt $outer) { $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0)); continue }
            $c = [System.Drawing.Color]::FromArgb(16, 16, 18)
            if ($d -gt $outer - 1.0 -and [int][math]::Floor($d * 3) % 2 -eq 0) {
                $c = [System.Drawing.Color]::FromArgb(38, 38, 44)
            }
            $labelR = if ($block) { 1.9 } else { 3.0 }
            if ($d -lt $labelR) { $c = $label }
            if ($d -lt 0.7) { $c = [System.Drawing.Color]::FromArgb(205, 205, 210) }
            $bmp.SetPixel($x, $y, $c)
        }
    }
    Save-Bmp $bmp $path
}

New-SideTexture (Join-Path $assets 'textures\block\record_player_side.png')
New-TopTexture  (Join-Path $assets 'textures\block\record_player_top.png')
New-DiscTexture (Join-Path $assets 'textures\block\record_disc.png') ([System.Drawing.Color]::FromArgb(122, 63, 63)) $true

# ---------- 方块模型 ----------
Write-Json (Join-Path $assets 'blockstates\record_player.json') @{
    variants = @{
        'has_record=false' = @{ model = "$mod`:block/record_player" }
        'has_record=true'  = @{ model = "$mod`:block/record_player_on" }
    }
}

Write-Json (Join-Path $assets 'models\block\record_player.json') @{
    parent = 'minecraft:block/cube_top'
    textures = @{
        top     = "$mod`:block/record_player_top"
        side    = "$mod`:block/record_player_side"
        bottom  = "$mod`:block/record_player_side"
        particle = "$mod`:block/record_player_side"
    }
}

Write-Json (Join-Path $assets 'models\block\record_player_on.json') @{
    parent = 'minecraft:block/block'
    textures = @{
        top      = "$mod`:block/record_player_top"
        side     = "$mod`:block/record_player_side"
        bottom   = "$mod`:block/record_player_side"
        disc     = "$mod`:block/record_disc"
        particle = "$mod`:block/record_player_side"
    }
    elements = @(
        @{
            from = @(0, 0, 0); to = @(16, 16, 16)
            faces = @{
                down  = @{ texture = '#bottom' }
                up    = @{ texture = '#top' }
                north = @{ texture = '#side' }
                south = @{ texture = '#side' }
                west  = @{ texture = '#side' }
                east  = @{ texture = '#side' }
            }
        },
        @{
            from = @(5, 16, 5); to = @(11, 17, 11)
            faces = @{
                down  = @{ texture = '#disc' }
                up    = @{ texture = '#disc' }
                north = @{ texture = '#disc' }
                south = @{ texture = '#disc' }
                west  = @{ texture = '#disc' }
                east  = @{ texture = '#disc' }
            }
        }
    )
}

Write-Json (Join-Path $assets 'models\item\record_player.json') @{
    parent = "$mod`:block/record_player"
}

Write-Json (Join-Path $assets 'items\record_player.json') @{
    model = @{ type = 'minecraft:model'; model = "$mod`:item/record_player" }
}

# ---------- 41 张唱片 ----------
$sounds = [ordered]@{}
$en = [ordered]@{}
$zh = [ordered]@{}

for ($i = 1; $i -le 41; $i++) {
    $n = '{0:d2}' -f $i
    $id = "disc_$n"
    $hue = [math]::Round(($i - 1) * 360.0 / 41.0)

    # 物品贴图：黑胶盘 + 彩色标签
    New-DiscTexture (Join-Path $assets "textures\item\$id.png") (Hsv $hue 0.62 0.85) $false

    Write-Json (Join-Path $assets "models\item\$id.json") @{
        parent   = 'minecraft:item/generated'
        textures = @{ layer0 = "$mod`:item/$id" }
    }
    Write-Json (Join-Path $assets "items\$id.json") @{
        model = @{ type = 'minecraft:model'; model = "$mod`:item/$id" }
    }

    # sounds.json —— 立体声 / 高采样率原样透传，必须 stream=true 走流式解码
    $sounds[$id] = @{ sounds = @(@{ name = "perasperaadastra:$id"; stream = $true }) }

    # jukebox_song 动态注册表（数据包），缺少它整个模组会加载失败
    Write-Json (Join-Path $data "jukebox_song\$id.json") @{
        sound_event       = "$mod`:$id"
        description       = @{ translate = "jukebox_song.$mod.$id" }
        length_in_seconds = 180.0
        comparator_output = ($i - 1) % 15 + 1
    }

    $en["item.$mod.$id"] = "Disc $n"
    $zh["item.$mod.$id"] = "黑胶唱片 $n"
    $en["jukebox_song.$mod.$id"] = "Track $n"
    $zh["jukebox_song.$mod.$id"] = "曲目 $n"
}

Ensure-Dir (Join-Path $assets 'lang')
$sounds | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $assets 'sounds.json') -Encoding utf8NoBOM
$en | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $assets 'lang\en_us.json') -Encoding utf8NoBOM
$zh | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $assets 'lang\zh_cn.json') -Encoding utf8NoBOM

# 语言文件补上唱片机与创造标签页
$enPath = Join-Path $assets 'lang\en_us.json'
$zhPath = Join-Path $assets 'lang\zh_cn.json'
$enObj = Get-Content -LiteralPath $enPath -Raw | ConvertFrom-Json -AsHashtable
$zhObj = Get-Content -LiteralPath $zhPath -Raw | ConvertFrom-Json -AsHashtable
$enObj["block.$mod.record_player"] = 'Record Player'
$zhObj["block.$mod.record_player"] = '黑胶唱片机'
$enObj["itemGroup.$mod"] = 'Per Aspera Ad Astra'
$zhObj["itemGroup.$mod"] = '循此苦旅 以达天际'
$enObj | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $enPath -Encoding utf8NoBOM
$zhObj | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $zhPath -Encoding utf8NoBOM

# ---------- 配方 / 掉落表 / 挖掘标签 ----------
Write-Json (Join-Path $data 'recipe\record_player.json') @{
    type     = 'minecraft:crafting_shaped'
    category = 'misc'
    pattern  = @('PPP', 'PDP', 'PPP')
    key      = @{ P = @{ tag = 'minecraft:planks' }; D = @{ item = 'minecraft:diamond' } }
    result   = @{ id = "$mod`:record_player"; count = 1 }
}

Write-Json (Join-Path $data 'loot_table\blocks\record_player.json') @{
    type  = 'minecraft:block'
    pools = @(
        @{
            rolls  = 1
            bonus_rolls = 0
            entries = @(@{ type = 'minecraft:item'; name = "$mod`:record_player" })
            conditions = @(@{ condition = 'minecraft:survives_explosion' })
        }
    )
}

Write-Json (Join-Path $data 'tags\block\mineable\axe.json') @{
    replace = $false
    values  = @("$mod`:record_player")
}

Write-Host "已生成：41 张唱片的贴图/模型/物品定义/声音/数据包条目 + 唱片机方块全套资源"
