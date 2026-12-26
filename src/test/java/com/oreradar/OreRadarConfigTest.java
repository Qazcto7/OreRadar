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
    void recoversGracefullyFromCorruptedJson(@TempDir Path tempDir) throws Exception {
        Path configPath = tempDir.resolve("oreradar.json");
        Files.writeString(configPath, "{ invalid json !!!", StandardCharsets.UTF_8);

        OreRadarConfig loaded = OreRadarConfig.load(configPath);
        assertEquals(OreRadarConfig.DEFAULT_SCAN_RADIUS, loaded.getDefaultRadius());
        assertTrue(loaded.isIncludeRawBlocks());
    }
}
