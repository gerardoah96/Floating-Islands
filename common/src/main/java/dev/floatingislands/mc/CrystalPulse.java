package dev.floatingislands.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The slow breathing glow round the red crystal under the continent's world tree: the invisible light blocks round its
 * middle are found once (a few layers a tick, the first time a player is near), then all set to one level that follows a
 * minute-long cycle: 10 seconds at 15, down one level at a time to 3 over 20 seconds, 10 seconds at 3, back up over 20
 * seconds. Only while a player is within 128 blocks and the crystal's chunks are loaded; nothing at all otherwise. With
 * crystalPulse false in the config they stay at 15 (as generated).
 */
final class CrystalPulse {
    private static final int CYCLE = 1200, HOLD = 200, FADE = 400, HIGH = 15, LOW = 3, NEAR = 128, ACROSS = 24, LAYERS_PER_TICK = 16;

    private static List<BlockPos> lights;
    private static int scanY = Integer.MIN_VALUE, retry;
    private static int lastPhase = -1;
    private static boolean litForGood;

    private CrystalPulse() {
    }

    static void serverStopped() {
        lights = null;
        scanY = Integer.MIN_VALUE;
        retry = 0;
        lastPhase = -1;
        litForGood = false;
    }

    static void tick(MinecraftServer server) {
        ContinentSite.Site site = ContinentSite.site();
        ServerLevel level = server.overworld();
        if (site == null || level == null || litForGood || server.getTickCount() % 5 != 0 && lights != null) {
            return;
        }
        if (!playerNear(level, site) || !loaded(level, site)) {
            return;
        }
        if (lights == null) {
            scan(level, site);
            return;
        }
        if (lights.isEmpty()) {
            if (++retry > 120) {                                            // not built yet (or no crystal): look again later
                retry = 0;
                lights = null;
            }
            return;
        }
        if (!WorldIslands.settings().crystalPulse) {
            for (BlockPos p : lights) {
                set(level, p, HIGH);
            }
            litForGood = true;
            return;
        }
        int t = (int) (level.getGameTime() % CYCLE), brightness;
        if (t < HOLD) {
            brightness = HIGH;
        } else if (t < HOLD + FADE) {
            brightness = HIGH - Math.round((HIGH - LOW) * (t - HOLD) / (float) FADE);
        } else if (t < 2 * HOLD + FADE) {
            brightness = LOW;
        } else {
            brightness = LOW + Math.round((HIGH - LOW) * (t - 2 * HOLD - FADE) / (float) FADE);
        }
        if (brightness == lastPhase) {
            return;
        }
        lastPhase = brightness;
        for (BlockPos p : lights) {
            set(level, p, brightness);
        }
    }

    /** A few layers of the column round the centre each tick, top down, collecting the lights. */
    private static void scan(ServerLevel level, ContinentSite.Site site) {
        if (scanY == Integer.MIN_VALUE) {
            scanY = Math.min(level.getMaxBuildHeight() - 1, site.ground + site.limitTop);
            found = new ArrayList<>();
        }
        int stop = Math.max(level.getMinBuildHeight(), scanY - LAYERS_PER_TICK);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = scanY; y > stop; y--) {
            for (int x = -ACROSS; x <= ACROSS; x++) {
                for (int z = -ACROSS; z <= ACROSS; z++) {
                    if (level.getBlockState(m.set(site.x + x, y, site.z + z)).is(Blocks.LIGHT)) {
                        found.add(m.immutable());
                    }
                }
            }
        }
        scanY = stop;
        if (stop <= Math.max(level.getMinBuildHeight(), site.ground - 64)) {
            lights = found;
            found = null;
            scanY = Integer.MIN_VALUE;
            lastPhase = -1;
            if (!lights.isEmpty()) {
                FloatingIslandsMod.LOG.info("Floating Islands: the continent's crystal has {} glowing lights", lights.size());
            }
        }
    }

    private static List<BlockPos> found;

    private static void set(ServerLevel level, BlockPos p, int brightness) {
        if (!level.isLoaded(p)) {
            return;
        }
        BlockState s = level.getBlockState(p);
        if (s.is(Blocks.LIGHT) && s.getValue(LightBlock.LEVEL) != brightness) {
            level.setBlock(p, s.setValue(LightBlock.LEVEL, brightness), 2);
        }
    }

    private static boolean playerNear(ServerLevel level, ContinentSite.Site site) {
        for (ServerPlayer pl : level.players()) {
            double dx = pl.getX() - site.x, dz = pl.getZ() - site.z;
            if (dx * dx + dz * dz < (double) NEAR * NEAR) {
                return true;
            }
        }
        return false;
    }

    private static boolean loaded(ServerLevel level, ContinentSite.Site site) {
        for (int x = -ACROSS; x <= ACROSS; x += 16) {
            for (int z = -ACROSS; z <= ACROSS; z += 16) {
                if (!level.hasChunkAt(new BlockPos(site.x + x, site.ground, site.z + z))) {
                    return false;
                }
            }
        }
        return level.hasChunkAt(new BlockPos(site.x + ACROSS, site.ground, site.z + ACROSS));
    }
}
