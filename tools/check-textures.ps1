$root = 'C:\Users\32926\Doubao\chats\2026-12-10\new-chat-4'
$tex = Join-Path $root 'src\main\resources\assets\perasperaadastra\textures'
Write-Output '=== 非唱片贴图 ==='
Get-ChildItem -LiteralPath $tex -Recurse -File | Where-Object { $_.Name -notmatch '^disc_\d\d\.png$' } | ForEach-Object {
    $rel = $_.FullName.Substring($tex.Length + 1)
    Add-Type -AssemblyName System.Drawing
    $img = [Drawing.Image]::FromFile($_.FullName)
    "$rel  $($img.Width)x$($img.Height)"
    $img.Dispose()
}
Write-Output '=== 代码里引用的贴图路径 ==='
Get-ChildItem -LiteralPath (Join-Path $root 'src\main\java\com\perasperaadastra\client') -Filter *.java | ForEach-Object {
    Select-String -LiteralPath $_.FullName -Pattern 'fromNamespaceAndPath|"textures/|WHITE|TEXTURE' | ForEach-Object { "$($_.Filename):$($_.LineNumber)  $($_.Line.Trim())" }
}
Write-Output '=== 唱片贴图数量 ==='
(Get-ChildItem -LiteralPath (Join-Path $tex 'item') -Filter 'disc_*.png').Count
