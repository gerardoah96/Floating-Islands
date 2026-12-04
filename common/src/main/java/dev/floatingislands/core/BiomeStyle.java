package dev.floatingislands.core;

/**
 * How to dress a piece of land so it looks like a biome: its top block and the soil under it, the plants scattered on
 * it, the wood its trees are made of (null for none), cactus instead of trees, and whether snow lies on it. The game
 * side works this out from each biome's tags and climate, so modded biomes get a sensible look too.
 */
public record BiomeStyle(String id, String top, String under, String[] plants, String wood, boolean cactus, boolean snow,
                         double trees, double plantShare) {
}
