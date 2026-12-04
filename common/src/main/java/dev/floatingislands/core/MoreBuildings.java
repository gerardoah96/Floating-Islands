package dev.floatingislands.core;

/** The newer small-island buildings: observatory, lighthouse, farm, shipwreck, mine, bridge ruin, ruined library, hermit tower. */
final class MoreBuildings {
    private MoreBuildings() {
    }

    /** A round stone base with a white dome, a glass slit, and a copper telescope pointing out of it. */
    static final class Observatory extends SmallStructure {
        Observatory(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            for (int y = 1; y <= 6; y++) {
                ring(v, 0, y, 0, 3.4, 4.6, "stone_bricks");
            }
            ring(v, 0, 1, 0, 0, 3.4, PLANK);
            ring(v, 0, 6, 0, 3.4, 5.4, BAND);
            for (int dx = -5; dx <= 5; dx++) {                              // the dome, with a glass slit facing east
                for (int dy = 0; dy <= 5; dy++) {
                    for (int dz = -5; dz <= 5; dz++) {
                        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (d > 4.0 && d <= 5.0) {
                            v.put(dx, 7 + dy, dz, dx > 0 && Math.abs(dz) <= 1 ? "glass" : "white_terracotta");
                        }
                    }
                }
            }
            for (int y = 2; y <= 4; y++) {
                v.clear(0, y, 4);
                v.clear(0, y, 3);
            }
            v.put(0, 2, 4, "spruce_door[facing=south,half=lower,hinge=left,open=false]");
            v.put(0, 3, 4, "spruce_door[facing=south,half=upper,hinge=left,open=false]");
            for (int k = 0; k <= 4; k++) {                                  // the telescope
                v.put(-1 + k, 8 + k, 0, k == 4 ? "lightning_rod[facing=up]" : "waxed_copper_block");
            }
            for (int y = 2; y <= 7; y++) {
                v.put(-1, y, 0, "waxed_cut_copper");
            }
            v.put(-2, 2, -2, "cartography_table");
            v.put(2, 2, -2, "lectern[facing=south]");
            v.put(-2, 2, 2, "chest[facing=east]#loot=chests/village/village_cartographer");
            v.put(2, 5, 2, "lantern");
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    if (!v.has(x, 2, z)) {
                        v.put(x, 2, z, "blue_carpet");
                    }
                }
            }
            flowers(v, r, 0.1, (x, z) -> Math.hypot(x, z) <= 5.5);
        }
    }

    /** A round red-and-white tower with a ladder, a railed gallery, and a lamp room under a dark cone. */
    static final class Lighthouse extends SmallStructure {
        Lighthouse(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int h = 19;
            for (int y = 1; y <= h; y++) {
                ring(v, 0, y, 0, 2.2, 3.4, (y / 3) % 2 == 0 ? "white_concrete" : "red_concrete");
                v.put(0, y, -2, "ladder[facing=south]");
            }
            ring(v, 0, 1, 0, 0, 2.2, "stone_bricks");
            v.put(0, 1, -2, "ladder[facing=south]");
            for (int y = 2; y <= 3; y++) {
                v.clear(0, y, 3);
                v.clear(0, y, 2);
            }
            ring(v, 0, h + 1, 0, 0, 4.6, BAND);                             // the gallery
            ring(v, 0, h + 2, 0, 3.6, 4.6, "iron_bars");
            v.clear(0, h + 1, -2);
            for (int y = h + 2; y <= h + 4; y++) {                          // the lamp room
                ring(v, 0, y, 0, 1.6, 2.6, "glass");
            }
            for (int y = h + 2; y <= h + 3; y++) {
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        v.put(dx - 1 + (dx), y, dz - 1 + dz, "sea_lantern");
                    }
                }
            }
            v.put(0, h + 2, 0, "glowstone");
            cone(v, h + 5, 3.2, 4, 1.2, "deepslate_tiles");
            v.put(0, h + 10, 0, "lightning_rod[facing=up]");
            flowers(v, r, 0.15, (x, z) -> Math.hypot(x, z) <= 4);
        }
    }

    /** Rows of crops between water channels, a fence round them, a scarecrow, hay and a small shed. */
    static final class Farm extends SmallStructure {
        Farm(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            boolean nether = plan.realm() == Realm.NETHER;
            String[] crops = nether ? new String[]{"nether_wart[age=3]"} : new String[]{"wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"};
            int a = Math.max(3, (int) (r * 0.6));
            for (int x = -a; x <= a; x++) {
                for (int z = -a; z <= a; z++) {
                    if (shape.depthAt(x, z) < 3) {
                        continue;
                    }
                    boolean channel = Math.floorMod(z, 4) == 0;
                    if (channel && !nether) {
                        v.put(x, 0, z, "water");
                        v.put(x, -1, z, "clay");
                    } else {
                        v.put(x, 0, z, nether ? "soul_sand" : "farmland[moisture=7]");
                        v.put(x, 1, z, crops[Math.floorMod(x / 3 + z * 7, crops.length)]);
                    }
                }
            }
            for (int x = -a - 1; x <= a + 1; x++) {
                for (int z = -a - 1; z <= a + 1; z++) {
                    if ((Math.abs(x) == a + 1 || Math.abs(z) == a + 1) && !(z == a + 1 && Math.abs(x) <= 1) && shape.depthAt(x, z) > 0) {
                        v.put(x, 1, z, "oak_fence");
                    }
                }
            }
            v.put(1, 1, 1, "oak_fence");                                    // the scarecrow
            v.put(1, 2, 1, "hay_block");
            v.put(0, 2, 1, "oak_fence");
            v.put(2, 2, 1, "oak_fence");
            v.put(1, 3, 1, "carved_pumpkin[facing=south]");
            int sx = -a - 4;                                                 // the shed, just outside the fence
            if (shape.depthAt(sx, 0) > 2 && shape.depthAt(sx - 2, 0) > 2) {
                for (int x = -1; x <= 1; x++) {
                    for (int z = -2; z <= 2; z++) {
                        if (Math.abs(x) == 1 || Math.abs(z) == 2) {
                            for (int y = 1; y <= 3; y++) {
                                v.put(sx + x, y, z, "spruce_planks");
                            }
                        }
                    }
                }
                for (int x = -2; x <= 2; x++) {
                    for (int z = -3; z <= 3; z++) {
                        v.put(sx + x, 4, z, "spruce_slab");
                    }
                }
                v.clear(sx + 1, 1, 0);
                v.clear(sx + 1, 2, 0);
                v.put(sx, 1, -1, "composter[level=4]");
                v.put(sx, 1, 1, "barrel[facing=up]");
            }
            v.put(a, 1, -a - 3, "hay_block");
            v.put(a - 1, 1, -a - 3, "hay_block");
            v.put(a, 2, -a - 3, "hay_block");
        }
    }

    /** A wooden hull stranded on the island, tipped over, holed, with a snapped mast and torn sails. */
    static final class Shipwreck extends SmallStructure {
        Shipwreck(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int len = Math.min(7, r - 2);
            for (int x = -len; x <= len; x++) {
                double w = 2.6 * Math.sqrt(Math.max(0, 1 - Math.pow(x / (len + 1.0), 2)));
                for (int z = (int) -Math.ceil(w); z <= Math.ceil(w); z++) {
                    int roll = (int) Math.round(0.35 * z);                  // the hull lies tipped onto its side
                    boolean side = Math.abs(z) >= w - 0.8;
                    for (int y = 0; y <= 3; y++) {
                        boolean keel = y == 0, wall = side && y >= 1;
                        if ((keel || wall) && rng.chance(0.85)) {
                            v.put(x, y + roll, z, y == 3 ? "stripped_spruce_log[axis=x]" : "spruce_planks");
                        }
                    }
                    if (!side && rng.chance(0.6)) {
                        v.put(x, 3 + roll, z, "spruce_slab[type=top]");     // what is left of the deck
                    }
                }
            }
            for (int y = 3; y <= 9; y++) {
                v.put(0, y, 0, "spruce_log");                               // the snapped mast
            }
            for (int k = 1; k <= 7; k++) {
                v.put(0, 4, k + 1, "spruce_log[axis=z]");                   // its top half, fallen across
            }
            for (int y = 5; y <= 8; y++) {
                for (int z = -2; z <= 2; z++) {
                    if (rng.chance(0.55)) {
                        v.put(1, y, z, "white_wool");
                    }
                }
            }
            v.put(-len + 2, 1, 0, "chest[facing=east]#loot=chests/shipwreck_treasure");
            v.put(len - 2, 2, 0, "barrel[facing=up]");
            rubble(v, r - 2, 10);
        }
    }

    /** A timber frame over stairs that go down into the island, to a small chamber with rails and ore in the walls. */
    static final class Mine extends SmallStructure {
        Mine(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int down = Math.max(3, Math.min(7, shape.depthAt(3, 0) - 4));
            for (int k = 0; k <= down; k++) {                               // the stairway, eastward and down
                int x = -2 + k, y = -k;
                for (int z = -1; z <= 1; z++) {
                    for (int h = 1; h <= 3; h++) {
                        v.put(x, y + h, z, "air");
                    }
                    v.put(x, y, z, z == 0 ? "cobblestone_stairs[facing=west]" : "cobblestone");
                }
            }
            int fx = -2 + down, floor = -down;
            for (int x = fx; x <= fx + 4; x++) {                            // the chamber
                for (int z = -2; z <= 2; z++) {
                    for (int y = floor + 1; y <= floor + 3; y++) {
                        v.put(x, y, z, "air");
                    }
                    v.put(x, floor, z, "cobblestone");
                    if (z == 0) {
                        v.put(x, floor + 1, z, "rail[shape=east_west]");
                    }
                }
            }
            String[] ores = {"coal_ore", "iron_ore", "copper_ore", "coal_ore", "gold_ore", "redstone_ore"};
            for (int x = fx - 1; x <= fx + 5; x++) {
                for (int z = -3; z <= 3; z++) {
                    for (int y = floor; y <= floor + 4; y++) {
                        boolean wall = Math.abs(z) == 3 || x == fx + 5 || y == floor + 4;
                        if (wall && !v.has(x, y, z) && rng.chance(0.25)) {
                            v.put(x, y, z, ores[rng.range(0, ores.length - 1)]);
                        }
                    }
                }
            }
            v.put(fx + 4, floor + 1, 2, "chest[facing=west]#loot=chests/abandoned_mineshaft");
            v.put(fx + 2, floor + 3, 2, "lantern[hanging=false]");
            v.put(fx + 2, floor + 2, 2, "oak_fence");
            for (int z = -2; z <= 2; z += 4) {                              // the timber frame at the top
                for (int y = 1; y <= 4; y++) {
                    v.put(-3, y, z, "stripped_oak_log");
                }
            }
            for (int z = -2; z <= 2; z++) {
                v.put(-3, 5, z, "oak_planks");
            }
            v.put(-3, 4, 0, "lantern[hanging=true]");
            for (int x = -6; x <= -4; x++) {
                v.put(x, 1, 0, "rail[shape=east_west]");
            }
        }
    }

    /** The end of a stone bridge that once led off the island: an arch near the edge and a broken, jagged far end. */
    static final class BridgeRuin extends SmallStructure {
        BridgeRuin(Context c) {
            super(c);
        }

        @Override
        protected boolean reachesPastEdge() {
            return true;
        }

        @Override
        protected void draw(Vox v, int r) {
            int edge = 0;
            while (shape.depthAt(edge + 1, 0) > 0) {
                edge++;
            }
            int end = edge + 5 + rng.range(0, 6);
            for (int x = -2; x <= end; x++) {
                boolean jagged = x > end - 3;
                for (int z = -2; z <= 2; z++) {
                    if (jagged && rng.chance(0.4 + 0.15 * (x - end + 3))) {
                        continue;
                    }
                    v.put(x, 3, z, "stone_bricks");
                    if (Math.abs(z) == 2) {
                        v.put(x, 4, z, "stone_brick_wall");
                    } else {
                        v.put(x, 4, z, "air");
                    }
                }
            }
            for (int x = edge - 3; x <= edge + 3; x++) {                    // the arch under it, at the edge
                double t = (x - edge) / 3.0;
                int below = (int) Math.round(2 * Math.sqrt(Math.max(0, 1 - t * t)));
                for (int y = 2; y > 2 - below - 1; y--) {
                    for (int z = -2; z <= 2; z++) {
                        if (Math.abs(x - edge) == 3 || y == 2) {
                            v.put(x, y, z, "stone_bricks");
                        }
                    }
                }
            }
            for (int z = -2; z <= 2; z += 4) {
                v.put(0, 5, z, "lantern");
            }
            for (int k = 0; k < 8; k++) {                                   // stones that fell from the broken end
                v.put(edge - rng.range(1, 4), 1, rng.range(-3, 3), rng.chance(0.5) ? "cobblestone" : "cracked_stone_bricks");
            }
        }
    }

    /** A hall of bookshelves with its roof gone and its walls broken off at uneven heights, cobwebs and fallen books. */
    static final class LibraryRuin extends SmallStructure {
        LibraryRuin(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int hx = Math.min(5, r - 2), hz = Math.min(4, r - 3);
            Noise2D cut = new Noise2D(rng, 4, 3.0);
            for (int x = -hx; x <= hx; x++) {
                for (int z = -hz; z <= hz; z++) {
                    if (Math.abs(x) == hx || Math.abs(z) == hz) {
                        int h = 2 + (int) Math.round(5 * (0.5 + 0.5 * cut.at(x, z)));
                        for (int y = 1; y <= h; y++) {
                            v.put(x, y, z, y == 1 ? "polished_andesite" : "stone_bricks");
                        }
                    } else {
                        v.put(x, 1, z, PLANK);
                    }
                }
            }
            for (int y = 2; y <= 4; y++) {
                v.clear(0, y, hz);
            }
            for (int x = -hx + 2; x <= hx - 2; x += 2) {                     // rows of shelves
                for (int z = -hz + 1; z <= hz - 2; z++) {
                    if (z == 0) {
                        continue;
                    }
                    int h = rng.range(1, 3);
                    for (int y = 2; y < 2 + h; y++) {
                        v.put(x, y, z, rng.chance(0.2) ? "chiseled_bookshelf" : "bookshelf");
                    }
                    if (rng.chance(0.25)) {
                        v.put(x, 2 + h, z, "cobweb");
                    }
                }
            }
            v.put(-hx + 1, 2, -hz + 1, "lectern[facing=south]");
            v.put(hx - 1, 2, -hz + 1, "lectern[facing=south]");
            v.put(0, 2, -hz + 1, "enchanting_table");
            rubble(v, r - 1, 18);
            flowers(v, r, 0.12, (x, z) -> Math.abs(x) <= hx + 1 && Math.abs(z) <= hz + 1);
        }
    }

    /** A thin stone tower with a ladder up to a little room at the top: bed, chest, books and a campfire. */
    static final class HermitTower extends SmallStructure {
        HermitTower(Context c) {
            super(c);
        }

        @Override
        protected void draw(Vox v, int r) {
            int h = 20;
            walls(v, 2, 2, 1, h + 5, y -> y % 6 == 0 ? "mossy_cobblestone" : "cobblestone");
            for (int y = 2; y <= h; y++) {
                v.put(0, y, -1, "ladder[facing=south]");
            }
            v.put(0, 1, -1, "ladder[facing=south]");
            for (int y = 2; y <= 3; y++) {
                v.clear(0, y, 2);
            }
            floor(v, 2, 2, 1, PLANK);
            floor(v, 2, 2, h, PLANK);
            v.clear(0, h, -1);
            v.put(0, h, -1, "ladder[facing=south]");
            for (int y = h + 2; y <= h + 3; y++) {
                v.put(2, y, 0, "glass_pane");
                v.put(-2, y, 0, "glass_pane");
                v.put(0, y, 2, "glass_pane");
            }
            v.put(-1, h + 1, 1, "red_bed[facing=north,part=foot]");
            v.put(-1, h + 1, 0, "red_bed[facing=north,part=head]");
            v.put(1, h + 1, 1, "chest[facing=west]#loot=chests/village/village_cartographer");
            v.put(1, h + 1, 0, "bookshelf");
            v.put(1, h + 3, -1, "lantern");
            pyramid(v, 3, 3, h + 6, "spruce_planks");
            v.put(0, h + 10, 0, "campfire[lit=true]");
            flowers(v, r, 0.15, (x, z) -> Math.abs(x) <= 3 && Math.abs(z) <= 3);
        }
    }
}
