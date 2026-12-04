package dev.floatingislands.core;

/** A round part of the world whose real biome is changed: a column of radius r around (x, z), from yMin to yMax. */
public record BiomeArea(String biome, int x, int z, int r, int yMin, int yMax) {
    public boolean contains(int px, int py, int pz) {
        return py >= yMin && py <= yMax && (long) (px - x) * (px - x) + (long) (pz - z) * (pz - z) <= (long) r * r;
    }
}
