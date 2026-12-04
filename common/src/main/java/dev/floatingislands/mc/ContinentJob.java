package dev.floatingislands.mc;

import com.google.gson.Gson;
import dev.floatingislands.core.BlockBuffer;
import dev.floatingislands.core.BuildResult;
import dev.floatingislands.core.Continent;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Builds the floating continent into the world, one piece at a time (each island, then each root), each placed like
 * an ordinary build. Each piece is worked out off the main thread while the one before it goes in.
 *
 * With undo copies on, every block a piece will change is read and saved to disk before any of it is placed (so a
 * piece half placed when the game closed still has its whole undo copy), and the copy is saved again when the piece is
 * done (with the trees, buildings and biomes it added). They are listed in data/floatingislands/continent-undo.json.
 *
 * The build carries on after the game or server is closed and opened again: what it is building and how far it got is
 * kept in data/floatingislands/continent-build.json, and when the server starts it picks up from the piece it was on
 * (the same layout, worked out again from the same seed), placing that piece again whole.
 */
final class ContinentJob extends WorldJob {
    private static final Gson GSON = new Gson();
    /** Survey this many blocks before checking the time (reading is cheap). */
    private static final int SURVEY_STEP = 256;
    private static volatile boolean running;

    /** What is saved to carry the build on after a restart. */
    static final class Progress {
        long seed;
        int limitTop, clearance, x, y, z, next;
        String label, dimension, owner;
        boolean keep, pregen;
    }

    private final Progress progress;
    private final BlockPos origin;
    private final List<Continent.Piece> pieces;
    private final GameStructureCatalog.Session structures;
    private final Snapshot record;
    private final java.util.function.Consumer<ContinentJob> whenDone;
    private CompletableFuture<BuildResult> next;
    private CompletableFuture<Snapshot> loading;
    private CompletableFuture<Void> saving;
    private BuildResult result;
    private Snapshot snapshot;
    private long[] keys;
    private int surveyed;
    private BuildJob current;
    private int index;
    private long blocks;

    /** A new build. */
    ContinentJob(ServerLevel level, UUID owner, BlockPos origin, Continent continent, Progress progress, GameStructureCatalog.Session structures,
                 java.util.function.Consumer<ContinentJob> whenDone) {
        this(level, owner, origin, continent, progress, structures, whenDone, new ArrayList<>());
        if (progress.keep) {
            clearOldCopies(level);
        }
    }

    private ContinentJob(ServerLevel level, UUID owner, BlockPos origin, Continent continent, Progress progress,
                         GameStructureCatalog.Session structures, java.util.function.Consumer<ContinentJob> whenDone, List<Path> parts) {
        super(level, owner);
        this.progress = progress;
        this.origin = origin;
        this.pieces = continent.pieces();
        this.structures = structures;
        lastBuilt(level, origin.getX(), origin.getY() + continent.islands().get(0).floor(), origin.getZ());
        this.whenDone = whenDone;
        this.record = new Snapshot(owner, level.dimension(), progress.label);
        this.record.parts = parts;
        this.index = progress.next;
        running = true;
        saveProgress(level, progress);
        prefetch();
    }

    /**
     * Notes where the latest continent is being built (its centre and its root hall's floor), so the teleport command
     * can find one made with the build command. Kept in the world's data folder.
     */
    private static void lastBuilt(ServerLevel level, int x, int hallFloor, int z) {
        try {
            Files.createDirectories(folder(level));
            Files.writeString(folder(level).resolve("continent-last.txt"), x + " " + hallFloor + " " + z + " " + level.dimension().location());
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not note where the continent is: {}", e.toString());
        }
    }

