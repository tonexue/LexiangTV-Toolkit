@echo off
chcp 936 >nul
setlocal
set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"

set "JAVA_HOME=%ROOT%\.toolchain\jdk\jdk-17.0.21.1+2"
set "ANDROID_HOME=%ROOT%\.toolchain\sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
set "GRADLE_USER_HOME=%ROOT%\.toolchain\gradle-home"
set "JAVA_TOOL_OPTIONS=-Dorg.gradle.native=false"
rem 固定使用包内自带的调试签名，保证和之前发出去的安装包同签名、可以覆盖升级
set "ANDROID_SDK_HOME=%ROOT%\.toolchain\android-home"
set "ANDROID_PREFS_ROOT=%ROOT%\.toolchain\android-home"
set "ADB_VENDOR_KEYS=%ROOT%\.toolchain\android-home\.android\adbkey"
set "PATH=%JAVA_HOME%\bin;%ANDROID_HOME%\platform-tools;%PATH%"

echo.
echo  ============================================
echo   编译 乐享电视工具 (lexiang-tool)
echo  ============================================
echo.

if not exist "%JAVA_HOME%\bin\java.exe" (
  echo  [错误] 找不到 JDK，请先运行 1-check-env.bat
  pause & exit /b 1
)

rem 每次编译都重写 local.properties，保证换电脑后 SDK 路径正确
set "SDK_FWD=%ANDROID_HOME:\=/%"
> "%ROOT%\lexiang-tool\local.properties" echo sdk.dir=%SDK_FWD%
if exist "%ROOT%\aerial-tv\build.gradle.kts" (
  > "%ROOT%\aerial-tv\local.properties" echo sdk.dir=%SDK_FWD%
)

rem 保证调试签名与 1.0 / 1.1 完全一致，新包才能直接覆盖安装
set "KS=%ROOT%\.toolchain\android-home\.android\debug.keystore"
if not exist "%USERPROFILE%\.android" mkdir "%USERPROFILE%\.android" >nul 2>&1
if exist "%KS%" (
  if not exist "%USERPROFILE%\.android\debug.keystore" (
    copy /y "%KS%" "%USERPROFILE%\.android\debug.keystore" >nul
    echo  [签名] 已放入调试签名，与已发布的包同签名
  ) else (
    fc /b "%KS%" "%USERPROFILE%\.android\debug.keystore" >nul 2>&1
    if errorlevel 1 (
      copy /y "%USERPROFILE%\.android\debug.keystore" "%USERPROFILE%\.android\debug.keystore.bak" >nul 2>&1
      copy /y "%KS%" "%USERPROFILE%\.android\debug.keystore" >nul
      echo  [签名] 原签名已备份为 debug.keystore.bak，改用包内签名
    )
  )
)

cd /d "%ROOT%\lexiang-tool"

set "APK=%ROOT%\lexiang-tool\app\build\outputs\apk\debug\app-debug.apk"
if exist "%APK%" del "%APK%" >nul 2>&1

echo  [1/2] 用本地缓存离线编译 ...
call "%ROOT%\.toolchain\gradle-8.13\bin\gradle.bat" --offline assembleDebug
if errorlevel 1 (
  echo.
  echo  离线缓存不完整，改用联网编译（首次会下载依赖，请保持网络）...
  echo.
  call "%ROOT%\.toolchain\gradle-8.13\bin\gradle.bat" assembleDebug
)

set "APK=%ROOT%\lexiang-tool\app\build\outputs\apk\debug\app-debug.apk"
if not exist "%APK%" (
  echo.
  echo  [失败] 没有生成 APK，请把上面的报错发给我。
  pause & exit /b 1
)

if not exist "%ROOT%\output" mkdir "%ROOT%\output"
copy /y "%APK%" "%ROOT%\output\LexiangTV-Tool-debug.apk" >nul

echo.
echo  ============================================
echo   编译完成
echo   输出: output\LexiangTV-Tool-debug.apk
echo.
echo   下一步：
echo     4-install-to-phone.bat  ^(装到手机^)
echo     3-connect-tv.bat        ^(电脑直连电视^)
echo  ============================================
echo.
pause
