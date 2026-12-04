package dev.floatingislands.mc;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * Runs build and undo jobs one at a time, the rest waiting in a queue, and keeps each player's most recent creation so
 * it can be undone. Each tick a job gets a slice of time that shrinks when the server is falling behind, so a busy
 * server with many players keeps its pace; when it is running smoothly, jobs get more.
 */
final class JobRunner {
    /** Time per tick for a job when the server is idle, and the least it ever gets. A tick lasts 50 ms. */
    private static final long MOST = 20_000_000L, LEAST = 2_000_000L, TARGET = 45_000_000L;
    private final Map<UUID, Snapshot> latest = new HashMap<>();
    private final Deque<WorldJob> waiting = new ArrayDeque<>();
    private WorldJob current;

    boolean busy() {
        return current != null;
    }

    /** How many jobs are running or waiting. */
    int load() {
        return (current == null ? 0 : 1) + waiting.size();
    }

    /** Starts the job now, or puts it in the queue. Returns its place in the queue (0 = started now). */
    int start(WorldJob job) {
        if (current == null) {
            current = job;
            return 0;
        }
        waiting.add(job);
        return waiting.size();
    }

    void tick(MinecraftServer server) {
        if (current == null) {
            current = waiting.poll();
            if (current == null) {
                return;
            }
        }
        long spare = TARGET - server.getAverageTickTimeNanos();             // what the server can spare this tick
        long budget = Math.max(LEAST, Math.min(MOST, spare));
        if (current.tick(budget)) {
            WorldJob done = current;
            current = waiting.poll();
            done.finished(this);
        }
    }

    /** Only the most recent creation is kept: a new build replaces the one before it. */
    void remember(Snapshot snapshot) {
        latest.put(snapshot.owner, snapshot);
    }

    void forget(Snapshot snapshot) {
        latest.remove(snapshot.owner, snapshot);
    }

    /** Forgets every kept creation that matches (a continent undone from its copies on disk). */
    void forgetAll(java.util.function.Predicate<Snapshot> which) {
        latest.values().removeIf(which);
    }

    Snapshot latest(UUID player) {
        return latest.get(player);
    }

    void clear() {
        latest.clear();
        waiting.clear();
        current = null;
    }
}
