package dev.floatingislands.core;

/**
 * An ore island: a chunk of deep ground torn up and floating, with veins of ore through its rock. Near the top there
 * is coal, copper and iron; deeper down gold, redstone and lapis, and rarely diamond and emerald, in their deepslate
 * forms below the deepslate line. Cobblemon's evolution-stone ores are scattered through it (plain stone and deepslate
 * otherwise), and now and then a vein is marked for "any modded ore", which the game side picks from the ores every
 * installed mod registers. Veins reach the island's sides and underside too, so some ore shows.
 */
final class OreVeins extends SurfaceFeature {
    /** A vein the game side turns into a random modded ore (from the shared ore tags), or plain rock without the game. */
    static final String MODDED_STONE = "stone#modore", MODDED_DEEP = "deepslate#modore";
    private static final String[] EVOLUTION = {"fire", "water", "thunder", "leaf", "ice", "moon", "sun", "dawn", "dusk", "shiny"};

    OreVeins(Context c) {
        super(c);
    }

    @Override
    public String build() {
        int veins = 0, deepLine = Math.max(4, shape.maxDepth / 2);
        int count = Math.max(6, shape.sizeX * shape.sizeZ * shape.maxDepth / 180);
        for (int i = 0; i < count; i++) {
            int x = rng.range(-shape.reachX, shape.reachX), z = rng.range(-shape.reachZ, shape.reachZ);
            int depth = shape.depthAt(x, z);
            if (depth < 2) {
                continue;
            }
            int down = rng.range(1, depth - 1);
            boolean deep = down >= deepLine;
            String ore = pick(down / (double) Math.max(1, shape.maxDepth), deep);
            int size = ore.contains("diamond") || ore.contains("emerald") ? rng.range(1, 3) : rng.range(3, 8);
            for (int k = 0; k < size; k++) {                                // a small blob of ore round the spot
                int bx = x + rng.range(-1, 1), by = -down + rng.range(-1, 1), bz = z + rng.range(-1, 1);
                if (shape.depthAt(bx, bz) >= -by + 1 && by <= -1 && buffer.get(cx + bx, top + by, cz + bz) != null) {
                    buffer.set(cx + bx, top + by, cz + bz, ore);
                }
            }
            veins++;
        }
        for (int x = -shape.reachX; x <= shape.reachX; x++) {                // stone and deepslate rather than soil below the top
            for (int z = -shape.reachZ; z <= shape.reachZ; z++) {
                int depth = shape.depthAt(x, z);
                for (int down = 4; down < depth; down++) {
                    String b = buffer.get(cx + x, top - down, cz + z);
                    if (b != null && (b.equals("dirt") || b.equals("gravel") || b.equals("coarse_dirt") || b.equals("clay"))) {
                        buffer.set(cx + x, top - down, cz + z, down >= deepLine ? "deepslate" : "stone");
                    }
                }
            }
        }
        return "Ore island: " + veins + " ore veins";
    }

    /** An ore for a depth (0 at the top, 1 at the bottom), in its deepslate form below the deepslate line. */
    private String pick(double depth, boolean deep) {
        return ore(rng, depth, deep, true);
    }

    /**
     * An ore for a depth (0 shallow, 1 very deep), in its deepslate form for deep rock; with extras, now and then a
     * Cobblemon evolution-stone ore or any mod's ore.
     */
    static String ore(Rng rng, double depth, boolean deep, boolean extras) {
        double roll = extras ? rng.next() : 1;
        String ore;
        if (roll < 0.10) {                                                  // Cobblemon's evolution stones
            String stone = EVOLUTION[rng.range(0, EVOLUTION.length - 1)];
            return deep ? "cobblemon:deepslate_" + stone + "_stone_ore|deepslate_iron_ore" : "cobblemon:" + stone + "_stone_ore|iron_ore";
        } else if (roll < 0.18) {
            return deep ? MODDED_DEEP : MODDED_STONE;
        } else if (depth < 0.35) {
            ore = rng.chance(0.45) ? "coal_ore" : rng.chance(0.5) ? "copper_ore" : "iron_ore";
        } else if (depth < 0.7) {
            double r = rng.next();
            ore = r < 0.35 ? "iron_ore" : r < 0.55 ? "gold_ore" : r < 0.75 ? "redstone_ore" : r < 0.92 ? "lapis_ore" : "coal_ore";
        } else {
            double r = rng.next();
            ore = r < 0.3 ? "redstone_ore" : r < 0.55 ? "gold_ore" : r < 0.75 ? "lapis_ore" : r < 0.93 ? "iron_ore" : r < 0.98 ? "diamond_ore" : "emerald_ore";
        }
        return deep ? "deepslate_" + ore : ore;
    }
}
