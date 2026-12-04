package dev.floatingislands.core;

/**
 * A small island that is a piece of another biome: its top is dressed as a random biome (from every biome the world
 * can make, modded ones too) and its real biome is changed to match. It brings no crater with it; only its chain
 * holds it to the ground.
 */
public final class BiomePatch extends SurfaceFeature {
    public BiomePatch(Context c) {
        super(c);
    }

    @Override
    public String build() {
        BiomeStyle style = context.biomes().pick(rng);
        int radius = Math.max(shape.reachX, shape.reachZ);
        new DomeGarden(buffer, rng).dress(cx, top, cz, radius, style);
        context.biomeAreas().add(new BiomeArea(style.id(), cx, cz, radius + 1, top - shape.maxDepth - 4, top + 24));
        return "Biome island: " + style.id();
    }
}
