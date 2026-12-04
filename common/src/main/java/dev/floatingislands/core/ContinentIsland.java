package dev.floatingislands.core;

/**
 * One of the floating continent's own islands (not the central one).
 *
 * A ring island is a flat piece of one biome (some with a lake), hollow inside. A smaller tree stands in its middle,
 * shaped like the world tree but without farms or a central trunk: its hollow trunk holds a spiral stair from a round
 * chamber at the bottom of the hollow (where the root tunnels from the other islands come in) up through the rock, out
 * through a doorway just above the island's top, and on up through a lower layer of leaves to a flat leaf deck with a
 * railing on top: a lookout.
 *
 * A small island is a piece of one biome, sometimes sealed under a glass dome.
 */
public final class ContinentIsland extends SurfaceFeature {
    /** The chamber at the bottom of a ring island's hollow: its floor's radius and its wall's outer radius. */
    public static final double CHAMBER = 11.5, CHAMBER_WALL = 14;
    private static final int CHAMBER_HEIGHT = 6;
    private static final double TRUNK_IN = 7.5, TRUNK_OUT = 9.5, STAIR_IN = 3.0;
    private static final int PITCH = 16, HEADROOM = 4;
    static final String WOOD = "dark_oak_wood", LOG = "dark_oak_log[axis=y]", PLANK = "dark_oak_planks", STAIRS = "dark_oak_stairs",
            FENCE = "dark_oak_fence", DECK = "moss_block";
    static final String[] LEAVES = {"azalea_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]", "dark_oak_leaves[persistent=true]"};

    /** The continent's islands have about 70% of the trees a biome island usually has, so they are not so crowded. */
    private static final double TREES = 0.7;
    private final boolean ring, lake, glass;
    private final int hallDepth;
    private final BiomeStyle style;
    /** For a ring island under the central tree's leaves: how low they come over a spot (from the island's centre), or MAX_VALUE. */
    private java.util.function.IntBinaryOperator canopy;

    private ContinentIsland(Context c, boolean ring, int hallDepth, BiomeStyle style, boolean lake, boolean glass) {
        super(c);
        this.ring = ring;
        this.hallDepth = hallDepth;
        this.style = style;
        this.lake = lake;
        this.glass = glass;
    }

    /** A ring island with its chamber hallDepth below the top. */
    public static ContinentIsland ring(Context c, int hallDepth, BiomeStyle style, boolean lake) {
        return ring(c, hallDepth, style, lake, null);
    }

    /**
     * A ring island that may lie partly under the central tree's leaves: canopy gives how low they come over a spot (in
     * the island's own heights, from its centre), or Integer.MAX_VALUE where they do not reach; its trees stay under them.
     */
    public static ContinentIsland ring(Context c, int hallDepth, BiomeStyle style, boolean lake, java.util.function.IntBinaryOperator canopy) {
        ContinentIsland i = new ContinentIsland(c, true, hallDepth, style, lake, false);
        i.canopy = canopy;
        return i;
    }

    /** How tall a tree may grow at a spot before it reaches the central tree's leaves (99 where they are not overhead). */
    private int roomUnder(int dx, int dz) {
        if (canopy == null) {
            return 99;
        }
        int c = canopy.applyAsInt(dx, dz);
        return c == Integer.MAX_VALUE ? 99 : c - top - 3;
    }

    /** A small biome island, under glass or not. */
    public static ContinentIsland small(Context c, BiomeStyle style, boolean glass) {
        return new ContinentIsland(c, false, 0, style, false, glass);
    }

    /** How high above the top a ring island's tree reaches (its railing and lanterns two more), given the room there is. */
    public static int treeHeight(int room, long seed) {
        int wanted = 24 + (int) Math.floorMod(seed >>> 7, 9L);
        return Limits.clamp(room - 4, 16, wanted);
    }

    @Override
    public String build() {
        int radius = Math.max(shape.reachX, shape.reachZ);
        if (!ring) {
            int r = Math.max(4, Math.min(shape.sizeX, shape.sizeZ) / 2 - 1);
            if (glass) {
                new DomeGarden(buffer, rng).trees(TREES).paintUnderDome(cx, top, cz, r, 0, 0, style);
                dome(r);
            } else {
                new DomeGarden(buffer, rng).trees(TREES).dress(cx, top, cz, radius, style);
            }
            context.biomeAreas().add(new BiomeArea(style.id(), cx, cz, radius + 1, top - shape.maxDepth - 4, top + r + 4));
            return "Small island: " + style.id() + (glass ? " under glass" : "");
        }
        Hollow.carve(buffer, shape, cx, cz, top, hallDepth);
        if (lake) {
            lake();
        }
        new DomeGarden(buffer, rng).trees(TREES).under(this::roomUnder).dress(cx, top, cz, radius, style);
        int height = treeHeight(room, plan.seed());
        for (int dx = -20; dx <= 20; dx += 4) {                             // its own tree stays under the central tree's leaves too
            for (int dz = -20; dz <= 20; dz += 4) {
                height = Math.min(height, Math.max(12, roomUnder(dx, dz) - 3));
            }
        }
        tree(height);
        context.biomeAreas().add(new BiomeArea(style.id(), cx, cz, radius + 1, top - shape.maxDepth - 4, top + height + 4));
        return "Ring island: " + style.id() + (lake ? " with a lake" : "");
    }

