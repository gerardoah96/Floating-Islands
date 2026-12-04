package dev.floatingislands.core;

import java.util.Arrays;

/**
 * How uneven the land is under an island's footprint. A blank island only carries the land's own surface when the
 * land is gentle enough; on a cliff or a steep hillside it would come up as a floating cliff face, so it gets a
 * normal flat top instead.
 *
 * Two tests, both scaled to the island's size: the spread of the middle 80% of heights (a broad slope), and the
 * largest jump between neighbouring columns (a cliff edge or a ravine wall).
 */
public record Relief(int spread, int step, int allowedSpread, int allowedStep) {
    private static final int MIN_SPREAD = 4, MAX_SPREAD = 12, MAX_STEP = 4;

    public boolean gentle() {
        return spread <= allowedSpread && step <= allowedStep;
    }

    /** A short reason for the build summary when the land is too steep. */
    public String reason() {
        return spread > allowedSpread ? "the land rises about " + spread + " blocks across it" : "it has a drop of " + step + " blocks";
    }

    public static Relief of(IslandShape shape, Terrain terrain, int cx, int cz) {
        int columns = 0;
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                columns += shape.depthAt(dx, dz) > 0 ? 1 : 0;
            }
        }
        int[] heights = new int[columns];
        int n = 0, step = 0;
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                if (shape.depthAt(dx, dz) == 0) {
                    continue;
                }
                int h = terrain.height(cx + dx, cz + dz);
                heights[n++] = h;
                if (shape.depthAt(dx + 1, dz) > 0) {
                    step = Math.max(step, Math.abs(h - terrain.height(cx + dx + 1, cz + dz)));
                }
                if (shape.depthAt(dx, dz + 1) > 0) {
                    step = Math.max(step, Math.abs(h - terrain.height(cx + dx, cz + dz + 1)));
                }
            }
        }
        Arrays.sort(heights);
        int spread = n == 0 ? 0 : heights[(int) (0.9 * (n - 1))] - heights[(int) (0.1 * (n - 1))];
        int side = Math.min(shape.sizeX, shape.sizeZ);
        int allowedSpread = Limits.clamp((int) Math.round(0.12 * side), MIN_SPREAD, MAX_SPREAD);
        return new Relief(spread, step, allowedSpread, MAX_STEP);
    }
}
