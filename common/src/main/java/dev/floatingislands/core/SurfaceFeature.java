package dev.floatingislands.core;

/**
 * Something built on top of an island. Each island type has one. Shared helpers for finding spots on the flat top
 * live here, so each feature only describes what it builds.
 */
public abstract class SurfaceFeature {
    protected final BlockBuffer buffer;
    protected final IslandShape shape;
    protected final Rng rng;
    protected final IslandPlan plan;
    /** The island's centre and top block, and how many layers above the top may be built on before the height limit. */
    protected final int cx, cz, top, room;
    protected final Context context;

    protected SurfaceFeature(Context c) {
        this.context = c;
        this.buffer = c.buffer();
        this.shape = c.shape();
        this.rng = c.rng();
        this.plan = c.plan();
        this.cx = c.cx();
        this.cz = c.cz();
        this.top = c.top();
        this.room = c.room();
    }

    /**
     * Everything a feature needs to know about the island it stands on, where to get biomes from, and where to note
     * the parts whose real biome must change.
     */
    public record Context(IslandPlan plan, BlockBuffer buffer, IslandShape shape, Rng rng, int cx, int cz, int top, int room,
                          BiomePicker biomes, java.util.List<BiomeArea> biomeAreas, SpawnSettings settings, BiomePicker allBiomes) {
        public Context(IslandPlan plan, BlockBuffer buffer, IslandShape shape, Rng rng, int cx, int cz, int top, int room,
                       BiomePicker biomes, java.util.List<BiomeArea> biomeAreas) {
            this(plan, buffer, shape, rng, cx, cz, top, room, biomes, biomeAreas, new SpawnSettings(), biomes);
        }
    }

    /** Builds the feature and returns a short line for the build summary, or null for nothing to report. */
    public abstract String build();

    /** Paints a block at an offset from the island's centre, y counted up from the island's top block. */
    protected final void set(int dx, int up, int dz, String block) {
        buffer.set(cx + dx, top + up, cz + dz, block);
    }

    /** True if a block can hold a torch on it or against it: a full, solid block (not stairs, slabs, fences, leaves...). */
    public static boolean holdsTorch(String b) {
        if (b == null || b.equals(BlockBuffer.AIR) || b.startsWith("air")) {
            return false;
        }
        for (String not : new String[]{"stairs", "slab", "fence", "wall", "leaves", "carpet", "torch", "lantern", "vine", "lichen", "pane", "chain",
                "door", "glass", "button", "plate", "sapling", "flower", "grass[", "short_grass", "fern", "water", "lava", "rail", "ladder", "sign"}) {
            if (b.contains(not)) {
                return false;
            }
        }
        return true;
    }

    /** True if the column is island, at least this many blocks deep. */
    protected final boolean solid(int dx, int dz, int depth) {
        return shape.depthAt(dx, dz) >= depth;
    }

    public static SurfaceFeature of(Context c) {
        return switch (c.plan().type()) {
            case LAKE -> new Lake(c);
            case KEEP -> new Keep(c);
            case BIOME -> new BiomePatch(c);
            case WATERFALL_LAKE -> new WaterfallLake(c);
            case ORE -> new OreVeins(c);
            case HALL, RUIN, COTTAGE, GARDEN, SHRINE, WORKSHOP, OBSERVATORY, LIGHTHOUSE, FARM, SHIPWRECK, MINE, BRIDGE_RUIN, LIBRARY_RUIN,
                    HERMIT_TOWER, WORLD_TREE, VILLAGE, RESEARCH_TOWER, WHITE_FOREST -> SmallStructure.of(c.plan().type(), c);
            default -> new Bare(c);
        };
    }

    /** A blank island: nothing on top. */
    private static final class Bare extends SurfaceFeature {
        Bare(Context c) {
            super(c);
        }

        @Override
        public String build() {
            return null;
        }
    }
}
