package dev.floatingislands.core;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;

/**
 * A structure baked from the original datapack generator and shipped inside the mod: every block relative to the
 * island's top block at the centre (y = 1 is the first layer above the top), plus where floors can be cut out and
 * which columns hold stairs that must stay walkable. Loaded once and shared.
 */
public final class Prefab {
    /** A column that holds a spiral stair, kept walkable until the structure is very old. */
    public record Zone(int x, int z, double r) {
    }

    /** A dome island: its centre, its top layer, its radius, and the direction of its door (toward the keep). */
    public record Dome(int x, int z, int top, int radius, double doorX, double doorZ) {
    }

    public final String[] palette;
    public final short[] xs, ys, zs, ids;
    public final int floor, top, cutOne, cutTwo, cavity;
    public final Zone[] stairs;
    public final Dome[] domes;
    private static Prefab keep;

    private Prefab(DataInputStream in) throws IOException {
        byte[] magic = new byte[4];
        in.readFully(magic);
        if (!new String(magic).equals("FCP3")) {
            throw new IOException("not a Floating Islands prefab");
        }
        floor = in.readInt();
        top = in.readInt();
        cutOne = in.readInt();
        cutTwo = in.readInt();
        cavity = in.readInt();
        stairs = new Zone[in.readInt()];
        for (int i = 0; i < stairs.length; i++) {
            stairs[i] = new Zone(in.readInt(), in.readInt(), in.readInt() / 10.0);
        }
        domes = new Dome[in.readInt()];
        for (int i = 0; i < domes.length; i++) {
            domes[i] = new Dome(in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt() / 100.0, in.readInt() / 100.0);
        }
        palette = new String[in.readInt()];
        for (int i = 0; i < palette.length; i++) {
            palette[i] = in.readUTF();
        }
        int n = in.readInt();
        xs = new short[n];
        ys = new short[n];
        zs = new short[n];
        ids = new short[n];
        for (int i = 0; i < n; i++) {
            xs[i] = in.readShort();
            ys[i] = in.readShort();
            zs[i] = in.readShort();
            ids[i] = in.readShort();
        }
    }

    public int size() {
        return xs.length;
    }

    /** Where a cut of the given number of floors starts (counted up from the island top), or -1 for no cut. */
    public int cutFrom(int floors) {
        return floors == 1 ? cutOne : floors == 2 ? cutTwo : -1;
    }

    /** The castle and keep, with its four domes. */
    public static synchronized Prefab keep() {
        if (keep == null) {
            keep = load("/floatingislands/prefabs/keep.bin.gz");
        }
        return keep;
    }

    private static Prefab load(String path) {
        try (InputStream raw = Prefab.class.getResourceAsStream(path)) {
            if (raw == null) {
                throw new IOException("missing " + path);
            }
            return new Prefab(new DataInputStream(new GZIPInputStream(raw, 1 << 16)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
