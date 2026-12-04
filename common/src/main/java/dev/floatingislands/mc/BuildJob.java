package dev.floatingislands.mc;

import dev.floatingislands.core.BlockBuffer;
import dev.floatingislands.core.BuildResult;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Places a generated creation in the world, in five passes:
 * 1. survey: note how high the land and any water stand over every dug column, and find every tree that touches
 *    the build, deciding for each whole tree whether it goes up with its island, stays, or goes with the chunk;
 * 2. lift: copy the real surface (soil and plants) up onto islands that carry the land, then the lifted trees whole;
 * 3. clear what stood over each dug column, refilling it with water up to the old water level where there was water;
 * 4. remove the parts of lifted or removed trees that reach beyond the dug area;
 * 5. place the generated blocks from the bottom up. Holes dug under water fill with water, so anchors sit submerged;
 * 6. place the game structures that stand on the islands (a village, a temple, an End city), chunk by chunk.
 * Every change is saved so it can be undone (unless the snapshot is one made to be discarded, for pregen).
 */
final class BuildJob extends WorldJob {
    private static final int BEDROCK_MARGIN = 5, LIFTED_SOIL = 3, KEPT_ROOTS = 4;
    private static final int UNKNOWN = Integer.MIN_VALUE, CARRIED_HEIGHT = 24;
    private final BlockPos origin;
    private final BuildResult result;
    private final long[] keys;
    private final int[] tops;                      // highest block over each dug column, before anything changed
    private final FluidLevels fluids;
    private final Long2IntOpenHashMap land = new Long2IntOpenHashMap();    // lifted column -> its ground height
    private final Long2IntOpenHashMap rise = new Long2IntOpenHashMap();    // lifted column -> how far it goes up
    private final LongOpenHashSet dug = new LongOpenHashSet(), keptGround = new LongOpenHashSet();
    private final Trees trees;
    private final LongArrayList treeLift = new LongArrayList(), treeRemove = new LongArrayList();
    private final BlockLookup lookup;
    private final Snapshot snapshot;
    private final List<StructureStart> structures;
    private final List<int[]> structureChunks = new ArrayList<>();         // {structure, chunk x, chunk z}, worked out after the blocks
    private int structureStep = -1, grown, stoneStep, stoneKey;
    private final java.util.Set<Long> stoneChunksDone = new java.util.HashSet<>();
    private final List<Object[]> living = new ArrayList<>();               // trees and villagers, done after the blocks
    private java.util.function.Consumer<Snapshot> whenDone;
    private final boolean loot;
    private final BlockState air = Blocks.AIR.defaultBlockState();
    private final BlockState seal;
    private int surveyed, decided = -1, lifted, liftedTree, column, clearY = UNKNOWN, removed, placed;
    private int keptCount, liftedCount, removedCount;

    BuildJob(ServerLevel level, UUID owner, BlockPos origin, BuildResult result, String label) {
        this(level, owner, origin, result, new Snapshot(owner, level.dimension(), label));
    }

    /** With a snapshot that already holds earlier changes (a village placed just before), so undo covers them too. */
    BuildJob(ServerLevel level, UUID owner, BlockPos origin, BuildResult result, Snapshot snapshot) {
        this(level, owner, origin, result, snapshot, List.of());
    }

    /** With game structures to stand on the islands once the blocks are in. */
    BuildJob(ServerLevel level, UUID owner, BlockPos origin, BuildResult result, Snapshot snapshot, List<StructureStart> structures) {
        super(level, owner);
        this.structures = structures;
        this.loot = WorldIslands.settings().lootTables;
        this.fluids = new FluidLevels(level, Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR);
        this.seal = switch (Realms.of(level)) {
            case NETHER -> Blocks.NETHERRACK.defaultBlockState();
            case END -> Blocks.END_STONE.defaultBlockState();
            default -> Blocks.STONE.defaultBlockState();
        };
        this.origin = origin;
        this.result = result;
        this.keys = result.blocks().sortedKeys();
        this.tops = new int[result.dugColumns().size()];
        this.trees = new Trees(level);
        this.lookup = BlockLookup.INSTANCE;
        this.snapshot = snapshot;
        rise.defaultReturnValue(UNKNOWN);
        for (long[] col : result.dugColumns()) {
            dug.add(column(worldX(col[0]), worldZ(col[1])));
        }
        for (long[] l : result.lifts()) {
            rise.put(column(worldX(l[0]), worldZ(l[1])), (int) l[3]);
            land.put(column(worldX(l[0]), worldZ(l[1])), origin.getY() + (int) l[2]);
        }
    }

