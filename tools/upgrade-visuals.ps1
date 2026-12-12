# 生成唱片机、唱片、耳机的美术资源。可重复运行；只写入模组的资源目录和 tools\covers。
#   1. 唱片机贴图：自行生成的木纹、喇叭网与透明防尘盖
#   2. 41 张唱片封面：优先用高清封面文件夹，其次用 flac 内嵌封面原图，统一输出 256x256
#   3. 耳机贴图：按材质分块的纯色贴图
#   4. 模型 JSON：改为 builtin/entity，由 Java 里的渲染器画 3D 模型
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root = Split-Path -Parent $PSScriptRoot
$ffmpeg = 'F:\ffmpeg\bin\ffmpeg.exe'
$ns = 'perasperaadastra'
$assets = Join-Path $root "src\main\resources\assets\$ns"
$hd = 'C:\Users\32926\Desktop\新建文件夹 (5)'
$embedded = Join-Path $PSScriptRoot 'covers\embedded'
$netMusic = Join-Path $PSScriptRoot 'reference\NetMusic-1.21\src\main\resources\assets\netmusic'
$COVER_SIZE = 256

function Write-Text([string]$path, [string]$text) {
    $dir = Split-Path -Parent $path
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    [System.IO.File]::WriteAllText($path, $text, (New-Object System.Text.UTF8Encoding $false))
}
function Write-Json([string]$path, $obj) {
    Write-Text $path (($obj | ConvertTo-Json -Depth 10) + "`n")
}

# ---------- 1. 唱片机贴图 ----------
# 机身 32x32，四块区域：左上顶面木纹、右上侧面木纹、左下喇叭网、右下深色底座
$wood = New-Object System.Drawing.Bitmap 32, 32
$g = [System.Drawing.Graphics]::FromImage($wood)
$rng = New-Object System.Random 11
function Paint-Wood([int]$x, [int]$y, [int]$r, [int]$gr, [int]$b, [bool]$vertical) {
    $g.FillRectangle((New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb($r, $gr, $b))), $x, $y, 16, 16)
    # 木纹：同一种颜色里掺一些略深和略浅的细线
    for ($i = 0; $i -lt 22; $i++) {
        $d = $rng.Next(-26, 14)
        $pen = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb([Math]::Max(0, $r + $d), [Math]::Max(0, $gr + $d), [Math]::Max(0, $b + $d)))
        $at = $rng.Next(0, 16); $from = $rng.Next(0, 12); $len = $rng.Next(4, 16)
        if ($vertical) { $g.DrawLine($pen, $x + $at, $y + $from, $x + $at, $y + [Math]::Min(16, $from + $len)) }
        else { $g.DrawLine($pen, $x + $from, $y + $at, $x + [Math]::Min(16, $from + $len), $y + $at) }
        $pen.Dispose()
    }
}
Paint-Wood 0 0 152 94 58 $false
Paint-Wood 16 0 128 76 44 $true
# 喇叭网：深色底，每 2 像素一条略亮的竖线
$g.FillRectangle((New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(24, 24, 26))), 0, 16, 16, 16)
for ($i = 0; $i -lt 16; $i += 2) {
    $g.DrawLine((New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(52, 52, 56))), $i, 16, $i, 31)
}
# 底座
$g.FillRectangle((New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(40, 40, 44))), 16, 16, 16, 16)
$g.Dispose()
$wood.Save((Join-Path $assets 'textures\block\record_player_wood.png'), [System.Drawing.Imaging.ImageFormat]::Png)
$wood.Dispose()
# 透明防尘盖：烟色，带透明度
$lid = New-Object System.Drawing.Bitmap 8, 8
for ($x = 0; $x -lt 8; $x++) { for ($y = 0; $y -lt 8; $y++) { $lid.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(70, 214, 205, 180)) } }
$lid.Save((Join-Path $assets 'textures\block\record_player_lid.png'), [System.Drawing.Imaging.ImageFormat]::Png)
$lid.Dispose()
# 旧版机柜贴图已不再使用
$oldCabinet = Join-Path $assets 'textures\block\record_player_cabinet.png'
if (Test-Path -LiteralPath $oldCabinet) { Remove-Item -LiteralPath $oldCabinet }

