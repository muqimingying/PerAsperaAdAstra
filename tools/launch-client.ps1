# 启动开发客户端（后台运行，日志写到 build\runclient4.log）
$env:JAVA_HOME = 'C:\Users\32926\jdks\jdk21\jdk-21.0.13.1+2'
$root = 'C:\Users\32926\Doubao\chats\2026-12-10\new-chat-4'
$log = Join-Path $root 'build\runclient4.log'
$err = Join-Path $root 'build\runclient4.err.log'
$p = Start-Process -FilePath (Join-Path $root 'gradlew.bat') -ArgumentList 'runClient', '--console=plain' `
    -RedirectStandardOutput $log -RedirectStandardError $err -WorkingDirectory $root -WindowStyle Hidden -PassThru
Write-Output ("gradle pid=" + $p.Id + "  started=" + $p.StartTime.ToString('HH:mm:ss'))
