package dev.floatingislands.mc;

import dev.floatingislands.core.BiomeArea;
import dev.floatingislands.core.BlockBuffer;
import dev.floatingislands.core.BuildResult;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * One generated island ready to be painted into the world chunk by chunk: its blocks, holes and lifted columns,
 * sorted by the chunk they fall in so each chunk finds its share quickly. It keeps only what painting needs (block
 * positions and small palette numbers), not the generator's working data, so several can stay in memory at once.
 */
final class Creation {
    /** One chunk's share: its block positions (bottom up) with their palette numbers, dug columns and lifted columns. */
    record Slice(long[] blocks, short[] ids, List<long[]> dug, List<long[]> lifts) {
    }

    final int originX, originY, originZ;
    final String[] palette;
    final List<BiomeArea> biomes;
    final List<String> summary;
    final int cells;
    /** Game structures standing on the islands (a village, a temple, an End city...), already moved onto them. */
    final List<StructureStart> structures;
    /** True if the dug-out land is left dry (away from oceans, rivers and beaches), not filled back with its bit of water. */
    final boolean drain;
    private final Long2ObjectOpenHashMap<Slice> slices = new Long2ObjectOpenHashMap<>();

    Creation(BuildResult result, int originX, int originY, int originZ, List<StructureStart> structures, boolean drain) {
        this.structures = structures;
        this.drain = drain;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.biomes = result.biomes();
        this.summary = result.summary();
        BlockBuffer buffer = result.blocks();
        Map<String, Short> ids = new HashMap<>();
        List<String> names = new ArrayList<>();
        Long2ObjectOpenHashMap<LongArrayList> keys = new Long2ObjectOpenHashMap<>();
        Long2ObjectOpenHashMap<ShortArrayList> values = new Long2ObjectOpenHashMap<>();
        long[] sorted = buffer.sortedKeys();
        this.cells = sorted.length;
        for (long key : sorted) {
            long chunk = chunk(BlockBuffer.keyX(key), BlockBuffer.keyZ(key));
            String name = buffer.blockAt(key);
            Short id = ids.get(name);
            if (id == null) {
                id = (short) names.size();
                names.add(name);
                ids.put(name, id);
            }
            keys.computeIfAbsent(chunk, k -> new LongArrayList()).add(key);
            values.computeIfAbsent(chunk, k -> new ShortArrayList()).add(id.shortValue());
        }
        this.palette = names.toArray(new String[0]);
        Long2ObjectOpenHashMap<List<long[]>> dug = new Long2ObjectOpenHashMap<>(), lifts = new Long2ObjectOpenHashMap<>();
        for (long[] col : result.dugColumns()) {
            dug.computeIfAbsent(chunk((int) col[0], (int) col[1]), k -> new ArrayList<>()).add(col);
        }
        for (long[] l : result.lifts()) {
            lifts.computeIfAbsent(chunk((int) l[0], (int) l[1]), k -> new ArrayList<>()).add(l);
        }
        LongArrayList all = new LongArrayList();
        keys.keySet().forEach((long k) -> all.add(k));
        dug.keySet().forEach((long k) -> all.add(k));
        lifts.keySet().forEach((long k) -> all.add(k));
        for (int i = 0; i < all.size(); i++) {
            long k = all.getLong(i);
            if (!slices.containsKey(k)) {
                LongArrayList b = keys.get(k);
                ShortArrayList v = values.get(k);
                slices.put(k, new Slice(b == null ? new long[0] : b.toLongArray(), v == null ? new short[0] : v.toShortArray(),
                        dug.getOrDefault(k, List.of()), lifts.getOrDefault(k, List.of())));
            }
        }
    }

    Slice slice(int chunkX, int chunkZ) {
        return slices.get(ChunkPos.asLong(chunkX, chunkZ));
    }

    private long chunk(int x, int z) {
        return ChunkPos.asLong((originX + x) >> 4, (originZ + z) >> 4);
    }
}
