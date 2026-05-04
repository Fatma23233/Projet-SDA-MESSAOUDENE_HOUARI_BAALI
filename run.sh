#!/bin/bash
set -e

echo "[1] Compilation..."
mkdir -p build
javac -d build \
    src/main/java/routeplanning/graph/*.java \
    src/main/java/routeplanning/algos/*.java \
    src/main/java/routeplanning/preprocessing/*.java \
    src/main/java/routeplanning/benchmark/*.java \
    src/main/java/routeplanning/io/*.java \
    src/main/java/routeplanning/*.java
echo "   OK"

echo
echo "[2] Tests..."
java -cp build routeplanning.TestAll

echo
echo "[3] Analyse complète + figures..."
java -cp build -Xmx2g routeplanning.FullAnalysis "$@"

echo
echo "Figures SVG dans results/figures/ (ouvrir dans un navigateur)"
