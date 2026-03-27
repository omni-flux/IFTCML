@echo off
setlocal EnableDelayedExpansion

echo.
echo  ██╗      █████╗ ██████╗ ██╗  ██╗███████╗██╗   ██╗
echo  ██║     ██╔══██╗██╔══██╗██║ ██╔╝██╔════╝╚██╗ ██╔╝
echo  ██║     ███████║██████╔╝█████╔╝ █████╗   ╚████╔╝
echo  ██║     ██╔══██║██╔═══╝ ██╔═██╗ ██╔══╝    ╚██╔╝
echo  ███████╗██║  ██║██║     ██║  ██╗███████╗   ██║
echo  ╚══════╝╚═╝  ╚═╝╚═╝     ╚═╝  ╚═╝╚══════╝   ╚═╝
echo                  LapKey Server Builder
echo.

:: ─────────────────────────────────────────────────────────
:: STEP 1: Check for winget (Windows Package Manager)
:: ─────────────────────────────────────────────────────────
where winget >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo [ERROR] winget not found. Please update Windows or install App Installer from the Microsoft Store.
    pause & exit /b 1
)

:: ─────────────────────────────────────────────────────────
:: STEP 2: Install GraalVM 21 (if not present)
:: ─────────────────────────────────────────────────────────
echo [1/5] Checking for GraalVM...
where native-image >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo      GraalVM not found. Installing via winget...
    winget install --id GraalVM.GraalVM.JDK.21 --accept-package-agreements --accept-source-agreements
    if !ERRORLEVEL! neq 0 (
        echo [ERROR] GraalVM install failed. Try manually: https://graalvm.org/downloads/
        pause & exit /b 1
    )
    echo      Refreshing PATH...
    :: Refresh environment after install
    call refreshenv >nul 2>&1
    :: Try common install locations
    for %%P in (
        "%ProgramFiles%\GraalVM\graalvm-jdk-21\bin"
        "%LocalAppData%\Programs\GraalVM\graalvm-jdk-21\bin"
    ) do (
        if exist "%%~P\native-image.cmd" (
            set "PATH=%%~P;%PATH%"
            goto :graalvm_found
        )
    )
    echo [WARN] Could not auto-detect GraalVM bin path.
    echo        Please add GraalVM bin directory to PATH manually and re-run.
    pause & exit /b 1
)
:graalvm_found
echo      GraalVM OK.

:: ─────────────────────────────────────────────────────────
:: STEP 3: Install Visual Studio Build Tools (native-image needs MSVC)
:: ─────────────────────────────────────────────────────────
echo [2/5] Checking for Visual C++ Build Tools...
:: Check for cl.exe (MSVC compiler)
where cl >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo      MSVC not found. Installing Visual Studio Build Tools (C++ only, ~3GB)...
    echo      This is required by GraalVM native-image on Windows.
    winget install --id Microsoft.VisualStudio.2022.BuildTools ^
        --override "--quiet --add Microsoft.VisualStudio.Workload.VCTools --includeRecommended" ^
        --accept-package-agreements --accept-source-agreements
    echo      Done. You may need to open a "x64 Native Tools Command Prompt" to build.
    echo      Tip: Search "x64 Native Tools" in the Start menu, then re-run build.bat from there.
)
echo      Build tools OK ^(or just installed^).

:: ─────────────────────────────────────────────────────────
:: STEP 4: Install Maven (if not present)
:: ─────────────────────────────────────────────────────────
echo [3/5] Checking for Maven...
where mvn >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo      Maven not found. Installing via winget...
    winget install --id Apache.Maven --accept-package-agreements --accept-source-agreements
    call refreshenv >nul 2>&1
)
echo      Maven OK.

:: ─────────────────────────────────────────────────────────
:: STEP 5: Build fat JAR first (fast, for testing)
:: ─────────────────────────────────────────────────────────
echo [4/5] Building fat JAR (for quick test)...
call mvn -q clean package -DskipNativeImage
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Maven build failed. Check output above.
    pause & exit /b 1
)
echo      JAR built: target\lapkey-server-1.0.0.jar

:: ─────────────────────────────────────────────────────────
:: STEP 6: Build native image
:: ─────────────────────────────────────────────────────────
echo [5/5] Compiling native image (this takes 2-4 minutes)...
call mvn -q -Pnative native:compile-no-fork
if %ERRORLEVEL% neq 0 (
    echo.
    echo [WARN] Native image build failed.
    echo        This often means you need to run from "x64 Native Tools Command Prompt".
    echo        Search "x64 Native Tools Command Prompt for VS 2022" in Start Menu.
    echo        The fat JAR still works: java -jar target\lapkey-server-1.0.0.jar
    pause & exit /b 1
)

echo.
echo  ✓ BUILD COMPLETE
echo  ─────────────────────────────────────────────────────
echo  Native binary: target\lapkey-server.exe
echo  Fat JAR:       target\lapkey-server-1.0.0.jar
echo.
echo  To run the server:
echo    target\lapkey-server.exe
echo  OR (fat JAR fallback):
echo    java -jar target\lapkey-server-1.0.0.jar
echo.
echo  On first run, a token will be generated in lapkey.properties
echo  Copy that token into your Android app.
echo  ─────────────────────────────────────────────────────
pause
