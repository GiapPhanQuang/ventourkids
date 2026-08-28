package com.ventourkids.common.util;

/**
 * Great-circle distance helpers for duplicate detection and proximity checks.
 */
public final class GeoDistanceUtil {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private GeoDistanceUtil() {
    }

    /** Haversine distance in meters between two WGS-84 coordinates. */
    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                        * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(a));
    }

    /**
     * Approximate lat/lng delta for a coarse bounding-box pre-filter before haversine.
     * ~111 km per degree latitude at the equator — sufficient for duplicate scans.
     */
    public static double nearDegrees(double radiusMeters) {
        return radiusMeters / 111_000.0;
    }
}
