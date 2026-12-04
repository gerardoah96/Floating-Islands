package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A high island with a ring-shaped lake round a small central island. Four channels run from the lake to the island's
 * edge, one on each side, and spill off it as waterfalls; each falls onto a medium island below (built by the island
 * builder). The central island and the wide rim round the lake are left flat and open, with room for a large town.
 * Low bridges cross the channels so the rim can be walked all the way round.
 *
 * Water marked "#flow" is told to start flowing once it is placed; that is what sends it over the edge.
 */
final class WaterfallLake extends SurfaceFeature {
    /** Water that must start flowing as soon as it is placed (the end of a channel, at the island's edge). */
    static final String FLOWING = "water#flow";
    private static final double RING_IN = 0.20, RING_OUT = 0.45;

    WaterfallLake(Context c) {
        super(c);
    }

    /**
     * Where the four channels leave the island, as {x, z, outward x, outward z} relative to the island's centre: the
     * last island cell along each direction. The same seed always gives the same four.
     */
    static List<double[]> exits(IslandShape shape, long seed) {
        Rng rng = new Rng(seed).fork("waterfalls");
        double base = rng.uniform(0, Math.PI / 2);
        List<double[]> out = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            double a = base + k * Math.PI / 2, ux = Math.cos(a), uz = Math.sin(a);
            int edge = 0;
            while (edge < 400 && shape.depthAt((int) Math.round(ux * (edge + 1)), (int) Math.round(uz * (edge + 1))) > 0) {
                edge++;
            }
            out.add(new double[]{ux * edge, uz * edge, ux, uz});
        }
        return out;
    }

    @Override
    public String build() {
        double half = Math.min(shape.sizeX, shape.sizeZ) / 2.0;
        double r1 = half * RING_IN, r2 = half * RING_OUT, mid = (r1 + r2) / 2, width = (r2 - r1) / 2;
        int reach = (int) Math.ceil(r2) + 1;
        for (int dx = -reach; dx <= reach; dx++) {                          // the ring lake
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < r1 || d > r2) {
                    continue;
                }
                double t = 1 - Math.abs(d - mid) / width;                   // 0 at the shores, 1 in the middle of the ring
                int depth = Math.min(shape.depthAt(dx, dz) - 4, 2 + (int) Math.round(5 * Math.sqrt(t)));
                if (depth < 1) {
                    continue;
                }
                for (int y = 0; y > -depth; y--) {
                    set(dx, y, dz, "water");
                }
                set(dx, -depth, dz, t > 0.6 && rng.chance(0.3) ? "clay" : rng.chance(0.4) ? "gravel" : "sand");
                if (t < 0.25) {
                    set(dx, -depth - 1, dz, "sand");
                }
            }
        }
        for (int dx = -reach - 2; dx <= reach + 2; dx++) {                  // sandy shores
            for (int dz = -reach - 2; dz <= reach + 2; dz++) {
                double d = Math.hypot(dx, dz);
                boolean shore = d >= r1 - 1.6 && d < r1 || d > r2 && d <= r2 + 1.6;
                if (shore && shape.depthAt(dx, dz) > 3 && rng.chance(0.75)) {
                    set(dx, 0, dz, "sand");
                }
            }
        }
        int channels = 0;
        for (double[] e : exits(shape, plan.seed())) {
            channel(e, r2);
            channels++;
        }
        return "Waterfall lake: a ring lake round a central island, spilling off " + channels + " sides; the centre and the rim are left open for a town";
    }

    /** A channel from the lake out to the edge, 3 wide and 2 deep, with a low bridge across it halfway. */
    private void channel(double[] e, double from) {
        double ux = e[2], uz = e[3], px = -uz, pz = ux, edge = Math.hypot(e[0], e[1]);
        for (double d = from - 1; d <= edge + 0.5; d += 0.5) {
            for (double w = -1.5; w <= 1.5; w += 0.5) {
                int x = (int) Math.round(ux * d + px * w), z = (int) Math.round(uz * d + pz * w), rock = shape.depthAt(x, z);
                if (rock < 2) {
                    continue;
                }
                boolean end = d >= edge - 1.5, deep = rock >= 4;
                set(x, 0, z, end ? FLOWING : "water");
                set(x, -1, z, deep ? end ? FLOWING : "water" : "stone");
                if (deep) {
                    set(x, -2, z, "stone");
                }
            }
        }
        double b = (from + edge) / 2;                                       // a low bridge of slabs across the channel
        for (double d = b - 1.5; d <= b + 1.5; d += 0.5) {
            for (double w = -3.5; w <= 3.5; w += 0.5) {
                int x = (int) Math.round(ux * d + px * w), z = (int) Math.round(uz * d + pz * w);
                if (shape.depthAt(x, z) > 0) {
                    set(x, 1, z, "spruce_slab[type=bottom]");
                }
            }
        }
        for (int s = -1; s <= 1; s += 2) {                                  // lantern posts at its ends
            int x = (int) Math.round(ux * b + px * 4 * s), z = (int) Math.round(uz * b + pz * 4 * s);
            if (shape.depthAt(x, z) > 0) {
                set(x, 1, z, "spruce_fence");
                set(x, 2, z, "spruce_fence");
                set(x, 3, z, "lantern");
            }
        }
    }

    /**
     * Dresses a medium island as its biome, with a pond where the waterfall lands (kept clear of trees all the way up)
     * and, if it spills, a channel from the pond to the island's edge, sideways to the waterfall.
     *
     * @param fx, fz   where the water falls, relative to the medium island's centre
     * @param ux, uz   the direction the water came from the lake island along (outward)
     */
    static void dressMedium(BlockBuffer buffer, IslandShape shape, Rng rng, int cx, int cz, int top, BiomeStyle style, int fx, int fz,
                            double ux, double uz, boolean spill) {
        int radius = Math.max(shape.sizeX, shape.sizeZ) / 2 + 1;
        new DomeGarden(buffer, rng).dress(cx, top, cz, radius, style);
        for (int dx = -7; dx <= 7; dx++) {                                  // keep the water's path clear of trees
            for (int dz = -7; dz <= 7; dz++) {
                if (Math.hypot(dx, dz) <= 6.5) {
                    for (int y = 1; y <= 30; y++) {
                        if (buffer.get(cx + fx + dx, top + y, cz + fz + dz) != null) {
                            buffer.set(cx + fx + dx, top + y, cz + fz + dz, BlockBuffer.AIR);
                        }
                    }
                }
            }
        }
        for (int dx = -5; dx <= 5; dx++) {                                  // the pond that catches the waterfall
            for (int dz = -5; dz <= 5; dz++) {
                double d = Math.hypot(dx, dz);
                int x = fx + dx, z = fz + dz;
                if (d > 4.6 || shape.depthAt(x, z) < 5) {
                    continue;
                }
                int depth = d < 3 ? 3 : 2;
                for (int y = 0; y > -depth; y--) {
                    buffer.set(cx + x, top + y, cz + z, "water");
                }
                buffer.set(cx + x, top - depth, cz + z, rng.chance(0.4) ? "clay" : "sand");
            }
        }
        if (!spill) {
            return;
        }
        double sx = -uz, sz = ux;                                           // sideways from the pond to the edge
        if (rng.chance(0.5)) {
            sx = -sx;
            sz = -sz;
        }
        int edge = 0;
        while (edge < 200 && shape.depthAt((int) Math.round(fx + sx * (edge + 1)), (int) Math.round(fz + sz * (edge + 1))) > 0) {
            edge++;
        }
        for (double d = 3; d <= edge + 0.5; d += 0.5) {
            for (double w = -1; w <= 1; w += 0.5) {
                int x = (int) Math.round(fx + sx * d - sz * w), z = (int) Math.round(fz + sz * d + sx * w);
                if (shape.depthAt(x, z) < 3) {
                    continue;
                }
                buffer.set(cx + x, top, cz + z, d >= edge - 1.5 ? FLOWING : "water");
                buffer.set(cx + x, top - 1, cz + z, "stone");
                for (int y = 1; y <= 3; y++) {
                    if (buffer.get(cx + x, top + y, cz + z) != null) {
                        buffer.set(cx + x, top + y, cz + z, BlockBuffer.AIR);
                    }
                }
            }
        }
    }
}
