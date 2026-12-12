<#
Minecraft Dev MCP 的本地调用入口（不依赖客户端 MCP 注册）。

用法：
  pwsh -File tools\mcapi.ps1 -Tool search_minecraft_code -Params '{"version":"1.21.1-neoforge-21.1.268","mapping":"mojmap","query":"JukeboxSongPlayer","searchType":"class"}'
  pwsh -File tools\mcapi.ps1 -Tool get_minecraft_source -Params '{"version":"1.21.1-neoforge-21.1.268","mapping":"mojmap","className":"net.minecraft.world.item.JukeboxPlayable"}'
  pwsh -File tools\mcapi.ps1 -Tool analyze_mod_jar -Params '{"jarPath":"C:\path\mod.jar"}'
  pwsh -File tools\mcapi.ps1 -Tool list-tools

说明：
  - 已用本工程的 neoforge-*-sources.jar 建好本地库，版本键固定为 1.21.1-neoforge-21.1.268 / mojmap。
  - 首次安装：npm i @mcdxai/minecraft-dev-mcp（已装在 tools\mcp-test）。
  - 需要 JDK 17+；本脚本已内置 JAVA_HOME。
  - 需要联网的功能（下载 mojmap 映射、反编译第三方 jar）要开代理，否则报 fetch failed。
#>
param(
    [Parameter(Mandatory = $true)][string]$Tool,
    [string]$Params = '{}',
    [string]$Proxy = 'http://127.0.0.1:7890',
    [switch]$UseProxy
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$cli = Join-Path $root 'tools\mcp-test\node_modules\@mcdxai\minecraft-dev-mcp\dist\cli.js'
if (-not (Test-Path -LiteralPath $cli)) {
    throw "未找到 MCP：$cli，请先在 tools\mcp-test 里执行 npm i @mcdxai/minecraft-dev-mcp"
}

$env:JAVA_HOME = 'C:\Users\32926\jdks\jdk21\jdk-21.0.13.1+2'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
if ($UseProxy) {
    $env:HTTP_PROXY = $Proxy
    $env:HTTPS_PROXY = $Proxy
}

$obj = if ($Params.Trim()) { $Params | ConvertFrom-Json } else { $null }
$argv = @($cli, $Tool)
if ($obj) { foreach ($k in $obj.PSObject.Properties.Name) {
    $v = $obj.$k
    if ($v -is [bool]) { if ($v) { $argv += "--$k" } }
    else { $argv += "--$k"; $argv += [string]$v }
} }

& node @argv
