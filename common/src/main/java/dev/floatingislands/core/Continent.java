package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The floating continent: one land mass of islands, as high as the world allows, held together by the roots of a world
 * tree three times the usual size.
 *
 * - Centre: a world tree island three times the largest large island (about 660 across) and a tree three times as wide,
 *   reaching the height limit (its top farm floor 10 under it, so its trees can grow). Its spiral ramp goes on down into
 *   the island to a root hall, and its central trunk goes on down as a taproot to the ground: the continent's one link
 *   to the land.
 * - Ring 1: large flat islands round the centre, each a different biome (some with a lake), each hollow inside with a
 *   smaller tree in its middle (a spiral stair from a chamber at the bottom of the hollow up to a leaf deck).
 * - Ring 2: a second ring of the same outside the first.
 * - Outside ring 2: two small biome islands per ring 2 island, some under glass.
 * - Roots instead of chains: walkable root tunnels from the root hall to every ring 1 island, between neighbours in a
 *   ring that are close enough, and from every ring 2 island to the nearest ring 1 island, each opening into the
 *   chambers at both ends; thinner solid roots out to the small islands.
 *
 * Its heights and distances vary at random within the ranges in the settings. It is far too big to build in one go, so
 * it comes as pieces (each island, then each root), each built on its own when it is needed; every piece's blocks are
 * relative to its own centre (x, z from the continent's centre) and the continent's ground level.
 */
public final class Continent {
    public static final int CENTRE_SIDE = 3 * Limits.LARGE_SIDE_MAX, CENTRE_DEPTH = 85, HALL_DEPTH = 24, CLEARANCE = 40;
    /** The least the central tree may be: lower than this and there is no room for a continent here. */
    public static final int LEAST_TREE = 100;
    private static final int MOST_TREE = 190;

    /** One island of the continent, as planned. */
    public record Island(String kind, int x, int z, IslandPlan plan, int floor, double reach) {
    }

    /**
     * One piece to build: a label, its centre (from the continent's centre), the rectangle it covers (from the
     * continent's centre), and how to build it.
     */
    public record Piece(String label, int x, int z, int minX, int minZ, int maxX, int maxZ, Supplier<BuildResult> build) {
        public boolean touches(int x0, int z0, int x1, int z1) {
            return maxX >= x0 && minX <= x1 && maxZ >= z0 && minZ <= z1;
        }
    }

    private final List<Island> islands = new ArrayList<>();
    private final List<Piece> pieces = new ArrayList<>();
    private final List<String> summary = new ArrayList<>();
    private final int limitTop, centreTop, clearance;

    /**
     * @param seed       the continent's seed
     * @param limitTop   the highest layer that may be built on, above the ground level under the continent's centre
     * @param biomes     where the ring and small islands' biomes come from
     * @param allBiomes  biomes from every world (for anything that wants them)
     */
    public Continent(long seed, int limitTop, BiomePicker biomes, BiomePicker allBiomes, SpawnSettings settings) {
        this(seed, limitTop, CLEARANCE, biomes, allBiomes, settings, GameStructures.NONE);
    }

    /**
     * @param clearance  how far above the ground level every island's underside stays (more over the sea, to clear it)
     * @param structures where the root hall's Cobblemon buildings come from (planned at the continent's centre)
     */
    public Continent(long seed, int limitTop, int clearance, BiomePicker biomes, BiomePicker allBiomes, SpawnSettings settings,
                     GameStructures structures) {
        this.limitTop = limitTop;
        this.clearance = clearance;
        Rng rng = new Rng(seed);
        this.centreTop = Limits.clamp(limitTop - MOST_TREE, CENTRE_DEPTH + clearance, limitTop - LEAST_TREE);
        if (limitTop - LEAST_TREE < CENTRE_DEPTH + clearance) {
            throw new IllegalArgumentException("No room under the height limit for a floating continent here");
        }
        int centreZ = CENTRE_SIDE - 20;
        IslandPlan centre = new IslandPlan(IslandClass.LARGE, IslandType.WORLD_TREE, 120, CENTRE_SIDE, centreZ, CENTRE_DEPTH, 0.4, centreTop,
                rng.fork("centre").nextLong());
        islands.add(new Island("centre", 0, 0, centre, centreTop - HALL_DEPTH, CENTRE_SIDE / 2.0 + 30));
        int inner = WorldTree.continentInner(Math.min(CENTRE_SIDE, centreZ));

        double gapLo = settings.continentGapMin, gapHi = Math.max(gapLo, settings.continentGapMax);
        List<List<Island>> rings = new ArrayList<>();                       // ring 1 out to the last (1 to 4 of them)
        double inside = CENTRE_SIDE / 2.0;
        for (int k = 0; k < settings.continentRings; k++) {
            List<Island> ring = ring(rng.fork("ring" + (k + 1)), inside, gapLo, gapHi, settings, "ring " + (k + 1),
                    settings.continentRingIslands[k], SpawnSettings.RING_EXTRA[k]);
            rings.add(ring);
            islands.addAll(ring);
            double out = inside + gapHi + Limits.LARGE_SIDE_MAX;
            for (Island i : ring) {
                out = Math.max(out, Math.hypot(i.x(), i.z()) + i.reach());  // (a ring pushed out by its count pushes the next out too)
            }
            inside = out;
        }
        List<Island> ring1 = rings.get(0), outer = rings.get(rings.size() - 1);
        int perIsland = settings.continentSmallPerIsland;
        List<Island> small = new ArrayList<>();
        List<Island> smallHome = new ArrayList<>();
        Rng sr = rng.fork("small");
        for (Island big : outer) {
            double a0 = Math.atan2(big.z(), big.x()), d0 = Math.hypot(big.x(), big.z());
            for (int k = 0; k < perIsland; k++) {
                int side = sr.range(27, 66), sideZ = Math.max((int) Math.ceil(side * Limits.SIDE_RATIO), (int) Math.round(side * sr.uniform(0.85, 1.1)));
                double d = d0 + big.plan().sizeX() / 2.0 + sr.uniform(gapLo * 0.6, gapHi) + side / 2.0;
                double spread = Math.max(sr.uniform(0.25, 0.45) * big.plan().sizeX() / d0, (side / 2.0 + 8) / d);
                double a = a0 + (perIsland == 1 ? 0 : (k % 2 == 0 ? -1 : 1) * spread * (k < 2 ? 1 : 2.2));   // clear of each other
                int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
                int depth = IslandPlan.rollDepth(IslandClass.SMALL, side, sideZ, sr);
                int top = Limits.clamp(big.plan().topAboveGround() + sr.range(-25, 10), depth + clearance, limitTop - side / 2 - 6);
                IslandPlan plan = new IslandPlan(IslandClass.SMALL, IslandType.BIOME, 0, side, sideZ, depth, 0.4, top, sr.nextLong());
                small.add(new Island("small", x, z, plan, top, side / 2.0 + 2));
                smallHome.add(big);
            }
        }
        islands.addAll(small);

        // The pieces: the islands first, then the roots between them.
        pieces.add(islandPiece(islands.get(0), "the central world tree island", biomes, allBiomes, settings,
                (c, town) -> new WorldTree(c, true, HALL_DEPTH, structures, town), (int) Math.round(CENTRE_SIDE / 2.0 * 1.3) + 20, -1));
        Rng br = rng.fork("biomes");
        for (List<Island> ring : rings) {
            for (Island i : ring) {
                addRing(i, br, biomes, allBiomes, settings);
            }
        }
        for (Island i : small) {                                            // every small island under a glass dome
            BiomeStyle style = biomes.pick(br.fork("small" + i.x() + "," + i.z()));
            pieces.add(islandPiece(i, "a small island", biomes, allBiomes, settings, (c, town) -> ContinentIsland.small(c, style, true),
                    (int) Math.ceil(i.reach()) + 2, null));
        }

        List<RootTunnel.KeepOut> keepOut = new ArrayList<>();
        List<double[]> hollows = new ArrayList<>();                         // where the tunnels open into the ring islands' hollows
        for (Island i : islands) {
            if (i.kind().startsWith("ring")) {
                hollows.add(new double[]{i.x(), i.z(), ContinentIsland.CHAMBER_WALL + 3, ContinentIsland.CHAMBER_WALL + 6});
            }
        }
        this.hollows = hollows;
        keepOut.add(new RootTunnel.KeepOut(0, 0, inner - 0.5));
        for (List<Island> ring : rings) {
            for (Island i : ring) {
                keepOut.add(new RootTunnel.KeepOut(i.x(), i.z(), ContinentIsland.CHAMBER));
            }
        }
        int tunnels = 0;
        for (Island i : ring1) {                                            // the root hall to every ring 1 island
            double a = Math.atan2(i.z(), i.x());
            double[] from = {Math.cos(a) * (inner - 1), centreTop - HALL_DEPTH, Math.sin(a) * (inner - 1)};
            tunnel(islands.get(0), i, from, end(i, 0, 0), keepOut, "a root from the central tree to " + i.kind());
            tunnels++;
        }
        for (List<Island> ring : rings) {
            tunnels += neighbours(ring, keepOut, settings);
        }
        for (int r = 1; r < rings.size(); r++) {                            // every island of a ring to the nearest of the ring inside it
            for (Island o : rings.get(r)) {
                Island near = null;
                for (Island i : rings.get(r - 1)) {
                    if (near == null || Math.hypot(i.x() - o.x(), i.z() - o.z()) < Math.hypot(near.x() - o.x(), near.z() - o.z())) {
                        near = i;
                    }
                }
                if (near != null) {
                    tunnel(near, o, end(near, o.x(), o.z()), end(o, near.x(), near.z()), keepOut, "a root from ring " + r + " to ring " + (r + 1));
                    tunnels++;
                }
            }
        }
        for (int k = 0; k < small.size(); k++) {                            // walkable roots out to the small islands, into their domes
            Island s = small.get(k), big = smallHome.get(k);
            double[] a = end(big, s.x(), s.z());
            double ux = big.x() - s.x(), uz = big.z() - s.z(), len = Math.hypot(ux, uz);
            double in = Math.max(2, s.plan().sizeX() / 2.0 * 0.35);           // ending well inside the dome, on its floor
            double[] b = {s.x() + ux / len * in, s.plan().topAboveGround(), s.z() + uz / len * in};
            List<RootTunnel.KeepOut> domeKeep = new ArrayList<>(keepOut);
            domeKeep.add(new RootTunnel.KeepOut(s.x(), s.z(), Math.max(4, Math.min(s.plan().sizeX(), s.plan().sizeZ()) / 2 - 1) - 0.5));
            tunnel(big, s, a, b, domeKeep, "a root out to a small island's dome");
            tunnels++;
        }
        layTunnels();
        StringBuilder counts = new StringBuilder();
        for (int r = 0; r < rings.size(); r++) {
            counts.append(rings.get(r).size()).append(" in ring ").append(r + 1).append(", ");
        }
        summary.add("Floating continent: " + islands.size() + " islands (" + counts + small.size()
                + " small, all under glass), " + tunnels + " walkable root tunnels");
        summary.add("Central island top " + centreTop + " above the ground, its tree up to " + limitTop + " (the height limit)");
    }

    private void addRing(Island i, Rng br, BiomePicker biomes, BiomePicker allBiomes, SpawnSettings settings) {
        Rng pick = br.fork("ring" + i.x() + "," + i.z());
        BiomeStyle style = biomes.pick(pick);
        for (int tries = 0; tries < 600 && takenBiomes.contains(style.id()); tries++) {
            style = biomes.pick(pick);                                      // every large island its own biome, while there are enough
        }
        takenBiomes.add(style.id());
        BiomeStyle chosen = style;
        boolean lake = Math.min(i.plan().sizeX(), i.plan().sizeZ()) >= 120 && new Rng(i.plan().seed()).fork("lake").chance(settings.continentLakeChance);
        int hall = i.plan().topAboveGround() - i.floor();
        java.util.function.IntBinaryOperator canopy = (dx, dz) -> canopy(i.x() + dx, i.z() + dz);
        pieces.add(islandPiece(i, "a " + i.kind() + " island (" + style.id() + ")", biomes, allBiomes, settings,
                (c, town) -> ContinentIsland.ring(c, hall, chosen, lake, canopy), (int) Math.ceil(i.reach()) + 22, hall));
    }

    private final Set<String> takenBiomes = new HashSet<>();

    /** How low the central tree's leaves come over a spot (from the continent's centre and ground), or Integer.MAX_VALUE. */
    public int canopy(double x, double z) {
        int c = WorldTree.continentCanopy(CENTRE_SIDE - 20, limitTop - 1 - centreTop, Math.hypot(x, z));
        return c == Integer.MAX_VALUE ? c : centreTop + c;
    }

    /** One ring of large islands round a circle, each at its own random gap and height. */
    private List<Island> ring(Rng rng, double inside, double gapLo, double gapHi, SpawnSettings settings, String kind, int wanted, int extra) {
        List<int[]> sizes = new ArrayList<>();
        List<Double> gaps = new ArrayList<>();
        double total = 0;
        while (true) {                                                      // as many as fit round it at their own size
            int sx = rng.range(Limits.LARGE_SIDE_MIN, Limits.LARGE_SIDE_MAX);
            int sz = Limits.clamp((int) Math.round(sx * rng.uniform(0.8, 1.15)), Limits.LARGE_SIDE_MIN, Limits.LARGE_SIDE_MAX);
            double gap = rng.uniform(gapLo, gapHi);
            double half = Math.max(sx, sz) / 2.0, d = inside + gap + half;
            double width = 2 * Math.asin(Math.min(1, (half + gapLo / 2.0 + rng.uniform(0, gapHi - gapLo) / 2.0) / d));
            if (total + width > 2 * Math.PI && sizes.size() >= 3) {
                break;
            }
            sizes.add(new int[]{sx, sz});
            gaps.add(gap);
            total += width;
        }
        if (wanted > 0) {                                                   // a set number: fewer spread out, more made smaller
            int n = Math.min(wanted, sizes.size() + extra);
            if (wanted > n) {
                summary.add(kind + ": " + wanted + " islands asked for, at most " + n + " fit (" + sizes.size() + " at their own size + " + extra + "), using " + n);
            }
            while (sizes.size() > n) {
                sizes.remove(sizes.size() - 1);
                gaps.remove(gaps.size() - 1);
            }
            while (sizes.size() < n) {
                int sx = rng.range(Limits.LARGE_SIDE_MIN, Limits.LARGE_SIDE_MAX);
                sizes.add(new int[]{sx, Limits.clamp((int) Math.round(sx * rng.uniform(0.8, 1.15)), Limits.LARGE_SIDE_MIN, Limits.LARGE_SIDE_MAX)});
                gaps.add(rng.uniform(gapLo, gapHi));
            }
            for (int tries = 0; tries < 400 && span(sizes, gaps, inside, gapLo) > 2 * Math.PI; tries++) {
                boolean shrunk = false;
                for (int[] s : sizes) {
                    if (Math.max(s[0], s[1]) > Limits.LARGE_SIDE_MIN) {
                        s[0] = Math.max(Limits.LARGE_SIDE_MIN, s[0] - 4);
                        s[1] = Math.max(Limits.LARGE_SIDE_MIN, s[1] - 4);
                        shrunk = true;
                    }
                }
                if (!shrunk) {
                    gaps.replaceAll(g -> gapLo);
                    inside += 8;                                            // the smallest still do not fit: the ring moves out
                }
            }
            total = span(sizes, gaps, inside, gapLo);
        }
        double spare = (2 * Math.PI - total) / sizes.size(), a = rng.uniform(0, 2 * Math.PI);
        List<Island> out = new ArrayList<>();
        for (int k = 0; k < sizes.size(); k++) {
            int sx = sizes.get(k)[0], sz = sizes.get(k)[1];
            double half = Math.max(sx, sz) / 2.0, d = inside + gaps.get(k) + half;
            double width = 2 * Math.asin(Math.min(1, (half + gapLo / 2.0) / d));
            a += width / 2 + spare / 2;
            int depth = IslandPlan.rollDepth(IslandClass.LARGE, sx, sz, rng);
            int lo = Math.max(depth + clearance, centreTop - settings.continentHeightSpread);
            int hi = Math.min(centreTop + settings.continentHeightSpread / 2, limitTop - 36);
            double ca = Math.cos(a), sa = Math.sin(a);
            for (double reach = d - half; reach <= d + half; reach += half / 2) {   // under the central tree's leaves: well below them
                int over = canopy(ca * reach, sa * reach);
                if (over != Integer.MAX_VALUE) {
                    hi = Math.min(hi, over - 30);
                }
            }
            hi = Math.max(hi, depth + clearance);
            lo = Math.min(lo, hi);
            int top = rng.range(Math.min(lo, hi), Math.max(lo, hi));
            int hall = Math.max(16, depth - 16);
            IslandPlan plan = new IslandPlan(IslandClass.LARGE, IslandType.BLANK, rng.range(0, 120), sx, sz, depth, 0.4, top, rng.nextLong());
            out.add(new Island(kind, (int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d), plan, top - hall, half));
            a += width / 2 + spare / 2;
        }
        return out;
    }

    /** How much of the circle a ring's islands take, with their gaps. */
    private static double span(List<int[]> sizes, List<Double> gaps, double inside, double gapLo) {
        double total = 0;
        for (int k = 0; k < sizes.size(); k++) {
            double half = Math.max(sizes.get(k)[0], sizes.get(k)[1]) / 2.0, d = inside + gaps.get(k) + half;
            total += 2 * Math.asin(Math.min(1, (half + gapLo / 2.0) / d));
        }
        return total;
    }

    /** Tunnels between neighbours in a ring that are close enough. Returns how many. */
    private int neighbours(List<Island> ring, List<RootTunnel.KeepOut> keepOut, SpawnSettings settings) {
        int made = 0;
        for (int k = 0; k < ring.size(); k++) {
            Island a = ring.get(k), b = ring.get((k + 1) % ring.size());
            double gap = Math.hypot(a.x() - b.x(), a.z() - b.z()) - a.reach() - b.reach();
            if (ring.size() > 1 && gap <= settings.continentNeighbourGap) {
                tunnel(a, b, end(a, b.x(), b.z()), end(b, a.x(), a.z()), keepOut, "a root between neighbours in " + a.kind());
                made++;
            }
        }
        return made;
    }

    /** Where a tunnel opens into an island's chamber, on the side facing (towardX, towardZ). */
    private static double[] end(Island i, double towardX, double towardZ) {
        double a = Math.atan2(towardZ - i.z(), towardX - i.x()), d = ContinentIsland.CHAMBER - 0.5;
        return new double[]{i.x() + Math.cos(a) * d, i.floor(), i.z() + Math.sin(a) * d};
    }

    private List<double[]> hollows = List.of();

    /** A tunnel to lay once all are known: between two islands, from a to b. */
    private record Tunnel(Island from, Island to, double[] a, double[] b, List<RootTunnel.KeepOut> keepOut, String label) {
    }

    private final List<Tunnel> tunnels = new ArrayList<>();

    private void tunnel(Island from, Island to, double[] a, double[] b, List<RootTunnel.KeepOut> keepOut, String label) {
        tunnels.add(new Tunnel(from, to, a, b, keepOut, label));
    }

    /**
     * Lays the tunnels. Each island's shortest way through them to the central tree (by length) starts with one tunnel:
     * only that one gets the tree sign, pointing home. From an outer island that is the tunnel to the inner island that
     * leads closest; with none, the one to the neighbour that has such a link.
     */
    private void layTunnels() {
        Map<Island, Double> far = new HashMap<>();
        Map<Island, Tunnel> first = new HashMap<>();
        far.put(islands.get(0), 0.0);
        java.util.PriorityQueue<Island> queue = new java.util.PriorityQueue<>(java.util.Comparator.comparingDouble(far::get));
        queue.add(islands.get(0));
        Set<Island> done = new HashSet<>();
        while (!queue.isEmpty()) {
            Island i = queue.poll();
            if (!done.add(i)) {
                continue;
            }
            for (Tunnel t : tunnels) {
                Island other = t.from() == i ? t.to() : t.to() == i ? t.from() : null;
                if (other == null || done.contains(other)) {
                    continue;
                }
                double d = far.get(i) + Math.hypot(t.a()[0] - t.b()[0], t.a()[2] - t.b()[2]);
                if (d < far.getOrDefault(other, Double.MAX_VALUE)) {
                    far.put(other, d);
                    first.put(other, t);
                    queue.remove(other);
                    queue.add(other);
                }
            }
        }
        java.util.Set<Tunnel> marked = new java.util.HashSet<>(first.values());
        List<double[]> open = hollows;
        for (Tunnel t : tunnels) {
            Boolean homeAtA = null;
            if (marked.contains(t)) {                                       // home is the end at the island nearer the tree on that way
                Island near = first.get(t.to()) == t ? t.from() : t.to();
                homeAtA = near == t.from();
            }
            Boolean home = homeAtA;
            double[] a = t.a(), b = t.b();
            List<RootTunnel.KeepOut> keepOut = t.keepOut();
            pieces.add(rootPiece(t.label(), a, b, buffer -> RootTunnel.walkable(buffer, a, b, keepOut, open, home), 6));
        }
    }

    private Piece rootPiece(String label, double[] a, double[] b, java.util.function.Consumer<BlockBuffer> paint, int margin) {
        int minX = (int) Math.floor(Math.min(a[0], b[0])) - margin, maxX = (int) Math.ceil(Math.max(a[0], b[0])) + margin;
        int minZ = (int) Math.floor(Math.min(a[2], b[2])) - margin, maxZ = (int) Math.ceil(Math.max(a[2], b[2])) + margin;
        return new Piece(label, 0, 0, minX, minZ, maxX, maxZ, () -> {
            BlockBuffer buffer = new BlockBuffer();
            paint.accept(buffer);
            return new BuildResult(buffer, List.of(), List.of(), List.of(), new ArrayList<>(List.of(label)), List.of());
        });
    }

    private Piece islandPiece(Island i, String label, BiomePicker biomes, BiomePicker allBiomes, SpawnSettings settings,
                              java.util.function.BiFunction<SurfaceFeature.Context, List<long[]>, SurfaceFeature> surface, int reach,
                              Integer hollowFloor) {
        return new Piece(label, i.x(), i.z(), i.x() - reach, i.z() - reach, i.x() + reach, i.z() + reach, () -> {
            BuildOptions options = new BuildOptions();
            List<long[]> town = new ArrayList<>();                          // game buildings the surface plans (the root hall's town)
            options.bare = true;
            options.dropAir = true;
            options.surface = c -> surface.apply(c, town);
            options.hollowFloor = hollowFloor;
            options.biomes = biomes;
            options.allBiomes = allBiomes;
            options.settings = settings;
            BuildResult r = IslandBuilder.build(i.plan(), Terrain.FLAT, limitTop - 1, options);
            noLava(r.blocks(), i == islands.get(0));
            r.placements().addAll(town);
            r.summary().add(0, label);
            return r;
        });
    }

    /**
     * No lava on the continent but the stadium's, used for light (under glass, in the central island's root, within 140
     * of its middle): any other becomes magma, so none can ever run down onto wood.
     */
    static void noLava(BlockBuffer b, boolean centre) {
        for (long k : b.sortedKeys()) {
            String s = b.blockAt(k);
            if (s.startsWith("lava") && !(centre && Math.hypot(BlockBuffer.keyX(k), BlockBuffer.keyZ(k)) < 140)) {
                b.set(BlockBuffer.keyX(k), BlockBuffer.keyY(k), BlockBuffer.keyZ(k), "magma_block");
            }
        }
    }

    public List<Piece> pieces() {
        return pieces;
    }

    public List<Island> islands() {
        return islands;
    }

    public List<String> summary() {
        return summary;
    }

    /** How far the continent reaches from its centre, its small islands included. */
    public int reach() {
        int r = 0;
        for (Piece p : pieces) {
            r = Math.max(r, Math.max(Math.max(Math.abs(p.minX()), Math.abs(p.maxX())), Math.max(Math.abs(p.minZ()), Math.abs(p.maxZ()))));
        }
        return r;
    }

    public int centreTop() {
        return centreTop;
    }
}
