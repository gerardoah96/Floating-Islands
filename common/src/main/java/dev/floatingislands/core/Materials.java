package dev.floatingislands.core;

/**
 * Picks the block for each cell of island rock. Layers from the top: grass, three of dirt, stone, then deepslate.
 * Variance swaps patches of the dominant material for others, and wear adds cobble and moss where rock is exposed.
 */
public final class Materials {
    private static final int DIRT_LAYERS = 3, DEEPSLATE_FROM = 30;
    private final Realm realm;
    private final Noise2D patch, which, moss;
    private final double variance, wear;
    private final long salt;
    /** Torn from deep ground: below the soil it is deepslate (and tuff, basalt...) all the way down. */
    private boolean deepRock;

    public Materials(Rng rng, double variance, double wear) {
        this(rng, variance, wear, Realm.OVERWORLD);
    }

    public Materials(Rng rng, double variance, double wear, Realm realm) {
        this.realm = realm;
        this.patch = new Noise2D(rng, 5, 11.0);
        this.which = new Noise2D(rng, 4, 26.0);
        this.moss = new Noise2D(rng, 5, 9.0);
        this.variance = Limits.clamp(variance, 0, 1);
        this.wear = wear;
        this.salt = rng.range(0, Integer.MAX_VALUE - 1);
    }

    /** Makes the rock below the soil the deep kind (deepslate in the overworld, blackstone in the Nether). */
    public Materials deep(boolean deepRock) {
        this.deepRock = deepRock;
        return this;
    }

    /**
     * @param layer   0 for the top block, counting down
     * @param exposed true if this cell faces open air on the side or underneath
     * @param lowest  true for the bottom block of its column, which must not be a falling block
     */
    public String rock(int x, int y, int z, int layer, boolean exposed, boolean lowest) {
        if (layer == 0) {
            return realm.top;
        }
        int band = layer <= DIRT_LAYERS ? 0 : layer < DEEPSLATE_FROM && !deepRock ? 1 : 2;
        String base = band == 0 ? realm.soil : band == 1 ? realm.stone : realm.deep;
        double sx = x + 0.7 * y, sz = z - 0.4 * y;                 // slanted, so patches run as seams through the rock
        if (variance > 0 && patch.at(sx, sz) > 0.75 - 0.85 * variance) {
            String[] swaps = band == 0 ? realm.soilSwaps : band == 1 ? realm.stoneSwaps : realm.deepSwaps;
            String swap = swaps[(int) Math.floor((which.at(sx, sz) * 0.5 + 0.5) * 0.999 * swaps.length)];
            if (!(lowest || exposed) || !isFalling(swap)) {
                base = swap;
            }
        }
        if (realm == Realm.OVERWORLD && exposed && wear > 0 && band > 0 && moss.at(sx, sz) > 0.9 - 1.3 * wear) {
            double h = hash(x, y, z);
            return h < 0.35 ? "mossy_cobblestone" : h < 0.8 ? "cobblestone" : "cracked_stone_bricks";
        }
        return base;
    }

    private static boolean isFalling(String block) {
        return block.equals("gravel") || block.equals("sand") || block.equals("soul_sand");
    }

    /** A steady pseudo-random number in [0, 1) for a cell. */
    public double hash(int x, int y, int z) {
        long h = salt ^ (x * 73856093L) ^ (y * 19349663L) ^ (z * 83492791L);
        h = (h ^ (h >>> 31)) * 0x9E3779B97F4A7C15L;
        return ((h >>> 20) & 0xFFFFF) / (double) 0x100000;
    }
}
