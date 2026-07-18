package com.ventourkids.integration.map4d;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Map4dClientTest {

    @Test
    void decodePolyline_decodesMap4dOverviewPolyline() {
        List<Map4dRouteResponse.Coordinate> path = Map4dClient.decodePolyline("yzw`Ae}fjSAP]`@");

        assertEquals(3, path.size());
        assertEquals(10.77693D, path.get(0).latitude(), 0.00001D);
        assertEquals(106.70051D, path.get(0).longitude(), 0.00001D);
    }
}