    @Override
    protected boolean step() {
        if (surveyed < tops.length) {
            survey(surveyed++);
        } else if (decided < 0) {
            decide();
        } else if (lifted < result.lifts().size()) {
            lift(result.lifts().get(lifted++));
        } else if (liftedTree < treeLift.size()) {
            long from = treeLift.getLong(liftedTree++);
            BlockPos to = BlockPos.of(from).above(trees.owner(from).rise);
            if (to.getY() < level.getMaxBuildHeight()) {
                copy(BlockPos.of(from), to);
            }
        } else if (column < tops.length) {
            clearAbove();
        } else if (removed < treeRemove.size()) {
            change(BlockPos.of(treeRemove.getLong(removed++)), air);
        } else if (placed < keys.length) {
            place(keys[placed++]);
        } else if (grown < living.size()) {
            grow(living.get(grown++));
        } else if (structureStep < 0) {
            for (int i = 0; i < structures.size(); i++) {
                BoundingBox box = structures.get(i).getBoundingBox();
                for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
                    for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                        structureChunks.add(new int[]{i, x, z});
                    }
                }
            }
            structureStep = 0;
        } else if (structureStep < structureChunks.size()) {
            placeStructure(structureChunks.get(structureStep++));
        } else if (stoneStep < structureChunks.size()) {
            looseStoneInChunk(structureChunks.get(stoneStep++));
        } else if (stoneKey < keys.length) {
            looseStoneAt(keys[stoneKey++]);
        } else {
            return false;
        }
        return true;
    }

    /** Pass 6: one chunk of one game structure, with every block it changes saved for undo. */
    private void placeStructure(int[] job) {
        StructureStart start = structures.get(job[0]);
        ChunkPos chunk = new ChunkPos(job[1], job[2]);
        BoundingBox column = new BoundingBox(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(), chunk.getMaxBlockX(),
                level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
        LongOpenHashSet cells = new LongOpenHashSet();
        List<BlockState> before = new ArrayList<>();
        LongArrayList order = new LongArrayList();
        if (!snapshot.discarded()) {
            for (StructurePiece piece : start.getPieces()) {
                BoundingBox b = piece.getBoundingBox();
                if (!b.intersects(column)) {
                    continue;
                }
                for (int x = Math.max(b.minX(), column.minX()); x <= Math.min(b.maxX(), column.maxX()); x++) {
                    for (int z = Math.max(b.minZ(), column.minZ()); z <= Math.min(b.maxZ(), column.maxZ()); z++) {
                        for (int y = Math.max(b.minY(), column.minY()); y <= Math.min(b.maxY(), column.maxY()); y++) {
                            long p = BlockPos.asLong(x, y, z);
                            if (cells.add(p)) {
                                order.add(p);
                                before.add(level.getBlockState(BlockPos.of(p)));
                            }
                        }
                    }
                }
            }
        }
        if (!snapshot.discarded()) {                                        // the ring round a town building's basement, saved too
            for (StructurePiece piece : start.getPieces()) {
                GameStructureCatalog.Ground g = GameStructureCatalog.GROUND.get(piece);
                BoundingBox b = piece.getBoundingBox();
                if (g == null || g.layer() <= 0 || !b.inflatedBy(1).intersects(column)) {
                    continue;
                }
                for (int x = Math.max(b.minX() - 1, column.minX()); x <= Math.min(b.maxX() + 1, column.maxX()); x++) {
                    for (int z = Math.max(b.minZ() - 1, column.minZ()); z <= Math.min(b.maxZ() + 1, column.maxZ()); z++) {
                        for (int y = b.minY() - 1; y < b.minY() + g.layer(); y++) {
                            long p = BlockPos.asLong(x, y, z);
                            if (cells.add(p)) {
                                order.add(p);
                                before.add(level.getBlockState(BlockPos.of(p)));
                            }
                        }
                    }
                }
            }
        }
        StructureSweep.underTown(level, start, column, true);               // its ground under it, a basement wrapped in the tree's wood
        it.unimi.dsi.fastutil.longs.LongArrayList air = StructureSweep.airUnder(level, start, column);
        try {
            start.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), column, chunk);
            StructureSweep.underTown(level, start, column, false);          // and no hole left in the floor
            StructureSweep.clear(level, air);                               // nothing hanging below the island
        } catch (RuntimeException e) {
            FloatingIslandsMod.LOG.warn("Could not place part of a structure on an island: {}", e.toString());
        }
        for (int i = 0; i < order.size(); i++) {
            BlockPos p = BlockPos.of(order.getLong(i));
            BlockState now = level.getBlockState(p);
            if (now != before.get(i)) {
                snapshot.record(p.asLong(), before.get(i), now, null);
            }
        }
    }

    /** Called with the snapshot once the build is done, instead of keeping it as a player's latest build (for pregen). */
    BuildJob whenDone(java.util.function.Consumer<Snapshot> action) {
        this.whenDone = action;
        return this;
    }

    /** Pass 1, one dug column: its top, its water level, and any trees standing in or hanging over it. */
    private void survey(int i) {
        long[] col = result.dugColumns().get(i);
        int x = worldX(col[0]), z = worldZ(col[1]);
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
        tops[i] = top;
        fluids.top(x, z);
        for (int y = top; y > floor - 1; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (Trees.isTreePart(level.getBlockState(pos))) {
                trees.find(pos);
            }
        }
    }

    /** Decides each tree's fate as a whole: on a carried island it goes up, rooted in the hole it goes, otherwise it stays. */
    private void decide() {
        int wet = 0;                                                        // only a little water or lava, away from the sea: drain it
        for (long[] col : result.dugColumns()) {
            wet += fluids.top(worldX(col[0]), worldZ(col[1])) != FluidLevels.DRY ? 1 : 0;
        }
        if (wet < WorldIslands.settings().smallFluidShare * Math.max(1, result.dugColumns().size()) && !Realms.watery(level.getBiome(origin))) {
            fluids.drain();
        }
        for (Trees.Tree tree : trees.all()) {
            for (int i = 0; i < tree.bases.size() && tree.fate != Trees.Fate.LIFT; i++) {
                long base = tree.bases.getLong(i), col = column(BlockPos.getX(base), BlockPos.getZ(base));
                if (rise.get(col) != UNKNOWN) {
                    tree.fate = Trees.Fate.LIFT;
                    tree.rise = rise.get(col);
                } else if (dug.contains(col)) {
                    tree.fate = Trees.Fate.REMOVE;
                }
            }
            if (tree.fate == Trees.Fate.KEEP) {
                keptCount++;
                tree.bases.forEach((long base) -> {                                // keep the ground under its trunk
                    for (int d = 1; d <= KEPT_ROOTS; d++) {
                        keptGround.add(BlockPos.offset(base, 0, -d, 0));
                    }
                });
                continue;
            }
            if (tree.fate == Trees.Fate.LIFT) {
                liftedCount++;
                tree.blocks.forEach((long p) -> treeLift.add(p));
            } else {
                removedCount++;
            }
            tree.blocks.forEach((long p) -> {                                      // what reaches beyond the hole is taken away separately
                if (!dug.contains(column(BlockPos.getX(p), BlockPos.getZ(p)))) {
                    treeRemove.add(p);
                }
            });
        }
        treeLift.sort((long a, long b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));   // top down, so nothing copies onto itself
        decided = 1;
    }

    /** Pass 2: copies one column of real ground up onto its island. Trees and water are handled separately. */
    private void lift(long[] l) {
        int x = worldX(l[0]), z = worldZ(l[1]), up = (int) l[3];
        int from = origin.getY() + (int) l[2] - LIFTED_SOIL;
        for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1; y >= from; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.getFluidState().isEmpty() && trees.owner(pos.asLong()) == null && y + up < level.getMaxBuildHeight()) {
                copy(pos, pos.above(up));
            }
        }
    }

    /**
     * Pass 3: clears one block over a dug column, from where the land stood down to the crater's rim. Below the old
     * water level it becomes water instead of air, so a lake keeps its water over the hole. Kept trees are skipped.
     */
    private void clearAbove() {
        long[] col = result.dugColumns().get(column);
        if (clearY == UNKNOWN) {
            clearY = tops[column];
        }
        if (clearY <= origin.getY() + (int) col[2]) {
            column++;
            clearY = UNKNOWN;
            return;
        }
        BlockPos pos = new BlockPos(worldX(col[0]), clearY--, worldZ(col[1]));
        Trees.Tree tree = trees.owner(pos.asLong());
        if (tree == null || tree.fate != Trees.Fate.KEEP) {
            change(pos, fluids.fill(pos.getX(), pos.getY(), pos.getZ(), air));
        }
    }

    /** Pass 5: one generated block. Air under the old water level becomes water; the ground of kept trees stays. */
    private void place(long key) {
        int y = origin.getY() + BlockBuffer.keyY(key);
        if (y < level.getMinBuildHeight() + BEDROCK_MARGIN || y >= level.getMaxBuildHeight()) {
            return;                                                         // never dig through the bottom of the world
        }
        BlockPos pos = new BlockPos(worldX(BlockBuffer.keyX(key)), y, worldZ(BlockBuffer.keyZ(key)));
        String name = result.blocks().blockAt(key);
        BlockState state = Placing.resolve(name, lookup.get(name), pos);
        if (state.isAir()) {
            Trees.Tree tree = trees.owner(pos.asLong());
            if (keptGround.contains(pos.asLong()) || tree != null && tree.fate == Trees.Fate.KEEP) {
                return;
            }
            state = fluids.fill(pos.getX(), y, pos.getZ(), state);
            if (state.isAir() && y <= origin.getY() && touchesLooseFluid(pos)) {
                state = seal;                                               // keep cave water and lava from pouring into the hole
            }
        }
        change(pos, state);
        Placing.after(level, pos, state, name, loot, level.getRandom());    // loot tables, and water set flowing
        if (Placing.needsLevel(name)) {
            living.add(new Object[]{pos, name});
        }
    }

    /** Pass 5b: one tree grown from any mod, or one villager added, with what it changed saved for undo. */
    private void grow(Object[] job) {
        BlockPos at = (BlockPos) job[0];
        String name = (String) job[1];
        java.util.Map<BlockPos, BlockState> before = new java.util.HashMap<>();
        boolean tree = "tree".equals(BlockLookup.note(name));
        if (tree) {
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, 0, -4), at.offset(4, 18, 4))) {
                before.put(p.immutable(), level.getBlockState(p));
            }
        } else if ("furniture".equals(BlockLookup.note(name))) {           // a furniture piece (and any part it sets beside it)
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 2, 1))) {
                before.put(p.immutable(), level.getBlockState(p));
            }
        }
        Placing.lastVillager = null;
        boolean furniture = "furniture".equals(BlockLookup.note(name));
        net.minecraft.world.phys.AABB near = new net.minecraft.world.phys.AABB(at).inflate(2);
        java.util.Set<java.util.UUID> there = new java.util.HashSet<>();
        if (furniture) {
            level.getEntities((net.minecraft.world.entity.Entity) null, near, e -> true).forEach(e -> there.add(e.getUUID()));
        }
        Placing.living(level, level.getChunkSource().getGenerator(), at, name, level.getRandom());
        if (furniture) {                                                    // a seat or such the piece brought: undo takes it too
            for (net.minecraft.world.entity.Entity e : level.getEntities((net.minecraft.world.entity.Entity) null, near, e -> true)) {
                if (!there.contains(e.getUUID()) && !(e instanceof net.minecraft.world.entity.player.Player)) {
                    snapshot.recordEntity(e.getUUID());
                }
            }
        }
        if (Placing.lastVillager != null) {
            snapshot.recordEntity(Placing.lastVillager);
        }
        before.forEach((p, was) -> {
            BlockState now = level.getBlockState(p);
            if (now != was) {
                snapshot.record(p.asLong(), was, now, null);
            }
        });
    }

    /**
     * True if water or lava from outside the build sits next to this cell (a cave, an aquifer, a lava pocket). Left
     * open, it would pour into the hole after the build, and where water meets lava the game makes new stone that undo
     * knows nothing about.
     */
    private boolean touchesLooseFluid(BlockPos pos) {
        for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
            BlockPos n = pos.relative(d);
            if (!level.getFluidState(n).isEmpty() && fluids.fill(n.getX(), n.getY(), n.getZ(), air).isAir()) {
                return true;
            }
        }
        return false;
    }

    /** Copies a block and whatever it holds (a chest's contents or loot, a sign's text) to another place. */
    private void copy(BlockPos from, BlockPos to) {
        BlockState state = level.getBlockState(from);
        BlockEntity be = level.getBlockEntity(from);
        CompoundTag data = be == null ? null : be.saveWithoutMetadata(level.registryAccess());
        change(to, state);
        if (data != null) {
            BlockEntity copy = level.getBlockEntity(to);
            if (copy != null) {
                copy.loadWithComponents(data, level.registryAccess());
                copy.setChanged();
            }
        }
    }

    /** Animals and villagers that stood on carried land go up with it. */
    private void liftEntities() {
        if (rise.isEmpty()) {
            return;
        }
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE, low = Integer.MAX_VALUE;
        for (long[] l : result.lifts()) {
            minX = Math.min(minX, worldX(l[0]));
            maxX = Math.max(maxX, worldX(l[0]));
            minZ = Math.min(minZ, worldZ(l[1]));
            maxZ = Math.max(maxZ, worldZ(l[1]));
            low = Math.min(low, origin.getY() + (int) l[2]);
        }
        AABB box = new AABB(minX, low - 4, minZ, maxX + 1, low + 80, maxZ + 1);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player))) {
            long col = column((int) Math.floor(e.getX()), (int) Math.floor(e.getZ()));
            int up = rise.get(col);
            if (up != UNKNOWN && e.getY() <= land.get(col) + CARRIED_HEIGHT) {
                e.teleportTo(e.getX(), e.getY() + up, e.getZ());
            }
        }
    }

    /** Small groups of blocks the structures left hanging in the air, in each structure chunk (see {@link LooseBlocks}). */
    private void looseStoneInChunk(int[] job) {
        if (!stoneChunksDone.add(column(job[1], job[2]))) {
            return;
        }
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int[] other : structureChunks) {
            if (other[1] == job[1] && other[2] == job[2]) {
                BoundingBox box = structures.get(other[0]).getBoundingBox();
                minY = Math.min(minY, box.minY() - 3);
                maxY = Math.max(maxY, box.maxY() + 3);
            }
        }
        minY = Math.max(minY, level.getMinBuildHeight() + 1);
        maxY = Math.min(maxY, level.getMaxBuildHeight() - 2);
        BoundingBox scan = new BoundingBox(job[1] << 4, minY, job[2] << 4, (job[1] << 4) + 15, maxY, (job[2] << 4) + 15);
        LooseBlocks.sweep(level, scan, scan.inflatedBy(32), (pos, state) -> change(pos, state));
    }

    /** A block of the build itself left on its own in the air. */
    private void looseStoneAt(long key) {
        int y = origin.getY() + BlockBuffer.keyY(key);
        if (y > level.getMinBuildHeight() && y < level.getMaxBuildHeight() - 1) {
            BlockPos pos = new BlockPos(worldX(BlockBuffer.keyX(key)), y, worldZ(BlockBuffer.keyZ(key)));
            if (LooseBlocks.lone(level, pos)) {
                for (long g : LooseBlocks.hanging(level, List.of(pos.asLong()), new BoundingBox(pos).inflatedBy(16))) {
                    change(BlockPos.of(g), air);
                }
                change(pos, air);
            }
        }
    }

    private void change(BlockPos pos, BlockState state) {
        BlockState was = level.getBlockState(pos);
        if (was != state) {
            snapshot.record(pos.asLong(), was, state, replace(pos, state, QUIET));
        }
    }

    private int worldX(long x) {
        return origin.getX() + (int) x;
    }

    private int worldZ(long z) {
        return origin.getZ() + (int) z;
    }

    private static long column(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    @Override
    protected double progress() {
        double done = surveyed * 3.0 + lifted * 10.0 + liftedTree + column * 5.0 + removed + placed + Math.max(0, structureStep) * 400.0 + stoneStep * 100.0 + stoneKey * 0.2;
        return done / Math.max(1, tops.length * 8.0 + result.lifts().size() * 10.0 + treeLift.size() + treeRemove.size() + keys.length
                + structureChunks.size() * 500.0 + keys.length * 0.2);
    }

    @Override
    protected String verb() {
        return "Building";
    }

    @Override
    protected void finished(JobRunner runner) {
        liftEntities();
        BiomePainter.paint(level, origin.getX(), origin.getY(), origin.getZ(), result.biomes(), snapshot);
        if (whenDone != null) {
            whenDone.accept(snapshot);
            return;
        }
        runner.remember(snapshot);
        String treesLine = liftedCount + keptCount + removedCount == 0 ? ""
                : " Trees: " + liftedCount + " carried up, " + keptCount + " left standing, " + removedCount + " taken with the chunk.";
        tell(Component.literal("Done: " + snapshot.label + ". " + snapshot.changes() + " blocks changed." + treesLine + " ")
                .withStyle(ChatFormatting.GREEN).append(Chat.button("[Undo]", "/fislands undo")));
    }
}
