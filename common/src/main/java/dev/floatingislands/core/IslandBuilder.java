package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds a whole creation from a plan: the island, the crater it was torn from, its chains, whatever stands on
 * top, and for a large island the small islands around it. Nothing here touches the game; it only fills a buffer
 * and asks the terrain how high the land is.
 */
public final class IslandBuilder {
    /** A lifted island keeps this many real layers (the surface and the soil under it); generated rock starts below. */
    private static final int LIFTED_LAYERS = 4;
    private final BlockBuffer buffer = new BlockBuffer();
    private final List<long[]> dug = new ArrayList<>(), lifts = new ArrayList<>();
    private final List<String> summary = new ArrayList<>();
    private final List<BiomeArea> biomeAreas = new ArrayList<>();
    private final List<long[]> placements = new ArrayList<>();
    private final BiomePicker biomes;
    private final BuildOptions options;
    private final Terrain terrain;
    private final Ground ground;
    private Realm groundRealm = Realm.OVERWORLD;
    private int ceiling;                           // the highest layer that may be built on, above the build's ground level

    private IslandBuilder(Terrain terrain, BuildOptions options) {
        this.terrain = terrain;
        this.options = options;
        this.biomes = options.biomes;
        this.ground = new Ground(terrain);
    }

    /**
     * One island being built: its plan, where it is, the ground level under its centre, and its two shapes (as new
     * for the crater, worn for the rock). A lifted island carries the real land's surface instead of a flat top.
     */
    private record Part(IslandPlan plan, int x, int z, int base, boolean lifted, Relief relief, IslandShape worn, Crater crater, Rng rng) {
        int top() {
            return base + plan.topAboveGround();
        }
    }

    /** Builds on perfectly flat land. Used by the checks that run without the game. */
    public static BuildResult build(IslandPlan plan, int highestTop) {
        return build(plan, Terrain.FLAT, highestTop);
    }

    /**
     * @param terrain    the real land around the build's centre
     * @param highestTop the highest the top of any island may sit above the build's ground level
     */
    public static BuildResult build(IslandPlan plan, Terrain terrain, int highestTop) {
        return build(plan, terrain, highestTop, BiomePicker.DEFAULT);
    }

    /** @param biomes where random biomes come from (the game passes every biome the world can make, modded ones too) */
    public static BuildResult build(IslandPlan plan, Terrain terrain, int highestTop, BiomePicker biomes) {
        BuildOptions options = new BuildOptions();
        options.biomes = biomes;
        return build(plan, terrain, highestTop, options);
    }

    /** With every option: the world the island floats in, the game's structures, the config switches. */
    public static BuildResult build(IslandPlan plan, Terrain terrain, int highestTop, BuildOptions options) {
        IslandBuilder b = new IslandBuilder(terrain, options);
        b.run(plan, highestTop);
        return new BuildResult(options.dropAir ? b.buffer.withoutAir() : b.buffer, b.dug, b.lifts, b.biomeAreas, b.summary, b.placements);
    }

    private void run(IslandPlan plan, int highestTop) {
        ceiling = highestTop + 2;
        groundRealm = options.groundOf(plan);
        villageIsland = plan.type() == IslandType.VILLAGE;
        try {
            assemble(plan, highestTop);
        } finally {
            settleLoose();
        }
    }

    /**
     * No loose block (gravel, sand, concrete powder) is left over air or water: such a block would fall during or after
     * the build and land where undo knows nothing of it. It becomes a solid block of the same look instead.
     */
    private boolean villageIsland;

    private void settleLoose() {
        for (long key : buffer.sortedKeys()) {
            String b = buffer.blockAt(key);
            if (villageIsland && b.equals("gravel")) {
                int gx = BlockBuffer.keyX(key), gz = BlockBuffer.keyZ(key);
                buffer.set(gx, BlockBuffer.keyY(key), gz, (gx + gz) % 3 == 0 ? "cobblestone" : "andesite");   // a tiered village has no gravel
                continue;
            }
            String solid = solidFor(b);
            if (solid == null) {
                continue;
            }
            int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
            String below = buffer.get(x, y - 1, z);
            boolean open = below == null ? y - 1 > terrain.height(x, z) : below.startsWith("air") || below.startsWith("water") || below.startsWith("lava")
                    || below.startsWith("cave_air");
            if (open) {
                buffer.set(x, y, z, solid);
            }
        }
    }

