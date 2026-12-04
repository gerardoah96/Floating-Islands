package dev.floatingislands.mc;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Optional support for other mods, found when the mod starts. Nothing here is required: without these mods every
 * check simply passes. Other mods are reached by reflection, so their jars are never needed to build or run this one.
 *
 * - FTB Chunks: the build, undo and pregen commands leave land claimed by someone else alone.
 * - Lootr: needs nothing from us beyond chests having loot tables, which they always get when lootTables is on; Lootr
 *   then gives every player their own loot from them.
 * - Cobblemon: noted for the log (its blocks are used by name, with vanilla blocks to fall back on).
 */
final class Compat {
    static boolean ftbChunks, lootr, cobblemon;
    private static Method api, manager, getChunk, teamData, isMember, getTeam, getMembers;
    private static java.lang.reflect.Constructor<?> chunkDimPos;
    private static boolean warned;

    private Compat() {
    }

    static void detect(Predicate<String> loaded) {
        ftbChunks = loaded.test("ftbchunks");
        lootr = loaded.test("lootr");
        cobblemon = loaded.test("cobblemon");
        dev.floatingislands.core.Mods.cobblemon = cobblemon;
        if (ftbChunks) {
            try {
                Class<?> apiClass = Class.forName("dev.ftb.mods.ftbchunks.api.FTBChunksAPI");
                api = apiClass.getMethod("api");
                manager = method(api.invoke(null), "dev.ftb.mods.ftbchunks.api.FTBChunksAPI$API", "getManager");
                Class<?> pos = Class.forName("dev.ftb.mods.ftblibrary.math.ChunkDimPos");
                chunkDimPos = pos.getConstructor(net.minecraft.resources.ResourceKey.class, int.class, int.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                FloatingIslandsMod.LOG.warn("FTB Chunks is installed but its claims could not be read ({}); commands will not check claims", e.toString());
                ftbChunks = false;
            }
        }
        FloatingIslandsMod.LOG.info("Floating Islands optional support: FTB Chunks {}, Lootr {}, Cobblemon {}", on(ftbChunks), on(lootr), on(cobblemon));
    }

    private static String on(boolean b) {
        return b ? "found" : "not installed";
    }

    /**
     * True if any of these chunks is claimed by a team the player is not in (or, with no player, by anyone). Unknown
     * answers count as not claimed, with one warning in the log.
     */
    static boolean claimedByOthers(ServerLevel level, Collection<ChunkPos> chunks, UUID player) {
        if (!ftbChunks) {
            return false;
        }
        try {
            Object mgr = manager.invoke(api.invoke(null));
            if (getChunk == null) {
                getChunk = method(mgr, "dev.ftb.mods.ftbchunks.api.ClaimedChunkManager", "getChunk", chunkDimPos.getDeclaringClass());
            }
            for (ChunkPos c : chunks) {
                Object claimed = getChunk.invoke(mgr, chunkDimPos.newInstance(level.dimension(), c.x, c.z));
                if (claimed != null && (player == null || !member(claimed, player))) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                FloatingIslandsMod.LOG.warn("Could not check FTB Chunks claims: {}", e.toString());
            }
        }
        return false;
    }

    /** A public method, looked up on the API interface if there is one (its classes may be hidden), else on the object itself. */
    private static Method method(Object on, String apiInterface, String name, Class<?>... args) throws NoSuchMethodException {
        try {
            return Class.forName(apiInterface).getMethod(name, args);
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            Method m = on.getClass().getMethod(name, args);
            m.setAccessible(true);
            return m;
        }
    }

    /** True if the player belongs to the team that claimed the chunk. */
    private static boolean member(Object claimed, UUID player) throws ReflectiveOperationException {
        if (teamData == null) {
            teamData = method(claimed, "dev.ftb.mods.ftbchunks.api.ClaimedChunk", "getTeamData");
        }
        Object data = teamData.invoke(claimed);
        try {
            if (isMember == null) {
                isMember = method(data, "dev.ftb.mods.ftbchunks.api.ChunkTeamData", "isTeamMember", UUID.class);
            }
            return (Boolean) isMember.invoke(data, player);
        } catch (NoSuchMethodException e) {
            if (getTeam == null) {
                getTeam = method(data, "dev.ftb.mods.ftbchunks.api.ChunkTeamData", "getTeam");
            }
            Object team = getTeam.invoke(data);
            if (getMembers == null) {
                getMembers = method(team, "dev.ftb.mods.ftbteams.api.Team", "getMembers");
            }
            Object members = getMembers.invoke(team);
            return members instanceof Collection<?> c && c.contains(player);
        }
    }
}
