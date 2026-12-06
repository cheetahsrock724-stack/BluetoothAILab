@echo off
setlocal
cd /d "%~dp0"
echo Bluetooth AI Lab - APK builder
echo.
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle was not found.
  echo Open this folder in Android Studio and choose:
  echo Build ^> Build Bundle(s) / APK(s) ^> Build APK(s)
  echo.
  echo Or upload this project to GitHub and run the
  echo Android APK workflow in the Actions tab.
  pause
  exit /b 1
)
gradle assembleDebug
if errorlevel 1 (
  echo.
  echo Build failed. Check the error messages above.
  pause
  exit /b 1
)
echo.
echo APK created at:
echo %CD%\app\build\outputs\apk\debug\app-debug.apk
pause