    private static String solidFor(String b) {
        return switch (b) {
            case "gravel", "suspicious_gravel" -> "tuff";
            case "sand", "suspicious_sand" -> "sandstone";
            case "red_sand" -> "red_sandstone";
            default -> b.endsWith("_concrete_powder") ? b.replace("_concrete_powder", "_concrete") : null;
        };
    }

    private void assemble(IslandPlan plan, int highestTop) {
        Rng rng = new Rng(plan.seed());
        Part host = part(plan, 0, 0, IslandType.BLANK);
        boolean large = plan.islandClass() == IslandClass.LARGE;
        summary.add((large ? "Large" : "Small") + " island, " + plan.type().label.toLowerCase() + ": " + plan.sizeX() + " by " + plan.sizeZ()
                + ", " + plan.depth() + " deep, age " + plan.age() + ", top " + plan.topAboveGround() + " above the ground");
        if (plan.realm() != groundRealm) {
            summary.add("Torn from " + realmName(plan.realm()) + " and floating in " + realmName(groundRealm));
        }
        if (host.lifted()) {
            summary.add("Top: carries the real surface of the land it was torn from");
        } else if (host.relief() != null) {
            summary.add("Top: flat, because the land here is too steep to carry (" + host.relief().reason() + ")");
        }
        if (!options.bare) {
            crater(host);
        }
        rock(host);
        if (options.hostStructure != 0) {
            placements.add(new long[]{options.hostStructure, 0, host.top(), 0});      // the game's structure, standing on the island
        }
        if (plan.realm() != groundRealm && options.homeBiomes != null) {      // it keeps the biome of the world it came from
            BiomeStyle home = options.homeBiomes.pick(rng.fork("home biome"));
            int r = Math.max(plan.sizeX(), plan.sizeZ()) / 2 + 2;
            biomeAreas.add(new BiomeArea(home.id(), 0, 0, r, host.top() - plan.depth() - 2, host.top() + 40));
        }
        if (options.bare) {
            return;                                   // a continent island: its links are the continent's roots
        }
        if (large) {
            embedded(host, rng.fork("embedded"));
        }
        if (!large) {
            summary.add(chain(host) ? "Chain: snapped" : "Chain: whole");
            return;
        }
        LargeChains chains = new LargeChains(buffer, ground, rng.fork("chains"), plan.wear());
        chains.in(groundRealm);
        int snapped = chains.build(host.worn(), host.top());
        summary.add("Chains: " + LargeChains.COUNT + ", " + snapped + " snapped");
        if (plan.type() == IslandType.WATERFALL_LAKE) {
            mediums(host, rng.fork("mediums"));
        }

        List<Part> small = new ArrayList<>();
        List<Satellites.Site> sites = new ArrayList<>();
        for (Satellites.Site site : Satellites.plan(plan, rng.fork("satellites"), chains, terrain, highestTop, options)) {
            Part p = part(site.plan(), site.x(), site.z(), site.wanted());
            if (tiny(p.worn())) {
                continue;                                                   // worn down to a float stone under a skin of dirt: none of those
            }
            sites.add(site);
            small.add(p);
        }
        small.forEach(this::crater);
        int broken = 0, steep = 0;
        for (int i = 0; i < small.size(); i++) {
            Part p = small.get(i);
            rock(p);
            broken += chain(p) ? 1 : 0;
            steep += p.relief() != null && !p.lifted() ? 1 : 0;
            if (sites.get(i).token() != 0) {
                placements.add(new long[]{sites.get(i).token(), p.x(), p.top(), p.z()});
            }
        }
        java.util.Map<IslandType, Integer> kinds = new java.util.EnumMap<>(IslandType.class);
        for (Part p : small) {
            kinds.merge(p.plan().type(), 1, Integer::sum);
        }
        StringBuilder list = new StringBuilder();
        kinds.forEach((t, n) -> list.append(list.length() == 0 ? "" : ", ").append(n).append(" ").append(t.label.toLowerCase()));
        summary.add("Small islands around it: " + small.size() + " (" + list + "; " + broken + " with a snapped chain)"
                + (steep > 0 ? "; " + steep + " stood on land too steep to carry and got a flat top" : ""));
    }

