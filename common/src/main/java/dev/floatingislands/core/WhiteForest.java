package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A few tall white trees on a meadow. Each trunk is two or three strands of white wood twisted round each other like
 * a rope, flared and rooted at the foot; near the top it splits into branches that end in round, puffy crowns of light
 * green leaves, with smaller puffs along the way. Big and tall, but well below the world tree.
 *
 * The wood is the whitest one installed: a modded pale wood (aspen, silver birch) when a mod adds one, otherwise
 * birch. The island's biome becomes a birch forest (or a matching modded one).
 */
final class WhiteForest extends SmallStructure {
    /** The first of these that exists is used ("a|b|c" picks the first block the game knows). */
    static final String WOOD = "natures_spirit:aspen_wood[axis=y]|biomeswevegone:aspen_wood[axis=y]|regions_unexplored:silver_birch_wood[axis=y]"
            + "|birch_wood[axis=y]";
    static final String PALE = "natures_spirit:stripped_aspen_wood[axis=y]|biomeswevegone:stripped_aspen_wood[axis=y]"
            + "|regions_unexplored:silver_birch_wood[axis=y]|stripped_birch_wood[axis=y]";
    static final String BIOME = "regions_unexplored:silver_birch_forest|minecraft:birch_forest";
    private static final String[] LEAVES = {"birch_leaves[persistent=true]", "birch_leaves[persistent=true]",
            "natures_spirit:aspen_leaves[persistent=true]|biomeswevegone:aspen_leaves[persistent=true]|birch_leaves[persistent=true]",
            "azalea_leaves[persistent=true]"};
    private int trees;

    WhiteForest(Context c) {
        super(c);
    }

    @Override
    protected boolean reachesPastEdge() {
        return false;
    }

    @Override
    protected Prefab.Zone[] stairs() {
        return new Prefab.Zone[0];
    }

    @Override
    protected void draw(Vox v, int r) {
        int count = Limits.clamp(r / 18 + 2, 3, 6);
        List<int[]> spots = new ArrayList<>();
        for (int tries = 0; tries < 400 && spots.size() < count; tries++) {
            double a = rng.uniform(0, 2 * Math.PI), d = r * 0.68 * Math.sqrt(rng.next());
            int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
            if (shape.depthAt(x, z) < 6 || spots.stream().anyMatch(s -> Math.hypot(s[0] - x, s[1] - z) < 24)) {
                continue;
            }
            spots.add(new int[]{x, z});
        }
        int tallest = Limits.clamp(room - 8, 36, 72);
        for (int[] s : spots) {
            whiteTree(v, s[0], s[1], (int) Math.round(tallest * rng.uniform(0.72, 1.0)), 1.0);
            trees++;
        }
        int step = 11;                                                      // then fill the island, so the crowns meet into one canopy
        for (int gx = -r; gx <= r; gx += step) {
            for (int gz = -r; gz <= r; gz += step) {
                int x = gx + rng.range(-3, 3), z = gz + rng.range(-3, 3);
                if (shape.depthAt(x, z) < 5 || Math.hypot(x, z) > r - 3 || rng.chance(0.12)
                        || spots.stream().anyMatch(s -> Math.hypot(s[0] - x, s[1] - z) < 14)) {
                    continue;                                               // a small clearing now and then
                }
                double scale = rng.uniform(0.38, 0.68);
                whiteTree(v, x, z, Math.max(18, (int) Math.round(tallest * scale)), 0.6);
                spots.add(new int[]{x, z});
                trees++;
            }
        }
        flowers(v, r, 0.06, (x, z) -> spots.stream().anyMatch(s -> Math.hypot(s[0] - x, s[1] - z) < 8));
        for (int k = 0; k < r / 6; k++) {                                   // young white saplings and tall grass on the meadow
            double a = rng.uniform(0, 2 * Math.PI), d = r * 0.85 * Math.sqrt(rng.next());
            int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
            if (shape.depthAt(x, z) > 2 && !v.has(x, 1, z)) {
                v.put(x, 1, z, rng.chance(0.3) ? "birch_sapling" : "short_grass");
            }
        }
    }