# ---------- 2. 唱片封面 ----------
# 文件名直接对应歌曲的高清封面
$byName = [ordered]@{
    'disc_01' = 'DOUDOU - A Rusty Dream (from Cyberpunk Edgerunners 2).jpg'
    'disc_02' = '匿杀.jpg'
    'disc_04' = '匿杀.jpg'
    'disc_06' = '匿杀.jpg'
    'disc_08' = 'DOUDOU - 南三环东路.jpg'
    'disc_09' = 'DOUDOU - 可你听见了.png'
    'disc_10' = 'R-C.jpg'
    'disc_11' = '嗵嗵（重制版）.jpg'
    'disc_13' = 'DOUDOU - 小小的眼泪.jpg'
    'disc_14' = 'DOUDOU - 小红舞鞋（电影《匿杀》片尾曲）.jpg'
    'disc_16' = 'DOUDOU - 忘记了也没关系.jpg'
    'disc_17' = 'DOUDOU - 我们总会找到这里.jpg'
    'disc_18' = '匿杀.jpg'
    'disc_20' = 'DOUDOU - 拂过沙的光.jpg'
    'disc_23' = '最终观测.jpg'
    'disc_25' = '最终观测.jpg'
    'disc_27' = '匿杀.jpg'
    # 这三首没有单独的高清封面文件，按要求与《像乌鸦一样飞起来》等共用同一张图
    'disc_32' = '匿杀.jpg'
    'disc_33' = '匿杀.jpg'
    'disc_34' = '匿杀.jpg'
    'disc_30' = 'DOUDOU - 荒唐谣.jpg'
    'disc_35' = 'DOUDOU - 馬.jpg'
    'disc_37' = 'DOUDOU,燕云十六声 - 宝船.jpg'
    'disc_38' = 'DOUDOU,马帮乐队 - 老槐树.jpg'
    'disc_39' = '暮野荒原.jpg'
    'disc_40' = '佐子.jpg'
    'disc_41' = '阿姐鼓.jpg'
}
$discs = Import-Csv -LiteralPath (Join-Path $root '唱片清单.csv') -Encoding UTF8
$log = New-Object System.Collections.Generic.List[string]
foreach ($d in $discs) {
    $id = $d.编号
    $src = $null; $how = ''
    if ($byName.Contains($id)) {
        $src = Join-Path $hd $byName[$id]; $how = '高清文件'
    } elseif ($d.曲名.Contains('Live')) {
        $src = Join-Path $hd 'Live.jpg'; $how = 'Live 共用'
    } else {
        $candidate = Join-Path $embedded "$id.png"
        if (Test-Path -LiteralPath $candidate) { $src = $candidate; $how = '内嵌原图' }
    }
    if (-not $src) { throw "$id 没有可用的封面：$($d.曲名)" }
    $out = Join-Path $assets "textures\item\$id.png"
    & $ffmpeg -hide_banner -loglevel error -y -i $src `
        -vf "crop=min(iw\,ih):min(iw\,ih),scale=${COVER_SIZE}:${COVER_SIZE}:flags=lanczos" `
        -pix_fmt rgb24 $out
    if (-not (Test-Path -LiteralPath $out)) { throw "$id 封面转换失败" }
    $log.Add("$id`t$how`t$(Split-Path -Leaf $src)`t$($d.曲名)")
}
$log | Set-Content -LiteralPath (Join-Path $PSScriptRoot 'covers\used.txt') -Encoding UTF8
$log | Group-Object { ($_ -split "`t")[1] } | ForEach-Object { "封面来源 $($_.Name)：$($_.Count) 张" }

