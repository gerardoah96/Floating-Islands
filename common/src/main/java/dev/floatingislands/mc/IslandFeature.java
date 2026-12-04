package dev.floatingislands.mc;

import com.mojang.serialization.Codec;
import dev.floatingislands.core.BlockBuffer;
import dev.floatingislands.core.Realm;
import dev.floatingislands.core.WorldPlanner;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Runs once in every chunk of the overworld, the Nether and the End as it generates, after the chunk's villages and
 * other surface structures and before its trees and plants. It finds every island that reaches into this chunk (from
 * the planner) and paints this chunk's slice of each, in the same order as the build
 * command: lift the real ground (and anything standing on it) onto carried islands, clear the holes (keeping water and
 * lava at their old level), place the generated blocks, then change the biome inside biome domes.
 */
final class IslandFeature extends Feature<NoneFeatureConfiguration> {
    private static final int LIFTED_SOIL = 3, BEDROCK_MARGIN = 5;
    private static final int FLAGS = Block.UPDATE_CLIENTS;

    IslandFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (!WorldIslands.settings().exploreMode) {
            return false;                                                   // islands come from /fislands pregen instead
        }
        Realm realm = Realms.of(level.getLevel());
        WorldPlanner planner = WorldIslands.planner(level.getSeed(), realm);
        int minX = ctx.origin().getX() & ~15, minZ = ctx.origin().getZ() & ~15;
        List<Creation> creations = new ArrayList<>();
        for (WorldPlanner.Site site : planner.sitesNear(minX, minZ, minX + 15, minZ + 15)) {
            if (realm == Realm.OVERWORLD && ContinentSite.crowds(site.x(), site.z())) {
                continue;                                                   // the floating continent has this sky to itself
            }
            Creation c = WorldIslands.creation(site, ctx, realm);
            if (c != null) {
                creations.add(c);
            }
        }
        if (realm == Realm.OVERWORLD) {
            creations.addAll(ContinentSite.creations(minX, minZ));          // the continent's pieces over this chunk, islands before roots
        }
        for (Creation c : creations) {
            paint(ctx, c, minX, minZ);
        }
        return !creations.isEmpty();
    }

    static void paint(FeaturePlaceContext<NoneFeatureConfiguration> ctx, Creation c, int minX, int minZ) {
        WorldGenLevel level = ctx.level();
        Creation.Slice slice = c.slice(minX >> 4, minZ >> 4);
        if (slice == null) {
            placeStructures(ctx, c, minX, minZ);
            return;
        }
        FluidLevels fluids = new FluidLevels(level, Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG);
        if (c.drain) {
            fluids.drain();                                                 // its little water or lava goes with the land
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Long2IntOpenHashMap rise = new Long2IntOpenHashMap(), ground = new Long2IntOpenHashMap();
        for (long[] l : slice.lifts()) {                                    // 1. carry the ground up, and all that stands on it
            int x = c.originX + (int) l[0], z = c.originZ + (int) l[1], up = (int) l[3];
            int from = c.originY + (int) l[2] - LIFTED_SOIL;
            fluids.top(x, z);
            rise.put(column(x, z), up);
            ground.put(column(x, z), c.originY + (int) l[2]);
            for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1; y >= from; y--) {
                BlockState state = level.getBlockState(pos.set(x, y, z));
                if (!state.isAir() && state.getFluidState().isEmpty() && y + up < level.getMaxBuildHeight()) {
                    copy(level, new BlockPos(x, y, z), new BlockPos(x, y + up, z), state);
                }
            }
        }
        if (!rise.isEmpty()) {
            liftEntities(level.getChunk(minX >> 4, minZ >> 4), rise, ground);
        }
        for (long[] col : slice.dug()) {                                    // 2. clear the holes, keeping water and lava
            int x = c.originX + (int) col[0], z = c.originZ + (int) col[1], base = c.originY + (int) col[2];
            fluids.top(x, z);
            for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1; y > base; y--) {
                level.setBlock(pos.set(x, y, z), fluids.fill(x, y, z, Blocks.AIR.defaultBlockState()), FLAGS);
            }
        }
        BlockLookup lookup = BlockLookup.INSTANCE;
        long[] keys = slice.blocks();
        short[] ids = slice.ids();
        boolean loot = WorldIslands.settings().lootTables;
        List<Object[]> living = new ArrayList<>();
        for (int i = 0; i < keys.length; i++) {                             // 3. the generated blocks, bottom up
            long key = keys[i];
            int y = c.originY + BlockBuffer.keyY(key);
            if (y < level.getMinBuildHeight() + BEDROCK_MARGIN || y >= level.getMaxBuildHeight()) {
                continue;
            }
            int x = c.originX + BlockBuffer.keyX(key), z = c.originZ + BlockBuffer.keyZ(key);
            String name = c.palette[ids[i]];
            BlockState state = Placing.resolve(name, lookup.get(name), pos.set(x, y, z));
            if (state.isAir()) {
                state = fluids.fill(x, y, z, state);
            }
            level.setBlock(pos.set(x, y, z), state, FLAGS);
            Placing.after(level, pos.immutable(), state, name, loot, ctx.random());   // loot tables, and water set flowing
            if (Placing.needsLevel(name)) {
                living.add(new Object[]{pos.immutable(), name});
            }
        }
        for (Object[] l : living) {                                         // trees from any mod, and villagers
            Placing.living(level, ctx.chunkGenerator(), (BlockPos) l[0], (String) l[1], ctx.random());
        }
        BiomePainter.paint(level, level.getLevel().getChunkSource().randomState().sampler(), minX >> 4, minZ >> 4, c.originX, c.originY, c.originZ,
                c.biomes);                                                  // 4. biome domes and biome islands
        placeStructures(ctx, c, minX, minZ);                                // 5. villages, temples, End cities... on the islands
    }

    /** Places this chunk's part of the game structures on the islands (a village's streets follow its carried land). */
    private static void placeStructures(FeaturePlaceContext<NoneFeatureConfiguration> ctx, Creation c, int minX, int minZ) {
        if (c.structures.isEmpty()) {
            return;
        }
        WorldGenLevel level = ctx.level();
        BoundingBox chunk = new BoundingBox(minX, level.getMinBuildHeight(), minZ, minX + 15, level.getMaxBuildHeight() - 1, minZ + 15);
        StructureManager structures = level.getLevel().structureManager();
        if (level instanceof WorldGenRegion region) {
            structures = structures.forWorldGenRegion(region);
        }
        for (StructureStart start : c.structures) {
            if (!start.getBoundingBox().intersects(chunk)) {
                continue;
            }
            try {
                StructureSweep.underTown(level, start, chunk, true);
                it.unimi.dsi.fastutil.longs.LongArrayList air = StructureSweep.airUnder(level, start, chunk);
                start.placeInChunk(level, structures, ctx.chunkGenerator(), ctx.random(), chunk, new ChunkPos(minX >> 4, minZ >> 4));
                StructureSweep.underTown(level, start, chunk, false);
                StructureSweep.clear(level, air);                           // nothing hanging below the island
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not place part of a structure on an island: {}", e.toString());
            }
        }
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;           // then anything left hanging in the air round them
        for (StructureStart start : c.structures) {
            if (start.getBoundingBox().intersects(chunk)) {
                minY = Math.min(minY, start.getBoundingBox().minY() - 3);
                maxY = Math.max(maxY, start.getBoundingBox().maxY() + 3);
            }
        }
        if (minY <= maxY) {
            minY = Math.max(minY, level.getMinBuildHeight() + 1);
            maxY = Math.min(maxY, level.getMaxBuildHeight() - 2);
            // only groups clear of the chunk's edge: past it, the next chunk's part of a building may not be placed yet
            BoundingBox inside = new BoundingBox(minX + 1, minY - 1, minZ + 1, minX + 14, maxY + 1, minZ + 14);
            try {
                LooseBlocks.sweep(level, new BoundingBox(minX + 1, minY, minZ + 1, minX + 14, maxY, minZ + 14), inside,
                        (pos, state) -> level.setBlock(pos, state, FLAGS));
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not clear loose blocks on an island: {}", e.toString());
            }
        }
    }

    private static void copy(WorldGenLevel level, BlockPos from, BlockPos to, BlockState state) {
        BlockEntity be = level.getBlockEntity(from);
        CompoundTag data = be == null ? null : be.saveWithoutMetadata(level.registryAccess());
        level.setBlock(to, state, FLAGS);
        if (data != null) {
            BlockEntity copy = level.getBlockEntity(to);
            if (copy != null) {
                copy.loadWithComponents(data, level.registryAccess());
            }
        }
    }

    /** Villagers, golems and animals spawned with this chunk's structures go up with the land they stand on. */
    private static void liftEntities(ChunkAccess chunk, Long2IntOpenHashMap rise, Long2IntOpenHashMap ground) {
        if (!(chunk instanceof ProtoChunk proto)) {
            return;
        }
        for (CompoundTag entity : proto.getEntities()) {
            ListTag at = entity.getList("Pos", Tag.TAG_DOUBLE);
            if (at.size() < 3) {
                continue;
            }
            long col = column((int) Math.floor(at.getDouble(0)), (int) Math.floor(at.getDouble(2)));
            if (rise.containsKey(col) && at.getDouble(1) <= ground.get(col) + 24) {
                at.set(1, DoubleTag.valueOf(at.getDouble(1) + rise.get(col)));
            }
        }
    }

    private static long column(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