    /** One tree: a rope of strands, roots at the foot, branches near the top ending in round crowns. */
    /** @param size 1 for a big tree, less for the smaller trees that fill in round them (thinner trunk, smaller crowns) */
    private void whiteTree(Vox v, int x0, int z0, int height, double size) {
        int strands = rng.chance(0.55 * size) ? 3 : 2;
        double start = rng.uniform(0, 2 * Math.PI), turns = rng.uniform(1.0, 1.6) * (rng.chance(0.5) ? 1 : -1);
        double split = height * rng.uniform(0.58, 0.68);
        double[][] last = new double[strands][];
        for (int y = 0; y <= (int) split; y += 2) {                         // the twisted strands
            double t = y / split, coil = (3.2 - 1.2 * t) * (0.5 + 0.5 * size) + (y < 6 ? (6 - y) * 0.5 * size : 0);
            double thick = (2.4 - 0.9 * t) * (0.55 + 0.45 * size) + (y < 4 ? (4 - y) * 0.4 * size : 0);
            for (int s = 0; s < strands; s++) {
                double a = start + s * 2 * Math.PI / strands + turns * 2 * Math.PI * t;
                double[] p = {x0 + Math.cos(a) * coil, y + 1, z0 + Math.sin(a) * coil};
                if (last[s] != null) {
                    tube(v, last[s], p, thick, thick, s == 0 ? PALE : WOOD);
                }
                last[s] = p;
            }
        }
        for (int k = 0; k < 5; k++) {                                       // roots spreading at the foot
            double a = start + k * 2 * Math.PI / 5 + 0.4;
            double[] from = {x0 + Math.cos(a) * 2.5, 2, z0 + Math.sin(a) * 2.5};
            double reach = rng.uniform(5, 9);
            double[] to = {x0 + Math.cos(a) * reach, 0, z0 + Math.sin(a) * reach};
            tube(v, from, to, 1.6, 0.8, WOOD);
        }
        double[] fork = {x0, split + 1, z0};
        tube(v, new double[]{x0, split - 3, z0}, fork, 3.0, 2.6, WOOD);
        int branches = rng.range(3, 5);
        double spin = rng.uniform(0, 2 * Math.PI);
        for (int b = 0; b < branches; b++) {                                // branches out and up, each ending in a crown
            double a = spin + b * 2 * Math.PI / branches + rng.uniform(-0.3, 0.3);
            double length = rng.uniform(7, 13) * (0.5 + 0.5 * size);
            double rise = Math.max(3, rng.uniform(height - split - 12 * size, height - split - 4 * size));
            double[] mid = {x0 + Math.cos(a) * length * 0.5, split + rise * 0.55, z0 + Math.sin(a) * length * 0.5};
            double[] end = {x0 + Math.cos(a) * length, split + rise, z0 + Math.sin(a) * length};
            tube(v, fork, mid, 1.8, 1.3, WOOD);
            tube(v, mid, end, 1.3, 0.8, WOOD);
            puff(v, end[0], end[1] + 2, end[2], rng.uniform(5, 7.5) * (0.6 + 0.4 * size));
            if (rng.chance(0.7)) {
                puff(v, mid[0] + Math.cos(a + 1.2) * 2, mid[1] + 1, mid[2] + Math.sin(a + 1.2) * 2, rng.uniform(2.8, 4));
            }
        }
        puff(v, x0, height - 3, z0, rng.uniform(6, 8) * (0.6 + 0.4 * size));   // the crown on top
    }

    /** A round, puffy ball of leaves, a little ragged at its surface. */
    private void puff(Vox v, double x, double y, double z, double r) {
        int rr = (int) Math.ceil(r);
        for (int dx = -rr; dx <= rr; dx++) {
            for (int dy = -rr; dy <= rr; dy++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy * 1.25 + dz * dz);
                    int bx = (int) Math.round(x) + dx, by = (int) Math.round(y) + dy, bz = (int) Math.round(z) + dz;
                    if (d <= r && !(d > r - 1.2 && rng.chance(0.18)) && !v.has(bx, by, bz)) {
                        v.put(bx, by, bz, LEAVES[rng.range(0, LEAVES.length - 1)]);
                    }
                }
            }
        }
    }

    @Override
    protected String afterPlace() {
        int radius = Math.max(shape.sizeX, shape.sizeZ) / 2 + 2;
        context.biomeAreas().add(new BiomeArea(BIOME, cx, cz, radius, top - shape.maxDepth - 4, top + room));
        return trees + " white trees on a meadow";
    }
}
