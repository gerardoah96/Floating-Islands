package dev.floatingislands.mc;

import dev.floatingislands.core.Realm;
import dev.floatingislands.core.Terrain;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Reads the real land from the world for the build command: the height of the top ground block at a column, looking
 * past trees, leaves and water. In the Nether (under a roof) it looks for the floor below the build's centre instead
 * of the roof. Answers are remembered, so each column is only looked up once, before the build changes anything.
 */
final class WorldTerrain implements Terrain {
    private static final int UNKNOWN = Integer.MIN_VALUE, SEARCH_ABOVE = 24;
    private final ServerLevel level;
    private final BlockPos origin;
    private final Realm realm;
    private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    WorldTerrain(ServerLevel level, BlockPos origin) {
        this.level = level;
        this.origin = origin;
        this.realm = Realms.of(level);
        known.defaultReturnValue(UNKNOWN);
    }

    @Override
    public int height(int x, int z) {
        long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        int h = known.get(key);
        if (h == UNKNOWN) {
            h = groundY(origin.getX() + x, origin.getZ() + z) - origin.getY();
            known.put(key, h);
        }
        return h;
    }

    /** Reads every column of a square now, before something is built there (used before a village is placed). */
    void remember(int minX, int minZ, int maxX, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                height(x, z);
            }
        }
    }

    /** The same remembered land, with heights measured from another centre. */
    Terrain centredOn(BlockPos centre) {
        int dx = centre.getX() - origin.getX(), dy = centre.getY() - origin.getY(), dz = centre.getZ() - origin.getZ();
        return new Terrain() {
            @Override
            public int height(int x, int z) {
                return WorldTerrain.this.height(x + dx, z + dz) - dy;
            }

            @Override
            public boolean real() {
                return true;
            }
        };
    }

    @Override
    public boolean real() {
        return true;
    }

    /** World Y of the top ground block: under any water, and under any tree standing on it. */
    private int groundY(int x, int z) {
        int y;
        if (realm == Realm.NETHER) {                                        // from a little above the centre, down to the floor
            y = Math.min(origin.getY() + SEARCH_ABOVE, Realms.ceilingY(level));
            while (y > level.getMinBuildHeight() && !level.getBlockState(cursor.set(x, y, z)).isAir()) {
                y--;
            }
        } else {
            y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
        }
        while (y > level.getMinBuildHeight() && notGround(level.getBlockState(cursor.set(x, y, z)))) {
            y--;
        }
        return y;
    }

    private static boolean notGround(BlockState state) {
        return state.isAir() || !state.getFluidState().isEmpty() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES);
    }
}
