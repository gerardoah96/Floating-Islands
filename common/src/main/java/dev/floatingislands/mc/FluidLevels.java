package dev.floatingislands.mc;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

/**
 * Remembers how high water or lava stood in each column before a build changed it, so holes dug under a lake, the sea
 * or a lava sea fill back up with the same fluid (and anchors sit submerged). Shared by the build command and world
 * generation. Each column is read the first time it is asked about, which must be before the build touches it.
 */
final class FluidLevels {
    static final int DRY = Integer.MIN_VALUE + 1;
    private static final int UNKNOWN = Integer.MIN_VALUE;
    private final LevelReader level;
    private final Heightmap.Types surface, floor;
    private final Long2IntOpenHashMap top = new Long2IntOpenHashMap();
    private final LongOpenHashSet lava = new LongOpenHashSet();

    FluidLevels(LevelReader level, Heightmap.Types surface, Heightmap.Types floor) {
        this.level = level;
        this.surface = surface;
        this.floor = floor;
        top.defaultReturnValue(UNKNOWN);
    }

    /** The highest fluid block in a column, or DRY. */
    int top(int x, int z) {
        long key = column(x, z);
        int known = top.get(key);
        if (known != UNKNOWN) {
            return known;
        }
        int high = level.getHeight(surface, x, z) - 1, low = level.getHeight(floor, x, z) - 1, found = DRY;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = high; y > low && found == DRY; y--) {
            FluidState f = level.getFluidState(pos.set(x, y, z));
            if (f.is(FluidTags.WATER) || f.is(FluidTags.LAVA)) {
                found = y;
                if (f.is(FluidTags.LAVA)) {
                    lava.add(key);
                }
            }
        }
        top.put(key, found);
        return found;
    }

    private boolean drained;

    /** From now on emptied cells stay empty: the little water or lava there was is taken away with the land. */
    void drain() {
        drained = true;
    }

    /** What an emptied cell becomes: the column's fluid if it is under the old fluid level, otherwise the given block. */
    BlockState fill(int x, int y, int z, BlockState otherwise) {
        if (drained) {
            return otherwise;
        }
        int t = top(x, z);
        if (t == DRY || y > t) {
            return otherwise;
        }
        return lava.contains(column(x, z)) ? Blocks.LAVA.defaultBlockState() : Blocks.WATER.defaultBlockState();
    }

    private static long column(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
