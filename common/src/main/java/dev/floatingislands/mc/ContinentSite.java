package dev.floatingislands.mc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.floatingislands.core.Continent;
import dev.floatingislands.core.SpawnSettings;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Where the world's one floating continent is, chosen once and saved with the world (data/floatingislands/continent.json),
 * so it never moves: the nearest spot between continentMinDistance and continentMaxDistance blocks from spawn that is
 * mostly ocean, or failing that the flattest land found. It is chosen when the server starts (the spawn is known by
 * then, and the spawn area, already generated, is far from it).
 *
 * As chunks generate (in explore mode), each chunk paints its share of every continent piece that reaches into it, the
 * islands before the roots; each piece is built once, when the first chunk needs it, and kept in the same memory cache
 * as the other islands.
 */
final class ContinentSite {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** No other island this close to the continent's edge (a large island brings its small islands with it). */
    private static final int ROOM_ROUND = 450;
    /** Never closer to spawn than this, so it stays clear of the spawn area (generated before the site is chosen). */
    private static final int NEAREST = 1400;

    /** What is saved: the centre, the ground level there, how high the undersides must stay, the room up to the limit. */
    static final class Site {
        int x, z, ground, clearance, limitTop;
        long seed;
        boolean ocean;
        /** For pregen: the continent has been built into the world. */
        boolean built;
    }

    private static Site site;
    private static Continent continent;
    private static GameStructureCatalog.Session structures;
    private static int reach;
    private static MinecraftServer server;

    private ContinentSite() {
    }

    /** At server start: read the saved site, or choose one now (overworld only, if the continent is switched on). */
    static synchronized void serverStarted(MinecraftServer s, SpawnSettings settings) {
        server = s;
        site = null;
        continent = null;
        if (!settings.floatingContinent || s.overworld() == null) {
            return;
        }
        site = load();
        if (site == null) {
            long t0 = System.currentTimeMillis();
            site = choose(s.overworld(), settings);
            save();
            FloatingIslandsMod.LOG.info("Floating Islands: the floating continent will be at {}, {} ({}), chosen in {} ms", site.x, site.z,
                    site.ocean ? "over the ocean" : "over flat land", System.currentTimeMillis() - t0);
        }
    }

    static synchronized void serverStopped() {
        synchronized (PIECES) {
            PIECES.clear();
        }
        site = null;
        continent = null;
        structures = null;
        server = null;
    }

    /** The saved site, or null if there is none (switched off, or not chosen yet). */
    static synchronized Site site() {
        return site;
    }

    /** The continent's layout for this world (its pieces are built only when needed). Null if there is none. */
    static synchronized Continent continent() {
        if (continent == null && site != null && server != null) {
            ServerLevel overworld = server.overworld();
            structures = session(overworld, site.x, site.z);
            continent = new Continent(site.seed, site.limitTop, site.clearance, WorldIslands.picker(overworld.getChunkSource().getGenerator()),
                    WorldIslands.allBiomes(server), WorldIslands.settings(), structures == null ? dev.floatingislands.core.GameStructures.NONE : structures);
            reach = continent.reach();
        }
        return continent;
    }

    /** The game structures (the root hall's Cobblemon buildings) for the world's continent, planned at its centre. */
    static synchronized GameStructureCatalog.Session structures() {
        continent();
        return structures;
    }

    /** Plans game structures for a continent centred at (x, z) in the overworld, or null without the catalogue. */
    static GameStructureCatalog.Session session(ServerLevel level, int x, int z) {
        GameStructureCatalog catalog = GameStructureCatalog.get(level.getServer(), WorldIslands.settings());
        return catalog == null ? null : catalog.new Session(level, level.getChunkSource().getGenerator(), level.getChunkSource().randomState(), level,
                dev.floatingislands.core.Realm.OVERWORLD, x, z);
    }

    /** True if an ordinary island centred here would crowd the continent, so it is left out. */
    static boolean crowds(int x, int z) {
        Site s = site();
        if (s == null || continent() == null) {
            return false;
        }
        return Math.abs(x - s.x) < reach + ROOM_ROUND && Math.abs(z - s.z) < reach + ROOM_ROUND;
    }

