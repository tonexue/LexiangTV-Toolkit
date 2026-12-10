@echo off
chcp 936 >nul
setlocal enabledelayedexpansion
set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"
set "ADB=%ROOT%\.toolchain\sdk\platform-tools\adb.exe"
rem 使用包内自带的 ADB 私钥，之前授权过的电视不用重新点「允许」
set "ADB_VENDOR_KEYS=%ROOT%\.toolchain\android-home\.android\adbkey"

if not exist "%ADB%" (
  echo  [错误] 找不到 adb，请先运行 1-check-env.bat
  pause & exit /b 1
)

echo.
echo  ============================================
echo   电脑直连电视 (ADB over Wi-Fi)
echo  ============================================
echo.
echo  电视端先准备好：
echo    1. 设置 - 关于 - 版本号，连点 7 次打开开发者选项
echo    2. 开发者选项里打开「USB 调试」和「网络调试 / ADB 调试」
echo    3. 电视和这台电脑连同一个 Wi-Fi
echo.

"%ADB%" start-server >nul 2>&1

rem 支持把 apk 直接拖到本文件上：连上后自动安装
set "DRAG=%~1"

set /p IP=请输入电视的局域网 IP（回车跳过，直接看已连接设备）: 
if not "%IP%"=="" (
  echo.
  echo  正在连接 %IP%:5555 ...
  "%ADB%" connect %IP%:5555
  echo.
  echo  如果电视弹出「允许调试」，请用遥控器点允许。
  timeout /t 2 >nul
)

echo.
echo  ---- 已连接设备 ----
"%ADB%" devices -l
echo.

for /f "skip=1 tokens=1,2" %%a in ('"%ADB%" devices') do (
  if "%%b"=="device" (
    echo  ---- 电视信息 ----
    for /f "tokens=*" %%m in ('"%ADB%" -s %%a shell getprop ro.product.model 2^>nul') do echo   型号: %%m
    for /f "tokens=*" %%v in ('"%ADB%" -s %%a shell getprop ro.build.version.release 2^>nul') do echo   安卓: %%v
    for /f "tokens=*" %%h in ('"%ADB%" -s %%a shell cmd package resolve-activity --brief -c android.intent.category.HOME 2^>nul ^| findstr /v "^$"') do (
      echo   当前桌面: %%h
    )
    echo.
    if not "%DRAG%"=="" (
      echo  正在安装 %DRAG% ...
      "%ADB%" -s %%a install -r -d "%DRAG%"
      echo.
    )
  )
)

echo  ---- 常用命令 ----
echo   装 APK:  把 apk 文件拖到本 bat 图标上
echo   手动 shell:  "%ADB%" -s 电视IP:5555 shell
echo.
pause
