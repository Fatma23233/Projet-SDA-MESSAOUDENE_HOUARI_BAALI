package routeplanning.algos;

/**
 * Résultat d'une requête de plus court chemin.
 * Retourné par tous les algorithmes (Dijkstra, A*, ALT, CH).
 */
public class SearchResult {
    public final double distance;
    public final boolean found;
    public final int nodesExplored;
    public final int relaxations;
    public final double timeMs;
    public final int[] path; // null si non demandé

    public SearchResult(double distance, boolean found, int nodesExplored,
                        int relaxations, double timeMs, int[] path) {
        this.distance = distance;
        this.found = found;
        this.nodesExplored = nodesExplored;
        this.relaxations = relaxations;
        this.timeMs = timeMs;
        this.path = path;
    }

    @Override
    public String toString() {
        if (!found) return "SearchResult(no path)";
        return String.format("SearchResult(dist=%.1f, explored=%,d, relax=%,d, time=%.2fms)",
                             distance, nodesExplored, relaxations, timeMs);
    }
}
