@echo off
setlocal
pushd "%~dp0"
set "JAVA=java"
if defined JAVA_HOME set "JAVA=%JAVA_HOME%\bin\java.exe"
"%JAVA%" -version >nul 2>nul || (echo Java 17 or newer is required. Check JAVA_HOME or PATH. & goto failed)
if not defined JAVAFX_LIB set "JAVAFX_LIB=%CD%\build\javafx-sdk\lib"
if not exist "%JAVAFX_LIB%\javafx.controls.jar" (
    echo JavaFX 21 SDK was not found. Set JAVAFX_LIB to the SDK lib folder or install it under build\javafx-sdk.
    goto failed
)
if not exist CoursePlanner.jar (
    call build.cmd
    if errorlevel 1 goto failed
)
"%JAVA%" --module-path "%JAVAFX_LIB%" --add-modules javafx.controls --enable-native-access=javafx.graphics -jar CoursePlanner.jar %*
set "result=%errorlevel%"
popd
exit /b %result%

:failed
popd
pause
exit /b 1
