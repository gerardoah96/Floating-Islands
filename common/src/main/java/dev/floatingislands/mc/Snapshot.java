package dev.floatingislands.mc;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Everything a build changed, in the order it changed it: for each block, what was there before and what the build
 * put there. Undo walks this backwards to put the world back exactly as it was.
 *
 * A snapshot made to be discarded (islands built by /fislands pregen when undo copies are off) only counts the changes,
 * so a whole map of islands does not fill the server's memory. Kept pregen snapshots are saved to disk instead.
 */
final class Snapshot {
    final UUID owner;
    final ResourceKey<Level> dimension;
    final String label;
    private final boolean discard;
    private int changes;
    private final LongArrayList positions = new LongArrayList();
    private final IntArrayList before = new IntArrayList(), after = new IntArrayList();
    private final List<BlockState> palette = new ArrayList<>();
    private final Reference2IntOpenHashMap<BlockState> ids = new Reference2IntOpenHashMap<>();
    private final Long2ObjectOpenHashMap<CompoundTag> blockEntities = new Long2ObjectOpenHashMap<>();
    /**
     * For a floating continent: the undo copies of its pieces, saved to disk one by one as each was built (it is far too
     * big to keep in memory), in the order they were built. Null for an ordinary build.
     */
    List<Path> parts;

    /** Villagers and other creatures the build added, removed again by undo. */
    private final List<UUID> entities = new ArrayList<>();

    void recordEntity(UUID id) {
        if (!discard) {
            entities.add(id);
        }
    }

    List<UUID> entities() {
        return entities;
    }

    /** The biome each changed 4-block biome cell had before the build, keyed by its cell position. */
    private final Long2ObjectOpenHashMap<Holder<Biome>> biomes = new Long2ObjectOpenHashMap<>();

    Snapshot(UUID owner, ResourceKey<Level> dimension, String label) {
        this(owner, dimension, label, false);
    }

    Snapshot(UUID owner, ResourceKey<Level> dimension, String label, boolean discard) {
        this.owner = owner;
        this.dimension = dimension;
        this.label = label;
        this.discard = discard;
        ids.defaultReturnValue(-1);
    }

    /** Positions already recorded by a survey before anything was placed: their first state is already kept. */
    private long[] known;

    /** Ends a survey: from now on, positions it already recorded are not recorded again. */
    void seal() {
        known = positions.toLongArray();
        java.util.Arrays.sort(known);
    }

    void record(long pos, BlockState was, BlockState now, CompoundTag blockEntity) {
        changes++;
        if (discard || known != null && java.util.Arrays.binarySearch(known, pos) >= 0) {
            return;
        }
        positions.add(pos);
        before.add(id(was));
        after.add(id(now));
        if (blockEntity != null && !blockEntities.containsKey(pos)) {
            blockEntities.put(pos, blockEntity);
        }
    }

    /** Notes a biome cell's biome before it is changed (only the first time, so the real original is kept). */
    void recordBiome(int qx, int qy, int qz, Holder<Biome> was) {
        long key = BlockPos.asLong(qx, qy, qz);
        if (!discard && !biomes.containsKey(key)) {
            biomes.put(key, was);
        }
    }

    boolean discarded() {
        return discard;
    }

    Long2ObjectOpenHashMap<Holder<Biome>> biomes() {
        return biomes;
    }

    /** How many blocks were changed (also counted when the snapshot is discarded). */
    int changes() {
        return changes;
    }

    int size() {
        return positions.size();
    }

    long pos(int i) {
        return positions.getLong(i);
    }

    BlockState before(int i) {
        return palette.get(before.getInt(i));
    }

    BlockState after(int i) {
        return palette.get(after.getInt(i));
    }

    CompoundTag blockEntity(long pos) {
        return blockEntities.get(pos);
    }

    private int id(BlockState state) {
        int id = ids.getInt(state);
        if (id < 0) {
            id = palette.size();
            palette.add(state);
            ids.put(state, id);
        }
        return id;
    }

    /** Saves the snapshot to a compressed file, so a pregen island can be undone after a restart. */
    void save(Path file) throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", dimension.location().toString());
        tag.putString("label", label);
        ListTag states = new ListTag();
        palette.forEach(s -> states.add(NbtUtils.writeBlockState(s)));
        tag.put("palette", states);
        tag.put("positions", new LongArrayTag(positions.toLongArray()));
        tag.putIntArray("before", before.toIntArray());
        tag.putIntArray("after", after.toIntArray());
        ListTag entities = new ListTag();
        blockEntities.forEach((pos, data) -> {
            CompoundTag e = new CompoundTag();
            e.putLong("pos", pos);
            e.put("data", data);
            entities.add(e);
        });
        tag.put("blockEntities", entities);
        ListTag cells = new ListTag();
        biomes.forEach((pos, biome) -> biome.unwrapKey().ifPresent(k -> {
            CompoundTag c = new CompoundTag();
            c.putLong("pos", pos);
            c.putString("biome", k.location().toString());
            cells.add(c);
        }));
        tag.put("biomes", cells);
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(tag, file);
    }

    /** Reads a snapshot saved by {@link #save}. */
    static Snapshot load(Path file, ServerLevel level) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        Snapshot s = new Snapshot(new UUID(0, 0), level.dimension(), tag.getString("label"));
        HolderGetter<Block> blocks = level.holderLookup(Registries.BLOCK);
        ListTag states = tag.getList("palette", Tag.TAG_COMPOUND);
        for (int i = 0; i < states.size(); i++) {
            s.id(NbtUtils.readBlockState(blocks, states.getCompound(i)));
        }
        for (long p : tag.getLongArray("positions")) {
            s.positions.add(p);
        }
        for (int v : tag.getIntArray("before")) {
            s.before.add(v);
        }
        for (int v : tag.getIntArray("after")) {
            s.after.add(v);
        }
        ListTag entities = tag.getList("blockEntities", Tag.TAG_COMPOUND);
        for (int i = 0; i < entities.size(); i++) {
            s.blockEntities.put(entities.getCompound(i).getLong("pos"), entities.getCompound(i).getCompound("data"));
        }
        Registry<Biome> registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        ListTag cells = tag.getList("biomes", Tag.TAG_COMPOUND);
        for (int i = 0; i < cells.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(cells.getCompound(i).getString("biome"));
            Holder<Biome> b = id == null ? null : registry.getHolder(ResourceKey.create(Registries.BIOME, id)).orElse(null);
            if (b != null) {
                s.biomes.put(cells.getCompound(i).getLong("pos"), b);
            }
        }
        s.changes = s.positions.size();
        return s;
    }
}
