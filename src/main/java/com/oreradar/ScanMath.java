package com.oreradar;

/**
 * Pure spatial math helpers for spherical block scanning and relative direction formatting.
 * Kept free of Minecraft runtime state for direct unit testing.
 */
public final class ScanMath {
    private static final double BOUNDARY_EPSILON = 1.0e-9;
    private static final double HORIZONTAL_DEADZONE_SQ = 0.25;
    private static final String[] COMPASS_DIRECTIONS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private ScanMath() {}

    /**
     * Returns the smallest integer block coordinate {@code c} whose block center {@code c + 0.5}
     * is within {@code maxOffset} of {@code origin}.
     */
    public static int minBlockCoord(double origin, double maxOffset) {
        return (int) Math.ceil(origin - maxOffset - 0.5 - BOUNDARY_EPSILON);
    }

    /**
     * Returns the largest integer block coordinate {@code c} whose block center {@code c + 0.5}
     * is within {@code maxOffset} of {@code origin}.
     */
    public static int maxBlockCoord(double origin, double maxOffset) {
        return (int) Math.floor(origin + maxOffset - 0.5 + BOUNDARY_EPSILON);
    }

    /**
     * Computes the squared 1D distance from point {@code p} to the closed interval {@code [segMin, segMax]}.
     */
    public static double distSqPointToSegment(double p, double segMin, double segMax) {
        if (p < segMin) {
            double d = segMin - p;
            return d * d;
        }
        if (p > segMax) {
            double d = p - segMax;
            return d * d;
        }
        return 0.0;
    }

    /**
     * Formats a concise relative direction indicator from the player's position to a target block,
     * using Minecraft's standard axes ({@code -Z = N}, {@code +X = E}, {@code +Z = S}, {@code -X = W})
     * and vertical arrows ({@code ↑} / {@code ↓}) supported in Minecraft's default bitmap font.
     */
    public static String formatRelativeDirection(
            double px, double py, double pz,
            int targetX, int targetY, int targetZ
    ) {
        int playerBlockY = (int) Math.floor(py);
        int deltaY = targetY - playerBlockY;

        String vertical = deltaY > 0 ? "↑" + deltaY : (deltaY < 0 ? "↓" + (-deltaY) : "");

        double dx = (targetX + 0.5) - px;
        double dz = (targetZ + 0.5) - pz;
        double horizSq = dx * dx + dz * dz;

        if (horizSq < HORIZONTAL_DEADZONE_SQ) {
            return vertical.isEmpty() ? "=" : vertical;
        }

        double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        int sector = ((int) Math.floor((degrees + 360.0 + 22.5) / 45.0)) & 7;
        String compass = COMPASS_DIRECTIONS[sector];

        return vertical.isEmpty() ? compass : vertical + " " + compass;
    }
}