    /** The continent's pieces that reach into the chunk at (minX, minZ), ready to paint, islands first. */
    static List<Creation> creations(int minX, int minZ) {
        List<Creation> out = new ArrayList<>();
        Site s = site();
        if (s == null || !WorldIslands.settings().exploreMode || Math.abs(minX - s.x) > 4000 || Math.abs(minZ - s.z) > 4000) {
            return out;
        }
        Continent c = continent();
        if (c == null) {
            return out;
        }
        List<Continent.Piece> pieces = c.pieces();
        for (int i = 0; i < pieces.size(); i++) {
            Continent.Piece p = pieces.get(i);
            if (!p.touches(minX - s.x, minZ - s.z, minX + 15 - s.x, minZ + 15 - s.z)) {
                continue;
            }
            Creation made = cached(i, () -> {
                dev.floatingislands.core.BuildResult r = p.build().get();
                if (r.summary().stream().anyMatch(line -> line.contains("root hall"))) {
                    FloatingIslandsMod.LOG.info("Floating Islands: the continent's centre: {}", String.join("; ", r.summary()));
                }
                GameStructureCatalog.Session session = structures();
                return new Creation(r, s.x + p.x(), s.ground, s.z + p.z(), session == null || r.placements().isEmpty() ? List.of()
                        : session.realize(r.placements(), s.x + p.x(), s.ground, s.z + p.z()), false);
            }, p.label());
            if (made != null) {
                out.add(made);
            }
        }
        return out;
    }

    /**
     * The continent's own cache of built pieces: the central island (the biggest by far, and the one most chunks need)
     * is kept as long as the server runs; the others are kept while they fit in PIECE_BUDGET cells, least recently used
     * going first. A piece is built once even when several chunk threads ask for it at the same time.
     */
    private static final java.util.LinkedHashMap<Integer, java.util.concurrent.CompletableFuture<java.util.Optional<Creation>>> PIECES =
            new java.util.LinkedHashMap<>(64, 0.75f, true);
    private static final long PIECE_BUDGET = 6_000_000;

    private static Creation cached(int index, java.util.function.Supplier<Creation> make, String what) {
        java.util.concurrent.CompletableFuture<java.util.Optional<Creation>> future, mine = null;
        synchronized (PIECES) {
            future = PIECES.get(index);
            if (future == null) {
                future = mine = new java.util.concurrent.CompletableFuture<>();
                PIECES.put(index, future);
                long total = 0;
                for (var e : PIECES.entrySet()) {
                    total += e.getKey() != 0 && e.getValue().isDone() ? e.getValue().join().map(c -> c.cells).orElse(0) : 0;
                }
                var it = PIECES.entrySet().iterator();
                while (total > PIECE_BUDGET && it.hasNext()) {
                    var e = it.next();
                    if (e.getKey() != 0 && e.getValue().isDone() && e.getValue() != future) {
                        total -= e.getValue().join().map(c -> c.cells).orElse(0);
                        it.remove();
                    }
                }
            }
        }
        if (mine != null) {
            long t0 = System.currentTimeMillis();
            try {
                mine.complete(java.util.Optional.ofNullable(make.get()));
                FloatingIslandsMod.LOG.info("Floating Islands: the floating continent's {} made in {} ms", what, System.currentTimeMillis() - t0);
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not make the floating continent's {}: {}", what, e.toString());
                mine.complete(java.util.Optional.empty());
            }
        }
        return future.join().orElse(null);
    }

    /** Marks the continent built (pregen). */
    static synchronized void markBuilt() {
        if (site != null) {
            site.built = true;
            save();
        }
    }

    // ---- choosing the spot ---------------------------------------------------------------------------------

