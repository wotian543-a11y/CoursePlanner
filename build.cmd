@echo off
setlocal
pushd "%~dp0"
set "JAVAC=javac"
set "JAR=jar"
if defined JAVA_HOME (
    set "JAVAC=%JAVA_HOME%\bin\javac.exe"
    set "JAR=%JAVA_HOME%\bin\jar.exe"
)
"%JAVAC%" -version >nul 2>nul || goto missing_jdk
"%JAR%" --version >nul 2>nul || goto missing_jdk
if not defined JAVAFX_LIB set "JAVAFX_LIB=%CD%\build\javafx-sdk\lib"
if not exist "%JAVAFX_LIB%\javafx.controls.jar" goto missing_javafx

if not exist "build\classes\" mkdir "build\classes"
if exist "build\classes\courseplanner\*.class" del /q "build\classes\courseplanner\*.class"
if exist "build\classes\courseplanner\*.class" goto failed
"%JAVAC%" --release 17 -encoding UTF-8 --module-path "%JAVAFX_LIB%" --add-modules javafx.controls -d "build\classes" src\courseplanner\*.java
if errorlevel 1 goto failed
"%JAR%" --create --file "CoursePlanner.jar" --main-class courseplanner.Main -C "build\classes" courseplanner -C "src" courseplanner/planner.css
if errorlevel 1 goto failed
popd
exit /b 0

:missing_jdk
echo JDK 17 or newer is required. Set JAVA_HOME or add the JDK bin folder to PATH.
goto failed

:missing_javafx
echo JavaFX 21 SDK was not found. Set JAVAFX_LIB to the SDK lib folder or install it under build\javafx-sdk.

:failed
popd
exit /b 1
