@echo off
echo Compilation...
if not exist "build" mkdir build
javac -d build src\main\java\routeplanning\graph\*.java src\main\java\routeplanning\algos\*.java src\main\java\routeplanning\preprocessing\*.java src\main\java\routeplanning\benchmark\*.java src\main\java\routeplanning\io\*.java src\main\java\routeplanning\*.java
if errorlevel 1 (
    echo ERREUR de compilation
    pause
    exit /b 1
)
echo OK — fichiers .class dans build/
