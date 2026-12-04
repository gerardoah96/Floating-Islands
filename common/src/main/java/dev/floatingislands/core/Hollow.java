package dev.floatingislands.core;

/**
 * The hollow room inside a large island: a shell of rock all round, a 7-block roof, a floor that follows the underside,
 * and lanterns hanging on chains. Shared by the keep (whose stair goes down into it) and the world tree (whose roots
 * cross it).
 */
final class Hollow {
    private static final int ROOF = 7, LANTERNS = 8;

    private Hollow() {
    }

    /**
     * The layers below the top that a hollow takes in a column, as {from, to} (to not included), or null for none. The
     * same as {@link #carve} works out, so an island in open sky can leave that rock out instead of carving it.
     */
    static int[] layers(IslandShape shape, int dx, int dz, int centreFloor) {
        int d = shape.depthAt(dx, dz);
        if (d == 0 || shape.norm(dx, dz, -4) > 1) {
            return null;
        }
        int bottom = d - 5 - (int) Math.floor(8.0 * d / Math.max(1, shape.maxDepth));
        double r = Math.hypot(dx, dz);
        if (centreFloor > 0 && r <= 14) {
            bottom = centreFloor;
        } else if (centreFloor > 0 && r < 22) {
            double t = (r - 14) / 8;
            bottom = (int) Math.round(centreFloor + (bottom - centreFloor) * t);
        }
        bottom = Math.min(bottom, d - 4);
        return bottom - ROOF < 5 ? null : new int[]{ROOF, bottom};
    }

    /** @param centreFloor how deep the floor sits under the middle (where the keep's stair ends), or -1 to follow the island */
    static void carve(BlockBuffer buffer, IslandShape shape, int cx, int cz, int top, int centreFloor) {
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                int d = shape.depthAt(dx, dz);
                if (d == 0 || shape.norm(dx, dz, -4) > 1) {
                    continue;
                }
                int bottom = d - 5 - (int) Math.floor(8.0 * d / Math.max(1, shape.maxDepth));
                double r = Math.hypot(dx, dz);
                if (centreFloor > 0 && r <= 14) {
                    bottom = centreFloor;
                } else if (centreFloor > 0 && r < 22) {
                    double t = (r - 14) / 8;
                    bottom = (int) Math.round(centreFloor + (bottom - centreFloor) * t);
                }
                bottom = Math.min(bottom, d - 4);
                if (bottom - ROOF < 5) {
                    continue;
                }
                for (int layer = ROOF; layer < bottom; layer++) {
                    if (buffer.get(cx + dx, top - layer, cz + dz) != null) {   // nothing to carve where the rock was left out
                        buffer.set(cx + dx, top - layer, cz + dz, BlockBuffer.AIR);
                    }
                }
                if (dx % LANTERNS == 0 && dz % LANTERNS == 0 && bottom > ROOF + 3 && r > 7) {
                    int k = Math.floorMod(dx * 7 + dz * 13, 3);
                    for (int q = 0; q <= k; q++) {
                        buffer.set(cx + dx, top - ROOF - q, cz + dz, "chain[axis=y]");
                    }
                    buffer.set(cx + dx, top - ROOF - k - 1, cz + dz, "lantern[hanging=true]");
                }
            }
        }
    }
}
