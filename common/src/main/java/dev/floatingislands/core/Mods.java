package dev.floatingislands.core;

/**
 * Which optional mods are installed, as far as the generator needs to know. The game side sets these when the server
 * starts; the checks set them as they like. Everything Cobblemon (battle courts, Poke Ball marks, the root hall's
 * Pokemon buildings) is left out without Cobblemon, so the mod works on its own and alongside any other mods.
 */
public final class Mods {
    /** Cobblemon is installed. */
    public static volatile boolean cobblemon;

    private Mods() {
    }
}
