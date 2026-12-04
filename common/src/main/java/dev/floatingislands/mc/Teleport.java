package dev.floatingislands.mc;

import dev.floatingislands.core.IslandType;
import dev.floatingislands.core.Realm;
import dev.floatingislands.core.WorldPlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * /fislands tp: quick ways to get somewhere for testing. "arena" lands on the continent's battle court, "continent" in
 * its root hall (the latest one built with the build command, else this world's own continent); an island kind
 * ("world_tree", "keep", "cottage"...) at the nearest island of that kind the world plans, which is built as you arrive.
 */
final class Teleport {
    private static final int SEARCH = 10_000;

    private Teleport() {
    }

    /** The places the command knows: the continent, its arena, and each kind of island that can be made. */
    static List<String> places() {
        List<String> out = new ArrayList<>(List.of("arena", "continent"));
        for (IslandType t : IslandType.values()) {
            if (t.implemented && t != IslandType.BLANK) {
                out.add(t.name().toLowerCase(Locale.ROOT));
            }
        }
        return out;
    }

    static void go(ServerPlayer player, String where) {
        String w = where.toLowerCase(Locale.ROOT);
        if (w.equals("arena") || w.equals("continent")) {
            continent(player, w.equals("arena"));
            return;
        }
        IslandType type;
        try {
            type = IslandType.valueOf(w.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            player.sendSystemMessage(Chat.warning("No place called '" + where + "'. Try one of: " + String.join(", ", places())));
            return;
        }
        island(player, type);
    }

    /** The continent: its centre and root hall floor, from the latest build-command continent, else the world's own. */
    private static void continent(ServerPlayer player, boolean arena) {
        ServerLevel level = player.serverLevel();
        int x, hall, z;
        Object[] last = ContinentJob.lastBuilt(player.getServer());
        ContinentSite.Site site = ContinentSite.site();
        if (last != null) {
            int[] at = (int[]) last[0];
            ServerLevel there = levelNamed(player, (String) last[1]);
            if (there != null) {
                level = there;
            }
            x = at[0];
            hall = at[1];
            z = at[2];
        } else if (site != null && ContinentSite.continent() != null) {
            level = player.getServer().overworld();
            x = site.x;
            hall = site.ground + ContinentSite.continent().islands().get(0).floor();
            z = site.z;
        } else {
            player.sendSystemMessage(Chat.warning("There is no floating continent in this world yet."));
            return;
        }
        if (!arena) {
            hall(player, level, x, hall, z);
            player.sendSystemMessage(Chat.note("The root hall of the floating continent."));
            return;
        }
        level.getChunk(x >> 4, z >> 4);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = hall - 10; y > level.getMinBuildHeight(); y--) {         // the arena's court, below the hall
            at.set(x + 5, y, z + 10);
            if (BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()).getPath().equals("light_blue_concrete")) {
                player.teleportTo(level, x + 5.5, y + 1, z + 10.5, 0, 0);
                player.sendSystemMessage(Chat.note("The arena under the floating continent."));
                return;
            }
        }
        player.sendSystemMessage(Chat.warning("The continent's arena is not there (it is built with Cobblemon installed, once the "
                + "continent is). Taking you to the root hall."));
        hall(player, level, x, hall, z);
    }

    /** Onto the root hall's floor, on a clear spot (not in a building), facing the trunk. */
    private static void hall(ServerPlayer player, ServerLevel level, int x, int hall, int z) {
        for (int r = 100; r >= 50; r -= 10) {
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8;
                int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r);
                level.getChunk(px >> 4, pz >> 4);
                if (!level.getBlockState(new BlockPos(px, hall, pz)).isAir() && level.getBlockState(new BlockPos(px, hall + 1, pz)).isAir()
                        && level.getBlockState(new BlockPos(px, hall + 2, pz)).isAir()) {
                    float yaw = (float) Math.toDegrees(Math.atan2(-(x - px), z - pz));
                    player.teleportTo(level, px + 0.5, hall + 1, pz + 0.5, yaw, 0);
                    return;
                }
            }
        }
        player.teleportTo(level, x + 0.5, hall + 1, z + 100.5, 180, 0);
    }

    private static ServerLevel levelNamed(ServerPlayer player, String dimension) {
        for (ServerLevel l : player.getServer().getAllLevels()) {
            if (l.dimension().location().toString().equals(dimension)) {
                return l;
            }
        }
        return null;
    }

    /**
     * The nearest island of a kind that this world plans and has built, searched in growing squares: each site, nearest
     * first, is loaded (made now if it is not yet) and looked over for the island floating there; the player lands on
     * its highest block near the middle. A site with no island (one the continent crowds out, or one the island maker
     * turned down) is passed over, up to ten.
     */
    private static void island(ServerPlayer player, IslandType type) {
        ServerLevel level = player.serverLevel();
        Realm realm = Realms.of(level);
        WorldPlanner planner = WorldIslands.planner(level.getSeed(), realm);
        int px = player.getBlockX(), pz = player.getBlockZ();
        List<WorldPlanner.Site> found = new ArrayList<>();
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (int r = 1000; r <= SEARCH && found.size() < 10; r += 1000) {
            for (WorldPlanner.Site s : planner.sitesNear(px - r, pz - r, px + r, pz + r)) {
                if (s.type() == type && ids.add(s.id()) && !(realm == Realm.OVERWORLD && ContinentSite.crowds(s.x(), s.z()))) {
                    found.add(s);
                }
            }
        }
        if (found.isEmpty()) {
            player.sendSystemMessage(Chat.warning("No " + type.label + " within " + SEARCH + " blocks (it may be switched off or rare in the config)."));
            return;
        }
        found.sort(java.util.Comparator.comparingDouble(s -> Math.hypot(s.x() - px, s.z() - pz)));
        int tried = 0;
        for (WorldPlanner.Site s : found) {
            if (tried++ >= 10) {
                break;
            }
            BlockPos top = islandTop(level, s);
            if (top != null) {
                player.teleportTo(level, top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5, player.getYRot(), 0);
                player.sendSystemMessage(Chat.note(type.label + ", " + (int) Math.hypot(s.x() - px, s.z() - pz) + " blocks from where you were, at "
                        + s.x() + ", " + s.z() + "."));
                return;
            }
        }
        player.sendSystemMessage(Chat.warning("The nearest " + Math.min(tried, found.size()) + " planned " + type.label
                + " sites have no island built there."));
    }

    /**
     * The highest block of the island floating at a site, near its middle: a column whose top block has open air
     * under it somewhere above the land's own surface. Null when nothing floats there.
     */
    private static BlockPos islandTop(ServerLevel level, WorldPlanner.Site s) {
        int reach = Math.max(4, Math.min(s.sizeX(), s.sizeZ()) / 3);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int dx = -reach; dx <= reach; dx += 2) {
            for (int dz = -reach; dz <= reach; dz += 2) {
                int x = s.x() + dx, z = s.z() + dz;
                level.getChunk(x >> 4, z >> 4);                             // made now if it is not yet
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                int land = level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level,
                        level.getChunkSource().randomState());
                if (top <= land + 6) {
                    continue;                                               // only the ground here
                }
                boolean floats = false;                                     // open air somewhere under it, above the land
                for (int y = top - 1; y > land; y--) {
                    if (level.getBlockState(new BlockPos(x, y, z)).isAir()) {
                        floats = true;
                        break;
                    }
                }
                double d = Math.hypot(dx, dz);
                if (floats && level.getBlockState(new BlockPos(x, top + 1, z)).isAir() && level.getBlockState(new BlockPos(x, top + 2, z)).isAir()
                        && d < bestD) {
                    best = new BlockPos(x, top, z);
                    bestD = d;
                }
            }
        }
        return best;
    }
}
