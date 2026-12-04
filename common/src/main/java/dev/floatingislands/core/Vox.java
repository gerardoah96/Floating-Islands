package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A scratch set of blocks for building one structure before it is aged and placed. Clearing a cell removes it.
 *
 * Stored as a packed open-addressing table (like the block buffer), so a very big structure (the floating continent's
 * world tree) stays small in memory: about 10 bytes a cell instead of a hash map's 70 or so.
 */
final class Vox {
    private static final short EMPTY = 0, REMOVED = 1;
    private long[] keys = new long[1 << 10];
    private short[] values = new short[1 << 10];
    private int used, live;
    private final List<String> palette = new ArrayList<>();
    private final Map<String, Short> ids = new HashMap<>();

    /** Called for each cell, with its key (see {@link BlockBuffer#key}) and block. */
    interface Cell {
        void accept(long key, String block);
    }

    Vox() {
        palette.add(null);
        palette.add(null);
    }

    void put(int x, int y, int z, String block) {
        if (used * 2 >= keys.length) {
            grow();
        }
        Short id = ids.get(block);
        if (id == null) {
            id = (short) palette.size();
            palette.add(block);
            ids.put(block, id);
        }
        long key = BlockBuffer.key(x, y, z);
        int slot = slot(key);
        if (values[slot] == EMPTY) {
            keys[slot] = key;
            used++;
        }
        if (values[slot] <= REMOVED) {
            live++;
        }
        values[slot] = id;
    }

    void clear(int x, int y, int z) {
        int slot = slot(BlockBuffer.key(x, y, z));
        if (values[slot] > REMOVED) {
            values[slot] = REMOVED;
            live--;
        }
    }

    boolean has(int x, int y, int z) {
        return values[slot(BlockBuffer.key(x, y, z))] > REMOVED;
    }

    String get(int x, int y, int z) {
        short v = values[slot(BlockBuffer.key(x, y, z))];
        return v > REMOVED ? palette.get(v) : null;
    }

    int size() {
        return live;
    }

    /** Every cell, in no particular (but always the same) order. */
    void forEach(Cell action) {
        for (int i = 0; i < keys.length; i++) {
            if (values[i] > REMOVED) {
                action.accept(keys[i], palette.get(values[i]));
            }
        }
    }

    private int slot(long key) {
        long h = key ^ (key >>> 31);                                        // mixed differently from the block buffer, so copying
        h *= 0xBF58476D1CE4E5B9L;                                           // one into the other in table order does not cluster
        h ^= h >>> 29;
        int mask = keys.length - 1;
        int i = (int) (h >>> (64 - Integer.numberOfTrailingZeros(keys.length))) & mask;
        while (values[i] != EMPTY && keys[i] != key) {
            i = (i + 1) & mask;
        }
        return i;
    }

    private void grow() {
        long[] oldKeys = keys;
        short[] oldValues = values;
        int size = live * 2 >= oldKeys.length / 2 ? oldKeys.length * 2 : oldKeys.length;   // only tombstones: rehash in place
        keys = new long[size];
        values = new short[size];
        used = 0;
        for (int i = 0; i < oldKeys.length; i++) {
            if (oldValues[i] > REMOVED) {
                int slot = slot(oldKeys[i]);
                keys[slot] = oldKeys[i];
                values[slot] = oldValues[i];
                used++;
            }
        }
    }
}
