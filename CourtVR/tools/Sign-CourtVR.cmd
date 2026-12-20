@echo off
setlocal DisableDelayedExpansion
cd /d "%~dp0"
set "BT="
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
for /f "delims=" %%V in ('dir /b /ad /o-n "%ANDROID_HOME%\build-tools" 2^>nul') do if not defined BT if exist "%ANDROID_HOME%\build-tools\%%V\apksigner.bat" set "BT=%ANDROID_HOME%\build-tools\%%V"
if not defined BT (
 echo Install Android SDK Build-Tools in Android Studio first.
 goto fail
)
if not defined JAVA_HOME if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
set "KEY=%USERPROFILE%\Downloads\CourtVR-FPS.p12"
if not "%~1"=="" set "KEY=%~f1"
if not exist "%KEY%" (
 echo Drag CourtVR-FPS.p12 onto this script.
 goto fail
)
if not exist CourtVR-aligned.apk goto fail
set "OUT=CourtVR-FPS-@VERSION@.apk"
if exist "%OUT%" (
 echo Output exists. Move it before signing again.
 goto fail
)
set "TEMPAPK=checking-%RANDOM%-%RANDOM%.apk"
call "%BT%\apksigner.bat" sign --ks "%KEY%" --ks-key-alias courtvr --out "%TEMPAPK%" CourtVR-aligned.apk
if errorlevel 1 goto cleanup
call "%BT%\apksigner.bat" verify --verbose --print-certs "%TEMPAPK%" > "%TEMPAPK%.txt"
if errorlevel 1 goto cleanup
findstr /x /c:"Signer #1 certificate SHA-256 digest: 38ab2fdfeafcf3393f0d6743ce9c6464f79f1f785b52a71163b7a6ad69665846" "%TEMPAPK%.txt" || goto cleanup
ren "%TEMPAPK%" "%OUT%" || goto cleanup
del "%TEMPAPK%.txt"
if exist "%TEMPAPK%.idsig" del "%TEMPAPK%.idsig"
echo Verified %OUT%. Install with adb install -r %OUT%
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not exist "%ADB%" goto done
"%ADB%" get-state 2>nul | findstr /x /c:"device" >nul
if errorlevel 1 goto done
"%ADB%" shell pm path com.namelessamnesia.courtvr.performance 2>nul | findstr /b /c:"package:" >nul
if errorlevel 1 goto done
"%ADB%" shell getprop ro.product.model
choice /c YN /n /m "Update the existing Court VR FPS installation on this device? [Y/N] "
if errorlevel 2 goto done
if not errorlevel 1 goto done
"%ADB%" install -r "%OUT%"
if errorlevel 1 (
 echo Update failed. Keep the installed app and the original signing key.
 pause
 exit /b 1
)
echo Court VR FPS updated.
:done
pause
exit /b 0
:cleanup
del "%TEMPAPK%*" 2>nul
:fail
echo No verified APK produced. Do not uninstall your existing app.
pause
exit /b 1
