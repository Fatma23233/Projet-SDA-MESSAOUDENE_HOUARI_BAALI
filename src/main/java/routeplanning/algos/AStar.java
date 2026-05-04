package routeplanning.algos;

import routeplanning.graph.CSRGraph;
import routeplanning.graph.Haversine;
import java.util.Arrays;
import java.util.PriorityQueue;
import java.util.function.IntToDoubleFunction;

/**
 * A* — Dijkstra guidé par une heuristique admissible.
 * L'heuristique est pluggable : on passe une fonction h(v) -> double.
 */
public class AStar {

    /** Crée l'heuristique haversine vers target. */
    public static IntToDoubleFunction haversineHeuristic(CSRGraph g, int target) {
        double tLat = g.getLat()[target];
        double tLon = g.getLon()[target];
        double[] lat = g.getLat();
        double[] lon = g.getLon();
        return v -> Haversine.distance(lat[v], lon[v], tLat, tLon);
    }

    public static SearchResult query(CSRGraph g, int source, int target,
                                      IntToDoubleFunction heuristic, boolean returnPath) {
        long t0 = System.nanoTime();
        int n = g.numNodes();

        if (heuristic == null) {
            heuristic = haversineHeuristic(g, target);
        }

        double[] gScore = new double[n];
        Arrays.fill(gScore, Double.MAX_VALUE);
        gScore[source] = 0.0;

        int[] prev = returnPath ? new int[n] : null;
        if (prev != null) Arrays.fill(prev, -1);

        boolean[] settled = new boolean[n];
        int explored = 0, relaxations = 0;

        PriorityQueue<long[]> pq = new PriorityQueue<>((a, b) ->
            Double.compare(Double.longBitsToDouble(a[0]), Double.longBitsToDouble(b[0])));
        double hSource = heuristic.applyAsDouble(source);
        pq.add(new long[]{Double.doubleToLongBits(hSource), source});

        boolean found = false;
        double resultDist = Double.MAX_VALUE;

        int[] targets = g.getTargets();
        double[] weights = g.getWeights();

        while (!pq.isEmpty()) {
            long[] top = pq.poll();
            int u = (int) top[1];

            if (settled[u]) continue;
            settled[u] = true;
            explored++;

            if (u == target) {
                found = true;
                resultDist = gScore[u];
                break;
            }

            double gu = gScore[u];
            int start = g.neighborStart(u);
            int end = g.neighborEnd(u);
            for (int i = start; i < end; i++) {
                int v = targets[i];
                if (settled[v]) continue;
                double newG = gu + weights[i];
                relaxations++;
                if (newG < gScore[v]) {
                    gScore[v] = newG;
                    if (prev != null) prev[v] = u;
                    double fv = newG + heuristic.applyAsDouble(v);
                    pq.add(new long[]{Double.doubleToLongBits(fv), v});
                }
            }
        }

        double timeMs = (System.nanoTime() - t0) / 1e6;

        int[] path = null;
        if (found && returnPath) {
            path = reconstructPath(prev, source, target);
        }

        return new SearchResult(resultDist, found, explored, relaxations, timeMs, path);
    }

    public static SearchResult query(CSRGraph g, int source, int target) {
        return query(g, source, target, null, false);
    }

    private static int[] reconstructPath(int[] prev, int source, int target) {
        int len = 0;
        for (int v = target; v != -1; v = prev[v]) { len++; if (v == source) break; }
        int[] path = new int[len];
        int idx = len - 1;
        for (int v = target; v != -1; v = prev[v]) { path[idx--] = v; if (v == source) break; }
        return path;
    }
}
