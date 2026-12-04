package dev.floatingislands.mc;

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
import dev.floatingislands.core.SpawnSettings;
import dev.floatingislands.core.WorldPlanner;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/**
 * Turns a planned site into a finished design: checks the land is fit for an island, picks its height, lays out any
 * village or game structure on it and sizes the island to hold it, then builds the blocks. The same rules serve world
 * generation (as chunks first generate) and /fislands pregen (on a world that already exists); both read the land from
 * the terrain noise, so the heavy work can run off the server's main thread.
 */
final class IslandDesigner {
    private static final int SAMPLE = 4, END_SAFE_RADIUS = 1100, VILLAGE_MARGIN = 28;

    /** The world being built in: its level, generator and noise, and which kind of world it is. */
    record Land(ServerLevel level, ChunkGenerator generator, RandomState random, LevelHeightAccessor heights, Realm realm) {
    }

    /** A finished island: its blocks, where they go, and the game structures (villages included) to place on it. */
    record Result(BuildResult build, int x, int ground, int z, List<StructureStart> structures) {
    }

    private IslandDesigner() {
    }

    /** Designs and builds the island for a site, or returns null if the land there cannot hold one. */
    static Result design(WorldPlanner.Site site, Land land, SpawnSettings settings) {
        int ground = NoiseTerrain.groundY(land.generator(), land.heights(), land.random(), land.realm(), site.x(), site.z());
        if (land.realm() == Realm.OVERWORLD && settings.skipOverOcean && ground < land.generator().getSeaLevel() - 2) {
            return null;                                                    // no islands torn out of the sea floor
        }
        if (land.realm() == Realm.END && (ground < land.heights().getMinBuildHeight() + 10 || Math.hypot(site.x(), site.z()) < END_SAFE_RADIUS)) {
            return null;                                                    // not over the void, and not on the dragon's island
        }
        IslandType type = settings.enabled(site.type()) ? site.type() : IslandType.BLANK;
        int relief = type == IslandType.FLOATING_VILLAGE ? settings.villageMaxGroundRelief : settings.maxGroundRelief;
        if (relief(land, site) > relief) {
            return null;                                                    // no craters cut into mountainsides
        }
        Rng rng = new Rng(site.seed()).fork("height");
        int depth = IslandPlan.rollDepth(site.islandClass(), site.sizeX(), site.sizeZ(), new Rng(site.seed()).fork("depth"));
        int water = 0;                                                      // over water its height counts from the surface, not the bed
        if (land.realm() == Realm.OVERWORLD && ground < land.generator().getSeaLevel() - 1) {
            water = land.generator().getSeaLevel() - 1 - ground;
        }
        int minTop = Limits.minTop(site.islandClass(), depth) + water;      // (its tether still goes all the way down to the bed)
        int ceiling = Realms.ceilingY(land.level()) - ground;
        if (ceiling - type.minHeight < minTop) {
            type = IslandType.BLANK;                                        // too tall to fit here: something else stands there
        }
        if (ceiling - type.minHeight < minTop) {
            return null;
        }
        int top = minTop + rng.range(0, Math.min(30, ceiling - type.minHeight - minTop));
        if (type == IslandType.WATERFALL_LAKE) {                            // much higher than other islands, so the waterfalls have room
            top = Math.min(ceiling - type.height - 4, minTop + 55 + rng.range(0, 25));
        }
        BuildOptions options = options(land, site, settings);
        GameStructureCatalog.Session session = (GameStructureCatalog.Session) options.structures;
        int sizeX = site.sizeX(), sizeZ = site.sizeZ();
        if (type == IslandType.FLOATING_VILLAGE) {
            Result village = village(site, land, settings, options, ground, depth, top, ceiling);
            if (village != null) {
                return village;
            }
            type = IslandType.BLANK;
        }
        if (type.fromGame() && session != null) {                           // a game structure: plan it, then size the island to hold it
            boolean large = site.islandClass() == IslandClass.LARGE;
            int maxSide = large ? settings.grownSizeMax - 16 : (int) (Limits.SMALL_SIDE_MAX * 1.4) - 6;
            GameStructures.Kind kind = type == IslandType.SHOP ? GameStructures.Kind.SHOP
                    : type == IslandType.END_CITY ? GameStructures.Kind.END_CITY : GameStructures.Kind.SURFACE;
            GameStructures.Footprint f = session.plan(kind, site.home(), 0, 0, maxSide, ceiling - minTop - 4, site.seed());
            if (f == null) {
                type = IslandType.BLANK;
            } else {
                int margin = large ? 16 : 6;
                sizeX = Math.max(sizeX, f.sizeX() + margin);
                sizeZ = Math.max(sizeZ, f.sizeZ() + margin);
                int[] grown = grow(site.islandClass(), sizeX, sizeZ, large ? settings.grownSizeMax : (int) (Limits.SMALL_SIDE_MAX * 1.4));
                sizeX = grown[0];
                sizeZ = grown[1];
                depth = Math.max(depth, IslandPlan.rollDepth(site.islandClass(), sizeX, sizeZ, new Rng(site.seed()).fork("depth")));
                top = Math.max(Limits.minTop(site.islandClass(), depth) + water, Math.min(top, ceiling - f.height() - 4));
                options.hostStructure = f.token();
                options.hostLifted = large && site.home() == land.realm();
            }
        } else if (type.fromGame()) {
            type = IslandType.BLANK;
        }
        IslandPlan plan = new IslandPlan(site.islandClass(), type, site.age(), sizeX, sizeZ, depth, site.variance(), top, site.seed(), site.home());
        return build(plan, land, options, site.x(), ground, site.z(), ceiling, List.of());
    }

