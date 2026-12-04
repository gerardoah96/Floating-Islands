package dev.floatingislands.mc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.floatingislands.core.Realm;
import dev.floatingislands.core.SpawnSettings;
import dev.floatingislands.core.WorldPlanner;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.storage.LevelResource;

/**
 * /fislands pregen: builds the islands into a world that is already generated, for servers that pre-generate their map
 * and switch exploreMode off. It walks every island site the planner would place inside the bounds (pregenRadius, or the
 * world border), one at a time: the island is designed off the main thread from the terrain noise, then built a little
 * each tick like the build command, sharing the same queue and time budget. Its place is saved after every island, so
 * it carries on after a restart. Land claimed with FTB Chunks is skipped.
 *
 * Undo copies are off by default (a whole map of them would be huge); with pregenUndo on, each island's copy is saved
 * to disk and /fislands pregen undo removes the most recent island.
 */
final class Pregen {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final UUID OWNER = new UUID(0, 0);
    private static final int SCAN_PER_TICK = 4000;
    private static final List<ResourceKeyHolder> WORLDS = List.of(new ResourceKeyHolder(Level.OVERWORLD, Realm.OVERWORLD),
            new ResourceKeyHolder(Level.NETHER, Realm.NETHER), new ResourceKeyHolder(Level.END, Realm.END));

    private record ResourceKeyHolder(net.minecraft.resources.ResourceKey<Level> key, Realm realm) {
    }

    /** What is saved: where the walk is, and what it has done. */
    private static final class State {
        boolean running, paused;
        int world, phase;          // world 0..2, phase 0 = large islands, 1 = small islands
        long index;                // the region it has reached, in this world and phase
        int built, skipped, claimed;
        int saved;                 // undo copies saved so far (numbered from 1)
    }

    private static State state = new State();
    private static MinecraftServer server;
    private static JobRunner jobs;
    private static CompletableFuture<IslandDesigner.Result> designing;
    private static WorldPlanner.Site designingSite;
    private static boolean building;

    private Pregen() {
    }

    // ---- lifecycle -----------------------------------------------------------------------------------------

    static void serverStarted(MinecraftServer s, JobRunner runner) {
        server = s;
        jobs = runner;
        state = load();
        designing = null;
        building = false;
        if (state.running && !state.paused) {
            FloatingIslandsMod.LOG.info("Floating Islands pregen resumes: {} islands built so far", state.built);
        }
    }

    /** The continent pregen started (perhaps before a restart) is built. */
    static void continentBuilt() {
        building = false;
        ContinentSite.markBuilt();
        broadcast(Chat.note("Pregen: the floating continent is built."));
    }

    static void serverStopped() {
        if (server != null) {
            save();
        }
        designing = null;
        building = false;
        server = null;
    }

    // ---- commands ------------------------------------------------------------------------------------------

    static Component start(MinecraftServer s) {
        SpawnSettings settings = WorldIslands.settings();
        if (settings.exploreMode) {
            return Chat.warning("Pregen only works with exploreMode set to false in config/floatingislands.json (islands already come as the world generates).");
        }
        if (state.running) {
            return Chat.note("Pregen is already running. ").append(Chat.button("[Status]", "/fislands pregen status"));
        }
        if (bounds(s.overworld()) == null) {
            return Chat.warning("Set a world border or pregenRadius in the config first, so pregen knows how far to go.");
        }
        state = new State();
        state.running = true;
        save();
        return Chat.note("Pregen started. Islands are built one at a time; it carries on after a restart. ")
                .append(Chat.button("[Status]", "/fislands pregen status")).append(Chat.button("[Pause]", "/fislands pregen pause"));
    }

    static Component pause(boolean pause) {
        if (!state.running) {
            return Chat.warning("Pregen is not running.");
        }
        state.paused = pause;
        save();
        return Chat.note(pause ? "Pregen paused (the island being built is finished first)." : "Pregen resumed.");
    }

    static Component stop() {
        if (!state.running) {
            return Chat.warning("Pregen is not running.");
        }
        state.running = false;
        save();
        return Chat.note("Pregen stopped after " + state.built + " islands. Starting it again begins from the start (islands already built are skipped only "
                + "if the land there no longer fits).");
    }

    static Component status() {
        if (!state.running) {
            return Chat.note("Pregen is not running. " + state.built + " islands were built in the last run.");
        }
        return Chat.note("Pregen: " + (state.paused ? "paused" : "running") + ", in " + WORLDS.get(state.world).realm().name().toLowerCase()
                + " (" + (state.phase == 0 ? "large" : "small") + " islands). Built " + state.built + ", skipped " + state.skipped + " (land unfit), "
                + state.claimed + " on claimed land.");
    }

