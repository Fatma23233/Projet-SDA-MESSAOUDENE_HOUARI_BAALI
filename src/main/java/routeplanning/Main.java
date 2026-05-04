package routeplanning;

import routeplanning.graph.*;
import routeplanning.algos.*;
import routeplanning.preprocessing.*;
import routeplanning.benchmark.*;

import java.util.*;

/**
 * Point d'entrée principal — benchmark complet.
 *
 * Usage :
 *   java routeplanning.Main                        # défaut 50x50
 *   java routeplanning.Main 100 200               # grille 100x100, 200 requêtes
 *   java routeplanning.Main 200 500 noCH          # sans CH
 *   java routeplanning.Main 500 1000 noCH         # gros graphe, 250k nœuds
 */
public class Main {

    public static void main(String[] args) {
        int size = args.length > 0 ? Integer.parseInt(args[0]) : 50;
        int nQueries = args.length > 1 ? Integer.parseInt(args[1]) : 100;
        boolean useCH = !(args.length > 2 && args[2].equalsIgnoreCase("noCH"));
        long seed = 42;

        System.out.println("=".repeat(65));
        System.out.printf("  BENCHMARK ROUTE PLANNING (Java)%n");
        System.out.printf("  Grille %dx%d = %,d nœuds, %d requêtes%n", size, size, size*size, nQueries);
        System.out.println("=".repeat(65));

        // 1. Graphe
        System.out.println("\n[1] Génération du graphe...");
        long t0 = System.nanoTime();
        CSRGraph g = GridGenerator.generate(size, size, seed);
        double genTime = (System.nanoTime() - t0) / 1e9;
        g.printStats();
        System.out.printf("  Généré en %.2fs%n", genTime);

        // 2. ALT
        System.out.println("\n[2] Prétraitement ALT (16 landmarks farthest)...");
        int[] lmIds = Landmarks.selectFarthest(g, 16, seed);
        Landmarks lmData = Landmarks.preprocess(g, lmIds, true);

        // 3. CH
        ContractionHierarchies chData = null;
        if (useCH) {
            System.out.println("\n[3] Prétraitement CH...");
            chData = ContractionHierarchies.preprocess(g, true);
        } else {
            System.out.println("\n[3] CH désactivé.");
        }

        // 4. Benchmark
        System.out.printf("%n[4] Benchmark : %d requêtes...%n", nQueries);
        int[][] queries = QueryGenerator.generate(g.numNodes(), nQueries, seed);

        // Warm-up JVM
        System.out.println("  Warm-up JVM...");
        for (int i = 0; i < Math.min(20, nQueries); i++) {
            Dijkstra.query(g, queries[i][0], queries[i][1]);
            AStar.query(g, queries[i][0], queries[i][1]);
            ALT.query(g, queries[i][0], queries[i][1], lmData);
            if (chData != null) CHQuery.query(chData, queries[i][0], queries[i][1]);
        }

        // Collecter les résultats
        String[] algoNames = useCH ?
            new String[]{"Dijkstra", "A*", "ALT-16", "CH"} :
            new String[]{"Dijkstra", "A*", "ALT-16"};

        Map<String, List<Double>> times = new LinkedHashMap<>();
        Map<String, List<Integer>> expls = new LinkedHashMap<>();
        Map<String, Integer> errors = new LinkedHashMap<>();
        for (String name : algoNames) {
            times.put(name, new ArrayList<>());
            expls.put(name, new ArrayList<>());
            errors.put(name, 0);
        }

        System.out.println("  Exécution...");
        for (int i = 0; i < nQueries; i++) {
            if ((i+1) % Math.max(1, nQueries/4) == 0)
                System.out.printf("    %d/%d%n", i+1, nQueries);

            int s = queries[i][0], t = queries[i][1];
            double refDist = Double.MAX_VALUE;

            for (String name : algoNames) {
                SearchResult r;
                switch (name) {
                    case "Dijkstra": r = Dijkstra.query(g, s, t); break;
                    case "A*":       r = AStar.query(g, s, t); break;
                    case "ALT-16":   r = ALT.query(g, s, t, lmData); break;
                    case "CH":       r = CHQuery.query(chData, s, t); break;
                    default: throw new RuntimeException("Unknown algo: " + name);
                }
                if (r.found) {
                    times.get(name).add(r.timeMs);
                    expls.get(name).add(r.nodesExplored);
                    if (refDist == Double.MAX_VALUE) refDist = r.distance;
                    else if (Math.abs(r.distance - refDist) > 1e-3 * Math.max(Math.abs(refDist), 1))
                        errors.put(name, errors.get(name) + 1);
                }
            }
        }

        // Afficher résultats
        System.out.println("\n" + "=".repeat(75));
        System.out.printf("  RÉSULTATS — %,d nœuds, %,d arêtes, %d requêtes%n",
                          g.numNodes(), g.numEdges(), nQueries);
        System.out.println("=".repeat(75));

        double refExtr = mean(expls.get("Dijkstra"));

        System.out.printf("%n%-12s %10s %10s %10s %10s %8s %6s%n",
                          "Algo", "Temps moy", "Temps med", "Temps p95", "Extr moy", "Gain", "Err");
        System.out.println("-".repeat(70));

        for (String name : algoNames) {
            List<Double> t = times.get(name);
            List<Integer> e = expls.get(name);
            if (t.isEmpty()) continue;
            double avgT = mean(t);
            double medT = median(t);
            double p95T = percentile(t, 95);
            double avgE = mean(e);
            double gain = (1 - avgE / refExtr) * 100;
            double totalS = t.stream().mapToDouble(Double::doubleValue).sum() / 1000;
            double qps = nQueries / totalS;
            System.out.printf("%-12s %9.2fms %9.2fms %9.2fms %10.0f %7.1f%% %6d%n",
                              name, avgT, medT, p95T, avgE, gain, errors.get(name));
        }

        System.out.println("\nDébit :");
        for (String name : algoNames) {
            List<Double> t = times.get(name);
            double totalS = t.stream().mapToDouble(Double::doubleValue).sum() / 1000;
            System.out.printf("  %-12s %,.0f req/s%n", name, nQueries / totalS);
        }

        System.out.printf("%nPrétraitement :%n");
        System.out.printf("  ALT-16 : %.2fs, %.1f MB%n", lmData.getPreprocessTimeS(), lmData.memoryMB());
        if (chData != null)
            System.out.printf("  CH     : %.2fs, %,d raccourcis%n", chData.getPreprocessTimeS(), chData.getNumShortcuts());

        System.out.println("\n" + "=".repeat(65));
        System.out.println("  TERMINÉ");
        System.out.println("=".repeat(65));
    }

    // ==================== Utilitaires stats ====================

    private static double mean(List<? extends Number> list) {
        return list.stream().mapToDouble(Number::doubleValue).average().orElse(0);
    }

    private static double median(List<Double> list) {
        double[] arr = list.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        int n = arr.length;
        return n % 2 == 0 ? (arr[n/2-1] + arr[n/2]) / 2 : arr[n/2];
    }

    private static double percentile(List<Double> list, double p) {
        double[] arr = list.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        int idx = (int) Math.ceil(p / 100.0 * arr.length) - 1;
        return arr[Math.min(idx, arr.length - 1)];
    }
}
