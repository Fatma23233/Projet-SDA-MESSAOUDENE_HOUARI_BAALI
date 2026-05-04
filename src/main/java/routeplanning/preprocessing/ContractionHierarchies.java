package routeplanning.preprocessing;

import routeplanning.graph.CSRGraph;
import java.util.*;

/**
 * Contraction Hierarchies — Prétraitement.
 * Contracte les nœuds un par un en ajoutant des raccourcis.
 */
public class ContractionHierarchies {

    // Graphe dynamique (modifiable pendant la contraction)
    private final int n;
    private final Map<Integer, Double>[] outAdj; // outAdj[u] = {v: weight}
    private final Map<Integer, Double>[] inAdj;
    private final boolean[] contracted;

    // Résultat
    private int[] rank;
    private Map<Long, Integer> shortcutMid; // clé = u*n+w, valeur = mid
    private int numShortcuts;

    // Graphe augmenté pour les requêtes
    private List<int[]>[] fwdAdj;   // fwdAdj[u] = [[v, weightBits_high, weightBits_low], ...]
    private List<int[]>[] bwdAdj;
    private double preprocessTimeS;

    @SuppressWarnings("unchecked")
    public ContractionHierarchies(int n) {
        this.n = n;
        this.outAdj = new Map[n];
        this.inAdj = new Map[n];
        this.contracted = new boolean[n];
        this.rank = new int[n];
        this.shortcutMid = new HashMap<>();
        Arrays.fill(rank, -1);
        for (int i = 0; i < n; i++) {
            outAdj[i] = new HashMap<>();
            inAdj[i] = new HashMap<>();
        }
    }

    // ==================== Construction ====================

    public static ContractionHierarchies preprocess(CSRGraph g, boolean verbose) {
        long t0 = System.nanoTime();
        int n = g.numNodes();
        ContractionHierarchies ch = new ContractionHierarchies(n);

        // Remplir le graphe dynamique
        for (int u = 0; u < n; u++) {
            int start = g.neighborStart(u);
            int end = g.neighborEnd(u);
            int[] targets = g.getTargets();
            double[] weights = g.getWeights();
            for (int i = start; i < end; i++) {
                ch.addEdge(u, targets[i], weights[i]);
            }
        }

        if (verbose) System.out.printf("CH Prétraitement : %,d nœuds, %,d arêtes%n", n, g.numEdges());

        // Priorités initiales
        if (verbose) System.out.println("  Calcul des priorités initiales...");
        PriorityQueue<long[]> pq = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
        for (int v = 0; v < n; v++) {
            int ed = ch.edgeDifference(v);
            pq.add(new long[]{ed, v});
        }

        // Contraction
        if (verbose) System.out.println("  Contraction en cours...");
        int order = 0;
        int reportInterval = Math.max(1, n / 10);

        while (!pq.isEmpty()) {
            long[] top = pq.poll();
            int v = (int) top[1];

            if (ch.contracted[v]) continue;

            // Lazy update
            int newEd = ch.edgeDifference(v);
            if (newEd > top[0] && !pq.isEmpty()) {
                pq.add(new long[]{newEd, v});
                continue;
            }

            // Contracter v
            List<int[]> shortcuts = ch.computeShortcuts(v);
            for (int[] sc : shortcuts) {
                ch.addEdge(sc[0], sc[1], Double.longBitsToDouble(
                    ((long) sc[2] << 32) | (sc[3] & 0xFFFFFFFFL)));
                ch.shortcutMid.put((long) sc[0] * n + sc[1], v);
                ch.numShortcuts++;
            }

            ch.contracted[v] = true;
            ch.rank[v] = order++;

            if (verbose && order % reportInterval == 0) {
                double elapsed = (System.nanoTime() - t0) / 1e9;
                System.out.printf("    %,d/%,d (%d%%) — %,d raccourcis — %.1fs%n",
                                  order, n, order * 100 / n, ch.numShortcuts, elapsed);
            }
        }

        // Construire le graphe augmenté (forward/backward par rang)
        ch.buildAugmentedGraph();

        ch.preprocessTimeS = (System.nanoTime() - t0) / 1e9;
        if (verbose) {
            System.out.printf("  Terminé en %.1fs, %,d raccourcis%n",
                              ch.preprocessTimeS, ch.numShortcuts);
        }
        return ch;
    }

    // ==================== Getters ====================

    public int getN() { return n; }
    public int[] getRank() { return rank; }
    public Map<Long, Integer> getShortcutMid() { return shortcutMid; }
    public int getNumShortcuts() { return numShortcuts; }
    public double getPreprocessTimeS() { return preprocessTimeS; }
    public List<int[]>[] getFwdAdj() { return fwdAdj; }
    public List<int[]>[] getBwdAdj() { return bwdAdj; }

    // ==================== Méthodes internes ====================

    private void addEdge(int u, int v, double w) {
        Double existing = outAdj[u].get(v);
        if (existing == null || w < existing) {
            outAdj[u].put(v, w);
            inAdj[v].put(u, w);
        }
    }

