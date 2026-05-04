package routeplanning.graph;

import java.util.*;

/**
 * Génère un graphe grille perturbé avec coordonnées GPS réalistes.
 * Les poids sont garantis >= haversine (admissibilité pour A*).
 */
public class GridGenerator {

    public static CSRGraph generate(int rows, int cols, double centerLat, double centerLon,
                                     double spacingM, double perturbation, double weightNoise,
                                     double oneWayFrac, long seed) {
        Random rng = new Random(seed);
        int n = rows * cols;

        double mPerDegLat = 111_000.0;
        double mPerDegLon = 111_000.0 * Math.cos(Math.toRadians(centerLat));
        double spacingLat = spacingM / mPerDegLat;
        double spacingLon = spacingM / mPerDegLon;

        // Coordonnées
        double[] lat = new double[n];
        double[] lon = new double[n];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int v = r * cols + c;
                lat[v] = centerLat + (r - rows / 2.0) * spacingLat;
                lon[v] = centerLon + (c - cols / 2.0) * spacingLon;
                if (perturbation > 0) {
                    lat[v] += rng.nextGaussian() * perturbation * spacingLat;
                    lon[v] += rng.nextGaussian() * perturbation * spacingLon;
                }
            }
        }

        // Arêtes (grille 4-connexe, bidirectionnelle)
        List<int[]> edgeList = new ArrayList<>(); // [source, target]
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int v = r * cols + c;
                if (c + 1 < cols) {
                    int w = r * cols + (c + 1);
                    edgeList.add(new int[]{v, w});
                    edgeList.add(new int[]{w, v});
                }
                if (r + 1 < rows) {
                    int w = (r + 1) * cols + c;
                    edgeList.add(new int[]{v, w});
                    edgeList.add(new int[]{w, v});
                }
            }
        }

        // Supprimer des arêtes retour (sens uniques)
        if (oneWayFrac > 0) {
            int nRemove = (int)(edgeList.size() * oneWayFrac / 2);
            Set<Integer> removeSet = new HashSet<>();
            while (removeSet.size() < nRemove) {
                removeSet.add(rng.nextInt(edgeList.size()));
            }
            List<int[]> filtered = new ArrayList<>();
            for (int i = 0; i < edgeList.size(); i++) {
                if (!removeSet.contains(i)) filtered.add(edgeList.get(i));
            }
            edgeList = filtered;
        }

        // Calculer poids avec bruit, garantir >= haversine
        int m = edgeList.size();
        int[] sources = new int[m];
        int[] tgts = new int[m];
        double[] wts = new double[m];

        for (int i = 0; i < m; i++) {
            int s = edgeList.get(i)[0];
            int t = edgeList.get(i)[1];
            sources[i] = s;
            tgts[i] = t;

            double dLat = (lat[t] - lat[s]) * mPerDegLat;
            double dLon = (lon[t] - lon[s]) * mPerDegLon;
            double eucl = Math.sqrt(dLat * dLat + dLon * dLon);
            double noise = 1.0 + (weightNoise > 0 ? -Math.log(1 - rng.nextDouble()) * weightNoise : 0);
            double w = eucl * noise;
            double hav = Haversine.distance(lat[s], lon[s], lat[t], lon[t]);
            wts[i] = Math.max(Math.max(w, hav), 1.0);
        }

        // Dédupliquer (garder min) et trier par source
        Map<Long, Double> edgeMap = new LinkedHashMap<>();
        for (int i = 0; i < m; i++) {
            long key = (long) sources[i] * n + tgts[i];
            edgeMap.merge(key, wts[i], Math::min);
        }

        // Construire CSR
        int mFinal = edgeMap.size();
        int[][] sorted = new int[mFinal][2];
        double[] sortedW = new double[mFinal];
        int idx = 0;
        for (Map.Entry<Long, Double> e : edgeMap.entrySet()) {
            sorted[idx][0] = (int)(e.getKey() / n);
            sorted[idx][1] = (int)(e.getKey() % n);
            sortedW[idx] = e.getValue();
            idx++;
        }

        // Trier par source
        Integer[] order = new Integer[mFinal];
        for (int i = 0; i < mFinal; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> {
            int cmp = Integer.compare(sorted[a][0], sorted[b][0]);
            return cmp != 0 ? cmp : Integer.compare(sorted[a][1], sorted[b][1]);
        });

        int[] finalTargets = new int[mFinal];
        double[] finalWeights = new double[mFinal];
        int[] offsets = new int[n + 1];

        for (int i = 0; i < mFinal; i++) {
            int oi = order[i];
            finalTargets[i] = sorted[oi][1];
            finalWeights[i] = sortedW[oi];
            offsets[sorted[oi][0] + 1]++;
        }
        for (int v = 0; v < n; v++) {
            offsets[v + 1] += offsets[v];
        }

        return new CSRGraph(offsets, finalTargets, finalWeights, lat, lon);
    }

    /** Génération avec paramètres par défaut (Lyon, 80m spacing). */
    public static CSRGraph generate(int rows, int cols, long seed) {
        return generate(rows, cols, 45.75, 4.85, 80.0, 0.3, 0.2, 0.1, seed);
    }
}
