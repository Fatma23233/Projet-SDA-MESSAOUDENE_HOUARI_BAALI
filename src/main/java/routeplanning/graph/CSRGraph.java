package routeplanning.graph;

import java.io.*;
import java.util.Arrays;

/**
 * Graphe orienté pondéré en représentation CSR (Compressed Sparse Row).
 *
 * Structure mémoire compacte :
 *   offsets[v]..offsets[v+1] = plage d'indices dans targets/weights
 *   targets[offsets[v]..offsets[v+1]) = voisins sortants de v
 *   weights[offsets[v]..offsets[v+1]) = poids des arêtes
 *
 * Avantages vs HashMap<Integer, List<Edge>> :
 *   - ~10x moins de mémoire (pas d'overhead objets Java)
 *   - Excellente localité cache (tableaux contigus)
 *   - Accès O(1) aux voisins (pas de déréférencement)
 */
public class CSRGraph {

    private final int[] offsets;     // taille numNodes+1
    private final int[] targets;     // taille numEdges
    private final double[] weights;  // taille numEdges
    private final double[] lat;      // taille numNodes
    private final double[] lon;      // taille numNodes

    public CSRGraph(int[] offsets, int[] targets, double[] weights,
                    double[] lat, double[] lon) {
        this.offsets = offsets;
        this.targets = targets;
        this.weights = weights;
        this.lat = lat;
        this.lon = lon;
    }

    // ==================== Propriétés ====================

    public int numNodes() { return offsets.length - 1; }
    public int numEdges() { return targets.length; }
    public double[] getLat() { return lat; }
    public double[] getLon() { return lon; }
    public int[] getOffsets() { return offsets; }
    public int[] getTargets() { return targets; }
    public double[] getWeights() { return weights; }

    // ==================== Accès au graphe ====================

    public int outDegree(int v) {
        return offsets[v + 1] - offsets[v];
    }

    /** Index de début des voisins de v dans targets/weights. */
    public int neighborStart(int v) { return offsets[v]; }

    /** Index de fin (exclusif) des voisins de v. */
    public int neighborEnd(int v) { return offsets[v + 1]; }

    /** Poids de l'arête u→v, ou Double.MAX_VALUE si absente. */
    public double edgeWeight(int u, int v) {
        for (int i = offsets[u]; i < offsets[u + 1]; i++) {
            if (targets[i] == v) return weights[i];
        }
        return Double.MAX_VALUE;
    }

    // ==================== Graphe inversé ====================

    public CSRGraph reversed() {
        int n = numNodes();
        int m = numEdges();

        // Compter le degré entrant de chaque nœud
        int[] inDeg = new int[n];
        for (int i = 0; i < m; i++) {
            inDeg[targets[i]]++;
        }

        // Construire offsets du graphe inversé
        int[] revOffsets = new int[n + 1];
        for (int v = 0; v < n; v++) {
            revOffsets[v + 1] = revOffsets[v] + inDeg[v];
        }

        // Remplir targets et weights
        int[] revTargets = new int[m];
        double[] revWeights = new double[m];
        int[] pos = Arrays.copyOf(revOffsets, n); // curseurs

        for (int u = 0; u < n; u++) {
            for (int i = offsets[u]; i < offsets[u + 1]; i++) {
                int v = targets[i];
                double w = weights[i];
                int idx = pos[v]++;
                revTargets[idx] = u;
                revWeights[idx] = w;
            }
        }

        return new CSRGraph(revOffsets, revTargets, revWeights,
                            lat.clone(), lon.clone());
    }

    // ==================== Sérialisation binaire ====================

    public void save(String path) throws IOException {
        try (DataOutputStream out = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(path)))) {
            int n = numNodes();
            int m = numEdges();
            out.writeInt(n);
            out.writeInt(m);
            for (int v : offsets) out.writeInt(v);
            for (int t : targets) out.writeInt(t);
            for (double w : weights) out.writeDouble(w);
            for (double l : lat) out.writeDouble(l);
            for (double l : lon) out.writeDouble(l);
        }
    }

    public static CSRGraph load(String path) throws IOException {
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new FileInputStream(path)))) {
            int n = in.readInt();
            int m = in.readInt();
            int[] offsets = new int[n + 1];
            for (int i = 0; i <= n; i++) offsets[i] = in.readInt();
            int[] targets = new int[m];
            for (int i = 0; i < m; i++) targets[i] = in.readInt();
            double[] weights = new double[m];
            for (int i = 0; i < m; i++) weights[i] = in.readDouble();
            double[] lat = new double[n];
            for (int i = 0; i < n; i++) lat[i] = in.readDouble();
            double[] lon = new double[n];
            for (int i = 0; i < n; i++) lon[i] = in.readDouble();
            return new CSRGraph(offsets, targets, weights, lat, lon);
        }
    }

    // ==================== Stats ====================

    public void printStats() {
        int n = numNodes(), m = numEdges();
        double memMB = ((long)(n+1)*4 + (long)m*4 + (long)m*8 + (long)n*8*2) / (1024.0 * 1024.0);
        int maxDeg = 0;
        for (int v = 0; v < n; v++) maxDeg = Math.max(maxDeg, outDegree(v));
        double minW = Double.MAX_VALUE, maxW = 0, sumW = 0;
        for (double w : weights) { minW = Math.min(minW, w); maxW = Math.max(maxW, w); sumW += w; }
        System.out.printf("  Nœuds       : %,d%n", n);
        System.out.printf("  Arêtes      : %,d%n", m);
        System.out.printf("  Degré moy.  : %.2f%n", (double) m / n);
        System.out.printf("  Degré max   : %d%n", maxDeg);
        System.out.printf("  Poids       : [%.1f, %.1f], moy=%.1f%n", minW, maxW, sumW / m);
        System.out.printf("  Mémoire CSR : %.1f MB%n", memMB);
    }
}
