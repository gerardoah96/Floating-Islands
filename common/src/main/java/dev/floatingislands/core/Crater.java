package dev.floatingislands.core;

import java.util.List;

/**
 * The hole an island was torn from: the inverse of the island's own chunk, same footprint and profile, plus a
 * ragged lip. It is taken from the island as it was when new, and older craters have partly filled in again.
 * Depths are counted down from "base", the ground level at the crater's centre.
 */
public final class Crater {
    private final IslandShape shape;
    private final int cx, cz, base;
    private final double fill;

    public Crater(IslandShape pristine, int cx, int cz, int base, double wear) {
        this.shape = pristine;
        this.cx = cx;
        this.cz = cz;
        this.base = base;
        this.fill = 1 - 0.5 * wear;
    }

    public int base() {
        return base;
    }

    /** How far below the base the hole goes at a column, 0 outside it. */
    public int dugDepth(int x, int z) {
        int dx = x - cx, dz = z - cz;
        if (Math.abs(dx) > shape.reachX + 3 || Math.abs(dz) > shape.reachZ + 3) {
            return 0;
        }
        int d = shape.depthAt(dx, dz);
        if (d > 0) {
            return Math.max(1, (int) Math.round(d * fill));
        }
        double u = shape.norm(dx, dz, 2.5);
        return u <= 1 ? (shape.norm(dx, dz, 1.2) <= 1 ? 2 : 1) : 0;
    }

    /**
     * Carves the hole, and records each dug column as {x, z, base} so the game side can also clear whatever stands
     * above the base there (a hill, trees, a building).
     */
    public void paint(BlockBuffer buffer, List<long[]> columns, Materials materials, double wear, Realm realm) {
        for (int dx = -shape.reachX - 3; dx <= shape.reachX + 3; dx++) {
            for (int dz = -shape.reachZ - 3; dz <= shape.reachZ + 3; dz++) {
                int x = cx + dx, z = cz + dz, d = dugDepth(x, z);
                if (d == 0) {
                    continue;
                }
                for (int y = base; y > base - d; y--) {
                    buffer.set(x, y, z, BlockBuffer.AIR);
                }
                if (wear > 0.3 && materials.hash(x, base - d, z) < wear) {  // old craters have grown over
                    buffer.set(x, base - d, z, realm.regrowth(materials.hash(z, d, x) < 0.2));
                }
                columns.add(new long[]{x, z, base});
            }
        }
    }
}
