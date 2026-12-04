package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Dresses a dome island as a biome: top block and soil, trees (or cactus), plants and snow, and a few lamp posts.
 * The middle and the lane to the door are kept clear for walking, and everything stays well inside the glass.
 */
public final class DomeGarden {
    private final BlockBuffer buffer;
    private final Rng rng;

    /** How many trees, as a share of the biome's usual number (the continent's islands have fewer). */
    private double treeShare = 1;

    public DomeGarden(BlockBuffer buffer, Rng rng) {
        this.buffer = buffer;
        this.rng = rng;
    }

    public DomeGarden trees(double share) {
        this.treeShare = share;
        return this;
    }

    /** How tall a tree may be at a spot (from the centre), for something overhead: the continent's central canopy. */
    private java.util.function.IntBinaryOperator overhead;

    public DomeGarden under(java.util.function.IntBinaryOperator room) {
        this.overhead = room;
        return this;
    }

    /** Dresses a small island's top as a biome: the same as a dome, but with no door lane and no lamp posts. */
    public void dress(int cx, int top, int cz, int radius, BiomeStyle style) {
        paint(cx, top, cz, radius, 0, 0, style, false);
    }

    public void paint(int cx, int top, int cz, int radius, double doorX, double doorZ, BiomeStyle style) {
        paint(cx, top, cz, radius, doorX, doorZ, style, true);
    }

    /**
     * Under a glass dome of the given radius (its centre one block above the top): trees only where the whole tree,
     * crown and all, fits under the glass, and none near its edge.
     */
    public void paintUnderDome(int cx, int top, int cz, int radius, double doorX, double doorZ, BiomeStyle style) {
        domeRadius = radius;
        try {
            paint(cx, top, cz, radius, doorX, doorZ, style, true);
        } finally {
            domeRadius = 0;
        }
    }

    private int domeRadius;

    /** How tall a tree (trunk and crown) may be at a spot under the dome, or 0 for no tree there. */
    private int headroom(int dx, int dz) {
        int over = overhead == null ? 99 : overhead.applyAsInt(dx, dz);
        if (domeRadius <= 0) {
            return over;
        }
        double d = Math.hypot(dx, dz);
        if (d > domeRadius - 5) {
            return 0;                                                       // nothing big near the glass
        }
        return Math.min(over, (int) Math.floor(Math.sqrt(domeRadius * domeRadius - (d + 2.5) * (d + 2.5))) - 3);
    }

    private void paint(int cx, int top, int cz, int radius, double doorX, double doorZ, BiomeStyle style, boolean lamps) {
        List<int[]> columns = new ArrayList<>();
        double reach = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                String b = buffer.get(cx + dx, top, cz + dz);
                if (b != null && isSoil(b)) {
                    columns.add(new int[]{dx, dz});
                    reach = Math.max(reach, Math.hypot(dx, dz));
                }
            }
        }
        for (int[] c : columns) {                                           // the ground
            buffer.set(cx + c[0], top, cz + c[1], style.top());
            for (int d = 1; d <= 3; d++) {
                String b = buffer.get(cx + c[0], top - d, cz + c[1]);
                if (b != null && isSoil(b)) {
                    buffer.set(cx + c[0], top - d, cz + c[1], style.under());
                }
            }
        }
        if (columns.isEmpty()) {
            return;
        }
        double inner = reach * 0.72;
        List<int[]> spots = new ArrayList<>();
        int wanted = (int) Math.round(style.trees() * treeShare * columns.size() / 60.0);
        for (int tries = 0; tries < 3000 && spots.size() < wanted; tries++) {    // trees or cactus
            int[] c = columns.get(rng.range(0, columns.size() - 1));
            if (!open(c[0], c[1], inner, doorX, doorZ) || spots.stream().anyMatch(s -> Math.hypot(s[0] - c[0], s[1] - c[1]) < (style.cactus() ? 3 : 5))) {
                continue;
            }
            int room = headroom(c[0], c[1]);
            if (room < (style.cactus() ? 4 : 7)) {
                continue;
            }
            spots.add(c);
            if (style.wood() != null) {
                tree(cx + c[0], top + 1, cz + c[1], style.wood(), room);
            } else if (style.cactus()) {
                int h = rng.range(1, 3);
                for (int y = 0; y < h; y++) {
                    buffer.set(cx + c[0], top + 1 + y, cz + c[1], "cactus");
                }
            }
        }
        for (int[] c : columns) {                                           // plants and snow
            int x = cx + c[0], z = cz + c[1];
            if (buffer.get(x, top + 1, z) != null || Math.hypot(c[0], c[1]) > reach * 0.88) {
                continue;
            }
            if (style.plants().length > 0 && open(c[0], c[1], reach * 0.85, doorX, doorZ) && rng.chance(style.plantShare())) {
                buffer.set(x, top + 1, z, style.plants()[rng.range(0, style.plants().length - 1)]);
            } else if (style.snow()) {
                buffer.set(x, top + 1, z, "snow");
            }
        }
        for (int k = 0; k < (lamps ? 6 : 0); k++) {                          // lamp posts
            double a = Math.PI / 6 + k * Math.PI / 3;
            int x = (int) Math.round(Math.cos(a) * reach * 0.6), z = (int) Math.round(Math.sin(a) * reach * 0.6);
            if (!open(x, z, reach, doorX, doorZ)) {
                continue;
            }
            for (int y = 1; y <= 2; y++) {
                buffer.set(cx + x, top + y, cz + z, "dark_oak_fence");
            }
            buffer.set(cx + x, top + 3, cz + z, "lantern");
        }
    }

    /** True where something may stand: inside the given radius, not in the middle and not on the lane to the door. */
    private static boolean open(int dx, int dz, double radius, double doorX, double doorZ) {
        double r = Math.hypot(dx, dz), along = dx * doorX + dz * doorZ, across = Math.abs(-dx * doorZ + dz * doorX);
        return r >= 3.5 && r <= radius && !(along > 0 && across <= 2.5);
    }

    private static boolean isSoil(String b) {
        return b.equals("dirt") || b.equals("grass_block") || b.equals("coarse_dirt") || b.equals("netherrack") || b.equals("end_stone")
                || b.equals("rooted_dirt") || b.equals("mud") || b.equals("clay");
    }

    /** A small tree of the given wood: a trunk and a rounded crown of leaves that will not decay. */
    private void tree(int x, int y, int z, String wood) {
        tree(x, y, z, wood, 99);
    }

    /** @param room the most the tree may stand above the ground, crown included */
    private void tree(int x, int y, int z, String wood, int room) {
        int h = Math.min(room - 2, rng.range(4, 6) + (wood.equals("jungle") || wood.equals("spruce") ? 2 : 0));
        String log = wood.equals("crimson") || wood.equals("warped") ? wood + "_stem" : wood + "_log";
        String leaves = wood.equals("crimson") ? "nether_wart_block" : wood.equals("warped") ? "warped_wart_block"
                : wood + "_leaves[persistent=true]";
        boolean cone = wood.equals("spruce");
        for (int up = 2; up <= h + 1; up++) {
            int r = cone ? Math.max(0, (h + 1 - up) / 2) + (up == h + 1 ? 0 : 1) : up >= h - 1 ? (up == h + 1 ? 1 : 2) : up >= h - 2 ? 2 : 0;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= r + (r > 1 ? 1 : 0) && buffer.get(x + dx, y + up, z + dz) == null) {
                        buffer.set(x + dx, y + up, z + dz, leaves);
                    }
                }
            }
        }
        for (int up = 0; up < h; up++) {
            buffer.set(x, y + up, z, log);
        }
    }
}
