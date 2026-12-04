package dev.floatingislands.mc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * Takes the floating continent away again: its pieces' undo copies are read from disk one at a time, newest first (the
 * next one read off the main thread while the one before is being undone), and each is undone like an ordinary build.
 */
final class ContinentUndoJob extends WorldJob {
    private final List<Path> parts;
    private final String label;
    private int next;
    private CompletableFuture<Snapshot> loading;
    private UndoJob current;
    private Snapshot undoing;

    ContinentUndoJob(ServerLevel level, Snapshot record) {
        super(level, record.owner);
        this.parts = record.parts;
        this.label = record.label;
        this.next = parts.size() - 1;
        load();
    }

    private void load() {
        if (next < 0) {
            loading = null;
            return;
        }
        Path file = parts.get(next--);
        loading = CompletableFuture.supplyAsync(() -> {
            try {
                Snapshot s = Snapshot.load(file, level);
                Files.deleteIfExists(file);
                return s;
            } catch (IOException e) {
                FloatingIslandsMod.LOG.warn("Could not read an undo copy of the floating continent ({}): {}", file.getFileName(), e.toString());
                return null;
            }
        }, Util.backgroundExecutor());
    }

    @Override
    protected boolean waiting() {
        return current == null && loading != null && !loading.isDone();
    }

    @Override
    protected boolean step() {
        if (current == null) {
            if (loading == null) {
                return false;
            }
            Snapshot s = loading.join();
            load();
            if (s != null) {
                current = new UndoJob(level, s);
                undoing = s;
            }
            return true;
        }
        if (!current.step()) {
            BiomePainter.restore(level, undoing.biomes());                  // the ground under a biome island gets its own biome back
            current = null;
            undoing = null;
        }
        return true;
    }

    @Override
    protected double progress() {
        return 1 - (next + 2.0) / Math.max(1, parts.size());
    }

    @Override
    protected String verb() {
        return "Undoing the floating continent";
    }

    @Override
    protected void finished(JobRunner runner) {
        ContinentJob.forgetSaved(level);
        if (runner != null) {
            runner.forgetAll(record -> record.parts != null);
        }
        tell(Component.literal("Undone: " + label + ".").withStyle(ChatFormatting.GREEN));
    }
}