    /** A glass dome over a small island, with ribs, sealing it in. */
    private void dome(int r) {
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                for (int dy = 0; dy <= r; dy++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > r - 1 && d <= r) {
                        boolean rib = dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz);
                        set(dx, 1 + dy, dz, dy == 0 ? "polished_deepslate" : rib ? "dark_oak_log[axis=y]" : "glass");
                    }
                }
            }
        }
    }

    /** A lake off to one side of the island, away from the tree, with a sand and clay bed. */
    private void lake() {
        int half = Math.min(shape.sizeX, shape.sizeZ) / 2;
        int lr = Limits.clamp(half / 4, 10, 24);
        double a = rng.uniform(0, 2 * Math.PI), d = rng.uniform(CHAMBER_WALL + lr + 6, Math.max(CHAMBER_WALL + lr + 7, half - lr - 8));
        int lx = (int) Math.round(Math.cos(a) * d), lz = (int) Math.round(Math.sin(a) * d);
        for (int dx = -lr - 2; dx <= lr + 2; dx++) {
            for (int dz = -lr - 2; dz <= lr + 2; dz++) {
                double t = Math.hypot(dx, dz * 1.25) / lr;
                if (t > 1 || shape.depthAt(lx + dx, lz + dz) < 14) {
                    continue;
                }
                int depth = Math.max(1, (int) Math.round(4 * Math.sqrt(1 - t * t)));
                for (int k = 0; k < depth; k++) {
                    set(lx + dx, -k, lz + dz, "water");
                }
                set(lx + dx, -depth, lz + dz, (dx * 3 + dz) % 5 == 0 ? "clay" : "sand");
            }
        }
    }

    /**
     * The ring island's tree: the chamber at the bottom of the hollow, the hollow trunk with its spiral stair, the doorway
     * just above the island top, a lower layer of leaves and the leaf deck with its railing on top.
     */
    private void tree(int height) {
        int floor = -hallDepth;
        double phase = rng.uniform(0, 2 * Math.PI);
        // The chamber: a floor, a wall with lanterns hanging inside, and a roof round the trunk.
        for (int dx = -15; dx <= 15; dx++) {
            for (int dz = -15; dz <= 15; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > CHAMBER_WALL) {
                    continue;
                }
                set(dx, floor, dz, PLANK);
                for (int y = floor + 1; y < floor + CHAMBER_HEIGHT; y++) {
                    set(dx, y, dz, d > CHAMBER ? WOOD : BlockBuffer.AIR);
                }
                if (d > TRUNK_IN) {
                    set(dx, floor + CHAMBER_HEIGHT, dz, WOOD);
                }
            }
        }
        for (int k = 0; k < 6; k++) {
            double a = phase + k * Math.PI / 3;
            set((int) Math.round(Math.cos(a) * 9.5), floor + CHAMBER_HEIGHT - 1, (int) Math.round(Math.sin(a) * 9.5), "lantern[hanging=true]");
        }
        // The trunk: a wall of coiled wood from the chamber's roof to the deck, hollow inside, flared at the island top.
        for (int y = floor + CHAMBER_HEIGHT; y <= height; y++) {
            double twist = phase + 0.6 * y / height;
            double flare = y >= 1 && y <= 4 ? 3.0 * (5 - y) / 4.0 : 0;
            for (int dx = -14; dx <= 14; dx++) {
                for (int dz = -14; dz <= 14; dz++) {
                    double d = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
                    double edge = TRUNK_OUT + 0.7 * Math.cos(5 * (a - twist)) + flare;
                    if (d < TRUNK_IN) {
                        if (y > floor + CHAMBER_HEIGHT && y < height) {
                            set(dx, y, dz, BlockBuffer.AIR);                // hollow (through the rock and the island top)
                        }
                    } else if (d <= edge) {
                        set(dx, y, dz, Math.cos(5 * (a - twist)) < -0.9 ? LOG : WOOD);
                    }
                }
            }
        }
        leafLayer(height, 15, 20, true);                                    // the deck first: the stair comes up through it
        // The spiral stair, from the chamber floor to the deck, round an open middle.
        int turns = (height - floor) / PITCH + 1;
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < STAIR_IN || d >= TRUNK_IN - 0.5) {
                    continue;
                }
                double a = Math.atan2(dz, dx);
                for (int t = 0; t < turns; t++) {
                    int y = stairY(a, t, floor);
                    if (y >= height) {
                        continue;
                    }
                    boolean step = stairY(a - 0.04, t, floor) < y;
                    set(dx, y, dz, step ? PLANK.replace("planks", "slab") + "[type=bottom]" : PLANK);   // half steps: no jumping
                    for (int k = 1; k <= HEADROOM; k++) {
                        if (y + k < height) {
                            set(dx, y + k, dz, BlockBuffer.AIR);
                        }
                    }
                }
            }
        }
        for (int t = 0; t < turns; t++) {                                   // torches on the stair's inner edge
            for (double a = 0; a < 2 * Math.PI; a += 1.3) {
                int y = stairY(a, t, floor);
                int tx = (int) Math.round(Math.cos(a) * (STAIR_IN + 0.4)), tz = (int) Math.round(Math.sin(a) * (STAIR_IN + 0.4));
                if (y < height - 2 && holdsTorch(buffer.get(cx + tx, top + y, cz + tz))) {
                    set(tx, y + 1, tz, "torch");                            // only on a full step, never floating
                }
            }
        }
        // The doorway just above the island top, where the stair passes the top level.
        double turnsToTop = (-1 - floor) / (double) PITCH;
        double door = (turnsToTop - Math.floor(turnsToTop)) * 2 * Math.PI + 0.25;
        double ca = Math.cos(door), sa = Math.sin(door);
        for (double d = TRUNK_IN - 0.5; d <= TRUNK_OUT + 4; d += 0.5) {
            for (double w = -1.5; w <= 1.5; w += 0.5) {
                int x = (int) Math.round(ca * d - sa * w), z = (int) Math.round(sa * d + ca * w);
                for (int y = 1; y <= 3; y++) {
                    set(x, y, z, BlockBuffer.AIR);
                }
                if (d > TRUNK_IN - 1) {
                    set(x, 0, z, PLANK);                                    // the threshold, from the stair out over the flare
                }
            }
        }
        // A lower layer of leaves part way up, held by four branches.
        int low = Math.max(6, (int) Math.round(height * 0.55));
        leafLayer(low, TRUNK_OUT, 17, false);
        for (int k = 0; k < 4; k++) {
            double a = phase + k * Math.PI / 2 + 0.4;
            Shapes.tube(buffer, new double[]{cx + Math.cos(a) * 10.5, top + low - 6, cz + Math.sin(a) * 10.5},
                    new double[]{cx + Math.cos(a) * 14, top + low - 2, cz + Math.sin(a) * 14}, 1.8, 1.0, WOOD);
        }
        // The deck on top: moss over leaves, a skirt of leaves, a railing with lanterns, and the stair's way out.
        int flat = 15;
        for (double a = 0; a < 2 * Math.PI; a += 0.5 / flat) {
            int x = (int) Math.round(Math.cos(a) * (flat - 0.5)), z = (int) Math.round(Math.sin(a) * (flat - 0.5));
            set(x, height + 1, z, FENCE);
        }
        for (int k = 0; k < 8; k++) {
            double a = phase + k * Math.PI / 4;
            set((int) Math.round(Math.cos(a) * (flat - 0.5)), height + 2, (int) Math.round(Math.sin(a) * (flat - 0.5)), "lantern");
        }
        for (int dx = -8; dx <= 8; dx++) {                                  // the stair's way out through the deck
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < STAIR_IN || d >= TRUNK_IN - 0.5) {
                    continue;
                }
                double a = Math.atan2(dz, dx);
                for (int t = 0; t < turns; t++) {
                    int y = stairY(a, t, floor);
                    if (y >= height - HEADROOM - 1 && y < height) {
                        for (int yy = y + 1; yy <= height + 1; yy++) {
                            set(dx, yy, dz, BlockBuffer.AIR);
                        }
                    }
                }
            }
        }
    }

    private static int stairY(double angle, int turn, int floor) {
        double a = ((angle % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI);
        return floor + 1 + (int) Math.floor((a / (2 * Math.PI) + turn) * PITCH);
    }

    /** A layer of leaves: a flat deck (moss over leaves) out to `flat` when it is the top, and a skirt sloping down to `spread`. */
    private void leafLayer(int y, double flat, double spread, boolean deck) {
        int rr = (int) Math.ceil(spread) + 1;
        for (int dx = -rr; dx <= rr; dx++) {
            for (int dz = -rr; dz <= rr; dz++) {
                double d = Math.hypot(dx, dz) * (1 + 0.05 * Math.sin(Math.atan2(dz, dx) * 5 + y));
                if (d > spread) {
                    continue;
                }
                String leaf = LEAVES[Math.floorMod(dx * 7 + dz * 13 + y, LEAVES.length)];
                if (d <= flat) {
                    if (deck) {
                        set(dx, y, dz, DECK);
                        set(dx, y - 1, dz, leaf);
                    }
                    continue;
                }
                double t = (d - flat) / Math.max(1, spread - flat);
                int surface = y - (int) Math.round(4 * t);
                set(dx, surface, dz, leaf);
                set(dx, surface - 1, dz, leaf);
            }
        }
    }
}
