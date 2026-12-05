@echo off
setlocal
cd /d "%~dp0"

where java >nul 2>nul
if errorlevel 1 (
    for /d %%D in ("%USERPROFILE%\.jdks\jdk-17*") do (
        set "PATH=%%D\bin;%PATH%"
    )
)

call "%~dp0compile.bat"
if errorlevel 1 exit /b 1
java -cp "%~dp0out" com.timetable.TimetableTests
