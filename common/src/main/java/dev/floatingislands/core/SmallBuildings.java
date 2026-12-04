package dev.floatingislands.core;

/** The small-island buildings from the datapack, one class each. The shared helpers live in SmallStructure. */
final class SmallBuildings {
    private SmallBuildings() {
    }

    /** A wide hall: 11 by 11, three floors joined by a spiral stair, big arched windows, furniture, a pyramid roof. */
    static final class Hall extends SmallStructure {
        private final boolean ruined;

        Hall(Context c, boolean ruined) {
            super(c);
            this.ruined = ruined;
        }

        @Override
        protected void draw(Vox v, int r) {
            Vox full = ruined ? new Vox() : v;
            int half = 5, fh = 6, nf = 3, y0 = 1, topY = y0 + fh * nf;
            walls(full, half, half, y0, topY, y -> "stone_bricks");
            for (int k = 0; k <= nf; k++) {
                floor(full, half, half, y0 + fh * k, PLANK);
            }
            for (int k = 0; k < nf; k++) {
                int fy = y0 + fh * k + 2;
                for (int off : new int[]{-3, 0, 3}) {
                    arch(full, off, -half, true, fy, 3, 4);
                    if (!(k == 0 && off == 0)) {
                        arch(full, off, half, true, fy, 3, 4);
                    }
                    arch(full, -half, off, false, fy, 3, 4);
                    arch(full, half, off, false, fy, 3, 4);
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int y = y0 + 1; y < y0 + 4; y++) {
                    full.clear(dx, y, half);                               // the door
                }
            }
            spiral(full, 1.2, 2.7, y0, topY, fh, 0.4);
            pyramid(full, half + 1, half + 1, topY + 1, "deepslate_tiles");
            for (int k = 0; k < nf; k++) {
                int fy = y0 + fh * k + 1;
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sz = -1; sz <= 1; sz += 2) {
                        full.put(4 * sx, fy, 4 * sz, "lantern");
                    }
                }
                for (int x = -4; x <= 4; x++) {                            // a rug on every floor
                    for (int z = -4; z <= 4; z++) {
                        if (Math.abs(x) + Math.abs(z) <= 5 && Math.hypot(x, z) > 3 && !full.has(x, fy, z)) {
                            full.put(x, fy, z, k == 1 ? "red_carpet" : "brown_carpet");
                        }
                    }
                }
            }
            full.put(-4, y0 + 1, -3, "crafting_table");
            full.put(-4, y0 + 1, -2, "furnace[facing=east]");
            full.put(-4, y0 + 1, -1, "chest[facing=east]");
            full.put(3, y0 + 1, -4, "barrel[facing=up]");
            for (int k = 1; k < nf; k++) {                                  // a chest or two on every floor above
                int fy = y0 + fh * k + 1;
                full.put(-4, fy, 1, "chest[facing=east]");
                if (k % 2 == 0) {
                    full.put(1, fy, 4, "chest[facing=north]");
                }
            }
            for (int bz = 2; bz <= 3; bz++) {
                full.put(3, y0 + fh + 1, bz, "red_bed[facing=east,part=foot]");
                full.put(4, y0 + fh + 1, bz, "red_bed[facing=east,part=head]");
            }
            for (int bx = -4; bx < 0; bx++) {
                full.put(bx, y0 + 2 * fh + 1, -4, "bookshelf");
                full.put(bx, y0 + 2 * fh + 2, -4, "bookshelf");
            }
            if (ruined) {                                                   // only a jagged lower part stands, with rubble round it
                Noise2D nz = new Noise2D(rng, 4, 3.0);
                full.forEach((key, value) -> {
                    int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
                    double cut = 2 + 10 * Math.pow(0.5 + 0.5 * nz.at(x, z), 1.2);
                    if (y - y0 < cut && !value.equals("lantern")) {
                        String b = value;
                        if (b.equals("stone_bricks")) {
                            double h = rng.next();
                            b = h < 0.3 ? "cracked_stone_bricks" : h < 0.6 ? "mossy_stone_bricks" : h < 0.68 ? "cobblestone" : b;
                        }
                        v.put(x, y, z, b);
                    }
                });
                rubble(v, r - 2, 40);
            }
            flowers(v, r, 0.12, (x, z) -> Math.abs(x) <= half + 1 && Math.abs(z) <= half + 1);
        }
    }

    static final class Cottage extends SmallStructure {
        Cottage(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int hx = 3, hz = 4, y0 = 1;
            walls(v, hx, hz, y0, y0 + 4, y -> y > y0 ? "spruce_planks" : "stone_bricks");
            for (int sx : new int[]{-hx, hx}) {
                for (int sz : new int[]{-hz, hz}) {
                    for (int y = y0; y < y0 + 5; y++) {
                        v.put(sx, y, sz, "stripped_spruce_log");
                    }
                }
            }
            floor(v, hx, hz, y0, PLANK);
            for (int z : new int[]{-1, 1}) {
                for (int x : new int[]{-hx, hx}) {
                    for (int y = y0 + 2; y <= y0 + 3; y++) {
                        v.put(x, y, 2 * z, "glass_pane");
                    }
                }
            }
            v.clear(0, y0 + 1, hz);
            v.clear(0, y0 + 2, hz);
            v.put(0, y0 + 1, hz, "spruce_door[facing=south,half=lower,hinge=left,open=false]");
            v.put(0, y0 + 2, hz, "spruce_door[facing=south,half=upper,hinge=left,open=false]");
            int wallTop = y0 + 4;
            for (int z = -hz - 1; z <= hz + 1; z++) {                      // a gabled roof
                for (int k = 0; k < hx + 2; k++) {
                    int x = hx + 1 - k;
                    if (x < 0) {
                        break;
                    }
                    if (x == 0) {
                        v.put(0, wallTop + 1 + k, z, "dark_oak_slab");
                    } else {
                        v.put(x, wallTop + 1 + k, z, "dark_oak_stairs[facing=west]");
                        v.put(-x, wallTop + 1 + k, z, "dark_oak_stairs[facing=east]");
                    }
                    for (int xi = -x + 1; xi < x; xi++) {
                        if (Math.abs(z) >= hz) {
                            v.put(xi, wallTop + 1 + k, z, "spruce_planks");
                        }
                    }
                }
            }
            for (int y = y0 + 1; y < y0 + 9; y++) {
                v.put(2, y, -3, "stone_bricks");                           // the chimney
            }
            v.put(2, y0 + 9, -3, "campfire[lit=true]");
            v.put(-2, y0 + 1, -2, "red_bed[facing=south,part=foot]");
            v.put(-2, y0 + 1, -3, "red_bed[facing=south,part=head]");
            v.put(0, y0 + 1, -3, "chest[facing=south]#loot=chests/village/village_plains_house");
            v.put(2, y0 + 1, 1, "oak_fence");
            v.put(2, y0 + 2, 1, "oak_pressure_plate");
            v.put(-1, y0 + 1, 1, "oak_stairs[facing=east]");
            for (int x = -2; x <= 2; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (!v.has(x, y0 + 1, z)) {
                        v.put(x, y0 + 1, z, "green_carpet");
                    }
                }
            }
            v.put(-2, y0 + 3, 0, "lantern");
            for (int fx = -5; fx <= 5; fx++) {                              // a little yard fence
                for (int fz = -6; fz <= 6; fz++) {
                    boolean edge = Math.abs(fx) == 5 || Math.abs(fz) == 6;
                    if (edge && Math.hypot(fx, fz) <= r - 1.5 && !(fz == 6 && Math.abs(fx) <= 1)) {
                        v.put(fx, 1, fz, "oak_fence");
                    }
                }
            }
            flowers(v, r, 0.2, (x, z) -> Math.abs(x) <= hx + 1 && Math.abs(z) <= hz + 1);
            if (r >= 8) {                                                   // a tree well clear of the house
                int[][] spots = {{-7, 3}, {7, 3}, {-7, -3}, {7, -3}, {-6, 6}, {6, -6}, {-6, -6}, {6, 6}, {-8, 0}, {8, 0}};
                for (int[] t : spots) {
                    boolean ok = true;
                    for (int a = -2; a <= 2; a += 2) {
                        for (int b = -2; b <= 2; b += 2) {
                            ok &= shape.depthAt(t[0] + a, t[1] + b) > 0;
                        }
                    }
                    if (ok) {
                        tree(v, t[0], 1, t[1]);
                        break;
                    }
                }
            }
        }
    }

    static final class Garden extends SmallStructure {
        Garden(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            java.util.function.BiPredicate<Integer, Integer> pond = (x, z) -> Math.pow((x - 1) / 2.6, 2) + Math.pow((z + 1) / 1.9, 2) <= 1;
            boolean water = plan.realm() == Realm.OVERWORLD;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (pond.test(dx, dz) && Math.hypot(dx, dz) <= r - 2.5 && shape.depthAt(dx, dz) > 3) {
                        v.put(dx, 0, dz, water ? "water" : "lava");
                        v.put(dx, -1, dz, water ? "clay" : "magma_block");
                        if (water && rng.chance(0.3)) {
                            v.put(dx, 1, dz, "lily_pad");
                        }
                    }
                }
            }
            for (int i = 0; i < 3 + r / 3; i++) {
                double a = rng.uniform(0, 2 * Math.PI), d = rng.uniform(r * 0.35, r - 2.5);
                int x = (int) Math.round(d * Math.cos(a)), z = (int) Math.round(d * Math.sin(a));
                if (!pond.test(x, z) && shape.depthAt(x, z) > 2) {
                    tree(v, x, 1, z);
                }
            }
            for (double a : new double[]{0.6, 2.4, 4.4}) {
                int x = (int) Math.round((r - 2.5) * Math.cos(a)), z = (int) Math.round((r - 2.5) * Math.sin(a));
                v.put(x, 1, z, "oak_fence");
                v.put(x, 2, z, "lantern");
            }
            v.put(-3, 1, 3, "oak_stairs[facing=north]");
            v.put(-2, 1, 3, "oak_stairs[facing=north]");
            flowers(v, r, 0.3, pond);
        }
    }

    static final class Shrine extends SmallStructure {
        Shrine(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int n = 6;
            double ring = Math.min(r - 2.5, 5.5);
            boolean beacon = rng.chance(0.15);
            int[][] pts = new int[n][];
            for (int k = 0; k < n; k++) {
                pts[k] = new int[]{(int) Math.round(ring * Math.cos(k * 2 * Math.PI / n)), (int) Math.round(ring * Math.sin(k * 2 * Math.PI / n))};
                for (int y = 1; y < 7; y++) {
                    v.put(pts[k][0], y, pts[k][1], "stone_bricks");
                }
                v.put(pts[k][0], 7, pts[k][1], "chiseled_stone_bricks");
            }
            for (int k = 0; k < n; k++) {
                int[] a = pts[k], b = pts[(k + 1) % n];
                for (int i = 0; i <= 11; i++) {
                    double t = i / 11.0;
                    v.put((int) Math.round(a[0] + (b[0] - a[0]) * t), 8, (int) Math.round(a[1] + (b[1] - a[1]) * t), "stone_bricks");
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    v.put(dx, 1, dz, BAND);
                    if (beacon) {
                        v.put(dx, 0, dz, "iron_block");
                    }
                }
            }
            v.put(0, 2, 0, beacon ? "beacon" : "sea_lantern");
            for (int k = 0; k < n; k++) {
                double a = (k + 0.5) * 2 * Math.PI / n;
                v.put((int) Math.round(2.3 * Math.cos(a)), 1, (int) Math.round(2.3 * Math.sin(a)), "amethyst_cluster[facing=up]");
            }
            flowers(v, r, 0.1, (x, z) -> false);
        }
    }

    /** Steampunk: a brick shop with a copper-banded smokestack, pipes and a big copper gear on the front. */
    static final class Workshop extends SmallStructure {
        Workshop(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int y0 = 1, hx = 4, hz = 3;
            for (int x = -hx; x <= hx; x++) {
                for (int z = -hz; z <= hz; z++) {
                    if (Math.abs(x) == hx || Math.abs(z) == hz) {
                        for (int y = y0; y <= y0 + 4; y++) {
                            v.put(x, y, z, Math.floorMod(x * 3 + y + z, 6) == 0 ? "stone_bricks" : "bricks");
                        }
                    }
                    v.put(x, y0 + 5, z, Math.floorMod(x + z, 3) == 0 ? "waxed_oxidized_copper" : "waxed_weathered_copper");
                }
            }
            floor(v, hx, hz, y0, PLANK);
            for (int dx = 0; dx <= 1; dx++) {
                for (int y = y0 + 1; y <= y0 + 2; y++) {
                    v.clear(dx, y, hz);
                }
            }
            int sx = -3, sz = -2;                                           // the smokestack in the back corner
            for (int y = y0 + 1; y < y0 + 17; y++) {
                for (int dx = 0; dx < 2; dx++) {
                    for (int dz = 0; dz < 2; dz++) {
                        v.put(sx + dx, y, sz + dz, (y - y0) % 5 == 0 ? "waxed_exposed_copper" : "stone_bricks");
                    }
                }
            }
            v.put(sx, y0 + 17, sz, "campfire[lit=true]");
            v.put(sx + 1, y0 + 17, sz + 1, "campfire[lit=true]");
            for (int k = 1; k < 6; k++) {
                v.put(sx + 1 + k, y0 + 6, sz, "waxed_oxidized_copper");      // a pipe run
            }
            v.put(sx + 6, y0 + 7, sz, "waxed_oxidized_copper");
            int gz = hz + 1, gy = y0 + 3;                                   // the gear on the front
            for (int dx = -4; dx <= 4; dx++) {
                for (int dy = -4; dy <= 4; dy++) {
                    double d = Math.hypot(dx, dy);
                    if (d >= 2.0 && d <= 3.0 || d > 3.0 && d <= 3.9 && (Math.abs(dx) == Math.abs(dy) || dx == 0 || dy == 0)) {
                        v.put(dx, gy + dy, gz, "waxed_exposed_copper");
                    } else if (d < 1.2) {
                        v.put(dx, gy + dy, gz, "waxed_weathered_copper");
                    } else if (dx == 0 || dy == 0) {
                        v.put(dx, gy + dy, gz, "iron_bars");
                    }
                }
            }
            v.put(-2, y0 + 1, 0, "anvil[facing=east]");
            v.put(2, y0 + 1, -2, "blast_furnace[facing=south]");
            v.put(3, y0 + 1, 0, "smithing_table");
            v.put(-3, y0 + 1, 2, "chest[facing=east]#loot=chests/village/village_toolsmith");
            v.put(3, y0 + 3, -2, "lantern");
            v.put(0, y0 + 3, 0, "lantern");
            flowers(v, r, 0.06, (x, z) -> Math.abs(x) <= hx + 1 && Math.abs(z) <= 6);
        }
    }
}
