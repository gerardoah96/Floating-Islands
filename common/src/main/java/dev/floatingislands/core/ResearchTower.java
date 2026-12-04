package dev.floatingislands.core;

/**
 * A research tower: a wide round tower of deepslate with blackstone trim, a different lab on every floor, and a spiral
 * stair that runs all the way up, through the glass observatory dome on the roof to a lookout deck at its top; copper
 * pipes outside; a tesla-coil spire on top; a greenhouse and a generator shed at its foot. On a very big island the
 * spare ground holds glass greenhouses, each enclosing a different biome.
 */
final class ResearchTower extends SmallStructure {
    private static final int R = 11, FLOOR = 10;
    /** Create's cut deepslate bricks and small deepslate bricks when Create is installed, vanilla deepslate otherwise. */
    private static final String WALL = "create:cut_deepslate_bricks|deepslate_bricks", BAND = "create:small_deepslate_bricks|deepslate_tiles",
            TRIM = "polished_blackstone_bricks", FLOOR_TRIM = "polished_blackstone";

    ResearchTower(Context c) {
        super(c);
    }

    @Override
    protected Prefab.Zone[] stairs() {
        return new Prefab.Zone[]{new Prefab.Zone(0, 0, 3.8)};
    }

    /**
     * On a very big island: two to four glass greenhouses round the tower, each enclosing a different random biome
     * (modded biomes too) with its real biome changed to match, a door facing the tower and a path to it.
     */
    @Override
    protected String afterPlace() {
        int half = Math.min(shape.sizeX, shape.sizeZ) / 2;
        int biggest = Limits.clamp(half / 5, 9, 16);
        java.util.Set<String> used = new java.util.LinkedHashSet<>();
        Weathering age = new Weathering(plan.age(), plan.seed() ^ 0x5151, 1, biggest, new Prefab.Zone[0]);
        java.util.List<int[]> domes = new java.util.ArrayList<>();
        BiomePicker biomes = context.allBiomes();                            // Nether and End biomes too
        for (int tries = 0; tries < 1500; tries++) {                         // as many as fit round the tower, of mixed sizes
            int radius = rng.range(7, biggest);
            double a = rng.uniform(0, 2 * Math.PI), d = rng.uniform(R + 10 + radius, half - radius - 3);
            int gx = (int) Math.round(Math.cos(a) * d), gz = (int) Math.round(Math.sin(a) * d);
            if (d <= R + 10 + radius || clashesWithAnnex(gx, gz, radius) || !roomFor(gx, gz, radius + 2)
                    || domes.stream().anyMatch(o -> Math.hypot(o[0] - gx, o[1] - gz) < o[2] + radius + 5)) {
                continue;
            }
            BiomeStyle style = biomes.pick(rng, s -> !used.contains(s.id()));
            used.add(style.id());
            double len = Math.hypot(gx, gz);
            greenhouse(gx, gz, radius, -gx / len, -gz / len, style, age);
            domes.add(new int[]{gx, gz, radius});
        }
        int joined = domes.isEmpty() ? 0 : passages(domes);
        return (airlockEnd > 0 ? "a sterile way in through two glass domes" : "no room for the glass way in")
                + (domes.isEmpty() ? "" : ", " + domes.size() + " greenhouses (" + String.join(", ", used) + "), " + joined
                + " joined by glass passages under the ground");
    }

    private final java.util.Set<Long> stairSteps = new java.util.HashSet<>();

    /** How deep under the island's top the glass passages run (their floor). */
    private static final int PASSAGE_DEPTH = 5;

