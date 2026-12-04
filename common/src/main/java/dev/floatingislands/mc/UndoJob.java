package dev.floatingislands.mc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Undoes the most recent creation: removes everything it built and fills every hole it made, by putting back the
 * saved original blocks in reverse order. Then it sweeps: loose blocks (gravel, sand...) left hanging in the sky where
 * the island was are removed (they fell inside the island during or after the build, to places it never recorded), and
 * loose blocks put back on the ground with air under them are told to fall, as they would normally. Villagers the build
 * added are removed too.
 */
final class UndoJob extends WorldJob {
    private final Snapshot snapshot;
    private int next, swept = -1;
    private it.unimi.dsi.fastutil.longs.LongOpenHashSet recorded;

    UndoJob(ServerLevel level, Snapshot snapshot) {
        super(level, snapshot.owner);
        this.snapshot = snapshot;
        this.next = snapshot.size() - 1;
    }

    @Override
    protected boolean step() {
        if (next < 0) {
            return sweep();
        }
        long packed = snapshot.pos(next);
        BlockPos pos = at(packed);
        replace(pos, snapshot.before(next), QUIET);
        CompoundTag saved = snapshot.blockEntity(packed);
        if (saved != null) {
            BlockEntity restored = level.getBlockEntity(pos);
            if (restored != null) {
                restored.loadWithComponents(saved, level.registryAccess());
                restored.setChanged();
            }
        }
        next--;
        return true;
    }

    /** One cell of the sweep after everything is back. Returns false when the sweep is done. */
    private boolean sweep() {
        if (swept < 0) {
            recorded = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(snapshot.size());
            for (int i = 0; i < snapshot.size(); i++) {
                recorded.add(snapshot.pos(i));
            }
            swept = 0;
        }
        if (swept >= snapshot.size()) {
            return false;
        }
        int i = swept++;
        BlockPos pos = at(snapshot.pos(i));
        BlockState was = snapshot.before(i);
        if (was.isAir()) {                                                   // sky again: clear loose blocks stranded above it
            java.util.List<BlockPos> stack = new java.util.ArrayList<>();
            BlockPos up = pos.above();
            while (up.getY() < level.getMaxBuildHeight() && !recorded.contains(up.asLong()) && level.getBlockState(up).getBlock() instanceof FallingBlock) {
                stack.add(up);
                up = up.above();
            }
            if (!stack.isEmpty() && level.canSeeSky(up)) {                   // open sky above: stranded, not a cave's natural roof
                stack.forEach(p -> level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), QUIET));
            }
        } else if (was.getBlock() instanceof FallingBlock && level.getBlockState(pos.below()).isAir()) {
            level.scheduleTick(pos, was.getBlock(), 2);                     // put back over air: let it fall as it normally would
        }
        return true;
    }

    /** How many blocks no longer hold what the build put there, so the player can be warned before undoing. */
    static int changedSince(ServerLevel level, Snapshot snapshot) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int changed = 0;
        for (int i = 0; i < snapshot.size(); i++) {
            if (level.getBlockState(pos.set(snapshot.pos(i))) != snapshot.after(i)) {
                changed++;
            }
        }
        return changed;
    }

    @Override
    protected double progress() {
        double total = 2.0 * Math.max(1, snapshot.size());
        return (snapshot.size() - 1 - next + Math.max(0, swept)) / total;
    }

    @Override
    protected String verb() {
        return "Undoing";
    }

    @Override
    protected void finished(JobRunner runner) {
        BiomePainter.restore(level, snapshot.biomes());                     // the ground gets its own biome back
        for (java.util.UUID id : snapshot.entities()) {                     // villagers the build added
            net.minecraft.world.entity.Entity e = level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }
        runner.forget(snapshot);
        tell(Component.literal("Undone: " + snapshot.label + ". The land is back as it was.").withStyle(ChatFormatting.GREEN));
    }
}
