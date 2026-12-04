package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A world tree that is the whole island: one massive trunk covering almost all of it, its bark made of a few very
 * thick coils with only a slight twist, and roots that run over the island and past its edges, hanging down its sides.
 *
 * The trunk is hollow: a wide cylinder with a thick central trunk rising up its middle and a spiral ramp climbing
 * round the inside of the wall (a screw turned inside out), with a good gap between the two, lit by torches and glow
 * berries. Groups of branches at different heights carry flat, cone-skirted layers of leaves, stacked like a pagoda
 * and smaller toward the top; the ramp opens onto each one through a door in the wall, and comes out through an
 * opening onto the flat top. Every layer has a farm, with rarer trees, plants and crops the higher it is.
 *
 * The wood suits the world: dark oak and azalea in the overworld, crimson in the Nether, warped in the End.
 */
final class WorldTree extends SmallStructure {
    private static final int COILS = 6;
    private final String log, wood, plank, slab, deck;
    private final String[] leaves;
    private final boolean overworld;
    /** The floating continent's central tree: three times as wide, up to the height limit, with a root hall and a taproot. */
    private final boolean continent;
    /** For the continent: how far below the island top the root hall's floor is. */
    private final int hallDepth;
    private final int ramp, headroom;
    /** How many spiral ramps climb the inside of the trunk, evenly spaced round it (four in the continent's tree). */
    private final int ramps;
    /** The ramp's lowest step, from the island top (1 normally; just above the root hall in the continent's tree). */
    private int rampBase = 1;
    private int farms, spans;

    WorldTree(Context c) {
        this(c, false, 0, null, null);
    }

    /** Game structures for the root hall's town (the continent's tree), and where the planned ones go once placed. */
    private final GameStructures structures;
    private final java.util.List<long[]> town;
    private int buildings;

    /**
     * @param continent  the floating continent's central tree, with its root hall hallDepth below the island top
     * @param structures where its root hall's Cobblemon buildings come from (null for none)
     * @param town       collects those buildings' placements
     */
    WorldTree(Context c, boolean continent, int hallDepth, GameStructures structures, java.util.List<long[]> town) {
        super(c);
        this.structures = structures;
        this.town = town;
        this.continent = continent;
        this.hallDepth = hallDepth;
        this.ramp = continent ? 6 : 4;
        this.headroom = continent ? 5 : 4;
        this.ramps = continent ? 4 : 2;                                     // the regular tree: two ramps, opposite each other
        overworld = c.plan().realm() == Realm.OVERWORLD;
        switch (c.plan().realm()) {
            case NETHER -> {
                log = "crimson_stem";
                wood = "crimson_hyphae";
                plank = "crimson_planks";
                slab = "crimson_slab";
                deck = "crimson_nylium";
                leaves = new String[]{"nether_wart_block", "nether_wart_block", "crimson_hyphae", "shroomlight"};
            }
            case END -> {
                log = "warped_stem";
                wood = "warped_hyphae";
                plank = "warped_planks";
                slab = "warped_slab";
                deck = "warped_nylium";
                leaves = new String[]{"warped_wart_block", "warped_wart_block", "warped_wart_block", "shroomlight"};
            }
            default -> {
                log = "dark_oak_log";
                wood = "dark_oak_wood";
                plank = "dark_oak_planks";
                slab = "dark_oak_slab";
                deck = "moss_block";
                leaves = new String[]{"azalea_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]", "dark_oak_leaves[persistent=true]",
                        "azalea_leaves[persistent=true]"};
            }
        }
    }

    @Override
    protected boolean reachesPastEdge() {
        return true;
    }

