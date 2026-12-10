@echo off
setlocal
pushd "%~dp0"
where java >nul 2>nul || (echo Java 17 or newer is required. & goto failed)
if not exist CoursePlanner.jar call build.cmd
if errorlevel 1 goto failed
java -jar CoursePlanner.jar %*
set "result=%errorlevel%"
popd
exit /b %result%

:failed
popd
pause
exit /b 1
