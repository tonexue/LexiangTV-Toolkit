@echo off
chcp 936 >nul
setlocal
set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"
for %%i in ("%ROOT%\..") do set "UP=%%~fi"
set "ZIP=%UP%\LexiangTV-Toolkit.zip"

echo.
echo  正在打包，约 2 GB，需要几分钟，请耐心等待...
echo  输出: %ZIP%
echo.

if exist "%ZIP%" del /f /q "%ZIP%"

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "Compress-Archive -Path '%ROOT%\*' -DestinationPath '%ZIP%' -CompressionLevel Optimal -Force"

if exist "%ZIP%" (
  echo.
  echo  打包完成: %ZIP%
  for %%a in ("%ZIP%") do echo  大小: %%~za 字节
) else (
  echo.
  echo  [失败] 打包没有完成。可以直接把整个文件夹拷到 U 盘，效果一样。
)
echo.
pause
