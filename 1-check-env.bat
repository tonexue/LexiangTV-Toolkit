@echo off
chcp 936 >nul
setlocal enabledelayedexpansion
set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"

echo.
echo  ============================================
echo   LexiangTV Toolkit  -  环境检测
echo  ============================================
echo   目录: %ROOT%
echo.

set BAD=0

if exist "%ROOT%\.toolchain\jdk\jdk-17.0.21.1+2\bin\java.exe" (
  echo  [OK]  JDK 17
) else (
  echo  [!!]  JDK 17 缺失：.toolchain\jdk\
  set BAD=1
)

if exist "%ROOT%\.toolchain\gradle-8.13\bin\gradle.bat" (
  echo  [OK]  Gradle 8.13
) else (
  echo  [!!]  Gradle 缺失：.toolchain\gradle-8.13
  set BAD=1
)

if exist "%ROOT%\.toolchain\sdk\platforms\android-36\android.jar" (
  echo  [OK]  Android SDK  platform 36
) else (
  echo  [!!]  Android SDK 缺失：.toolchain\sdk\platforms\android-36
  set BAD=1
)

if exist "%ROOT%\.toolchain\sdk\build-tools\35.0.0\aapt.exe" (
  echo  [OK]  build-tools 35.0.0
) else (
  echo  [!!]  build-tools 缺失
  set BAD=1
)

if exist "%ROOT%\.toolchain\sdk\platform-tools\adb.exe" (
  echo  [OK]  adb  platform-tools
) else (
  echo  [!!]  adb 缺失
  set BAD=1
)

if exist "%ROOT%\.toolchain\gradle-home\caches\modules-2" (
  echo  [OK]  Gradle 依赖缓存（可离线编译）
) else (
  echo  [--]  没有依赖缓存，首次编译需要联网下载
)

if exist "%ROOT%\lexiang-tool\app\src\main\AndroidManifest.xml" (
  echo  [OK]  源码 lexiang-tool
) else (
  echo  [!!]  源码缺失：lexiang-tool
  set BAD=1
)

if exist "%ROOT%\aerial-tv\app\src\main\AndroidManifest.xml" (
  echo  [OK]  源码 aerial-tv
) else (
  echo  [--]  没有 aerial-tv 源码（不影响工具）
)

echo.
echo  ---- 版本信息 ----
set "JAVA_HOME=%ROOT%\.toolchain\jdk\jdk-17.0.21.1+2"
set "PATH=%JAVA_HOME%\bin;%ROOT%\.toolchain\sdk\platform-tools;%PATH%"
"%JAVA_HOME%\bin\java.exe" -version 2>&1 | findstr /i "version"
"%ROOT%\.toolchain\sdk\platform-tools\adb.exe" version 2>nul | findstr /i "Android Debug"

echo.
if "%BAD%"=="1" (
  echo  检测到缺失文件，请重新拷贝完整的 Toolkit 目录。
) else (
  echo  环境完整，可以运行 2-build-tool.bat 编译。
)
echo.
pause