    @Override
    protected void beforeDraw() {
        Hollow.carve(buffer, shape, cx, cz, top, -1);
        if (continent) {                                                    // the pit inside the trunk, down to the root hall
            int inner = trunk() - wall();
            for (int dx = -inner; dx <= inner; dx++) {
                for (int dz = -inner; dz <= inner; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d >= inner - 0.5) {
                        continue;
                    }
                    for (int y = -hallDepth + 1; y <= 0; y++) {
                        if (y < 0 || d < inner - ramp - 2.5) {              // a ledge stays round the wall at the top level
                            buffer.set(cx + dx, top + y, cz + dz, BlockBuffer.AIR);
                        }
                    }
                }
            }
        }
    }

    private int half() {
        return Math.min(shape.sizeX, shape.sizeZ) / 2;
    }

    /** The trunk's outer radius: most of the island. */
    /** The inside radius of the continent tree's trunk (where its root hall ends), for an island whose shorter side is given. */
    static int continentInner(int shorterSide) {
        int trunk = Limits.clamp((int) Math.round(shorterSide / 2 * 0.72), 30, 216);
        return trunk - Limits.clamp((int) Math.round(trunk * 0.05), 8, 12);
    }

    private int trunk() {
        return trunkFor(half(), continent);
    }

    private static int trunkFor(int half, boolean continent) {
        return Limits.clamp((int) Math.round(half * 0.72), 30, continent ? 216 : 72);
    }

    /** The continent tree's top floor, for the room there is over the island (10 under the limit, so its trees can grow). */
    private static int continentHeight(int room) {
        return Math.max(40, room - 12);
    }

    /** The floors, {y, spread} from the bottom up: branches out from the trunk with a deck and a skirt of leaves on each. */
    private static List<int[]> decks(int half, int outer, int height) {
        int layers = Limits.clamp((height - 40) / 24 + 2, 3, 7);
        int first = Math.min(Math.max(32, height / (layers + 1)), height - 10);
        List<int[]> decks = new ArrayList<>();
        for (int k = 0; k < layers; k++) {
            int y = k == layers - 1 ? height : first + (int) Math.round((height - first) * k / (double) (layers - 1));
            int spread = (int) Math.round(outer + (half * 1.3 - outer) * (1 - k / (double) layers) + 8);
            decks.add(new int[]{y, spread});
        }
        return decks;
    }

    /**
     * How low the continent tree's leaves come (with the glow berries and vines hanging from them) at a distance from its
     * middle, from the island top, or Integer.MAX_VALUE where they do not reach: so the islands under them keep their
     * trees below them.
     *
     * @param shorterSide the central island's shorter side
     * @param room        how far above its top the height limit is
     */
    public static int continentCanopy(int shorterSide, int room, double dist) {
        int half = shorterSide / 2, outer = trunkFor(half, true);
        int low = Integer.MAX_VALUE;
        for (int[] d : decks(half, outer, continentHeight(room))) {
            int y = d[0], spread = d[1], flat = flat(outer, spread);
            if (dist * 0.94 > spread) {
                continue;                                                   // the wavy edge reaches 6% further at most
            }
            double far = Math.min(spread, dist * 1.06);
            int bottom = far <= flat ? y - 8 : y - (int) Math.round(6 * (far - flat) / Math.max(1, spread - flat)) - 9;
            low = Math.min(low, bottom);
        }
        return low;
    }

    private int wall() {
        return continent ? Limits.clamp((int) Math.round(trunk() * 0.05), 8, 12) : Limits.clamp((int) Math.round(trunk() * 0.09), 5, 7);
    }

    /** Inside the trunk is kept walkable until it is very old. */
    @Override
    protected Prefab.Zone[] stairs() {
        return new Prefab.Zone[]{new Prefab.Zone(0, 0, trunk() - wall())};
    }

    /** One turn of the ramp climbs this many blocks. */
    private int pitch(int inner) {
        if (continent) {                                                    // one block up for every 11 walked
            return Limits.clamp((int) Math.round(2 * Math.PI * (inner - ramp / 2.0) / 11), 24, 140);
        }
        return Limits.clamp((int) Math.round(2 * Math.PI * (inner - ramp / 2.0) / 7), 18, 40);
    }

    /** The first ramp's height at an angle on a given turn. */
    private int rampY(double angle, int turn, int pitch) {
        return rampY(angle, turn, pitch, 0);
    }

    /** Where ramp k starts: the ramps are spread evenly round the trunk. */
    private double start(int k) {
        return k * 2 * Math.PI / ramps;
    }

    /** Ramp k's height at an angle on a given turn. */
    private int rampY(double angle, int turn, int pitch, int k) {
        double a = (((angle - start(k)) % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI);
        return rampBase + (int) Math.floor((a / (2 * Math.PI) + turn) * pitch);
    }

    /** The nearest ramp at or below a height at an angle, and the nearest above it (any of the ramps), as {below, above}. */
    private int[] around(double angle, int y, int pitch) {
        int below = Integer.MIN_VALUE, above = Integer.MAX_VALUE;
        for (int k = 0; k < ramps; k++) {
            int t = Math.floorDiv(y - rampBase, pitch);
            for (int q = t - 1; q <= t + 1; q++) {
                int ry = rampY(angle, q, pitch, k);
                if (ry <= y) {
                    below = Math.max(below, ry);
                } else {
                    above = Math.min(above, ry);
                }
            }
        }
        return new int[]{below, above};
    }

    @Override
    protected void draw(Vox v, int r) {
        int half = half(), outer = trunk(), wall = wall(), inner = outer - wall;
        int core = continent ? Limits.clamp((int) Math.round(outer * 0.21), 12, 45) : Limits.clamp((int) Math.round(outer * 0.24), 8, 18);
        int height = Math.max(30, Math.min(190, room - 14));               // room on top for the summit's trees
        int crown = 0;                                                      // the continent's tree: its spire's top, at the height limit
        int foot = 1;                                                       // the lowest layer of the trunk's wall
        if (continent) {
            crown = room - 1;
            height = continentHeight(room);                                 // the top floor stays 10 under the limit so its trees can grow
            foot = -hallDepth;
            rampBase = -hallDepth + 6;                                      // above the doorways to the roots
        }
        int pitch = pitch(inner);
        double twist = rng.uniform(0, 2 * Math.PI), turn = Math.PI / 2;     // a quarter turn from the foot to the top
        double thin = plan.wear();

        // The trunk: a thick wall of coiled wood, flared out over the island at its foot.
        int flareTop = 16, flareTo = (int) Math.round(half * 0.95);
        for (int y = foot; y <= height; y++) {
            double phase = twist + turn * y / height;
            double flare = y >= 1 && y < flareTop ? (flareTo - outer) * Math.pow(1 - y / (double) flareTop, 2) : 0;
            int reach = outer + (int) Math.ceil(flare) + 3;
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d < inner - 0.5 || d > reach) {
                        continue;
                    }
                    double a = Math.atan2(dz, dx);
                    double bulge = (continent ? 0.025 : 0.055) * outer * Math.cos(COILS * (a - phase));
                    double edge = outer + bulge + flare;
                    if (d <= edge) {
                        boolean seam = Math.cos(COILS * (a - phase)) < -0.93;      // the grooves between the coils
                        v.put(dx, y, dz, seam ? log + "[axis=y]" : wood);
                    }
                }
            }
        }
        // The central trunk, its own coils twisting the other way, hollow-cored to save weight.
        for (int y = foot; y <= height; y++) {
            double phase = -twist - turn * y / height;
            for (int dx = -core - 2; dx <= core + 2; dx++) {
                for (int dz = -core - 2; dz <= core + 2; dz++) {
                    double d = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
                    double edge = core + 1.2 * Math.cos(4 * (a - phase));
                    if (d <= edge && d > core - 3.5) {
                        v.put(dx, y, dz, wood);
                    }
                }
            }
        }
        // The ramp round the inside of the wall, with headroom kept clear, lit as it climbs.
        int turns = (height - rampBase) / pitch + 1;
        for (int dx = -inner; dx <= inner; dx++) {
            for (int dz = -inner; dz <= inner; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < inner - ramp - 0.5 || d >= inner - 0.5) {
                    continue;
                }
                double a = Math.atan2(dz, dx);
                for (int rk = 0; rk < ramps; rk++)
                for (int t = 0; t < turns; t++) {
                    int y = rampY(a, t, pitch, rk);
                    if (y >= height) {
                        continue;                                           // the last step is one under the top floor
                    }
                    for (int k = 1; k <= headroom; k++) {
                        if (y + k <= 0 && continent) {
                            v.put(dx, y + k, dz, BlockBuffer.AIR);           // under the ledge round the top of the pit
                        } else {
                            v.clear(dx, y + k, dz);
                        }
                        stairs.add(new int[]{dx, y + k, dz}, null);
                    }
                    boolean step = rampY(a - 0.02, t, pitch, rk) < y;       // where the ramp rises a block
                    v.put(dx, y, dz, step ? slab + "[type=bottom]" : plank);   // a half step where it rises: no jumping
                    stairs.add(new int[]{dx, y, dz}, step ? slab + "[type=bottom]" : plank);
                }
            }
        }
        for (int rk = 0; rk < ramps; rk++)
        for (int t = 0; t < turns; t++) {                                   // torches on its inner edge, glow berries under it
            for (double a = 0; a < 2 * Math.PI; a += 9.0 / inner) {
                int y = rampY(a, t, pitch, rk);
                if (y >= height - 2) {
                    continue;
                }
                double d = inner - ramp + 0.2;
                int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
                if (Math.floorMod((int) (a * 100) + t, 2) == 0) {
                    v.put(x, y + 1, z, overworld ? "torch" : "soul_torch");
                } else if (overworld && y > 4) {
                    v.put(x, y - 1, z, "cave_vines_plant[berries=true]");
                    v.put(x, y - 2, z, "cave_vines[berries=true]");
                }
            }
        }
        for (int y = 6; y < height - 2; y += 8) {                            // torches round the central trunk
            for (int k = 0; k < 4; k++) {
                double a = k * Math.PI / 2 + y * 0.3;
                int x = (int) Math.round(Math.cos(a) * (core + 2)), z = (int) Math.round(Math.sin(a) * (core + 2));
                if (!v.has(x, y, z)) {
                    v.put(x, y, z, (overworld ? "wall_torch" : "soul_wall_torch") + "[facing=" + facing(Math.cos(a), Math.sin(a)) + "]");
                }
            }
        }
        if (continent) {
            hall(v, inner, core, pitch);
            spire(v, core, height, crown);
            int[] span = rootSpan(core);
            arenaSpan = span;
            braidedRoot(v, core, span);
            arena(v, core, span);
            undersideRoots(v, inner);
            footDoor(v, inner, flareTo, pitch);
        } else {
            for (int y = 1; y <= 5; y++) {                                  // the door at the foot, facing south
                for (int x = -2; x <= 2; x++) {
                    for (int z = inner - 2; z <= flareTo + 2; z++) {
                        if (y < 5 || Math.abs(x) < 2) {
                            v.clear(x, y, z);
                        }
                    }
                }
            }
            for (int x = -3; x <= 3; x++) {                                 // lit round its mouth, so it is easy to find
                for (int y = 1; y <= 6; y++) {
                    if (Math.abs(x) < 3 && y < 6) {
                        continue;
                    }
                    for (int z = flareTo + 3; z > inner; z--) {             // on the outside of the wood, however far the flare goes
                        if (bark(v.get(x, y, z))) {
                            v.put(x, y, z, "shroomlight");
                            break;
                        }
                    }
                    for (int z = inner - 2; z < flareTo; z++) {             // and on the inside, framing the way out
                        if (bark(v.get(x, y, z))) {
                            v.put(x, y, z, "shroomlight");
                            break;
                        }
                    }
                }
            }
        }

        // The layers: branches out from the trunk, a deck of moss on them, a skirt of leaves round it. All of them first,
        // then the doorways, then the farms, so no farm is laid where a branch comes up through a floor.
        List<int[]> decks = decks(half, outer, height);
        floors = decks;
        for (int k = 0; k < decks.size(); k++) {
            int y = decks.get(k)[0], spread = decks.get(k)[1];
            boolean summit = k == decks.size() - 1;
            layer(v, y, inner, outer, spread, flat(outer, spread), summit, thin, rng.fork("layer" + k));
            branches(v, y, outer, spread, rng.fork("branches" + k));
        }
        for (int k = 0; k < decks.size() - 1; k++) {
            int y = decks.get(k)[0];
            for (int rk = 0; rk < ramps; rk++) {
                door(v, y, inner, wall, pitch, rk, flat(outer, decks.get(k)[1]));
            }
        }
        // The opening at the top, where the ramp comes out onto the summit.
        for (int dx = -inner; dx <= inner; dx++) {
            for (int dz = -inner; dz <= inner; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < inner - ramp - 0.5 || d >= inner - 0.5) {
                    continue;
                }
                double a = Math.atan2(dz, dx);
                for (int rk = 0; rk < ramps; rk++)
                for (int t = 0; t < turns; t++) {
                    int ry = rampY(a, t, pitch, rk);
                    if (ry >= height - headroom - 1 && ry < height) {
                        for (int yy = ry + 1; yy <= height + 1; yy++) {
                            v.clear(dx, yy, dz);
                        }
                    }
                }
            }
        }
        spans(v, core, inner, height, pitch, continent ? 6.0 : 3.0);
        roots(v, flareTo, outer);
        for (int k = 0; k < decks.size(); k++) {
            int y = decks.get(k)[0], flat = flat(outer, decks.get(k)[1]);
            boolean summit = k == decks.size() - 1;
            Floor role = role(k, decks.size());
            int from = summit ? core + 4 : outer + 1;
            if (summit && overworld) {
                wildTop(v, y, from, flat - 1, rng.fork("wild"));         // berries, mints and apricorns growing loose
            } else if (continent) {                                         // a wide floor: rings of plots out to the leaves (three at most)
                int step = 15;
                for (int ring = 0; ring < 3 && from + step * ring + 9 < flat - 1; ring++) {
                    farm(v, y, from + step * ring, Math.min(flat - 1, from + step * (ring + 1) - 3), role, rng.fork("farm" + k + "." + ring));
                }
            } else {
                farm(v, y, from, flat - 1, role, rng.fork("farm" + k));
            }
        }
        glow(v, decks, outer);
        vines(v, inner, outer, core, foot, height, flareTo);
        if (continent && arenaSpan != null && arenaSpan[2] != Integer.MIN_VALUE) {
            for (int k = 0; k < 4; k++) {                                   // carved last, so nothing crosses them
                shaft(v, core, Math.PI / 4 + k * Math.PI / 2, -hallDepth, arenaSpan, inner);
            }
        }
        fireproof(v);                                                       // (after the ways down: their stairs reach the stands)
        stairs.restore(v);                                                  // roots and branches never cover a stair: drawn over them, undone
        if (townLater != null && townTaken != null) {
            for (int[] w : ways) {                                          // the ways down stay clear of the town, above and under the floor
                townTaken.add(new int[]{w[0] - w[2], w[1] - w[2], w[0] + w[2], w[1] + w[2]});
            }
        }
        if (townLater != null) {
            town(v, townLater[0], townLater[1], townLater[2], townTaken);
        }
        if (townLater != null) {
            stampCourts(v, townLater[2]);                                   // whole: nothing drawn since cuts into a court
        }
        clearHoles(v);
        anchorTorches(v);
    }

    /** Takes away any torch with nothing solid to stand on (or, a wall torch, to hang on): no torch floats. */
    private void anchorTorches(Vox v) {
        java.util.List<int[]> loose = new ArrayList<>();
        v.forEach((key, b) -> {
            if (!b.contains("torch") || b.contains("torchflower")) {
                return;
            }
            int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
            int hx = x, hy = y - 1, hz = z;
            if (b.contains("wall_torch")) {                                  // hangs on the block behind it
                hy = y;
                if (b.contains("facing=north")) hz = z + 1;
                else if (b.contains("facing=south")) hz = z - 1;
                else if (b.contains("facing=east")) hx = x - 1;
                else hx = x + 1;
            }
            String holder = v.has(hx, hy, hz) ? v.get(hx, hy, hz) : buffer.get(cx + hx, top + hy, cz + hz);
            if (!holdsTorch(holder)) {
                loose.add(new int[]{x, y, z});
            }
        });
        loose.forEach(p -> v.clear(p[0], p[1], p[2]));
    }

    /**
     * Light under the tree: glow lichen on the undersides of its roots and of the lowest layer of leaves, shroomlights
     * set into the wood below the island top, and shroomlights in the trunk's outside and the branches in the shade of
     * every floor, so the tree is not dark under its canopy. (The leaves' own undersides get glow berries and lichen as
     * they are laid, and the island's underside gets glow lichen after it is placed.)
     */
    private int foot = 1;

    private void glow(Vox v, List<int[]> decks, int outer) {
        foot = continent ? -hallDepth : 1;
        int lowestDeck = decks.get(0)[0];
        java.util.List<long[]> lichen = new ArrayList<>(), shroom = new ArrayList<>();
        v.forEach((key, b) -> {
            int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
            boolean wood = bark(b), leaf = b.contains("leaves");
            long h = key * 0x9E3779B97F4A7C15L >>> 40;
            if (wood && y >= 1 && h % 1000 < 30 && shaded(decks, y) && Math.hypot(x, z) > outer - 1.5 && exposed(v, x, y, z)) {
                shroom.add(new long[]{x, y, z});                            // in the shade of a floor: the trunk's outside, the branches
                return;
            }
            if (wood && y >= foot && h % 1000 < 22 && exposed(v, x, y, z)) {
                shroom.add(new long[]{x, y, z});                            // inside too: the wall's inner face, the central trunk, the spans
                return;
            }
            if (b.equals(plank) && y >= foot && h % 1000 < 12 && !v.has(x, y + 1, z)) {
                shroom.add(new long[]{x, y, z});                            // and now and then in the floors: ramps, doorways, the hall
                return;
            }
            if (!(wood && y < 1 || leaf && y < lowestDeck && y > lowestDeck - 12)) {
                return;
            }
            boolean open = !v.has(x, y - 1, z) && empty(x, y - 1, z);
            if (open && h % 100 < (wood ? 45 : 22)) {
                lichen.add(new long[]{x, y - 1, z});
            } else if (wood && y < -2 && h % 1000 < 12) {
                shroom.add(new long[]{x, y, z});
            }
        });
        lichen.forEach(p -> v.put((int) p[0], (int) p[1], (int) p[2], "glow_lichen[up=true]"));
        shroom.forEach(p -> v.put((int) p[0], (int) p[1], (int) p[2], "shroomlight"));
    }

    /** True for a height up to 28 under a floor, where its leaves shade it. */
    private static boolean shaded(List<int[]> decks, int y) {
        for (int[] d : decks) {
            if (y < d[0] - 1 && y >= d[0] - 28) {
                return true;
            }
        }
        return false;
    }

    /** True if a cell has open air on a side or under it (so a light set into it shows). */
    private static boolean exposed(Vox v, int x, int y, int z) {
        return !v.has(x + 1, y, z) || !v.has(x - 1, y, z) || !v.has(x, y, z + 1) || !v.has(x, y, z - 1) || !v.has(x, y - 1, z);
    }

    /** True if the island has nothing at this spot (from the island top), so a plant can hang there. */
    private boolean empty(int x, int y, int z) {
        String b = buffer.get(cx + x, top + y, cz + z);
        return b == null || b.equals(BlockBuffer.AIR);
    }

    /**
     * Branch-like spans from the central trunk out to the inside of the wall, now and then up the tree. Each crosses the
     * ramp's ring between two turns of it, clear of the headroom over the lower turn and under the upper one, so the
     * stairs are never covered; none crosses at a floor's doorway or at the door at the foot.
     */
    private void spans(Vox v, int core, int inner, int height, int pitch, double thickest) {
        Rng r = rng.fork("spans");
        int every = continent ? 8 : 12;
        for (int y = continent ? 24 : 10; y < height - 12; y += r.range(every - 3, every + 4)) {
            double first = r.uniform(0, 2 * Math.PI);
            for (int pair = 0; pair < 2; pair++) {                            // two at a time, on roughly opposite sides
                double a = first + pair * (Math.PI + r.uniform(-0.8, 0.8));
                int[] gap = around(a, y, pitch);
                int low = gap[0] + headroom + 2, high = gap[1] - 3;
                double radius = Math.min(thickest, (high - low) / 2.0 - 1);
                if (radius < 1.5 || continent && low < 22 || near(v, a, inner, (low + high) / 2)) {   // over the root hall's buildings
                    continue;
                }
                double mid = (low + high) / 2.0, ca = Math.cos(a), sa = Math.sin(a);
                double rise = r.uniform(-pitch * 0.4, pitch * 0.4) / ramps;     // the trunk end may sit higher or lower
                rise = Math.min(rise, height - 4 - radius * 1.3 - mid);         // but always under the top floor
                if (high > height - 4) {
                    continue;
                }
                double[] from = {ca * (core - 1), mid + rise, sa * (core - 1)};
                double[] bend = {ca * (core + (inner - core) * 0.55), mid + rise * 0.3, sa * (core + (inner - core) * 0.55)};
                double[] to = {ca * (inner + 1.5), mid, sa * (inner + 1.5)};
                tube(v, from, bend, radius * 1.3, radius * 1.1, wood);
                tube(v, bend, to, radius * 1.1, radius, wood);
                spans++;
            }
        }
    }

    /** True if a doorway through the wall (a floor's door, or the door at the foot) is near this angle and height. */
    private boolean near(Vox v, double a, int inner, double y) {
        if (y < 9) {
            return true;
        }
        int x = (int) Math.round(Math.cos(a) * (inner + 2)), z = (int) Math.round(Math.sin(a) * (inner + 2));
        for (int dy = -8; dy <= 8; dy++) {
            String b = v.get(x, (int) y + dy, z);
            if (b != null && b.equals(plank)) {
                return true;                                                // a floor's door passage runs through here
            }
        }
        return false;
    }

    /**
     * The continent tree's root hall: a flat round floor at the foot of the pit inside the trunk, lit by lamp posts. The
     * ramps end six blocks above it (over the doorways the roots cut through the wall), and a straight stair runs from
     * each one's last step down onto the floor. On it stands a village: with Cobblemon, a Pokemon Center, a store and two
     * department stores on four sides of the trunk, four battle courts between them and a Cobblemon village round them
     * all; without it, a plain village. The four arena entrances ring the trunk (see {@link #arena}).
     */
    private void hall(Vox v, int inner, int core, int pitch) {
        int floor = -hallDepth;
        for (int dx = -inner; dx <= inner; dx++) {
            for (int dz = -inner; dz <= inner; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < inner - 0.5) {                                      // four deep: planks over three of the tree's wood (dirt goes
                    v.put(dx, floor, dz, (dx * 7 + dz * 3) % 11 == 0 ? slab.replace("slab", "planks") : plank);   // in under a building's own dirt)
                    for (int k = 1; k <= 3; k++) {
                        v.put(dx, floor - k, dz, wood);
                    }
                }
            }
        }
        for (int k = 0; k < 24; k++) {                                      // lamp posts in a ring by the wall
            double a = k * Math.PI / 12, d = inner - ramp - 8;
            boolean onStair = false;
            for (int rk = 0; rk < ramps; rk++) {                            // not on a stair down from a ramp
                double a0 = start(rk) + (ramp / 2.0) / (inner - ramp / 2.0);
                onStair |= Math.abs(Math.atan2(Math.sin(a - a0), Math.cos(a - a0))) < (ramp / 2.0 + 2) / d;
            }
            if (onStair) {
                continue;
            }
            int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
            v.put(x, floor + 1, z, plank.replace("planks", "fence"));
            v.put(x, floor + 2, z, plank.replace("planks", "fence"));
            v.put(x, floor + 3, z, overworld ? "lantern" : "soul_lantern");
        }
        underHall(inner);
        for (int rk = 0; rk < ramps; rk++) {                                // from each ramp's foot a straight stair down to the floor
            double a0 = start(rk) + (ramp / 2.0) / (inner - ramp / 2.0), ca = Math.cos(a0), sa = Math.sin(a0);
            String face = facing(ca, sa);
            int drop = rampBase - floor;                                    // half a block at a time: slab, plank, slab... to the floor
            for (int k = 1; k < 2 * drop; k++) {
                double d = inner - ramp - k;
                int y = k % 2 == 1 ? rampBase + 1 - (k + 1) / 2 : rampBase - k / 2;
                String step = k % 2 == 1 ? slab + "[type=bottom]" : plank;
                for (double w = -ramp / 2.0; w <= ramp / 2.0; w += 0.5) {
                    int x = (int) Math.round(ca * d - sa * w), z = (int) Math.round(sa * d + ca * w);
                    v.put(x, y, z, step);
                    stairs.add(new int[]{x, y, z}, step);
                    for (int q = 1; q <= headroom; q++) {
                        if (y + q < 0) {
                            v.clear(x, y + q, z);
                            stairs.add(new int[]{x, y + q, z}, null);
                        }
                    }
                }
            }
        }
        for (double a = 0; a < 2 * Math.PI; a += 0.5 / inner) {             // a railing round the ledge at the top of the pit
            double d = inner - ramp - 2;
            int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
            if (!v.has(x, 1, z)) {
                v.put(x, 1, z, plank.replace("planks", "fence"));
            }
        }
        List<int[]> taken = new ArrayList<>();                              // rectangles the village's own pieces keep out of
        int clear = core + 22, edge = hallEdge(inner);
        // In order: the big roots round the town, the department stores inside them, small roots between, the ways
        // down (carved later), then the town inside; the courts and the Center and Mart stand outside the roots.
        List<Object[]> stores = new ArrayList<>();                          // {footprint, x, z}
        List<int[]> keep = new ArrayList<>();                               // what the roots go round
        if (Mods.cobblemon && structures != null && town != null && context.settings().townDepartmentStores) {
            for (int side = -1; side <= 1; side += 2) {                     // the department stores, north and south of the trunk
                boolean planned = false;
                for (int k = 0; k < 8 && !planned; k++) {
                    GameStructures.Footprint f = structures.plan(GameStructures.Kind.DEPARTMENT, Realm.OVERWORLD, cx, cz + side * 110, 84, 60,
                            plan.seed() + 31L * k + (side > 0 ? 7 : 0), 0);
                    if (f == null) {
                        continue;
                    }
                    double along = f.sizeZ() / 2.0, across = f.sizeX() / 2.0;
                    double d = clear + 4 + along;
                    if (Math.hypot(d + along, across) > edge - 4) {
                        continue;
                    }
                    int z = (int) Math.round(side * d);
                    stores.add(new Object[]{f, 0, z});
                    keep.add(new int[]{-f.sizeX() / 2, z - f.sizeZ() / 2, f.sizeX() / 2, z + f.sizeZ() / 2});
                    planned = true;
                }
                if (!planned) {
                    missing.add("department store " + (side < 0 ? "north" : "south"));
                }
            }
        }
        ring(inner, keep);
        bigRoots(v, inner, floor);
        for (Object[] st : stores) {
            GameStructures.Footprint f = (GameStructures.Footprint) st[0];
            int z = (int) st[2];
            building(v, f, 0, z, floor, taken, Integer.signum(z) * (Math.abs(z) - f.sizeZ() / 2.0 - 3), 0, 1, "librarian");
        }
        if (Mods.cobblemon) {
            courts(v, inner, floor, taken);
        }
        smallRoots(v, core, floor, clear, taken);
        townLater = new int[]{inner, core, floor};                          // the town goes in last, round whatever else stands on the floor
        townTaken = taken;
    }

    /** How far the big roots' middle line keeps from what they go round: their own wobble and thickness, then 8 more. */
    private static final double RING_WOBBLE = 4, RING_THICK = 12, RING_ROOM = 8 + RING_WOBBLE + RING_THICK;
    private static final int RING_STEPS = 720;
    private double[] ring;

    /**
     * The line the big roots follow round the town: a circle a little over half way to the wall, bulging out round the
     * department stores so they stand inside it with room to spare.
     */
    private void ring(int inner, List<int[]> keep) {
        double base = inner * 0.6;
        double[] want = new double[RING_STEPS];
        for (int i = 0; i < RING_STEPS; i++) {
            double a = i * 2 * Math.PI / RING_STEPS, ca = Math.cos(a), sa = Math.sin(a);
            want[i] = base;
            for (double d = 0; d < inner; d += 0.5) {
                double x = ca * d, z = sa * d;
                for (int[] k : keep) {
                    if (x >= k[0] - RING_ROOM && x <= k[2] + RING_ROOM && z >= k[1] - RING_ROOM && z <= k[3] + RING_ROOM) {
                        want[i] = Math.max(want[i], d);
                    }
                }
            }
        }
        int w = (int) Math.round(0.14 / (2 * Math.PI / RING_STEPS));       // smoothed: widened, then averaged over the same span
        double[] wide = new double[RING_STEPS];
        for (int i = 0; i < RING_STEPS; i++) {
            for (int j = -w; j <= w; j++) {
                wide[i] = Math.max(wide[i], want[Math.floorMod(i + j, RING_STEPS)]);
            }
        }
        ring = new double[RING_STEPS];
        for (int i = 0; i < RING_STEPS; i++) {
            double sum = 0;
            for (int j = -w; j <= w; j++) {
                sum += wide[Math.floorMod(i + j, RING_STEPS)];
            }
            ring[i] = sum / (2 * w + 1);
        }
    }

    /** The big roots' middle line at an angle. */
    private double ringAt(double a) {
        double i = Math.floorMod((long) Math.floor(a / (2 * Math.PI) * RING_STEPS * 1000), (long) RING_STEPS * 1000) / 1000.0;
        int i0 = (int) Math.floor(i);
        double t = i - i0;
        return ring[i0 % RING_STEPS] * (1 - t) + ring[(i0 + 1) % RING_STEPS] * t;
    }

    /** True if a rectangle on the hall floor is inside the big roots (with room to spare) or, when outside, beyond them. */
    private boolean byRing(int minX, int minZ, int maxX, int maxZ, boolean inside, double room) {
        if (ring == null) {
            return true;
        }
        for (int x = minX; x <= maxX; x += Math.max(1, Math.min(2, maxX - x))) {
            for (int z = minZ; z <= maxZ; z += Math.max(1, Math.min(2, maxZ - z))) {
                if (x != minX && x != maxX && z != minZ && z != maxZ) {
                    continue;                                               // its outline is enough
                }
                double d = Math.hypot(x, z), r = ringAt(Math.atan2(z, x));
                if (inside ? d > r - RING_WOBBLE - RING_THICK - room : d < r + RING_WOBBLE + RING_THICK + room) {
                    return false;
                }
                if (x == maxX && z == maxZ) {
                    return true;
                }
            }
            if (x == maxX) {
                break;
            }
        }
        return true;
    }

    /**
     * The big roots on the hall floor, round the town: the hall's thick roots (8 to 12 blocks round) rising out of the
     * floor and diving back in as they go round, wavering in and out, broken by gaps to walk through (where each stair
     * comes down, and on the diagonals towards the Centers and Marts).
     */
    private void bigRoots(Vox v, int inner, int floor) {
        Rng r = rng.fork("hallRoots");
        List<double[]> gaps = new ArrayList<>();                            // {angle, half width in blocks}
        for (int rk = 0; rk < ramps; rk++) {
            gaps.add(new double[]{start(rk) + (ramp / 2.0) / (inner - ramp / 2.0), r.uniform(15, 17)});   // room to walk past a root's end
        }
        for (int k = 0; k < 4; k++) {                                       // towards the Centers and Marts, on the diagonals
            gaps.add(new double[]{Math.PI / 4 + k * Math.PI / 2, r.uniform(15, 17)});
        }
        double p1 = r.uniform(0, 7), p2 = r.uniform(0, 7), p3 = r.uniform(0, 7), p4 = r.uniform(0, 7);
        double step = 0.01;
        List<double[]> seg = new ArrayList<>();                             // {angle} of the current root
        for (double a = 0; a < 2 * Math.PI + step; a += step) {
            boolean open = a >= 2 * Math.PI;
            for (double[] g : gaps) {
                double off = Math.abs(Math.atan2(Math.sin(a - g[0]), Math.cos(a - g[0])));
                open |= off * ringAt(a) < g[1];
            }
            if (!open) {
                seg.add(new double[]{a});
            } else if (!seg.isEmpty()) {
                bigRoot(v, floor, seg, p1, p2, p3, p4);
                seg.clear();
            }
        }
        if (!seg.isEmpty()) {
            bigRoot(v, floor, seg, p1, p2, p3, p4);
        }
    }

    private void bigRoot(Vox v, int floor, List<double[]> seg, double p1, double p2, double p3, double p4) {
        double a0 = seg.get(0)[0], a1 = seg.get(seg.size() - 1)[0];
        double len = (a1 - a0) * ringAt((a0 + a1) / 2);
        double[] last = null;
        for (double a = a0; a <= a1 + 1e-9; a += Math.min(2 / ringAt(a), Math.max(1e-3, a1 - a))) {
            double rr = ringAt(a) + 2.5 * Math.sin(3 * a + p1) + 1.5 * Math.sin(8 * a + p2);
            double s = (a - a0) * ringAt(a), ends = Math.min(s, len - s);
            double rad = 8 + 4 * (0.5 + 0.5 * Math.sin(s / 23 + p4));       // as thick as the hall's old big roots
            double y = floor + 3 + 4 * Math.sin(s / 14 + p3) - Math.max(0, 1 - ends / 16) * (rad + 8);   // diving into the floor at its ends
            double[] here = {Math.cos(a) * rr, y, Math.sin(a) * rr, rad};
            if (last != null) {
                capsule(v, last, here, floor - 3);
            }
            last = here;
            if (a >= a1) {
                break;
            }
        }
    }

    /** A length of root between two points (each with its radius), kept above a height so nothing shows under the floor. */
    private void capsule(Vox v, double[] p, double[] q, int lowest) {
        double rad = Math.max(p[3], q[3]);
        int x0 = (int) Math.floor(Math.min(p[0], q[0]) - rad), x1 = (int) Math.ceil(Math.max(p[0], q[0]) + rad);
        int y0 = (int) Math.floor(Math.min(p[1], q[1]) - rad), y1 = (int) Math.ceil(Math.max(p[1], q[1]) + rad);
        int z0 = (int) Math.floor(Math.min(p[2], q[2]) - rad), z1 = (int) Math.ceil(Math.max(p[2], q[2]) + rad);
        double dx = q[0] - p[0], dy = q[1] - p[1], dz = q[2] - p[2], ll = dx * dx + dy * dy + dz * dz;
        for (int x = x0; x <= x1; x++) {
            for (int y = Math.max(y0, lowest); y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    double t = ll == 0 ? 0 : Math.max(0, Math.min(1, ((x - p[0]) * dx + (y - p[1]) * dy + (z - p[2]) * dz) / ll));
                    double ex = x - p[0] - t * dx, ey = y - p[1] - t * dy, ez = z - p[2] - t * dz;
                    if (ex * ex + ey * ey + ez * ez <= Math.pow(p[3] + (q[3] - p[3]) * t, 2)) {
                        v.put(x, y, z, wood);
                    }
                }
            }
        }
    }

    /** Small roots humped here and there on the floor inside the big ones, off the department stores and the ways down. */
    private void smallRoots(Vox v, int core, int floor, int clear, List<int[]> taken) {
        if (ring == null) {
            return;
        }
        Rng r = rng.fork("smallRoots");
        int n = r.range(8, 12);
        double shaftAt = core + 11;
        for (int i = 0, tries = 0; i < n && tries < 400; tries++) {
            double a = r.uniform(0, 2 * Math.PI), d = r.uniform(clear + 4, ringAt(a) - RING_WOBBLE - RING_THICK - 6);
            double dir = r.uniform(0, 2 * Math.PI), len = r.uniform(10, 20), rad = r.uniform(2.4, 3.4), bend = r.uniform(-3, 3);
            double mx = Math.cos(a) * d, mz = Math.sin(a) * d, ux = Math.cos(dir), uz = Math.sin(dir);
            double[] p0 = {mx - ux * len / 2, floor - 2.5, mz - uz * len / 2, rad * 0.8};
            double[] pm = {mx - uz * bend, floor + r.uniform(0.8, 1.8), mz + ux * bend, rad};
            double[] p1 = {mx + ux * len / 2, floor - 2.5, mz + uz * len / 2, rad * 0.8};
            boolean ok = true;
            for (double[] q : new double[][]{p0, pm, p1, {(p0[0] + pm[0]) / 2, 0, (p0[2] + pm[2]) / 2}, {(p1[0] + pm[0]) / 2, 0, (p1[2] + pm[2]) / 2}}) {
                double qd = Math.hypot(q[0], q[2]), room = rad + 3;
                ok &= qd > clear + 2 && qd < ringAt(Math.atan2(q[2], q[0])) - RING_WOBBLE - RING_THICK - room;
                for (int k = 0; k < 4; k++) {                               // the ways down
                    double sa = Math.PI / 4 + k * Math.PI / 2;
                    ok &= Math.hypot(q[0] - Math.cos(sa) * shaftAt, q[2] - Math.sin(sa) * shaftAt) > 13 + room;
                }
                for (int[] t : taken) {
                    ok &= !(q[0] >= t[0] - room && q[0] <= t[2] + room && q[2] >= t[1] - room && q[2] <= t[3] + room);
                }
            }
            if (!ok) {
                continue;
            }
            capsule(v, p0, pm, floor - 3);
            capsule(v, pm, p1, floor - 3);
            i++;
        }
    }

    /**
     * The stairs' steps and the room over them, noted as they are laid so that whatever wood is drawn later (a root, a
     * branch, a span) can be taken off them again: a step gets its block back, the room over it its air.
     */
    private final class Stairs {
        private final List<int[]> cells = new ArrayList<>();
        private final List<String> blocks = new ArrayList<>();

        void add(int[] cell, String block) {
            cells.add(cell);
            blocks.add(block);
        }

        /** Every step and the room over it, by key. */
        java.util.Set<Long> cells() {
            java.util.Set<Long> out = new java.util.HashSet<>();
            for (int[] c : cells) {
                out.add(BlockBuffer.key(c[0], c[1], c[2]));
            }
            return out;
        }

        void restore(Vox v) {
            for (int i = 0; i < cells.size(); i++) {
                int[] c = cells.get(i);
                String now = v.get(c[0], c[1], c[2]);
                if (!grown(now)) {
                    continue;
                }
                if (blocks.get(i) != null) {
                    v.put(c[0], c[1], c[2], blocks.get(i));
                } else {
                    v.put(c[0], c[1], c[2], BlockBuffer.AIR);
                }
            }
        }

        void restore(BlockBuffer b, int ox, int oy, int oz) {
            for (int i = 0; i < cells.size(); i++) {
                int[] c = cells.get(i);
                if (grown(b.get(ox + c[0], oy + c[1], oz + c[2]))) {
                    b.set(ox + c[0], oy + c[1], oz + c[2], blocks.get(i) != null ? blocks.get(i) : BlockBuffer.AIR);
                }
            }
        }

        /** Wood that grew over a stair: the tree's own wood or logs, a root's. */
        private boolean grown(String b) {
            return b != null && (bark(b) || b.endsWith("_wood") || b.contains("_log") || b.endsWith("_hyphae") || b.endsWith("_stem")
                    || b.contains("roots"));
        }
    }

    private final Stairs stairs = new Stairs();

    private int[] townLater;
    private final List<int[]> ways = new ArrayList<>();                 // the arena's ways down: centre x, z and how far to keep clear
    private final List<int[]> holes = new ArrayList<>();                // their holes in the hall floor: centre x, z and the floor

    /**
     * Inside each way down's railing, five blocks up from the floor, nothing but the way down's own parts (its railing,
     * its post, the Poke Ball and its torches): whatever else reached in there (a root, a vine) is taken away.
     */
    private void clearHoles(Vox v) {
        for (int[] h : holes) {
            for (int dx = -9; dx <= 9; dx++) {
                for (int dz = -9; dz <= 9; dz++) {
                    if (Math.hypot(dx, dz) > 7.6 || (dx == 0 && dz == 0)) {
                        continue;
                    }
                    for (int y = h[2] + 1; y <= h[2] + 5; y++) {
                        String b = v.get(h[0] + dx, y, h[1] + dz);
                        if (b != null && !BlockBuffer.AIR.equals(b) && !b.contains("fence") && !b.contains("torch") && !b.contains("concrete")
                                && !b.contains("lantern")) {
                            v.put(h[0] + dx, y, h[1] + dz, BlockBuffer.AIR);
                        }
                    }
                }
            }
        }
    }
    private List<int[]> townTaken;

    /**
     * The hollow under the root hall is not used, so nothing should live in it: every floor in it is covered with moss
     * carpet (nothing spawns on a carpet) and its hanging lanterns are taken away. Filling it with rock would add some
     * millions of blocks to the build; the carpet does the same for spawning at a tiny cost.
     */
    private void underHall(int inner) {
        for (int dx = -inner; dx <= inner; dx++) {
            for (int dz = -inner; dz <= inner; dz++) {
                if (Math.hypot(dx, dz) >= inner - 0.5) {
                    continue;
                }
                for (int y = -hallDepth - 1; y > -shape.maxDepth - 2; y--) {
                    String here = buffer.get(cx + dx, top + y, cz + dz), below = buffer.get(cx + dx, top + y - 1, cz + dz);
                    boolean open = here == null || here.equals(BlockBuffer.AIR) || here.startsWith("lantern") || here.startsWith("chain");
                    if (here != null && (here.startsWith("lantern") || here.startsWith("chain"))) {
                        buffer.set(cx + dx, top + y, cz + dz, BlockBuffer.AIR);
                    }
                    if (open && below != null && !below.equals(BlockBuffer.AIR) && !below.startsWith("chain") && !below.startsWith("lantern")) {
                        buffer.set(cx + dx, top + y, cz + dz, "moss_carpet");
                    }
                }
            }
        }
    }

    /** The edge of the root hall's floor that buildings keep inside, clear of the ramps' feet and the lamp posts. */
    private int hallEdge(int inner) {
        return inner - ramp - 11;
    }

    /** Four battle courts on the root hall's floor, one in each quarter between the big buildings. */
    private void courts(Vox v, int inner, int floor, List<int[]> taken) {
        for (int k = 0; k < 4; k++) {                                       // east, south, west, north: each across the line to the trunk
            int ux = k == 0 ? 1 : k == 2 ? -1 : 0, uz = k == 1 ? 1 : k == 3 ? -1 : 0;
            int hx = ux != 0 ? 11 : 17, hz = ux != 0 ? 17 : 11;             // its long side square to the trunk
            int hr = ux != 0 ? hx : hz;                                     // half its depth, towards the trunk
            int c = (int) Math.round(inner * 0.70);
            if (ring != null) {                                             // outside the big roots, as near them as there is room
                c = hr + 4;
                while (c < inner && !byRing(ux * c - hx - 3, uz * c - hz - 3, ux * c + hx + 3, uz * c + hz + 3, false, 2)) {
                    c++;
                }
            }
            int x0 = ux * c, z0 = uz * c;
            if (Math.hypot(Math.abs(x0) + hx + 2, Math.abs(z0) + hz + 2) > hallEdge(inner) + 4) {
                missing.add("battle court " + (k + 1));
                continue;
            }
            courtsAt.add(new int[]{x0, z0, hx, hz});
            taken.add(new int[]{x0 - hx - 4, z0 - hz - 4, x0 + hx + 4, z0 + hz + 4});
            courts++;
        }
        stampCourts(v, floor);
    }

    private final List<int[]> courtsAt = new ArrayList<>();                 // x, z, half widths

    /**
     * The courts laid (and laid again at the end, so nothing drawn later cuts into one): the field, its lines and its
     * Poke Ball, clear air over it, and lamp posts at its corners.
     */
    private void stampCourts(Vox v, int floor) {
        for (int[] c : courtsAt) {
            int x0 = c[0], z0 = c[1], hx = c[2], hz = c[3];
            for (int dx = -hx - 3; dx <= hx + 3; dx++) {
                for (int dz = -hz - 3; dz <= hz + 3; dz++) {
                    for (int y = floor + 1; y <= floor + 6; y++) {
                        v.put(x0 + dx, y, z0 + dz, BlockBuffer.AIR);
                    }
                }
            }
            court(v, x0, floor, z0, hx, hz, 4, "green_terracotta");
            for (int sx = -1; sx <= 1; sx += 2) {                           // lamp posts at its corners
                for (int sz = -1; sz <= 1; sz += 2) {
                    int x = x0 + sx * (hx + 2), z = z0 + sz * (hz + 2);
                    for (int y = 1; y <= 3; y++) {
                        v.put(x, floor + y, z, plank.replace("planks", "fence"));
                    }
                    v.put(x, floor + 4, z, "lantern");
                }
            }
        }
    }

    private int courts;

    /**
     * A Pokemon battle court laid into a floor: a field with white lines round it, across its middle and at its quarters,
     * and the Poke Ball in its centre.
     */
    private static void court(Vox v, int x0, int y, int z0, int hx, int hz, int logo, String field) {
        boolean longX = hx > hz;                                            // which way it runs: its halves split across its length
        for (int dx = -hx; dx <= hx; dx++) {
            for (int dz = -hz; dz <= hz; dz++) {
                int along = longX ? dx : dz, half = longX ? hx : hz;
                boolean line = Math.abs(dx) == hx || Math.abs(dz) == hz || along == 0 || Math.abs(along) == half / 2;
                v.put(x0 + dx, y, z0 + dz, line ? "white_concrete" : field);
            }
        }
        for (int dx = -logo; dx <= logo; dx++) {
            for (int dz = -logo; dz <= logo; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= logo + 0.3) {
                    String b = longX ? flatBall(dz, dx, logo) : flatBall(dx, dz, logo);
                    if (logo <= 4 && dx == 0 && dz == 0) {                  // the button's middle: white glass lit from under
                        b = WHITE_GLASS;
                        v.put(x0 + dx, y - 1, z0 + dz, "shroomlight");
                    }
                    v.put(x0 + dx, y, z0 + dz, b);
                }
            }
        }
    }

    /** The Poke Ball laid into a court: a single white button with black all round it, a black band, red and white halves. */
    private static String flatBall(int dx, int dz, int r) {
        int button = Math.max(0, r / 5);
        if (Math.abs(dx) <= button + 1 && Math.abs(dz) <= button + 1) {
            return Math.abs(dx) <= button && Math.abs(dz) <= button ? "white_concrete" : "black_concrete";
        }
        if (Math.hypot(dx, dz) > r - 0.8 || dz == 0) {
            return "black_concrete";                                        // the outline and the band
        }
        return dz < 0 ? "red_concrete" : "white_concrete";
    }

    /** The Poke Ball's block at a distance from its middle and a height across it (negative: the red half). */
    private static String pokeBall(double d, double across, double r) {
        if (d > r - 0.8) {
            return "black_concrete";                                        // its outline
        }
        if (d <= r * 0.25) {
            return "white_concrete";                                        // the button
        }
        if (d <= r * 0.45 || Math.abs(across) <= Math.max(0.5, r * 0.12)) {
            return "black_concrete";                                        // the ring round the button, and the band
        }
        return across < 0 ? "red_concrete" : "white_concrete";
    }

    /**
     * The root hall's village. With Cobblemon, a Pokemon Center, a store and two department stores stand on four sides
     * of the trunk (from Cobblemon's add-ons, each with its own Nurse Joy or shopkeepers when it brings them, a villager
     * with the matching job when not); then a whole village is laid out round them on the flat floor (a Cobblemon village
     * style when one is installed), keeping only the pieces that are clear of the trunk, the arena entrances, the courts,
     * those buildings and the ramps. Without a village, a few houses.
     */
    private void town(Vox v, int inner, int core, int floor, List<int[]> taken) {
        int edge = hallEdge(inner), clear = core + 22;
        if (structures == null || town == null) {
            lamps(v, floor, clear, edge, taken);
            return;
        }
        Rng r = rng.fork("town");
        List<String> skipped = new ArrayList<>();
        if (Mods.cobblemon) {
            int pairs = 0;
            String[] corner = {"north-east", "south-west", "north-west", "south-east"};
            for (int k = 0; k < 4 && pairs < 2; k++) {                      // a Pokemon Center and a Poke Mart side by side, outside the
                int sx = k == 0 || k == 3 ? 1 : -1, sz = k == 0 || k == 2 ? -1 : 1;   // roots on two diagonals (north-east and
                int face = sz < 0 ? 2 : 0;                                  // south-west first), both doors towards the trunk
                boolean placed = false;
                for (int tryIt = 0; tryIt < 6 && !placed; tryIt++) {
                    GameStructures.Footprint center = structures.plan(GameStructures.Kind.CENTER, Realm.OVERWORLD, cx, cz, 40, 40,
                            plan.seed() + 97L * k + tryIt, face);
                    GameStructures.Footprint mart = structures.plan(GameStructures.Kind.STORE, Realm.OVERWORLD, cx, cz, 40, 40,
                            plan.seed() + 97L * k + 13 + tryIt, face);
                    if (center == null || mart == null) {
                        continue;
                    }
                    for (int d = (int) (ring == null ? inner * 0.55 : ringAt(Math.atan2(sz, sx))); d < edge && !placed; d += 2) {
                        int bx = (int) Math.round(sx * d / Math.sqrt(2)), bz = (int) Math.round(sz * d / Math.sqrt(2));
                        int oc = Math.max(center.sizeX(), center.sizeZ()) / 2 + 2, om = Math.max(mart.sizeX(), mart.sizeZ()) / 2 + 2;
                        int tx = -sz, tz = sx;                              // side by side along the roots, not in a row out to the wall
                        int xc = bx - oc * tx, zc = bz - oc * tz;
                        int xm = bx + om * tx, zm = bz + om * tz;
                        if (!roomFor(v, floor, taken, edge, xc, zc, center) || !roomFor(v, floor, taken, edge, xm, zm, mart)
                                || !byRing(xc - center.sizeX() / 2, zc - center.sizeZ() / 2, xc + center.sizeX() / 2, zc + center.sizeZ() / 2, false, 2)
                                || !byRing(xm - mart.sizeX() / 2, zm - mart.sizeZ() / 2, xm + mart.sizeX() / 2, zm + mart.sizeZ() / 2, false, 2)) {
                            continue;
                        }
                        int door = face == 2 ? 1 : -1;                      // keepers by the doors
                        building(v, center, xc, zc, floor, taken, 0, door * (center.sizeZ() / 2.0 + 2), 0, "cleric");
                        building(v, mart, xm, zm, floor, taken, 0, door * (mart.sizeZ() / 2.0 + 2), 0, "toolsmith");
                        placed = true;
                    }
                }
                if (placed) {
                    pairs++;
                } else {
                    skipped.add("Pokemon Center and Poke Mart " + corner[k]);
                }
            }
            if (pairs < 2) {
                missing.addAll(skipped);
            }
        }
        lamps(v, floor, clear, edge, taken);
        GameStructures.Fits fits = (minX, minZ, maxX, maxZ) -> {
            double far = Math.hypot(Math.max(Math.abs(minX), Math.abs(maxX)), Math.max(Math.abs(minZ), Math.abs(maxZ)));
            double nearX = Math.max(minX, Math.min(0, maxX)), nearZ = Math.max(minZ, Math.min(0, maxZ));
            if (far > (ring == null ? inner * 0.70 - 6 : edge) || Math.hypot(nearX, nearZ) < clear
                    || !byRing(minX, minZ, maxX, maxZ, true, 3)) {         // the village inside the big roots
                return false;
            }
            for (int[] t : taken) {
                if (maxX >= t[0] && minX <= t[2] && maxZ >= t[1] && minZ <= t[3]) {
                    return false;
                }
            }
            return clearOver(v, floor, minX, minZ, maxX, maxZ);             // never into a root or anything else on the floor
        };
        if (!context.settings().townVillages) {
            return;                                                         // the config leaves the village buildings out
        }
        GameStructures.Footprint village = structures.village(cx, cz, 2 * edge, 46, plan.seed() ^ 0x7111A6EL, fits);
        if (village != null) {
            town.add(new long[]{village.token(), cx, top + floor, cz});
            villageStyle = village.id();
            return;
        }
        for (int i = 0; i < 6; i++) {                                       // no village: a few houses
            double a = i * Math.PI / 3 + 0.5, d = inner * 0.78;
            int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
            GameStructures.Footprint f = structures.plan(GameStructures.Kind.HOUSE, Realm.OVERWORLD, cx + x, cz + z, 26, 30, plan.seed() + 97L * i);
            if (f == null || !fits.ok(x - f.sizeX() / 2, z - f.sizeZ() / 2, x + f.sizeX() / 2, z + f.sizeZ() / 2)) {
                continue;
            }
            town.add(new long[]{f.token(), cx + x, top + floor, cz + z});
            taken.add(new int[]{x - f.sizeX() / 2 - 3, z - f.sizeZ() / 2 - 3, x + f.sizeX() / 2 + 3, z + f.sizeZ() / 2 + 3});
            buildings++;
        }
    }

    private String villageStyle;
    private final List<String> missing = new ArrayList<>();

    /** True if a planned building centred at (x, z) stays inside the hall, off what is taken and clear of anything on the floor. */
    private boolean roomFor(Vox v, int floor, List<int[]> taken, int edge, int x, int z, GameStructures.Footprint f) {
        int minX = x - f.sizeX() / 2, minZ = z - f.sizeZ() / 2, maxX = x + f.sizeX() / 2, maxZ = z + f.sizeZ() / 2;
        return Math.hypot(Math.max(Math.abs(minX), Math.abs(maxX)), Math.max(Math.abs(minZ), Math.abs(maxZ))) <= edge + 4
                && !overlaps(taken, minX, minZ, maxX, maxZ) && clearOver(v, floor, minX, minZ, maxX, maxZ);
    }

    /** True if nothing stands on the floor over this rectangle (a root, a post, a stair), six blocks up. */
    private static boolean clearOver(Vox v, int floor, int minX, int minZ, int maxX, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = floor + 1; y <= floor + 6; y++) {
                    if (v.has(x, y, z) && !BlockBuffer.AIR.equals(v.get(x, y, z))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** True if a rectangle touches one already taken. */
    private static boolean overlaps(List<int[]> taken, int minX, int minZ, int maxX, int maxZ) {
        for (int[] t : taken) {
            if (maxX >= t[0] && minX <= t[2] && maxZ >= t[1] && minZ <= t[3]) {
                return true;
            }
        }
        return false;
    }

    /**
     * Places a planned building with its centre at (x, z) on the hall floor and keeps the village clear of it; its keeper
     * waits beside it (keepX, keepZ from its centre, or along z when keepZ is 0 and keepX is a distance) unless it brings
     * its own staff.
     */
    private boolean building(Vox v, GameStructures.Footprint f, int x, int z, int floor, List<int[]> taken, double keepX, double keepZ, int alongZ,
                             String job) {
        town.add(new long[]{f.token(), cx + x, top + floor, cz + z});
        taken.add(new int[]{x - f.sizeX() / 2 - 3, z - f.sizeZ() / 2 - 3, x + f.sizeX() / 2 + 3, z + f.sizeZ() / 2 + 3});
        buildings++;
        if (!structures.staffed(f.token())) {
            int kx = alongZ == 1 ? x : x + (int) Math.round(keepX), kz = alongZ == 1 ? (int) Math.round(keepX) : z + (int) Math.round(keepZ);
            v.put(kx, floor + 1, kz, "air#villager=" + job);
        }
        return true;
    }

    /**
     * Lamp posts across the root hall's floor, two rings of them between the trunk and the wall (not a ton, enough to
     * light it), skipping the courts and the big buildings; the village keeps clear of them.
     */
    private void lamps(Vox v, int floor, int clear, int edge, List<int[]> taken) {
        for (int ring = 0; ring < 2; ring++) {
            int n = ring == 0 ? 14 : 22;
            for (int k = 0; k < n; k++) {
                double a = (k + 0.5 * ring) * 2 * Math.PI / n;
                double d = clear + (edge - clear) * (ring == 0 ? 0.3 : 0.72);
                if (this.ring != null) {                                    // one ring inside the big roots, one outside them
                    double in = ringAt(a) - RING_WOBBLE - RING_THICK, out = ringAt(a) + RING_WOBBLE + RING_THICK;
                    d = ring == 0 ? clear + (in - clear) * 0.5 : out + (edge - out) * 0.5;
                }
                int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
                if (!clearOver(v, floor, x - 1, z - 1, x + 1, z + 1)) {
                    continue;                                               // not in a root
                }
                boolean free = true;
                for (int[] t : taken) {
                    free &= !(x >= t[0] - 1 && x <= t[2] + 1 && z >= t[1] - 1 && z <= t[3] + 1);
                }
                if (!free) {
                    continue;
                }
                for (int y = 1; y <= 3; y++) {
                    v.put(x, floor + y, z, plank.replace("planks", "fence"));
                }
                v.put(x, floor + 4, z, overworld ? "lantern" : "soul_lantern");
                taken.add(new int[]{x - 1, z - 1, x + 1, z + 1});
            }
        }
    }

    /** The continent tree's central trunk goes on above the top floor as a spire up to the height limit, crowned with leaves. */
    private void spire(Vox v, int core, int height, int crown) {
        for (int y = height + 1; y <= crown; y++) {
            double t = (y - height) / (double) Math.max(1, crown - height);
            double r = core * (1 - 0.55 * t);
            for (int dx = -core; dx <= core; dx++) {
                for (int dz = -core; dz <= core; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= r && d > r - 3.5) {
                        v.put(dx, y, dz, wood);
                    } else if (d <= r - 3.5 && y == crown) {
                        v.put(dx, y, dz, wood);
                    }
                }
            }
        }
        int cr = (int) Math.round(core * 0.45) + 5;                         // the leafy crown at the very top
        for (int dx = -cr; dx <= cr; dx++) {
            for (int dz = -cr; dz <= cr; dz++) {
                for (int dy = -4; dy <= 0; dy++) {
                    double d = Math.hypot(dx, dz) / cr, h = -dy / 4.0;
                    int y = crown + dy;
                    if (d * d + h * h <= 1 && !v.has(dx, y, dz)) {
                        v.put(dx, y, dz, leaves[Math.floorMod(dx * 31 + dz * 17 + y, leaves.length)]);
                    }
                }
            }
        }
    }

    /** The big root's thickness at its top, from the central trunk's radius. */
    private static double rootThick(int core) {
        return core * 2.4;
    }

    /** The big root's outer radius at a height, tapering from its top to a third less at its end. */
    private static double rootRadius(int core, int[] span, int y) {
        double t = (span[0] - y) / (double) Math.max(1, span[0] - span[1]);
        return rootThick(core) * (1 - 0.35 * t);
    }

    /** The big root's wall thickness at a radius. */
    private static double rootShell(double r) {
        return Math.max(6, r * 0.12);
    }

    /** The arena's court: 30 by 50 blocks. */
    private static final int ARENA_HX = 15, ARENA_HZ = 25, STANDS = 4;

    /**
     * The big root's top and end and the arena's floor in it, {from, to, arena}, from the island top. The root ends well
     * under the island (never near the ground); the arena sits about 40 under the island's underside, or
     * Integer.MIN_VALUE when there is not room for it.
     */
    private int[] rootSpan(int core) {
        int ground = -plan.topAboveGround(), from = -hallDepth - 1;
        int to = Math.min(Math.max(-shape.maxDepth - 120, ground + 25), -shape.maxDepth - 6);
        int arena = Math.max(-shape.maxDepth - 45, to + 24);
        int[] span = {from, to, arena};
        double inside = rootRadius(core, span, arena) - rootShell(rootRadius(core, span, arena));
        if (arena > -shape.maxDepth - 18 || inside < Math.hypot(ARENA_HX + STANDS + 3, ARENA_HZ + STANDS + 3)) {
            span[2] = Integer.MIN_VALUE;
        }
        return span;
    }

    /**
     * The continent's central root: the central trunk goes on down from under the root hall as a hollow root more than
     * twice as thick, through the hollow and out of the island's underside, straight down into the open air, ending well
     * above the ground (so the continent looks free to drift). Six roots braid round it as it goes, weaving into it and out
     * again, now and then swinging well out and back, leaving open loops like a pretzel. Round the arena inside it the
     * braid spreads out and the root's wall opens in tall gaps, letting the light in and the view out. Shroomlights glow
     * in it here and there.
     */
    private void braidedRoot(Vox v, int core, int[] span) {
        int from = span[0], to = span[1], arena = span[2];
        if (to >= from - 10) {
            return;
        }
        boolean open = arena != Integer.MIN_VALUE;
        double windows = rng.fork("windows").uniform(0, 2 * Math.PI);
        windowAngle = windows;
        for (int y = from; y >= to; y--) {
            double r = rootRadius(core, span, y), shell = rootShell(r);
            if (y < to + 10) {
                r *= Math.max(0.15, (y - to) / 10.0);                       // tapering off to a point at its end
            }
            double u = open ? (y - (arena + WINDOW_MID)) / WINDOW_HALF : 9;  // one opening, by the stadium's upper rows
            int rr = (int) Math.ceil(r) + 1;
            for (int dx = -rr; dx <= rr; dx++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= r && (d > r - shell || y < to + 10)) {
                        double off = Math.abs(Math.atan2(Math.sin(Math.atan2(dz, dx) - windows), Math.cos(Math.atan2(dz, dx) - windows)));
                        if (Math.abs(u) < 1 && y > to + 10) {                   // the opening runs all the way round
                            continue;
                        }
                        long h = (dx * 73856093L) ^ (y * 19349663L) ^ (dz * 83492791L);
                        int every = open && Math.abs(y - (arena + 24)) < 34 ? 24 : 160;     // many more round the stadium
                        v.put(dx, y, dz, Math.floorMod(h, every) == 0 && (d > r - 1.5 || d < r - shell + 1.5) ? "shroomlight" : wood);
                    }
                }
            }
        }
        Rng r = rng.fork("braid");
        int strands = 6;
        double twist = 2 * Math.PI / 70;                                    // a full turn round the root every 70 blocks down
        for (int i = 0; i < strands; i++) {
            double phase = i * 2 * Math.PI / strands, wave = r.uniform(0, 2 * Math.PI);
            double strand = r.uniform(8, 12);
            double loopAt = r.uniform(0.2, 0.5), loopTo = loopAt + r.uniform(0.15, 0.25), loopOut = r.uniform(14, 26);
            double[] last = null;
            for (int y = from - (int) Math.ceil(strand) - 1; y >= to + 4; y -= 3) {   // from under the hall floor: none come up through it
                double t = (from - y) / (double) Math.max(1, from - to);
                double root = rootRadius(core, span, y);
                double out = root * (0.82 + 0.3 * Math.sin(y * 0.09 + wave));  // in and out of the central root
                if (t > loopAt && t < loopTo) {                             // a pretzel loop: swinging well out and back
                    out += loopOut * Math.sin(Math.PI * (t - loopAt) / (loopTo - loopAt));
                }
                if (open) {                                                 // spreading out round the arena
                    double q = (y - (arena + 24)) / 26.0;
                    out += 20 * Math.exp(-q * q);
                }
                double rad = strand * (1 - 0.6 * t);
                out = Math.max(out, root - rootShell(root) + Math.max(2, rad) + 1);   // never into the hollow (the stadium)
                double a = phase + bandTwist(y, open, arena) * twist;       // turning slowly through the opening: across it steeply
                double[] here = {Math.cos(a) * out, y, Math.sin(a) * out};
                if (last != null) {
                    tube(v, last, here, Math.max(2, rad), Math.max(2, rad), wood);
                }
                last = here;
            }
        }
        wrap(v, core, span, windows);
    }

    /** The one opening into the stadium: its middle over the arena floor, half its height, half its width (radians). */
    private static final double WINDOW_MID = 39, WINDOW_HALF = 9.5, WINDOW_WIDE = 0.52;   // from just under the top
                                                                            // deck to past the leaf roof, a sixth of the way round
    /** How far under the root's flat end the four roots come together to a point. */
    private static final int TIP = 70;
    /** How far out from the big root the two outer roots coil, a loose shield round it. */
    private static final int SHIELD = 50;

    /** The height a braided root's turning goes by: through the opening it turns a quarter as fast, so it crosses steeply. */
    private static double bandTwist(double y, boolean open, int arena) {
        if (!open) {
            return y;
        }
        double top = arena + WINDOW_MID + WINDOW_HALF + 8, bottom = arena + WINDOW_MID - WINDOW_HALF - 8;
        if (y >= top) {
            return y;
        }
        if (y >= bottom) {
            return top - (top - y) * 0.25;
        }
        return y + (top - bottom) * 0.75;
    }

    /**
     * Four roots round the big root, from under the island: two coiling close round it (going round the stadium's
     * opening, not across it), two coiling loosely a long way out as a shield, open between their turns. Past the big
     * root's flat end the four draw in together, coiling round one another, down to one long point.
     */
    private void wrap(Vox v, int core, int[] span, double windows) {
        int from = span[0], to = span[1], arena = span[2];
        boolean open = arena != Integer.MIN_VALUE;
        int ground = -plan.topAboveGround();
        int tip = Math.max(10, Math.min(TIP, to - ground - 8));             // (shorter where the ground is near)
        int start = Math.min(from - 2, -shape.maxDepth + 4);               // out of the island's underside
        // the red crystal hanging under the root ball, held by the four outer roots round its middle half
        int crystalTop = to - CRYSTAL_DROP, crystalH = Math.min(CRYSTAL_H, crystalTop - ground - 10);
        boolean crystal = crystalH >= 24;
        double waist = CRYSTAL_WAIST * crystalH / (double) CRYSTAL_H;
        int bottom = crystalTop - crystalH;
        double bandHi = bottom + crystalH * 0.75, bandLo = bottom + crystalH * 0.25;
        int innerTip = crystal ? INNER_TIP : tip;
        // the two close roots, on the ball: each begins where an east or west shield root begins and turns the other way to
        // it (an upside-down V where they come out), down steeply across the opening as the shields do, then on round the
        // ball at their own pace, to a small point under it
        double bandFoot = arena + WINDOW_MID - WINDOW_HALF - 8;
        for (int k = 0; k < 2; k++) {
            double rad = 8, pitch = 30;
            double a0 = k * Math.PI;                                        // east, west
            double[] last = null;
            double rs = rootRadius(core, span, start) + 2 + SHIELD;
            int x0 = (int) Math.round(Math.cos(a0) * rs), z0 = (int) Math.round(Math.sin(a0) * rs);
            int begin = Math.min(from - 2, -shape.depthAt(x0, z0) + 3);     // as high as the shield root it comes out beside
            double footTurn = open ? shieldTurn(from - 2, bandFoot, open, arena) : 0;
            for (double y = begin; y >= to - innerTip; ) {
                double r, thick;
                double ring = rootRadius(core, span, (int) Math.round(Math.max(y, to))) + 2;
                if (y >= to) {
                    r = ring;
                    thick = rad;
                } else {                                                    // drawing in together under the flat end, to a point
                    double t = (to - y) / innerTip;
                    r = ring * Math.pow(1 - t, 1.3);
                    thick = Math.max(1, rad * (1 - t));
                }
                double ref = open ? bandFoot : from - 2, yy = Math.max(y, to);
                double turn = open && y > bandFoot ? shieldTurn(from - 2, y, open, arena)
                        : footTurn + (ref - yy) * 2 * Math.PI / pitch + (to - Math.min(y, to)) * 2 * Math.PI / 40;
                double a = a0 + turn;                                       // the east/west shields turn the other way
                double[] here = {Math.cos(a) * r, y, Math.sin(a) * r};
                if (last != null) {
                    tube(v, last, here, thick, thick, wood);
                }
                last = here;
                double da = Math.min(3, Math.max(0.6, r * 0.05)) / Math.max(4, r);
                boolean band = open && y > bandFoot;
                y -= (band ? SHIELD_PITCH * (Math.abs(y - (arena + WINDOW_MID)) < WINDOW_HALF + 7 ? 4 : 1) : y >= to ? pitch : 40) * da / (2 * Math.PI);
            }
        }
        // the four shield roots, 50 out: one pair from north and south, the other from east and west, the pairs turning
        // opposite ways at the same pace, so they cross on the four diagonals all the way down; each angle is set by its
        // height alone, so they stay in step wherever each begins
        double[][] held = new double[4][];
        for (int k = 0; k < 4; k++) {
            int sign = k < 2 ? 1 : -1;
            double a0 = k < 2 ? Math.PI / 2 + k * Math.PI : k * Math.PI;    // N/S turning one way, E/W the other
            double rad = 7;
            double r0 = rootRadius(core, span, start) + 2 + SHIELD;
            int x0 = (int) Math.round(Math.cos(a0) * r0), z0 = (int) Math.round(Math.sin(a0) * r0);
            int begin = Math.min(from - 2, -shape.depthAt(x0, z0) + 3);
            double[] last = null;
            int end = crystal ? to : to - tip;
            for (double y = begin; y >= end; ) {
                double r, thick = rad;
                double ring = rootRadius(core, span, (int) Math.round(Math.max(y, to))) + 2 + SHIELD;
                if (y >= to) {
                    r = ring;
                } else {
                    double t = (to - y) / tip;
                    r = ring * Math.pow(1 - t, 1.3);
                    thick = Math.max(1, rad * (1 - t));
                }
                double a = a0 + sign * shieldTurn(from - 2, y, open, arena);
                double[] here = {Math.cos(a) * r, y, Math.sin(a) * r};
                if (last != null) {
                    tube(v, last, here, thick, thick, wood);
                }
                last = here;
                double da = Math.min(3, Math.max(0.6, r * 0.05)) / Math.max(4, r);
                boolean band = open && Math.abs(y - (arena + WINDOW_MID)) < WINDOW_HALF + thick;
                y -= SHIELD_PITCH * (band ? 4 : 1) * da / (2 * Math.PI);
            }
            held[k] = new double[]{a0 + sign * shieldTurn(from - 2, to, open, arena), last[0], last[1], last[2]};
        }
        if (!crystal) {
            return;
        }
        // in to the crystal from the sides, all four alike, ending at north, south, east and west (between the crossings),
        // each on a face of its own
        double phi = held[0][0];                                            // the N/S pair's angle; the others mirror it
        double nominal = SPIRAL_TURNS * 2 * Math.PI;
        double snapped = Math.PI / 2 * Math.round((phi + nominal) / (Math.PI / 2));
        double sweep = snapped - phi;
        double target = crystalW(bandHi, bottom, crystalH, waist) + CRYSTAL_ROOT * 0.6;
        for (int k = 0; k < 4; k++) {
            int sign = k < 2 ? 1 : -1;
            double rad = 7, a0 = held[k][0];
            double ring0 = Math.hypot(held[k][1], held[k][3]);
            double[] last = {held[k][1], held[k][2], held[k][3]};
            double y0 = held[k][2];
            int steps = (int) Math.max(60, sweep * (ring0 + target) / 2 / 2.5);
            double a = a0;
            for (int i = 1; i <= steps; i++) {
                double t = i / (double) steps;
                a = a0 + sign * sweep * t;
                double r = target + (ring0 - target) * Math.pow(1 - t, 0.7);
                double y = y0 - (y0 - bandHi) * t;
                double thick = rad + (CRYSTAL_ROOT - rad) * t;
                double ca = Math.cos(a), sa = Math.sin(a);
                double sq = t > 0.9 ? 1 + (Math.max(Math.abs(ca), Math.abs(sa)) - 1) * (t - 0.9) / 0.1 : 1;
                double[] here = {ca * r / sq, y, sa * r / sq};
                tube(v, last, here, thick, thick, wood);
                last = here;
            }
            for (double y = bandHi; y >= bandLo; ) {                        // round its middle half, on it, like a pendant's wire
                double fade = Math.min(1, (y - bandLo) / 4 + 0.25);
                double thick = Math.max(1, CRYSTAL_ROOT * fade);
                double r = crystalW(y, bottom, crystalH, waist) + thick * 0.6;
                double ca = Math.cos(a), sa = Math.sin(a), sq = Math.max(Math.abs(ca), Math.abs(sa));
                double[] here = {ca * r / sq, y, sa * r / sq};
                tube(v, last, here, thick, thick, wood);
                last = here;
                double da = 1.5 / Math.max(4, r);
                a += sign * da;
                y -= (bandHi - bandLo) / CRYSTAL_TURNS * da / (2 * Math.PI);
            }
        }
        crystal(v, bottom, crystalH, waist, bandLo, bandHi);
    }

    /** How far a shield root has turned from the top down to a height: a full turn each SHIELD_PITCH, a quarter of that across the opening. */
    private static double shieldTurn(double top, double y, boolean open, int arena) {
        double turn = 0;
        for (double h = top; h > y; h -= 0.5) {
            double step = Math.min(0.5, h - y);
            boolean band = open && Math.abs(h - (arena + WINDOW_MID)) < WINDOW_HALF + 7;
            turn += step * 2 * Math.PI / (SHIELD_PITCH * (band ? 4 : 1));
        }
        return turn;
    }

    /** The crystal: its height, how far under the ball, its half width at the waist, the roots' thickness round it, and their turns. */
    private static final int CRYSTAL_H = 70, CRYSTAL_DROP = 50, INNER_TIP = 12, SHIELD_PITCH = 70;
    private static final double CRYSTAL_WAIST = 16, CRYSTAL_ROOT = 2.2, CRYSTAL_TURNS = 1.65, SPIRAL_TURNS = 0.9;

    /** The crystal's half width (max of |x| and |z|) at a height: two four-sided points, the lower a little longer. */
    private static double crystalW(double y, int bottom, int h, double waist) {
        double up = y - bottom, lower = h * 4 / 7.0;
        if (up < 0 || up > h) {
            return -1;
        }
        return waist * (up <= lower ? up / lower : (h - up) / (h - lower));
    }

    /** The molten core's half width inside a crystal this wide: the same shape, 4 of glass at the points, 6 at the waist. */
    private static double coreW(double w) {
        return 0.875 * w - 4;
    }

    /** The crystal's glass: Create: Framed's red framed glass where that mod is installed, red stained glass otherwise. */
    private static final String CRYSTAL_GLASS = "createframed:red_stained_framed_glass|red_stained_glass";

    /**
     * The glowing red crystal: red glass round a molten core of lava the crystal's own shape (4 of glass at its points,
     * 6 round its middle, where the roots hold it, so the lava is never near them), and rings of invisible light blocks
     * just outside the glass between the roots round its middle, which the mod slowly dims and brightens. The roots wound
     * round it are left as they are.
     */
    private void crystal(Vox v, int bottom, int h, double waist, double bandLo, double bandHi) {
        for (int y = bottom; y <= bottom + h; y++) {
            double w = crystalW(y, bottom, h, waist), core = coreW(w);
            int r = (int) Math.ceil(w);
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    double d = Math.max(Math.abs(x), Math.abs(z));
                    if (d > w + 0.3 || wood.equals(v.get(x, y, z))) {
                        continue;
                    }
                    v.put(x, y, z, core > 0 && d <= core + 0.5 ? "lava" : CRYSTAL_GLASS);
                }
            }
        }
        for (int y = bottom; y <= bottom + h; y++) {                        // sealed: nothing but lava or glass within 3 of any lava
            int r = (int) Math.ceil(waist);
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if ("lava".equals(v.get(x, y, z)) && !sealed(v, x, y, z)) {
                        v.put(x, y, z, CRYSTAL_GLASS);
                    }
                }
            }
        }
        int lights = 0;
        for (int ring = 0; ring < LIGHT_RINGS; ring++) {                    // the glow round its middle
            int y = (int) Math.round(bandLo + (bandHi - bandLo) * (ring + 0.5) / LIGHT_RINGS);
            double w = crystalW(y, bottom, h, waist);
            int out = (int) Math.ceil(w) + 1;
            for (int face = 0; face < 4; face++) {
                for (int i = 0; i < LIGHTS_PER_FACE; i++) {
                    int along = (int) Math.round(-w * 0.8 + 1.6 * w * i / (LIGHTS_PER_FACE - 1));
                    placed:
                    for (int dy = 0; dy <= 3; dy++) {
                        for (int s = 0; s < 2; s++) {
                            int yy = y + (s == 0 ? dy : -dy);
                            for (int o = out; o <= out + 2; o++) {
                                int x = face == 0 ? o : face == 1 ? -o : along, z = face == 2 ? o : face == 3 ? -o : along;
                                if (v.get(x, yy, z) == null) {
                                    v.put(x, yy, z, "light[level=15]");
                                    lights++;
                                    break placed;
                                }
                            }
                        }
                    }
                }
            }
        }
        crystals++;
        crystalLights = lights;
    }

    /**
     * Nothing but lava or the crystal's glass within 3 blocks of this lava block: it can neither flow out nor light a fire
     * (lava sets fire to air beside something that burns, up to 3 blocks off), so the roots and the air round them stay out of reach.
     */
    private static boolean sealed(Vox v, int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    String b = v.get(x + dx, y + dy, z + dz);
                    if (!"lava".equals(b) && !CRYSTAL_GLASS.equals(b)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** The glow round the crystal's middle: rings of invisible light blocks, and how many on each face of a ring. */
    private static final int LIGHT_RINGS = 3, LIGHTS_PER_FACE = 6;

    private int crystals, crystalLights;

    private int[] arenaSpan;

    /** The court's raised platform: how high, and how far its edge reaches past the court. */
    private static final int PLATFORM = 2, LOWER_ROWS = 8, STANDS_TOP = 32;

    /** How far a spot is outside the court's platform (0 on it): the stadium's rows are rings of this distance. */
    private static double fromCourt(int x, int z) {
        return Math.hypot(Math.max(Math.abs(x) - (ARENA_HX + 2), 0), Math.max(Math.abs(z) - (ARENA_HZ + 2), 0));
    }

    /**
     * The stand's height over the arena floor at a spot, or -1 for the walkway round the platform: the lower deck's rows,
     * a level walkway ring (the concourse), the upper deck's rows up to the top, then level to the wall.
     */
    private static int standHeight(int x, int z) {
        double q = fromCourt(x, z);
        if (q <= 4) {
            return -1;
        }
        int row = (int) Math.ceil(q - 4);
        if (row <= LOWER_ROWS) {
            return row;
        }
        if (row <= LOWER_ROWS + 3) {
            return LOWER_ROWS + 1;                                          // the concourse
        }
        return Math.min(STANDS_TOP, LOWER_ROWS + 1 + row - (LOWER_ROWS + 3));
    }

    /**
     * The stadium inside the big root, well under the island, in the spirit of a Pokemon stadium but grown of the tree:
     * the battle court (30 by 50, the Poke Ball in its middle, with Cobblemon) on a platform raised three blocks with a
     * pale edge and steps up each side, a walkway round its foot; a lower deck of eight rows of seats, a lit walkway ring,
     * an upper deck rising to the root's wall; a ring roof of thin leaves on branch ribs over the upper deck, open in the
     * middle, glowing underneath; a board with a Poke Ball facing the court; a great iron chandelier of soul lanterns
     * hanging over the court; floodlights and lights along the rows.
     */
    private void arena(Vox v, int core, int[] span) {
        int y0 = span[2];
        if (y0 == Integer.MIN_VALUE) {
            return;
        }
        double inside = rootRadius(core, span, y0) - rootShell(rootRadius(core, span, y0)) - 0.5;
        int ri = (int) Math.ceil(inside);
        String stairs = plank.replace("planks", "stairs"), slab = plank.replace("planks", "slab");
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > inside) {
                    continue;
                }
                v.put(dx, y0, dz, plank);                                   // the floor, on beams
                if (Math.floorMod(dx, 8) == 0 || Math.floorMod(dz, 8) == 0) {
                    v.put(dx, y0 - 1, dz, wood);
                }
                int h = standHeight(dx, dz);
                if (h > 0) {                                                // a seat on a plank, the row behind one higher
                    int ax = Math.abs(dx) - (ARENA_HX + 2), az = Math.abs(dz) - (ARENA_HZ + 2);
                    String face = ax >= az ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
                    boolean level = h == LOWER_ROWS + 1 || h == STANDS_TOP;
                    v.put(dx, y0 + h - 1, dz, plank);
                    v.put(dx, y0 + h, dz, level ? plank : stairs + "[facing=" + face + "]");
                    if (h == LOWER_ROWS + 1 && Math.floorMod(dx * 3 + dz * 5, 9) == 0) {
                        v.put(dx, y0 + h, dz, "pearlescent_froglight");     // the concourse's lights, set in its floor
                    }
                }
            }
        }
        int px = ARENA_HX + 2, pz = ARENA_HZ + 2;                           // the platform, its pale edge and the steps up
        for (int dx = -px; dx <= px; dx++) {
            for (int dz = -pz; dz <= pz; dz++) {
                for (int y = 1; y <= PLATFORM; y++) {
                    boolean edge = Math.abs(dx) >= ARENA_HX + 1 || Math.abs(dz) >= ARENA_HZ + 1;
                    String rim = y == PLATFORM && Math.floorMod(dx + dz, 2) == 0 ? "sea_lantern" : "smooth_quartz";   // a strip of light round its edge
                    v.put(dx, y0 + y, dz, edge ? rim : y == PLATFORM ? "light_blue_concrete" : plank);
                }
            }
        }
        lavaRing(v, y0, inside);
        for (int k = 1; k < 2 * PLATFORM; k++) {                            // the steps up each side: half a block at a time
            for (int w = -2; w <= 2; w++) {
                int y = y0 + PLATFORM + 1 - (k + 1) / 2;                    // a slab, then a plank, then a slab...
                String step = k % 2 == 1 ? slab + "[type=bottom]" : plank;
                if (k % 2 == 0) {
                    y = y0 + PLATFORM - k / 2;
                }
                v.put(px + k, y, w, step);
                v.put(-px - k, y, w, step);
                v.put(w, y, pz + k, step);
                v.put(w, y, -pz - k, step);
                for (int q = y0 + 1; q < y; q++) {                          // standing on planks over the glass
                    v.put(px + k, q, w, plank);
                    v.put(-px - k, q, w, plank);
                    v.put(w, q, pz + k, plank);
                    v.put(w, q, -pz - k, plank);
                }
            }
        }
        if (Mods.cobblemon) {
            court(v, 0, y0 + PLATFORM, 0, ARENA_HX, ARENA_HZ, 7, "light_blue_concrete");
        }
        int ct = y0 + PLATFORM;                                             // the outer lines and the Poke Ball's centre: lava under glass
        for (int dx = -ARENA_HX - 1; dx <= ARENA_HX + 1; dx++) {
            for (int dz = -ARENA_HZ - 1; dz <= ARENA_HZ + 1; dz++) {
                boolean line = Math.abs(dx) == ARENA_HX && Math.abs(dz) <= ARENA_HZ || Math.abs(dz) == ARENA_HZ && Math.abs(dx) <= ARENA_HX
                        || Math.abs(dx) <= 1 && Math.abs(dz) <= 1
                        || dz == 0 && Math.abs(dx) > 7 && Math.abs(dx) <= ARENA_HX      // the halfway line, up to the Poke Ball
                        || Math.abs(dz) == ARENA_HZ / 2 && Math.abs(dx) <= ARENA_HX;        // and the two quarter lines
                if (line) {
                    v.put(dx, ct, dz, WHITE_GLASS);
                    v.put(dx, ct - 1, dz, "lava");
                    for (int k = 2; k <= 4; k++) {                          // three of concrete under it: the floor below never catches
                        v.put(dx, ct - k, dz, SEAL);
                    }
                } else if (!"lava".equals(v.get(dx, ct - 1, dz))) {
                    v.put(dx, ct - 1, dz, SEAL);                            // nothing that burns beside it
                }
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) {                               // floodlights at the platform's corners and sides
            for (int sz = -1; sz <= 1; sz += 2) {
                floodlight(v, sx * (px + 2), y0, sz * (pz + 2));   // (clear of the lava seams)
                floodlight(v, sx * (px + 3), y0, sz * 12);
                floodlight(v, sz * 8, y0, sx * (pz + 3));
            }
        }
        for (int k = 0; k < 8; k++) {                                       // and up on the upper deck
            double a = k * Math.PI / 4 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * (inside - 10)), z = (int) Math.round(Math.sin(a) * (inside - 10));
            floodlight(v, x, y0 + Math.max(0, standHeight(x, z)), z);
        }
        roofRing(v, inside, y0);
        ceilingLights(v, inside, y0);
        chandelier(v, y0);
        for (double a = 0; a < 2 * Math.PI; a += 5.0 / inside) {            // lights round the wall, over the top walkway
            int x = (int) Math.round(Math.cos(a) * (inside - 1)), z = (int) Math.round(Math.sin(a) * (inside - 1));
            int h = Math.max(1, standHeight(x, z));
            v.put(x, y0 + h + 1, z, plank.replace("planks", "fence"));
            v.put(x, y0 + h + 2, z, "lantern");
        }
        for (int[] seam : SEAMS) {                                          // lava down the stands' seams, from pillars above them (last,
            lavaSeam(v, y0, inside, seam[0] == 1, seam[1], seam[2]);         // so nothing else lands in its glass)
        }
        int rail = y0 + STANDS_TOP + 1;                                     // a railing all round the top deck's edge, at the opening
        for (int dx = -ri - 1; dx <= ri + 1; dx++) {
            for (int dz = -ri - 1; dz <= ri + 1; dz++) {
                double d = Math.hypot(dx, dz);
                double off = Math.abs(Math.atan2(Math.sin(Math.atan2(dz, dx) - windowAngle), Math.cos(Math.atan2(dz, dx) - windowAngle)));
                if (d > inside - 1.2 && d <= inside + 0.3 && v.has(dx, rail - 1, dz) && !v.has(dx, rail, dz)) {
                    v.put(dx, rail, dz, plank.replace("planks", "fence"));
                }
            }
        }
        arenas++;
        arenaY = y0;
        arenaInside = inside;
    }

    private double windowAngle;

    private int arenas, arenaY = Integer.MIN_VALUE;
    private double arenaInside;

    /**
     * Nothing that burns within three blocks of the stadium's lava, every way: done last, once everything near it is in.
     * Seats become waxed cut copper stairs (the block under a seat copper too), slabs copper slabs, other wood brown
     * concrete, wooden fences nether brick ones; leaves and carpets go.
     */
    private void fireproof(Vox v) {
        if (arenaY == Integer.MIN_VALUE) {
            return;
        }
        int r = (int) Math.ceil(arenaInside) + 4;
        List<int[]> lava = new ArrayList<>();
        for (int y = arenaY - 12; y <= arenaY + STANDS_TOP + 120; y++) {     // (the pillars run on up into the rock)
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if ("lava".equals(v.get(x, y, z))) {
                        lava.add(new int[]{x, y, z});
                    }
                }
            }
        }
        for (int[] l : lava) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        int x = l[0] + dx, y = l[1] + dy, z = l[2] + dz;
                        String b = v.has(x, y, z) ? v.get(x, y, z) : buffer.get(cx + x, top + y, cz + z);
                        if (!burns(b)) {
                            continue;
                        }
                        String props = b.contains("[") ? b.substring(b.indexOf('[')) : "";
                        String above = v.get(x, y + 1, z);
                        String now;
                        if (b.contains("_stairs")) {
                            now = "waxed_cut_copper_stairs" + props;
                        } else if (b.contains("_slab")) {
                            now = "waxed_cut_copper_slab" + props;
                        } else if (b.contains("fence")) {
                            now = "nether_brick_fence";
                        } else if (b.contains("leaves") || b.contains("carpet") || b.contains("wool")) {
                            now = BlockBuffer.AIR;
                        } else if (above != null && above.contains("stairs")) {
                            now = "waxed_cut_copper";                       // under a seat
                        } else {
                            now = SEAL;
                        }
                        v.put(x, y, z, now);
                    }
                }
            }
        }
    }

    /** True for a block that can catch fire: the game's woods (not the Nether's), leaves, wool and carpets. */
    static boolean burns(String b) {
        if (b == null || b.startsWith("crimson") || b.startsWith("warped") || b.contains("copper") || b.contains("nether_brick")) {
            return false;
        }
        return b.contains("planks") || b.contains("_log") || b.endsWith("_wood") || b.contains("_wood[") || b.contains("leaves")
                || b.contains("wool") || b.contains("carpet") || b.contains("bookshelf")
                || (b.contains("_stairs") || b.contains("_slab") || b.contains("_fence")) && WOOD_KINDS.matcher(b).find();
    }

    private static final java.util.regex.Pattern WOOD_KINDS =
            java.util.regex.Pattern.compile("^(oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|bamboo|pale_oak)_");

    /** A floodlight: a post eleven high with a head of nine froglights. */
    private void floodlight(Vox v, int x, int y0, int z) {
        for (int y = 1; y <= 11; y++) {
            v.put(x, y0 + y, z, plank.replace("planks", "fence"));
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                v.put(x + dx, y0 + 12, z + dz, "pearlescent_froglight");
            }
        }
    }

    /**
     * The walkway round the platform's foot: glass over a layer of lava, sealed in obsidian round it and under it, so the
     * floor glows and the lava never touches wood or air (glass on top, obsidian beside and below, corners too).
     */
    private void lavaRing(Vox v, int y0, double inside) {
        int ri = (int) Math.ceil(inside);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                double q = fromCourt(dx, dz);
                if (q <= 0 && Math.abs(dx) < ARENA_HX + 1 && Math.abs(dz) < ARENA_HZ + 1 || q > 5.6) {
                    continue;                                               // (the platform's rim beams too: no wood beside it)
                }
                boolean lava = q > 0.5 && q <= 4.5, open = q <= 4.5;
                for (int k = 4; k <= 6; k++) {
                    v.put(dx, y0 - k, dz, SEAL);                            // three of concrete under it
                }
                v.put(dx, y0 - 3, dz, lava ? "lava" : SEAL);                // four wide, three down
                for (int k = 0; k <= 2; k++) {                              // under three of glass, flush with the floor; right by the
                    v.put(dx, y0 - k, dz, !open ? SEAL : lava ? GLASS : k == 0 ? "smooth_quartz" : SEAL);   // platform, solid
                }
            }
        }
    }

    /** The stadium's glass (Create's framed glass when installed) and the seal round its lava where it does not show. */
    private static final String GLASS = "create:framed_glass|glass", WHITE_GLASS = "create:white_stained_framed_glass|white_stained_glass",
            SEAL = "brown_concrete";

    /** The eight seams where the stands' stairs change direction: {along z (1) or x (0), side, side}. */
    /** How far a lava pillar runs on into the rock over the stadium, past where the rock begins all round it. */
    private static final int PILLAR_HIDDEN = 3;   // (lava this many blocks up into the rock, then two of concrete over it)

    private static final int[][] SEAMS = {{1, 1, 1}, {1, 1, -1}, {1, -1, 1}, {1, -1, -1}, {0, 1, 1}, {0, 1, -1}, {0, -1, 1}, {0, -1, -1}};

    /**
     * Lava running down one seam of the stands: a pillar of lava (2 by 2, in glass two blocks thick) standing over the
     * top of the stands by the root's wall, then a channel two wide stepping down the seam row by row under glass, then
     * down into the lava under the walkway. Glass wherever it shows, obsidian under it and wherever it is hidden.
     */
    private void lavaSeam(Vox v, int y0, double inside, boolean alongZ, int sa, int sb) {
        int px = ARENA_HX + 2, pz = ARENA_HZ + 2;
        int across = alongZ ? px : pz, start = alongZ ? pz : px;
        int last = -1;
        for (int t = start + 5; ; t++) {
            int[] probe = cell(alongZ, sa * (across + 3), sb * t);
            if (Math.hypot(probe[0], probe[1]) > inside - 5) {
                break;
            }
            last = t;
            if (t == start + 5) {
                for (int c = -2; c <= 5; c++) {                             // the seat in front of the channel's foot: glass, not wood
                    int[] at = cell(alongZ, sa * (across + c), sb * (t - 1));
                    if (c < 0 || c > 3) {
                        copperSeat(v, at, y0 + Math.max(1, standHeight(at[0], at[1])), y0 - 6);
                        continue;
                    }
                    for (int y = y0; y <= y0 + Math.max(1, standHeight(at[0], at[1])); y++) {
                        v.put(at[0], y, at[1], GLASS);
                    }
                }
            }
            int[] mid1 = cell(alongZ, sa * (across + 1), sb * t), mid2 = cell(alongZ, sa * (across + 2), sb * t);
            int y = y0 + Math.max(1, Math.max(standHeight(mid1[0], mid1[1]), standHeight(mid2[0], mid2[1])));   // one height across: the same both sides
            for (int c = -2; c <= 5; c++) {
                int[] at = cell(alongZ, sa * (across + c), sb * t);
                if (c < 0 || c > 3) {
                    copperSeat(v, at, y0 + Math.max(1, standHeight(at[0], at[1])), y - 6);   // two seats each side: copper, filled under
                    if (t <= start + 6) {
                        for (int k = 1; k <= 3; k++) {                      // no wood beside the lava where it joins the ring
                            v.put(at[0], y0 - k, at[1], SEAL);
                        }
                    }
                    continue;
                }
                boolean lava = c == 1 || c == 2;
                v.put(at[0], y, at[1], GLASS);                              // the top, level with the seats, two thick
                v.put(at[0], y - 1, at[1], GLASS);
                for (int k = 2; k <= 3; k++) {                              // two deep, so each step's lava meets the next one down
                    v.put(at[0], y - k, at[1], lava ? "lava" : GLASS);      // a source on every step, the glass down the sides
                }
                for (int k = 4; k <= 6; k++) {                              // three of concrete under it all, the glass sides too
                    v.put(at[0], y - k, at[1], SEAL);
                }
                if (lava) {                                                 // shut in ahead too (the next step up lays its own over this)
                    int[] ahead = cell(alongZ, sa * (across + c), sb * (t + 1));
                    v.put(ahead[0], y - 2, ahead[1], SEAL);
                    v.put(ahead[0], y - 3, ahead[1], SEAL);
                }
                if (t == start + 5) {
                    for (int q = y - 3; q >= y0 - 3; q--) {                 // down into the ring
                        v.put(at[0], q, at[1], lava ? "lava" : q >= y0 - 2 ? GLASS : SEAL);
                    }
                    for (int k = 4; k <= 6; k++) {
                        v.put(at[0], y0 - k, at[1], SEAL);
                    }
                    int[] next = cell(alongZ, sa * (across + c), sb * (t + 1));
                    for (int k = 1; k <= 3; k++) {                          // and shut in behind, under the floor
                        v.put(next[0], y0 - k, next[1], SEAL);
                    }
                }
            }
        }
        if (last < 0) {
            return;
        }
        // the pillar, up through the leaf roof to the rock overhead and on into it, so where its lava begins is hidden
        int top = y0 + STANDS_TOP, above = y0 + STANDS_TOP + 11 + 4 + ROOF_PADDING + 1;
        int[][] rock = new int[8][8];                                       // where the rock begins over each column round it
        int entry = Integer.MAX_VALUE;                                      // where it begins over the lava (its lowest)
        for (int t = last - 4; t <= last + 3; t++) {
            for (int c = -2; c <= 5; c++) {
                int[] at = cell(alongZ, sa * (across + c), sb * t);
                int y = above;
                while (y < above + 80 && empty(at[0], y, at[1]) && !v.has(at[0], y, at[1])) {
                    y++;
                }
                rock[t - (last - 4)][c + 2] = y;
                if ((c == 1 || c == 2) && (t == last - 1 || t == last)) {
                    entry = Math.min(entry, y);
                }
            }
        }
        if (entry >= above + 80) {
            entry = above - PILLAR_HIDDEN;                                  // no rock over it: capped over the leaf roof
        }
        int roof = entry + PILLAR_HIDDEN - 1;                               // the lava's top, inside the rock
        for (int t = last - 4; t <= last + 3; t++) {
            for (int c = -2; c <= 5; c++) {
                int[] at = cell(alongZ, sa * (across + c), sb * t);
                boolean core = (c == 1 || c == 2) && (t == last - 1 || t == last);
                boolean casing = !core && c >= -1 && c <= 4 && t >= last - 3 && t <= last + 2;
                int own = rock[t - (last - 4)][c + 2];
                if (core) {
                    for (int y = top; y <= roof + 2; y++) {
                        v.put(at[0], y, at[1], y <= roof ? "lava" : SEAL);  // capped with concrete in the rock
                    }
                } else if (casing) {
                    int solid = Math.min(own, entry);                       // concrete from where the lava goes in: its top unseen
                    for (int y = top; y <= roof + 2; y++) {
                        v.put(at[0], y, at[1], y < solid ? GLASS : SEAL);
                    }
                } else {
                    for (int y = own; y <= roof + 2; y++) {
                        v.put(at[0], y, at[1], SEAL);                       // and nothing that burns near it in the rock
                    }
                }
                if (core || casing) {
                    for (int k = 1; k <= 3; k++) {
                        v.put(at[0], top - k, at[1], SEAL);                 // three of concrete under it
                    }
                }
            }
        }
    }

    /**
     * A seat beside the lava made of waxed cut copper instead of wood (its stair and the block under it), with two layers
     * of concrete under that, so nothing near the lava can burn.
     */
    private void copperSeat(Vox v, int[] at, int y, int bottom) {
        for (int k = 0; k <= 1; k++) {
            String b = v.get(at[0], y - k, at[1]);
            if (b != null && b.startsWith(plank.replace("planks", "stairs"))) {
                v.put(at[0], y - k, at[1], "waxed_cut_copper_stairs" + b.substring(b.indexOf('[')));
            } else if (b != null && (b.equals(plank) || b.startsWith("pearlescent"))) {
                v.put(at[0], y - k, at[1], "waxed_cut_copper");
            }
        }
        for (int q = y - 2; q >= bottom; q--) {                             // solid down to the channel's bottom: no gap shows through its glass
            v.put(at[0], q, at[1], SEAL);
        }
    }

    /** A cell, given its distance across a seam and along it. */
    private static int[] cell(boolean alongZ, int across, int along) {
        return alongZ ? new int[]{across, along} : new int[]{along, across};
    }

    /** Clusters of glowstone hanging on chains from the island's underside over the stadium's open middle and stands. */
    private void ceilingLights(Vox v, double inside, int y0) {
        int ri = (int) Math.ceil(inside) - 4;
        for (int dx = -ri; dx <= ri; dx += 12) {
            for (int dz = -ri; dz <= ri; dz += 12) {
                double d = Math.hypot(dx, dz);
                if (d < 12 || d > inside - 6) {
                    continue;
                }
                int y = y0 + STANDS_TOP + 14;
                while (y < y0 + STANDS_TOP + 70 && empty(dx, y, dz) && !v.has(dx, y, dz)) {
                    y++;
                }
                if (y >= y0 + STANDS_TOP + 70 || y - 6 <= y0 + STANDS_TOP + 14) {
                    continue;                                               // no ceiling found, or too low over the roof
                }
                for (int k = 1; k <= 3; k++) {
                    v.put(dx, y - k, dz, "chain[axis=y]");
                }
                for (int ox = 0; ox <= 1; ox++) {
                    for (int oz = 0; oz <= 1; oz++) {
                        v.put(dx + ox, y - 4, dz + oz, "glowstone");
                        v.put(dx + ox, y - 5, dz + oz, "glowstone");
                    }
                }
            }
        }
    }

    /**
     * The roof over the upper deck: a ring of thin leaves, with gaps the light comes through, held up by branches curving
     * out from the root's wall like a stadium's ribs, glowing underneath. Open in the middle.
     */
    private static final int ROOF_PADDING = 2;

    private void roofRing(Vox v, double inside, int y0) {
        int roofY = y0 + STANDS_TOP + 10;
        double from = Math.max(fromCourtRadius() + 6, inside - 26);
        int ri = (int) Math.ceil(inside);
        Rng r = rng.fork("roof");
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < from || d > inside) {
                    continue;
                }
                double t = (d - from) / Math.max(1, inside - from);
                int y = roofY + (int) Math.round(4 * t);                    // rising a little towards the wall
                if (Math.floorMod(dx * 31 + dz * 17, 7) == 0) {
                    continue;                                               // gaps the light comes through
                }
                v.put(dx, y, dz, leaves[r.range(0, leaves.length - 1)]);
                for (int k = 1; k <= ROOF_PADDING; k++) {                   // more leaves on top, for padding
                    if (!v.has(dx, y + k, dz)) {
                        v.put(dx, y + k, dz, leaves[r.range(0, leaves.length - 1)]);
                    }
                }
                if (Math.floorMod(dx, 6) == 0 && Math.floorMod(dz, 6) == 0) {    // froglights hanging under it
                    v.put(dx, y - 1, dz, "chain[axis=y]");
                    v.put(dx, y - 2, dz, "pearlescent_froglight");
                } else {
                    underLight(v, dx, y - 1, dz, r);
                }
            }
        }
        for (int k = 0; k < 16; k++) {                                      // the ribs
            double a = k * Math.PI / 8 + 0.1, ca = Math.cos(a), sa = Math.sin(a);
            double[] wall = {ca * (inside - 1), y0 + STANDS_TOP - 2, sa * (inside - 1)};
            double[] mid = {ca * (inside - 8), roofY - 2, sa * (inside - 8)};
            double[] tip = {ca * from, roofY - 1, sa * from};
            tube(v, wall, mid, 1.8, 1.4, wood);
            tube(v, mid, tip, 1.4, 1.0, wood);
        }
    }

    /** About how far the court's platform reaches from the middle (its corner). */
    private static double fromCourtRadius() {
        return Math.hypot(ARENA_HX + 2, ARENA_HZ + 2);
    }


    /** A Poke Ball seen face on (u across, w up): red top, white bottom, black band and ring round a white button. */
    private static String ballFace(int u, int w, int r) {
        double d = Math.hypot(u, w);
        if (d > r - 0.7) {
            return "black_concrete";
        }
        if (Math.abs(u) <= 1 && Math.abs(w) <= 1) {
            return u == 0 && w == 0 ? "white_concrete" : "black_concrete";
        }
        if (w == 0) {
            return "black_concrete";
        }
        return w > 0 ? "red_concrete" : "white_concrete";
    }

    /**
     * A great chandelier over the court, hanging from the island's underside on a long chain: a dark iron hub with two
     * tiers of curling arms, a soul lantern at the end of each, and soul lanterns hanging under it.
     */
    private void chandelier(Vox v, int y0) {
        int hub = y0 + STANDS_TOP + 2;
        int y = hub + 1;
        while (y < hub + 80 && empty(0, y, 0) && !v.has(0, y, 0)) {   // the chain, up to the island's underside
            v.put(0, y, 0, "chain[axis=y]");
            y++;
        }
        for (int k = -2; k <= 0; k++) {
            v.put(0, hub + k, 0, "polished_blackstone");
        }
        v.put(0, hub - 3, 0, "soul_lantern[hanging=true]");
        for (int dx = -1; dx <= 1; dx++) {                                  // a glowing heart round its hub
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    v.put(dx, hub - 1, dz, "pearlescent_froglight");
                }
            }
        }
        for (int tier = 0; tier < 2; tier++) {
            int arms = tier == 0 ? 8 : 6, ay = hub - tier * 2;
            double reach = tier == 0 ? 9 : 5;
            for (int k = 0; k < arms; k++) {
                double a = k * 2 * Math.PI / arms + tier * 0.4, ca = Math.cos(a), sa = Math.sin(a);
                for (double d = 1; d <= reach; d += 0.5) {                  // out and down, then curling up at the end
                    double drop = Math.sin(Math.PI * d / reach) * 2;
                    int x = (int) Math.round(ca * d), z = (int) Math.round(sa * d), yy = ay - (int) Math.round(drop);
                    v.put(x, yy, z, "polished_blackstone_wall");
                }
                int tx = (int) Math.round(ca * reach), tz = (int) Math.round(sa * reach);
                v.put(tx, ay + 1, tz, "polished_blackstone_wall");
                v.put(tx, ay + 2, tz, "soul_lantern");
                v.put(tx, ay - 1, tz, "chain[axis=y]");
                v.put(tx, ay - 2, tz, "soul_lantern[hanging=true]");
                int mx = (int) Math.round(ca * reach / 2), mz = (int) Math.round(sa * reach / 2);
                v.put(mx, ay - 3, mz, "pearlescent_froglight");          // lit along each arm too
            }
        }
    }

    /**
     * One root spiralling down from the root hall's floor into the stadium, landing in its upper deck: a wooden tube round
     * a thick central post with a wide spiral stair (never more than a block up from one step to the next along its
     * middle, so no jumping either way), lit as it goes, a railed hole in the hall floor at its top with a Poke Ball (a
     * ball of blocks, with Cobblemon) on the post over it and lamp posts beside it, and a doorway at its foot facing the
     * court. Carved after everything else, so nothing crosses it.
     */
    private void shaft(Vox v, int core, double angle, int topY, int[] span, int inner) {
        double d0 = core + 11, sx = Math.cos(angle) * d0, sz = Math.sin(angle) * d0;
        int x0 = (int) Math.round(sx), z0 = (int) Math.round(sz);
        final int pitch = 16;
        final double post = 2.5, in = 6.5, shell = 7.9;
        ways.add(new int[]{x0, z0, (int) Math.ceil(shell) + 4});
        holes.add(new int[]{x0, z0, topY});
        double ca = Math.cos(angle + Math.PI), sa = Math.sin(angle + Math.PI);     // its doorway faces the court
        int ex = x0 + (int) Math.round(ca * (shell + 0.5)), ez = z0 + (int) Math.round(sa * (shell + 0.5));
        int bottomY = span[2] + Math.max(1, standHeight(ex, ez));            // its foot level with the stand just outside its door
        double a0 = angle + Math.PI;                                        // the stair starts on the side towards the trunk
        int reach = (int) Math.ceil(shell) + 1;
        for (int y = bottomY + 1; y <= topY; y++) {
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= post) {
                        v.put(x0 + dx, y, z0 + dz, y == topY ? plank : wood);
                    } else if (d <= in) {
                        v.put(x0 + dx, y, z0 + dz, BlockBuffer.AIR);
                    } else if (d <= shell && y < topY) {
                        long h = (dx * 73856093L) ^ (y * 19349663L) ^ (dz * 83492791L);
                        v.put(x0 + dx, y, z0 + dz, Math.floorMod(h, 40) == 0 ? "shroomlight" : wood);   // lit as it goes
                    }
                }
            }
        }
        for (int dx = -reach; dx <= reach; dx++) {                          // a floor across its foot, under the stair's last turn
            for (int dz = -reach; dz <= reach; dz++) {
                if (Math.hypot(dx, dz) <= shell) {
                    v.put(x0 + dx, bottomY, z0 + dz, plank);
                }
            }
        }
        for (int dx = -reach; dx <= reach; dx++) {                          // the stair, down and round
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= post || d > in) {
                    continue;
                }
                double a = Math.atan2(dz, dx);
                for (int t = 0; ; t++) {                                    // half steps all the way: no jumping
                    double tt = (((a - a0) % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI) / (2 * Math.PI);
                    double q = Math.floor((topY - (tt + t) * pitch) * 2) / 2;   // its walking height, to the half block
                    boolean half = q != Math.floor(q);
                    int y = half ? (int) Math.floor(q) : (int) q - 1;
                    if (y <= bottomY) {
                        break;
                    }
                    v.put(x0 + dx, y, z0 + dz, half ? plank.replace("planks", "slab") + "[type=bottom]" : plank);
                }
            }
        }
        for (double d = in - 1; d <= shell + 3; d += 0.5) {                 // the doorway at its foot, out onto the stand's rows
            for (double w = -1.5; w <= 1.5; w += 0.5) {
                int x = x0 + (int) Math.round(ca * d - sa * w), z = z0 + (int) Math.round(sa * d + ca * w);
                int floor = d <= shell ? bottomY : span[2] + Math.max(1, standHeight(x, z));
                for (int y = floor + 1; y <= floor + 3; y++) {
                    v.put(x, y, z, BlockBuffer.AIR);
                }
                if (d <= shell) {
                    v.put(x, floor, z, plank);
                }
            }
        }
        for (int side = -1; side <= 1; side += 2) {                         // shroomlights framing the doorway, both sides and over it
            for (int k = 1; k <= 4; k++) {
                for (double w = 2.0; w <= 3.5; w += 0.5) {
                    int x = x0 + (int) Math.round(ca * (shell - 0.6) - sa * w * side), z = z0 + (int) Math.round(sa * (shell - 0.6) + ca * w * side);
                    if (wood.equals(v.get(x, bottomY + k, z))) {
                        v.put(x, bottomY + k, z, "shroomlight");
                        break;
                    }
                }
            }
        }
        for (double w = -2.5; w <= 2.5; w += 0.5) {
            int x = x0 + (int) Math.round(ca * (shell - 0.6) - sa * w), z = z0 + (int) Math.round(sa * (shell - 0.6) + ca * w);
            if (wood.equals(v.get(x, bottomY + 4, z))) {
                v.put(x, bottomY + 4, z, "shroomlight");
            }
        }
        for (double a = 0; a < 2 * Math.PI; a += 0.06) {                    // the railing round the hole, open where the stair starts
            double gap = Math.atan2(Math.sin(a - a0 - 0.3), Math.cos(a - a0 - 0.3));
            int x = x0 + (int) Math.round(Math.cos(a) * (in + 0.9)), z = z0 + (int) Math.round(Math.sin(a) * (in + 0.9));
            if (Math.abs(gap) > 0.45) {
                v.put(x, topY + 1, z, plank.replace("planks", "fence"));
            }
        }
        double tx = -Math.sin(angle), tz = Math.cos(angle);                 // lamp posts either side of it
        for (int side = -1; side <= 1; side += 2) {
            int x = x0 + (int) Math.round(tx * (shell + 2) * side), z = z0 + (int) Math.round(tz * (shell + 2) * side);
            for (int y = 1; y <= 3; y++) {
                v.put(x, topY + y, z, plank.replace("planks", "fence"));
            }
            v.put(x, topY + 4, z, overworld ? "lantern" : "soul_lantern");
        }
        int cy = topY + 11;                                                 // the mark: high, and clear of anything already there (roots)
        while (cy < topY + 30 && !ballClear(v, x0, cy, z0)) {
            cy++;
        }
        for (int y = topY + 1; y <= cy - 4; y++) {                          // the post rises out of the hole, holding the mark
            v.put(x0, y, z0, plank.replace("planks", "fence"));
        }
        if (Mods.cobblemon) {                                               // a Poke Ball, a ball of blocks, its button on the face looking out
            double rx = Math.cos(angle), rz = Math.sin(angle);
            double ox = Math.abs(rx) >= Math.abs(rz) ? Math.signum(rx) : 0, oz = Math.abs(rx) >= Math.abs(rz) ? 0 : Math.signum(rz);
            for (int dx = -4; dx <= 4; dx++) {
                for (int dy = -4; dy <= 4; dy++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (d > 3.6) {
                            continue;
                        }
                        double out = (dx * ox + dz * oz) / Math.max(0.01, Math.hypot(dx, dz));
                        String b = dy == 0 ? "black_concrete" : dy > 0 ? "red_concrete" : "white_concrete";
                        int face = (int) Math.round(dx * ox + dz * oz), side = (int) Math.round(dx * oz - dz * ox);
                        if (face >= 3 && Math.abs(dy) <= 1 && Math.abs(side) <= 1) {     // the button, square on the outward face
                            b = dy == 0 && side == 0 ? "white_concrete" : "black_concrete";
                        }
                        v.put(x0 + dx, cy + dy, z0 + dz, b);
                    }
                }
            }
            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] o : sides) {                                         // torches on its sides (not on the button's face), round its band
                if (o[0] == (int) ox && o[1] == (int) oz) {
                    continue;
                }
                v.put(x0 + o[0] * 4, cy, z0 + o[1] * 4, (overworld ? "wall_torch" : "soul_wall_torch") + "[facing=" + facing(o[0], o[1]) + "]");
            }
        } else {
            v.put(x0, cy - 3, z0, overworld ? "lantern" : "soul_lantern");
        }
    }

    /** True if a Poke Ball (radius 4) centred here would not cut into anything already built (a root, a branch). */
    private boolean ballClear(Vox v, int x0, int cy, int z0) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= 16 && v.has(x0 + dx, cy + dy, z0 + dz) && !BlockBuffer.AIR.equals(v.get(x0 + dx, cy + dy, z0 + dz))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** The spiral stair's height at an angle on a given turn, going down as the angle grows from a0. */
    private static int stepY(double a, double a0, int turn, int topY, int pitch) {
        double t = (((a - a0) % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI) / (2 * Math.PI);
        return topY - 1 - (int) Math.floor((t + turn) * pitch);
    }

    /** A few big roots poking out of the central island's underside, reaching out and down into the air. */
    private void undersideRoots(Vox v, int inner) {
        Rng r = rng.fork("underside");
        int n = r.range(4, 6);
        double base = r.uniform(0, 2 * Math.PI);
        for (int i = 0; i < n; i++) {
            double a = base + i * 2 * Math.PI / n + r.uniform(-0.25, 0.25), ca = Math.cos(a), sa = Math.sin(a);
            double d0 = r.uniform(inner * 0.45, inner * 0.95);
            int bottom = -shape.depthAt((int) Math.round(ca * d0), (int) Math.round(sa * d0));
            double[] p0 = {ca * d0, bottom + 8, sa * d0};                     // from inside the rock
            double[] p1 = {ca * (d0 + 25), bottom - 25, sa * (d0 + 25)};
            double[] p2 = {ca * (d0 + 45), bottom - r.uniform(50, 75), sa * (d0 + 45)};
            double thick = r.uniform(9, 13);
            tube(v, p0, p1, thick, thick * 0.7, wood);
            tube(v, p1, p2, thick * 0.7, 1.5, wood);
        }
    }

    /**
     * How far out a floor's flat deck reaches: most of the way to the leaves' edge, and on the narrow upper floors right
     * out to the leaves, so every floor has room for its farm next to the trunk.
     */
    private static int flat(int outer, int spread) {
        return Math.max((int) Math.round(spread * 0.78), Math.min(spread - 1, outer + 11));
    }

    /**
     * One layer: a flat deck of moss over a layer of leaves, and a skirt of leaves sloping down and out from its edge.
     * Its whole underside glows: glow lichen on it and glow berries hanging from it, so all it covers is lit.
     */
    private void layer(Vox v, int y, int inner, int outer, int spread, int flat, boolean summit, double thin, Rng r) {
        for (int dx = -spread - 1; dx <= spread + 1; dx++) {
            for (int dz = -spread - 1; dz <= spread + 1; dz++) {
                double real = Math.hypot(dx, dz);
                double d = real * (1 + 0.06 * Math.sin(Math.atan2(dz, dx) * 5 + y));   // the wavy outer edge only
                if (d > spread) {
                    continue;
                }
                if (!summit && (real < inner + 0.5 || bark(v.get(dx, y, dz)))) {
                    continue;                                               // never in the hollow or the wall: right up to the bark
                }
                if (d <= flat || real <= outer + 2) {                       // the deck
                    v.put(dx, y, dz, deck);
                    if (summit || !bark(v.get(dx, y - 1, dz))) {
                        v.put(dx, y - 1, dz, leaves[r.range(0, leaves.length - 1)]);
                        if (real > outer + 1.5) {
                            underLight(v, dx, y - 2, dz, r);
                        }
                    }
                    continue;
                }
                double t = (d - flat) / Math.max(1, spread - flat);         // the skirt, sloping down like a cone
                int surface = y - (int) Math.round(6 * t);
                if (r.chance(thin * 0.45)) {
                    continue;                                               // older trees have thinner crowns
                }
                if (bark(v.get(dx, surface, dz)) || bark(v.get(dx, surface - 1, dz))) {
                    continue;
                }
                v.put(dx, surface, dz, leaves[r.range(0, leaves.length - 1)]);
                v.put(dx, surface - 1, dz, leaves[r.range(0, leaves.length - 1)]);
                if (t > 0.85 && r.chance(0.08) && overworld) {             // vines and glow berries hanging from its rim
                    int len = r.range(2, 6);
                    for (int q = 2; q < 2 + len; q++) {
                        v.put(dx, surface - q, dz, q == len + 1 ? "cave_vines[berries=true]" : "cave_vines_plant[berries=" + (r.chance(0.4)) + "]");
                    }
                } else {
                    underLight(v, dx, surface - 2, dz, r);
                }
            }
        }
        if (summit) {
            return;
        }
        for (int k = 0; k < 12; k++) {                                      // railing posts with lanterns at the deck's edge
            double a = k * Math.PI / 6;
            int x = (int) Math.round(Math.cos(a) * (flat - 1)), z = (int) Math.round(Math.sin(a) * (flat - 1));
            v.put(x, y + 1, z, plank.replace("planks", "fence"));
            v.put(x, y + 2, z, overworld ? "lantern" : "soul_lantern");
        }
    }

    /** Under a layer of leaves: now and then glow berries hanging down, more often glow lichen on the leaves. */
    private void underLight(Vox v, int x, int y, int z, Rng r) {
        if (v.has(x, y, z)) {
            return;
        }
        double roll = r.next();
        if (roll < 0.035 && overworld) {
            int len = r.range(1, 4);
            for (int q = 0; q < len; q++) {
                v.put(x, y - q, z, q == len - 1 ? "cave_vines[berries=true]" : "cave_vines_plant[berries=" + (q % 2 == 0) + "]");
            }
        } else if (roll < 0.17) {
            v.put(x, y, z, "glow_lichen[up=true]");
        }
    }

    /** True for the trunk's own wood (its wall and its seams). */
    private boolean bark(String b) {
        return b != null && (b.equals(wood) || b.startsWith(log));
    }

    /**
     * The continent tree's door at its foot: where the first ramp passes the island's top level, a level threshold from
     * the ramp out through the wall and the flare, so you walk straight out.
     */
    private void footDoor(Vox v, int inner, int flareTo, int pitch) {
        for (int rk = 0; rk < Math.min(4, ramps); rk++) {                  // one where each ramp passes the island's top: four ways in
            footDoor(v, inner, flareTo, pitch, rk);
        }
    }

    private void footDoor(Vox v, int inner, int flareTo, int pitch, int rk) {
        double turns = (0 - rampBase) / (double) pitch;
        double a = start(rk) + (turns - Math.floor(turns)) * 2 * Math.PI + 1.5 / inner;
        double ca = Math.cos(a), sa = Math.sin(a), px = -sa, pz = ca;
        for (double d = inner - ramp - 1; d <= flareTo + 3; d += 0.5) {
            for (double w = -2; w <= 2; w += 0.5) {
                int x = (int) Math.round(ca * d + px * w), z = (int) Math.round(sa * d + pz * w);
                v.put(x, 0, z, plank);
                for (int y = 1; y <= 4; y++) {
                    v.clear(x, y, z);
                }
            }
        }
        for (double w = -3; w <= 3; w += 0.5) {                             // lit round its mouth, on the outside of the wood
            for (int y = 1; y <= 5; y++) {
                if (Math.abs(w) < 3 && y < 5) {
                    continue;
                }
                for (double d = flareTo + 3; d > inner; d -= 0.5) {
                    int x = (int) Math.round(ca * d + px * w), z = (int) Math.round(sa * d + pz * w);
                    if (bark(v.get(x, y, z))) {
                        v.put(x, y, z, "shroomlight");
                        break;
                    }
                }
                for (double d = inner - 2; d < flareTo; d += 0.5) {         // and framing it on the inside
                    int x = (int) Math.round(ca * d + px * w), z = (int) Math.round(sa * d + pz * w);
                    if (bark(v.get(x, y, z))) {
                        v.put(x, y, z, "shroomlight");
                        break;
                    }
                }
            }
        }
    }

    private final List<double[][]> boughs = new ArrayList<>();

    /**
     * Vines hanging down the tree, tinted by each floor's biome: on the outside of the trunk, on the inside face of its
     * wall (never over the ramps), round the central trunk, and down the sides of the branches. Each strand hangs from
     * a spot in the wood and goes down while there is wood behind it and nothing in its way.
     */
    private void vines(Vox v, int inner, int outer, int core, int foot, int height, int flareTo) {
        java.util.Set<Long> walk = stairs.cells();
        for (int y = foot + 4; y <= height; y += 1) {
            int around = (int) Math.ceil(2 * Math.PI * outer);
            for (int i = 0; i < around; i++) {
                double a = i * 2 * Math.PI / around, ca = Math.cos(a), sa = Math.sin(a);
                if (hash(i, y, 1) % 100 < 4) {                              // the trunk's outside: the outermost wood, from out of the flare in
                    for (double d = flareTo + 4; d > inner; d -= 0.5) {
                        int x = (int) Math.round(ca * d), z = (int) Math.round(sa * d);
                        if (bark(v.get(x, y, z))) {
                            strand(v, x, y, z, ca, sa, walk, hash(i, y, 2));
                            break;
                        }
                    }
                }
                if (hash(i, y, 3) % 100 < 3) {                              // the wall's inside face, from the hollow out
                    for (double d = inner - ramp - 1; d < inner + 2; d += 0.5) {
                        int x = (int) Math.round(ca * d), z = (int) Math.round(sa * d);
                        if (bark(v.get(x, y, z))) {
                            strand(v, x, y, z, -ca, -sa, walk, hash(i, y, 4));
                            break;
                        }
                    }
                }
                if (i % 3 == 0 && hash(i, y, 5) % 100 < 6) {                // round the central trunk, from out in
                    for (double d = core + 4; d > core - 4; d -= 0.5) {
                        int x = (int) Math.round(ca * d), z = (int) Math.round(sa * d);
                        if (bark(v.get(x, y, z))) {
                            strand(v, x, y, z, ca, sa, walk, hash(i, y, 6));
                            break;
                        }
                    }
                }
            }
        }
        int n = 0;
        for (double[][] b : boughs) {                                       // down the sides of the branches
            for (int seg = 0; seg < 2; seg++) {
                double[] p0 = b[seg], p1 = b[seg + 1];
                double len = Math.hypot(Math.hypot(p1[0] - p0[0], p1[1] - p0[1]), p1[2] - p0[2]);
                double ux = (p1[0] - p0[0]) / Math.max(1, len), uz = (p1[2] - p0[2]) / Math.max(1, len);
                double sx = -uz, sz = ux, side = Math.hypot(sx, sz);
                if (side < 0.2) {
                    continue;
                }
                sx /= side;
                sz /= side;
                for (double t = 2; t < len; t += 3) {
                    n++;
                    if (hash(n, (int) t, 7) % 100 >= 45) {
                        continue;
                    }
                    double f = t / len, cx0 = p0[0] + (p1[0] - p0[0]) * f, cy0 = p0[1] + (p1[1] - p0[1]) * f, cz0 = p0[2] + (p1[2] - p0[2]) * f;
                    int sgn = hash(n, (int) t, 8) % 2 == 0 ? 1 : -1;
                    for (double w = 0; w < 12; w += 0.5) {                  // out sideways from the middle to its surface
                        int x = (int) Math.round(cx0 + sx * w * sgn), y = (int) Math.round(cy0), z = (int) Math.round(cz0 + sz * w * sgn);
                        if (!bark(v.get(x, y, z))) {
                            int bx = (int) Math.round(cx0 + sx * (w - 0.5) * sgn), bz = (int) Math.round(cz0 + sz * (w - 0.5) * sgn);
                            if (bark(v.get(bx, y, bz))) {
                                strand(v, bx, y, bz, sx * sgn, sz * sgn, walk, hash(n, (int) t, 9));
                            }
                            break;
                        }
                    }
                }
            }
        }
    }

    /**
     * One strand of vines hanging in the open cell beside a block of wood (dx, dz the way out from it), facing the wood,
     * 3 to 9 long, ending where the wood behind it ends, where something is in the way, or over a ramp.
     */
    private void strand(Vox v, int wx, int wy, int wz, double dx, double dz, java.util.Set<Long> walk, int h) {
        int ox = Math.abs(dx) >= Math.abs(dz) ? (int) Math.signum(dx) : 0, oz = ox == 0 ? (int) Math.signum(dz) : 0;
        if (ox == 0 && oz == 0) {
            return;
        }
        String face = ox > 0 ? "west" : ox < 0 ? "east" : oz > 0 ? "north" : "south";   // the side of the vine the wood is on
        int x = wx + ox, z = wz + oz, len = 3 + Math.floorMod(h, 7);
        for (int k = 0; k < len; k++) {
            int y = wy - k;
            if (v.has(x, y, z) || !bark(v.get(wx, y, wz)) || walk.contains(BlockBuffer.key(x, y, z))) {
                return;
            }
            v.put(x, y, z, "vine[" + face + "=true]");
        }
    }

    private static int hash(int a, int b, int salt) {
        long h = a * 73856093L ^ b * 19349663L ^ salt * 83492791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        return (int) Math.floorMod(h ^ (h >>> 15), Integer.MAX_VALUE);
    }

    /** A few thick branches from the trunk out under the deck, holding it up. */
    private void branches(Vox v, int y, int outer, int spread, Rng r) {
        int n = r.range(4, 6);
        double base = r.uniform(0, 2 * Math.PI);
        for (int i = 0; i < n; i++) {
            double a = base + i * 2 * Math.PI / n + r.uniform(-0.2, 0.2), ca = Math.cos(a), sa = Math.sin(a);
            double[] from = {ca * (outer - 2), y - (continent ? 26 : 12), sa * (outer - 2)};
            double[] mid = {ca * (outer + (spread - outer) * 0.4), y - 5, sa * (outer + (spread - outer) * 0.4)};
            double reach = Math.max(spread * 0.75, outer + 2);              // never back inside the trunk, over the ramp
            double[] end = {ca * reach, y - 2, sa * reach};
            double k = continent ? 2.2 : 1;
            tube(v, from, mid, 3.4 * k, 2.4 * k, wood);
            tube(v, mid, end, 2.4 * k, 1.3 * k, wood);
            boughs.add(new double[][]{from, mid, end});
        }
    }

    /**
     * A door through the wall where the ramp passes the deck, with a short floor across the wall. It is lit so it is easy
     * to find from out on the deck: a frame of shroomlights round its outside and a line of them set into the deck
     * leading in to it.
     */
    private void door(Vox v, int y, int inner, int wall, int pitch, int which, int flat) {
        double a = start(which) + (Math.floorMod(y - rampBase, pitch) + 0.5) / pitch * 2 * Math.PI;   // where ramp k is at this deck's height
        double ca = Math.cos(a), sa = Math.sin(a), px = -sa, pz = ca;
        int outside = inner + wall + 7;
        for (double d = inner - ramp; d <= outside; d += 0.5) {
            for (double w = -1.5; w <= 1.5; w += 0.5) {
                int x = (int) Math.round(ca * d + px * w), z = (int) Math.round(sa * d + pz * w);
                v.put(x, y, z, plank);
                for (int k = 1; k <= 3; k++) {
                    v.clear(x, y + k, z);
                }
            }
        }
        for (double face : new double[]{inner + 0.5, inner + wall + 0.5}) { // the frame, on the trunk's inside (an exit) and outside
            for (int side = -1; side <= 1; side += 2) {                     // both sides: the first wood beside the opening
                for (int k = 1; k <= 3; k++) {
                    for (double w = 2.0; w <= 3.5; w += 0.5) {
                        int x = (int) Math.round(ca * face + px * w * side), z = (int) Math.round(sa * face + pz * w * side);
                        if (bark(v.get(x, y + k, z))) {
                            v.put(x, y + k, z, "shroomlight");
                            break;
                        }
                    }
                }
            }
            for (double w = -2.5; w <= 2.5; w += 0.5) {                     // and over it
                int x = (int) Math.round(ca * face + px * w), z = (int) Math.round(sa * face + pz * w);
                if (bark(v.get(x, y + 4, z))) {
                    v.put(x, y + 4, z, "shroomlight");
                }
            }
        }
        for (double d = outside + 1; d <= flat - 3; d += 1) {               // the line of light across the deck
            int x = (int) Math.round(ca * d), z = (int) Math.round(sa * d);
            if (deck.equals(v.get(x, y, z))) {
                v.put(x, y, z, "shroomlight");
            }
        }
    }

    /** What a floor grows, from the bottom up: common crops, then the Cobblemon floors at the top. */
    private enum Floor { COMMON, GARDEN, JUNGLE, MEDICINE, APRICORN, SUMMIT }

    /**
     * The floor's role: the top one grows rare berries, apricorns and mints; the one below it apricorns, berries and mints;
     * the two below that Cobblemon's medicine plants; the rest common crops, rarer the higher they are. Without
     * Cobblemon each Cobblemon plant falls back to a vanilla one.
     */
    private static Floor role(int k, int count) {
        int fromTop = count - 1 - k;
        if (fromTop == 0) {
            return Floor.SUMMIT;
        }
        if (fromTop == 1) {
            return Floor.APRICORN;
        }
        if (fromTop <= 3) {
            return Floor.MEDICINE;
        }
        int lower = Math.max(1, count - 4);
        int tier = (int) Math.round(2.0 * k / Math.max(1, lower - 1));
        return tier <= 0 ? Floor.COMMON : tier == 1 ? Floor.GARDEN : Floor.JUNGLE;
    }

    private static final String[] MINTS = {"cobblemon:red_mint|beetroots[age=3]", "cobblemon:blue_mint|beetroots[age=3]",
            "cobblemon:cyan_mint|beetroots[age=3]", "cobblemon:green_mint|beetroots[age=3]", "cobblemon:pink_mint|beetroots[age=3]",
            "cobblemon:white_mint|beetroots[age=3]"};
    /** Berry plants on this tree so far, and how many it may have: each one's block entity ticks every tick. */
    private int berries;

    private int berryCap() {
        return continent ? 300 : 120;
    }

    private static final String[] BERRIES = {"cobblemon:oran_berry|sweet_berry_bush[age=3]", "cobblemon:pecha_berry|sweet_berry_bush[age=3]",
            "cobblemon:cheri_berry|sweet_berry_bush[age=3]", "cobblemon:chesto_berry|sweet_berry_bush[age=3]",
            "cobblemon:leppa_berry|sweet_berry_bush[age=3]", "cobblemon:aspear_berry|sweet_berry_bush[age=3]"};
    private static final String[] RARE_BERRIES = {"cobblemon:lum_berry|torchflower", "cobblemon:sitrus_berry|torchflower",
            "cobblemon:starf_berry|torchflower", "cobblemon:enigma_berry|torchflower", "cobblemon:custap_berry|torchflower",
            "cobblemon:lansat_berry|torchflower"};
    private static final String[] MEDICINE_FARMLAND = {"cobblemon:vivichoke_seeds|potatoes[age=7]", "cobblemon:revival_herb|carrots[age=7]"};
    private static final String[] MEDICINE_GRASS = {"cobblemon:pep_up_flower|allium", "cobblemon:medicinal_leek|fern"};
    private static final String[] HANGING_ROOTS = {"cobblemon:big_root|hanging_roots", "cobblemon:energy_root|hanging_roots"};

    /**
     * A farm on a deck, from right by the trunk out to where the leaves begin: 9 by 9 plots round a water source, with
     * a tree after every plot. Trees are planted as markers the game side grows into a random tree from any installed
     * mod (or vanilla), skipping ones too big for the floor; without the game they stay as saplings.
     */
    private void farm(Vox v, int y, int from, int to, Floor role, Rng r) {
        int width = to - from;
        if (width < 5) {
            return;
        }
        int half = Math.min(4, (width - 1) / 2);                            // 9 by 9 where there is room, smaller on a narrow deck
        double ring = (from + to) / 2.0;
        int slots = Math.max(4, (int) (2 * Math.PI * ring / (2 * half + 1 + 3)));
        double base = r.uniform(0, 2 * Math.PI);
        for (int i = 0; i < slots; i++) {
            double a = base + i * 2 * Math.PI / slots;
            int px = (int) Math.round(Math.cos(a) * ring), pz = (int) Math.round(Math.sin(a) * ring);
            if (i % 2 == 0) {
                if (!clear(v, px, y, pz, half + 1, 4)) {
                    continue;                                               // a root, a branch or the bark comes up here
                }
                if (overworld) {
                    plot(v, px, y, pz, half, role, r);
                } else {
                    netherPlot(v, px, y, pz, half);
                }
            } else {
                if (!overworld || !clear(v, px, y, pz, 2, 3)) {
                    continue;
                }
                if (!tree(v, px, y, pz, role, r, roomAbove(v, px, y, pz, 3, 40))) {
                    continue;
                }
            }
            farms++;
        }
        for (int i = 0; i < slots; i += 2) {                                // lamp posts along the farms, every other gap, on the outer side
            double a = base + (i + 0.5) * 2 * Math.PI / slots, d = Math.min(to - 1, ring + half + 2);
            int lx = (int) Math.round(Math.cos(a) * d), lz = (int) Math.round(Math.sin(a) * d);
            if (clear(v, lx, y, lz, 0, 3)) {
                v.put(lx, y + 1, lz, plank.replace("planks", "fence"));
                v.put(lx, y + 2, lz, plank.replace("planks", "fence"));
                v.put(lx, y + 3, lz, overworld ? "lantern" : "soul_lantern");
            }
        }
    }

    /** True if a square of deck is whole (nothing has come up through it) with nothing standing over it for a few blocks. */
    private boolean clear(Vox v, int x0, int y, int z0, int r, int above) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!deck.equals(v.get(x0 + dx, y, z0 + dz))) {
                    return false;
                }
                for (int k = 1; k <= above; k++) {
                    if (v.has(x0 + dx, y + k, z0 + dz)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** How many blocks are free over a square of floor (up to max): the floor above, its leaves and its glow berries. */
    private static int roomAbove(Vox v, int x0, int y, int z0, int r, int max) {
        for (int k = 1; k <= max; k++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (v.has(x0 + dx, y + k, z0 + dz)) {
                        return k - 1;
                    }
                }
            }
        }
        return max;
    }

    /** Berries that grow wild in the world (none of the ones that only come from mutations). */
    private static final String[] WILD_BERRIES = {"oran", "cheri", "chesto", "pecha", "rawst", "aspear", "persim", "razz", "bluk", "nanab",
            "wepear", "pinap", "occa", "passho", "wacan", "rindo", "yache", "chople", "kebia", "shuca", "coba", "payapa", "tanga", "charti",
            "kasib", "haban", "colbur", "babiri", "chilan", "roseli"};
    private static final String[] MINT_COLOURS = {"red", "blue", "cyan", "green", "pink", "white"};
    private static final String[] APRICORN_COLOURS = {"red", "yellow", "green", "blue", "pink", "black", "white"};

    /**
     * The top floor: no plots, just berry bushes, mints and apricorn trees of every colour growing loose on grass, as they
     * grow wild in the overworld. Without Cobblemon they fall back to sweet berries, beetroots and azalea-like trees.
     */
    private void wildTop(Vox v, int y, int from, int to, Rng r) {
        if (to - from < 3) {
            return;
        }
        int colour = r.range(0, APRICORN_COLOURS.length - 1);
        for (int gx = -to; gx <= to; gx += 7) {                             // apricorn trees, about one in every 7 by 7 square
            for (int gz = -to; gz <= to; gz += 7) {
                int x = gx + r.range(-2, 2), z = gz + r.range(-2, 2);
                double d = Math.hypot(x, z);
                if (d < from + 2 || d > to - 2 || !r.chance(0.55) || !clear(v, x, y, z, 2, 10)) {
                    continue;
                }
                v.put(x, y, z, "grass_block");
                apricornTree(v, x, y + 1, z, APRICORN_COLOURS[colour++ % APRICORN_COLOURS.length], r);
                farms++;
            }
        }
        for (int dx = -to; dx <= to; dx++) {                                // berries and mints scattered between them
            for (int dz = -to; dz <= to; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < from || d > to || v.has(dx, y + 1, dz) || !deck.equals(v.get(dx, y, dz))) {
                    continue;
                }
                double roll = r.next();
                if (roll < 0.02 && berries < berryCap()) {
                    berries++;
                    v.put(dx, y, dz, "grass_block");
                    v.put(dx, y + 1, dz, "cobblemon:" + WILD_BERRIES[r.range(0, WILD_BERRIES.length - 1)] + "_berry|sweet_berry_bush[age=3]");
                } else if (roll < 0.08) {
                    v.put(dx, y, dz, "grass_block");
                    v.put(dx, y + 1, dz, "cobblemon:" + MINT_COLOURS[r.range(0, MINT_COLOURS.length - 1)] + "_mint|beetroots[age=3]");
                } else if (roll < 0.35) {
                    v.put(dx, y, dz, "grass_block");                         // grass patches round them
                }
            }
        }
    }

    /** One plot: crops on farmland round a water source (berries, flowers and leeks on grass instead). */
    private void plot(Vox v, int x0, int y, int z0, int half, Floor role, Rng r) {
        String crop;
        boolean grass;
        switch (role) {
            case COMMON -> {
                crop = new String[]{"wheat[age=7]", "carrots[age=7]", "potatoes[age=7]"}[r.range(0, 2)];
                grass = false;
            }
            case GARDEN -> {
                int pick = r.range(0, 3);
                crop = new String[]{"beetroots[age=3]", "melon_stem[age=7]", "pumpkin_stem[age=7]", "sweet_berry_bush[age=3]"}[pick];
                grass = pick == 3;
            }
            case JUNGLE -> {
                crop = r.chance(0.5) ? "sugar_cane" : "carrots[age=7]";
                grass = crop.equals("sugar_cane");
            }
            case MEDICINE -> {
                grass = r.chance(0.35);
                crop = grass ? MEDICINE_GRASS[r.range(0, MEDICINE_GRASS.length - 1)] : MEDICINE_FARMLAND[r.range(0, MEDICINE_FARMLAND.length - 1)];
            }
            case APRICORN -> {
                grass = r.chance(0.5);
                crop = grass ? BERRIES[r.range(0, BERRIES.length - 1)] : MINTS[r.range(0, MINTS.length - 1)];
            }
            default -> {
                grass = r.chance(0.6);
                crop = grass ? RARE_BERRIES[r.range(0, RARE_BERRIES.length - 1)] : MINTS[r.range(0, MINTS.length - 1)];
            }
        }
        int cells = (2 * half + 1) * (2 * half + 1) - 1;
        if (crop.contains("_berry")) {                                      // Cobblemon berries tick every tick: only so many on one tree
            if (berries + cells > berryCap()) {
                grass = false;
                crop = MINTS[r.range(0, MINTS.length - 1)];
            } else {
                berries += cells;
            }
        }
        boolean cane = crop.equals("sugar_cane");
        boolean stems = crop.startsWith("melon_stem") || crop.startsWith("pumpkin_stem");
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                int x = x0 + dx, z = z0 + dz;
                if (dx == 0 && dz == 0) {
                    v.put(x, y, z, "water");
                    v.put(x, y - 1, z, "dirt");
                    continue;
                }
                if (cane) {
                    boolean next = Math.abs(dx) + Math.abs(dz) == 1;
                    v.put(x, y, z, next ? "sand" : "grass_block");
                    for (int k = 1; next && k <= 3; k++) {
                        v.put(x, y + k, z, "sugar_cane");
                    }
                } else if (grass) {
                    v.put(x, y, z, "grass_block");
                    if ((dx + dz) % 2 == 0) {
                        v.put(x, y + 1, z, crop);
                    }
                } else {
                    v.put(x, y, z, "farmland[moisture=7]");
                    if (!stems || (dx + dz) % 2 == 0) {
                        v.put(x, y + 1, z, crop);
                    }
                }
            }
        }
        if (role == Floor.MEDICINE) {                                       // big roots and energy roots hang under the deck
            for (int k = 0; k < 4; k++) {
                int x = x0 + (k % 2 == 0 ? -half : half), z = z0 + (k < 2 ? -half : half);
                v.put(x, y - 1, z, "rooted_dirt");
                v.put(x, y - 2, z, HANGING_ROOTS[k % 2]);
            }
        }
    }

    /** In the Nether: nether wart on soul sand. In the End: chorus on end stone. */
    private void netherPlot(Vox v, int x0, int y, int z0, int half) {
        boolean nether = plan.realm() == Realm.NETHER;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                v.put(x0 + dx, y, z0 + dz, nether ? "soul_sand" : "end_stone");
                if (nether) {
                    v.put(x0 + dx, y + 1, z0 + dz, "nether_wart[age=3]");
                } else if ((dx + dz) % 3 == 0) {
                    v.put(x0 + dx, y + 1, z0 + dz, "chorus_flower[age=5]");
                }
            }
        }
    }

    /**
     * A tree between plots. On the Cobblemon floors it is an apricorn tree with saplings round it; elsewhere a marker the
     * game side grows into a random tree from any installed mod or vanilla (a sapling when there is no game), no taller
     * than the room under the floor above, so it never grows into that floor's leaves. False if there is no room.
     */
    private boolean tree(Vox v, int x, int y, int z, Floor role, Rng r, int room) {
        boolean apricorn = role == Floor.APRICORN || role == Floor.SUMMIT;
        if (room < (apricorn ? 11 : 8)) {
            return false;
        }
        v.put(x, y, z, "grass_block");
        if (apricorn) {
            apricornTree(v, x, y + 1, z, APRICORN_COLOURS[r.range(0, APRICORN_COLOURS.length - 1)], r);
            return true;
        }
        String sapling = switch (role) {
            case JUNGLE -> "jungle_sapling";
            case MEDICINE -> "cherry_sapling";
            case GARDEN -> "birch_sapling";
            default -> "oak_sapling";
        };
        v.put(x, y + 1, z, sapling + "#tree=" + (room - 2));                // grown by the game into any mod's tree that fits
        return true;
    }

    /** An apricorn tree (with Cobblemon; a flowering azalea-like tree without) and apricorn saplings round it. */
    private void apricornTree(Vox v, int x, int y, int z, String colour, Rng r) {
        int h = r.range(5, 7);
        for (int k = 0; k < h; k++) {
            v.put(x, y + k, z, "cobblemon:apricorn_log[axis=y]|oak_log[axis=y]");
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx * dx + dy * dy * 1.6 + dz * dz <= 5.2 && (dx != 0 || dz != 0 || dy > 0) && !v.has(x + dx, y + h - 1 + dy, z + dz)) {
                        v.put(x + dx, y + h - 1 + dy, z + dz,
                                "cobblemon:apricorn_leaves[persistent=true]|flowering_azalea_leaves[persistent=true]");
                    }
                }
            }
        }
        int[][] sides = {{3, 0, 0}, {-3, 0, 1}, {0, 3, 2}, {0, -3, 3}};      // ripe apricorns hanging on the sides of the leaves
        String[] toward = {"west", "east", "north", "south"};               // each facing the leaves it hangs from
        for (int[] q : sides) {
            if (r.chance(0.75) && !v.has(x + q[0], y + h - 1, z + q[1])) {
                v.put(x + q[0], y + h - 1, z + q[1], "cobblemon:" + colour + "_apricorn[facing=" + toward[q[2]] + ",age=3]|air");
            }
        }
        int[][] spots = {{2, 2}, {-2, 2}, {2, -2}, {-2, -2}};
        for (int[] s : spots) {                                             // a sapling or two of the same colour round it
            if (r.chance(0.3)) {
                v.put(x + s[0], y - 1, z + s[1], "grass_block");
                v.put(x + s[0], y, z + s[1], "cobblemon:" + colour + "_apricorn_sapling|torchflower");
            }
        }
    }

    /** Ages at which some roots reach the ground, and then go down into the crater the island was torn from. */
    private static final int GROUND_AGE = 180, CRATER_AGE = 200;

    /**
     * Roots: twice as thick as a plain tree's, from the trunk's foot over the island, past its edge and down its sides,
     * weaving in and out of the rock. The older the tree, the further down they reach; from age 180 some reach the
     * ground below, and from age 200 those go on down into the crater.
     */
    private void roots(Vox v, int flare, int outer) {
        int n = continent ? 20 : 12, age = plan.age();
        double base = rng.uniform(0, 2 * Math.PI);
        int groundY = -plan.topAboveGround();                               // the ground under the island, from its top
        int reached = 0;
        for (int i = 0; i < n; i++) {
            double a = base + (i + 0.5) * 2 * Math.PI / n + rng.uniform(-0.1, 0.1), ca = Math.cos(a), sa = Math.sin(a);
            int edge = side(ca, sa, 0);
            List<double[]> path = new ArrayList<>();
            for (int d = Math.min(flare - 4, edge - 2); d <= edge; d += 2) {
                path.add(new double[]{ca * d, 0.5, sa * d});
            }
            path.add(new double[]{ca * (edge + 3), -1, sa * (edge + 3)});
            double reach = 14 + (shape.maxDepth + 6) * Math.min(1.0, age / (double) GROUND_AGE) * rng.uniform(0.7, 1.0);
            boolean toGround = !continent && age >= GROUND_AGE && i % 3 == 0;   // a third of the roots, once old enough
            if (toGround) {
                reach = -groundY;
            }
            boolean in = false;                                             // down the side, weaving in and out of the rock
            for (double down = 6; down < reach; down += rng.uniform(5, 8)) {
                int r = side(ca, sa, (int) down);
                double d = in ? Math.max(4, r - 3) : r + rng.uniform(3, 6);
                path.add(new double[]{ca * d, -down, sa * d});
                in = !in && r > 6;
            }
            double end = -reach;
            if (toGround) {
                path.add(new double[]{ca * (edge + 2), groundY + 1, sa * (edge + 2)});
                reached++;
                if (age >= CRATER_AGE) {                                    // over the crater's rim and down into it
                    path.add(new double[]{ca * edge * 0.8, groundY - 3, sa * edge * 0.8});
                    path.add(new double[]{ca * edge * 0.55, groundY - Math.max(6, plan.depth() * 0.35), sa * edge * 0.55});
                }
            } else {
                double last = side(ca, sa, (int) reach) + 2;
                path.add(new double[]{ca * last, end - 3, sa * last});
            }
            double thick = rng.uniform(5.2, 7.2) * (continent ? 2 : 1);
            for (int k = 1; k < path.size(); k++) {
                double t0 = (k - 1) / (double) path.size(), t1 = k / (double) path.size();
                tube(v, path.get(k - 1), path.get(k), Math.max(1.4, thick * (1 - 0.7 * t0)), Math.max(1.2, thick * (1 - 0.7 * t1)), wood);
            }
        }
        rootsToGround = reached;
    }

    private int rootsToGround;

    /** How far out the island reaches along a direction at a given depth below its top (0 at the edge of the top). */
    private int side(double ca, double sa, int down) {
        int r = 0;
        while (r < 400 && shape.depthAt((int) Math.round(ca * (r + 1)), (int) Math.round(sa * (r + 1))) > down) {
            r++;
        }
        return r;
    }

    /** Without Oh The Biomes We've Gone: a Mystic Grove (Biomes O' Plenty), or a flower forest. */
    static final String BIOME = "biomesoplenty:mystic_grove|minecraft:flower_forest";

    /** Oh The Biomes We've Gone's biomes for the floors: the magical ones (always the top), its forests and its jungles. */
    static final String[] MAGICAL = {"enchanted_tangle", "skyris_vale", "forgotten_forest", "weeping_witch_forest"};
    static final String[] WOODS = {"redwood_thicket", "sakura_grove", "aspen_boreal", "black_forest", "cika_woods", "ebony_woods",
            "overgrowth_woodlands", "temperate_grove", "zelkova_forest", "jacaranda_jungle", "crag_gardens", "fragment_jungle",
            "tropical_rainforest"};
    /** Without that mod, the floors still differ: these in turn. */
    static final String[] PLAIN_WOODS = {"minecraft:birch_forest", "minecraft:jungle", "minecraft:dark_forest", "minecraft:old_growth_birch_forest",
            "minecraft:bamboo_jungle", "minecraft:forest", "minecraft:sparse_jungle", "minecraft:old_growth_spruce_taiga", "minecraft:cherry_grove"};

    private List<int[]> floors;
    private String topBiome;

    private static void shuffle(List<String> list, Rng r) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = r.range(0, i);
            String t = list.get(i);
            list.set(i, list.get(j));
            list.set(j, t);
        }
    }

    @Override
    protected String afterPlace() {
        stairs.restore(buffer, cx, top, cz);                                // and anything laid over them since, off again
        int radius = (int) (Math.max(shape.sizeX, shape.sizeZ) * 0.65) + 6;
        int below = continent ? top - shape.maxDepth - 4 : top - shape.maxDepth - plan.topAboveGround() / 2;   // the continent: not the sea under it
        // Each floor its own biome, none repeated, from the floor's leaves up to the next floor's; the top floor a magical
        // one, and the trunk, the island, the root hall and the arena the same as the top.
        Rng br = rng.fork("floor biomes");
        topBiome = "biomeswevegone:" + MAGICAL[br.range(0, MAGICAL.length - 1)] + "|" + BIOME;
        List<String> magic = new ArrayList<>(), woods = new ArrayList<>(List.of(WOODS));
        for (String m : MAGICAL) {
            if (!topBiome.startsWith("biomeswevegone:" + m + "|")) {
                magic.add(m);
            }
        }
        shuffle(magic, br);
        shuffle(woods, br);
        List<String> pool = new ArrayList<>();                              // the colourful magical ones every other floor, between
        while (!magic.isEmpty() || !woods.isEmpty()) {                      // forests: the vines change colour floor to floor
            if (!woods.isEmpty()) {
                pool.add(woods.remove(0));
            }
            if (!magic.isEmpty()) {
                pool.add(magic.remove(0));
            }
        }
        if (floors != null) {
            for (int k = 0; k < floors.size() - 1; k++) {
                int from = top + floors.get(k)[0] - 9, to = top + floors.get(k + 1)[0] - 10;
                String biome = "biomeswevegone:" + pool.get(k % pool.size()) + "|" + PLAIN_WOODS[k % PLAIN_WOODS.length];
                context.biomeAreas().add(new BiomeArea(biome, cx, cz, floors.get(k)[1] + 10, from, to));
            }
        }
        context.biomeAreas().add(new BiomeArea(topBiome, cx, cz, radius, below, top + room));
        int lit = 0;                                                        // glow lichen over the island's underside
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                int d = shape.depthAt(dx, dz);
                if (d == 0 || Math.floorMod((dx * 73856093) ^ (dz * 19349663), 100) >= 32) {
                    continue;
                }
                for (int y = top - d - 3; y <= top - d + 6; y++) {
                    String b = buffer.get(cx + dx, y, cz + dz);
                    if (b != null && !b.equals(BlockBuffer.AIR)) {
                        String under = buffer.get(cx + dx, y - 1, cz + dz);
                        if (under == null || under.equals(BlockBuffer.AIR)) {
                            buffer.set(cx + dx, y - 1, cz + dz, "glow_lichen[up=true]");
                            lit++;
                        }
                        break;
                    }
                }
            }
        }
        if (continent) {
            return farms + " farm plots and trees on its layers, " + spans + " spans from the trunk to the wall, four ramps, a root hall " + hallDepth
                    + " under the top with " + buildings + " buildings" + (villageStyle != null ? ", a village (" + villageStyle + ")" : "")
                    + (courts > 0 ? ", " + courts + " battle courts" : "") + (missing.isEmpty() ? "" : " (could not place: " + String.join(", ", missing) + ")") + ", a braided root hanging under the island"
                    + (arenas > 0 ? " with an arena in it, four spiral roots down to it" : "")
                    + (crystals > 0 ? ", a red crystal with a molten core under it (" + crystalLights + " pulsing lights round its middle)" : "");
        }
        return farms + " farm plots and trees on its layers, " + spans + " spans from the trunk to the wall" + (rootsToGround > 0 ? ", " + rootsToGround + " roots down to the ground"
                + (plan.age() >= CRATER_AGE ? " and into the crater" : "") : "");
    }
}
