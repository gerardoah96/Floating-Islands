package dev.floatingislands.mc;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Finds whole trees in the world, so a build can move or keep a tree in one piece instead of cutting it. A tree is
 * its connected logs, the leaves that grow from those logs, and what hangs on them (vines, cocoa, bee nests).
 * Leaves are shared out between neighbouring trees by which trunk is nearest, so a forest does not count as one tree.
 */
final class Trees {
    /** What happens to a tree: carried up with its island, left standing on the ground, or removed with the chunk. */
    enum Fate {
        LIFT, KEEP, REMOVE
    }

    /** One tree: every block in it, and the trunk blocks that stand on the ground. */
    static final class Tree {
        final LongOpenHashSet blocks = new LongOpenHashSet();
        final LongArrayList bases = new LongArrayList();
        Fate fate = Fate.KEEP;
        int rise;
    }

    private static final int MAX_LOGS = 3000, LEAF_REACH = 6, SEARCH_REACH = 7;
    private final ServerLevel level;
    private final Long2ObjectOpenHashMap<Tree> owner = new Long2ObjectOpenHashMap<>();
    private final List<Tree> all = new ArrayList<>();

    Trees(ServerLevel level) {
        this.level = level;
    }

    List<Tree> all() {
        return all;
    }

    /** The tree a block belongs to, or null if it is not part of a tree. */
    Tree owner(long pos) {
        return owner.get(pos);
    }

    static boolean isTreePart(BlockState state) {
        return isLog(state) || isLeaf(state) || isHanging(state);
    }

    /** Finds and remembers the whole tree that this block is part of. Returns null for leaves with no trunk nearby. */
    Tree find(BlockPos pos) {
        long key = pos.asLong();
        Tree known = owner.get(key);
        if (known != null) {
            return known;
        }
        BlockState state = level.getBlockState(pos);
        long log = isLog(state) ? key : isLeaf(state) || isHanging(state) ? nearestLog(key) : Long.MIN_VALUE;
        if (log == Long.MIN_VALUE) {
            return null;
        }
        Tree claimed = owner.get(log);
        return claimed != null ? claimed : grow(log);
    }

    /** Searches outward through leaves (and vines) for the closest log. */
    private long nearestLog(long start) {
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        LongOpenHashSet seen = new LongOpenHashSet();
        queue.enqueue(start);
        seen.add(start);
        for (int step = 0; step <= SEARCH_REACH && !queue.isEmpty(); step++) {
            for (int n = queue.size(); n > 0; n--) {
                long at = queue.dequeueLong();
                for (long next : faces(at)) {
                    if (!seen.add(next)) {
                        continue;
                    }
                    BlockState s = level.getBlockState(BlockPos.of(next));
                    if (isLog(s)) {
                        return next;
                    }
                    if (isLeaf(s) || isHanging(s)) {
                        queue.enqueue(next);
                    }
                }
            }
        }
        return Long.MIN_VALUE;
    }

    /** Collects the tree that grows from a log: all touching logs, then the leaves and hangings around them. */
    private Tree grow(long start) {
        Tree tree = new Tree();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        LongArrayList logs = new LongArrayList();
        queue.enqueue(start);
        tree.blocks.add(start);
        int lowest = Integer.MAX_VALUE;
        while (!queue.isEmpty() && logs.size() < MAX_LOGS) {             // logs touch on faces, edges or corners
            long at = queue.dequeueLong();
            logs.add(at);
            lowest = Math.min(lowest, BlockPos.getY(at));
            int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        long next = BlockPos.asLong(x + dx, y + dy, z + dz);
                        if (!tree.blocks.contains(next) && !owner.containsKey(next) && isLog(level.getBlockState(BlockPos.of(next)))) {
                            tree.blocks.add(next);
                            queue.enqueue(next);
                        }
                    }
                }
            }
        }
        for (int i = 0; i < logs.size(); i++) {
            long log = logs.getLong(i);
            if (BlockPos.getY(log) == lowest) {
                tree.bases.add(log);
            }
        }
        LongArrayFIFOQueue grow = new LongArrayFIFOQueue();                 // leaves, one step further from the trunk at a time
        logs.forEach((long p) -> grow.enqueue(p));
        for (int step = 1; step <= LEAF_REACH && !grow.isEmpty(); step++) {
            for (int n = grow.size(); n > 0; n--) {
                for (long next : faces(grow.dequeueLong())) {
                    if (tree.blocks.contains(next) || owner.containsKey(next)) {
                        continue;
                    }
                    BlockState s = level.getBlockState(BlockPos.of(next));
                    if (isLeaf(s) || isHanging(s)) {
                        tree.blocks.add(next);
                        grow.enqueue(next);
                    }
                }
            }
        }
        LongArrayList hanging = new LongArrayList();                        // long vines keep going down past the leaves
        tree.blocks.forEach((long p) -> {
            if (isHanging(level.getBlockState(BlockPos.of(p)))) {
                hanging.add(p);
            }
        });
        for (int i = 0; i < hanging.size(); i++) {
            long below = BlockPos.asLong(BlockPos.getX(hanging.getLong(i)), BlockPos.getY(hanging.getLong(i)) - 1, BlockPos.getZ(hanging.getLong(i)));
            if (!tree.blocks.contains(below) && !owner.containsKey(below) && isHanging(level.getBlockState(BlockPos.of(below)))) {
                tree.blocks.add(below);
                hanging.add(below);
            }
        }
        tree.blocks.forEach((long p) -> owner.put(p, tree));
        all.add(tree);
        return tree;
    }

    private static long[] faces(long p) {
        int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
        return new long[]{BlockPos.asLong(x + 1, y, z), BlockPos.asLong(x - 1, y, z), BlockPos.asLong(x, y + 1, z),
                BlockPos.asLong(x, y - 1, z), BlockPos.asLong(x, y, z + 1), BlockPos.asLong(x, y, z - 1)};
    }

    private static boolean isLog(BlockState s) {
        return s.is(BlockTags.LOGS);
    }

    private static boolean isLeaf(BlockState s) {
        return s.is(BlockTags.LEAVES);
    }

    private static boolean isHanging(BlockState s) {
        return s.is(Blocks.VINE) || s.is(Blocks.COCOA) || s.is(Blocks.BEE_NEST) || s.is(Blocks.MANGROVE_PROPAGULE)
                || s.is(Blocks.MANGROVE_ROOTS);
    }
}