    /**
     * Glass passages under the ground from the tower to the greenhouses, like the world tree's roots: a stair down
     * from the tower's ground floor, then a main passage with branches splitting off it (each greenhouse joins the
     * nearest part already reached), each coming up into its greenhouse by a stair. Returns how many are joined.
     */
    private int passages(java.util.List<int[]> domes) {
        int floor = top - PASSAGE_DEPTH;
        java.util.Set<Long> carved = new java.util.HashSet<>();
        java.util.List<int[]> shell = new java.util.ArrayList<>();         // {x, y, z} glass, laid after all the carving
        int[] hub = ramp(-4, 0, -1, 0, top + 1, floor, carved, shell);    // down from the tower's ground floor, westwards
        java.util.List<int[]> reached = new java.util.ArrayList<>(java.util.List.of(hub));
        java.util.List<int[]> left = new java.util.ArrayList<>(domes);
        int joined = 0;
        while (!left.isEmpty()) {                                           // nearest greenhouse to anything reached so far
            int[] best = null, from = null;
            double bestD = Double.MAX_VALUE;
            for (int[] d : left) {
                for (int[] p : reached) {
                    double dd = Math.hypot(d[0] - p[0], d[1] - p[1]);
                    if (dd < bestD) {
                        bestD = dd;
                        best = d;
                        from = p;
                    }
                }
            }
            left.remove(best);
            double ax = from[0] - best[0], az = from[1] - best[1];          // the stair up into it, from the side facing the way
            int dx = Math.abs(ax) >= Math.abs(az) ? (int) Math.signum(ax) : 0, dz = dx == 0 ? (int) Math.signum(az) : 0;
            int in = Math.max(1, best[2] - 6);
            int ex = best[0] + dx * in, ez = best[1] + dz * in;
            int foot[] = {ex + dx * (PASSAGE_DEPTH + 2), ez + dz * (PASSAGE_DEPTH + 2)};
            if (!solidUnder(from[0], from[1], foot[0], foot[1])) {
                continue;                                                   // the island is too thin on the way
            }
            ramp(ex, ez, dx, dz, top, floor, carved, shell);
            passage(from[0], from[1], foot[0], foot[1], floor, carved, shell);
            reached.add(foot);
            joined++;
        }
        for (int[] g : shell) {
            if (!carved.contains(BlockBuffer.key(g[0], g[1], g[2]))) {
                buffer.set(g[0], g[1], g[2], "glass");
            }
        }
        for (long k : carved) {                                             // no water or lava pouring in
            int x = BlockBuffer.keyX(k), y = BlockBuffer.keyY(k), z = BlockBuffer.keyZ(k);
            for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                String n = buffer.get(x + d[0], y + d[1], z + d[2]);
                if (n != null && (n.contains("water") || n.contains("lava")) && !carved.contains(BlockBuffer.key(x + d[0], y + d[1], z + d[2]))) {
                    buffer.set(x + d[0], y + d[1], z + d[2], "glass");
                }
            }
        }
        return joined;
    }

    /** True if the island is thick enough for a passage all the way from one point to the other (island coordinates). */
    private boolean solidUnder(int x0, int z0, int x1, int z1) {
        double len = Math.hypot(x1 - x0, z1 - z0);
        for (double t = 0; t <= len; t += 1) {
            int x = (int) Math.round(x0 + (x1 - x0) * t / Math.max(1, len)), z = (int) Math.round(z0 + (z1 - z0) * t / Math.max(1, len));
            if (shape.depthAt(x, z) < PASSAGE_DEPTH + 4) {
                return false;
            }
        }
        return true;
    }

    /**
     * A straight stair, three wide, from a floor at level (the cell's block at y = level, island coordinates ex, ez) down
     * along (dx, dz) to the passages' floor; its glass walls and roof only below the ground. Returns its foot.
     */
    private int[] ramp(int ex, int ez, int dx, int dz, int level, int floor, java.util.Set<Long> carved, java.util.List<int[]> shell) {
        int steps = level - floor + 1;
        String facing = dx > 0 ? "west" : dx < 0 ? "east" : dz > 0 ? "north" : "south";   // climbing back towards the top
        for (int k = 1; k <= steps + 1; k++) {
            int y = k <= steps ? level - k + 1 : floor;
            for (int w = -1; w <= 1; w++) {
                int x = cx + ex + dx * k - dz * w, z = cz + ez + dz * k + dx * w;
                buffer.set(x, y, z, k <= steps ? "polished_blackstone_brick_stairs[facing=" + facing + "]" : CLEAN);
                if (k <= steps) {
                    stairSteps.add(BlockBuffer.key(x, y, z));
                }
                for (int h = 1; h <= 3; h++) {
                    buffer.set(x, y + h, z, BlockBuffer.AIR);
                    carved.add(BlockBuffer.key(x, y + h, z));
                }
                carved.add(BlockBuffer.key(x, y, z));
                if (y + 4 <= top - 1) {
                    shell.add(new int[]{x, y + 4, z});
                }
            }
            for (int w = -2; w <= 2; w += 4) {
                int x = cx + ex + dx * k - dz * w, z = cz + ez + dz * k + dx * w;
                for (int h = 0; h <= 4; h++) {
                    if (y + h <= (level > top ? top : top - 1)) {
                        shell.add(new int[]{x, y + h, z});
                    }
                }
            }
        }
        return new int[]{ex + dx * (steps + 1), ez + dz * (steps + 1)};
    }

    /** A straight glass passage under the ground, three wide and three high inside (island coordinates). */
    private void passage(int x0, int z0, int x1, int z1, int floor, java.util.Set<Long> carved, java.util.List<int[]> shell) {
        double len = Math.hypot(x1 - x0, z1 - z0), ux = (x1 - x0) / Math.max(1e-9, len), uz = (z1 - z0) / Math.max(1e-9, len);
        for (double t = -1.5; t <= len + 1.5; t += 0.4) {
            for (double w = -2.6; w <= 2.6; w += 0.4) {
                int x = cx + (int) Math.round(x0 + ux * t - uz * w), z = cz + (int) Math.round(z0 + uz * t + ux * w);
                if (Math.abs(w) <= 1.4) {
                    if (!carved.contains(BlockBuffer.key(x, floor, z))) {
                        buffer.set(x, floor, z, CLEAN);
                    }
                    for (int h = 1; h <= 3; h++) {
                        if (!stairSteps.contains(BlockBuffer.key(x, floor + h, z))) {   // a stair's steps stay
                            buffer.set(x, floor + h, z, BlockBuffer.AIR);
                            carved.add(BlockBuffer.key(x, floor + h, z));
                        }
                    }
                    carved.add(BlockBuffer.key(x, floor, z));
                    shell.add(new int[]{x, floor + 4, z});
                } else {
                    for (int h = 0; h <= 4; h++) {
                        shell.add(new int[]{x, floor + h, z});
                    }
                }
            }
        }
    }

    /** True if a greenhouse here would sit on the small greenhouse or the generator shed by the tower's foot. */
    private boolean clashesWithAnnex(int gx, int gz, int radius) {
        if (airlockEnd > 0 && Math.abs(gx) < airlockHalf + radius + 3 && gz > R - radius - 3 && gz < airlockEnd + radius + 3) {
            return true;                                                    // the way in, out from the door
        }
        return Math.hypot(gx - (-R - 9), gz - 4) < radius + 8 || Math.hypot(gx - (R + 8), gz + 6) < radius + 7;
    }

    private boolean roomFor(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx += 2) {
            for (int dz = -r; dz <= r; dz += 2) {
                if (dx * dx + dz * dz <= r * r && shape.depthAt(x + dx, z + dz) < 4) {
                    return false;
                }
            }
        }
        return true;
    }

    /** One greenhouse: a glass dome with blackstone ribs on a stone ring, a biome inside, a door and a path to the tower. */
    private void greenhouse(int gx, int gz, int r, double doorX, double doorZ, BiomeStyle style, Weathering age) {
        new DomeGarden(buffer, rng).paintUnderDome(cx + gx, top, cz + gz, r, doorX, doorZ, style);
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                for (int dy = 0; dy <= r; dy++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > r - 1 && d <= r) {
                        boolean rib = dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz);
                        String b = dy == 0 ? FLOOR_TRIM : rib ? TRIM : "glass";
                        String aged = dy == 0 ? b : age.apply(b, gx + dx, dy, gz + dz);
                        if (aged != null) {
                            buffer.set(cx + gx + dx, top + 1 + dy, cz + gz + dz, aged);
                        }
                    }
                }
            }
        }
        for (int s = r - 2; s <= r + 1; s++) {                              // the door, 3 by 3, facing the tower
            for (int w = -1; w <= 1; w++) {
                for (int y = 1; y <= 3; y++) {
                    buffer.set(cx + gx + (int) Math.round(doorX * s - doorZ * w), top + y, cz + gz + (int) Math.round(doorZ * s + doorX * w), BlockBuffer.AIR);
                }
            }
        }
        double len = Math.hypot(gx, gz);
        for (double s = R + 2; s < len - r + 1; s += 0.5) {                 // a path to the tower (round other domes it meets)
            for (int w = -1; w <= 1; w++) {
                int x = (int) Math.round(gx / len * s - gz / len * w), z = (int) Math.round(gz / len * s + gx / len * w);
                if (shape.depthAt(x, z) > 2 && buffer.get(cx + x, top + 1, cz + z) == null) {
                    buffer.set(cx + x, top, cz + z, "dirt_path");
                }
            }
        }
        context.biomeAreas().add(new BiomeArea(style.id(), cx + gx, cz + gz, r, top - 3, top + r + 2));
    }

    @Override
    protected void draw(Vox v, int r) {
        int floors = Limits.clamp((room - 4 - R - 13) / FLOOR, 4, 9), body = FLOOR * floors;
        for (int y = 1; y <= body; y++) {
            boolean band = (y - 1) % FLOOR == 0;
            ring(v, 0, y, 0, R - 2, R, band ? TRIM : Math.floorMod(y, 7) == 0 ? BAND : WALL);
        }
        for (int k = 0; k <= floors; k++) {
            ring(v, 0, 1 + FLOOR * k, 0, 0, R - 2, k == floors ? FLOOR_TRIM : PLANK);
        }
        for (int k = 0; k < floors; k++) {                                  // windows on every floor
            for (int w = 0; w < 8; w++) {
                double a = w * Math.PI / 4 + k * 0.4;
                for (int y = 4 + FLOOR * k; y <= 6 + FLOOR * k; y++) {
                    for (int d = -1; d <= 0; d++) {
                        int x = (int) Math.round(Math.cos(a) * (R - 1) - Math.sin(a) * d), z = (int) Math.round(Math.sin(a) * (R - 1) + Math.cos(a) * d);
                        if (!(k == 0 && z > 0 && Math.abs(x) <= 1)) {
                            v.put(x, y, z, "glass_pane");
                            v.put((int) Math.round(Math.cos(a) * R - Math.sin(a) * d), y, (int) Math.round(Math.sin(a) * R + Math.cos(a) * d), "glass_pane");
                        }
                    }
                }
            }
        }
        for (int y = 2; y <= 4; y++) {                                      // the door
            for (int x = -1; x <= 1; x++) {
                for (int z = R - 2; z <= R; z++) {
                    v.clear(x, y, z);
                }
            }
        }
        int lookout = body + 1 + 6;                                          // the stair runs on up into the dome, with headroom
        spiral(v, 0, 0, 1.4, 3.6, 1, lookout, FLOOR, 0.2, FLOOR_TRIM, "polished_blackstone_brick_stairs");
        for (int k = 0; k < floors; k++) {
            lab(v, k, 2 + FLOOR * k);
        }
        for (int i = 0; i < 4; i++) {                                       // pipes down the outside
            double a = Math.PI / 4 + i * Math.PI / 2;
            int x = (int) Math.round(Math.cos(a) * (R + 1)), z = (int) Math.round(Math.sin(a) * (R + 1));
            for (int y = 1; y <= body; y++) {
                v.put(x, y, z, y % 7 == 0 ? "waxed_cut_copper" : "waxed_exposed_copper");
            }
        }
        int roof = body + 1;                                                 // the observatory dome
        ring(v, 0, roof, 0, 0, R + 1.5, FLOOR_TRIM);
        for (int dx = -R; dx <= R; dx++) {
            for (int dy = 1; dy <= R; dy++) {
                for (int dz = -R; dz <= R; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > R - 1 && d <= R) {
                        boolean rib = Math.abs(dx) <= 0 || Math.abs(dz) <= 0 || Math.abs(Math.abs(dx) - Math.abs(dz)) == 0;
                        v.put(dx, roof + dy, dz, rib ? TRIM : "glass");
                    }
                }
            }
        }
        for (int y = roof + 1; y <= roof + 3; y++) {
            v.put(5, y, 0, "waxed_cut_copper");
        }
        for (int k = 0; k <= 4; k++) {                                       // the telescope, clear of the stair
            v.put(5 + k, roof + 4 + (int) Math.round(k * 0.8), 0, k == 4 ? "lightning_rod[facing=east]" : "waxed_copper_block");
        }
        v.put(5, roof + 1, 4, "lectern[facing=north]");
        v.put(-5, roof + 1, 4, "cartography_table");
        ring(v, 0, lookout, 0, 3.6, 5.5, FLOOR_TRIM);                        // the lookout deck at the top of the stair
        ring(v, 0, lookout + 1, 0, 4.6, 5.5, "polished_blackstone_wall");
        int spire = roof + R + 1;                                            // the tesla spire
        for (int y = spire; y <= spire + 9; y++) {
            v.put(0, y, 0, y % 3 == 0 ? "waxed_copper_block" : "iron_bars");
            if (y == spire) {
                ring(v, 0, y, 0, 0, 1.5, FLOOR_TRIM);
            }
            if (y % 3 == 0) {
                ring(v, 0, y, 0, 0.5, 1.6 + (spire + 9 - y) * 0.1, "waxed_cut_copper");
            }
        }
        v.put(0, spire + 10, 0, "lightning_rod[facing=up]");
        annex(v);
        airlock(v);
        for (int y = lookout + 1; y <= lookout + 3; y++) {                  // nothing over the stair's top and the deck
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    double d = Math.hypot(x, z), dome = Math.sqrt(x * x + (y - roof) * (y - roof) + z * z);
                    if (d <= 4.5 && dome <= R - 1) {
                        v.clear(x, y, z);
                    }
                }
            }
        }
    }

    /** Where the way in reaches (z), or 0 without one: greenhouses keep clear of it. */
    private int airlockEnd;
    private int airlockHalf;

    private static final String CLEAN = "smooth_quartz", SEAL = "polished_blackstone";
    private static final String GLASS_DOOR = "create:framed_glass_door|iron_door";

    /**
     * The sterile way in, out from the tower's door on the island's surface: a small glass tunnel with a glass door,
     * a small glass dome, a glass tunnel, a larger glass dome, and a glass tunnel to the tower; an iron door at every
     * joint, with a button each side. Left out where the island has no room for it.
     */
    private void airlock(Vox v) {
        int[][] sizes = {{7, 5}, {6, 4}, {5, 4}};
        for (int[] sz : sizes) {
            int rl = sz[0], rs = sz[1];
            int t1 = R + 3, zl = t1 + rl, t2 = zl + rl + 3, zs = t2 + rs, end = zs + rs + 4;
            boolean room = true;
            for (int z = R; z <= end + 1 && room; z++) {
                for (int x = -rl - 1; x <= rl + 1 && room; x++) {
                    boolean inside = Math.abs(x) <= 2 || Math.hypot(x, z - zl) <= rl + 1 || Math.hypot(x, z - zs) <= rs + 1;
                    room = !inside || shape.depthAt(x, z) > 3;
                }
            }
            if (!room) {
                continue;
            }
            airlockEnd = end + 1;
            airlockHalf = rl + 1;
            tunnel(v, R + 1, zl - rl + 1);
            dome(v, zl, rl, false);
            tunnel(v, zl + rl - 1, zs - rs + 1);
            dome(v, zs, rs, true);
            tunnel(v, zs + rs - 1, end);
            door(v, R, "iron_door", true);                                  // into the tower
            door(v, zl - rl + 1, "iron_door", true);                         // the large dome
            door(v, zl + rl - 1, "iron_door", true);
            door(v, zs - rs + 1, "iron_door", true);                         // the small dome
            door(v, zs + rs - 1, "iron_door", true);
            door(v, end, GLASS_DOOR, false);                                 // the way in from outside
            return;
        }
    }

    /** Each choice of a block ("a|b") with the same state. */
    private static String withState(String choices, String state) {
        StringBuilder out = new StringBuilder();
        for (String c : choices.split("\\|")) {
            out.append(out.length() == 0 ? "" : "|").append(c).append(state);
        }
        return out.toString();
    }

    /** A glass tunnel along z, three wide and three high inside, on the island's surface. */
    private void tunnel(Vox v, int z0, int z1) {
        for (int z = z0; z <= z1; z++) {
            for (int x = -2; x <= 2; x++) {
                v.put(x, 1, z, Math.abs(x) == 2 ? SEAL : CLEAN);
                v.put(x, 5, z, "glass");
                for (int y = 2; y <= 4; y++) {
                    if (Math.abs(x) == 2) {
                        v.put(x, y, z, "glass");
                    } else {
                        v.clear(x, y, z);
                    }
                }
            }
        }
    }

    /** A glass dome on the surface, a clean white floor, lit; the small one with basins to wash in. */
    private void dome(Vox v, int zc, int r, boolean small) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double flat = Math.hypot(dx, dz);
                if (flat <= r) {
                    v.put(dx, 1, zc + dz, flat > r - 1 ? SEAL : CLEAN);
                }
                for (int dy = 1; dy <= r; dy++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > r - 1 && d <= r) {
                        boolean rib = dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz);
                        v.put(dx, 1 + dy, zc + dz, rib ? TRIM : "glass");
                    } else if (d <= r - 1) {
                        v.clear(dx, 1 + dy, zc + dz);
                    }
                }
            }
        }
        for (int z = zc - r; z <= zc + r; z++) {                            // the way through
            for (int x = -1; x <= 1; x++) {
                for (int y = 2; y <= 4; y++) {
                    v.clear(x, y, z);
                }
            }
        }
        v.put(0, 1 + r, zc, "sea_lantern");
        if (small) {
            v.put(-r + 2, 2, zc, "water_cauldron[level=3]");
            v.put(r - 2, 2, zc, "water_cauldron[level=3]");
        } else {
            v.put(-r + 2, 2, zc - 1, "brewing_stand");
            v.put(-r + 2, 2, zc + 1, "lectern[facing=east]");
            v.put(r - 2, 2, zc - 1, "smithing_table");
            v.put(r - 2, 2, zc + 1, "cartography_table");
        }
    }

    /** A door in a wall across the way at z: a blackstone frame, the door, and (for iron) a button on each side. */
    private void door(Vox v, int z, String door, boolean buttons) {
        for (int x = -1; x <= 1; x++) {
            for (int y = 2; y <= 4; y++) {
                if (x != 0 || y == 4) {
                    v.put(x, y, z, TRIM);
                }
            }
        }
        v.put(0, 2, z, withState(door, "[facing=south,half=lower,hinge=left,open=false]"));
        v.put(0, 3, z, withState(door, "[facing=south,half=upper,hinge=left,open=false]"));
        if (buttons) {
            v.put(1, 3, z + 1, "stone_button[face=wall,facing=south]");
            v.put(1, 3, z - 1, "stone_button[face=wall,facing=north]");
        }
    }

    /** One floor's lab, round the wall, with carpet and lanterns. Each floor gets the next theme. */
    private void lab(Vox v, int k, int y) {
        String[][] themes = {
                {"bookshelf", "bookshelf", "lectern[facing=north]", "chiseled_bookshelf", "bookshelf"},
                {"brewing_stand", "water_cauldron[level=3]", "potted_red_mushroom", "barrel[facing=up]", "brewing_stand"},
                {"bookshelf", "bookshelf", "bookshelf", "candle[candles=3,lit=true]", "bookshelf"},
                {"cartography_table", "lectern[facing=north]", "loom[facing=north]", "crafting_table", "chest[facing=north]#loot=chests/stronghold_library"},
                {"smithing_table", "anvil[facing=north]", "grindstone[face=floor,facing=north]", "crafter", "blast_furnace[facing=north]"},
                {"waxed_copper_bulb[lit=true]", "redstone_lamp[lit=true]", "barrel[facing=up]", "waxed_copper_bulb[lit=true]", "chest[facing=north]#loot=chests/simple_dungeon"}};
        String[] items = themes[k % themes.length];
        double wall = R - 2.6;
        for (int i = 0; i < 14; i++) {
            double a = i * 2 * Math.PI / 14 + 0.2;
            int x = (int) Math.round(Math.cos(a) * wall), z = (int) Math.round(Math.sin(a) * wall);
            if (k == 0 && z > 0 && Math.abs(x) <= 2) {
                continue;
            }
            String item = items[i % items.length];
            v.put(x, y, z, item);
            if (item.equals("bookshelf")) {
                v.put(x, y + 1, z, "bookshelf");
            }
        }
        if (k % themes.length == 2) {
            v.put(4, y, 0, "enchanting_table");
        }
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                double d = Math.hypot(x, z);
                if (d > 3.8 && d < 5.2 && !v.has(x, y, z)) {
                    v.put(x, y, z, k % 2 == 0 ? "cyan_carpet" : "light_gray_carpet");
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + 0.6;
            int x = (int) Math.round(Math.cos(a) * 5), z = (int) Math.round(Math.sin(a) * 5);
            v.put(x, y + FLOOR - 3, z, "chain[axis=y]");
            v.put(x, y + FLOOR - 4, z, "lantern[hanging=true]");
        }
    }

    /** A greenhouse and a generator shed at the tower's foot, if the island has room for them. */
    private void annex(Vox v) {
        int gx = -R - 9, gz = 4;
        if (shape.depthAt(gx - 4, gz - 3) > 2 && shape.depthAt(gx + 4, gz + 3) > 2) {
            for (int x = -4; x <= 4; x++) {
                for (int z = -3; z <= 3; z++) {
                    boolean edge = Math.abs(x) == 4 || Math.abs(z) == 3;
                    for (int y = 1; y <= 4; y++) {
                        if (edge) {
                            v.put(gx + x, y, gz + z, y == 1 ? "polished_andesite" : "glass");
                        }
                    }
                    v.put(gx + x, 5, gz + z, "glass");
                    if (!edge) {
                        v.put(gx + x, 0, gz + z, "moss_block");
                        if (rng.chance(0.4)) {
                            v.put(gx + x, 1, gz + z, rng.chance(0.5) ? "azalea" : "fern");
                        }
                    }
                }
            }
            v.clear(gx + 4, 2, gz);
            v.clear(gx + 4, 3, gz);
        }
        int sx = R + 8, sz = -6;
        if (shape.depthAt(sx - 3, sz - 2) > 2 && shape.depthAt(sx + 3, sz + 2) > 2) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -2; z <= 2; z++) {
                    boolean edge = Math.abs(x) == 3 || Math.abs(z) == 2;
                    for (int y = 1; y <= 4; y++) {
                        if (edge) {
                            v.put(sx + x, y, sz + z, "bricks");
                        }
                    }
                    v.put(sx + x, 5, sz + z, "waxed_weathered_cut_copper");
                }
            }
            v.clear(sx - 3, 2, sz);
            v.clear(sx - 3, 3, sz);
            v.put(sx + 1, 1, sz - 1, "blast_furnace[facing=south]");
            v.put(sx + 2, 1, sz, "furnace[facing=west]");
            v.put(sx + 1, 3, sz + 1, "lantern");
            for (int x = R; x < sx - 3; x++) {
                v.put(x, 3, sz, "waxed_exposed_copper");                     // the pipe to the tower
            }
        }
    }
}
