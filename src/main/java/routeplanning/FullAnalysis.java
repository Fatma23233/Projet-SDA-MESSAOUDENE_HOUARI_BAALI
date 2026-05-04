package routeplanning;

import routeplanning.graph.*;
import routeplanning.algos.*;
import routeplanning.preprocessing.*;
import routeplanning.benchmark.*;
import routeplanning.io.ChartGen;

import java.awt.Color;
import java.io.*;
import java.util.*;

/**
 * Analyse complète : benchmark + génération de 6 figures PNG.
 *
 * Usage :
 *   java routeplanning.FullAnalysis                # 50x50
 *   java routeplanning.FullAnalysis 100 200        # 100x100, 200 requêtes
 *   java routeplanning.FullAnalysis 200 300 noCH
 */
public class FullAnalysis {

    static final Color C_DIJKSTRA = new Color(0xE7, 0x4C, 0x3C);
    static final Color C_ASTAR    = new Color(0xF3, 0x9C, 0x12);
    static final Color C_ALT      = new Color(0x2E, 0xCC, 0x71);
    static final Color C_CH       = new Color(0x34, 0x98, 0xDB);
    static final String FIGDIR = "results/figures";

    public static void main(String[] args) throws Exception {
        int size = args.length > 0 ? Integer.parseInt(args[0]) : 50;
        int nQ = args.length > 1 ? Integer.parseInt(args[1]) : 200;
        boolean useCH = !(args.length > 2 && args[2].equalsIgnoreCase("noCH"));
        long seed = 42;

        new File(FIGDIR).mkdirs();

        System.out.println("=".repeat(65));
        System.out.printf("  ANALYSE COMPLÈTE — %dx%d = %,d nœuds%n", size, size, size*size);
        System.out.println("=".repeat(65));

        // 1. Graphe
        System.out.println("\n[1] Génération du graphe...");
        CSRGraph g = GridGenerator.generate(size, size, seed);
        g.printStats();

        // 2. ALT
        System.out.println("\n[2] Prétraitement ALT (16 landmarks)...");
        Landmarks lm16 = Landmarks.preprocess(g, Landmarks.selectFarthest(g, 16, seed), true);

        // 3. CH
        ContractionHierarchies chData = null;
        if (useCH) {
            System.out.println("\n[3] Prétraitement CH...");
            chData = ContractionHierarchies.preprocess(g, true);
        }

        // 4. Benchmark
        System.out.printf("%n[4] Benchmark (%d requêtes)...%n", nQ);
        int[][] queries = QueryGenerator.generate(g.numNodes(), nQ, seed);

        String[] algoNames = useCH ?
            new String[]{"Dijkstra", "A*", "ALT-16", "CH"} :
            new String[]{"Dijkstra", "A*", "ALT-16"};
        Color[] algoColors = useCH ?
            new Color[]{C_DIJKSTRA, C_ASTAR, C_ALT, C_CH} :
            new Color[]{C_DIJKSTRA, C_ASTAR, C_ALT};

        // Warm-up
        ContractionHierarchies chF = chData;
        for (int i = 0; i < Math.min(20, nQ); i++) {
            int s = queries[i][0], t = queries[i][1];
            Dijkstra.query(g, s, t); AStar.query(g, s, t); ALT.query(g, s, t, lm16);
            if (chF != null) CHQuery.query(chF, s, t);
        }

        Map<String, List<Double>> times = new LinkedHashMap<>();
        Map<String, List<Integer>> expls = new LinkedHashMap<>();
        Map<String, List<Double>> crows = new LinkedHashMap<>();
        for (String n : algoNames) {
            times.put(n, new ArrayList<>()); expls.put(n, new ArrayList<>()); crows.put(n, new ArrayList<>());
        }

        System.out.println("  Exécution...");
        for (int i = 0; i < nQ; i++) {
            if ((i+1) % Math.max(1, nQ/4) == 0) System.out.printf("    %d/%d%n", i+1, nQ);
            int s = queries[i][0], t = queries[i][1];
            double crow = Haversine.distance(g.getLat()[s], g.getLon()[s], g.getLat()[t], g.getLon()[t]) / 1000.0;

            for (String name : algoNames) {
                SearchResult r;
                switch (name) {
                    case "Dijkstra": r = Dijkstra.query(g, s, t); break;
                    case "A*":       r = AStar.query(g, s, t); break;
                    case "ALT-16":   r = ALT.query(g, s, t, lm16); break;
                    case "CH":       r = CHQuery.query(chF, s, t); break;
                    default: throw new RuntimeException();
                }
                if (r.found) {
                    times.get(name).add(r.timeMs); expls.get(name).add(r.nodesExplored); crows.get(name).add(crow);
                }
            }
        }

        // === Résultats texte ===
        double refE = mean(expls.get("Dijkstra"));
        System.out.println("\n" + "=".repeat(70));
        System.out.printf("%-12s %10s %10s %10s %10s %8s%n", "Algo", "Temps moy", "Temps med", "p95", "Extr moy", "Gain");
        System.out.println("-".repeat(65));
        for (String name : algoNames) {
            List<Double> t = times.get(name);
            double avgE = mean(expls.get(name));
            System.out.printf("%-12s %9.2fms %9.2fms %9.2fms %10.0f %7.1f%%%n",
                name, mean(t), median(t), pct(t,95), avgE, (1-avgE/refE)*100);
        }

        // === 5. FIGURES ===
        System.out.println("\n[5] Génération des figures PNG...");

        // Fig 1 : Barplot explorations
        double[] extrV = new double[algoNames.length];
        for (int i = 0; i < algoNames.length; i++) extrV[i] = mean(expls.get(algoNames[i]));
        ChartGen.barChart("Nœuds explorés par algorithme", algoNames, extrV,
                           algoColors, "Nœuds explorés (moy.)", FIGDIR+"/fig_explorations.png");
        System.out.println("  ✓ fig_explorations.png");

        // Fig 2 : Barplot temps
        double[] timeV = new double[algoNames.length];
        for (int i = 0; i < algoNames.length; i++) timeV[i] = mean(times.get(algoNames[i]));
        ChartGen.barChart("Temps moyen par requête", algoNames, timeV,
                           algoColors, "Temps moyen (ms)", FIGDIR+"/fig_temps.png");
        System.out.println("  ✓ fig_temps.png");

        // Fig 3 : Scatter
        double[][] sx = new double[algoNames.length][];
        double[][] sy = new double[algoNames.length][];
        for (int i = 0; i < algoNames.length; i++) {
            sx[i] = crows.get(algoNames[i]).stream().mapToDouble(Double::doubleValue).toArray();
            sy[i] = expls.get(algoNames[i]).stream().mapToDouble(Integer::doubleValue).toArray();
        }
        ChartGen.scatterPlot("Nœuds explorés vs Distance",
                              "Distance vol d'oiseau (km)", "Nœuds explorés",
                              sx, sy, algoNames, algoColors, FIGDIR+"/fig_scatter.png");
        System.out.println("  ✓ fig_scatter.png");

        // Fig 4 : Landmarks k=2,4,8,16
        int[] ks = {2, 4, 8, 16};
        double[] eByK = new double[4], tByK = new double[4];
        for (int ki = 0; ki < 4; ki++) {
            Landmarks lm = Landmarks.preprocess(g, Landmarks.selectFarthest(g, ks[ki], seed), false);
            List<Double> ts = new ArrayList<>(); List<Integer> es = new ArrayList<>();
            for (int i = 0; i < Math.min(100, nQ); i++) {
                SearchResult r = ALT.query(g, queries[i][0], queries[i][1], lm);
                if (r.found) { ts.add(r.timeMs); es.add(r.nodesExplored); }
            }
            eByK[ki] = mean(es); tByK[ki] = mean(ts);
        }
        double[] kD = {2, 4, 8, 16};
        ChartGen.lineChart("Effet du nombre de landmarks",
                            "Nombre de landmarks", "Nœuds explorés (moy.)",
                            kD, new double[][]{eByK},
                            new String[]{"ALT"}, new Color[]{C_ALT}, FIGDIR+"/fig_landmarks.png");
        System.out.println("  ✓ fig_landmarks.png");

        // Fig 5 : Stratégies
        String[] sn = {"Random", "Farthest", "Planar"};
        Color[] sc = {C_DIJKSTRA, C_ALT, C_CH};
        int[][] sLm = {Landmarks.selectRandom(g,8,seed), Landmarks.selectFarthest(g,8,seed), Landmarks.selectPlanar(g,8)};
        double[] sE = new double[3];
        for (int si = 0; si < 3; si++) {
            Landmarks lm = Landmarks.preprocess(g, sLm[si], false);
            List<Integer> es = new ArrayList<>();
            for (int i = 0; i < Math.min(100, nQ); i++) {
                SearchResult r = ALT.query(g, queries[i][0], queries[i][1], lm);
                if (r.found) es.add(r.nodesExplored);
            }
            sE[si] = mean(es);
        }
        ChartGen.barChart("Stratégies de sélection (k=8)", sn, sE, sc,
                           "Nœuds explorés (moy.)", FIGDIR+"/fig_strategies.png");
        System.out.println("  ✓ fig_strategies.png");

        // CSV
        try (PrintWriter pw = new PrintWriter(new FileWriter("results/benchmark.csv"))) {
            pw.println("algo,time_ms,nodes_explored,crow_km");
            for (String name : algoNames) {
                List<Double> t=times.get(name); List<Integer> e=expls.get(name); List<Double> c=crows.get(name);
                for (int i = 0; i < t.size(); i++) pw.printf("%s,%.3f,%d,%.3f%n", name, t.get(i), e.get(i), c.get(i));
            }
        }
        System.out.println("  ✓ results/benchmark.csv");

        System.out.printf("%n  5 figures PNG dans %s/%n", FIGDIR);
        System.out.println("  (Ouvrir les .png dans un navigateur ou visionneuse)");
        System.out.println("\n" + "=".repeat(65));
        System.out.println("  TERMINÉ");
        System.out.println("=".repeat(65));
    }

    static double mean(List<? extends Number> l) { return l.stream().mapToDouble(Number::doubleValue).average().orElse(0); }
    static double median(List<Double> l) { double[] a=l.stream().mapToDouble(Double::doubleValue).sorted().toArray(); return a.length%2==0?(a[a.length/2-1]+a[a.length/2])/2:a[a.length/2]; }
    static double pct(List<Double> l, double p) { double[] a=l.stream().mapToDouble(Double::doubleValue).sorted().toArray(); return a[Math.min((int)Math.ceil(p/100*a.length)-1,a.length-1)]; }
}
