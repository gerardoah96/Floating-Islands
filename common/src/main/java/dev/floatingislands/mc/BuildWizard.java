package dev.floatingislands.mc;

import dev.floatingislands.core.BlockBuffer;
import dev.floatingislands.core.BuildOptions;
import dev.floatingislands.core.BuildResult;
import dev.floatingislands.core.GameStructures;
import dev.floatingislands.core.IslandBuilder;
import dev.floatingislands.core.IslandClass;
import dev.floatingislands.core.IslandPlan;
import dev.floatingislands.core.IslandType;
import dev.floatingislands.core.Limits;
import dev.floatingislands.core.Realm;
import dev.floatingislands.core.Rng;
import dev.floatingislands.core.Terrain;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.HashMap;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The build command's questions, asked one at a time in chat with clickable answers: position, island class, age,
 * size, material variance, island type, then height. Also handles undo and its warning.
 */
final class BuildWizard {
    private final Map<UUID, BuildSession> sessions = new HashMap<>();
    private final JobRunner jobs;

    BuildWizard(JobRunner jobs) {
        this.jobs = jobs;
    }

    void clear() {
        sessions.clear();
    }

    void start(ServerPlayer player) {
        sessions.put(player.getUUID(), new BuildSession());
        ask(player);
    }

    void cancel(ServerPlayer player) {
        sessions.remove(player.getUUID());
        continentAt.remove(player.getUUID());
        player.sendSystemMessage(Chat.note("Build cancelled."));
    }

    // ---- answers -------------------------------------------------------------------------------------------

    void position(ServerPlayer player, BlockPos ground) {
        BuildSession s = session(player);
        if (s != null) {
            s.place(player.serverLevel(), ground.immutable());
            player.sendSystemMessage(Chat.note("Centre set to " + ground.getX() + ", " + ground.getY() + ", " + ground.getZ() + " (ground level)."));
            ask(player);
        }
    }

    void islandClass(ServerPlayer player, String value) {
        BuildSession s = session(player);
        if (s != null && needs(player, s.origin, "the position")) {
            s.islandClass = value.equals("random") ? (s.rng.chance(0.5) ? IslandClass.LARGE : IslandClass.SMALL) : IslandClass.valueOf(value.toUpperCase());
            s.size = null;
            s.type = null;
            s.extraHeight = null;
            player.sendSystemMessage(Chat.note("Island class: " + s.islandClass.name().toLowerCase() + "."));
            ask(player);
        }
    }

    void age(ServerPlayer player, Integer value) {
        BuildSession s = session(player);
        if (s != null && needs(player, s.origin, "the position")) {
            int asked = value == null ? s.rng.range(Limits.AGE_MIN, Limits.AGE_MAX) : value;
            s.age = Limits.clampAge(asked);
            player.sendSystemMessage(Chat.note(asked != s.age ? "Age " + asked + " is outside 0 to 500, using " + s.age + "." : "Age: " + s.age + "."));
            ask(player);
        }
    }

    void size(ServerPlayer player, Integer x, Integer z) {
        BuildSession s = session(player);
        if (s != null && needs(player, s.islandClass, "the island class")) {
            int lo = Limits.sideMin(s.islandClass), hi = Limits.sideMax(s.islandClass);
            int askedX = x == null ? s.rng.range(lo, hi) : x;
            int askedZ = z == null ? (int) Math.round(askedX * s.rng.uniform(0.7, 1.3)) : z;
            s.size(askedX, askedZ);
            s.type = null;
            s.extraHeight = null;
            boolean moved = x != null && (askedX != s.size[0] || askedZ != s.size[1]);
            player.sendSystemMessage(Chat.note((moved ? "That size is outside the limits, using " : "Size: ") + s.size[0] + " by " + s.size[1]
                    + ", " + s.depth + " deep."));
            ask(player);
        }
    }

