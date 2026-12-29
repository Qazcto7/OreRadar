package com.oreradar;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class OreRadarConfigTest {

    @Test
    void createsDefaultConfigWhenMissing(@TempDir Path tempDir) {
        Path configPath = tempDir.resolve("oreradar.json");
        assertFalse(Files.exists(configPath));

        OreRadarConfig loaded = OreRadarConfig.load(configPath);

        assertTrue(Files.exists(configPath));
        assertEquals(OreRadarConfig.DEFAULT_SCAN_RADIUS, loaded.getDefaultRadius());
        assertTrue(loaded.isIncludeRawBlocks());
        assertTrue(loaded.isIncludeModdedOres());
        assertTrue(loaded.isShowDirection());
    }

    @Test
    void persistsAndReloadsCustomSettings(@TempDir Path tempDir) {
        Path configPath = tempDir.resolve("nested/oreradar.json");
        OreRadarConfig saved = new OreRadarConfig(42, false, false, false);
        OreRadarConfig.save(saved, configPath);

        OreRadarConfig reloaded = OreRadarConfig.load(configPath);

        assertEquals(42, reloaded.getDefaultRadius());
        assertFalse(reloaded.isIncludeRawBlocks());
        assertFalse(reloaded.isIncludeModdedOres());
        assertFalse(reloaded.isShowDirection());
    }

    @Test
    void clampsOutOfRangeRadiusOnLoadAndSetter(@TempDir Path tempDir) throws Exception {
        Path configPath = tempDir.resolve("oreradar.json");
        Files.writeString(configPath, "{\"defaultRadius\": 9999, \"includeRawBlocks\": false}", StandardCharsets.UTF_8);

        OreRadarConfig loaded = OreRadarConfig.load(configPath);
        assertEquals(OreScanner.MAX_RADIUS, loaded.getDefaultRadius());
        assertFalse(loaded.isIncludeRawBlocks());

        loaded.setDefaultRadius(-10);
        assertEquals(OreScanner.MIN_RADIUS, loaded.getDefaultRadius());
    }

    @Test
    void recoversGracefullyFromCorruptedJsonAndNullPaths(@TempDir Path tempDir) throws Exception {
        Path configPath = tempDir.resolve("oreradar.json");
        Files.writeString(configPath, "{ invalid json !!!", StandardCharsets.UTF_8);

        OreRadarConfig loaded = OreRadarConfig.load(configPath);
        assertEquals(OreRadarConfig.DEFAULT_SCAN_RADIUS, loaded.getDefaultRadius());
        assertTrue(loaded.isIncludeRawBlocks());
        assertFalse(loaded.isFullHeightScan());

        OreRadarConfig fromNull = OreRadarConfig.load(null);
        assertEquals(OreRadarConfig.DEFAULT_SCAN_RADIUS, fromNull.getDefaultRadius());
        assertDoesNotThrow(() -> OreRadarConfig.save(fromNull, null));
    }

    @Test
    void persistsFullHeightScanAndLoadsLegacyFourFieldConfig(@TempDir Path tempDir) throws Exception {
        // Legacy 4-field JSON without fullHeightScan loads cleanly with fullHeightScan = false
        Path legacyPath = tempDir.resolve("legacy.json");
        Files.writeString(
                legacyPath,
                "{\"defaultRadius\": 32, \"includeRawBlocks\": true, \"includeModdedOres\": false, \"showDirection\": true}",
                StandardCharsets.UTF_8
        );
        OreRadarConfig legacy = OreRadarConfig.load(legacyPath);
        assertEquals(32, legacy.getDefaultRadius());
        assertFalse(legacy.isIncludeModdedOres());
        assertFalse(legacy.isFullHeightScan());

        // 5-field config persists fullHeightScan = true and radius up to MAX_RADIUS (128)
        Path fullPath = tempDir.resolve("full.json");
        OreRadarConfig custom = new OreRadarConfig(128, true, true, true, true);
        OreRadarConfig.save(custom, fullPath);
        OreRadarConfig reloaded = OreRadarConfig.load(fullPath);
        assertEquals(128, reloaded.getDefaultRadius());
        assertTrue(reloaded.isFullHeightScan());
    }
}