    /** Undoes the most recent island pregen saved an undo copy for. */
    static Component undoLast(ServerLevel any, UUID player) {
        if (state.saved <= 0) {
            return Chat.warning("No pregen undo copies are saved (pregenUndo is off, or they have all been used).");
        }
        Path file = folder().resolve("pregen-" + state.saved + ".dat");
        try {
            String dim = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap()).getString("dimension");
            ServerLevel level = WORLDS.stream().map(w -> server.getLevel(w.key())).filter(l -> l != null && l.dimension().location().toString().equals(dim))
                    .findFirst().orElse(any);
            Snapshot snapshot = Snapshot.load(file, level);
            int place = jobs.start(new UndoJob(level, snapshot));
            Files.deleteIfExists(file);
            state.saved--;
            save();
            return Chat.note("Undoing the pregen island " + snapshot.label + "." + (place > 0 ? " It is number " + place + " in the queue." : ""));
        } catch (IOException | RuntimeException e) {
            return Chat.warning("Could not read that undo copy: " + e.getMessage());
        }
    }

    // ---- the walk ------------------------------------------------------------------------------------------

    /** Runs on every server tick: finishes a design, starts its build, or finds the next site. Light when idle. */
    static void tick(MinecraftServer s) {
        if (server == null || !state.running || state.paused || building) {
            return;
        }
        if (designing != null) {
            if (!designing.isDone()) {
                return;
            }
            IslandDesigner.Result result = designing.getNow(null);
            WorldPlanner.Site site = designingSite;
            designing = null;
            startBuild(site, result);
            return;
        }
        if (jobs.load() > 0) {
            return;                                                         // let players' builds go first
        }
        next();
    }

    /** Scans forward for the next site inside the bounds, and starts designing it off the main thread. */
    private static void next() {
        SpawnSettings settings = WorldIslands.settings();
        if (ContinentJob.running()) {
            building = true;                                                // a continent build carried on after a restart
            return;
        }
        ContinentSite.Site continent = ContinentSite.site();
        if (state.world == 0 && continent != null && !continent.built && ContinentSite.continent() != null) {   // the continent first
            ServerLevel overworld = server.overworld();
            int[] b = bounds(overworld);
            if (b != null && Math.abs(continent.x - b[0]) <= b[2] && Math.abs(continent.z - b[1]) <= b[2]) {
                building = true;
                BlockPos at = new BlockPos(continent.x, continent.ground, continent.z);
                ContinentJob.Progress progress = ContinentJob.progress(continent.seed, continent.limitTop, continent.clearance, at,
                        "the floating continent at " + continent.x + ", " + continent.z, overworld, OWNER, settings.pregenUndo, true);
                jobs.start(new ContinentJob(overworld, OWNER, at, ContinentSite.continent(), progress, ContinentSite.structures(), done -> continentBuilt()));
                broadcast(Chat.note("Pregen: building the floating continent at " + continent.x + ", " + continent.z + " first."));
                return;
            }
            ContinentSite.markBuilt();                                      // outside the pregen area: never built by pregen
        }
        for (int scanned = 0; scanned < SCAN_PER_TICK; scanned++) {
            if (state.world >= WORLDS.size()) {
                state.running = false;
                save();
                broadcast(Chat.note("Pregen finished: " + state.built + " islands built."));
                return;
            }
            ResourceKeyHolder w = WORLDS.get(state.world);
            ServerLevel level = server.getLevel(w.key());
            int[] b = level == null || w.realm() == Realm.NETHER && !settings.nether || w.realm() == Realm.END && !settings.end ? null : bounds(level);
            if (b == null) {
                advanceWorld();
                continue;
            }
            int spacing = (state.phase == 0 ? settings.largeSpacingChunks : settings.smallSpacingChunks) * 16;
            int minRx = Math.floorDiv(b[0] - b[2], spacing), maxRx = Math.floorDiv(b[0] + b[2], spacing);
            int minRz = Math.floorDiv(b[1] - b[2], spacing), maxRz = Math.floorDiv(b[1] + b[2], spacing);
            long width = maxRx - minRx + 1, total = width * (maxRz - minRz + 1);
            if (state.index >= total) {
                if (state.phase == 0) {
                    state.phase = 1;
                    state.index = 0;
                } else {
                    advanceWorld();
                }
                continue;
            }
            int rx = minRx + (int) (state.index % width), rz = minRz + (int) (state.index / width);
            state.index++;
            WorldPlanner planner = WorldIslands.planner(level.getSeed(), w.realm());
            WorldPlanner.Site site = state.phase == 0 ? planner.large(rx, rz) : planner.small(rx, rz);
            if (site == null || Math.abs(site.x() - b[0]) > b[2] || Math.abs(site.z() - b[1]) > b[2]
                    || w.realm() == Realm.OVERWORLD && ContinentSite.crowds(site.x(), site.z())) {
                continue;
            }
            IslandDesigner.Land land = new IslandDesigner.Land(level, level.getChunkSource().getGenerator(), level.getChunkSource().randomState(), level,
                    w.realm());
            designingSite = site;
            designing = CompletableFuture.supplyAsync(() -> {
                try {
                    return IslandDesigner.design(site, land, settings);
                } catch (RuntimeException e) {
                    FloatingIslandsMod.LOG.warn("Pregen could not design the island at {}, {}: {}", site.x(), site.z(), e.toString());
                    return null;
                }
            }, Util.backgroundExecutor());
            return;
        }
    }

    private static void advanceWorld() {
        state.world++;
        state.phase = 0;
        state.index = 0;
    }

    /** Starts the build for a finished design (or counts it skipped), on the main thread. */
    private static void startBuild(WorldPlanner.Site site, IslandDesigner.Result result) {
        ServerLevel level = server.getLevel(WORLDS.get(state.world).key());
        if (result == null || level == null) {
            state.skipped++;
            save();
            return;
        }
        BlockPos origin = new BlockPos(result.x(), result.ground(), result.z());
        java.util.Set<ChunkPos> chunks = BuildWizard.chunks(result.build(), origin);
        if (Compat.claimedByOthers(level, chunks, null)) {
            state.claimed++;
            save();
            return;
        }
        boolean keep = WorldIslands.settings().pregenUndo;
        String label = site.islandClass().name().toLowerCase() + " " + site.type().label.toLowerCase() + " at " + origin.getX() + ", " + origin.getZ();
        Snapshot snapshot = new Snapshot(OWNER, level.dimension(), label, !keep);
        building = true;
        jobs.start(new BuildJob(level, OWNER, origin, result.build(), snapshot, result.structures()).whenDone(done -> {
            building = false;
            state.built++;
            if (keep) {
                try {
                    done.save(folder().resolve("pregen-" + (state.saved + 1) + ".dat"));
                    state.saved++;
                } catch (IOException e) {
                    FloatingIslandsMod.LOG.warn("Could not save the undo copy of {}: {}", label, e.toString());
                }
            }
            save();
            if (state.built % 10 == 0) {
                broadcast(Chat.note("Pregen: " + state.built + " islands built so far."));
            }
        }));
    }

    /** The area to fill: {centre x, centre z, half width}, or null if there is no sensible limit. */
    private static int[] bounds(ServerLevel level) {
        int radius = WorldIslands.settings().pregenRadius;
        if (radius > 0) {
            return new int[]{0, 0, radius};
        }
        WorldBorder border = level.getWorldBorder();
        double half = border.getSize() / 2;
        if (half > 100_000) {
            return null;                                                    // the default border is the edge of the world: too far
        }
        return new int[]{(int) border.getCenterX(), (int) border.getCenterZ(), (int) half};
    }

    private static void broadcast(Component message) {
        if (server != null) {
            server.getPlayerList().getPlayers().stream().filter(p -> p.hasPermissions(2)).forEach(p -> p.sendSystemMessage(message));
            FloatingIslandsMod.LOG.info(message.getString());
        }
    }

    // ---- saving --------------------------------------------------------------------------------------------

    private static Path folder() {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("floatingislands");
    }

    private static void save() {
        if (server == null) {
            return;
        }
        try {
            Files.createDirectories(folder());
            try (Writer w = Files.newBufferedWriter(folder().resolve("pregen.json"))) {
                GSON.toJson(state, w);
            }
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not save the pregen progress: {}", e.toString());
        }
    }

    private static State load() {
        Path file = folder().resolve("pregen.json");
        if (!Files.exists(file)) {
            return new State();
        }
        try (Reader r = Files.newBufferedReader(file)) {
            State s = GSON.fromJson(r, State.class);
            return s == null ? new State() : s;
        } catch (IOException | RuntimeException e) {
            FloatingIslandsMod.LOG.warn("Could not read the pregen progress, starting fresh: {}", e.toString());
            return new State();
        }
    }
}
