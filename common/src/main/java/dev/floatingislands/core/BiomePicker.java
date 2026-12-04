package dev.floatingislands.core;

/** Chooses a random biome for a biome dome. The game side picks from every biome the world can make. */
public interface BiomePicker {
    BiomeStyle pick(Rng rng);

    /** A random biome that passes the test, or any biome if none turns up after a good many tries. */
    default BiomeStyle pick(Rng rng, java.util.function.Predicate<BiomeStyle> test) {
        BiomeStyle style = pick(rng);
        for (int i = 0; i < 80 && !test.test(style); i++) {
            style = pick(rng);
        }
        return style;
    }

    /** True for dry biomes with nothing to build on: deserts, badlands and other wastes. */
    static boolean wasteland(BiomeStyle s) {
        String id = s.id().toLowerCase(java.util.Locale.ROOT);
        return s.cactus() || s.top().contains("sand") || s.top().contains("terracotta") || id.contains("desert") || id.contains("badlands")
                || id.contains("waste") || id.contains("mesa") || id.contains("dune");
    }

    /** Used when there is no game (the checks): five vanilla looks. */
    BiomePicker DEFAULT = new BiomePicker() {
        private final BiomeStyle[] styles = {
                new BiomeStyle("minecraft:plains", "grass_block", "dirt", new String[]{"short_grass", "short_grass", "dandelion", "poppy", "oxeye_daisy"},
                        "oak", false, false, 0.4, 0.35),
                new BiomeStyle("minecraft:desert", "sand", "sandstone", new String[]{"dead_bush"}, null, true, false, 0.5, 0.06),
                new BiomeStyle("minecraft:snowy_taiga", "grass_block[snowy=true]", "dirt", new String[]{"fern"}, "spruce", false, true, 0.8, 0.1),
                new BiomeStyle("minecraft:jungle", "grass_block", "dirt", new String[]{"fern", "short_grass", "short_grass"}, "jungle", false, false, 1.2, 0.5),
                new BiomeStyle("minecraft:cherry_grove", "grass_block", "dirt", new String[]{"pink_petals[flower_amount=4,facing=north]", "short_grass"},
                        "cherry", false, false, 0.7, 0.45)};

        @Override
        public BiomeStyle pick(Rng rng) {
            return styles[rng.range(0, styles.length - 1)];
        }
    };
}
