@echo off
:: Run lapkey-server — prefers native binary, falls back to JAR

set NATIVE=target\lapkey-server.exe
set JAR=target\lapkey-server-1.0.0.jar

if exist "%NATIVE%" (
    echo [lapkey] Starting native binary...
    "%NATIVE%"
) else if exist "%JAR%" (
    echo [lapkey] Native binary not found, starting JAR...
    java -jar "%JAR%"
) else (
    echo [ERROR] No binary found. Run build.bat first.
    pause
)