    void variance(ServerPlayer player, int value) {
        BuildSession s = session(player);
        if (s != null) {
            s.variance = Limits.clamp(value, 0, 100);
            player.sendSystemMessage(Chat.note("Material variance: " + s.variance + "."));
            ask(player);
        }
    }

    void type(ServerPlayer player, String name) {
        BuildSession s = session(player);
        if (s == null || !needs(player, s.size, "the size")) {
            return;
        }
        IslandType t = IslandType.byName(name);
        if (t == null || !t.fits(s.islandClass)) {
            player.sendSystemMessage(Chat.warning("That is not a type for a " + s.islandClass.name().toLowerCase() + " island."));
        } else if (!t.implemented) {
            player.sendSystemMessage(Chat.warning(t.label + " is not built into the mod yet."));
        } else if (!s.fits(t)) {
            player.sendSystemMessage(Chat.warning(t.label + " will not fit under the height limit here."));
        } else {
            s.type = t;
            s.extraHeight = null;
            player.sendSystemMessage(Chat.note("Island type: " + t.label + "."));
        }
        ask(player);
    }

    void height(ServerPlayer player, int value) {
        BuildSession s = session(player);
        if (s != null && needs(player, s.type, "the island type")) {
            s.extraHeight = Limits.clamp(value, 0, s.maxExtraHeight());
            player.sendSystemMessage(Chat.note(value != s.extraHeight ? "That is outside 0 to " + s.maxExtraHeight() + ", using " + s.extraHeight + "."
                    : "Height: " + s.extraHeight + " above the minimum."));
            ask(player);
        }
    }

    // ---- questions -----------------------------------------------------------------------------------------

    /** Asks the first question that has no answer yet, or shows the summary when all are answered. */
    private void ask(ServerPlayer player) {
        BuildSession s = sessions.get(player.getUUID());
        MutableComponent m;
        if (s.origin == null) {
            m = Chat.question("Where is the centre of the build?").append(Chat.button("[Here]", "/fislands here"))
                    .append(Chat.typed("[Type coordinates]", "/fislands at "));
        } else if (s.islandClass == null) {
            m = Chat.question("Island class?").append(Chat.button("[Small]", "/fislands class small"))
                    .append(Chat.button("[Large]", "/fislands class large")).append(Chat.button("[Random]", "/fislands class random"))
                    .append(Chat.button("[Floating continent]", "/fislands continent"));
        } else if (s.age == null) {
            m = Chat.question("Age, 0 (pristine) to 500 (ancient)?").append(Chat.typed("[Type an age]", "/fislands age "))
                    .append(Chat.button("[0]", "/fislands age 0")).append(Chat.button("[250]", "/fislands age 250"))
                    .append(Chat.button("[500]", "/fislands age 500")).append(Chat.button("[Random]", "/fislands age random"));
        } else if (s.size == null) {
            m = Chat.question("Size, X by Z, each " + Limits.sideMin(s.islandClass) + " to " + Limits.sideMax(s.islandClass) + "?")
                    .append(Chat.typed("[Type a size]", "/fislands size ")).append(Chat.button("[Random]", "/fislands size random"));
        } else if (s.variance == null) {
            m = Chat.question("Material variance, 0 (plain) to 100 (very mixed)?").append(Chat.typed("[Type a value]", "/fislands variance "))
                    .append(Chat.button("[0]", "/fislands variance 0")).append(Chat.button("[40]", "/fislands variance 40"))
                    .append(Chat.button("[80]", "/fislands variance 80"));
        } else if (s.type == null) {
            m = types(player, s);
        } else if (s.extraHeight == null) {
            int base = s.origin.getY() + s.minTop();
            m = Chat.question("How many blocks above the minimum height? The lowest island top is Y " + base + ". You can add 0 to "
                    + s.maxExtraHeight() + ".").append(Chat.typed("[Type a number]", "/fislands height ")).append(Chat.button("[0]", "/fislands height 0"));
        } else {
            m = summary(s);
        }
        player.sendSystemMessage(m);
    }

