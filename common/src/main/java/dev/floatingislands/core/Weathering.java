package dev.floatingislands.core;

import java.util.Set;

/**
 * Ages a built structure from pristine (age 0) to almost gone (age 500). Shared by everything built on an island
 * (the castle, the outer wall and later structures), so all of them age the same way:
 * - weathered blocks (mossy, cracked) are first cleaned, then re-weathered in proportion to age, in small patches;
 * - glass breaks, lights go out and floors rot;
 * - holes open in clusters, more of them higher up;
 * - past middle age the top collapses, lower and lower, with a ragged edge;
 * - fallen blocks lie as rubble on the island top below.
 * Natural blocks (rock, soil, plants) are left alone, and stairs stay walkable until the structure is very old.
 */
public final class Weathering {
    private static final Set<String> NATURAL = Set.of("stone", "dirt", "grass_block", "coarse_dirt", "gravel", "sand", "sandstone",
            "red_sand", "red_sandstone", "terracotta", "snow_block", "snow", "ice", "packed_ice", "podzol", "mycelium", "moss_block",
            "water", "clay", "mud", "rooted_dirt", "deepslate", "tuff", "andesite", "granite", "diorite", "calcite", "air");
    private static final String[] RUBBLE = {"cobblestone", "mossy_cobblestone", "gravel", "stone_bricks", "cracked_stone_bricks", "cobblestone"};
    private final double wear;
    private final long salt;
    private final int floor, top;
    private final Prefab.Zone[] stairs;
    private int fallen;

    /**
     * @param floor  first layer of the structure above the island top
     * @param top    its highest layer
     * @param stairs columns that hold stairs
     */
    public Weathering(int age, long salt, int floor, int top, Prefab.Zone[] stairs) {
        this.wear = Limits.clampAge(age) / (double) Limits.AGE_MAX;
        this.salt = salt;
        this.floor = floor;
        this.top = top;
        this.stairs = stairs;
    }

    /** The block to place at a cell (y counted up from the island top), or null if age has taken it away. */
    public String apply(String block, int x, int y, int z) {
        String id = id(block), props = block.substring(id.length());
        if (NATURAL.contains(id) || id.endsWith("_log") || id.endsWith("_leaves") || id.endsWith("_wood")) {
            return block;
        }
        boolean stair = onStair(x, z) && wear < 0.85;
        if (!stair && y > collapseHeight(x, z)) {
            fall(x, y, z);
            return null;
        }
        if (!stair && hole(x, y, z)) {
            fall(x, y, z);
            return null;
        }
        String clean = clean(id);
        double h = hash(x, y, z, 1);
        if ((clean.equals("glass") || clean.endsWith("glass_pane") || clean.endsWith("_stained_glass")) && h < wear * 0.75) {
            return null;
        }
        if ((clean.endsWith("lantern") || clean.endsWith("torch") || clean.equals("candle")) && h < wear * 0.85) {
            return null;
        }
        if (clean.endsWith("_planks") && !stair && h < Math.max(0, wear - 0.2) * 0.35) {
            return null;
        }
        return weather(clean, x, y, z) + props;
    }

    /** How many blocks fell so far: each one has a chance to have left rubble. */
    public int fallen() {
        return fallen;
    }

    /** Puts rubble on the island top where blocks fell, if the top is there. */
    public void rubble(BlockBuffer buffer, IslandShape shape, int cx, int topY, int cz, Rng rng) {
        int piles = (int) Math.min(fallen * 0.03, 1500);
        int reach = Math.max(shape.reachX, shape.reachZ);
        for (int i = 0, tries = 0; i < piles && tries < piles * 6; tries++) {
            int dx = rng.range(-reach, reach), dz = rng.range(-reach, reach);
            if (shape.depthAt(dx, dz) < 2 || Math.hypot(dx, dz) > reach * 0.9 * rng.next() + 20) {
                continue;
            }
            int y = topY + 1;
            while (buffer.get(cx + dx, y, cz + dz) != null && y < topY + 4) {
                y++;
            }
            String under = buffer.get(cx + dx, y - 1, cz + dz);
            if (y < topY + 3 && under != null && !BlockBuffer.AIR.equals(under)) {   // only on something (not over a hollow)
                buffer.set(cx + dx, y, cz + dz, RUBBLE[rng.range(0, RUBBLE.length - 1)]);
                i++;
            }
        }
    }