    private static Site choose(ServerLevel level, SpawnSettings settings) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState random = level.getChunkSource().randomState();
        BlockPos spawn = level.getSharedSpawnPos();
        int sea = generator.getSeaLevel();
        int min = Math.max(NEAREST, settings.continentMinDistance), max = Math.max(min + 256, settings.continentMaxDistance);
        long seed = level.getSeed() ^ 0x5EEDC047L;
        double turn = new java.util.Random(seed).nextDouble() * 2 * Math.PI;
        int[] best = null;
        double bestOcean = -1;
        List<int[]> land = new ArrayList<>();
        for (int r = min; r <= max; r += 250) {                             // nearest first: ring by ring outwards
            int n = Math.max(8, (int) Math.round(2 * Math.PI * r / 400));
            int[] ringBest = null;
            double ringOcean = -1;
            for (int k = 0; k < n; k++) {
                double a = turn + k * 2 * Math.PI / n;
                int x = spawn.getX() + (int) Math.round(Math.cos(a) * r), z = spawn.getZ() + (int) Math.round(Math.sin(a) * r);
                double ocean = oceanShare(generator, random, x, z, sea);
                if (ocean > ringOcean) {
                    ringOcean = ocean;
                    ringBest = new int[]{x, z};
                }
                if (ocean < 0.3 && land.size() < 160) {
                    land.add(new int[]{x, z});
                }
            }
            if (ringOcean >= 0.75) {
                best = ringBest;
                bestOcean = ringOcean;
                break;
            }
            if (ringOcean > bestOcean) {
                bestOcean = ringOcean;
                best = ringBest;
            }
        }
        Site s = new Site();
        s.seed = seed;
        if (bestOcean >= 0.4 || land.isEmpty()) {
            s.x = best[0];
            s.z = best[1];
            s.ocean = true;
        } else {                                                            // no ocean anywhere in range: the flattest land, nearest first
            int[] flattest = null;
            int lowest = Integer.MAX_VALUE;
            for (int[] p : land) {
                int[] h = heights(generator, random, level, p[0], p[1]);
                int relief = h[1] - h[0];
                if (relief < lowest) {
                    lowest = relief;
                    flattest = p;
                }
                if (relief <= 24) {
                    break;
                }
            }
            s.x = flattest[0];
            s.z = flattest[1];
        }
        int floor = generator.getBaseHeight(s.x, s.z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
        int[] h = heights(generator, random, level, s.x, s.z);
        s.ground = floor;
        int above = Math.max(sea, h[1]);                                    // the water, or the highest land under the islands
        s.clearance = Math.max(Continent.CLEARANCE, above - floor + 25);
        s.limitTop = level.getMaxBuildHeight() - 1 - floor;
        if (s.limitTop - Continent.LEAST_TREE < Continent.CENTRE_DEPTH + s.clearance) {   // too little room: lower the clearance
            s.clearance = Math.max(20, s.limitTop - Continent.LEAST_TREE - Continent.CENTRE_DEPTH);
        }
        return s;
    }

    /** How much of the area round (x, z) is ocean, from 0 to 1. */
    private static double oceanShare(ChunkGenerator generator, RandomState random, int x, int z, int sea) {
        int ocean = 0, all = 0;
        for (int dx = -800; dx <= 800; dx += 400) {
            for (int dz = -800; dz <= 800; dz += 400) {
                Holder<Biome> b = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x + dx), QuartPos.fromBlock(sea - 1),
                        QuartPos.fromBlock(z + dz), random.sampler());
                ocean += b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN) ? 1 : 0;
                all++;
            }
        }
        return ocean / (double) all;
    }

    /** The lowest and highest land round (x, z) out to where the continent reaches, from the terrain noise. */
    private static int[] heights(ChunkGenerator generator, RandomState random, ServerLevel level, int x, int z) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -600; dx <= 600; dx += 300) {
            for (int dz = -600; dz <= 600; dz += 300) {
                int h = generator.getBaseHeight(x + dx, z + dz, Heightmap.Types.WORLD_SURFACE_WG, level, random);
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        }
        return new int[]{lo, hi};
    }

    // ---- saving --------------------------------------------------------------------------------------------

    private static Path file() {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("floatingislands").resolve("continent.json");
    }

    private static void save() {
        if (server == null || site == null) {
            return;
        }
        try {
            Files.createDirectories(file().getParent());
            try (Writer w = Files.newBufferedWriter(file())) {
                GSON.toJson(site, w);
            }
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not save where the floating continent is: {}", e.toString());
        }
    }

    private static Site load() {
        if (!Files.exists(file())) {
            return null;
        }
        try (Reader r = Files.newBufferedReader(file())) {
            return GSON.fromJson(r, Site.class);
        } catch (IOException | RuntimeException e) {
            FloatingIslandsMod.LOG.warn("Could not read where the floating continent is: {}", e.toString());
            return null;
        }
    }
}
