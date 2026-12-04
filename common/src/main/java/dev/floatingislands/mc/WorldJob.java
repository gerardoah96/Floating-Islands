package dev.floatingislands.mc;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A long piece of block work that is spread over many ticks so the server keeps running. Build and undo are both
 * jobs. The shared parts are here: the time budget per tick, progress messages, and changing one block quietly.
 */
abstract class WorldJob {
    /** Places blocks without waking the neighbours, so sand does not fall and water does not flow mid-build. */
    protected static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final long REPORT_EVERY_TICKS = 60;

    protected final ServerLevel level;
    protected final UUID owner;
    private long ticks;

    protected WorldJob(ServerLevel level, UUID owner) {
        this.level = level;
        this.owner = owner;
    }

    /** Does one small unit of work. Returns false when there is nothing left to do. */
    protected abstract boolean step();

    /** Progress from 0 to 1. */
    protected abstract double progress();

    protected abstract String verb();

    /** Called once when the job has finished. */
    protected abstract void finished(JobRunner runner);

    /** True while the job is waiting for work done off the main thread; its tick then ends at once, leaving the time to the server. */
    protected boolean waiting() {
        return false;
    }

    /** Works for a slice of this tick (budget in nanoseconds). Returns true when the whole job is done. */
    final boolean tick(long budget) {
        long deadline = System.nanoTime() + budget;
        do {
            for (int i = 0; i < 64; i++) {
                if (waiting()) {
                    return false;
                }
                if (!step()) {
                    return true;
                }
            }
        } while (System.nanoTime() < deadline);
        if (++ticks % REPORT_EVERY_TICKS == 0) {
            ServerPlayer player = player();
            if (player != null) {
                player.displayClientMessage(Component.literal(verb() + ": " + Math.round(progress() * 100) + "%"), true);
            }
        }
        return false;
    }

    protected final ServerPlayer player() {
        return level.getServer().getPlayerList().getPlayer(owner);
    }

    protected final void tell(Component message) {
        ServerPlayer player = player();
        if (player != null) {
            player.sendSystemMessage(message);
        }
    }

    protected final BlockPos at(long packed) {
        return BlockPos.of(packed);
    }

    /**
     * Sets one block. Containers are emptied first so they do not spill their items. Returns the saved data of the
     * block entity that was there, or null if there was none.
     */
    protected final CompoundTag replace(BlockPos pos, BlockState state, int flags) {
        BlockEntity old = level.getBlockEntity(pos);
        CompoundTag saved = old == null ? null : old.saveWithFullMetadata(level.registryAccess());
        Clearable.tryClear(old);
        level.setBlock(pos, state, flags);
        return saved;
    }
}