    private void fall(int x, int y, int z) {
        fallen++;
    }

    /** Past middle age the structure loses its top: the cut-off height drops toward the floor, with a ragged edge. */
    private double collapseHeight(int x, int z) {
        if (wear <= 0.45) {
            return Integer.MAX_VALUE;
        }
        double t = (wear - 0.45) / 0.55;
        double edge = 8 * (value(x / 9.0, 0, z / 9.0, 7) - 0.5);
        return top - t * (top - floor - 6) + edge;
    }

    /** Clustered holes: a smooth 3D noise against a threshold that rises with age and with height. */
    private boolean hole(int x, int y, int z) {
        if (wear < 0.12) {
            return false;
        }
        double share = (wear - 0.12) * 0.55 * (0.6 + 0.4 * Math.min(1, (y - floor) / (double) Math.max(1, top - floor)));
        return value(x / 4.0, y / 4.0, z / 4.0, 3) < share;
    }

    private boolean onStair(int x, int z) {
        for (Prefab.Zone s : stairs) {
            if (Math.hypot(x - s.x(), z - s.z()) <= s.r()) {
                return true;
            }
        }
        return false;
    }

    /** Mossy and cracked variants, in patches, more of them with age. */
    private String weather(String id, int x, int y, int z) {
        double share = wear * 0.5, patch = value(x / 2.5, y / 2.5, z / 2.5, 5), single = hash(x, y, z, 6);
        boolean mossy = patch < share * 0.55 || single < share * 0.12;
        boolean cracked = !mossy && (patch > 1 - share * 0.45 || single > 1 - share * 0.1);
        return switch (id) {
            case "stone_bricks" -> mossy ? "mossy_stone_bricks" : cracked ? "cracked_stone_bricks" : id;
            case "stone_brick_stairs", "stone_brick_slab", "stone_brick_wall" -> mossy ? "mossy_" + id : id;
            case "cobblestone", "cobblestone_stairs", "cobblestone_slab", "cobblestone_wall" -> mossy ? "mossy_" + id : id;
            case "deepslate_tiles", "deepslate_bricks" -> cracked || mossy ? "cracked_" + id : id;
            case "polished_blackstone_bricks", "nether_bricks" -> cracked ? "cracked_" + id : id;
            default -> id;
        };
    }

    /** The block without its weathering, so age 0 is clean. */
    private static String clean(String id) {
        if (id.startsWith("mossy_") && !id.equals("mossy_carpet")) {
            return id.substring(6);
        }
        if (id.startsWith("cracked_")) {
            return id.substring(8);
        }
        return id;
    }

    private static String id(String block) {
        int i = block.indexOf('[');
        return i < 0 ? block : block.substring(0, i);
    }

    private double hash(int x, int y, int z, int s) {
        long h = salt ^ (x * 73856093L) ^ (y * 19349663L) ^ (z * 83492791L) ^ (s * 2654435761L);
        h = (h ^ (h >>> 31)) * 0x9E3779B97F4A7C15L;
        return ((h >>> 20) & 0xFFFFF) / (double) 0x100000;
    }

    /** Smooth value noise in [0, 1]. */
    private double value(double x, double y, double z, int s) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        double fx = smooth(x - x0), fy = smooth(y - y0), fz = smooth(z - z0), v = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = (i >> 1) & 1, dz = (i >> 2) & 1;
            v += hash(x0 + dx, y0 + dy, z0 + dz, s) * (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
        }
        return v;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }
}