    /** The type question. Types that cannot be fully built here are named with the reason and left out. */
    /**
     * The type question. Every type of the chosen class is listed. The ones that can be built here are buttons; the
     * ones that cannot are shown greyed out, with the reason when you hover over them.
     */
    private MutableComponent types(ServerPlayer player, BuildSession s) {
        MutableComponent m = Chat.question("Island type?");
        boolean blocked = false;
        GameStructureCatalog catalog = GameStructureCatalog.get();
        for (IslandType t : IslandType.forClass(s.islandClass)) {
            String why = null;
            boolean overworldOnly = t == IslandType.LAKE || t == IslandType.FLOATING_VILLAGE || t == IslandType.WHITE_FOREST
                    || t == IslandType.WATERFALL_LAKE;
            if (overworldOnly && Realms.of(s.level) != Realm.OVERWORLD) {
                why = "Overworld only";
            } else if (!WorldIslands.settings().enabled(t)) {
                why = "Switched off in the config (enabledTypes)";
            } else if (t.fromGame() && t != IslandType.FLOATING_VILLAGE && catalog == null) {
                why = "The game's structures have not been read (the server is still starting)";
            } else if (t == IslandType.SHOP && !catalog.hasShops()) {
                why = "No installed mod adds a Pokemon Center or shop building";
            } else if (t == IslandType.END_CITY && !catalog.hasEndCities()) {
                why = "This world has no End cities";
            } else if (!t.implemented) {
                why = "Not in the mod yet";
            } else if (Math.min(s.size[0], s.size[1]) < t.minSide) {
                why = "Needs an island at least " + t.minSide + " across";
            } else if (!s.fits(t)) {
                why = "Will not fit under the height limit here";
            }
            if (why == null) {
                m.append(Chat.button("[" + t.label + "]", "/fislands type " + t.name().toLowerCase()));
            } else {
                m.append(Chat.disabled("[" + t.label + "]", why));
                blocked = true;
            }
        }
        if (blocked) {
            player.sendSystemMessage(Chat.note("Greyed-out types cannot be built here; hover over one to see why."));
        }
        return m;
    }

    private MutableComponent summary(BuildSession s) {
        IslandPlan p = s.plan();
        return Component.literal("Ready: " + p.islandClass().name().toLowerCase() + " island, " + p.type().label + ", " + p.sizeX() + " by "
                        + p.sizeZ() + ", " + p.depth() + " deep, age " + p.age() + ", variance " + s.variance + ", top at Y "
                        + (s.origin.getY() + p.topAboveGround()) + ". ").withStyle(ChatFormatting.GOLD)
                .append(Chat.button("[Build]", "/fislands confirm")).append(Chat.button("[Cancel]", "/fislands cancel"));
    }

    // ---- build and undo ------------------------------------------------------------------------------------

