@echo off
set JAVA_HOME=D:\Tools\jdk-17
set ANDROID_SDK_ROOT=D:\AndroidSdk
set ANDROID_HOME=D:\AndroidSdk
set ANDROID_USER_HOME=D:\.android-user
set ANDROID_AVD_HOME=D:\.android-user\avd
set TEMP=D:\Temp
set TMP=D:\Temp

echo Dang khoi dong cua so may ao Android 14 tren Desktop...
D:\AndroidSdk\platform-tools\adb.exe emu kill >nul 2>&1
timeout /t 2 /nobreak >nul
for /d %%L in ("D:\.android-user\avd\fb_adfree_phone.avd\*.lock") do rmdir /s /q "%%L" >nul 2>&1
del /f /q "D:\.android-user\avd\fb_adfree_phone.avd\*.lock" >nul 2>&1
start "" "D:\AndroidSdk\emulator\emulator.exe" -avd fb_adfree_phone -no-boot-anim -gpu host -dns-server 8.8.8.8,1.1.1.1

echo Dang cho may ao san sang de mo Facebook Ad-Free...
D:\AndroidSdk\platform-tools\adb.exe wait-for-device
:waitboot
for /f "delims=" %%i in ('D:\AndroidSdk\platform-tools\adb.exe shell getprop sys.boot_completed 2^>nul') do set BOOT=%%i
if not "%BOOT%"=="1" (
    timeout /t 2 /nobreak >nul
    goto waitboot
)
D:\AndroidSdk\platform-tools\adb.exe install -r "D:\Antigravity Project\fb-adfree-android\app\build\outputs\apk\debug\app-debug.apk"
D:\AndroidSdk\platform-tools\adb.exe shell wm dismiss-keyguard
D:\AndroidSdk\platform-tools\adb.exe shell am start -n com.fb.adfree/.MainActivity
echo Da mo app Facebook Ad-Free tren man hinh!
