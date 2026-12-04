package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/** The single chain of a small island: from the floatstone under its tip straight down to a block in its crater. */
public final class SmallChain extends ChainRig {
    public SmallChain(BlockBuffer buffer, Ground ground, Rng rng, double wear) {
        super(buffer, ground, rng, wear, LinkSpec.SMALL);
    }

    /** Hangs the chain from a point under the island. Returns true if it snapped. */
    public boolean build(double x, double y, double z) {
        int floor = ground.surface((int) Math.round(x), (int) Math.round(z));
        List<double[]> pts = new ArrayList<>();
        for (double py = y; py > floor; py -= 1.0) {
            pts.add(new double[]{x, py, z});
        }
        pts.add(new double[]{x, floor, z});
        return hang(new Polyline(pts), rng.chance(Limits.clamp(1.2 * wear, 0, 0.75))) >= 0;
    }

    @Override
    protected double restHeight() {
        return 1.5;
    }

    @Override
    protected void bolt(double[] at) {
        int x = (int) Math.round(at[0]), y = (int) Math.round(at[1]), z = (int) Math.round(at[2]);
        buffer.box(x - 1, y - 2, z - 1, x + 1, y, z + 1, ChainPainter.METAL);
    }
}
