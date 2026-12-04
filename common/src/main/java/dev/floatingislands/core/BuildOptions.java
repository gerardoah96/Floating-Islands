package dev.floatingislands.core;

/**
 * Everything a build needs besides its plan and the land: what the ground under it is made of (which differs from the
 * island for an island torn from another world), where random biomes come from, the game's structures, and the
 * config switches. The defaults suit the checks that run without the game.
 */
public final class BuildOptions {
    /** The world the island floats in; null means the island's own world. Craters and chains are made of this. */
    public Realm ground;
    /** Random biomes (biome islands, domes, medium islands): every biome the world can make. */
    public BiomePicker biomes = BiomePicker.DEFAULT;
    /** Biomes from every dimension (overworld, Nether and End), for the research tower's greenhouses; null means the above. */
    public BiomePicker allBiomes;
    /** Biomes of the island's own world, for an island from another world; null to leave its biome alone. */
    public BiomePicker homeBiomes;
    public GameStructures structures = GameStructures.NONE;
    public SpawnSettings settings = new SpawnSettings();
    /** A game structure the game side already planned for the main island (0 for none), and whether it stands on carried land. */
    public long hostStructure;
    public boolean hostLifted;
    /** A floating village laid out on flat land (the real land was too rough for it): its island gets a flat top. */
    public boolean flatVillage;

    /**
     * One island of the floating continent: no crater, no chains, no small islands round it, nothing torn from the
     * ground. Its surface is built by {@link #surface} when set, instead of by its type.
     */
    public boolean bare;
    public java.util.function.Function<SurfaceFeature.Context, SurfaceFeature> surface;
    /** Leave out the cells that end up as air (an island in open sky has nothing under it to carve), to save memory. */
    public boolean dropAir;
    /** With dropAir: the island is hollow (its surface carves the hollow), with the hollow's floor this deep under the middle (-1 to follow the island). */
    public Integer hollowFloor;

    public Realm groundOf(IslandPlan plan) {
        return ground == null ? plan.realm() : ground;
    }
}