    void confirm(ServerPlayer player) {
        BuildSession s = session(player);
        if (s == null) {
            return;
        }
        if (s.extraHeight == null) {
            ask(player);
            return;
        }
        IslandPlan plan = s.plan();
        BlockPos origin = s.origin;
        WorldTerrain land = new WorldTerrain(s.level, origin);
        Terrain terrain = land;
        String label = plan.islandClass().name().toLowerCase() + " " + plan.type().label.toLowerCase() + " at " + origin.getX() + ", "
                + origin.getY() + ", " + origin.getZ();
        List<StructureStart> extra = new java.util.ArrayList<>();
        String villageLine = null, paint = null;
        boolean flatVillage = false;
        if (plan.type() == IslandType.FLOATING_VILLAGE) {                     // lay the village out, size the island to it, raise it after
            VillageLayout.Choice choice = VillageLayout.plan(s.level, s.level.getChunkSource().getGenerator(), s.level.getChunkSource().randomState(),
                    s.level, origin.getX(), origin.getY(), origin.getZ(), plan.seed(), WorldIslands.settings());
            if (choice == null) {
                player.sendSystemMessage(Chat.warning("This world has no village styles to build a floating village from."));
                return;
            }
            BoundingBox box = choice.start().getBoundingBox();
            int cx = (box.minX() + box.maxX()) / 2, cz = (box.minZ() + box.maxZ()) / 2;
            int[] size = IslandDesigner.grow(IslandClass.LARGE, box.getXSpan() + 28, box.getZSpan() + 28, WorldIslands.settings().grownSizeMax);
            int groundY = choice.flat() ? origin.getY() : land.height(cx - origin.getX(), cz - origin.getZ()) + origin.getY();
            BlockPos centre = new BlockPos(cx, groundY, cz);
            int depth = IslandPlan.rollDepth(IslandClass.LARGE, size[0], size[1], new Rng(s.seed).fork("depth"));
            int top = Math.min(Limits.minTop(IslandClass.LARGE, depth) + s.extraHeight, Realms.ceilingY(s.level) - centre.getY() - 32);
            plan = new IslandPlan(IslandClass.LARGE, IslandType.FLOATING_VILLAGE, plan.age(), size[0], size[1], depth, plan.variance(), top,
                    plan.seed(), plan.realm());
            int rise = top + (choice.flat() ? origin.getY() : groundY) - groundY + (choice.flat() ? 0 : 0);
            List<net.minecraft.world.level.levelgen.structure.StructurePiece> pieces = new java.util.ArrayList<>(choice.start().getPieces());
            for (var piece : pieces) {
                piece.move(0, rise, 0);                                     // up onto the island with its land
            }
            extra.add(new StructureStart(choice.start().getStructure(), choice.start().getChunkPos(), 0,
                    new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(pieces)));
            terrain = land.centredOn(centre);
            origin = centre;
            flatVillage = choice.flat();
            paint = choice.paint();
            villageLine = "Village style: " + choice.style() + (choice.flat() ? " (laid out on flat land: the land here was too rough)"
                    : " (on the land it was torn from)");
        }
        Realm realm = Realms.of(s.level);
        IslandDesigner.Land world = new IslandDesigner.Land(s.level, s.level.getChunkSource().getGenerator(), s.level.getChunkSource().randomState(),
                s.level, realm);
        BuildOptions options = IslandDesigner.options(world, origin.getX(), origin.getZ(), realm, WorldIslands.settings());
        options.flatVillage = flatVillage;
        if (plan.type().fromGame() && plan.type() != IslandType.FLOATING_VILLAGE) {   // a game structure: plan it, then size the island to it
            if (!(options.structures instanceof GameStructureCatalog.Session session)) {
                player.sendSystemMessage(Chat.warning("The game's structures are not available yet. Try again in a moment."));
                return;
            }
            boolean large = plan.islandClass() == IslandClass.LARGE;
            int ceiling = Realms.ceilingY(s.level) - origin.getY();
            GameStructures.Kind kind = plan.type() == IslandType.SHOP ? GameStructures.Kind.SHOP
                    : plan.type() == IslandType.END_CITY ? GameStructures.Kind.END_CITY : GameStructures.Kind.SURFACE;
            GameStructures.Footprint f = session.plan(kind, realm, 0, 0, large ? WorldIslands.settings().grownSizeMax - 16 : 71,
                    ceiling - plan.minTop() - 4, plan.seed());
            if (f == null) {
                player.sendSystemMessage(Chat.warning("No structure of that kind suits this spot (its biome, or the room under the height limit)."));
                return;
            }
            int[] size = IslandDesigner.grow(plan.islandClass(), Math.max(plan.sizeX(), f.sizeX() + (large ? 16 : 6)),
                    Math.max(plan.sizeZ(), f.sizeZ() + (large ? 16 : 6)), large ? WorldIslands.settings().grownSizeMax : 77);
            int depth = Math.max(plan.depth(), IslandPlan.rollDepth(plan.islandClass(), size[0], size[1], new Rng(plan.seed()).fork("depth")));
            int top = Math.min(Math.max(plan.topAboveGround(), Limits.minTop(plan.islandClass(), depth)), ceiling - f.height() - 4);
            plan = new IslandPlan(plan.islandClass(), plan.type(), plan.age(), size[0], size[1], depth, plan.variance(), top, plan.seed(), plan.realm());
            options.hostStructure = f.token();
            options.hostLifted = large;
        }
        BuildResult result = IslandBuilder.build(plan, terrain, Realms.ceilingY(s.level) - origin.getY() - 2, options);
        if (Compat.claimedByOthers(s.level, chunks(result, origin), player.getUUID())) {
            player.sendSystemMessage(Chat.warning("Part of this build would land on land claimed by another team. Pick another spot."));
            return;
        }
        List<StructureStart> structures = new java.util.ArrayList<>(extra);
        if (options.structures instanceof GameStructureCatalog.Session session) {
            structures.addAll(session.realize(result.placements(), origin.getX(), origin.getY(), origin.getZ()));
        }
        if (villageLine != null) {
            result.summary().add(1, villageLine);
        }
        if (paint != null) {                                                // its island is the biome its Cobblemon style belongs in
            result.biomes().add(new dev.floatingislands.core.BiomeArea(paint, 0, 0, Math.max(plan.sizeX(), plan.sizeZ()) / 2 + 10,
                    plan.topAboveGround() - plan.depth() - 4, plan.topAboveGround() + 70));
            result.summary().add(1, "Its island is " + paint + ", where its village style belongs");
        }
        result.summary().forEach(line -> player.sendSystemMessage(Chat.note(line)));
        Snapshot record = new Snapshot(player.getUUID(), s.level.dimension(), label);
        int place = jobs.start(new BuildJob(s.level, player.getUUID(), origin, result, record, structures));
        sessions.remove(player.getUUID());
        player.sendSystemMessage(Chat.note("Building " + result.blocks().size() + " blocks. This takes a little while; progress shows above the hotbar."
                + (place > 0 ? " It is number " + place + " in the queue." : "")));
    }

