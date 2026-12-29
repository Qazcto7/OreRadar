package com.oreradar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Tracks the count and closest {@code K} positions of a detected ore with zero heap allocations
 * during scanning by storing packed {@link BlockPos} longs and squared distances in primitive arrays.
 */
public final class OreDetectionResult {
    public static final int MAX_DETAILED_ENTRIES = 5;
    public static final int MAX_FILTERED_DETAILED_ENTRIES = 10;

    public record Entry(BlockPos pos, double distance) {}

    private final OreType oreType;
    private final Component displayName;
    private final int maxEntries;
    private final long[] packedPositions;
    private final double[] distancesSq;
    private int entryCount = 0;
    private int count = 0;

    public OreDetectionResult(OreType oreType, Component displayName, boolean detailed) {
        this(oreType, displayName, detailed ? MAX_DETAILED_ENTRIES : 1);
    }

    public OreDetectionResult(OreType oreType, Component displayName, int maxEntries) {
        this.oreType = oreType;
        this.displayName = displayName;
        this.maxEntries = Math.max(1, maxEntries);
        this.packedPositions = new long[this.maxEntries];
        this.distancesSq = new double[this.maxEntries];
    }

    /**
     * Records an ore block hit without allocating any objects or computing {@link Math#sqrt(double)}.
     */
    public void addBlock(int x, int y, int z, double distSq) {
        count++;

        if (entryCount == maxEntries && distSq >= distancesSq[maxEntries - 1]) {
            return;
        }

        int insertAt = entryCount < maxEntries ? entryCount++ : maxEntries - 1;
        while (insertAt > 0 && distSq < distancesSq[insertAt - 1]) {
            distancesSq[insertAt] = distancesSq[insertAt - 1];
            packedPositions[insertAt] = packedPositions[insertAt - 1];
            insertAt--;
        }
        distancesSq[insertAt] = distSq;
        packedPositions[insertAt] = BlockPos.asLong(x, y, z);
    }

    public OreType getOreType() {
        return oreType;
    }

    public Component getDisplayName() {
        return displayName;
    }

    public int getCount() {
        return count;
    }

    public BlockPos getClosestPos() {
        return entryCount == 0 ? null : BlockPos.of(packedPositions[0]);
    }

    public double getMinDistanceSq() {
        return entryCount == 0 ? Double.POSITIVE_INFINITY : distancesSq[0];
    }

    public double getMinDistance() {
        return entryCount == 0 ? Double.POSITIVE_INFINITY : Math.sqrt(distancesSq[0]);
    }

    public List<Entry> getClosestEntries() {
        if (entryCount == 0) {
            return List.of();
        }
        Entry[] entries = new Entry[entryCount];
        for (int i = 0; i < entryCount; i++) {
            entries[i] = new Entry(BlockPos.of(packedPositions[i]), Math.sqrt(distancesSq[i]));
        }
        return List.of(entries);
    }
}
