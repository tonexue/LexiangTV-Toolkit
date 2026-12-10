@echo off
chcp 936 >nul
setlocal enabledelayedexpansion
set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"
set "ADB=%ROOT%\.toolchain\sdk\platform-tools\adb.exe"
set "ADB_VENDOR_KEYS=%ROOT%\.toolchain\android-home\.android\adbkey"

if not exist "%ADB%" (
  echo  [错误] 找不到 adb，请先运行 1-check-env.bat
  pause & exit /b 1
)

echo.
echo  ============================================
echo   把 乐享电视工具 装到手机
echo  ============================================
echo.
echo  请先用数据线连上手机，并在手机上打开「USB 调试」。
echo.

"%ADB%" start-server >nul 2>&1
"%ADB%" devices -l
echo.

set "APK=%ROOT%\output\LexiangTV-Tool-debug.apk"
if not exist "%APK%" set "APK=%ROOT%\output\乐享电视工具-1.1.apk"
if not exist "%APK%" (
  echo  [错误] output 里没有工具安装包，请先运行 2-build-tool.bat
  pause & exit /b 1
)

echo  安装: %APK%
"%ADB%" install -r "%APK%"
echo.
echo  装好后在手机上打开「乐享电视工具」，输入电视 IP 连接即可。
echo.
pause
