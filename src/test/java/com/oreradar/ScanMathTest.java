package com.oreradar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScanMathTest {

    @Test
    void tightSphericalBoundsMatchExactBlockCenters() {
        double[] origins = {-123.75, -1.0, -0.5, 0.0, 0.01, 0.49, 0.5, 0.51, 0.99, 42.3};
        double[] radii = {1.0, 2.5, 5.0, 20.0};

        for (double origin : origins) {
            for (double radius : radii) {
                int min = ScanMath.minBlockCoord(origin, radius);
                int max = ScanMath.maxBlockCoord(origin, radius);

                // Every integer block center strictly inside the sphere must fall within [min, max]
                for (int c = min - 3; c <= max + 3; c++) {
                    double dist = Math.abs((c + 0.5) - origin);
                    if (dist <= radius) {
                        assertTrue(c >= min && c <= max,
                                "Missed valid block " + c + " for origin=" + origin + ", radius=" + radius);
                    }
                }

                // Bounds should be tight: no extra blocks beyond 1-ULP epsilon
                assertTrue(Math.abs(((min - 1) + 0.5) - origin) > radius);
                assertTrue(Math.abs(((max + 1) + 0.5) - origin) > radius);
            }
        }
    }

    @Test
    void pointToSegmentSquaredDistanceHandlesAllRegions() {
        assertEquals(0.0, ScanMath.distSqPointToSegment(5.0, 0.0, 10.0), 1e-12);
        assertEquals(0.0, ScanMath.distSqPointToSegment(0.0, 0.0, 10.0), 1e-12);
        assertEquals(0.0, ScanMath.distSqPointToSegment(10.0, 0.0, 10.0), 1e-12);
        assertEquals(9.0, ScanMath.distSqPointToSegment(-3.0, 0.0, 10.0), 1e-12);
        assertEquals(16.0, ScanMath.distSqPointToSegment(14.0, 0.0, 10.0), 1e-12);
    }

    @Test
    void relativeDirectionCoversAllEightCompassSectorsAndVerticalOffsets() {
        double px = 0.5, py = 64.0, pz = 0.5;

        // Cardinal and diagonal directions on same level
        assertEquals("N", ScanMath.formatRelativeDirection(px, py, pz, 0, 64, -10));
        assertEquals("NE", ScanMath.formatRelativeDirection(px, py, pz, 10, 64, -10));
        assertEquals("E", ScanMath.formatRelativeDirection(px, py, pz, 10, 64, 0));
        assertEquals("SE", ScanMath.formatRelativeDirection(px, py, pz, 10, 64, 10));
        assertEquals("S", ScanMath.formatRelativeDirection(px, py, pz, 0, 64, 10));
        assertEquals("SW", ScanMath.formatRelativeDirection(px, py, pz, -10, 64, 10));
        assertEquals("W", ScanMath.formatRelativeDirection(px, py, pz, -10, 64, 0));
        assertEquals("NW", ScanMath.formatRelativeDirection(px, py, pz, -10, 64, -10));

        // Vertical + horizontal combined
        assertEquals("↑5 N", ScanMath.formatRelativeDirection(px, py, pz, 0, 69, -10));
        assertEquals("↓8 SW", ScanMath.formatRelativeDirection(px, py, pz, -10, 56, 10));

        // Directly above, below, and same block
        assertEquals("↑4", ScanMath.formatRelativeDirection(px, py, pz, 0, 68, 0));
        assertEquals("↓3", ScanMath.formatRelativeDirection(px, py, pz, 0, 61, 0));
        assertEquals("=", ScanMath.formatRelativeDirection(px, py, pz, 0, 64, 0));

        // Negative world coordinates (e.g. Deepslate diamond level Y = -59)
        assertEquals("↓5 E", ScanMath.formatRelativeDirection(-100.5, -54.0, -200.5, -90, -59, -201));
    }
}
