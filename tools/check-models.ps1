$ErrorActionPreference = 'Continue'
$root = 'C:\Users\32926\Doubao\chats\2026-12-10\new-chat-4'
Write-Output '=== 游戏进程 ==='
Get-Process -Name java, javaw -ErrorAction SilentlyContinue | ForEach-Object { "pid=$($_.Id) start=$($_.StartTime.ToString('MM-dd HH:mm:ss')) mem=$([int]($_.WorkingSet64/1MB))MB title=[$($_.MainWindowTitle)]" }

Write-Output '=== 运行日志中的资源/模型报错 ==='
$l = Join-Path $root 'build\runclient3.log'
if (Test-Path -LiteralPath $l) {
    $fi = Get-Item -LiteralPath $l
    "log size=$($fi.Length) modified=$($fi.LastWriteTime.ToString('MM-dd HH:mm:ss'))"
    Select-String -LiteralPath $l -Pattern 'Unable to load model|Missing textures|does not exist|FileNotFoundException|Failed to load|Exception in thread|Caused by' |
        Select-Object -Last 15 | ForEach-Object { $_.Line.Trim().Substring(0, [Math]::Min(260, $_.Line.Trim().Length)) }
}

Write-Output '=== 资源完整性检查（src） ==='
$assets = Join-Path $root 'src\main\resources\assets\perasperaadastra'
$bad = 0
# 所有 json 能否解析
Get-ChildItem -LiteralPath $assets -Recurse -File -Filter *.json | ForEach-Object {
    try { $null = Get-Content -LiteralPath $_.FullName -Raw | ConvertFrom-Json }
    catch { "JSON 解析失败: $($_.FullName.Substring($assets.Length+1))"; $script:bad++ }
}
# 模型里引用的贴图是否存在
Get-ChildItem -LiteralPath (Join-Path $assets 'models') -Recurse -File -Filter *.json | ForEach-Object {
    $m = Get-Content -LiteralPath $_.FullName -Raw | ConvertFrom-Json
    $refs = @()
    if ($m.textures) { $refs += $m.textures.PSObject.Properties | ForEach-Object { $_.Value } }
    foreach ($r in $refs) {
        if ($r -eq $null -or $r -like '#*') { continue }
        $parts = $r -split ':', 2
        $path = if ($parts.Count -eq 2) { $parts[1] } else { $r }
        $tp = $parts[0]; $rel = $path -replace '/', '\'
        $nsDir = if ($parts.Count -eq 2) { $tp } else { 'minecraft' }
        if ($nsDir -eq 'perasperaadastra') {
            if (-not (Test-Path -LiteralPath (Join-Path $assets "textures\$rel.png"))) { "缺贴图: $r  ($($_.Name))"; $script:bad++ }
        }
    }
    if ($m.parent -and $m.parent -like 'perasperaadastra:*') {
        $pp = ($m.parent -split ':', 2)[1] -replace '/', '\'
        if (-not (Test-Path -LiteralPath (Join-Path $assets "models\$pp.json"))) { "缺父模型: $($m.parent)  ($($_.Name))"; $script:bad++ }
    }
}
# 方块状态引用的模型是否存在
Get-ChildItem -LiteralPath (Join-Path $assets 'blockstates') -File -Filter *.json | ForEach-Object {
    $s = Get-Content -LiteralPath $_.FullName -Raw | ConvertFrom-Json
    $s.variants.PSObject.Properties | ForEach-Object {
        $mm = $_.Value.model
        if ($mm) {
            $rel = (($mm -split ':', 2)[1]) -replace '/', '\'
            if (-not (Test-Path -LiteralPath (Join-Path $assets "models\$rel.json"))) { "方块状态引用的模型不存在: $mm"; $script:bad++ }
        }
    }
}
"问题数: $bad"

Write-Output '=== 方块状态文件 ==='
Get-Content -LiteralPath (Join-Path $assets 'blockstates\record_player.json') -Raw

Write-Output '=== 运行目录中的副本是否一致 ==='
$run = Join-Path $root 'build\resources\main\assets\perasperaadastra\blockstates\record_player.json'
if (Test-Path -LiteralPath $run) { Get-Content -LiteralPath $run -Raw } else { '运行目录里没有该文件' }
