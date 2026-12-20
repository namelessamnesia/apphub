@echo off
setlocal DisableDelayedExpansion
cd /d "%~dp0"
chcp 65001 >nul
title Court VR - @VERSION@
echo Court VR   /   Обновление @VERSION@
echo.
if not exist CourtVR-FPS.unsigned (
 echo Сначала распакуйте весь архив. Затем запустите этот файл из распакованной папки.
 goto fail
)
set "KEY="
set "PASSFILE="
if not "%~1"=="" if /i "%~x1"==".p12" if exist "%~f1" set "KEY=%~f1"
echo Ищу файлы CourtVR-FPS на этом компьютере...
for %%D in ("%CD%" "%USERPROFILE%\Downloads" "%USERPROFILE%\Desktop" "%USERPROFILE%\Documents") do (
 if exist "%%~D\." (
  for %%K in ("%%~D\CourtVR-FPS*.p12") do if exist "%%~fK" if not defined KEY set "KEY=%%~fK"
  for %%P in ("%%~D\CourtVR-FPS-password*.txt") do if exist "%%~fP" if not defined PASSFILE set "PASSFILE=%%~fP"
  for /d %%F in ("%%~D\*CourtVR*") do (
   for %%K in ("%%~fF\CourtVR-FPS*.p12") do if exist "%%~fK" if not defined KEY set "KEY=%%~fK"
   for %%P in ("%%~fF\CourtVR-FPS-password*.txt") do if exist "%%~fP" if not defined PASSFILE set "PASSFILE=%%~fP"
  )
 )
)
if not defined KEY (
 echo Не нашёл CourtVR-FPS.p12. Это файл от первой установки игры.
 echo Если он сохранился, перетащите его на Sign-CourtVR.cmd.
 echo Старая версия игры осталась на месте.
 goto fail
)
for %%F in ("%KEY%") do if exist "%%~dpFCourtVR-FPS-password.txt" set "PASSFILE=%%~dpFCourtVR-FPS-password.txt"
echo Файл ключа найден.
set "BT="
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
for /f "delims=" %%V in ('dir /b /ad /o-n "%ANDROID_HOME%\build-tools" 2^>nul') do if not defined BT if exist "%ANDROID_HOME%\build-tools\%%V\apksigner.bat" set "BT=%ANDROID_HOME%\build-tools\%%V"
if not defined BT (
 echo Не найдены Android SDK Build-Tools. Их можно установить через Android Studio.
 goto fail
)
if not defined JAVA_HOME if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
set "OUT=CourtVR-FPS-@VERSION@.apk"
if exist "%OUT%" (
 echo Файл %OUT% уже есть. Переместите его перед повторным запуском.
 goto fail
)
set "TEMPAPK=checking-%RANDOM%-%RANDOM%.apk"
if not exist "%BT%\lib\apksigner.jar" goto fail
if not defined JAVA_HOME for %%J in (java.exe) do if not "%%~$PATH:J"=="" for %%B in ("%%~$PATH:J") do set "JAVA_HOME=%%~dpB.."
if not defined JAVA_HOME (
 echo Нужна Java. Установите Android Studio и запустите этот файл снова.
 goto fail
)
if not exist "%JAVA_HOME%\bin\java.exe" goto fail
if defined PASSFILE (
 echo Пробую подписать обновление с сохранённым паролем...
 "%JAVA_HOME%\bin\java.exe" -jar "%BT%\lib\apksigner.jar" sign --ks "%KEY%" --ks-key-alias courtvr --ks-pass "file:%PASSFILE%" --out "%TEMPAPK%" CourtVR-FPS.unsigned
) else (
 echo Введите пароль от CourtVR-FPS. Во время ввода символы не видны.
 "%JAVA_HOME%\bin\java.exe" -jar "%BT%\lib\apksigner.jar" sign --ks "%KEY%" --ks-key-alias courtvr --out "%TEMPAPK%" CourtVR-FPS.unsigned
)
if errorlevel 1 goto cleanup
"%JAVA_HOME%\bin\java.exe" -jar "%BT%\lib\apksigner.jar" verify --verbose --print-certs "%TEMPAPK%" > "%TEMPAPK%.txt"
if errorlevel 1 goto cleanup
findstr /x /c:"Signer #1 certificate SHA-256 digest: 38ab2fdfeafcf3393f0d6743ce9c6464f79f1f785b52a71163b7a6ad69665846" "%TEMPAPK%.txt" || goto cleanup
ren "%TEMPAPK%" "%OUT%" || goto cleanup
del "%TEMPAPK%.txt"
if exist "%TEMPAPK%.idsig" del "%TEMPAPK%.idsig"
echo Готово. Для установки откройте %OUT% в SideQuest или подключите шлем по USB.
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not exist "%ADB%" goto done
"%ADB%" get-state 2>nul | findstr /x /c:"device" >nul
if errorlevel 1 goto done
"%ADB%" shell pm path com.namelessamnesia.courtvr.performance 2>nul | findstr /b /c:"package:" >nul
if errorlevel 1 goto done
"%ADB%" shell getprop ro.product.model
choice /c YN /n /m "Обновить игру на этом устройстве? Y - да, N - нет. "
if errorlevel 2 goto done
if not errorlevel 1 goto done
"%ADB%" install -r "%OUT%"
if errorlevel 1 (
 echo Установить обновление не удалось. Не удаляйте старую игру.
 pause
 exit /b 1
)
echo Игра обновлена.
:done
pause
exit /b 0
:cleanup
del "%TEMPAPK%*" 2>nul
:fail
echo Обновление не установлено. Не удаляйте игру.
pause
exit /b 1
