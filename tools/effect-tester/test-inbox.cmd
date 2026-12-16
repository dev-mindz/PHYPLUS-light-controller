@echo off
rem Effect tester for new effect files: builds the tester page with every .kt file in the inbox
rem folder and opens it in the browser. Usage: test-inbox.cmd [inbox folder]
rem Default inbox: the "effects-inbox" folder next to the repository folder.
setlocal
set "HERE=%~dp0"
set "INBOX=%~1"
if "%INBOX%"=="" set "INBOX=%HERE%..\..\..\effects-inbox"
echo Inbox: %INBOX%
call "%HERE%..\..\gradlew.bat" -q -p "%HERE%." web "-Pinbox=%INBOX%"
if errorlevel 1 (
  echo.
  echo Build failed: an effect file in the inbox does not compile. The error above names the file and line.
  pause
  exit /b 1
)
start "" "%HERE%build\web\index.html"
