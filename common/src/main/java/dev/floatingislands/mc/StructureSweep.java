package dev.floatingislands.mc;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Keeps a structure on its island. Some mods' structures send supports down from their floors until they meet the
 * ground (pillars, stilts, walls), which under a floating island means all the way down to the land below. Before a
 * structure is placed, the open air under it is noted, column by column; afterwards anything that appeared there is
 * taken away again, so nothing hangs below the island.
 */
final class StructureSweep {
    private static final int DEEPEST = 512;

    private StructureSweep() {
    }

    /** The air under the structure's pieces, inside the area: from just under each column's lowest piece down to the first block. */
    static LongArrayList airUnder(WorldGenLevel level, StructureStart start, BoundingBox area) {
        java.util.Map<Long, Integer> lowest = new java.util.HashMap<>();
        for (StructurePiece piece : start.getPieces()) {
            BoundingBox b = piece.getBoundingBox();
            for (int x = Math.max(b.minX() - 1, area.minX()); x <= Math.min(b.maxX() + 1, area.maxX()); x++) {
                for (int z = Math.max(b.minZ() - 1, area.minZ()); z <= Math.min(b.maxZ() + 1, area.maxZ()); z++) {
                    long col = BlockPos.asLong(x, 0, z);
                    lowest.merge(col, b.minY(), Math::min);
                }
            }
        }
        LongArrayList air = new LongArrayList();
        int floor = level.getMinBuildHeight();
        for (var e : lowest.entrySet()) {
            int x = BlockPos.getX(e.getKey()), z = BlockPos.getZ(e.getKey()), low = e.getValue();
            for (int y = low - 1; y >= Math.max(floor, low - DEEPEST); y--) {
                BlockPos p = new BlockPos(x, y, z);
                if (!level.getBlockState(p).isAir()) {
                    break;
                }
                air.add(p.asLong());
            }
        }
        return air;
    }

    /**
     * The root hall's town pieces (see {@link GameStructureCatalog#GROUND}). Before placing, a basement under the floor is
     * wrapped in the tree's own wood (round its sides and under it, so it looks grown into the tree). After placing:
     * any hole the piece left in the floor is filled with the floor's planks, and where its ground on the floor is dirt
     * or grass, the two layers of the floor under that become dirt too (they are the tree's wood elsewhere).
     */
    static void underTown(WorldGenLevel level, StructureStart start, BoundingBox area, boolean before) {
        for (StructurePiece piece : start.getPieces()) {
            GameStructureCatalog.Ground g = GameStructureCatalog.GROUND.get(piece);
            BoundingBox b = piece.getBoundingBox();
            if (g == null || !b.inflatedBy(1).intersects(area)) {
                continue;
            }
            int floor = b.minY() + g.layer();                               // its ground layer is the floor's top
            if (before) {                                                   // its whole space cleared first: nothing left over in it
                for (int x = Math.max(b.minX(), area.minX()); x <= Math.min(b.maxX(), area.maxX()); x++) {
                    for (int z = Math.max(b.minZ(), area.minZ()); z <= Math.min(b.maxZ(), area.maxZ()); z++) {
                        for (int y = b.minY(); y <= b.maxY(); y++) {
                            BlockPos at = new BlockPos(x, y, z);
                            if (!level.getBlockState(at).isAir()) {
                                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                            }
                        }
                    }
                }
                if (g.layer() > 0 && g.layer() <= GameStructureCatalog.MAX_BASEMENT) {
                    var wood = BlockLookup.INSTANCE.get(woodOf(level, new BlockPos(b.minX() - 2, floor, b.minZ() - 2)));
                    for (int x = Math.max(b.minX() - 1, area.minX()); x <= Math.min(b.maxX() + 1, area.maxX()); x++) {
                        for (int z = Math.max(b.minZ() - 1, area.minZ()); z <= Math.min(b.maxZ() + 1, area.maxZ()); z++) {
                            boolean rim = x < b.minX() || x > b.maxX() || z < b.minZ() || z > b.maxZ();
                            for (int y = b.minY() - 1; y < floor; y++) {
                                BlockPos at = new BlockPos(x, y, z);
                                if ((rim || y < b.minY()) && !level.getBlockState(at).isSolidRender(level, at)) {   // round it and under it only
                                    level.setBlock(at, wood, Block.UPDATE_CLIENTS);
                                }
                            }
                        }
                    }
                }
                continue;
            }
            var planks = BlockLookup.INSTANCE.get(woodOf(level, new BlockPos(b.minX() - 2, floor, b.minZ() - 2)).replace("_wood", "_planks")
                    .replace("_hyphae", "_planks"));
            var dirt = Blocks.DIRT.defaultBlockState();
            for (int x = Math.max(b.minX(), area.minX()); x <= Math.min(b.maxX(), area.maxX()); x++) {
                for (int z = Math.max(b.minZ(), area.minZ()); z <= Math.min(b.maxZ(), area.maxZ()); z++) {
                    for (int y = b.minY(); y <= b.maxY(); y++) {                // no cobwebs left in it
                        BlockPos at = new BlockPos(x, y, z);
                        if (level.getBlockState(at).is(Blocks.COBWEB)) {
                            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                        }
                    }
                    BlockPos low = new BlockPos(x, floor, z);
                    var top = level.getBlockState(low);
                    if (top.isAir() && level.getBlockState(low.below()).isSolidRender(level, low.below())) {
                        level.setBlock(low, planks, Block.UPDATE_CLIENTS);  // no hole in the floor (a stairwell or basement stays open)
                    } else if (soil(top)) {
                        for (int k = 1; k <= 2; k++) {                      // dirt on top: the two layers under it dirt too (else wood)
                            BlockPos under = low.below(k);
                            if (!level.getBlockState(under).isAir()) {
                                level.setBlock(under, dirt, Block.UPDATE_CLIENTS);
                            }
                        }
                    }
                }
            }
        }
    }

    /** True for ground a plant grows in: grass, dirt, podzol, moss, mud, a path. */
    private static boolean soil(net.minecraft.world.level.block.state.BlockState s) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return id.equals("grass_block") || id.endsWith("dirt") || id.equals("podzol") || id.equals("mycelium") || id.equals("moss_block")
                || id.equals("mud") || id.equals("dirt_path") || id.equals("farmland");
    }

    /** The tree's wood, going by the floor beside a building (its planks' own wood), dark oak if that cannot be told. */
    private static String woodOf(WorldGenLevel level, BlockPos beside) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(beside).getBlock()).getPath();
        if (id.equals("crimson_planks") || id.equals("warped_planks")) {
            return id.replace("_planks", "_hyphae");
        }
        return id.endsWith("_planks") ? id.replace("_planks", "_wood") + "|dark_oak_wood" : "dark_oak_wood";
    }

    /** Takes away whatever the structure put where there was open air under it. Returns how many blocks. */
    static int clear(WorldGenLevel level, LongArrayList air) {
        int n = 0;
        for (int i = 0; i < air.size(); i++) {
            BlockPos p = BlockPos.of(air.getLong(i));
            if (!level.getBlockState(p).isAir()) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                n++;
            }
        }
        return n;
    }
}
