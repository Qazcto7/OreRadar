package com.oreradar;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Persistent client-side configuration stored in {@code config/oreradar.json}.
 */
public final class OreRadarConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(OreRadarClient.MOD_ID);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String CONFIG_FILE_NAME = "oreradar.json";

    public static final int DEFAULT_SCAN_RADIUS = 20;

    private static volatile OreRadarConfig instance = new OreRadarConfig();

    private int defaultRadius = DEFAULT_SCAN_RADIUS;
    private boolean includeRawBlocks = true;
    private boolean includeModdedOres = true;
    private boolean showDirection = true;
    private boolean fullHeightScan = false;

    public OreRadarConfig() {}

    public OreRadarConfig(int defaultRadius, boolean includeRawBlocks, boolean includeModdedOres, boolean showDirection) {
        this(defaultRadius, includeRawBlocks, includeModdedOres, showDirection, false);
    }

    public OreRadarConfig(
            int defaultRadius,
            boolean includeRawBlocks,
            boolean includeModdedOres,
            boolean showDirection,
            boolean fullHeightScan
    ) {
        this.defaultRadius = clampRadius(defaultRadius);
        this.includeRawBlocks = includeRawBlocks;
        this.includeModdedOres = includeModdedOres;
        this.showDirection = showDirection;
        this.fullHeightScan = fullHeightScan;
    }

    public static OreRadarConfig get() {
        return instance;
    }

    public static OreRadarConfig resetDefault() {
        OreRadarConfig defaults = new OreRadarConfig();
        instance = defaults;
        OreType.clearCache();
        saveDefault();
        return defaults;
    }

    public static Path defaultPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);
    }

    public static OreRadarConfig loadDefault() {
        OreRadarConfig loaded = load(defaultPath());
        instance = loaded;
        OreType.clearCache();
        return loaded;
    }

    public static void saveDefault() {
        save(instance, defaultPath());
    }

    public static OreRadarConfig load(Path path) {
        if (path == null) {
            return new OreRadarConfig();
        }
        if (!Files.exists(path)) {
            OreRadarConfig defaults = new OreRadarConfig();
            save(defaults, path);
            return defaults;
        }

        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            OreRadarConfig parsed = GSON.fromJson(reader, OreRadarConfig.class);
            if (parsed == null) {
                LOGGER.warn("OreRadar config at {} was empty; using defaults.", path);
                return new OreRadarConfig();
            }
            return parsed.sanitized();
        } catch (IOException | JsonParseException e) {
            LOGGER.warn("Failed to read OreRadar config at {} ({}); using defaults.", path, e.getMessage());
            return new OreRadarConfig();
        }
    }

    public static void save(OreRadarConfig config, Path path) {
        if (path == null) {
            return;
        }
        OreRadarConfig safeConfig = (config != null) ? config.sanitized() : new OreRadarConfig();
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(safeConfig, writer);
            }
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to save OreRadar config to {}: {}", path, e.getMessage());
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
        }
    }

    public static int clampRadius(int radius) {
        return Math.clamp(radius, OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS);
    }

    public OreRadarConfig sanitized() {
        this.defaultRadius = clampRadius(this.defaultRadius);
        return this;
    }

    public int getDefaultRadius() {
        return defaultRadius;
    }

    public void setDefaultRadius(int defaultRadius) {
        this.defaultRadius = clampRadius(defaultRadius);
    }

    public boolean isIncludeRawBlocks() {
        return includeRawBlocks;
    }

    public void setIncludeRawBlocks(boolean includeRawBlocks) {
        this.includeRawBlocks = includeRawBlocks;
        OreType.clearCache();
    }

    public boolean isIncludeModdedOres() {
        return includeModdedOres;
    }

    public void setIncludeModdedOres(boolean includeModdedOres) {
        this.includeModdedOres = includeModdedOres;
        OreType.clearCache();
    }

    public boolean isShowDirection() {
        return showDirection;
    }

    public void setShowDirection(boolean showDirection) {
        this.showDirection = showDirection;
    }

    public boolean isFullHeightScan() {
        return fullHeightScan;
    }

    public void setFullHeightScan(boolean fullHeightScan) {
        this.fullHeightScan = fullHeightScan;
    }
}