    /** True for an island worn down to almost nothing: a float stone with a single layer of dirt, or bare. */
    private static boolean tiny(IslandShape shape) {
        int columns = 0;
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                columns += shape.depthAt(dx, dz) > 0 ? 1 : 0;
            }
        }
        return columns < 90 || shape.maxDepth < 5;
    }

    /** wanted is what the island is meant to carry in the end: only one meant to stay bare takes the land's surface. */
    private Part part(IslandPlan plan, int x, int z, IslandType wanted) {
        Rng rng = new Rng(plan.seed());
        IslandShape pristine = IslandShape.of(plan, rng.fork("shape"), 0);
        IslandShape worn = plan.wear() == 0 ? pristine : IslandShape.of(plan, rng.fork("shape"), plan.wear());
        if (plan.type() == IslandType.KEEP) {                               // room under the keep for its hollow
            int least = Prefab.keep().cavity + 8;
            pristine.deepen(16, 14, least);
            if (worn != pristine) {
                worn.deepen(16, 14, least);
            }
        }
        int base = x == 0 && z == 0 ? 0 : terrain.height(x, z);
        boolean native_ = plan.realm() == groundRealm;                       // only land from this world can be carried up
        boolean blank = terrain.real() && native_ && plan.type() == IslandType.BLANK && wanted == IslandType.BLANK && !options.bare;
        Relief relief = blank ? Relief.of(worn, terrain, x, z) : null;              // the safety net against lifting a cliff
        boolean host = x == 0 && z == 0;
        boolean village = plan.type() == IslandType.FLOATING_VILLAGE && !(host && options.flatVillage);   // a village goes up with its land
        boolean carries = village || host && options.hostLifted && native_;
        boolean lifted = blank && relief.gentle() || terrain.real() && carries;
        return new Part(plan, x, z, base, lifted, relief, worn, new Crater(pristine, x, z, base, plan.wear()), rng);
    }

    private void crater(Part p) {
        if (p.plan().type() == IslandType.BIOME) {
            return;                                   // a piece of another biome leaves no hole under itself, only its chain
        }
        p.crater().paint(buffer, dug, new Materials(p.rng().fork("crater"), 0, p.plan().wear(), groundRealm), p.plan().wear(), groundRealm);
        ground.add(p.crater());
    }

    private void rock(Part p) {
        IslandShape shape = p.worn();
        Rng deepRoll = p.rng().fork("deep rock");
        boolean deepRock = p.plan().realm() != Realm.END && deepRoll.chance(DEEP_ROCK);  // torn from deep ground
        Materials materials = new Materials(p.rng().fork("materials"), p.plan().variance(), p.plan().wear(), p.plan().realm()).deep(deepRock);
        boolean noGravel = p.plan().type() == IslandType.VILLAGE;
        int top = p.top();
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                int depth = shape.depthAt(dx, dz);
                if (depth == 0) {
                    continue;
                }
                int x = p.x() + dx, z = p.z() + dz, side = shape.shallowestNeighbour(dx, dz);
                int land = p.lifted() ? terrain.exact(x, z) : p.base();           // the real ground height at this column
                int surface = top + land - p.base(), bottom = top - depth + 1;
                if (p.lifted()) {
                    lifts.add(new long[]{x, z, land, p.plan().topAboveGround()});
                }
                int[] hollow = options.dropAir && options.hollowFloor != null && p.x() == 0 && p.z() == 0
                        ? Hollow.layers(shape, dx, dz, options.hollowFloor) : null;
                for (int y = p.lifted() ? surface - LIFTED_LAYERS : surface; y >= bottom; y--) {
                    int below = top - y;                                          // layers below the flat top level
                    if (hollow != null && below >= hollow[0] && below < hollow[1]) {
                        continue;                                                 // left out: the hollow would carve it anyway
                    }
                    boolean exposed = below < 0 ? side == 0 : below >= depth - 3 || side <= below + 1;
                    String b = materials.rock(x, y, z, surface - y, exposed, y == bottom);
                    if (noGravel && b.equals("gravel")) {
                        b = (x + z) % 3 == 0 ? "cobblestone" : "andesite";         // a tiered village's island has no gravel
                    }
                    buffer.set(x, y, z, b);
                }
            }
        }
        ores(p, shape, top, deepRock);
        SurfaceFeature.Context context = new SurfaceFeature.Context(p.plan(), buffer, shape, p.rng().fork("surface"), p.x(), p.z(), top,
                ceiling - top, biomes, biomeAreas, options.settings, options.allBiomes == null ? biomes : options.allBiomes);
        boolean main = p.x() == 0 && p.z() == 0;
        int areas = biomeAreas.size();
        String line = (main && options.surface != null ? options.surface.apply(context) : SurfaceFeature.of(context)).build();
        if (!main && biomeAreas.size() == areas && p.plan().islandClass() == IslandClass.SMALL && p.plan().realm() == groundRealm
                && options.settings != null && p.rng().fork("own biome").chance(options.settings.smallIslandBiomeChance)) {
            BiomeStyle style = biomes.pick(p.rng().fork("biome"), s -> !BiomePicker.wasteland(s));   // a biome of its own, not the ground's
            int r = Math.max(shape.reachX, shape.reachZ) + 2;
            biomeAreas.add(new BiomeArea(style.id(), p.x(), p.z(), r, top - shape.maxDepth - 4, top + Math.max(24, p.plan().type().height + 8)));
        }
        if (line != null && p.x() == 0 && p.z() == 0) {
            summary.add(line);                            // only the main island's; small ones are counted in one line
        }
    }

    /** How often an island is torn from deep ground (deepslate, or blackstone in the Nether), with deeper ores. */
    private static final double DEEP_ROCK = 0.2;

    /**
     * Ore veins through an island's rock, from the depth its rock comes from: coal, copper and iron in stone near the
     * top, gold, redstone and lapis deeper, and in deepslate their deepslate forms with now and then diamond (and rarely
     * emerald); in the Nether quartz and gold, and in blackstone rarely ancient debris. Only rock is replaced, never soil.
     */
    private void ores(Part p, IslandShape shape, int top, boolean deepRock) {
        Realm realm = p.plan().realm();
        if (realm == Realm.END || p.plan().type() == IslandType.ORE) {
            return;                                                       // ore islands have their own, richer veins
        }
        Rng rng = p.rng().fork("ores");
        int count = Math.max(2, shape.sizeX * shape.sizeZ * shape.maxDepth / 1400);
        for (int i = 0; i < count; i++) {
            int dx = rng.range(-shape.reachX, shape.reachX), dz = rng.range(-shape.reachZ, shape.reachZ);
            int depth = shape.depthAt(dx, dz);
            if (depth < 6) {
                continue;
            }
            int down = rng.range(4, depth - 1);
            int x = p.x() + dx, z = p.z() + dz, y = top - down;
            String here = buffer.get(x, y, z);
            if (here == null) {
                continue;
            }
            boolean deep = here.contains("deepslate") || here.equals("tuff") || here.equals("smooth_basalt") || here.equals("blackstone")
                    || here.equals("basalt");
            if (!rocky(here, realm)) {
                continue;
            }
            String ore;
            if (realm == Realm.NETHER) {
                ore = deep && rng.chance(0.04) ? "ancient_debris" : rng.chance(0.65) ? "nether_quartz_ore" : "nether_gold_ore";
            } else {
                double rel = (deep ? 0.55 : 0) + down / (double) Math.max(1, shape.maxDepth) * (deep ? 0.45 : 0.7);
                ore = OreVeins.ore(rng, rel, deep, rng.chance(0.3));
            }
            int size = ore.contains("diamond") || ore.contains("emerald") || ore.contains("debris") ? rng.range(1, 2) : rng.range(3, 7);
            for (int k = 0; k < size; k++) {
                int bx = x + rng.range(-1, 1), by = y + rng.range(-1, 1), bz = z + rng.range(-1, 1);
                String b = buffer.get(bx, by, bz);
                if (b != null && rocky(b, realm)) {
                    buffer.set(bx, by, bz, ore);
                }
            }
        }
    }

    /** True for an island's rock (not its soil, its top or anything built on it). */
    private static boolean rocky(String b, Realm realm) {
        return b.equals(realm.stone) || b.equals(realm.deep) || b.equals("tuff") || b.equals("andesite") || b.equals("diorite") || b.equals("granite")
                || b.equals("calcite") || b.equals("cobbled_deepslate") || b.equals("smooth_basalt") || b.equals("basalt") || b.equals("blackstone");
    }

    /** A small island's floatstone and chain. Returns true if the chain snapped. */
    private boolean chain(Part p) {
        IslandShape shape = p.worn();
        Rng rng = p.rng().fork("chain");
        int x = p.x() + shape.tipX(), z = p.z() + shape.tipZ(), under = p.top() - shape.tipDepth();
        double radius = rng.uniform(2.3, 3.2);
        boolean slim = Math.max(shape.sizeX, shape.sizeZ) < 22;            // slim islands carry the floatstone set into the keel
        int centre = slim ? under + 1 + (int) Math.round(0.55 * radius) : under;
        Geode.paint(buffer, x, centre, z, radius, rng);
        SmallChain chain = new SmallChain(buffer, ground, rng, p.plan().wear());
        chain.in(groundRealm);
        return chain.build(x, centre - radius - 0.5, z);
    }

    /**
     * Sometimes a large island carries a piece of an underground structure (a stronghold's corridors, a mineshaft) in its
     * rock, as if it was torn out of the ground with it. The game side picks and cuts the piece; it sits about halfway down.
     */
    private void embedded(Part host, Rng rng) {
        IslandPlan plan = host.plan();
        if (plan.depth() < 30 || !rng.chance(options.settings.embeddedStructureChance)) {
            return;
        }
        int side = (int) (Math.min(plan.sizeX(), plan.sizeZ()) * 0.55);
        GameStructures.Footprint f = options.structures.plan(GameStructures.Kind.EMBEDDED, groundRealm, 0, 0, side, plan.depth() - 14, plan.seed() ^ 0x5EEDL);
        if (f != null) {
            placements.add(new long[]{f.token(), 0, host.top() - plan.depth() / 2, 0});
            summary.add("Inside its rock: a piece of an underground structure");
        }
    }

    /**
     * The four medium islands under a waterfall lake island: one under each waterfall, lower than the lake island, each
     * a different biome (never desert or badlands), with a pond that catches the falling water and sometimes spills it on.
     * Each hangs from two chains to the ground and one up to the lake island.
     */
    private void mediums(Part host, Rng rng) {
        List<double[]> exits = WaterfallLake.exits(host.worn(), host.plan().seed());
        java.util.Set<String> used = new java.util.HashSet<>();
        int made = 0;
        for (int k = 0; k < exits.size(); k++) {
            double[] e = exits.get(k);
            double ux = e[2], uz = e[3];                                    // outward along the waterfall
            Rng r = rng.fork("medium" + k);
            int side = r.range(Limits.MEDIUM_SIDE_MIN, Limits.MEDIUM_SIDE_MAX);
            int sizeX = side, sizeZ = Math.max((int) Math.ceil(side * Limits.SIDE_RATIO), (int) Math.round(side * r.uniform(0.85, 1.1)));
            double reach = Math.max(sizeX, sizeZ) / 2.0;
            double fallX = e[0] + ux * 1.5, fallZ = e[1] + uz * 1.5;          // where the water falls
            int mx = (int) Math.round(fallX + ux * reach * 0.45), mz = (int) Math.round(fallZ + uz * reach * 0.45);
            int depth = Limits.clamp((int) Math.round(reach * r.uniform(0.45, 0.7)), 14, 34);
            int base = terrain.height(mx, mz);
            int drop = r.range(28, 44), lowest = Limits.minTop(IslandClass.SMALL, depth) + 4;
            int top = host.top() - drop - base;
            if (top < lowest) {
                top = host.top() - 14 - base;                               // the lake island is low here: hang it higher
            }
            if (top < lowest) {
                continue;                                                   // no room under the waterfall: the water falls to the ground
            }
            IslandPlan plan = new IslandPlan(IslandClass.SMALL, IslandType.BLANK, host.plan().age(), sizeX, sizeZ, depth, host.plan().variance(),
                    top, host.plan().seed() + 104729L * (k + 1), host.plan().realm());
            Part p = part(plan, mx, mz, IslandType.WATERFALL_LAKE);
            crater(p);
            rock(p);
            BiomeStyle style = biomes.pick(r.fork("biome"), s -> !BiomePicker.wasteland(s) && !used.contains(s.id()));
            used.add(style.id());
            WaterfallLake.dressMedium(buffer, p.worn(), r.fork("dress"), mx, mz, p.top(), style, (int) Math.round(fallX) - mx,
                    (int) Math.round(fallZ) - mz, ux, uz, r.chance(options.settings.pondSpillChance));
            int radius = (int) Math.ceil(reach) + 1;
            biomeAreas.add(new BiomeArea(style.id(), mx, mz, radius, p.top() - depth - 4, p.top() + 24));
            mediumChains(host, p, ux, uz, r.fork("chains"));
            made++;
        }
        summary.add("Medium islands under the waterfalls: " + made);
    }

    /** Two chains from under a medium island to the ground, and one from its top up to the lake island above it. */
    private void mediumChains(Part host, Part p, double ux, double uz, Rng rng) {
        IslandShape shape = p.worn();
        double sideX = -uz, sideZ = ux;                                     // across the waterfall's direction
        for (int s = -1; s <= 1; s += 2) {
            double off = s * Math.max(shape.sizeX, shape.sizeZ) * 0.22;
            int ax = (int) Math.round(sideX * off), az = (int) Math.round(sideZ * off);
            int under = p.top() - shape.depthAt(ax, az);
            buffer.box(p.x() + ax - 1, under - 1, p.z() + az - 1, p.x() + ax + 1, under + 1, p.z() + az + 1, ChainPainter.METAL);
            SmallChain chain = new SmallChain(buffer, ground, rng.fork("ground" + s), p.plan().wear());
            chain.in(groundRealm);
            chain.build(p.x() + ax, under - 2, p.z() + az);
        }
        double reach = Math.max(shape.sizeX, shape.sizeZ) / 2.0;            // the chain up: from the medium island's back, clear of the water
        int bx = (int) Math.round(p.x() - ux * reach * 0.55 + sideX * reach * 0.35), bz = (int) Math.round(p.z() - uz * reach * 0.55 + sideZ * reach * 0.35);
        int foot = p.top() + 1;
        buffer.box(bx - 1, foot, bz - 1, bx + 1, foot + 1, bz + 1, ChainPainter.METAL);
        double hx = bx - ux * 10, hz = bz - uz * 10;                        // under the lake island, a little in from its edge
        int hostDepth = host.worn().depthAt((int) Math.round(hx), (int) Math.round(hz));
        if (hostDepth <= 0) {
            return;
        }
        int under = host.top() - hostDepth;
        buffer.box((int) Math.round(hx) - 1, under - 1, (int) Math.round(hz) - 1, (int) Math.round(hx) + 1, under + 1, (int) Math.round(hz) + 1,
                ChainPainter.METAL);
        double[] a = {hx, under - 2, hz}, b = {bx, foot + 2, bz};
        ChainPainter.paint(buffer, Polyline.sagging(a, b, 0.05 * Polyline.dist(a, b)), LinkSpec.SMALL, false);
    }

    private static String realmName(Realm r) {
        return switch (r) {
            case OVERWORLD -> "the overworld";
            case NETHER -> "the Nether";
            case END -> "the End";
        };
    }
}
