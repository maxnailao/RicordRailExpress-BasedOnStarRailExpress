@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

set "MIGRATOR_JAR=sre-local-to-mysql-migrator.jar"
set "DRIVER_JAR="

if exist "mods\mysql-connector-j-8.4.0-fabric.jar" set "DRIVER_JAR=mods\mysql-connector-j-8.4.0-fabric.jar"
if "%DRIVER_JAR%"=="" if exist "mysql-connector-j-8.4.0-fabric.jar" set "DRIVER_JAR=mysql-connector-j-8.4.0-fabric.jar"
if "%DRIVER_JAR%"=="" for %%f in ("mods\*mysql-connector*.jar") do set "DRIVER_JAR=%%f"

if not exist "%MIGRATOR_JAR%" (
    echo [ERROR] Cannot find %MIGRATOR_JAR% in %CD%
    echo Put both migrate_to_mysql.bat and %MIGRATOR_JAR% into your MC server root directory.
    pause
    exit /b 1
)

if "%DRIVER_JAR%"=="" (
    echo [ERROR] Cannot find mysql-connector-j-8.4.0-fabric.jar in mods\ or current folder.
    pause
    exit /b 1
)

echo Starting SRE Local -> MySQL Migrator...
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp "%MIGRATOR_JAR%;%DRIVER_JAR%" SreLocalToMysqlMigrator --interactive %*
echo.
pause
