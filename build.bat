@echo off
setlocal enabledelayedexpansion
chcp 65001 >nul
title Wallhaven Android 构建

rem ============================================================
rem  一键构建 APK
rem  用法：双击本文件，或在命令行运行 build.bat
rem ============================================================

set "ROOT=%~dp0"
set "TOOLCHAIN=%ROOT%..\android-toolchain"
if not exist "%TOOLCHAIN%" set "TOOLCHAIN=%ROOT%..\..\android-toolchain"

rem ---- 定位 JDK 17 ----
set "JAVA_HOME=%TOOLCHAIN%\jdk-17.0.2"
if not exist "%JAVA_HOME%\bin\java.exe" (
  echo [错误] 未找到 JDK 17：%JAVA_HOME%
  echo 请设置 JAVA_HOME 环境变量指向 JDK 17 后重试。
  pause & exit /b 1
)

rem ---- 定位 Android SDK ----
set "ANDROID_HOME=%TOOLCHAIN%\android-sdk"
if not exist "%ANDROID_HOME%\platforms\android-35\android.jar" (
  echo [错误] 未找到 Android SDK Platform 35：%ANDROID_HOME%
  pause & exit /b 1
)
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"

rem ---- 定位 Gradle ----
set "GRADLE_BIN=%TOOLCHAIN%\gradle-8.14\bin\gradle.bat"
if not exist "%GRADLE_BIN%" (
  echo [错误] 未找到 Gradle 8.14：%GRADLE_BIN%
  pause & exit /b 1
)

rem ---- Gradle 缓存与临时目录都放到工具链内，避免用户目录权限问题 ----
set "GRADLE_USER_HOME=%TOOLCHAIN%\gradle-home"
set "TEMP=%TOOLCHAIN%\tmp"
set "TMP=%TOOLCHAIN%\tmp"
if not exist "%TEMP%" mkdir "%TEMP%"

set "PATH=%JAVA_HOME%\bin;%ANDROID_HOME%\platform-tools;%PATH%"

echo ============================================================
echo   Wallhaven Android 构建
echo ------------------------------------------------------------
echo   JDK      : %JAVA_HOME%
echo   SDK      : %ANDROID_HOME%
echo   Gradle   : %GRADLE_BIN%
echo ============================================================
echo.

cd /d "%ROOT%"

echo [1/3] 清理旧产物...
call "%GRADLE_BIN%" clean --console=plain -q

echo [2/3] 运行单元测试...
call "%GRADLE_BIN%" testDebugUnitTest --console=plain
if errorlevel 1 (
  echo.
  echo [失败] 单元测试未通过，已中止打包。
  pause & exit /b 1
)

echo.
echo [3/3] 构建 APK...
call "%GRADLE_BIN%" assembleDebug assembleRelease --console=plain
if errorlevel 1 (
  echo.
  echo [失败] 构建失败，请查看上方日志。
  pause & exit /b 1
)

set "DEBUG_APK=%ROOT%app\build\outputs\apk\debug\app-debug.apk"
set "RELEASE_APK=%ROOT%app\build\outputs\apk\release\app-release.apk"
set "DIST=%ROOT%dist"
if not exist "%DIST%" mkdir "%DIST%"

if exist "%RELEASE_APK%" copy /y "%RELEASE_APK%" "%DIST%\wallhaven-1.0.0-release.apk" >nul
if exist "%DEBUG_APK%" copy /y "%DEBUG_APK%" "%DIST%\wallhaven-1.0.0-debug.apk" >nul

echo.
echo ============================================================
echo   构建完成
echo ------------------------------------------------------------
for %%F in ("%DIST%\*.apk") do (
  echo   %%~nxF  ^(%%~zF 字节^)
)
echo ------------------------------------------------------------
echo   安装到已连接设备：
echo     adb install -r "%DIST%\wallhaven-1.0.0-release.apk"
echo ============================================================
echo.
echo 是否现在把 release APK 安装到已连接的设备？(Y/N)
set /p INSTALL=
if /i "%INSTALL%"=="Y" (
  "%ANDROID_HOME%\platform-tools\adb.exe" devices
  "%ANDROID_HOME%\platform-tools\adb.exe" install -r "%DIST%\wallhaven-1.0.0-release.apk"
)

pause
