package routeplanning.algos;

import routeplanning.graph.CSRGraph;
import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Dijkstra — algorithme de référence.
 * Tas binaire (PriorityQueue), early termination, lazy deletion.
 */
public class Dijkstra {

    public static SearchResult query(CSRGraph g, int source, int target, boolean returnPath) {
        long t0 = System.nanoTime();
        int n = g.numNodes();
        double[] dist = new double[n];
        Arrays.fill(dist, Double.MAX_VALUE);
        dist[source] = 0.0;

        int[] prev = returnPath ? new int[n] : null;
        if (prev != null) Arrays.fill(prev, -1);

        boolean[] settled = new boolean[n];
        int explored = 0, relaxations = 0;

        // PriorityQueue : [distance, nodeId]
        PriorityQueue<long[]> pq = new PriorityQueue<>((a, b) ->
            Double.compare(Double.longBitsToDouble(a[0]), Double.longBitsToDouble(b[0])));
        pq.add(new long[]{Double.doubleToLongBits(0.0), source});

        boolean found = false;
        double resultDist = Double.MAX_VALUE;

        int[] targets = g.getTargets();
        double[] weights = g.getWeights();

        while (!pq.isEmpty()) {
            long[] top = pq.poll();
            double du = Double.longBitsToDouble(top[0]);
            int u = (int) top[1];

            if (settled[u]) continue;
            settled[u] = true;
            explored++;

            if (u == target) {
                found = true;
                resultDist = du;
                break;
            }

            int start = g.neighborStart(u);
            int end = g.neighborEnd(u);
            for (int i = start; i < end; i++) {
                int v = targets[i];
                if (settled[v]) continue;
                double newDist = du + weights[i];
                relaxations++;
                if (newDist < dist[v]) {
                    dist[v] = newDist;
                    if (prev != null) prev[v] = u;
                    pq.add(new long[]{Double.doubleToLongBits(newDist), v});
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
        return query(g, source, target, false);
    }

    /** Dijkstra one-to-all : retourne dist[] vers tous les nœuds. */
    public static double[] oneToAll(CSRGraph g, int source) {
        int n = g.numNodes();
        double[] dist = new double[n];
        Arrays.fill(dist, Double.MAX_VALUE);
        dist[source] = 0.0;

        boolean[] settled = new boolean[n];
        PriorityQueue<long[]> pq = new PriorityQueue<>((a, b) ->
            Double.compare(Double.longBitsToDouble(a[0]), Double.longBitsToDouble(b[0])));
        pq.add(new long[]{Double.doubleToLongBits(0.0), source});

        int[] targets = g.getTargets();
        double[] weights = g.getWeights();

        while (!pq.isEmpty()) {
            long[] top = pq.poll();
            double du = Double.longBitsToDouble(top[0]);
            int u = (int) top[1];

            if (settled[u]) continue;
            settled[u] = true;

            int start = g.neighborStart(u);
            int end = g.neighborEnd(u);
            for (int i = start; i < end; i++) {
                int v = targets[i];
                if (settled[v]) continue;
                double nd = du + weights[i];
                if (nd < dist[v]) {
                    dist[v] = nd;
                    pq.add(new long[]{Double.doubleToLongBits(nd), v});
                }
            }
        }
        return dist;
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
