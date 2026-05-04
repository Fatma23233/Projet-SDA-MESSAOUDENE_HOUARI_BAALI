package routeplanning;

import routeplanning.graph.*;
import routeplanning.algos.*;
import routeplanning.preprocessing.*;
import routeplanning.benchmark.*;

/**
 * Tests unitaires autonomes (sans JUnit — fonctionne avec un simple java).
 *
 * Usage : java routeplanning.TestAll
 */
public class TestAll {

    static int passed = 0, failed = 0;

    static void check(boolean condition, String name) {
        if (condition) {
            System.out.println("  ✓ " + name);
            passed++;
        } else {
            System.out.println("  ✗ FAIL: " + name);
            failed++;
        }
    }

    static void checkClose(double a, double b, double tol, String name) {
        check(Math.abs(a - b) <= tol * Math.max(Math.abs(b), 1.0), name +
              String.format(" (got=%.4f, expected=%.4f)", a, b));
    }

    public static void main(String[] args) {
        System.out.println("=".repeat(60));
        System.out.println("  TESTS ROUTE PLANNING (Java)");
        System.out.println("=".repeat(60));

        testHaversine();
        testCSRGraph();
        testGridGenerator();
        testDijkstra();
        testAStar();
        testALT();
        testCH();
        testCorrection();

        System.out.println("\n" + "=".repeat(60));
        System.out.printf("  %d passed, %d failed%n", passed, failed);
        System.out.println("=".repeat(60));
        if (failed > 0) System.exit(1);
    }

    // ==================== Haversine ====================
    static void testHaversine() {
        System.out.println("\n--- Haversine ---");
        check(Haversine.distance(48.8566, 2.3522, 48.8566, 2.3522) == 0.0, "same_point");

        double d = Haversine.distance(48.8566, 2.3522, 45.7640, 4.8357);
        check(d > 380_000 && d < 400_000, "paris_lyon ~392km");

        double d1 = Haversine.distance(48.8566, 2.3522, 45.7640, 4.8357);
        double d2 = Haversine.distance(45.7640, 4.8357, 48.8566, 2.3522);
        check(Math.abs(d1 - d2) < 1e-6, "symmetry");
    }

    // ==================== CSR ====================
    static void testCSRGraph() {
        System.out.println("\n--- CSRGraph ---");
        // 0→1(5), 0→2(10), 1→2(2), 1→3(3), 2→3(4)
        int[] offsets = {0, 2, 4, 5, 5};
        int[] targets = {1, 2, 2, 3, 3};
        double[] weights = {5, 10, 2, 3, 4};
        double[] lat = {45, 45, 44.99, 44.99};
        double[] lon = {4, 4.01, 4, 4.01};

        CSRGraph g = new CSRGraph(offsets, targets, weights, lat, lon);
        check(g.numNodes() == 4, "numNodes=4");
        check(g.numEdges() == 5, "numEdges=5");
        check(g.outDegree(0) == 2, "degree(0)=2");
        check(g.outDegree(2) == 1, "degree(2)=1");
        check(g.outDegree(3) == 0, "degree(3)=0");
        check(g.edgeWeight(0, 1) == 5.0, "weight(0,1)=5");
        check(g.edgeWeight(1, 2) == 2.0, "weight(1,2)=2");

        CSRGraph rev = g.reversed();
        check(rev.outDegree(0) == 0, "rev degree(0)=0");
        check(rev.outDegree(1) == 1, "rev degree(1)=1");
        check(rev.outDegree(2) == 2, "rev degree(2)=2");
        check(rev.outDegree(3) == 2, "rev degree(3)=2");
    }

    // ==================== Grid ====================
    static void testGridGenerator() {
        System.out.println("\n--- GridGenerator ---");
        CSRGraph g = GridGenerator.generate(10, 10, 42);
        check(g.numNodes() == 100, "10x10=100 nodes");
        check(g.numEdges() > 300 && g.numEdges() < 400, "edges ~342");

        // All weights positive
        boolean allPos = true;
        for (double w : g.getWeights()) if (w <= 0) allPos = false;
        check(allPos, "all weights > 0");

        // Reproducible
        CSRGraph g2 = GridGenerator.generate(10, 10, 42);
        boolean same = true;
        for (int i = 0; i < g.numEdges(); i++) {
            if (g.getTargets()[i] != g2.getTargets()[i] ||
                g.getWeights()[i] != g2.getWeights()[i]) { same = false; break; }
        }
        check(same, "reproducible (same seed)");
    }

    // ==================== Dijkstra ====================
    static void testDijkstra() {
        System.out.println("\n--- Dijkstra ---");
        CSRGraph g = tinyGraph();

        SearchResult r = Dijkstra.query(g, 0, 3, true);
        check(r.found, "0→3 found");
        checkClose(r.distance, 8.0, 1e-9, "0→3 dist=8");
        check(r.path != null && r.path.length == 3, "path length=3");

        SearchResult r2 = Dijkstra.query(g, 3, 0);
        check(!r2.found, "3→0 no path");

        SearchResult r3 = Dijkstra.query(g, 0, 0, true);
        check(r3.found && r3.distance == 0.0, "0→0 dist=0");

        double[] dist = Dijkstra.oneToAll(g, 0);
        checkClose(dist[0], 0, 1e-9, "oneToAll[0]=0");
        checkClose(dist[1], 5, 1e-9, "oneToAll[1]=5");
        checkClose(dist[2], 7, 1e-9, "oneToAll[2]=7");
        checkClose(dist[3], 8, 1e-9, "oneToAll[3]=8");
    }

