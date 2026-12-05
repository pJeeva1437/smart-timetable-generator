@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
    for /d %%D in ("%USERPROFILE%\.jdks\jdk-17*") do (
        set "PATH=%%D\bin;%PATH%"
    )
)

if not exist out mkdir out
dir /s /b src\main\java\*.java > sources_main.txt
javac -encoding UTF-8 -d out @sources_main.txt
if errorlevel 1 (
    echo Compilation of main sources failed!
    exit /b 1
)
dir /s /b src\test\java\*.java > sources_test.txt
javac -encoding UTF-8 -cp out -d out @sources_test.txt
if errorlevel 1 (
    echo Compilation of test sources failed!
    exit /b 1
)
echo Build succeeded!
