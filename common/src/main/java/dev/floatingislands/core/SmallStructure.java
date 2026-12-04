package dev.floatingislands.core;


/**
 * A building on a small island, ported from the datapack generator. Each subclass draws itself into a scratch set of
 * blocks centred on (0, 0) with the island's top block at y = 0; the shared part here ages it to the island's age and
 * places it, so every small structure is pristine at age 0 and crumbles the same way as the castle. The helpers for
 * walls, floors, roofs, arches, trees, flowers and spiral stairs are shared by all of them.
 */
public abstract class SmallStructure extends SurfaceFeature {
    protected static final String PLANK = "dark_oak_planks", BAND = "polished_andesite";
    private static final String[] FLOWERS = {"poppy", "dandelion", "cornflower", "azure_bluet", "allium", "oxeye_daisy", "blue_orchid"};
    private static final String[] RUBBLE = {"stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "cobblestone"};

    protected SmallStructure(Context c) {
        super(c);
    }

    /** Draws the structure. r is the island's radius, so it can scale yards and gardens to the island. */
    protected abstract void draw(Vox v, int r);

    /** Work done after the structure is placed (a research tower's greenhouses). Returns a note for the summary, or null. */
    protected String afterPlace() {
        return null;
    }

    /** Work done on the island itself before the structure is drawn (a world tree carves the hollow its roots cross). */
    protected void beforeDraw() {
    }

    /** True for structures with parts that hang past the island's edge (a tree's roots, a bridge). */
    protected boolean reachesPastEdge() {
        return false;
    }

    /** Where its stairs are, kept walkable until it is very old. */
    protected Prefab.Zone[] stairs() {
        return new Prefab.Zone[]{new Prefab.Zone(0, 0, 3.0)};
    }

    @Override
    public final String build() {
        int r = Math.max(4, Math.min(shape.sizeX, shape.sizeZ) / 2 - 1);
        Vox v = new Vox();
        beforeDraw();
        draw(v, r);
        int[] high = {1};
        v.forEach((key, b) -> high[0] = Math.max(high[0], BlockBuffer.keyY(key)));
        Weathering age = new Weathering(plan.age(), plan.seed(), 1, high[0], stairs());
        v.forEach((key, b) -> {
            int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
            if (shape.depthAt(x, z) == 0 && y <= 1 && !reachesPastEdge()) {
                return;                                                     // nothing stands off the island's edge
            }
            String block = y >= 1 ? age.apply(b, x, y, z) : b;
            if (block != null) {
                buffer.set(cx + x, top + y, cz + z, block);
            }
        });
        age.rubble(buffer, shape, cx, top, cz, rng);
        String extra = afterPlace();
        return plan.type().label + " on the island" + (extra == null ? "" : ", " + extra);
    }

    // ---- shared pieces ---------------------------------------------------------------------------------------

    protected static void walls(Vox v, int hx, int hz, int y0, int y1, java.util.function.IntFunction<String> byY) {
        for (int x = -hx; x <= hx; x++) {
            for (int z = -hz; z <= hz; z++) {
                if (Math.abs(x) == hx || Math.abs(z) == hz) {
                    for (int y = y0; y <= y1; y++) {
                        v.put(x, y, z, byY.apply(y));
                    }
                }
            }
        }
    }

    protected static void floor(Vox v, int hx, int hz, int y, String block) {
        for (int x = -hx + 1; x < hx; x++) {
            for (int z = -hz + 1; z < hz; z++) {
                v.put(x, y, z, block);
            }
        }
    }

    protected static void pyramid(Vox v, int hx, int hz, int y, String block) {
        for (int j = 0; hx - j >= 0 && hz - j >= 0; j++) {
            for (int x = -hx + j; x <= hx - j; x++) {
                for (int z = -hz + j; z <= hz - j; z++) {
                    v.put(x, y + j, z, block);
                }
            }
        }
    }

    /** Opens an arched window or door in a wall that runs along x (alongX) or along z. */
    protected static void arch(Vox v, int x, int z, boolean alongX, int y, int w, int h) {
        for (int u = -(w / 2); u <= w / 2; u++) {
            for (int k = 0; k < h; k++) {
                if (k == h - 1 && Math.abs(u) == w / 2) {
                    continue;
                }
                v.clear(x + (alongX ? u : 0), y + k, z + (alongX ? 0 : u));
            }
        }
    }

    protected void tree(Vox v, int x, int y, int z) {
        int h = rng.range(4, 6);
        for (int k = 0; k < h; k++) {
            if (!v.has(x, y + k, z)) {
                v.put(x, y + k, z, "oak_log");
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx * dx + dy * dy * 1.6 + dz * dz <= 5.2 && (dx != 0 || dz != 0 || dy > 0) && !v.has(x + dx, y + h - 1 + dy, z + dz)) {
                        v.put(x + dx, y + h - 1 + dy, z + dz, "oak_leaves[persistent=true]");
                    }
                }
            }
        }
    }

    protected void flowers(Vox v, int r, double density, java.util.function.BiPredicate<Integer, Integer> skip) {
        if (plan.realm() != Realm.OVERWORLD) {
            return;                                                         // nothing grows on netherrack or end stone
        }
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (Math.hypot(dx, dz) <= r - 1.5 && shape.depthAt(dx, dz) > 0 && rng.chance(density) && !skip.test(dx, dz) && !v.has(dx, 1, dz)) {
                    v.put(dx, 1, dz, FLOWERS[rng.range(0, FLOWERS.length - 1)]);
                }
            }
        }
    }

    protected void rubble(Vox v, int radius, int count) {
        for (int i = 0; i < count; i++) {
            double a = rng.uniform(0, 2 * Math.PI), d = radius * Math.sqrt(rng.next());
            int x = (int) Math.round(d * Math.cos(a)), z = (int) Math.round(d * Math.sin(a));
            for (int k = 0, n = rng.range(1, 2); k < n; k++) {
                v.put(x, 1 + k, z, RUBBLE[rng.range(0, RUBBLE.length - 1)]);
            }
        }
    }

    /** A hollow cone roof, solid near the tip. */
    protected static void cone(Vox v, int y0, double r0, int h, double thick, String block) {
        int rr = (int) Math.ceil(r0) + 1;
        for (int j = 0; j <= h; j++) {
            double r = r0 * Math.pow(1 - j / (double) h, 1.2);
            for (int dx = -rr; dx <= rr; dx++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= r + 0.4 && (d > r - thick || r < thick + 0.6)) {
                        v.put(dx, y0 + j, dz, block);
                    }
                }
            }
        }
    }

    /**
     * A spiral stair round a post: every cell of the ring gets a step every "steps" blocks of height, at a height set
     * by its angle, so one turn climbs one floor. The space above each step is cleared, which opens the floor above.
     */
    protected static void spiral(Vox v, double rIn, double rOut, int yFloor, int yTop, int steps, double phase) {
        spiral(v, 0, 0, rIn, rOut, yFloor, yTop, steps, phase, "stone_bricks", "stone_brick_stairs");
    }

    /** The same spiral stair around any centre, in any materials (a post block and a stairs block). */
    protected static void spiral(Vox v, int cx, int cz, double rIn, double rOut, int yFloor, int yTop, int steps, double phase, String post,
                                 String stairs) {
        int reach = (int) Math.ceil(rOut) + 1;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < rIn) {
                    for (int y = yFloor; y <= yTop; y++) {
                        v.put(cx + dx, y, cz + dz, post);
                    }
                    continue;
                }
                if (d > rOut) {
                    continue;
                }
                double phi = Math.atan2(dz, dx);
                int w = (int) (((phi - phase) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI) / (2 * Math.PI) * steps) % steps;
                double tx = -Math.sin(phi), tz = Math.cos(phi);
                String face = Math.abs(tx) >= Math.abs(tz) ? (tx > 0 ? "east" : "west") : (tz > 0 ? "south" : "north");
                for (int y = yFloor + 1 + w; y <= yTop; y += steps) {
                    for (int k = 1; k <= 3; k++) {
                        v.clear(cx + dx, y + k, cz + dz);
                    }
                    v.put(cx + dx, y, cz + dz, stairs + "[facing=" + face + "]");
                }
            }
        }
    }

    /** A solid ball of one block; with onlyEmpty set it fills only cells nothing else holds yet. */
    protected static void ball(Vox v, double x, double y, double z, double r, String block, boolean onlyEmpty) {
        int rr = (int) Math.ceil(r);
        for (int dx = -rr; dx <= rr; dx++) {
            for (int dy = -rr; dy <= rr; dy++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    int bx = (int) Math.round(x) + dx, by = (int) Math.round(y) + dy, bz = (int) Math.round(z) + dz;
                    if (Math.pow(bx - x, 2) + Math.pow(by - y, 2) + Math.pow(bz - z, 2) <= r * r && !(onlyEmpty && v.has(bx, by, bz))) {
                        v.put(bx, by, bz, block);
                    }
                }
            }
        }
    }

    /** A thick line from a to b, its radius going from r0 to r1. */
    protected static void tube(Vox v, double[] a, double[] b, double r0, double r1, String block) {
        double len = Math.sqrt(Math.pow(b[0] - a[0], 2) + Math.pow(b[1] - a[1], 2) + Math.pow(b[2] - a[2], 2));
        int n = Math.max(1, (int) Math.ceil(len * 2));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            ball(v, a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, r0 + (r1 - r0) * t, block, false);
        }
    }

    /** A ring of blocks (or a filled disc when inner is 0) at one height. */
    protected static void ring(Vox v, int cx, int y, int cz, double inner, double outer, String block) {
        int rr = (int) Math.ceil(outer) + 1;
        for (int dx = -rr; dx <= rr; dx++) {
            for (int dz = -rr; dz <= rr; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > inner && d <= outer) {
                    v.put(cx + dx, y, cz + dz, block);
                }
            }
        }
    }

    /** The compass word for a direction. */
    protected static String facing(double dx, double dz) {
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
    }

    public static SmallStructure of(IslandType type, Context c) {
        return switch (type) {
            case HALL -> new SmallBuildings.Hall(c, false);
            case RUIN -> new SmallBuildings.Hall(c, true);
            case COTTAGE -> new SmallBuildings.Cottage(c);
            case GARDEN -> new SmallBuildings.Garden(c);
            case SHRINE -> new SmallBuildings.Shrine(c);
            case WORKSHOP -> new SmallBuildings.Workshop(c);
            case OBSERVATORY -> new MoreBuildings.Observatory(c);
            case LIGHTHOUSE -> new MoreBuildings.Lighthouse(c);
            case FARM -> new MoreBuildings.Farm(c);
            case SHIPWRECK -> new MoreBuildings.Shipwreck(c);
            case MINE -> new MoreBuildings.Mine(c);
            case BRIDGE_RUIN -> new MoreBuildings.BridgeRuin(c);
            case LIBRARY_RUIN -> new MoreBuildings.LibraryRuin(c);
            case HERMIT_TOWER -> new MoreBuildings.HermitTower(c);
            case WORLD_TREE -> new WorldTree(c);
            case VILLAGE -> new TieredVillage(c);
            case RESEARCH_TOWER -> new ResearchTower(c);
            case WHITE_FOREST -> new WhiteForest(c);
            default -> null;
        };
    }
}