    /** Builds the blocks for a plan and moves its game structures onto the islands. */
    static Result build(IslandPlan plan, Land land, BuildOptions options, int x, int ground, int z, int ceiling, List<StructureStart> extra) {
        long start = System.nanoTime();
        NoiseTerrain terrain = new NoiseTerrain(land.generator(), land.heights(), land.random(), land.realm(), x, ground, z);
        BuildResult result = IslandBuilder.build(plan, terrain, ceiling - 2, options);
        List<StructureStart> structures = new ArrayList<>(extra);
        if (options.structures instanceof GameStructureCatalog.Session session) {
            structures.addAll(session.realize(result.placements(), x, ground, z));
        }
        FloatingIslandsMod.LOG.info("Floating Islands: {} at {}, {} ({}), planned in {} ms", result.summary().get(0), x, z,
                land.realm().name().toLowerCase(), (System.nanoTime() - start) / 1_000_000);
        return new Result(result, x, ground, z, structures);
    }

    /** The build options for a site: what the ground is made of, where biomes and structures come from, the config. */
    static BuildOptions options(Land land, WorldPlanner.Site site, SpawnSettings settings) {
        return options(land, site.x(), site.z(), site.home(), settings);
    }

    /** The same for a build centred at (x, z) whose island comes from the world "home". */
    static BuildOptions options(Land land, int x, int z, Realm home, SpawnSettings settings) {
        BuildOptions options = new BuildOptions();
        options.ground = land.realm();
        options.settings = settings;
        options.biomes = WorldIslands.picker(land.generator());
        options.allBiomes = WorldIslands.allBiomes(land.level().getServer());
        GameStructureCatalog catalog = GameStructureCatalog.get(land.level().getServer(), settings);
        if (home != land.realm()) {                                         // an island from another world keeps that world's biome
            ServerLevel from = catalog == null ? null : catalog.level(home);
            if (from != null) {
                options.homeBiomes = WorldIslands.picker(from.getChunkSource().getGenerator());
            }
        }
        if (catalog != null) {
            options.structures = catalog.new Session(land.level(), land.generator(), land.random(), land.heights(), land.realm(), x, z);
        }
        return options;
    }