# ---------- 3. 耳机贴图 ----------
$hp = Join-Path $assets 'textures\entity\headphones.png'
$bmp = New-Object System.Drawing.Bitmap 128, 64
$g = [System.Drawing.Graphics]::FromImage($bmp)
$patches = @(
    @(0, 0, 0x3A, 0x3A, 0x3E),    # 网面头梁
    @(32, 0, 0xD5, 0xD6, 0xDA),   # 不锈钢
    @(64, 0, 0xE4, 0xE5, 0xE8),   # 铝合金外壳
    @(96, 0, 0x2B, 0x2B, 0x2E),   # 耳垫
    @(0, 32, 0x8C, 0x8D, 0x93),   # 连接块
    @(32, 32, 0xBF, 0xC0, 0xC6)   # 数码旋钮
)
foreach ($p in $patches) {
    $b = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb($p[2], $p[3], $p[4]))
    $g.FillRectangle($b, $p[0], $p[1], 32, 32)
    $b.Dispose()
}
$g.Dispose()
$bmp.Save($hp, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
# 物品图标不再用平面图
$oldIcon = Join-Path $assets 'textures\item\headphones.png'
if (Test-Path -LiteralPath $oldIcon) { Remove-Item -LiteralPath $oldIcon }

# ---------- 4. 模型 JSON ----------
# 唱片机方块：整台机器由 RecordPlayerRenderer 画，朝向也在那里处理，所以方块状态不需要旋转
Write-Json (Join-Path $assets 'blockstates\record_player.json') ([ordered]@{
    variants = [ordered]@{ '' = [ordered]@{ model = "${ns}:block/record_player" } }
})
Write-Json (Join-Path $assets 'models\block\record_player.json') ([ordered]@{
    credit = 'Per Aspera Ad Astra'
    parent = 'builtin/entity'
    textures = [ordered]@{ particle = "${ns}:block/record_player_wood" }
})
# 物品形态的唱片机：y 朝上，正面朝北，防尘盖打开后高约 16 像素，所以整体居中即可
function Display($guiRot, $guiMove, $guiScale, $extra) {
    $d = [ordered]@{
        gui = [ordered]@{ rotation = $guiRot; translation = $guiMove; scale = $guiScale }
        ground = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 3, 0); scale = @(0.25, 0.25, 0.25) }
        fixed = [ordered]@{ rotation = @(0, 180, 0); translation = $guiMove; scale = @(0.5, 0.5, 0.5) }
    }
    foreach ($k in $extra.Keys) { $d[$k] = $extra[$k] }
    return $d
}
$playerHands = [ordered]@{
    thirdperson_righthand = [ordered]@{ rotation = @(75, 45, 0); translation = @(0, 0, 0); scale = @(0.375, 0.375, 0.375) }
    thirdperson_lefthand  = [ordered]@{ rotation = @(75, 45, 0); translation = @(0, 0, 0); scale = @(0.375, 0.375, 0.375) }
    firstperson_righthand = [ordered]@{ rotation = @(0, 45, 0); translation = @(0, -3, 0); scale = @(0.4, 0.4, 0.4) }
    firstperson_lefthand  = [ordered]@{ rotation = @(0, 225, 0); translation = @(0, -3, 0); scale = @(0.4, 0.4, 0.4) }
}
$playerHands['head'] = [ordered]@{ rotation = @(0, 180, 0); translation = @(0, -2.1, 0); scale = @(0.5, 0.5, 0.5) }
# 物品空间以 (0.5, 0.5, 0.5) 为中心，游戏随后会把模型减去 0.5；机器高约 16 像素即 1 个单位，
# 缩放 0.6 后中心偏低 0.2，所以向上平移 0.2 × 16 = 3.2，让图标落在格子正中
Write-Json (Join-Path $assets 'models\item\record_player.json') ([ordered]@{
    parent = 'builtin/entity'
    display = Display @(30, 215, 0) @(0, 3.2, 0) @(0.62, 0.62, 0.62) $playerHands
})
# 黑胶唱片：平放在 XY 平面，封面朝向玩家
$discHands = [ordered]@{
    thirdperson_righthand = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 3, 1); scale = @(0.55, 0.55, 0.55) }
    thirdperson_lefthand  = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 3, 1); scale = @(0.55, 0.55, 0.55) }
    firstperson_righthand = [ordered]@{ rotation = @(0, -20, -10); translation = @(0, 1, 0); scale = @(0.68, 0.68, 0.68) }
    firstperson_lefthand  = [ordered]@{ rotation = @(0, 20, 10); translation = @(0, 1, 0); scale = @(0.68, 0.68, 0.68) }
}
$discDisplay = Display @(0, 0, 0) @(0, 0, 0) @(1.0, 1.0, 1.0) $discHands
# 掉在地上时平躺，封面朝上（模型默认立在 XY 平面上，绕 x 轴转 90 度放平）
$discDisplay['ground'] = [ordered]@{ rotation = @(-90, 0, 0); translation = @(0, 1, 0); scale = @(0.5, 0.5, 0.5) }
$discDisplay['fixed'] = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 0, 0); scale = @(0.9, 0.9, 0.9) }
foreach ($d in $discs) {
    Write-Json (Join-Path $assets "models\item\$($d.编号).json") ([ordered]@{
        parent = 'builtin/entity'
        display = $discDisplay
    })
    # 纯封面的平面模型：物品栏里默认显示它（DiscItemRenderer 借用），按住 Shift 才显示黑胶。
    # 这类不挂在物品上的模型必须放在 models 根目录，放在 models/item 下游戏找不到。
    Write-Json (Join-Path $assets "models\$($d.编号)_cover.json") ([ordered]@{
        parent = 'item/generated'
        textures = [ordered]@{ layer0 = "${ns}:item/$($d.编号)" }
    })
}
# 耳机：3D 模型。耳罩的圆面在左右两侧，所以图标转一个偏侧面的角度，让人看得出是圆形耳罩
$hpHands = [ordered]@{
    thirdperson_righthand = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 1, 0); scale = @(0.5, 0.5, 0.5) }
    thirdperson_lefthand  = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 1, 0); scale = @(0.5, 0.5, 0.5) }
    firstperson_righthand = [ordered]@{ rotation = @(0, 30, 0); translation = @(0, 0, 0); scale = @(0.6, 0.6, 0.6) }
    firstperson_lefthand  = [ordered]@{ rotation = @(0, -30, 0); translation = @(0, 0, 0); scale = @(0.6, 0.6, 0.6) }
}
$hpDisplay = Display @(10, 60, 0) @(0, 0, 0) @(1.2, 1.2, 1.2) $hpHands
$hpDisplay['ground'] = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 2, 0); scale = @(0.5, 0.5, 0.5) }
$hpDisplay['fixed'] = [ordered]@{ rotation = @(0, 180, 0); translation = @(0, 0, 0); scale = @(0.5, 0.5, 0.5) }
Write-Json (Join-Path $assets 'models\item\headphones.json') ([ordered]@{
    parent = 'builtin/entity'
    display = $hpDisplay
})