    private List<int[]> activeOutNeighbors(int u) {
        List<int[]> result = new ArrayList<>();
        for (Map.Entry<Integer, Double> e : outAdj[u].entrySet()) {
            if (!contracted[e.getKey()]) {
                long bits = Double.doubleToLongBits(e.getValue());
                result.add(new int[]{e.getKey(), (int)(bits >>> 32), (int) bits});
            }
        }
        return result;
    }

    private List<int[]> activeInNeighbors(int v) {
        List<int[]> result = new ArrayList<>();
        for (Map.Entry<Integer, Double> e : inAdj[v].entrySet()) {
            if (!contracted[e.getKey()]) {
                long bits = Double.doubleToLongBits(e.getValue());
                result.add(new int[]{e.getKey(), (int)(bits >>> 32), (int) bits});
            }
        }
        return result;
    }

    private static double decodeWeight(int[] entry) {
        return Double.longBitsToDouble(((long) entry[1] << 32) | (entry[2] & 0xFFFFFFFFL));
    }

    private int edgeDifference(int v) {
        List<int[]> shortcuts = computeShortcuts(v);
        int inDeg = activeInNeighbors(v).size();
        int outDeg = activeOutNeighbors(v).size();
        return shortcuts.size() - (inDeg + outDeg);
    }

    private List<int[]> computeShortcuts(int v) {
        List<int[]> inNbrs = activeInNeighbors(v);
        List<int[]> outNbrs = activeOutNeighbors(v);
        List<int[]> shortcuts = new ArrayList<>();

        if (inNbrs.isEmpty() || outNbrs.isEmpty()) return shortcuts;

        Set<Integer> outSet = new HashSet<>();
        for (int[] o : outNbrs) outSet.add(o[0]);

        for (int[] inE : inNbrs) {
            int u = inE[0];
            double wUV = decodeWeight(inE);

            double maxDist = 0;
            for (int[] outE : outNbrs) maxDist = Math.max(maxDist, wUV + decodeWeight(outE));

            Map<Integer, Double> localDist = localDijkstra(u, outSet, maxDist, v, 5);

            for (int[] outE : outNbrs) {
                int w = outE[0];
                if (w == u) continue;
                double shortcutW = wUV + decodeWeight(outE);
                double existing = localDist.getOrDefault(w, Double.MAX_VALUE);
                if (shortcutW < existing + 1e-10) {
                    long bits = Double.doubleToLongBits(shortcutW);
                    shortcuts.add(new int[]{u, w, (int)(bits >>> 32), (int) bits});
                }
            }
        }
        return shortcuts;
    }

    private Map<Integer, Double> localDijkstra(int source, Set<Integer> targets,
                                                double maxDist, int ignore, int maxHops) {
        Map<Integer, Double> dist = new HashMap<>();
        dist.put(source, 0.0);
        PriorityQueue<double[]> pq = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        pq.add(new double[]{0.0, source, 0});
        Map<Integer, Double> found = new HashMap<>();
        Set<Integer> remaining = new HashSet<>(targets);
        remaining.remove(source);

        while (!pq.isEmpty() && !remaining.isEmpty()) {
            double[] top = pq.poll();
            double du = top[0];
            int u = (int) top[1];
            int hops = (int) top[2];

            if (du > dist.getOrDefault(u, Double.MAX_VALUE)) continue;
            if (du > maxDist) break;

            if (remaining.contains(u)) {
                found.put(u, du);
                remaining.remove(u);
                if (remaining.isEmpty()) break;
            }

            if (hops >= maxHops) continue;

            for (Map.Entry<Integer, Double> e : outAdj[u].entrySet()) {
                int vv = e.getKey();
                if (vv == ignore || contracted[vv]) continue;
                double nd = du + e.getValue();
                if (nd <= maxDist && nd < dist.getOrDefault(vv, Double.MAX_VALUE)) {
                    dist.put(vv, nd);
                    pq.add(new double[]{nd, vv, hops + 1});
                }
            }
        }
        return found;
    }

    @SuppressWarnings("unchecked")
    private void buildAugmentedGraph() {
        fwdAdj = new List[n];
        bwdAdj = new List[n];
        for (int i = 0; i < n; i++) {
            fwdAdj[i] = new ArrayList<>();
            bwdAdj[i] = new ArrayList<>();
        }

        for (int u = 0; u < n; u++) {
            for (Map.Entry<Integer, Double> e : outAdj[u].entrySet()) {
                int v = e.getKey();
                double w = e.getValue();
                long bits = Double.doubleToLongBits(w);
                int hi = (int)(bits >>> 32);
                int lo = (int) bits;
                if (rank[v] > rank[u]) {
                    fwdAdj[u].add(new int[]{v, hi, lo});
                }
                if (rank[u] > rank[v]) {
                    bwdAdj[v].add(new int[]{u, hi, lo});
                }
            }
        }
    }
}
