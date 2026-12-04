package dev.floatingislands.mc;

import dev.floatingislands.core.IslandClass;
import dev.floatingislands.core.IslandPlan;
import dev.floatingislands.core.IslandType;
import dev.floatingislands.core.Limits;
import dev.floatingislands.core.Rng;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** One player's answers to the build questions so far. A null field has not been answered yet. */
final class BuildSession {
    ServerLevel level;
    BlockPos origin;                 // the centre of the build, at ground level
    Rng rng;
    long seed;
    IslandClass islandClass;
    Integer age, variance, extraHeight;
    int[] size;
    int depth;
    IslandType type;

    /** The position fixes the seed: the same world, spot and answers always give the same island. */
    void place(ServerLevel level, BlockPos origin) {
        this.level = level;
        this.origin = origin;
        this.seed = level.getSeed() ^ (origin.asLong() * 0x9E3779B97F4A7C15L);
        this.rng = new Rng(seed).fork("answers");
    }

    void size(int x, int z) {
        size = Limits.clampSize(islandClass, x, z);
        depth = IslandPlan.rollDepth(islandClass, size[0], size[1], new Rng(seed).fork("depth"));
    }

    int minTop() {
        return Limits.minTop(islandClass, depth);
    }

    /** The highest the island top may sit above the ground and still leave the given room under the height limit. */
    int highestTop(int roomAbove) {
        return Realms.ceilingY(level) - origin.getY() - roomAbove;
    }

    /** True if the type can be fully built here, even at its shortest and at the lowest allowed height. */
    boolean fits(IslandType t) {
        return highestTop(t.minHeight) >= minTop();
    }

    /** How far above the minimum height this type may be raised. */
    int maxExtraHeight() {
        return Math.max(0, highestTop(type.minHeight) - minTop());
    }

    IslandPlan plan() {
        return new IslandPlan(islandClass, type, age, size[0], size[1], depth, variance / 100.0, minTop() + extraHeight, seed, Realms.of(level));
    }
}
