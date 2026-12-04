package dev.floatingislands.mc;

import com.mojang.serialization.Codec;
import dev.floatingislands.core.BlockBuffer;
import dev.floatingislands.core.Realm;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The last step of decorating a chunk of the floating continent: no lava in it but the stadium's own (what the
 * continent itself put there, for light). Lava the game's springs and lakes put into the continent's rock, or any other,
 * becomes magma (a source) or air (a flow), so none can ever run down onto the tree's wood.
 */
final class LavaSweep extends Feature<NoneFeatureConfiguration> {
    LavaSweep(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (!WorldIslands.settings().exploreMode || Realms.of(level.getLevel()) != Realm.OVERWORLD) {
            return false;
        }
        int minX = ctx.origin().getX() & ~15, minZ = ctx.origin().getZ() & ~15;
        List<Creation> creations = ContinentSite.creations(minX, minZ);
        if (creations.isEmpty()) {
            return false;
        }
        Set<Long> ours = new HashSet<>();
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (Creation c : creations) {
            Creation.Slice slice = c.slice(minX >> 4, minZ >> 4);
            if (slice == null) {
                continue;
            }
            for (int i = 0; i < slice.blocks().length; i++) {
                long k = slice.blocks()[i];
                int y = c.originY + BlockBuffer.keyY(k);
                lo = Math.min(lo, y);
                hi = Math.max(hi, y);
                if (c.palette[slice.ids()[i]].startsWith("lava")) {
                    ours.add(BlockPos.asLong(c.originX + BlockBuffer.keyX(k), y, c.originZ + BlockBuffer.keyZ(k)));
                }
            }
        }
        if (lo > hi) {
            return false;
        }
        lo = Math.max(level.getMinBuildHeight(), lo - 4);
        hi = Math.min(level.getMaxBuildHeight() - 1, hi + 4);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean changed = false;
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                for (int y = lo; y <= hi; y++) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (state.getFluidState().is(FluidTags.LAVA) && !ours.contains(pos.asLong())) {
                        level.setBlock(pos, state.getFluidState().isSource() ? Blocks.MAGMA_BLOCK.defaultBlockState()
                                : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }
}
