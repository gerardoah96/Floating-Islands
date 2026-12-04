package dev.floatingislands.mc;

import dev.floatingislands.core.Realm;
import dev.floatingislands.core.SpawnSettings;
import dev.floatingislands.core.WorldPlanner;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.core.QuartPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Turns planned sites into ready-to-paint creations for world generation. Each creation
 * is built once, the first time any chunk needs it, and kept for a while so the chunks around it reuse it. Several
 * world-generation threads may ask for the same creation at once; only one builds it and the others wait.
 */
final class WorldIslands {
    /** Finished islands kept in memory, by their number of blocks, so the chunks around one reuse it instead of rebuilding. */
    private static final int CELL_BUDGET = 16_000_000;
    private static SpawnSettings settings = new SpawnSettings();
    private static final Map<Realm, WorldPlanner> PLANNERS = new EnumMap<>(Realm.class);
    private static final Map<Long, CompletableFuture<Optional<Creation>>> CREATIONS = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<ChunkGenerator, BiomeRegistryPicker> PICKERS = new IdentityHashMap<>();
    private static long plannedSeed;

    private WorldIslands() {
    }

    static synchronized void configure(SpawnSettings s) {
        settings = s;
        PLANNERS.clear();
        synchronized (CREATIONS) {
            CREATIONS.clear();
        }
    }

    static synchronized SpawnSettings settings() {
        return settings;
    }

    static synchronized WorldPlanner planner(long seed, Realm realm) {
        if (seed != plannedSeed) {
            PLANNERS.clear();
            plannedSeed = seed;
        }
        return PLANNERS.computeIfAbsent(realm, r -> new WorldPlanner(seed, settings, r));
    }

    /**
     * Random biomes for domes: every biome this world's generator can make, modded ones included; in the overworld also
     * every biome of the extra biome mods, even ones it does not make here (see {@link #extraBiomes}).
     */
    static synchronized BiomeRegistryPicker picker(ChunkGenerator generator) {
        return PICKERS.computeIfAbsent(generator, g -> {
            java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> possible = new java.util.HashSet<>(g.getBiomeSource().possibleBiomes());
            boolean overworld = possible.stream().anyMatch(h -> h.is(net.minecraft.world.level.biome.Biomes.PLAINS));
            if (overworld) {
                possible.addAll(extras);
            }
            return new BiomeRegistryPicker(possible);
        });
    }

    private static java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> extras = java.util.Set.of();

    /**
     * Biomes the islands may use even where the world does not generate them: Oh The Biomes We've Gone's, Terralith's
     * Skylands and Beyond the Clouds' sky islands, whichever are installed. Read from the biome list at server start.
     */
    static synchronized void extraBiomes(net.minecraft.server.MinecraftServer server) {
        java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> found = new java.util.HashSet<>();
        var registry = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        for (var key : registry.registryKeySet()) {
            String ns = key.location().getNamespace(), path = key.location().getPath();
            if (ns.equals("biomeswevegone") || ns.equals("terralith") && path.startsWith("skylands") || ns.contains("beyond") && ns.contains("cloud")) {
                registry.getHolder(key).ifPresent(found::add);
            }
        }
        extras = found;
        PICKERS.clear();
        everyBiome = null;
        FloatingIslandsMod.LOG.info("Floating Islands: {} extra biomes for the islands (Oh The Biomes We've Gone, Terralith Skylands...)", found.size());
    }

    private static BiomeRegistryPicker everyBiome;

    /** Biomes from every dimension (Overworld, Nether, End and modded ones), for the research tower's greenhouses. */
    static synchronized BiomeRegistryPicker allBiomes(net.minecraft.server.MinecraftServer server) {
        if (everyBiome == null) {
            java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> all = new java.util.HashSet<>();
            for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
                all.addAll(level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes());
            }
            everyBiome = new BiomeRegistryPicker(all);
        }
        return everyBiome;
    }

    /** The creation for a planned site, building it if no chunk has needed it yet. Null if the site cannot hold one. */
    static Creation creation(WorldPlanner.Site site, FeaturePlaceContext<NoneFeatureConfiguration> ctx, Realm realm) {
        return cached(site.id() ^ (realm.ordinal() * 0x9E3779B97F4A7C15L), () -> build(site, ctx, realm),
                "the island at " + site.x() + ", " + site.z());
    }

    static Creation cached(long key, Supplier<Creation> make, String what) {
        CompletableFuture<Optional<Creation>> future, mine = null;
        synchronized (CREATIONS) {
            future = CREATIONS.get(key);
            if (future == null) {
                future = mine = new CompletableFuture<>();
                CREATIONS.put(key, future);
                long total = 0;
                for (CompletableFuture<Optional<Creation>> f : CREATIONS.values()) {
                    total += f.isDone() ? f.join().map(c -> c.cells).orElse(0) : 0;
                }
                Iterator<CompletableFuture<Optional<Creation>>> it = CREATIONS.values().iterator();   // least recently used first
                while (total > CELL_BUDGET && CREATIONS.size() > 3 && it.hasNext()) {
                    CompletableFuture<Optional<Creation>> f = it.next();
                    if (f.isDone() && f != future) {
                        total -= f.join().map(c -> c.cells).orElse(0);
                        it.remove();
                    }
                }
            }
        }
        if (mine != null) {
            try {
                mine.complete(Optional.ofNullable(make.get()));
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not generate {}: {}", what, e.toString());
                mine.complete(Optional.empty());
            }
        }
        return future.join().orElse(null);
    }

    private static Creation build(WorldPlanner.Site site, FeaturePlaceContext<NoneFeatureConfiguration> ctx, Realm realm) {
        WorldGenLevel level = ctx.level();
        IslandDesigner.Land land = new IslandDesigner.Land(level.getLevel(), ctx.chunkGenerator(), level.getLevel().getChunkSource().randomState(),
                level, realm);
        IslandDesigner.Result r = IslandDesigner.design(site, land, settings);
        if (r == null) {
            return null;
        }
        boolean watery = Realms.watery(ctx.chunkGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(r.x()), QuartPos.fromBlock(r.ground()),
                QuartPos.fromBlock(r.z()), land.random().sampler()));
        return new Creation(r.build(), r.x(), r.ground(), r.z(), r.structures(), !watery);
    }

    /** The server has started: read every dimension's structures for the island pools (once, not while generating). */
    static void serverStarted(MinecraftServer server) {
        GameStructureCatalog.get(server, settings());                       // read now if the spawn area has not already done so
        ContinentSite.serverStarted(server, settings());
    }

    static void serverStopped() {
        GameStructureCatalog.unload();
        Placing.reset();
        ContinentSite.serverStopped();
        synchronized (CREATIONS) {
            CREATIONS.clear();
        }
        synchronized (WorldIslands.class) {
            PICKERS.clear();
            PLANNERS.clear();
            everyBiome = null;
        }
    }
}
