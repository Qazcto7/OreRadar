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
    void oreTypeLookupByIdIsCaseInsensitiveAndSupportsNetheriteDebrisAliases() {
        assertEquals(OreType.DIAMOND, OreType.byId("diamond"));
        assertEquals(OreType.DIAMOND, OreType.byId("DIAMOND"));
        assertEquals(OreType.DIAMOND, OreType.byId("elmas"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("netherite_debris"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("ancient_debris"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("netherite"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("debris"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("netherite_scrap"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("kalinti"));
        assertEquals(OreType.ANCIENT_DEBRIS, OreType.byId("antik_kalinti"));
        assertEquals(1, OreType.ANCIENT_DEBRIS.getPriority());
        assertEquals(OreType.NETHER_QUARTZ, OreType.byId("quartz"));
        assertEquals(OreType.NETHER_QUARTZ, OreType.byId("nether_quartz"));
        assertEquals(OreType.LAPIS, OreType.byId("lapis_lazuli"));
        assertEquals(OreType.OTHER, OreType.byId("other"));
        assertNull(OreType.byId("nonexistent"));
        assertNull(OreType.byId("   "));
        assertNull(OreType.byId(null));
        assertEquals(OreType.COUNT, OreType.allIds().size());
        assertEquals("netherite_debris", OreType.allIds().getFirst());

        // Verify unique non-zero bit flags for every OreType
        int combinedBits = 0;
        for (OreType type : OreType.VALUES) {
            int bit = type.bit();
            assertNotEquals(0, bit);
            assertEquals(0, combinedBits & bit, "Duplicate bit for " + type);
            combinedBits |= bit;
        }
    }

    @Test
    void abbreviationAndTurkishDiacriticResolverHandlesExactPrefixAndAmbiguousInputs() {
        // Netherite Debris abbreviations & Turkish diacritics (must NOT collide with nether_quartz)
        for (String q : new String[] {
                "Netherite", "neth", "net", "nether", "deb", "debris", "netherite_debris",
                "ancient_debris", "ant", "antik", "kal", "kalinti", "kalıntı", "KALINTI", "scrap"
        }) {
            assertEquals(new OreType.MatchResult.Exact(OreType.ANCIENT_DEBRIS), OreType.resolve(q), "Query: " + q);
        }

        // Exact multi-word secondary aliases still resolve cleanly
        assertEquals(new OreType.MatchResult.Exact(OreType.NETHER_QUARTZ), OreType.resolve("nether_quartz"));
        assertEquals(new OreType.MatchResult.Exact(OreType.NETHER_QUARTZ), OreType.resolve("nether-quartz"));
        assertEquals(new OreType.MatchResult.Exact(OreType.GOLD), OreType.resolve("nether_gold"));

        // Abbreviations across every other ore (English + Turkish diacritics)
        assertEquals(new OreType.MatchResult.Exact(OreType.DIAMOND), OreType.resolve("dia"));
        assertEquals(new OreType.MatchResult.Exact(OreType.DIAMOND), OreType.resolve("elm"));
        assertEquals(new OreType.MatchResult.Exact(OreType.EMERALD), OreType.resolve("eme"));
        assertEquals(new OreType.MatchResult.Exact(OreType.EMERALD), OreType.resolve("zümrüt"));
        assertEquals(new OreType.MatchResult.Exact(OreType.EMERALD), OreType.resolve("zum"));
        assertEquals(new OreType.MatchResult.Exact(OreType.GOLD), OreType.resolve("gol"));
        assertEquals(new OreType.MatchResult.Exact(OreType.GOLD), OreType.resolve("altın"));
        assertEquals(new OreType.MatchResult.Exact(OreType.GOLD), OreType.resolve("alt"));
        assertEquals(new OreType.MatchResult.Exact(OreType.IRON), OreType.resolve("iro"));
        assertEquals(new OreType.MatchResult.Exact(OreType.IRON), OreType.resolve("dem"));
        assertEquals(new OreType.MatchResult.Exact(OreType.COPPER), OreType.resolve("cop"));
        assertEquals(new OreType.MatchResult.Exact(OreType.COPPER), OreType.resolve("bakır"));
        assertEquals(new OreType.MatchResult.Exact(OreType.COPPER), OreType.resolve("bak"));
        assertEquals(new OreType.MatchResult.Exact(OreType.REDSTONE), OreType.resolve("red"));
        assertEquals(new OreType.MatchResult.Exact(OreType.REDSTONE), OreType.resolve("kızıltaş"));
        assertEquals(new OreType.MatchResult.Exact(OreType.REDSTONE), OreType.resolve("kiz"));
        assertEquals(new OreType.MatchResult.Exact(OreType.LAPIS), OreType.resolve("lap"));
        assertEquals(new OreType.MatchResult.Exact(OreType.COAL), OreType.resolve("coa"));
        assertEquals(new OreType.MatchResult.Exact(OreType.COAL), OreType.resolve("kömür"));
        assertEquals(new OreType.MatchResult.Exact(OreType.COAL), OreType.resolve("kom"));
        assertEquals(new OreType.MatchResult.Exact(OreType.NETHER_QUARTZ), OreType.resolve("qua"));
        assertEquals(new OreType.MatchResult.Exact(OreType.NETHER_QUARTZ), OreType.resolve("kuv"));
        assertEquals(new OreType.MatchResult.Exact(OreType.OTHER), OreType.resolve("mod"));
        assertEquals(new OreType.MatchResult.Exact(OreType.OTHER), OreType.resolve("diğer"));

        // Ambiguous short prefixes report all matching candidates cleanly
        OreType.MatchResult ambigC = OreType.resolve("c");
        assertInstanceOf(OreType.MatchResult.Ambiguous.class, ambigC);
        List<OreType> cMatches = ((OreType.MatchResult.Ambiguous) ambigC).matches();
        assertTrue(cMatches.contains(OreType.COAL) && cMatches.contains(OreType.COPPER));
        assertNull(OreType.byId("c"));

        assertSame(OreType.MatchResult.None.INSTANCE, OreType.resolve("unobtanium"));
        assertSame(OreType.MatchResult.None.INSTANCE, OreType.resolve("   "));

        // Filtered detail mode tracks up to 10 closest entries
        OreDetectionResult topTen = new OreDetectionResult(OreType.ANCIENT_DEBRIS, null, OreDetectionResult.MAX_FILTERED_DETAILED_ENTRIES);
        for (int i = 1; i <= 15; i++) {
            topTen.addBlock(i, 15, 0, i * i);
        }
        assertEquals(15, topTen.getCount());
        assertEquals(10, topTen.getClosestEntries().size());
        assertEquals(1.0, topTen.getClosestEntries().getFirst().distance(), 1e-9);
        assertEquals(10.0, topTen.getClosestEntries().getLast().distance(), 1e-9);

        // Integer parser helper avoids exceptions on non-numeric ore names
        assertEquals(64, OreRadarClient.tryParseInt("64"));
        assertEquals(-5, OreRadarClient.tryParseInt("-5"));
        assertNull(OreRadarClient.tryParseInt("netherite"));
        assertNull(OreRadarClient.tryParseInt(""));
        assertNull(OreRadarClient.tryParseInt("999999999999"));
    }
}
