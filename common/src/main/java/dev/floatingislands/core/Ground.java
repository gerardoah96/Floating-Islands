package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/** The ground as it will be once the craters are dug: the real land, lowered wherever a crater cuts into it. */
public final class Ground {
    private final Terrain terrain;
    private final List<Crater> craters = new ArrayList<>();

    public Ground(Terrain terrain) {
        this.terrain = terrain;
    }

    public void add(Crater crater) {
        craters.add(crater);
    }

    public Terrain terrain() {
        return terrain;
    }

    public boolean isDug(int x, int z) {
        for (Crater c : craters) {
            if (c.dugDepth(x, z) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Height of the top solid block at a column, relative to the build's ground level. */
    public int surface(int x, int z) {
        int h = terrain.height(x, z);
        for (Crater c : craters) {
            int d = c.dugDepth(x, z);
            if (d > 0) {
                h = Math.min(h, c.base() - d);
            }
        }
        return h;
    }
}
