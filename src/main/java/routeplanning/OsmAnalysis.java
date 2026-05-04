package routeplanning;

import routeplanning.graph.*;
import routeplanning.algos.*;
import routeplanning.preprocessing.*;
import routeplanning.benchmark.*;
import routeplanning.io.*;

import java.awt.Color;
import java.io.*;
import java.util.*;

/**
 * Analyse complète sur données réelles OpenStreetMap.
 *
 * Prérequis : télécharger un fichier .osm depuis :
 *   https://www.openstreetmap.org/export (petit quartier)
 *   ou Overpass API :
 *   https://overpass-api.de/api/map?bbox=4.82,45.74,4.88,45.78
 *
 * Usage :
 *   java routeplanning.OsmAnalysis data/lyon.osm
 *   java routeplanning.OsmAnalysis data/lyon.osm 200        # 200 requêtes
 *   java routeplanning.OsmAnalysis data/lyon.osm 200 noCH   # sans CH
 *
 * Produit : résultats terminal + 5 figures PNG + CSV
 */
public class OsmAnalysis {

    static final Color C_DIJKSTRA = new Color(0xE7, 0x4C, 0x3C);
    static final Color C_ASTAR    = new Color(0xF3, 0x9C, 0x12);
    static final Color C_ALT      = new Color(0x2E, 0xCC, 0x71);
    static final Color C_CH       = new Color(0x34, 0x98, 0xDB);
    static final String FIGDIR = "results/figures_osm";

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.out.println("Usage : java routeplanning.OsmAnalysis <fichier.osm> [nQueries] [noCH]");
            System.out.println();
            System.out.println("Télécharger un fichier .osm :");
            System.out.println("  https://www.openstreetmap.org/export");
            System.out.println("  ou : https://overpass-api.de/api/map?bbox=4.82,45.74,4.88,45.78");
            System.exit(1);
        }

        String osmPath = args[0];
        int nQ = args.length > 1 && !args[1].equalsIgnoreCase("noCH") ? Integer.parseInt(args[1]) : 200;
        boolean useCH = true;
        for (String a : args) if (a.equalsIgnoreCase("noCH")) useCH = false;
        long seed = 42;

        new File(FIGDIR).mkdirs();

        System.out.println("=".repeat(65));
        System.out.println("  ANALYSE — Données réelles OpenStreetMap");
        System.out.println("=".repeat(65));

        // 1. Charger le graphe OSM
        CSRGraph g = OsmLoader.load(osmPath);
        int n = g.numNodes();

        // Avertissement CH
        if (useCH && n > 5000) {
            System.out.printf("%n⚠ Le graphe a %,d nœuds. CH sera lent (estimé ~%d min).%n", n, n*n/1000000);
            System.out.println("  Ajouter 'noCH' pour désactiver CH.");
            System.out.println("  On continue quand même...");
        }

        // Sauvegarder en binaire pour rechargement rapide
        String binPath = osmPath.replace(".osm", ".bin");
        g.save(binPath);
        System.out.printf("  Sauvegardé en binaire : %s%n", binPath);

        // 2. ALT
        System.out.println("\nPrétraitement ALT (16 landmarks)...");
        Landmarks lm16 = Landmarks.preprocess(g, Landmarks.selectFarthest(g, 16, seed), true);

        // 3. CH
        ContractionHierarchies chData = null;
        if (useCH) {
            System.out.println("\nPrétraitement CH...");
            chData = ContractionHierarchies.preprocess(g, true);
        }

        // 4. Benchmark
        System.out.printf("%nBenchmark (%d requêtes)...%n", nQ);
        int[][] queries = QueryGenerator.generate(n, nQ, seed);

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
        Map<String, Integer> errors = new LinkedHashMap<>();
        for (String nm : algoNames) {
            times.put(nm, new ArrayList<>()); expls.put(nm, new ArrayList<>());
            crows.put(nm, new ArrayList<>()); errors.put(nm, 0);
        }

        System.out.println("  Exécution...");
        for (int i = 0; i < nQ; i++) {
            if ((i+1) % Math.max(1, nQ/10) == 0) System.out.printf("    %d/%d%n", i+1, nQ);
            int s = queries[i][0], t = queries[i][1];
            double crow = Haversine.distance(g.getLat()[s], g.getLon()[s], g.getLat()[t], g.getLon()[t]) / 1000.0;
            double ref = Double.MAX_VALUE;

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
                    if (ref == Double.MAX_VALUE) ref = r.distance;
                    else if (Math.abs(r.distance - ref) > 1e-3 * Math.max(Math.abs(ref), 1))
                        errors.put(name, errors.get(name) + 1);
                }
            }
        }

        // Résultats
        double refE = mean(expls.get("Dijkstra"));
        System.out.println("\n" + "=".repeat(70));
        System.out.printf("  RÉSULTATS — %s — %,d nœuds, %,d arêtes%n", osmPath, n, g.numEdges());
        System.out.println("=".repeat(70));
        System.out.printf("%n%-12s %10s %10s %10s %10s %8s %6s%n", "Algo", "Temps moy", "Temps med", "p95", "Extr moy", "Gain", "Err");
        System.out.println("-".repeat(70));
        for (String name : algoNames) {
            List<Double> t = times.get(name);
            if (t.isEmpty()) continue;
            double avgE = mean(expls.get(name));
            System.out.printf("%-12s %9.2fms %9.2fms %9.2fms %10.0f %7.1f%% %6d%n",
                name, mean(t), median(t), pct(t,95), avgE, (1-avgE/refE)*100, errors.get(name));
        }

        // Figures
        System.out.println("\nGénération des figures...");

        double[] extrV = new double[algoNames.length];
        double[] timeV = new double[algoNames.length];
        for (int i = 0; i < algoNames.length; i++) {
            extrV[i] = mean(expls.get(algoNames[i]));
            timeV[i] = mean(times.get(algoNames[i]));
        }

        ChartGen.barChart("Nœuds explorés — OSM", algoNames, extrV, algoColors,
                           "Nœuds explorés (moy.)", FIGDIR+"/fig_explorations.png");
        System.out.println("  ✓ fig_explorations.png");

        ChartGen.barChart("Temps par requête — OSM", algoNames, timeV, algoColors,
                           "Temps moyen (ms)", FIGDIR+"/fig_temps.png");
        System.out.println("  ✓ fig_temps.png");

        double[][] sx = new double[algoNames.length][];
        double[][] sy = new double[algoNames.length][];
        for (int i = 0; i < algoNames.length; i++) {
            sx[i] = crows.get(algoNames[i]).stream().mapToDouble(Double::doubleValue).toArray();
            sy[i] = expls.get(algoNames[i]).stream().mapToDouble(Integer::doubleValue).toArray();
        }
        ChartGen.scatterPlot("Exploration vs Distance — OSM", "Distance (km)", "Nœuds explorés",
                              sx, sy, algoNames, algoColors, FIGDIR+"/fig_scatter.png");
        System.out.println("  ✓ fig_scatter.png");

        // Landmarks effect
        int[] ks = {2, 4, 8, 16};
        double[] eByK = new double[4];
        for (int ki = 0; ki < 4; ki++) {
            Landmarks lm = Landmarks.preprocess(g, Landmarks.selectFarthest(g, ks[ki], seed), false);
            List<Integer> es = new ArrayList<>();
            for (int i = 0; i < Math.min(100, nQ); i++) {
                SearchResult r = ALT.query(g, queries[i][0], queries[i][1], lm);
                if (r.found) es.add(r.nodesExplored);
            }
            eByK[ki] = mean(es);
        }
        ChartGen.lineChart("Effet landmarks — OSM", "Nombre de landmarks", "Nœuds explorés",
                            new double[]{2,4,8,16}, new double[][]{eByK},
                            new String[]{"ALT"}, new Color[]{C_ALT}, FIGDIR+"/fig_landmarks.png");
        System.out.println("  ✓ fig_landmarks.png");

        // Strategies
        String[] sn = {"Random", "Farthest", "Planar"};
        Color[] sc = {C_DIJKSTRA, C_ALT, C_CH};
        double[] sE = new double[3];
        int[][] sLm = {Landmarks.selectRandom(g,8,seed), Landmarks.selectFarthest(g,8,seed), Landmarks.selectPlanar(g,8)};
        for (int si = 0; si < 3; si++) {
            Landmarks lm = Landmarks.preprocess(g, sLm[si], false);
            List<Integer> es = new ArrayList<>();
            for (int i = 0; i < Math.min(100, nQ); i++) {
                SearchResult r = ALT.query(g, queries[i][0], queries[i][1], lm);
                if (r.found) es.add(r.nodesExplored);
            }
            sE[si] = mean(es);
        }
        ChartGen.barChart("Stratégies — OSM", sn, sE, sc,
                           "Nœuds explorés (moy.)", FIGDIR+"/fig_strategies.png");
        System.out.println("  ✓ fig_strategies.png");

        System.out.printf("%nFigures dans %s/%n", FIGDIR);
        System.out.println("\n" + "=".repeat(65));
        System.out.println("  TERMINÉ");
        System.out.println("=".repeat(65));
    }

    static double mean(List<? extends Number> l) { return l.stream().mapToDouble(Number::doubleValue).average().orElse(0); }
    static double median(List<Double> l) { double[] a=l.stream().mapToDouble(Double::doubleValue).sorted().toArray(); return a.length%2==0?(a[a.length/2-1]+a[a.length/2])/2:a[a.length/2]; }
    static double pct(List<Double> l, double p) { double[] a=l.stream().mapToDouble(Double::doubleValue).sorted().toArray(); return a[Math.min((int)Math.ceil(p/100*a.length)-1,a.length-1)]; }
}