    /** Shows the warning, or with confirmed set, starts the undo. */
    void undo(ServerPlayer player, boolean confirmed) {
        Snapshot snapshot = jobs.latest(player.getUUID());
        if (snapshot == null) {
            snapshot = ContinentJob.saved(player.getServer().overworld());  // a continent's copies stay on disk, even over a restart
        }
        if (snapshot != null && snapshot.parts != null) {
            undoContinent(player, snapshot, confirmed);
            return;
        }
        if (snapshot == null) {
            player.sendSystemMessage(Chat.warning("Nothing to undo. Undo only works on your most recent creation, and only until the server restarts."));
            return;
        }
        ServerLevel level = player.getServer().getLevel(snapshot.dimension);
        if (level == null) {
            player.sendSystemMessage(Chat.warning("The world that creation was built in is not loaded."));
            return;
        }
        if (!confirmed) {
            int changed = UndoJob.changedSince(level, snapshot);
            player.sendSystemMessage(Chat.warning("Warning: undo only removes the most recent creation (" + snapshot.label
                    + "). It removes the building and fills the holes it made."));
            if (changed > 0) {
                player.sendSystemMessage(Chat.warning("About " + changed + " of its blocks were changed since it was built. Those changes will be lost."));
            }
            player.sendSystemMessage(Chat.button("[Undo it]", "/fislands undo confirm").append(Chat.button("[Keep it]", "/fislands undo keep")));
            return;
        }
        java.util.Set<net.minecraft.world.level.ChunkPos> touched = new java.util.HashSet<>();
        for (int i = 0; i < snapshot.size(); i++) {
            touched.add(new net.minecraft.world.level.ChunkPos(BlockPos.of(snapshot.pos(i))));
        }
        if (Compat.claimedByOthers(level, touched, player.getUUID())) {
            player.sendSystemMessage(Chat.warning("Part of that creation is now on land claimed by another team, so it cannot be undone."));
            return;
        }
        jobs.forget(snapshot);
        int place = jobs.start(new UndoJob(level, snapshot));
        player.sendSystemMessage(Chat.note("Undoing " + snapshot.size() + " blocks." + (place > 0 ? " It is number " + place + " in the queue." : "")));
    }

