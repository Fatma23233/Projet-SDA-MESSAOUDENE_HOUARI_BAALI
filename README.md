# Route Planning — Structures de données avancées (M1)

Moteur de route planning comparant 4 algorithmes de plus court chemin sur des graphes routiers.

**Java 17+** · Zéro dépendance externe · 1 583 lignes · 43 tests

## Prérequis

JDK 17 ou supérieur. Vérifier : `javac --version`

- Windows : https://adoptium.net/
- macOS : `brew install openjdk`
- Linux : `sudo apt install openjdk-21-jdk`

## Compilation

```bash
# Windows
compile.bat

# Linux / macOS
mkdir -p build
javac -d build src/main/java/routeplanning/graph/*.java \
  src/main/java/routeplanning/algos/*.java \
  src/main/java/routeplanning/preprocessing/*.java \
  src/main/java/routeplanning/benchmark/*.java \
  src/main/java/routeplanning/*.java
```

## Tests

```bash
java -cp build routeplanning.TestAll
# 43 passed, 0 failed
```

## Benchmark

```bash
java -cp build routeplanning.Main                         # 50×50 = 2 500 nœuds
java -cp build routeplanning.Main 100 200                 # 100×100 = 10 000 nœuds
java -cp build -Xmx2g routeplanning.Main 200 500 noCH    # 200×200 = 40 000 nœuds
```

## Donnees reelles OSM

```bash
java-cp build routeplanning.io.OsmDownloader lyon2e data/lyon2e.osm
java-cp build routeplanning.OsmAnalysis data/lyon2e.osm
```

## Tout-en-un

```bash
# Windows
run.bat

# Linux/macOS
./run.sh
```

## Algorithmes

| Algorithme | Prétraitement | Gain nœuds explorés | Débit (2 500 nœuds) |
|------------|--------------|---------------------|---------------------|
| Dijkstra   | —            | Baseline            | 2 491 req/s         |
| A*         | —            | -65%                | 943 req/s           |
| ALT-16     | 0.2s         | **-94%**            | **12 371 req/s**    |
| CH         | 3.8s         | -82%                | 915 req/s           |

## Structure

```
src/main/java/routeplanning/
├── graph/
│   ├── CSRGraph.java              # Représentation CSR compacte
│   ├── Haversine.java             # Distance GPS
│   └── GridGenerator.java         # Graphe grille synthétique
├── algos/
│   ├── SearchResult.java          # Résultat partagé
│   ├── Dijkstra.java              # Baseline instrumenté
│   ├── AStar.java                 # A* heuristique pluggable
│   ├── ALT.java                   # A* + Landmarks
│   └── CHQuery.java               # Requête CH bidirectionnelle
├── preprocessing/
│   ├── Landmarks.java             # Sélection + distances landmarks
│   └── ContractionHierarchies.java
├── benchmark/
│   └── QueryGenerator.java
├── Main.java                      # Benchmark complet
└── TestAll.java                   # 43 tests unitaires
```
