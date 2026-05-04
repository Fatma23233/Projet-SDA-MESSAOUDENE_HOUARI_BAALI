package routeplanning.io;

import java.io.*;
import java.net.*;

/**
 * Télécharge un fichier .osm depuis l'API Overpass.
 *
 * Usage :
 *   java routeplanning.io.OsmDownloader "Lyon 2e" data/lyon2e.osm
 *
 * Ou avec bbox (lon_min, lat_min, lon_max, lat_max) :
 *   java routeplanning.io.OsmDownloader bbox 4.82,45.74,4.88,45.78 data/lyon2e.osm
 *
 * Zones prédéfinies :
 *   lyon2e     : Lyon 2e arrondissement
 *   marais     : Le Marais, Paris
 *   capitole   : Capitole, Toulouse
 *   vieuxlyon  : Vieux Lyon
 */
public class OsmDownloader {

    // Zones prédéfinies (bbox: lon_min, lat_min, lon_max, lat_max)
    private static final String[][] PRESETS = {
        {"lyon2e",    "4.825,45.748,4.845,45.765"},
        {"vieuxlyon", "4.824,45.758,4.834,45.768"},
        {"marais",    "2.349,48.852,2.365,48.863"},
        {"capitole",  "1.438,43.598,1.452,43.610"},
        {"bellecour", "4.828,45.753,4.840,45.762"},
    };

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("Usage :");
            System.out.println("  java routeplanning.io.OsmDownloader <zone> <output.osm>");
            System.out.println("  java routeplanning.io.OsmDownloader bbox <lon_min,lat_min,lon_max,lat_max> <output.osm>");
            System.out.println();
            System.out.println("Zones prédéfinies :");
            for (String[] p : PRESETS) System.out.printf("  %-12s → bbox=%s%n", p[0], p[1]);
            System.exit(1);
        }

        String bbox;
        String output;

        if (args[0].equalsIgnoreCase("bbox")) {
            bbox = args[1];
            output = args[2];
        } else {
            bbox = findPreset(args[0]);
            output = args[1];
        }

        String url = "https://overpass-api.de/api/map?bbox=" + bbox;
        System.out.printf("Téléchargement depuis Overpass API...%n  URL  : %s%n  Sortie: %s%n", url, output);

        new File(output).getParentFile().mkdirs();

        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestProperty("User-Agent", "RoutePlanning-M1-Project/1.0");
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(120000);

        int code = conn.getResponseCode();
        if (code != 200) {
            System.err.printf("Erreur HTTP %d%n", code);
            System.exit(1);
        }

        long total = 0;
        try (InputStream in = conn.getInputStream();
             FileOutputStream out = new FileOutputStream(output)) {
            byte[] buf = new byte[8192];
            int read;
            while ((read = in.read(buf)) != -1) {
                out.write(buf, 0, read);
                total += read;
                if (total % (100 * 1024) < 8192) {
                    System.out.printf("\r  Téléchargé : %,d Ko", total / 1024);
                }
            }
        }

        System.out.printf("%n  Terminé : %,d Ko%n", total / 1024);
        System.out.printf("%nPour lancer l'analyse :%n  java routeplanning.OsmAnalysis %s%n", output);
    }

    private static String findPreset(String name) {
        for (String[] p : PRESETS) {
            if (p[0].equalsIgnoreCase(name)) return p[1];
        }
        System.err.println("Zone inconnue : " + name);
        System.err.println("Zones disponibles :");
        for (String[] p : PRESETS) System.err.printf("  %s%n", p[0]);
        System.exit(1);
        return null;
    }
}