    /** The latest continent built with the build command: {x, root hall floor, z}, its dimension; null if none was. */
    static Object[] lastBuilt(MinecraftServer server) {
        try {
            Path file = folder(server).resolve("continent-last.txt");
            if (!Files.exists(file)) {
                return null;
            }
            String[] part = Files.readString(file).trim().split(" ");
            return new Object[]{new int[]{Integer.parseInt(part[0]), Integer.parseInt(part[1]), Integer.parseInt(part[2])}, part[3]};
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** True while a continent is being built (pregen waits for it). */
    static boolean running() {
        return running;
    }

    /** The new-build record of what to build, for the build command and pregen. */
    static Progress progress(long seed, int limitTop, int clearance, BlockPos origin, String label, ServerLevel level, UUID owner, boolean keep,
                             boolean pregen) {
        Progress p = new Progress();
        p.seed = seed;
        p.limitTop = limitTop;
        p.clearance = clearance;
        p.x = origin.getX();
        p.y = origin.getY();
        p.z = origin.getZ();
        p.label = label;
        p.dimension = level.dimension().location().toString();
        p.owner = owner.toString();
        p.keep = keep;
        p.pregen = pregen;
        return p;
    }

    /** The continent's layout for a build record (worked out again from its seed: the same every time). */
    static Continent layout(ServerLevel level, Progress p, GameStructureCatalog.Session structures) {
        return new Continent(p.seed, p.limitTop, p.clearance, WorldIslands.picker(level.getChunkSource().getGenerator()),
                WorldIslands.allBiomes(level.getServer()), WorldIslands.settings(),
                structures == null ? dev.floatingislands.core.GameStructures.NONE : structures);
    }

    /** At server start: carries on a continent build that the last session left unfinished. */
    static void resume(MinecraftServer server, JobRunner jobs) {
        running = false;
        Path file = folder(server).resolve("continent-build.json");
        if (!Files.exists(file)) {
            return;
        }
        try (Reader r = Files.newBufferedReader(file)) {
            Progress p = GSON.fromJson(r, Progress.class);
            ResourceLocation dim = ResourceLocation.tryParse(p.dimension);
            ServerLevel level = dim == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
            if (level == null) {
                return;
            }
            GameStructureCatalog.Session session = ContinentSite.session(level, p.x, p.z);
            Continent continent = layout(level, p, session);
            Snapshot saved = saved(level);
            List<Path> parts = saved == null || saved.parts == null ? new ArrayList<>() : saved.parts;
            UUID owner = UUID.fromString(p.owner);
            java.util.function.Consumer<ContinentJob> done = p.pregen ? j -> Pregen.continentBuilt() : null;
            jobs.start(new ContinentJob(level, owner, new BlockPos(p.x, p.y, p.z), continent, p, session, done, parts));
            FloatingIslandsMod.LOG.info("Floating Islands: carrying on building {} from piece {} of {}", p.label, p.next + 1, continent.pieces().size());
        } catch (IOException | RuntimeException e) {
            FloatingIslandsMod.LOG.warn("Could not carry on the floating continent build: {}", e.toString());
        }
    }

    private void prefetch() {
        if (index < pieces.size()) {
            Continent.Piece p = pieces.get(index);
            next = CompletableFuture.supplyAsync(() -> p.build().get(), Util.backgroundExecutor());
        } else {
            next = null;
        }
    }

    private Path partFile(int piece) {
        return folder(level.getServer()).resolve("continent-" + (piece + 1) + ".dat");
    }

    @Override
    protected boolean waiting() {
        if (loading != null && !loading.isDone() || saving != null && !saving.isDone()) {
            return true;
        }
        return result == null && current == null && next != null && !next.isDone();
    }

    @Override
    protected boolean step() {
        if (saving != null) {                                               // a copy was being saved: done now
            saving = null;
            if (current == null && result == null) {
                return index < pieces.size() || next != null;
            }
        }
        if (result == null && current == null) {                            // start the next piece
            if (next == null) {
                return false;
            }
            try {
                result = next.join();
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not work out {} of the floating continent: {}", pieces.get(index).label(), e.toString());
                index++;
                progress.next = index;
                saveProgress(level, progress);
                prefetch();
                return true;
            }
            blocks += result.blocks().size();
            snapshot = null;
            surveyed = 0;
            keys = null;
            if (progress.keep && Files.exists(partFile(index))) {          // half placed before a restart: its copy is on disk
                Path file = partFile(index);
                loading = CompletableFuture.supplyAsync(() -> {
                    try {
                        return Snapshot.load(file, level);
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }, Util.backgroundExecutor());
            } else if (progress.keep) {
                snapshot = new Snapshot(owner, level.dimension(), progress.label + ": " + pieces.get(index).label());
                keys = result.blocks().sortedKeys();
            }
            return true;
        }
        if (current == null) {
            if (loading != null) {                                          // the copy read back from disk
                try {
                    snapshot = loading.join();
                } catch (RuntimeException e) {
                    snapshot = null;
                }
                loading = null;
                if (snapshot == null) {
                    snapshot = new Snapshot(owner, level.dimension(), progress.label + ": " + pieces.get(index).label());
                    keys = result.blocks().sortedKeys();
                    return true;
                }
                snapshot.seal();
                startPlacing();
                return true;
            }
            if (keys != null && surveyed < keys.length) {                   // survey: every block it will change, as it is now
                int end = Math.min(keys.length, surveyed + SURVEY_STEP);
                for (; surveyed < end; surveyed++) {
                    survey(keys[surveyed]);
                }
                return true;
            }
            if (keys != null) {                                             // surveyed: save the copy before placing anything
                keys = null;
                snapshot.seal();
                Snapshot copy = snapshot;
                Path file = partFile(index);
                saving = CompletableFuture.runAsync(() -> save(copy, file), Util.backgroundExecutor());
                startPlacing();
                return true;
            }
            startPlacing();
            return true;
        }
        if (!current.step()) {
            current.finished(null);                                         // its whenDone saves the finished copy
            current = null;
            result = null;
            index++;
            progress.next = index;
            saveProgress(level, progress);
        }
        return true;
    }

    /** Notes one block the piece will change, as it is now (its first state, kept for undo). */
    private void survey(long key) {
        int y = origin.getY() + BlockBuffer.keyY(key);
        if (y < level.getMinBuildHeight() + 2 || y >= level.getMaxBuildHeight()) {
            return;
        }
        BlockPos pos = new BlockPos(origin.getX() + pieces.get(index).x() + BlockBuffer.keyX(key), y,
                origin.getZ() + pieces.get(index).z() + BlockBuffer.keyZ(key));
        BlockState was = level.getBlockState(pos);
        BlockEntity entity = level.getBlockEntity(pos);
        CompoundTag tag = entity == null ? null : entity.saveWithFullMetadata(level.registryAccess());
        snapshot.record(pos.asLong(), was, was, tag);
    }

    private void startPlacing() {
        Continent.Piece p = pieces.get(index);
        BlockPos at = origin.offset(p.x(), 0, p.z());
        Snapshot into = snapshot != null ? snapshot : new Snapshot(owner, level.dimension(), progress.label, true);
        List<net.minecraft.world.level.levelgen.structure.StructureStart> starts = structures == null || result.placements().isEmpty()
                ? List.of() : structures.realize(result.placements(), at.getX(), at.getY(), at.getZ());
        current = new BuildJob(level, owner, at, result, into, starts).whenDone(this::pieceDone);
        prefetch();                                                         // the next piece is worked out while this one goes in
    }

    private void pieceDone(Snapshot done) {
        if (!progress.keep) {
            return;
        }
        Path file = partFile(index);
        if (!record.parts.contains(file)) {
            record.parts.add(file);
        }
        saving = CompletableFuture.runAsync(() -> save(done, file), Util.backgroundExecutor());
        try {
            writeList(level, record.parts, progress.label);
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not save the continent undo list: {}", e.toString());
        }
    }

    private static void save(Snapshot s, Path file) {
        try {
            s.save(file);
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not save the undo copy of part of the floating continent: {}", e.toString());
        }
    }

    @Override
    protected double progress() {
        double part = current != null ? 0.3 + 0.7 * current.progress() : keys != null ? 0.3 * surveyed / Math.max(1, keys.length) : 0;
        return Math.min(1, (index + part) / Math.max(1, pieces.size()));
    }

    @Override
    protected String verb() {
        return "Building the floating continent (" + Math.min(index + 1, pieces.size()) + " of " + pieces.size() + " pieces)";
    }

    @Override
    protected void finished(JobRunner runner) {
        running = false;
        try {
            Files.deleteIfExists(folder(level.getServer()).resolve("continent-build.json"));
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not clear the continent build record: {}", e.toString());
        }
        if (progress.keep && runner != null) {
            runner.remember(record);
        }
        tell(Component.literal("Done: " + progress.label + ". " + blocks + " blocks in " + pieces.size() + " pieces. ").withStyle(ChatFormatting.GREEN)
                .append(progress.keep ? Chat.button("[Undo]", "/fislands continent undo") : Component.empty()));
        if (whenDone != null) {
            whenDone.accept(this);
        }
    }

    // ---- what is kept on disk ------------------------------------------------------------------------------

    static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("floatingislands");
    }

    static Path folder(ServerLevel level) {
        return folder(level.getServer());
    }

    private static void saveProgress(ServerLevel level, Progress p) {
        try {
            Files.createDirectories(folder(level));
            try (Writer w = Files.newBufferedWriter(folder(level).resolve("continent-build.json"))) {
                GSON.toJson(p, w);
            }
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not save how far the continent build got: {}", e.toString());
        }
    }

    private record UndoList(String label, String dimension, List<String> parts) {
    }

    private static void writeList(ServerLevel level, List<Path> parts, String label) throws IOException {
        List<String> names = new ArrayList<>();
        parts.forEach(p -> names.add(p.getFileName().toString()));
        Files.createDirectories(folder(level));
        try (Writer w = Files.newBufferedWriter(folder(level).resolve("continent-undo.json"))) {
            GSON.toJson(new UndoList(label, level.dimension().location().toString(), names), w);
        }
    }

    /** A new continent replaces the copies of the one before (only the most recent can be undone). */
    private static void clearOldCopies(ServerLevel level) {
        try {
            Snapshot old = saved(level);
            if (old != null) {
                for (Path p : old.parts) {
                    Files.deleteIfExists(p);
                }
            }
            Files.deleteIfExists(folder(level).resolve("continent-undo.json"));
            try (var files = Files.list(folder(level))) {                   // and any copies of a build that never finished
                for (Path p : files.toList()) {
                    if (p.getFileName().toString().matches("continent-\\d+\\.dat")) {
                        Files.deleteIfExists(p);
                    }
                }
            }
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not clear the old continent undo copies: {}", e.toString());
        }
    }

    /** The most recent continent's undo record from disk (its parts' files), or null if there is none. */
    static Snapshot saved(ServerLevel level) {
        Path list = folder(level).resolve("continent-undo.json");
        if (!Files.exists(list)) {
            return null;
        }
        try (Reader r = Files.newBufferedReader(list)) {
            UndoList u = GSON.fromJson(r, UndoList.class);
            if (u == null || u.parts() == null) {
                return null;
            }
            ResourceLocation dim = ResourceLocation.tryParse(u.dimension());
            ResourceKey<Level> key = dim == null ? level.dimension() : ResourceKey.create(Registries.DIMENSION, dim);
            Snapshot s = new Snapshot(new UUID(0, 0), key, u.label());
            s.parts = new ArrayList<>();
            for (String name : u.parts()) {
                s.parts.add(folder(level).resolve(name));
            }
            return s;
        } catch (IOException | RuntimeException e) {
            FloatingIslandsMod.LOG.warn("Could not read the continent undo list: {}", e.toString());
            return null;
        }
    }

    /** Forgets the undo list (after an undo). */
    static void forgetSaved(ServerLevel level) {
        try {
            Files.deleteIfExists(folder(level).resolve("continent-undo.json"));
        } catch (IOException e) {
            FloatingIslandsMod.LOG.warn("Could not remove the continent undo list: {}", e.toString());
        }
    }
}
