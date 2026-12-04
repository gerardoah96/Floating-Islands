package dev.floatingislands.mc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Small groups of blocks left hanging in the air, touching nothing bigger: a stray cobblestone, a cube of stone a
 * structure left behind. Each group of up to {@link #MOST} blocks (joined face to face, water and lava counting as
 * joined) that lies wholly inside the area is taken away. A group holding a light, a chain, a torch or lantern, the
 * Poke Ball marks (concrete), glass or anything with a block entity (a chest) is always left.
 */
final class LooseBlocks {
    static final int MOST = 400;

    private LooseBlocks() {
    }

    /**
     * Sweeps the cells of {@code scan}; a group reaching outside {@code area} (where the world may not be built yet) is
     * left alone. {@code set} takes the block's place (so the build can record what it changes). Returns how many went.
     */
    static int sweep(LevelAccessor level, BoundingBox scan, BoundingBox area, BiConsumer<BlockPos, BlockState> set) {
        Set<Long> seen = new HashSet<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int removed = 0;
        for (int x = scan.minX(); x <= scan.maxX(); x++) {
            for (int z = scan.minZ(); z <= scan.maxZ(); z++) {
                for (int y = scan.minY(); y <= scan.maxY(); y++) {
                    long key = BlockPos.asLong(x, y, z);
                    if (seen.contains(key)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (state.isAir() || !state.getFluidState().isEmpty() || plant(state)) {
                        continue;
                    }
                    List<Long> group = group(level, key, area, seen);
                    if (group != null) {
                        List<Long> hanging = hanging(level, group, area);   // the vines and such growing on it go with it
                        for (long g : group) {
                            set.accept(BlockPos.of(g), Blocks.AIR.defaultBlockState());
                        }
                        for (long g : hanging) {
                            set.accept(BlockPos.of(g), Blocks.AIR.defaultBlockState());
                        }
                        removed += group.size() + hanging.size();
                    }
                }
            }
        }
        return removed;
    }

    /** The group joined to a block, or null when it is big, reaches outside the area, or holds something kept. */
    private static List<Long> group(LevelAccessor level, long start, BoundingBox area, Set<Long> seen) {
        List<Long> group = new ArrayList<>();
        List<Long> todo = new ArrayList<>();
        Set<Long> mine = new HashSet<>();
        todo.add(start);
        mine.add(start);
        boolean keep = false;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        while (!todo.isEmpty() && !keep) {
            long key = todo.remove(todo.size() - 1);
            BlockPos p = BlockPos.of(key);
            if (!area.isInside(p) || group.size() >= MOST) {
                keep = true;                                                // too big, or not all of it can be seen
                break;
            }
            group.add(key);
            BlockState state = level.getBlockState(p);
            keep |= kept(level, p, state);
            for (Direction d : Direction.values()) {
                long next = BlockPos.offset(key, d);
                if (mine.contains(next)) {
                    continue;
                }
                BlockState n = level.getBlockState(at.set(next));
                if (plant(n)) {
                    continue;                                               // vines and such hold nothing up
                }
                if (!n.isAir() && seen.contains(next)) {
                    keep = true;                                            // joined to a group already left standing
                } else if (!n.isAir()) {
                    mine.add(next);
                    todo.add(next);
                }
            }
        }
        seen.addAll(mine);
        return keep ? null : group;
    }

    /** True for a single block with air on all six sides, not one that is always kept. */
    static boolean lone(LevelAccessor level, BlockPos p) {
        BlockState state = level.getBlockState(p);
        if (state.isAir() || !state.getFluidState().isEmpty() || kept(level, p, state)) {
            return false;
        }
        for (Direction d : Direction.values()) {
            BlockState n = level.getBlockState(p.relative(d));
            if (!n.isAir() && !plant(n)) {
                return false;
            }
        }
        return true;
    }

    /** Plants that grow on a block and hold nothing up: vines, lichen, hanging roots, moss carpet, cobwebs. */
    static boolean plant(BlockState state) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.contains("vine") || id.equals("glow_lichen") || id.equals("hanging_roots") || id.equals("moss_carpet")
                || id.equals("sculk_vein") || id.equals("cobweb") || id.equals("pale_hanging_moss");
    }

    /**
     * The plants growing on a group (and hanging on from them), up to a hundred and twenty-eight: a strand that also
     * grows on something else stays.
     */
    static List<Long> hanging(LevelAccessor level, List<Long> group, BoundingBox area) {
        Set<Long> mine = new HashSet<>(group);
        List<Long> out = new ArrayList<>(), todo = new ArrayList<>();
        Set<Long> looked = new HashSet<>();
        for (long g : group) {
            for (Direction d : Direction.values()) {
                todo.add(BlockPos.offset(g, d));
            }
        }
        while (!todo.isEmpty() && out.size() < 128) {
            long key = todo.remove(todo.size() - 1);
            BlockPos p = BlockPos.of(key);
            if (mine.contains(key) || !looked.add(key) || !area.isInside(p) || !plant(level.getBlockState(p))) {
                continue;
            }
            boolean elsewhere = false;
            for (Direction d : Direction.values()) {
                long next = BlockPos.offset(key, d);
                BlockState n = level.getBlockState(BlockPos.of(next));
                elsewhere |= !n.isAir() && !plant(n) && !mine.contains(next)
                        || d == Direction.UP && plant(n) && !out.contains(next);   // hanging from a strand above
            }
            if (elsewhere) {
                continue;                                                   // it grows on something else too
            }
            out.add(key);
            for (Direction d : Direction.values()) {
                if (d != Direction.UP) {                                    // down and along, never up a strand
                    todo.add(BlockPos.offset(key, d));
                }
            }
        }
        return out;
    }

    private static boolean kept(LevelAccessor level, BlockPos p, BlockState state) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return state.getLightEmission() > 0 || level.getBlockEntity(p) != null || id.contains("chain") || id.contains("torch")
                || id.contains("lantern") || id.contains("concrete") || id.contains("glass") || id.contains("lamp") || id.contains("light");
    }
}
