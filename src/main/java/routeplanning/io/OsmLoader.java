package routeplanning.io;

import routeplanning.graph.CSRGraph;
import routeplanning.graph.Haversine;

import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import java.io.*;
import java.util.*;

/**
 * Charge un graphe routier depuis un fichier .osm (OpenStreetMap XML).
 *
 * Télécharger un fichier .osm :
 *   1. Aller sur https://www.openstreetmap.org/export
 *   2. Sélectionner une zone (petit quartier recommandé)
 *   3. Cliquer "Exporter" → télécharger le fichier .osm
 *
 *   Ou via Overpass API :
 *   https://overpass-api.de/api/map?bbox=4.82,45.74,4.88,45.78
 *   (Lyon 2e arrondissement environ)
 *
 * Le parser extrait les routes (highway=*) et construit un graphe orienté
 * pondéré par la distance en mètres. Les routes sans "oneway=yes" sont
 * bidirectionnelles.
 */
public class OsmLoader {

    // Types de routes à inclure (les plus courants)
    private static final Set<String> HIGHWAY_TYPES = new HashSet<>(Arrays.asList(
        "motorway", "trunk", "primary", "secondary", "tertiary",
        "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link",
        "residential", "living_street", "unclassified", "service", "road"
    ));

    public static CSRGraph load(String osmPath) throws Exception {
        System.out.printf("Chargement du fichier OSM : %s%n", osmPath);
        long t0 = System.nanoTime();

        // Phase 1 : parser le XML pour extraire nœuds et ways
        OsmData data = parseOsm(osmPath);
        System.out.printf("  Nœuds OSM : %,d, Ways : %,d%n", data.nodes.size(), data.ways.size());

        // Phase 2 : ne garder que les nœuds utilisés par des ways
        Set<Long> usedNodes = new HashSet<>();
        for (OsmWay way : data.ways) {
            usedNodes.addAll(way.nodeRefs);
        }
        data.nodes.keySet().retainAll(usedNodes);
        System.out.printf("  Nœuds utilisés : %,d%n", data.nodes.size());

        // Phase 3 : re-indexer les nœuds 0..n-1
        Map<Long, Integer> nodeIndex = new HashMap<>();
        long[] osmIds = new long[data.nodes.size()];
        double[] lat = new double[data.nodes.size()];
        double[] lon = new double[data.nodes.size()];
        int idx = 0;
        for (Map.Entry<Long, double[]> e : data.nodes.entrySet()) {
            nodeIndex.put(e.getKey(), idx);
            osmIds[idx] = e.getKey();
            lat[idx] = e.getValue()[0];
            lon[idx] = e.getValue()[1];
            idx++;
        }
        int n = idx;

        // Phase 4 : construire les arêtes
        // Garder le poids minimal par paire (u, v)
        Map<Long, Double> edgeMap = new HashMap<>(); // clé = u*n+v

        for (OsmWay way : data.ways) {
            boolean oneway = way.oneway;
            List<Long> refs = way.nodeRefs;

            for (int i = 0; i < refs.size() - 1; i++) {
                Integer uIdx = nodeIndex.get(refs.get(i));
                Integer vIdx = nodeIndex.get(refs.get(i + 1));
                if (uIdx == null || vIdx == null) continue;

                double d = Haversine.distance(lat[uIdx], lon[uIdx], lat[vIdx], lon[vIdx]);
                d = Math.max(d, 0.1); // éviter les distances nulles

                // Forward
                long key = (long) uIdx * n + vIdx;
                edgeMap.merge(key, d, Math::min);

                // Backward (sauf sens unique)
                if (!oneway) {
                    long revKey = (long) vIdx * n + uIdx;
                    edgeMap.merge(revKey, d, Math::min);
                }
            }
        }

        System.out.printf("  Arêtes (après déduplication) : %,d%n", edgeMap.size());

        // Phase 5 : construire CSR
        int m = edgeMap.size();
        int[][] edges = new int[m][2];
        double[] weights = new double[m];
        int ei = 0;
        for (Map.Entry<Long, Double> e : edgeMap.entrySet()) {
            edges[ei][0] = (int)(e.getKey() / n);
            edges[ei][1] = (int)(e.getKey() % n);
            weights[ei] = e.getValue();
            ei++;
        }

        // Trier par source
        Integer[] order = new Integer[m];
        for (int i = 0; i < m; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> {
            int cmp = Integer.compare(edges[a][0], edges[b][0]);
            return cmp != 0 ? cmp : Integer.compare(edges[a][1], edges[b][1]);
        });

        int[] targets = new int[m];
        double[] sortedW = new double[m];
        int[] offsets = new int[n + 1];
        for (int i = 0; i < m; i++) {
            targets[i] = edges[order[i]][1];
            sortedW[i] = weights[order[i]];
            offsets[edges[order[i]][0] + 1]++;
        }
        for (int v = 0; v < n; v++) offsets[v + 1] += offsets[v];

        // Phase 6 : garder la plus grande composante connexe
        CSRGraph full = new CSRGraph(offsets, targets, sortedW, lat, lon);
        CSRGraph graph = largestSCC(full);

        double elapsed = (System.nanoTime() - t0) / 1e9;
        System.out.printf("  Graphe final (plus grande composante connexe) :%n");
        graph.printStats();
        System.out.printf("  Chargé en %.2fs%n", elapsed);

        return graph;
    }

    // ==================== Parser XML ====================

