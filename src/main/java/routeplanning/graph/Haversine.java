package routeplanning.graph;

/**
 * Distance haversine entre deux points GPS (lat/lon en degrés).
 * Retourne la distance en mètres sur la surface de la Terre.
 */
public class Haversine {

    private static final double EARTH_RADIUS_M = 6_371_000.0;

    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                 + Math.cos(rLat1) * Math.cos(rLat2)
                 * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.asin(Math.sqrt(a));
        return EARTH_RADIUS_M * c;
    }
}