# ---------- 5. 小嗵 ----------
# 贴图 64x64，五种毛色各一张，布局完全相同，只有毛绒的颜色不同：
#   左上 40x24 是毛绒（带细小的杂点），左下 16x16 是角、手、脚用的奶油色，(32,32) 起 8x8 是眼睛和嘴用的黑色
# 毛色与方块状态 color、物品编号一一对应：0 白、1 灰、2 棕、3 蓝、4 粉
$dollColors = [ordered]@{
    'doll_white' = (244, 242, 238)   # 0 白色：最初的配色
    'doll_gray'  = (152, 150, 165)   # 1 灰色
    'doll_brown' = (126, 102, 62)    # 2 棕色
    'doll_blue'  = (118, 146, 186)   # 3 蓝色
    'doll_pink'  = (221, 184, 199)   # 4 粉色
}
$black = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(26, 24, 22))
$creamBrush = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(238, 230, 198))
$rng = New-Object System.Random 7
$oldDollTex = Join-Path $assets 'textures\entity\doll.png'
if (Test-Path -LiteralPath $oldDollTex) { Remove-Item -LiteralPath $oldDollTex }
foreach ($name in $dollColors.Keys) {
    $r, $gr, $b = $dollColors[$name]
    $bmp = New-Object System.Drawing.Bitmap 64, 64
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.Clear([System.Drawing.Color]::FromArgb($r, $gr, $b))
    # 细小的毛绒杂点：每颗只有 1 像素，比毛绒本身的颜色略深或略浅
    for ($i = 0; $i -lt 900; $i++) {
        $d = $rng.Next(-12, 13)
        $g.FillRectangle((New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb([Math]::Min(255, [Math]::Max(0, $r + $d)), [Math]::Min(255, [Math]::Max(0, $gr + $d)), [Math]::Min(255, [Math]::Max(0, $b + $d))))), $rng.Next(0, 40), $rng.Next(0, 24), 1, 1)
    }
    $g.FillRectangle($creamBrush, 0, 32, 16, 16)
    $g.FillRectangle($black, 32, 32, 8, 8)
    $g.Dispose()
    $bmp.Save((Join-Path $assets "textures\entity\$name.png"), [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}
$black.Dispose(); $creamBrush.Dispose()
# 打碎方块时飘出的粒子用的颜色
$part = New-Object System.Drawing.Bitmap 16, 16
$pg = [System.Drawing.Graphics]::FromImage($part)
$pg.Clear([System.Drawing.Color]::FromArgb(244, 242, 238))
$pg.Dispose()
$part.Save((Join-Path $assets 'textures\block\doll.png'), [System.Drawing.Imaging.ImageFormat]::Png)
$part.Dispose()

# 方块状态：5 种颜色 x 4 个朝向，都用同一个动态模型
$dollVariants = [ordered]@{}
foreach ($c in 0..4) {
    foreach ($f in 'north', 'south', 'west', 'east') {
        $dollVariants["color=$c,facing=$f"] = [ordered]@{ model = "${ns}:block/doll" }
    }
}
Write-Json (Join-Path $assets 'blockstates\doll.json') ([ordered]@{ variants = $dollVariants })
Write-Json (Join-Path $assets 'models\block\doll.json') ([ordered]@{
    parent = 'builtin/entity'
    textures = [ordered]@{ particle = "${ns}:block/doll" }
})
$dollDisplay = Display @(12, 205, 0) @(0, 0, 0) @(1.3, 1.3, 1.3) ([ordered]@{
    thirdperson_righthand = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 1, 0); scale = @(0.4, 0.4, 0.4) }
    thirdperson_lefthand  = [ordered]@{ rotation = @(0, 0, 0); translation = @(0, 1, 0); scale = @(0.4, 0.4, 0.4) }
    firstperson_righthand = [ordered]@{ rotation = @(0, 20, 0); translation = @(0, 0, 0); scale = @(0.45, 0.45, 0.45) }
    firstperson_lefthand  = [ordered]@{ rotation = @(0, -20, 0); translation = @(0, 0, 0); scale = @(0.45, 0.45, 0.45) }
})
# 每种毛色一个物品，各有一份物品模型
foreach ($dollItem in $dollColors.Keys) {
    $itemId = if ($dollItem -eq 'doll_white') { 'doll' } else { $dollItem }
    Write-Json (Join-Path $assets "models\item\$itemId.json") ([ordered]@{
        parent = 'builtin/entity'
        display = $dollDisplay
    })
}
'资源生成完成'

