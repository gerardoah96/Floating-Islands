package dev.floatingislands.core;

/**
 * A dystopian, stacked village covering the whole island: streets of houses across the top, up to three decks on
 * pillars above with more houses, and storeys built into the island itself, each running from deep inside out to the
 * island's sides, where barred openings look out. A stair tower in the middle joins every level, above and below.
 */
final class TieredVillage extends SmallStructure {
    private static final int PLOT = 12, TIER = 12, STOREY = 6;
    /** Villagers in about a third of the houses, and never more than this many, so a big village does not slow a server. */
    private static final int MOST_VILLAGERS = 40;
    private int villagers;
    private static final String[] WALLS = {"deepslate_bricks", "bricks", "stone_bricks", "polished_blackstone_bricks", "mud_bricks", "deepslate_tiles"};

    TieredVillage(Context c) {
        super(c);
    }

    @Override
    protected Prefab.Zone[] stairs() {
        return new Prefab.Zone[]{new Prefab.Zone(0, 0, 4.5)};
    }

    @Override
    protected void draw(Vox v, int r) {
        int half = Math.max(shape.sizeX, shape.sizeZ) / 2 + 2, a = half;
        int tiers = Math.max(0, Math.min(rng.range(1, 3), (room - 10) / TIER - 1));
        for (int x = -a; x <= a; x++) {                                     // streets
            for (int z = -a; z <= a; z++) {
                if ((street(x) || street(z)) && shape.depthAt(x, z) > 2) {
                    v.put(x, 0, z, Math.floorMod(x * 7 + z * 3, 5) == 0 ? "andesite" : "polished_andesite");
                }
            }
        }
        for (int t = 0; t <= tiers; t++) {
            int y = 1 + TIER * t, extent = Math.max(PLOT, a - 9 * t);
            if (t > 0) {
                deck(v, y - 1, extent, TIER * t - TIER);
            }
            for (int px = -extent + PLOT / 2; px <= extent - PLOT / 2; px += PLOT) {
                for (int pz = -extent + PLOT / 2; pz <= extent - PLOT / 2; pz += PLOT) {
                    int hx = Math.floorDiv(px, PLOT) * PLOT + PLOT / 2, hz = Math.floorDiv(pz, PLOT) * PLOT + PLOT / 2;
                    if (Math.hypot(hx, hz) < 8 || !onIsland(hx, hz, 5) || rng.chance(0.12)) {
                        continue;                                           // the stair tower, the edge, or an empty plot
                    }
                    house(v, hx, y, hz);
                }
            }
        }
        int towerTop = 1 + TIER * tiers + 4;                                // the stair tower in the middle
        int storeys = storeys(v);
        int bottom = storeys == 0 ? 1 : -STOREY * storeys;
        for (int y = 1; y <= towerTop; y++) {
            ring(v, 0, y, 0, 3.6, 4.6, "deepslate_bricks");
        }
        for (int y = bottom + 1; y <= 0; y++) {
            ring(v, 0, y, 0, 0, 3.5, "air");                                 // the shaft down to the storeys under the island
        }
        spiral(v, 0, 0, 1.2, 3.5, bottom, towerTop, TIER, 0.3, "polished_deepslate", "deepslate_brick_stairs");
        for (int t = 0; t <= tiers; t++) {
            for (int y = 2 + TIER * t; y <= 4 + TIER * t; y++) {
                for (int x = -1; x <= 1; x++) {
                    v.clear(x, y, 4);
                    v.clear(x, y, 3);
                }
            }
        }
    }

