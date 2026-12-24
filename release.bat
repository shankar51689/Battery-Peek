@echo off
rem Makes the signed file for the Play Store. All steps are in release.ps1.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0release.ps1" %*
exit /b %ERRORLEVEL%