# ===== 模组在"模组列表"里显示的图标 =====
# 用 DOU DOU 字样的原图做一个圆形图标：圆以外透明，白底，外面一圈和字同色的细边。
# 文件放在资源根目录，由 META-INF/neoforge.mods.toml 里的 logoFile 指向。
$logoSource = Join-Path $PSScriptRoot 'covers\ref\logo_doudou.jpg'
$logoSize = 512
$logoSourceImage = [System.Drawing.Image]::FromFile($logoSource)
$logo = New-Object System.Drawing.Bitmap $logoSize, $logoSize
$logoGraphics = [System.Drawing.Graphics]::FromImage($logo)
$logoGraphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$logoGraphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$logoGraphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$logoGraphics.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
$logoGraphics.Clear([System.Drawing.Color]::Transparent)
# 只在圆里面画：字样裁掉四周的空白后居中放进圆里
$logoClip = New-Object System.Drawing.Drawing2D.GraphicsPath
$logoClip.AddEllipse(6, 6, $logoSize - 12, $logoSize - 12)
$logoGraphics.SetClip($logoClip)
$logoGraphics.FillEllipse([System.Drawing.Brushes]::White, 6, 6, $logoSize - 12, $logoSize - 12)
$logoGraphics.DrawImage($logoSourceImage,
    (New-Object System.Drawing.Rectangle 50, 122, 412, 268),
    (New-Object System.Drawing.Rectangle 180, 375, 1140, 750),
    [System.Drawing.GraphicsUnit]::Pixel)
$logoGraphics.ResetClip()
$logoPen = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(41, 58, 150)), 10
$logoGraphics.DrawEllipse($logoPen, 11, 11, $logoSize - 22, $logoSize - 22)
$logoGraphics.Dispose()
$logo.Save((Join-Path $root 'src\main\resources\logo.png'), [System.Drawing.Imaging.ImageFormat]::Png)
$logo.Dispose(); $logoSourceImage.Dispose(); $logoPen.Dispose()

# 标签页图标直接用原图（512×512 的圆形模组图标），不缩小：缩小到 64 像素会糊
Copy-Item -LiteralPath (Join-Path $root 'src\main\resources\logo.png') -Destination (Join-Path $assets 'textures\item\tab_icon.png') -Force
Write-Json (Join-Path $assets 'models\item\tab_icon.json') ([ordered]@{
    parent = 'item/generated'
    textures = [ordered]@{ layer0 = "${ns}:item/tab_icon" }
})

