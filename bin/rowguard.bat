@echo off
setlocal enabledelayedexpansion

set "SCRIPT_DIR=%~dp0"
set "ROOT_DIR=%SCRIPT_DIR%.."
set "JAR_PATH=%ROWGUARD_CLI_JAR%"

if "%JAR_PATH%"=="" (
  for %%F in ("%SCRIPT_DIR%rowguard-cli-*-all.jar") do (
    set "JAR_PATH=%%~fF"
    goto :found
  )
)

if "%JAR_PATH%"=="" (
  for %%F in ("%ROOT_DIR%\rowguard-cli\target\rowguard-cli-*-all.jar") do (
    set "JAR_PATH=%%~fF"
    goto :found
  )
)

:found
if "%JAR_PATH%"=="" (
  echo rowguard CLI jar not found. Build it first with: mvnw.cmd -B -DskipTests package >&2
  exit /b 3
)

java -jar "%JAR_PATH%" %*
exit /b %ERRORLEVEL%
