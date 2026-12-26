package com.oreradar;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OreDetectionResultTest {

    @Test
    void emptyResultReturnsSafeDefaults() {
        OreDetectionResult result = new OreDetectionResult(OreType.DIAMOND, null, true);

        assertEquals(0, result.getCount());
        assertNull(result.getClosestPos());
        assertEquals(Double.POSITIVE_INFINITY, result.getMinDistanceSq());
        assertEquals(Double.POSITIVE_INFINITY, result.getMinDistance());
        assertTrue(result.getClosestEntries().isEmpty());
    }

    @Test
    void detailedModeMaintainsTopFiveSortedWithNegativeCoordinates() {
        OreDetectionResult result = new OreDetectionResult(OreType.DIAMOND, null, true);

        double[] distances = {15.0, 3.5, 9.0, 3.5, 22.1, 1.2, 8.4, 100.0, 2.0};
        for (int i = 0; i < distances.length; i++) {
            int x = -1000 + i * 10;
            int y = -59 + i;
            int z = 500 - i * 3;
            result.addBlock(x, y, z, distances[i] * distances[i]);
        }

        assertEquals(9, result.getCount());
        assertEquals(1.2, result.getMinDistance(), 1e-9);
        assertEquals(new BlockPos(-950, -54, 485), result.getClosestPos());

        List<OreDetectionResult.Entry> entries = result.getClosestEntries();
        assertEquals(OreDetectionResult.MAX_DETAILED_ENTRIES, entries.size());

        double[] expected = {1.2, 2.0, 3.5, 3.5, 8.4};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], entries.get(i).distance(), 1e-9);
        }

        assertThrows(UnsupportedOperationException.class, entries::clear);
    }

    @Test
    void summaryModeTracksOnlyClosestWhileCountingAllHits() {
        OreDetectionResult result = new OreDetectionResult(OreType.COAL, null, false);

        result.addBlock(10, 20, 30, 100.0);
        result.addBlock(1, -40, -5, 4.0);
        result.addBlock(50, 60, 70, 2500.0);
        result.addBlock(2, -41, -6, 9.0);

        assertEquals(4, result.getCount());
        assertEquals(2.0, result.getMinDistance(), 1e-9);
        assertEquals(new BlockPos(1, -40, -5), result.getClosestPos());
        assertEquals(1, result.getClosestEntries().size());
    }

    @Test
    void oreTypeLookupByIdIsCaseInsensitiveAndComplete() {
        assertEquals(OreType.DIAMOND, OreType.byId("diamond"));
        assertEquals(OreType.DIAMOND, OreType.byId("DIAMOND"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("ancient_debris"));
        assertEquals(OreType.NETHER_QUARTZ, OreType.byId("quartz"));
        assertEquals(OreType.OTHER, OreType.byId("other"));
        assertNull(OreType.byId("nonexistent"));
        assertNull(OreType.byId(null));
        assertEquals(OreType.values().length, OreType.allIds().size());
    }
}
