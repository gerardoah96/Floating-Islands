package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A sparse set of blocks, relative to the build's centre. X and Z are offsets from the centre, Y is the offset
 * from the ground level. A later write to the same cell wins, and "air" carves.
 *
 * Stored as a packed open-addressing table so a full-size island (millions of cells) stays small in memory.
 */
public final class BlockBuffer {
    public static final String AIR = "air";
    private static final int XZ_BITS = 26, XZ_OFFSET = 1 << (XZ_BITS - 1), Y_OFFSET = 1024;      // y from -1024 to 1023, kept below the sign bit
    private static final long XZ_MASK = (1L << XZ_BITS) - 1;

    private long[] keys = new long[1 << 12];
    private short[] values = new short[1 << 12];
    private int size;
    private final List<String> palette = new ArrayList<>();
    private final Map<String, Short> ids = new HashMap<>();

    public BlockBuffer() {
        palette.add(null);                                   // id 0 marks an empty slot
    }

    /** Y sits in the top bits, so sorting the keys sorts the cells from the bottom up. */
    public static long key(int x, int y, int z) {
        return ((long) (y + Y_OFFSET) << (2 * XZ_BITS)) | ((long) (x + XZ_OFFSET) << XZ_BITS) | (z + XZ_OFFSET);
    }

    public static int keyX(long key) {
        return (int) ((key >>> XZ_BITS) & XZ_MASK) - XZ_OFFSET;
    }

    public static int keyY(long key) {
        return (int) (key >>> (2 * XZ_BITS)) - Y_OFFSET;
    }

    public static int keyZ(long key) {
        return (int) (key & XZ_MASK) - XZ_OFFSET;
    }

    public void set(int x, int y, int z, String block) {
        if (size * 2 >= keys.length) {
            grow();
        }
        Short id = ids.get(block);
        if (id == null) {
            id = (short) palette.size();
            palette.add(block);
            ids.put(block, id);
        }
        long key = key(x, y, z);
        int slot = slot(key);
        if (values[slot] == 0) {
            keys[slot] = key;
            size++;
        }
        values[slot] = id;
    }

    /** The block at a cell, or null if nothing was painted there. */
    public String get(int x, int y, int z) {
        return palette.get(values[slot(key(x, y, z))]);
    }

    public void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
                for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                    set(x, y, z, block);
                }
            }
        }
    }

    public int size() {
        return size;
    }

    /** Every painted cell's key, sorted from the bottom up. */
    public long[] sortedKeys() {
        long[] out = new long[size];
        int n = 0;
        for (int i = 0; i < keys.length; i++) {
            if (values[i] != 0) {
                out[n++] = keys[i];
            }
        }
        Arrays.sort(out);
        return out;
    }

    /** A copy without the cells that are plain air (for builds in open sky, where air has nothing to carve). */
    public BlockBuffer withoutAir() {
        BlockBuffer out = new BlockBuffer();
        for (long key : sortedKeys()) {                                     // in position order, not table order
            String b = blockAt(key);
            if (!b.equals(AIR) && !b.equals("cave_air")) {
                out.set(keyX(key), keyY(key), keyZ(key), b);
            }
        }
        return out;
    }

    public String blockAt(long key) {
        return palette.get(values[slot(key)]);
    }

    private int slot(long key) {
        long h = key * 0x9E3779B97F4A7C15L;
        int mask = keys.length - 1;
        int i = (int) (h >>> (64 - Integer.numberOfTrailingZeros(keys.length))) & mask;   // the top bits: all of them used, however big
        while (values[i] != 0 && keys[i] != key) {
            i = (i + 1) & mask;
        }
        return i;
    }

    private void grow() {
        long[] oldKeys = keys;
        short[] oldValues = values;
        keys = new long[oldKeys.length * 2];
        values = new short[oldKeys.length * 2];
        for (int i = 0; i < oldKeys.length; i++) {
            if (oldValues[i] != 0) {
                int slot = slot(oldKeys[i]);
                keys[slot] = oldKeys[i];
                values[slot] = oldValues[i];
            }
        }
    }
}
