package dev.floatingislands.mc;

import dev.floatingislands.core.Realm;
import dev.floatingislands.core.Terrain;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The land as the world generator will make it, read from the terrain noise. It works for any column, even in chunks
 * that do not exist yet, so a whole island can be planned while only one chunk is being generated. Heights are of the
 * solid ground, under any water; in the Nether, of the floor (or the lava sea) rather than the roof.
 *
 * Reading one column from the noise is slow, so ordinary heights are estimated between columns sampled every 4
 * blocks; only the ground a carried island copies is read exactly, column by column.
 */
final class NoiseTerrain implements Terrain {
    private static final int UNKNOWN = Integer.MIN_VALUE, NETHER_SEARCH_FROM = 110, STEP = 4;
    private final ChunkGenerator generator;
    private final LevelHeightAccessor heights;
    private final RandomState random;
    private final Realm realm;
    private final int originX, originY, originZ;
    private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();

    NoiseTerrain(ChunkGenerator generator, LevelHeightAccessor heights, RandomState random, Realm realm, int originX, int originY, int originZ) {
        this.generator = generator;
        this.heights = heights;
        this.random = random;
        this.realm = realm;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        known.defaultReturnValue(UNKNOWN);
    }

    /** World Y of the top solid block at a column (the floor, in the Nether). */
    static int groundY(ChunkGenerator generator, LevelHeightAccessor heights, RandomState random, Realm realm, int x, int z) {
        if (realm != Realm.NETHER) {
            return generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, heights, random) - 1;
        }
        NoiseColumn column = generator.getBaseColumn(x, z, heights, random);
        int y = Math.min(NETHER_SEARCH_FROM, heights.getMaxBuildHeight() - 1);
        while (y > heights.getMinBuildHeight() && !column.getBlock(y).isAir()) {
            y--;                                                            // out of the roof
        }
        while (y > heights.getMinBuildHeight() && (column.getBlock(y).isAir() || !column.getBlock(y).getFluidState().isEmpty())) {
            y--;                                                            // down through the open cavern and any lava
        }
        return y;
    }

    @Override
    public synchronized int exact(int x, int z) {
        long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        int h = known.get(key);
        if (h == UNKNOWN) {
            h = groundY(generator, heights, random, realm, originX + x, originZ + z) - originY;
            known.put(key, h);
        }
        return h;
    }

    /** An estimate from the four sampled columns around this one (sampled on a world-aligned 4-block grid). */
    @Override
    public synchronized int height(int x, int z) {
        int wx = originX + x, wz = originZ + z;
        int gx = Math.floorDiv(wx, STEP) * STEP, gz = Math.floorDiv(wz, STEP) * STEP;
        double fx = (wx - gx) / (double) STEP, fz = (wz - gz) / (double) STEP;
        int ax = gx - originX, az = gz - originZ;
        double a = exact(ax, az), b = exact(ax + STEP, az), c = exact(ax, az + STEP), d = exact(ax + STEP, az + STEP);
        return (int) Math.round(a * (1 - fx) * (1 - fz) + b * fx * (1 - fz) + c * (1 - fx) * fz + d * fx * fz);
    }

    @Override
    public int water(int x, int z) {
        if (realm != Realm.OVERWORLD) {
            return 0;
        }
        int ground = height(x, z) + originY, sea = generator.getSeaLevel() - 1;
        return Math.max(0, sea - ground);
    }

    @Override
    public boolean real() {
        return true;
    }
}