    /** True if every column within r of this one is island, deep enough to build on. */
    private boolean onIsland(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx += r) {
            for (int dz = -r; dz <= r; dz += r) {
                if (shape.depthAt(x + dx, z + dz) < 3) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Storeys built into the island: each one runs under the whole island wherever the rock is deep enough, with rock
     * pillars holding up the ceiling, lit streets, a few rooms, and, where the storey reaches the island's sloping
     * side, barred openings looking out. Returns how many there are.
     */
    private int storeys(Vox v) {
        int count = Limits.clamp((shape.depthAt(0, 0) - 10) / STOREY, 0, 3);
        for (int k = 1; k <= count; k++) {
            int floor = -STOREY * k;
            for (int x = -shape.reachX; x <= shape.reachX; x++) {
                for (int z = -shape.reachZ; z <= shape.reachZ; z++) {
                    if (shape.depthAt(x, z) < -floor + 3) {
                        continue;                                           // no rock under this part of the storey
                    }
                    boolean edge = false;
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        edge |= shape.depthAt(x + d[0], z + d[1]) < -floor + 3;
                    }
                    if (edge) {                                             // the island's side: a shell with barred openings
                        if (Math.floorMod(x + z, 3) != 0) {
                            v.put(x, floor + 2, z, "iron_bars");
                            v.put(x, floor + 3, z, "iron_bars");
                        }
                        continue;
                    }
                    boolean pillar = Math.floorMod(x, 8) == 0 && Math.floorMod(z, 8) == 0;
                    v.put(x, floor, z, street(x) || street(z) ? "polished_andesite" : "deepslate_tiles");
                    for (int y = floor + 1; y <= floor + 4; y++) {
                        v.put(x, y, z, pillar ? "polished_deepslate" : "air");
                    }
                    if (Math.floorMod(x, 8) == 4 && Math.floorMod(z, 8) == 4) {
                        v.put(x, floor + 4, z, "chain[axis=y]");
                        v.put(x, floor + 3, z, "lantern[hanging=true]");
                    }
                }
            }
            for (int px = -shape.reachX + PLOT; px <= shape.reachX - PLOT; px += PLOT) {   // rooms along the streets
                for (int pz = -shape.reachZ + PLOT; pz <= shape.reachZ - PLOT; pz += PLOT) {
                    int hx = Math.floorDiv(px, PLOT) * PLOT + PLOT / 2, hz = Math.floorDiv(pz, PLOT) * PLOT + PLOT / 2;
                    if (Math.hypot(hx, hz) < 8 || shape.depthAt(hx - 4, hz - 4) < -floor + 5 || shape.depthAt(hx + 4, hz + 4) < -floor + 5
                            || shape.depthAt(hx - 4, hz + 4) < -floor + 5 || shape.depthAt(hx + 4, hz - 4) < -floor + 5 || rng.chance(0.35)) {
                        continue;
                    }
                    room(v, hx, floor + 1, hz, k == count);              // the bottom storey is the jail
                }
            }
        }
        return count;
    }

    /**
     * A room in a storey under the island: deepslate walls, an iron door, a barred window and a bed. An ordinary room
     * has a chest and pressure plates on both sides of its door; a jail cell (the bottom storey) has no chest and only a
     * button outside, so whoever is inside stays there.
     */
    private void room(Vox v, int cx, int y, int cz, boolean cell) {
        int hx = 3, hz = 3;
        for (int x = -hx; x <= hx; x++) {
            for (int z = -hz; z <= hz; z++) {
                if (Math.abs(x) == hx || Math.abs(z) == hz) {
                    for (int k = 0; k < 4; k++) {
                        v.put(cx + x, y + k, cz + z, "deepslate_bricks");
                    }
                }
            }
        }
        v.put(cx, y, cz + hz, "iron_door[facing=south,half=lower,hinge=left,open=false]");
        v.put(cx, y + 1, cz + hz, "iron_door[facing=south,half=upper,hinge=left,open=false]");
        v.put(cx - hx, y + 1, cz, "iron_bars");
        v.put(cx - hx + 1, y, cz - hz + 1, "red_bed[facing=north,part=head]");
        v.put(cx - hx + 1, y, cz - hz + 2, "red_bed[facing=north,part=foot]");
        if (cell) {
            v.put(cx + 1, y + 1, cz + hz + 1, "stone_button[face=wall,facing=south]");   // outside only
        } else {
            v.put(cx + hx - 1, y, cz - hz + 1, "chest[facing=south]#loot=chests/village/village_plains_house");
            v.put(cx, y, cz + hz + 1, "polished_blackstone_pressure_plate");
            v.put(cx, y, cz + hz - 1, "polished_blackstone_pressure_plate");
        }
        v.put(cx, y + 3, cz, "chain[axis=y]");
        v.put(cx, y + 2, cz, "lantern[hanging=true]");
    }

    /** Job blocks, one per house, so the villager living there takes a profession. */
    private static final String[] JOBS = {"composter", "smithing_table", "lectern[facing=north]", "barrel[facing=up]", "blast_furnace[facing=north]",
            "smoker[facing=north]", "cartography_table", "brewing_stand", "fletching_table", "loom[facing=north]",
            "grindstone[face=floor,facing=north]", "stonecutter[facing=north]", "cauldron"};

    private static boolean street(int c) {
        return Math.floorMod(c + PLOT / 2, PLOT) < 3;
    }

    /** A deck on pillars standing on the level below, with light wells, lanterns under it and a railing round it. */
    private void deck(Vox v, int y, int extent, int below) {
        for (int x = -extent; x <= extent; x++) {
            for (int z = -extent; z <= extent; z++) {
                if (shape.norm(x, z, -6) > 1) {
                    continue;                                               // decks stay over the island
                }
                boolean rim = shape.norm(x + 1, z, -6) > 1 || shape.norm(x - 1, z, -6) > 1 || shape.norm(x, z + 1, -6) > 1 || shape.norm(x, z - 1, -6) > 1;
                boolean crossing = Math.floorMod(x + PLOT / 2, PLOT) == 1 && Math.floorMod(z + PLOT / 2, PLOT) == 1;
                v.put(x, y, z, crossing ? "glass" : Math.floorMod(x + z, 9) == 0 ? "waxed_exposed_cut_copper" : "deepslate_tiles");
                if (rim || Math.abs(x) == extent || Math.abs(z) == extent) {
                    v.put(x, y + 1, z, "iron_bars");
                }
                boolean pillar = Math.floorMod(x + PLOT / 2, PLOT) == 0 && Math.floorMod(z + PLOT / 2, PLOT) == 0;
                if (pillar) {
                    for (int py = below + 1; py < y; py++) {
                        v.put(x, py, z, "polished_deepslate");
                    }
                }
                if (crossing && Math.hypot(x, z) > 6) {
                    v.put(x + 1, y - 1, z + 1, "chain[axis=y]");
                    v.put(x + 1, y - 2, z + 1, "lantern[hanging=true]");
                }
            }
        }
    }

    /** A small flat-roofed house: walls, a door to the street, barred windows, a bed, a lantern and a copper pipe. */
    private void house(Vox v, int cx, int y, int cz) {
        int hx = rng.range(2, 3), hz = rng.range(2, 3), h = rng.range(4, 6);
        String wall = WALLS[rng.range(0, WALLS.length - 1)];
        for (int x = -hx; x <= hx; x++) {
            for (int z = -hz; z <= hz; z++) {
                boolean edge = Math.abs(x) == hx || Math.abs(z) == hz;
                for (int k = 0; k <= h; k++) {
                    if (edge || k == 0) {
                        v.put(cx + x, y + k, cz + z, k == 0 && !edge ? PLANK : wall);
                    }
                }
                v.put(cx + x, y + h + 1, cz + z, "polished_blackstone_slab");
            }
        }
        v.clear(cx, y + 1, cz + hz);
        v.clear(cx, y + 2, cz + hz);
        v.put(cx, y + 1, cz + hz, "dark_oak_door[facing=south,half=lower,hinge=left,open=false]");
        v.put(cx, y + 2, cz + hz, "dark_oak_door[facing=south,half=upper,hinge=left,open=false]");
        v.put(cx - hx, y + 2, cz, "iron_bars");
        v.put(cx + hx, y + 2, cz, "iron_bars");
        v.put(cx, y + 2, cz - hz, "iron_bars");
        v.put(cx - hx + 1, y + 1, cz - hz + 1, "red_bed[facing=north,part=head]");   // a whole bed: the villager's home
        v.put(cx - hx + 1, y + 1, cz - hz + 2, "red_bed[facing=north,part=foot]");
        v.put(cx + hx - 1, y + 1, cz - hz + 1, JOBS[rng.range(0, JOBS.length - 1)]);  // a job, so the villager takes it
        v.put(cx, y + h, cz, "chain[axis=y]");                                // a lantern hanging from the roof
        v.put(cx, y + h - 1, cz, "lantern[hanging=true]");
        if (villagers < MOST_VILLAGERS && rng.chance(0.35)) {
            v.put(cx + hx - 1, y + 1, cz + hz - 1, "air#villager");            // the villager who lives here
            villagers++;
        }
        if (rng.chance(0.5)) {
            for (int k = 1; k <= 3; k++) {
                v.put(cx + hx - 1, y + h + 1 + k, cz - hz + 1, "waxed_exposed_copper");
            }
        }
    }
}
