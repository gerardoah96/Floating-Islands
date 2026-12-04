package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A deep lake filling most of the island top, with a bed of sand, gravel and clay and trees along the sides.
 * How deep it is and how much of the top it covers are both rolled, within what the island allows.
 */
public final class Lake extends SurfaceFeature {
    private static final String[] BED = {"sand", "sand", "gravel", "clay", "sand", "gravel"};
    private static final String LEAVES = "oak_leaves[persistent=true]";

    public Lake(Context c) {
        super(c);
    }

    @Override
    public String build() {
        double cover = rng.uniform(0.45, 0.75);
        int deepest = rng.range(6, Limits.clamp(shape.maxDepth / 3, 8, 24));
        Noise2D shore = new Noise2D(rng, 4, 14.0), bed = new Noise2D(rng, 4, 9.0);
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                double edge = cover * (1 + 0.10 * shore.at(dx, dz)), u = shape.norm(dx, dz, 0);
                int rock = shape.depthAt(dx, dz);
                if (rock == 0 || u >= edge + 0.05) {
                    continue;
                }
                if (u >= edge) {                                           // a strip of beach round the water
                    set(dx, 0, dz, "sand");
                    continue;
                }
                int water = Math.min(rock - 4, Math.max(1, (int) Math.round(deepest * (1 - Math.pow(u / edge, 2)))));
                if (water < 1) {
                    continue;
                }
                set(dx, 0, dz, BlockBuffer.AIR);                           // the surface sits one block below the bank
                for (int layer = 1; layer <= water; layer++) {
                    set(dx, -layer, dz, "water");
                }
                String floor = BED[(int) Math.floor((bed.at(dx, dz) * 0.5 + 0.5) * 0.999 * BED.length)];
                set(dx, -water - 1, dz, floor);
                set(dx, -water - 2, dz, floor.equals("clay") ? "clay" : "gravel");
            }
        }
        int trees = trees(cover, shore);
        return "Lake: covers about " + Math.round(cover * 100) + "% of the width, up to " + deepest + " deep, " + trees + " trees";
    }

    private int trees(double cover, Noise2D shore) {
        int wanted = rng.range(8, 14) * Math.max(shape.sizeX, shape.sizeZ) / Limits.LARGE_SIDE_MIN;
        List<int[]> placed = new ArrayList<>();
        for (int tries = 0; tries < 4000 && placed.size() < wanted; tries++) {
            int dx = rng.range(-shape.reachX, shape.reachX), dz = rng.range(-shape.reachZ, shape.reachZ);
            double u = shape.norm(dx, dz, 0), edge = cover * (1 + 0.10 * shore.at(dx, dz));
            if (u < edge + 0.10 || u > 0.90 || !solid(dx, dz, 6) || placed.stream().anyMatch(t -> Math.hypot(t[0] - dx, t[1] - dz) < 5)) {
                continue;
            }
            placed.add(new int[]{dx, dz});
            tree(dx, dz, rng.range(4, 6));
        }
        return placed.size();
    }

    private void tree(int dx, int dz, int height) {
        for (int up = height - 2; up <= height + 1; up++) {
            int r = up <= height - 1 ? 2 : 1;
            for (int ox = -r; ox <= r; ox++) {
                for (int oz = -r; oz <= r; oz++) {
                    boolean corner = Math.abs(ox) == r && Math.abs(oz) == r;
                    if (!(corner && (r == 1 || rng.chance(0.6)))) {
                        set(dx + ox, up, dz + oz, LEAVES);
                    }
                }
            }
        }
        for (int up = 1; up <= height; up++) {
            set(dx, up, dz, "oak_log");
        }
        set(dx, 0, dz, "dirt");
    }
}
