package routeplanning.algos;

import routeplanning.preprocessing.ContractionHierarchies;
import java.util.*;

/**
 * Requête CH : recherche bidirectionnelle "montante" sur le graphe augmenté.
 */
public class CHQuery {

    public static SearchResult query(ContractionHierarchies ch, int source, int target) {
        long t0 = System.nanoTime();
        int n = ch.getN();

        if (source == target) {
            return new SearchResult(0, true, 0, 0, (System.nanoTime() - t0) / 1e6, null);
        }

        Map<Integer, Double> distFwd = new HashMap<>();
        Map<Integer, Double> distBwd = new HashMap<>();
        distFwd.put(source, 0.0);
        distBwd.put(target, 0.0);

        Set<Integer> settledFwd = new HashSet<>();
        Set<Integer> settledBwd = new HashSet<>();

        PriorityQueue<double[]> pqFwd = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        PriorityQueue<double[]> pqBwd = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        pqFwd.add(new double[]{0, source});
        pqBwd.add(new double[]{0, target});

        double bestDist = Double.MAX_VALUE;
        int explored = 0, relaxations = 0;

        List<int[]>[] fwdAdj = ch.getFwdAdj();
        List<int[]>[] bwdAdj = ch.getBwdAdj();

        while (!pqFwd.isEmpty() || !pqBwd.isEmpty()) {
            // Forward step
            if (!pqFwd.isEmpty()) {
                double[] top = pqFwd.poll();
                double du = top[0];
                int u = (int) top[1];

                if (!settledFwd.contains(u) && du <= bestDist) {
                    settledFwd.add(u);
                    explored++;

                    if (distBwd.containsKey(u)) {
                        double candidate = du + distBwd.get(u);
                        if (candidate < bestDist) bestDist = candidate;
                    }

                    for (int[] edge : fwdAdj[u]) {
                        int v = edge[0];
                        double w = Double.longBitsToDouble(((long) edge[1] << 32) | (edge[2] & 0xFFFFFFFFL));
                        double nd = du + w;
                        relaxations++;
                        if (nd < distFwd.getOrDefault(v, Double.MAX_VALUE)) {
                            distFwd.put(v, nd);
                            pqFwd.add(new double[]{nd, v});
                        }
                    }
                }
            }

            // Backward step
            if (!pqBwd.isEmpty()) {
                double[] top = pqBwd.poll();
                double du = top[0];
                int u = (int) top[1];

                if (!settledBwd.contains(u) && du <= bestDist) {
                    settledBwd.add(u);
                    explored++;

                    if (distFwd.containsKey(u)) {
                        double candidate = distFwd.get(u) + du;
                        if (candidate < bestDist) bestDist = candidate;
                    }

                    for (int[] edge : bwdAdj[u]) {
                        int v = edge[0];
                        double w = Double.longBitsToDouble(((long) edge[1] << 32) | (edge[2] & 0xFFFFFFFFL));
                        double nd = du + w;
                        relaxations++;
                        if (nd < distBwd.getOrDefault(v, Double.MAX_VALUE)) {
                            distBwd.put(v, nd);
                            pqBwd.add(new double[]{nd, v});
                        }
                    }
                }
            }

            // Stopping condition
            double minFwd = pqFwd.isEmpty() ? Double.MAX_VALUE : pqFwd.peek()[0];
            double minBwd = pqBwd.isEmpty() ? Double.MAX_VALUE : pqBwd.peek()[0];
            if (minFwd >= bestDist && minBwd >= bestDist) break;
        }

        double timeMs = (System.nanoTime() - t0) / 1e6;
        boolean found = bestDist < Double.MAX_VALUE;
        return new SearchResult(bestDist, found, explored, relaxations, timeMs, null);
    }
}
