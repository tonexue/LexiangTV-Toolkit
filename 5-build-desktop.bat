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
set "ANDROID_SDK_HOME=%ROOT%\.toolchain\android-home"
set "ANDROID_PREFS_ROOT=%ROOT%\.toolchain\android-home"
set "ADB_VENDOR_KEYS=%ROOT%\.toolchain\android-home\.android\adbkey"
set "PATH=%JAVA_HOME%\bin;%ANDROID_HOME%\platform-tools;%PATH%"

echo.
echo  ============================================
echo   编译 乐享电视桌面 (aerial-tv)
echo  ============================================
echo.
echo  说明：这一项是电视端桌面本体，体积大、编译久。
echo        只测手机工具的话不需要跑这一步。
echo.

if not exist "%ROOT%\aerial-tv\build.gradle.kts" (
  echo  [跳过] 这个包里没有 aerial-tv 源码
  pause & exit /b 0
)

set "SDK_FWD=%ANDROID_HOME:\=/%"
> "%ROOT%\aerial-tv\local.properties" echo sdk.dir=%SDK_FWD%

set "KS=%ROOT%\.toolchain\android-home\.android\debug.keystore"
if not exist "%USERPROFILE%\.android" mkdir "%USERPROFILE%\.android" >nul 2>&1
if exist "%KS%" if not exist "%USERPROFILE%\.android\debug.keystore" copy /y "%KS%" "%USERPROFILE%\.android\debug.keystore" >nul

cd /d "%ROOT%\aerial-tv"

rem 默认不开新首页；想编译 tvOS 风新桌面就改用： -PnewHome
call "%ROOT%\.toolchain\gradle-8.14.3\bin\gradle.bat" --offline assembleDebug
if errorlevel 1 (
  echo.
  echo  离线缓存不完整，改用联网编译 ...
  call "%ROOT%\.toolchain\gradle-8.14.3\bin\gradle.bat" assembleDebug
)

set "APK=%ROOT%\aerial-tv\app\build\outputs\apk\debug\app-debug.apk"
if exist "%APK%" (
  if not exist "%ROOT%\output" mkdir "%ROOT%\output"
  copy /y "%APK%" "%ROOT%\output\LexiangTV-Desktop-debug.apk" >nul
  echo.
  echo  完成: output\LexiangTV-Desktop-debug.apk
  echo  可运行 3-connect-tv.bat，把这个 apk 拖上去装进电视。
) else (
  echo.
  echo  [失败] 没有生成 APK，请把上面的报错发给我。
)
echo.
pause