    // ---- the floating continent ----------------------------------------------------------------------------

    private final Map<UUID, BlockPos> continentAt = new HashMap<>();

    /** Asks whether to build the floating continent centred where the player stands. */
    void continent(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (Realms.of(level) != Realm.OVERWORLD) {
            player.sendSystemMessage(Chat.warning("The floating continent is overworld only."));
            return;
        }
        BuildSession session = sessions.remove(player.getUUID());          // from the build questions: their position
        BlockPos at = session != null && session.origin != null ? session.origin : player.blockPosition();
        continentAt.put(player.getUUID(), at);
        player.sendSystemMessage(Chat.note("The floating continent: a world tree island about 660 across with two rings of large islands round it "
                + "and small islands outside them, joined by walkable roots, up to the height limit. It is about 1,800 blocks across and over "
                + "20 million blocks, so it takes a long while to build (much longer where the land is not generated yet). Undo copies are "
                + "saved to disk as it goes."));
        player.sendSystemMessage(Component.literal("Build it centred on " + at.getX() + ", " + at.getZ() + "? ").withStyle(ChatFormatting.GOLD)
                .append(Chat.button("[Build]", "/fislands continent confirm")).append(Chat.button("[Cancel]", "/fislands cancel")));
    }

    void continentConfirm(ServerPlayer player) {
        BlockPos at = continentAt.remove(player.getUUID());
        if (at == null) {
            player.sendSystemMessage(Chat.warning("Run /fislands continent first, where the centre should be."));
            return;
        }
        ServerLevel level = player.serverLevel();
        int floor = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, at.getX(), at.getZ());
        int surface = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ());
        int sea = level.getSeaLevel();
        int limitTop = level.getMaxBuildHeight() - 1 - floor;
        int clearance = Math.max(dev.floatingislands.core.Continent.CLEARANCE, Math.max(sea, surface) - floor + 25);
        clearance = Math.min(clearance, limitTop - dev.floatingislands.core.Continent.LEAST_TREE - dev.floatingislands.core.Continent.CENTRE_DEPTH);
        if (clearance < 20) {
            player.sendSystemMessage(Chat.warning("There is not enough room under the height limit here for the floating continent."));
            return;
        }
        BlockPos origin = new BlockPos(at.getX(), floor, at.getZ());
        String label = "floating continent at " + origin.getX() + ", " + origin.getZ();
        ContinentJob.Progress progress = ContinentJob.progress(new Rng(System.nanoTime()).nextLong(), limitTop, clearance, origin, label, level,
                player.getUUID(), true, false);
        GameStructureCatalog.Session session = ContinentSite.session(level, origin.getX(), origin.getZ());
        dev.floatingislands.core.Continent continent = ContinentJob.layout(level, progress, session);
        java.util.Set<net.minecraft.world.level.ChunkPos> chunks = new java.util.HashSet<>();
        int r = continent.reach();
        for (int cx = (origin.getX() - r) >> 4; cx <= (origin.getX() + r) >> 4; cx++) {
            for (int cz = (origin.getZ() - r) >> 4; cz <= (origin.getZ() + r) >> 4; cz++) {
                chunks.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            }
        }
        if (Compat.claimedByOthers(level, chunks, player.getUUID())) {
            player.sendSystemMessage(Chat.warning("Part of the continent would land on land claimed by another team. Pick another spot."));
            return;
        }
        continent.summary().forEach(line -> player.sendSystemMessage(Chat.note(line)));
        int place = jobs.start(new ContinentJob(level, player.getUUID(), origin, continent, progress, session, null));
        player.sendSystemMessage(Chat.note("Building the floating continent in " + continent.pieces().size() + " pieces; progress shows above the hotbar."
                + (place > 0 ? " It is number " + place + " in the queue." : "")));
    }

    /** Where the world's own floating continent is. */
    static Component continentWhere() {
        ContinentSite.Site site = ContinentSite.site();
        if (site == null) {
            return Chat.note("This world has no floating continent (it is switched off in the config, or the server has not started yet).");
        }
        return Chat.note("The floating continent is centred on " + site.x + ", " + site.z + (site.ocean ? ", over the ocean." : ", over flat land.")
                + (WorldIslands.settings().exploreMode ? " It appears as that land is first explored."
                : site.built ? " Pregen has built it." : " Pregen builds it first when it runs."));
    }

    /** Undoes the most recent floating continent, even when other builds came after it (its copies are on disk). */
    void continentUndo(ServerPlayer player, boolean confirmed) {
        Snapshot record = jobs.latest(player.getUUID());
        if (record == null || record.parts == null) {
            record = ContinentJob.saved(player.getServer().overworld());
        }
        if (record == null || record.parts == null || record.parts.isEmpty()) {
            player.sendSystemMessage(Chat.warning("No floating continent built with the build command has undo copies saved."));
            return;
        }
        undoContinent(player, record, confirmed);
    }

    private void undoContinent(ServerPlayer player, Snapshot record, boolean confirmed) {
        ServerLevel level = player.getServer().getLevel(record.dimension);
        if (level == null) {
            player.sendSystemMessage(Chat.warning("The world that creation was built in is not loaded."));
            return;
        }
        if (!confirmed) {
            player.sendSystemMessage(Chat.warning("Warning: undo removes the most recent floating continent (" + record.label + "), piece by piece, "
                    + "and puts back what was there. Anything built on it since is lost."));
            player.sendSystemMessage(Chat.button("[Undo it]", "/fislands continent undo confirm").append(Chat.button("[Keep it]", "/fislands undo keep")));
            return;
        }
        jobs.forget(record);
        int place = jobs.start(new ContinentUndoJob(level, record));
        player.sendSystemMessage(Chat.note("Undoing the floating continent (" + record.parts.size() + " pieces)." + (place > 0 ? " It is number " + place
                + " in the queue." : "")));
    }

    // ---- helpers -------------------------------------------------------------------------------------------

    /** Every chunk a build reaches into: the rectangle round all its blocks, holes and carried land. */
    static java.util.Set<net.minecraft.world.level.ChunkPos> chunks(BuildResult result, BlockPos origin) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (long key : result.blocks().sortedKeys()) {
            int x = BlockBuffer.keyX(key), z = BlockBuffer.keyZ(key);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        java.util.Set<net.minecraft.world.level.ChunkPos> out = new java.util.HashSet<>();
        if (minX > maxX) {
            return out;
        }
        for (int cx = (origin.getX() + minX) >> 4; cx <= (origin.getX() + maxX) >> 4; cx++) {
            for (int cz = (origin.getZ() + minZ) >> 4; cz <= (origin.getZ() + maxZ) >> 4; cz++) {
                out.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            }
        }
        return out;
    }

    private BuildSession session(ServerPlayer player) {
        BuildSession s = sessions.get(player.getUUID());
        if (s == null) {
            player.sendSystemMessage(Chat.warning("No build in progress. ").append(Chat.button("[Start one]", "/fislands build")));
        }
        return s;
    }

    private boolean needs(ServerPlayer player, Object answered, String what) {
        if (answered == null) {
            player.sendSystemMessage(Chat.warning("Answer " + what + " first."));
            ask(player);
        }
        return answered != null;
    }
}
