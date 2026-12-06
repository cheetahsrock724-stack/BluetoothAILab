@echo off
setlocal
cd /d "%~dp0"
echo Bluetooth AI Lab - APK builder
echo.
if not exist "gradlew.bat" (
  echo gradlew.bat was not found in this folder.
  echo Restore the Gradle wrapper ^(gradlew.bat and the gradle\wrapper folder^),
  echo or open this folder in Android Studio and choose:
  echo Build ^> Build Bundle(s) / APK(s) ^> Build APK(s)
  echo.
  echo Or upload this project to GitHub and run the
  echo Android APK workflow in the Actions tab.
  pause
  exit /b 1
)
where java >nul 2>nul
if errorlevel 1 (
  echo Java was not found on PATH.
  echo Install JDK 17 ^(Temurin^) and make sure java is on PATH, then try again.
  pause
  exit /b 1
)
echo Building with the project's Gradle wrapper...
call gradlew.bat assembleDebug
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
