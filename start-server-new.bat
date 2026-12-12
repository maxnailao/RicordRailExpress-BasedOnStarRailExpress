@echo off
setlocal
title Ricord Rail Express - Server (16GB RAM / 8G heap)
cd /d "%~dp0"

if not exist "logs" mkdir "logs"
if not exist "crash" mkdir "crash"

rem ---------------------------------------------------------------------------
rem 1) Which java.exe to use.
rem    Leave "java" to use PATH, or pin an absolute path, e.g.:
rem    set "JAVA_EXE=C:\Program Files\BellSoft\LibericaJDK-21\bin\java.exe"
rem    IMPORTANT: your PATH starts with LibericaJDK-25, so "java" = JDK 25.
rem    If you switch to JDK 21, either fix PATH or pin the path here.
rem ---------------------------------------------------------------------------
set "JAVA_EXE=java"

rem ---------------------------------------------------------------------------
rem 2) GC mode.
rem    normal  = G1 (recommended for a Minecraft server)
rem    diag    = ParallelGC, no concurrent GC threads at all.
rem              Use it for one night ONLY to test whether the crash lives in
rem              G1's concurrent marking code. Expect bigger pause spikes.
rem ---------------------------------------------------------------------------
set "GC_OPTS=-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:G1HeapRegionSize=8M"
rem set "GC_OPTS=-XX:+UseParallelGC"

:loop
"%JAVA_EXE%" -Xms8G -Xmx8G ^
 %GC_OPTS% ^
 -XX:+PerfDisableSharedMem ^
 -XX:+DisableExplicitGC ^
 -XX:+HeapDumpOnOutOfMemoryError ^
 -XX:HeapDumpPath=crash ^
 -XX:+ExitOnOutOfMemoryError ^
 -XX:ErrorFile=crash\hs_err_%%p.log ^
 -Dfile.encoding=UTF-8 ^
 -Djava.awt.headless=true ^
 -Xlog:gc*:file=logs/gc.log:time,uptime,level,tags:filecount=5,filesize=10M ^
 -jar fabric-server-launcher.jar nogui

echo.
echo Server stopped (exit code %errorlevel%). Restarting in 15 seconds...
echo Press Ctrl+C now to abort the restart loop.
timeout /t 15 /nobreak >nul
goto loop
