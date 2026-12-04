package dev.floatingislands.mc;

import dev.floatingislands.core.Realm;
import net.minecraft.world.level.Level;

/** Which realm a dimension is (modded dimensions with a roof count as Nether-like), and how high islands may go in it. */
final class Realms {
    private Realms() {
    }

    static Realm of(Level level) {
        if (level.dimension() == Level.NETHER) {
            return Realm.NETHER;
        }
        if (level.dimension() == Level.END) {
            return Realm.END;
        }
        return level.dimensionType().hasCeiling() ? Realm.NETHER : Realm.OVERWORLD;
    }

    /** True for biomes that are water: oceans, rivers and beaches (their water stays when land is dug out there). */
    static boolean watery(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return biome.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || biome.is(net.minecraft.tags.BiomeTags.IS_DEEP_OCEAN)
                || biome.is(net.minecraft.tags.BiomeTags.IS_RIVER) || biome.is(net.minecraft.tags.BiomeTags.IS_BEACH);
    }

    /** The highest Y a build may reach: under the bedrock roof in the Nether, the build limit elsewhere. */
    static int ceilingY(Level level) {
        return level.dimensionType().hasCeiling() ? level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 8 : level.getMaxBuildHeight() - 1;
    }
}
