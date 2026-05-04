package routeplanning.algos;

import routeplanning.graph.CSRGraph;
import routeplanning.preprocessing.Landmarks;
import java.util.function.IntToDoubleFunction;

/**
 * ALT — A* + Landmarks + Triangle inequality.
 * Construit une heuristique basée sur les landmarks et la passe à A*.
 */
public class ALT {

    /** Crée l'heuristique ALT pour un target donné. */
    public static IntToDoubleFunction makeHeuristic(Landmarks lmData, int target) {
        int k = lmData.numLandmarks();
        float[][] distFrom = lmData.getDistFrom();
        float[][] distTo = lmData.getDistTo();

        // Pré-extraire les termes constants pour ce target
        float[] dFromT = new float[k]; // d(ℓ, t)
        float[] dToT = new float[k];   // d(t, ℓ)
        for (int l = 0; l < k; l++) {
            dFromT[l] = distFrom[l][target];
            dToT[l] = distTo[l][target];
        }

        return v -> {
            double best = 0;
            for (int l = 0; l < k; l++) {
                double fwd = dFromT[l] - distFrom[l][v]; // d(ℓ,t) - d(ℓ,v)
                double bwd = distTo[l][v] - dToT[l];     // d(v,ℓ) - d(t,ℓ)
                double val = Math.max(fwd, bwd);
                if (val > best) best = val;
            }
            return Math.max(best, 0.0);
        };
    }

    public static SearchResult query(CSRGraph g, int source, int target,
                                      Landmarks lmData, boolean returnPath) {
        IntToDoubleFunction h = makeHeuristic(lmData, target);
        SearchResult r = AStar.query(g, source, target, h, returnPath);
        return r;
    }

    public static SearchResult query(CSRGraph g, int source, int target, Landmarks lmData) {
        return query(g, source, target, lmData, false);
    }
}