# ===== 汉堡贴图（32x32 像素画）=====
$burger = New-Object System.Drawing.Bitmap 32, 32
$burgerGraphics = [System.Drawing.Graphics]::FromImage($burger)
$burgerGraphics.Clear([System.Drawing.Color]::Transparent)
function Px($g, $x, $y, $w, $h, $color) { $brush = New-Object System.Drawing.SolidBrush $color; $g.FillRectangle($brush, $x, $y, $w, $h); $brush.Dispose() }
# Span：从第 x0 格画到第 x1 格（两端都算）
function Span($g, $y, $x0, $x1, $color) { Px $g $x0 $y ($x1 - $x0 + 1) 1 $color }
$bun = [System.Drawing.Color]::FromArgb(232, 160, 74); $bunLight = [System.Drawing.Color]::FromArgb(247, 194, 116)
$bunDark = [System.Drawing.Color]::FromArgb(190, 112, 42)
$seed = [System.Drawing.Color]::FromArgb(252, 234, 176)
$lettuce = [System.Drawing.Color]::FromArgb(108, 196, 58); $lettuceDark = [System.Drawing.Color]::FromArgb(66, 148, 36)
$cheese = [System.Drawing.Color]::FromArgb(255, 198, 44); $cheeseDark = [System.Drawing.Color]::FromArgb(222, 158, 20)
$patty = [System.Drawing.Color]::FromArgb(136, 74, 40); $pattyDark = [System.Drawing.Color]::FromArgb(104, 52, 26)
$bg = $burgerGraphics
# 上面包：圆顶
Span $bg 6 11 20 $bun; Span $bg 7 8 23 $bun; Span $bg 8 6 25 $bun; Span $bg 9 4 27 $bun
Span $bg 10 3 28 $bun; Span $bg 11 2 29 $bun; Span $bg 12 2 29 $bun; Span $bg 13 2 29 $bun; Span $bg 14 2 29 $bun
Span $bg 15 2 29 $bunDark
# 上面包左上角亮一些
Span $bg 7 9 14 $bunLight; Span $bg 8 6 11 $bunLight; Span $bg 9 4 8 $bunLight; Span $bg 10 3 5 $bunLight
Px $bg 2 11 1 4 $bunDark; Px $bg 29 11 1 4 $bunDark
# 芝麻，每颗 2x2
foreach ($s in @(@(17, 6), @(8, 9), @(20, 8), @(23, 10), @(13, 11), @(6, 12), @(17, 12), @(25, 12), @(10, 13))) { Px $bg $s[0] $s[1] 2 2 $seed }
# 下面包
Span $bg 24 2 29 $bun; Span $bg 25 2 29 $bun; Span $bg 26 2 29 $bun; Span $bg 27 2 29 $bun
Span $bg 24 4 14 $bunLight; Span $bg 28 4 27 $bunDark
Px $bg 2 24 1 4 $bunDark; Px $bg 29 24 1 4 $bunDark
# 肉饼
Span $bg 20 2 29 $patty; Span $bg 21 2 29 $patty; Span $bg 22 2 29 $patty; Span $bg 23 2 29 $pattyDark
foreach ($s in @(@(7, 21), @(15, 22), @(22, 21), @(26, 22))) { Px $bg $s[0] $s[1] 3 1 $pattyDark }
# 芝士：一整条，另有三个垂下来的角
Span $bg 19 2 29 $cheese
Px $bg 4 20 4 1 $cheese; Px $bg 14 20 4 1 $cheese; Px $bg 24 20 4 1 $cheese
Px $bg 5 21 2 1 $cheeseDark; Px $bg 15 21 2 1 $cheeseDark; Px $bg 25 21 2 1 $cheeseDark
# 生菜：边缘一瓣一瓣的，盖在芝士上面
Span $bg 16 1 30 $lettuce; Span $bg 17 0 31 $lettuce
foreach ($x in 0, 5, 11, 17, 23, 29) { $w = if ($x -eq 29) { 3 } else { 4 }; Px $bg $x 18 $w 1 $lettuce }
foreach ($x in 4, 9, 15, 21, 27) { Px $bg $x 17 1 1 $lettuceDark }
foreach ($x in 1, 6, 12, 18, 24, 29) { Px $bg $x 19 2 1 $lettuceDark }
$burgerGraphics.Dispose()
$burger.Save((Join-Path $assets 'textures\item\burger.png'), [System.Drawing.Imaging.ImageFormat]::Png)
$burger.Dispose()
Write-Json (Join-Path $assets 'models\item\burger.json') ([ordered]@{
    parent = 'item/generated'
    textures = [ordered]@{ layer0 = "${ns}:item/burger" }
})
