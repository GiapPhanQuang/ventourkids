package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for {@link GeoMath} — mã TC: GEO (xem tracking_TDD_implementation_plan §B GeoMath).
 */
class GeoMathTest {

    private final GeoMath geoMath = new GeoMath();

    @Test
        // GEO-TC-001 — cùng một điểm → khoảng cách 0
    void sameHavePointIsZero() {
        assertEquals(0.0, geoMath.calculateDistanceMeters(21.0, 105.0, 21.0, 105.0), 0.001);
    }

    @Test
        // GEO-TC-002 — 1 độ vĩ tuyến ≈ 111.19 km (Haversine, bán kính 6371km)
    void oneDegreeLatitudeIsAboutHundredElevenKm() {
        double d = geoMath.calculateDistanceMeters(21.0, 105.0, 22.0, 105.0);
        assertEquals(111195.0, d, 500.0);
    }

    @Test
        // GEO-TC-003 — đối xứng: d(A,B) == d(B,A)
    void distanceIsSymmetric() {
        double ab = geoMath.calculateDistanceMeters(21.0, 105.0, 21.5, 105.8);
        double ba = geoMath.calculateDistanceMeters(21.5, 105.8, 21.0, 105.0);
        assertEquals(ab, ba, 0.001);
    }
}
