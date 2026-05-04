package routeplanning.benchmark;

import java.util.Random;

/**
 * Génère des paires (source, target) reproductibles pour les benchmarks.
 */
public class QueryGenerator {

    /** Retourne un tableau [nQueries][2] de paires (source, target). */
    public static int[][] generate(int numNodes, int nQueries, long seed) {
        Random rng = new Random(seed);
        int[][] queries = new int[nQueries][2];
        int count = 0;
        while (count < nQueries) {
            int s = rng.nextInt(numNodes);
            int t = rng.nextInt(numNodes);
            if (s != t) {
                queries[count][0] = s;
                queries[count][1] = t;
                count++;
            }
        }
        return queries;
    }
}
