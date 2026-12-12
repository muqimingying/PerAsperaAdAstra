# 生成耳机物品的资源：贴图、模型、翻译、配方、Curios 槽位标签
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$Root   = Split-Path -Parent $PSScriptRoot
$mod    = 'perasperaadastra'
$res    = Join-Path $Root 'src\main\resources'
$assets = Join-Path $res "assets\$mod"
$data   = Join-Path $res "data\$mod"

function Ensure-Dir([string]$p) { if (-not (Test-Path -LiteralPath $p)) { New-Item -ItemType Directory -Path $p -Force | Out-Null } }
function Write-Json([string]$path, $obj) {
    Ensure-Dir (Split-Path -Parent $path)
    [System.IO.File]::WriteAllText($path, (($obj | ConvertTo-Json -Depth 10) + "`n"), (New-Object System.Text.UTF8Encoding($false)))
}

# ---------- 贴图：16x16 头戴式耳机 ----------
Ensure-Dir (Join-Path $assets 'textures\item')
$bmp = [System.Drawing.Bitmap]::new(16, 16)
$dark   = [System.Drawing.Color]::FromArgb(38, 38, 44)
$dark2  = [System.Drawing.Color]::FromArgb(24, 24, 28)
$band   = [System.Drawing.Color]::FromArgb(70, 70, 80)
$brass  = [System.Drawing.Color]::FromArgb(201, 162, 75)
$brass2 = [System.Drawing.Color]::FromArgb(227, 201, 122)

for ($y = 0; $y -lt 16; $y++) {
    for ($x = 0; $x -lt 16; $x++) {
        $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0))
    }
}

# 头梁：一条弧
foreach ($x in 4..11) { $bmp.SetPixel($x, 2, $band) }
foreach ($x in 5..10) { $bmp.SetPixel($x, 3, $dark) }
$bmp.SetPixel(3, 3, $band); $bmp.SetPixel(12, 3, $band)
$bmp.SetPixel(3, 4, $dark); $bmp.SetPixel(12, 4, $dark)

# 左右连接臂
foreach ($y in 5..6) { $bmp.SetPixel(3, $y, $dark); $bmp.SetPixel(12, $y, $dark) }

# 耳罩
foreach ($y in 6..11) {
    foreach ($x in 2..4) {
        $c = if ($x -eq 2) { $dark2 } else { $dark }
        $bmp.SetPixel($x, $y, $c)
    }
    foreach ($x in 11..13) {
        $c = if ($x -eq 13) { $dark2 } else { $dark }
        $bmp.SetPixel($x, $y, $c)
    }
}

# 耳罩上的黄铜装饰环
$bmp.SetPixel(3, 8, $brass2); $bmp.SetPixel(12, 8, $brass2)
$bmp.SetPixel(3, 9, $brass);  $bmp.SetPixel(12, 9, $brass)

# 耳罩内侧软垫
foreach ($y in 7..10) { $bmp.SetPixel(4, $y, $band); $bmp.SetPixel(11, $y, $band) }

$bmp.Save((Join-Path $assets 'textures\item\headphones.png'), [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()

# ---------- 模型 ----------
Write-Json (Join-Path $assets 'models\item\headphones.json') @{
    parent   = 'minecraft:item/generated'
    textures = @{ layer0 = "$mod`:item/headphones" }
}
Write-Json (Join-Path $assets 'items\headphones.json') @{
    model = @{ type = 'minecraft:model'; model = "$mod`:item/headphones" }
}

# ---------- 翻译 ----------
foreach ($pair in @(
    @{ File = 'zh_cn.json'; Item = '耳机'; Song = $null },
    @{ File = 'en_us.json'; Item = 'Headphones'; Song = $null }
)) {
    $path = Join-Path $assets "lang\$($pair.File)"
    Ensure-Dir (Split-Path -Parent $path)
    $obj = @{}
    if (Test-Path -LiteralPath $path) {
        $obj = Get-Content -LiteralPath $path -Raw | ConvertFrom-Json -AsHashtable
    }
    $obj["item.$mod.headphones"] = $pair.Item
    $obj | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $path -Encoding utf8NoBOM
}

# ---------- 配方：铁锭 + 音符盒 ----------
Write-Json (Join-Path $data 'recipe\headphones.json') @{
    type     = 'minecraft:crafting_shaped'
    category = 'equipment'
    pattern  = @('III', 'I I', 'NNN')
    key      = @{ I = @{ item = 'minecraft:iron_ingot' }; N = @{ item = 'minecraft:note_block' } }
    result   = @{ id = "$mod`:headphones"; count = 1 }
}

# ---------- Curios 槽位标签：让耳机可以放进头饰栏 ----------
# Curios 的 head 槽用 curios:tag 校验器，物品只要在 curios:head 标签里就能放入。
Write-Json (Join-Path $res 'data\curios\tags\item\head.json') @{
    replace = $false
    values  = @("$mod`:headphones")
}

Write-Host '耳机资源已生成：贴图 / 模型 / 翻译 / 配方 / Curios 头饰标签'