    // ==================== A* ====================
    static void testAStar() {
        System.out.println("\n--- A* ---");
        CSRGraph g = tinyGraph();

        // h=0 → same as Dijkstra
        SearchResult r = AStar.query(g, 0, 3, v -> 0.0, true);
        check(r.found, "A* h=0 found");
        checkClose(r.distance, 8.0, 1e-9, "A* h=0 dist=8");

        // On grid, haversine admissible
        CSRGraph grid = GridGenerator.generate(50, 50, 42);
        SearchResult rd = Dijkstra.query(grid, 0, grid.numNodes()-1);
        SearchResult ra = AStar.query(grid, 0, grid.numNodes()-1, null, false);
        check(ra.found, "A* grid found");
        checkClose(ra.distance, rd.distance, 1e-4, "A* grid = Dijkstra");
        check(ra.nodesExplored <= rd.nodesExplored, "A* explores <= Dijkstra");
        System.out.printf("    Dijkstra: %d extr | A*: %d extr (-%,.0f%%)%n",
            rd.nodesExplored, ra.nodesExplored,
            (1 - (double)ra.nodesExplored/rd.nodesExplored)*100);
    }

    // ==================== ALT ====================
    static void testALT() {
        System.out.println("\n--- ALT ---");
        CSRGraph g = GridGenerator.generate(50, 50, 42);
        int[] lmIds = Landmarks.selectFarthest(g, 8, 42);
        Landmarks lm = Landmarks.preprocess(g, lmIds, false);

        check(lm.numLandmarks() == 8, "8 landmarks");

        SearchResult rd = Dijkstra.query(g, 0, g.numNodes()-1);
        SearchResult ra = ALT.query(g, 0, g.numNodes()-1, lm);
        check(ra.found, "ALT found");
        checkClose(ra.distance, rd.distance, 1e-3, "ALT = Dijkstra");
        check(ra.nodesExplored <= rd.nodesExplored, "ALT explores <= Dijkstra");
        System.out.printf("    Dijkstra: %d | A*+ALT: %d (-%,.0f%%)%n",
            rd.nodesExplored, ra.nodesExplored,
            (1 - (double)ra.nodesExplored/rd.nodesExplored)*100);
    }

    // ==================== CH ====================
    static void testCH() {
        System.out.println("\n--- Contraction Hierarchies ---");
        CSRGraph g = tinyGraph();
        ContractionHierarchies ch = ContractionHierarchies.preprocess(g, false);

        SearchResult r = CHQuery.query(ch, 0, 3);
        check(r.found, "CH 0→3 found");
        checkClose(r.distance, 8.0, 1e-6, "CH 0→3 dist=8");

        SearchResult r2 = CHQuery.query(ch, 3, 0);
        check(!r2.found, "CH 3→0 no path");

        // Grid
        CSRGraph grid = GridGenerator.generate(20, 20, 42);
        ContractionHierarchies chGrid = ContractionHierarchies.preprocess(grid, false);
        System.out.printf("    20x20 grid: %d shortcuts%n", chGrid.getNumShortcuts());

        int[][] queries = QueryGenerator.generate(grid.numNodes(), 50, 42);
        int mismatches = 0;
        for (int[] q : queries) {
            SearchResult rd = Dijkstra.query(grid, q[0], q[1]);
            SearchResult rc = CHQuery.query(chGrid, q[0], q[1]);
            if (rd.found && rc.found &&
                Math.abs(rd.distance - rc.distance) > 1e-3 * Math.max(Math.abs(rd.distance), 1))
                mismatches++;
        }
        check(mismatches == 0, "CH = Dijkstra on 50 queries (20x20 grid)");
    }

    // ==================== Correction croisée ====================
    static void testCorrection() {
        System.out.println("\n--- Correction croisée (100 requêtes, 50x50) ---");
        CSRGraph g = GridGenerator.generate(50, 50, 42);
        int[] lmIds = Landmarks.selectFarthest(g, 16, 42);
        Landmarks lm = Landmarks.preprocess(g, lmIds, false);
        ContractionHierarchies ch = ContractionHierarchies.preprocess(g, false);

        int[][] queries = QueryGenerator.generate(g.numNodes(), 100, 42);
        int errA = 0, errALT = 0, errCH = 0;

        for (int[] q : queries) {
            SearchResult rd = Dijkstra.query(g, q[0], q[1]);
            if (!rd.found) continue;
            double ref = rd.distance;
            double tol = 1e-3 * Math.max(Math.abs(ref), 1.0);

            SearchResult ra = AStar.query(g, q[0], q[1]);
            if (ra.found && Math.abs(ra.distance - ref) > tol) errA++;

            SearchResult rl = ALT.query(g, q[0], q[1], lm);
            if (rl.found && Math.abs(rl.distance - ref) > tol) errALT++;

            SearchResult rc = CHQuery.query(ch, q[0], q[1]);
            if (rc.found && Math.abs(rc.distance - ref) > tol) errCH++;
        }

        check(errA == 0, "A* matches Dijkstra (" + errA + " errors)");
        check(errALT == 0, "ALT matches Dijkstra (" + errALT + " errors)");
        check(errCH == 0, "CH matches Dijkstra (" + errCH + " errors)");
    }

    // ==================== Graphe jouet ====================
    static CSRGraph tinyGraph() {
        return new CSRGraph(
            new int[]{0, 2, 4, 5, 5},
            new int[]{1, 2, 2, 3, 3},
            new double[]{5, 10, 2, 3, 4},
            new double[]{45, 45, 44.99, 44.99},
            new double[]{4, 4.01, 4, 4.01}
        );
    }
}
