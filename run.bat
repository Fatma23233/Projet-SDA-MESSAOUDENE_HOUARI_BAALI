@echo off
REM ============================================
REM  Route Planning — Compile, Test, Benchmark
REM ============================================

echo [1] Compilation...
if not exist "build" mkdir build
javac -d build src\main\java\routeplanning\graph\*.java src\main\java\routeplanning\algos\*.java src\main\java\routeplanning\preprocessing\*.java src\main\java\routeplanning\benchmark\*.java src\main\java\routeplanning\io\*.java src\main\java\routeplanning\*.java
if errorlevel 1 (
    echo ERREUR de compilation
    pause
    exit /b 1
)
echo    OK

echo.
echo [2] Tests...
java -cp build routeplanning.TestAll
echo.

echo [3] Analyse complete + figures...
java -cp build -Xmx2g routeplanning.FullAnalysis %*
echo.
echo Figures SVG dans results\figures\  (ouvrir dans un navigateur)
pause
