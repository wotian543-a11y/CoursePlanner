@echo off
setlocal
pushd "%~dp0"
where javac >nul 2>nul || (echo JDK 17 or newer is required. Add the JDK bin folder to PATH. & goto failed)
if not exist "build\classes" mkdir "build\classes"
javac --release 17 -encoding UTF-8 -d "build\classes" src\courseplanner\*.java
if errorlevel 1 goto failed
jar --create --file "CoursePlanner.jar" --main-class courseplanner.Main -C "build\classes" .
if errorlevel 1 goto failed
popd
exit /b 0

:failed
popd
exit /b 1