    /**
     * Our own floating village: a village laid out on the real land at the site (in the style that suits the biome,
     * now and then in another), an island sized to hold all of it, and the village raised by the island's height, so
     * it stands on its own land carried up with the island, slopes and cliffs included.
     */
    private static Result village(WorldPlanner.Site site, Land land, SpawnSettings settings, BuildOptions options, int ground, int depth, int top,
                                  int ceiling) {
        VillageLayout.Choice choice = VillageLayout.plan(land.level(), land.generator(), land.random(), land.heights(), site.x(), ground, site.z(),
                site.seed(), settings);
        if (choice == null) {
            return null;
        }
        StructureStart start = choice.start();
        options.flatVillage = choice.flat();
        BoundingBox box = start.getBoundingBox();
        int cx = (box.minX() + box.maxX()) / 2, cz = (box.minZ() + box.maxZ()) / 2;
        int need = Math.max(box.getXSpan(), box.getZSpan()) + VILLAGE_MARGIN;   // a village may outgrow the size rule: the island fits it
        int[] size = grow(IslandClass.LARGE, box.getXSpan() + VILLAGE_MARGIN, box.getZSpan() + VILLAGE_MARGIN, Math.max(settings.grownSizeMax, need));
        List<StructurePiece> pieces = new ArrayList<>();
        for (StructurePiece piece : start.getPieces()) {                    // a village too big even for the largest island loses its outskirts
            BoundingBox b = piece.getBoundingBox();
            double nx = ((b.minX() + b.maxX()) / 2.0 - cx) / (size[0] / 2.0 - 8), nz = ((b.minZ() + b.maxZ()) / 2.0 - cz) / (size[1] / 2.0 - 8);
            if (nx * nx + nz * nz <= 1) {
                pieces.add(piece);
            }
        }
        if (pieces.isEmpty()) {
            return null;
        }
        int centreGround = choice.flat() ? ground                         // laid out on flat land at the site's height
                : NoiseTerrain.groundY(land.generator(), land.heights(), land.random(), Realm.OVERWORLD, cx, cz);
        int rise = top + ground - centreGround;                              // keep the island top where the planner put it
        for (StructurePiece piece : pieces) {
            piece.move(0, rise, 0);                                          // onto the same land, carried up with the island
        }
        StructureStart raised = new StructureStart(start.getStructure(), start.getChunkPos(), 0, new PiecesContainer(pieces));
        IslandPlan plan = new IslandPlan(IslandClass.LARGE, IslandType.FLOATING_VILLAGE, site.age(), size[0], size[1], depth, site.variance(), rise,
                site.seed(), Realm.OVERWORLD);
        if (options.structures instanceof GameStructureCatalog.Session) {    // structures for its small islands are planned round its centre
            options.structures = GameStructureCatalog.get().new Session(land.level(), land.generator(), land.random(), land.heights(), land.realm(), cx, cz);
        }
        Result r = build(plan, land, options, cx, centreGround, cz, ceiling + ground - centreGround, List.of(raised));
        if (choice.paint() != null) {                                       // its island is the biome its Cobblemon style belongs in
            r.build().biomes().add(new dev.floatingislands.core.BiomeArea(choice.paint(), 0, 0, Math.max(size[0], size[1]) / 2 + 10,
                    rise - depth - 4, rise + 70));
        }
        r.build().summary().add(1, "Village style: " + choice.style() + (choice.paint() != null ? " (on an island of " + choice.paint() + ", where it belongs)"
                : choice.flat() ? " (laid out on flat land: the land here was too rough)" : " (on the land it was torn from)"));
        return r;
    }

    /** Both sides grown to at least the class minimum and at most the given maximum, keeping the 20% side rule. */
    static int[] grow(IslandClass cls, int sizeX, int sizeZ, int max) {
        int x = Limits.clamp(sizeX, Limits.sideMin(cls), max), z = Limits.clamp(sizeZ, Limits.sideMin(cls), max);
        int least = (int) Math.ceil(Math.max(x, z) * Limits.SIDE_RATIO);
        return new int[]{Math.max(x, least), Math.max(z, least)};
    }

    /** How uneven the ground is across the island's footprint: the spread of the middle 80% of sampled heights. */
    private static int relief(Land land, WorldPlanner.Site site) {
        int rx = site.sizeX() / 2, rz = site.sizeZ() / 2, n = 0;
        int[] h = new int[(2 * rx / SAMPLE + 1) * (2 * rz / SAMPLE + 1)];
        for (int dx = -rx; dx <= rx; dx += SAMPLE) {
            for (int dz = -rz; dz <= rz; dz += SAMPLE) {
                if ((double) dx * dx / ((double) rx * rx) + (double) dz * dz / ((double) rz * rz) <= 1 && n < h.length) {
                    h[n++] = NoiseTerrain.groundY(land.generator(), land.heights(), land.random(), land.realm(), site.x() + dx, site.z() + dz);
                }
            }
        }
        int[] used = Arrays.copyOf(h, n);
        Arrays.sort(used);
        return n == 0 ? 0 : used[(int) (0.9 * (n - 1))] - used[(int) (0.1 * (n - 1))];
    }
}