    private static OsmData parseOsm(String path) throws Exception {
        OsmData data = new OsmData();
        SAXParserFactory factory = SAXParserFactory.newInstance();
        SAXParser parser = factory.newSAXParser();

        parser.parse(new File(path), new DefaultHandler() {
            long currentWayId = -1;
            List<Long> currentRefs = null;
            boolean currentOneway = false;
            String currentHighway = null;

            @Override
            public void startElement(String uri, String localName, String qName, Attributes attrs) {
                if (qName.equals("node")) {
                    long id = Long.parseLong(attrs.getValue("id"));
                    double lat = Double.parseDouble(attrs.getValue("lat"));
                    double lon = Double.parseDouble(attrs.getValue("lon"));
                    data.nodes.put(id, new double[]{lat, lon});
                } else if (qName.equals("way")) {
                    currentWayId = Long.parseLong(attrs.getValue("id"));
                    currentRefs = new ArrayList<>();
                    currentOneway = false;
                    currentHighway = null;
                } else if (qName.equals("nd") && currentRefs != null) {
                    currentRefs.add(Long.parseLong(attrs.getValue("ref")));
                } else if (qName.equals("tag") && currentRefs != null) {
                    String k = attrs.getValue("k");
                    String v = attrs.getValue("v");
                    if ("highway".equals(k)) currentHighway = v;
                    if ("oneway".equals(k) && "yes".equals(v)) currentOneway = true;
                }
            }

            @Override
            public void endElement(String uri, String localName, String qName) {
                if (qName.equals("way") && currentRefs != null) {
                    if (currentHighway != null && HIGHWAY_TYPES.contains(currentHighway)
                        && currentRefs.size() >= 2) {
                        data.ways.add(new OsmWay(currentWayId, currentRefs, currentOneway, currentHighway));
                    }
                    currentRefs = null;
                }
            }
        });

        return data;
    }

    // ==================== Plus grande composante connexe ====================

    private static CSRGraph largestSCC(CSRGraph g) {
        int n = g.numNodes();
        // BFS pour trouver composantes connexes (non-orienté pour simplifier)
        int[] component = new int[n];
        Arrays.fill(component, -1);
        int numComponents = 0;
        int[] compSize = new int[n];

        CSRGraph rev = g.reversed();

        for (int start = 0; start < n; start++) {
            if (component[start] >= 0) continue;
            int comp = numComponents++;
            Queue<Integer> queue = new ArrayDeque<>();
            queue.add(start);
            component[start] = comp;
            while (!queue.isEmpty()) {
                int u = queue.poll();
                compSize[comp]++;
                // Forward neighbors
                for (int i = g.neighborStart(u); i < g.neighborEnd(u); i++) {
                    int v = g.getTargets()[i];
                    if (component[v] < 0) { component[v] = comp; queue.add(v); }
                }
                // Backward neighbors (treat as undirected)
                for (int i = rev.neighborStart(u); i < rev.neighborEnd(u); i++) {
                    int v = rev.getTargets()[i];
                    if (component[v] < 0) { component[v] = comp; queue.add(v); }
                }
            }
        }

        // Trouver la plus grande composante
        int bestComp = 0;
        for (int c = 1; c < numComponents; c++) {
            if (compSize[c] > compSize[bestComp]) bestComp = c;
        }

        if (compSize[bestComp] == n) return g; // déjà connexe

        // Extraire la sous-composante
        int[] newIndex = new int[n];
        Arrays.fill(newIndex, -1);
        int newN = 0;
        for (int v = 0; v < n; v++) {
            if (component[v] == bestComp) newIndex[v] = newN++;
        }

        // Re-construire CSR pour la composante
        List<int[]> edges = new ArrayList<>(); // [newSrc, newTgt, weightHi, weightLo]
        for (int u = 0; u < n; u++) {
            if (newIndex[u] < 0) continue;
            for (int i = g.neighborStart(u); i < g.neighborEnd(u); i++) {
                int v = g.getTargets()[i];
                if (newIndex[v] < 0) continue;
                long bits = Double.doubleToLongBits(g.getWeights()[i]);
                edges.add(new int[]{newIndex[u], newIndex[v], (int)(bits>>>32), (int)bits});
            }
        }

        edges.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));

        int[] newOffsets = new int[newN + 1];
        int[] newTargets = new int[edges.size()];
        double[] newWeights = new double[edges.size()];
        double[] newLat = new double[newN];
        double[] newLon = new double[newN];

        for (int v = 0; v < n; v++) {
            if (newIndex[v] >= 0) {
                newLat[newIndex[v]] = g.getLat()[v];
                newLon[newIndex[v]] = g.getLon()[v];
            }
        }

        for (int i = 0; i < edges.size(); i++) {
            int[] e = edges.get(i);
            newTargets[i] = e[1];
            newWeights[i] = Double.longBitsToDouble(((long)e[2]<<32)|(e[3]&0xFFFFFFFFL));
            newOffsets[e[0] + 1]++;
        }
        for (int v = 0; v < newN; v++) newOffsets[v+1] += newOffsets[v];

        System.out.printf("  Composante connexe : %,d/%,d nœuds gardés%n", newN, n);
        return new CSRGraph(newOffsets, newTargets, newWeights, newLat, newLon);
    }

    // ==================== Data classes ====================

    private static class OsmData {
        Map<Long, double[]> nodes = new LinkedHashMap<>();
        List<OsmWay> ways = new ArrayList<>();
    }

    private static class OsmWay {
        long id;
        List<Long> nodeRefs;
        boolean oneway;
        String highway;

        OsmWay(long id, List<Long> refs, boolean oneway, String highway) {
            this.id = id;
            this.nodeRefs = refs;
            this.oneway = oneway;
            this.highway = highway;
        }
    }
}
