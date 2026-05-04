package routeplanning.preprocessing;

import routeplanning.graph.CSRGraph;
import routeplanning.graph.Haversine;
import routeplanning.algos.Dijkstra;
import java.util.*;
import java.io.*;

/**
 * Prétraitement ALT : sélection des landmarks et calcul des distances.
 */
public class Landmarks {

    private final int[] landmarkIds;
    private final float[][] distFrom; // distFrom[l][v] = d(landmark_l, v)
    private final float[][] distTo;   // distTo[l][v]   = d(v, landmark_l)
    private final double preprocessTimeS;

    public Landmarks(int[] landmarkIds, float[][] distFrom, float[][] distTo, double time) {
        this.landmarkIds = landmarkIds;
        this.distFrom = distFrom;
        this.distTo = distTo;
        this.preprocessTimeS = time;
    }

    public int numLandmarks() { return landmarkIds.length; }
    public float[][] getDistFrom() { return distFrom; }
    public float[][] getDistTo() { return distTo; }
    public double getPreprocessTimeS() { return preprocessTimeS; }

    public double memoryMB() {
        long bytes = 2L * landmarkIds.length * distFrom[0].length * 4;
        return bytes / (1024.0 * 1024.0);
    }

    // ==================== Sélection ====================

    public static int[] selectRandom(CSRGraph g, int k, long seed) {
        Random rng = new Random(seed);
        Set<Integer> chosen = new LinkedHashSet<>();
        while (chosen.size() < k) chosen.add(rng.nextInt(g.numNodes()));
        return chosen.stream().mapToInt(Integer::intValue).toArray();
    }

    public static int[] selectFarthest(CSRGraph g, int k, long seed) {
        Random rng = new Random(seed);
        int n = g.numNodes();
        List<Integer> landmarks = new ArrayList<>();
        landmarks.add(rng.nextInt(n));

        double[] minDist = new double[n];
        Arrays.fill(minDist, Double.MAX_VALUE);
        double[] lat = g.getLat(), lon = g.getLon();

        for (int i = 0; i < k; i++) {
            int last = landmarks.get(landmarks.size() - 1);
            for (int v = 0; v < n; v++) {
                double d = Haversine.distance(lat[last], lon[last], lat[v], lon[v]);
                minDist[v] = Math.min(minDist[v], d);
            }
            if (i < k - 1) {
                int best = 0;
                for (int v = 1; v < n; v++) {
                    if (minDist[v] > minDist[best]) best = v;
                }
                landmarks.add(best);
            }
        }
        return landmarks.stream().mapToInt(Integer::intValue).toArray();
    }

    public static int[] selectPlanar(CSRGraph g, int k) {
        double[] lat = g.getLat(), lon = g.getLon();
        int n = g.numNodes();
        int iN = 0, iS = 0, iE = 0, iW = 0;
        int iNE = 0, iNW = 0, iSE = 0, iSW = 0;
        for (int v = 1; v < n; v++) {
            if (lat[v] > lat[iN]) iN = v;
            if (lat[v] < lat[iS]) iS = v;
            if (lon[v] > lon[iE]) iE = v;
            if (lon[v] < lon[iW]) iW = v;
            if (lat[v]+lon[v] > lat[iNE]+lon[iNE]) iNE = v;
            if (lat[v]-lon[v] > lat[iNW]-lon[iNW]) iNW = v;
            if (lon[v]-lat[v] > lon[iSE]-lat[iSE]) iSE = v;
            if (lat[v]+lon[v] < lat[iSW]+lon[iSW]) iSW = v;
        }
        Set<Integer> set = new LinkedHashSet<>(Arrays.asList(iN,iS,iE,iW,iNE,iNW,iSE,iSW));
        Random rng = new Random(0);
        while (set.size() < k) set.add(rng.nextInt(n));
        return set.stream().limit(k).mapToInt(Integer::intValue).toArray();
    }

    // ==================== Prétraitement ====================

    public static Landmarks preprocess(CSRGraph g, int[] landmarkIds, boolean verbose) {
        long t0 = System.nanoTime();
        int k = landmarkIds.length;
        int n = g.numNodes();

        if (verbose) System.out.printf("Prétraitement ALT : %d landmarks, %,d nœuds%n", k, n);

        float[][] distFrom = new float[k][n];
        float[][] distTo = new float[k][n];

        CSRGraph rev = g.reversed();

        for (int i = 0; i < k; i++) {
            long t1 = System.nanoTime();
            int lm = landmarkIds[i];

            double[] fwd = Dijkstra.oneToAll(g, lm);
            double[] bwd = Dijkstra.oneToAll(rev, lm);
            for (int v = 0; v < n; v++) {
                distFrom[i][v] = (float) fwd[v];
                distTo[i][v] = (float) bwd[v];
            }

            if (verbose) {
                double elapsed = (System.nanoTime() - t1) / 1e9;
                int reachable = 0;
                for (double d : fwd) if (d < Double.MAX_VALUE) reachable++;
                System.out.printf("  Landmark %d/%d (nœud %d) : %.2fs (%,d/%,d atteints)%n",
                                  i+1, k, lm, elapsed, reachable, n);
            }
        }

        double totalTime = (System.nanoTime() - t0) / 1e9;
        Landmarks result = new Landmarks(landmarkIds, distFrom, distTo, totalTime);
        if (verbose) {
            System.out.printf("  Total : %.1fs, %.1f MB%n", totalTime, result.memoryMB());
        }
        return result;
    }
}
