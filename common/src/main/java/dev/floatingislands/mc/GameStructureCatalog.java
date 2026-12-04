package dev.floatingislands.mc;

import dev.floatingislands.core.GameStructures;
import dev.floatingislands.core.Realm;
import dev.floatingislands.core.SpawnSettings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Every structure the game would generate in each dimension, read once when the server starts: exactly what each
 * dimension's structure sets hold, so a mod that replaces a vanilla structure (a YUNG's temple) comes along in its
 * place, and only the structures the world would really make are used. They are sorted into kinds:
 * - surface structures for an island to carry (temples, outposts, ruined portals, Nether fortresses and bastions...);
 * - underground ones, whose pieces may sit inside an island's rock (strongholds, mineshafts, ancient cities...);
 * - End cities;
 * - single buildings from mods' village pools: Pokémon Centers and shops.
 * Villages are left to the floating village, and structures that only appear in water are left out.
 *
 * A {@link Session} plans structures for one build: it lays each one out the way the game would, measures it, keeps
 * it under a token, and once the islands are built moves it onto its island.
 */
final class GameStructureCatalog {
    private static final String[] SHOP_WORDS = {"pokecenter", "poke_center", "pokemon_center", "pokemart", "poke_mart", "shop", "store", "market"};
    private static volatile GameStructureCatalog current;

    private final Map<Realm, List<Holder<Structure>>> surface = new EnumMap<>(Realm.class);
    private final List<Holder<Structure>> underground = new ArrayList<>(), endCities = new ArrayList<>();
    private final List<StructurePoolElement> shops = new ArrayList<>();
    /** The shop buildings sorted by what they are, and village houses (the game's too). */
    private final List<StructurePoolElement> centers = new ArrayList<>(), stores = new ArrayList<>(), departments = new ArrayList<>(),
            houses = new ArrayList<>(), farmBuildings = new ArrayList<>();
    private final SpawnSettings settings;
    private final Map<Realm, ResourceKey<Level>> dimensions = new EnumMap<>(Realm.class);
    private final MinecraftServer server;

    private GameStructureCatalog(MinecraftServer server, SpawnSettings settings) {
        this.server = server;
        this.settings = settings;
        dimensions.put(Realm.OVERWORLD, Level.OVERWORLD);
        dimensions.put(Realm.NETHER, Level.NETHER);
        dimensions.put(Realm.END, Level.END);
        Set<Holder<Structure>> villages = new LinkedHashSet<>();
        Registry<Structure> registry = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        registry.getTagOrEmpty(StructureTags.VILLAGE).forEach(villages::add);
        for (Realm realm : Realm.values()) {
            List<Holder<Structure>> list = new ArrayList<>();
            surface.put(realm, list);
            ServerLevel level = server.getLevel(dimensions.get(realm));
            if (level == null) {
                continue;
            }
            Set<Holder<Structure>> seen = new LinkedHashSet<>();
            for (Holder<StructureSet> set : level.getChunkSource().getGeneratorState().possibleStructureSets()) {
                for (StructureSet.StructureSelectionEntry entry : set.value().structures()) {
                    seen.add(entry.structure());
                }
            }
            for (Holder<Structure> h : sorted(seen)) {
                String id = id(h);
                if (villages.contains(h) || !allowed(id, settings) || onlyInWater(h.value()) || id.contains("bridge") || excluded(id)) {
                    continue;                                               // no bridges, ruined portals or legendary monuments on islands
                }
                if (id.contains("end_city") || realm == Realm.END && id.contains("city")) {
                    endCities.add(h);
                } else if (realm == Realm.OVERWORLD && underground(h.value())) {
                    underground.add(h);                                     // (these are set into an island's rock on purpose)
                } else if (!buildsDown(id)) {
                    list.add(h);                                            // on top of an island: nothing that goes down into the ground
                }
            }
        }
        if (endCities.isEmpty() && allowed("minecraft:end_city", settings)) {     // the End may be missing: use the registry
            registry.getHolder(ResourceKey.create(Registries.STRUCTURE, net.minecraft.resources.ResourceLocation.withDefaultNamespace("end_city")))
                    .ifPresent(endCities::add);
        }
        Registry<StructureTemplatePool> pools = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        RandomSource random = RandomSource.create(0);
        Set<String> found = new LinkedHashSet<>();
        for (var entry : pools.entrySet()) {
            for (StructurePoolElement element : entry.getValue().getShuffledTemplates(random)) {
                String name = element.toString().toLowerCase(Locale.ROOT);
                if (name.contains("village") && name.contains("house") && !name.contains("zombie") && found.add("house " + name)
                        && !name.contains("ruin") && !name.contains("abandon") && !buildsDown(name)) {
                    houses.add(element);                                    // village houses, the game's own too
                }
                if (name.contains("minecraft:") || !found.add(name) || !allowed(name.replaceAll(".*?([a-z0-9_.-]+:[a-z0-9_/.-]+).*", "$1"), settings)
                        || excluded(name) || buildsDown(name)) {
                    continue;
                }
                if (FARM_WORDS.matcher(name).find() && !name.contains("windmill")) {
                    farmBuildings.add(element);                             // barns, stables, pens: for the root hall's town
                }
                if (worker(name)) {
                    continue;                                               // a shop's staff, not a shop
                }
                for (String word : SHOP_WORDS) {
                    if (name.contains(word)) {
                        shops.add(element);
                        if (name.contains("department") || name.contains("dept")) {
                            departments.add(element);
                        } else if (name.contains("center") || name.contains("centre")) {
                            centers.add(element);
                        } else {
                            stores.add(element);
                        }
                        break;
                    }
                }
            }
        }
        FloatingIslandsMod.LOG.info("Floating Islands structures: {} overworld, {} Nether, {} End surface structures, {} underground, {} End city, {} shop buildings"
                        + " ({} centers, {} stores, {} department stores), {} village houses",
                surface.get(Realm.OVERWORLD).size(), surface.get(Realm.NETHER).size(), surface.get(Realm.END).size(), underground.size(),
                endCities.size(), shops.size(), centers.size(), stores.size(), departments.size(), houses.size());
        FloatingIslandsMod.LOG.info("Floating Islands: {} barns, stables and pens", farmBuildings.size());
    }

    /** True for the pieces that only hold a shop's staff (Cobblemon add-ons' Nurse Joy, shopkeepers, market stall keepers). */
    static boolean worker(String name) {
        String s = name.toLowerCase(Locale.ROOT);
        return s.contains("worker") || s.contains("shopkeeper") || s.contains("nurse_joy") || s.contains("/villagers/") || s.contains("spawner");
    }

    /** What was found, for the structures command: kind, then the names. */
    Map<String, List<String>> listing() {
        Map<String, List<String>> out = new java.util.LinkedHashMap<>();
        out.put("Pokemon Centers", names(centers));
        out.put("Stores", names(stores));
        out.put("Department stores", names(departments));
        out.put("Village houses", names(houses));
        out.put("Barns, stables and pens", names(farmBuildings));
        out.put("Village styles", VillageLayout.styleIds(server, settings));
        return out;
    }

    private static List<String> names(List<StructurePoolElement> list) {
        List<String> out = new ArrayList<>();
        for (StructurePoolElement e : list) {
            out.add(templateId(e));
        }
        out.sort(null);
        return out;
    }

    /** The template a pool element places ("bca:default/one_off/pokecenter"), read from its description, or the description. */
    static String templateId(StructurePoolElement e) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([a-z0-9_.-]+:[a-z0-9_/.-]+)").matcher(e.toString());
        return m.find() ? m.group(1) : e.toString();
    }

    /** Reads every dimension's structures. Called once when the server has started. */
    static synchronized void load(MinecraftServer server, SpawnSettings settings) {
        WorldIslands.extraBiomes(server);
        try {
            current = new GameStructureCatalog(server, settings);
        } catch (RuntimeException e) {
            FloatingIslandsMod.LOG.warn("Could not read the game's structures, islands will carry only this mod's buildings: {}", e.toString());
            current = null;
        }
    }

    static void unload() {
        current = null;
    }

    /** The catalogue, or null if it has not been read yet. */
    static GameStructureCatalog get() {
        return current;
    }

    /**
     * The catalogue, read now if it has not been yet: the land round the spawn point generates while the server is still
     * starting, before the started event, and its islands should get structures too.
     */
    static GameStructureCatalog get(MinecraftServer server, SpawnSettings settings) {
        GameStructureCatalog c = current;
        if (c == null && server != null) {
            synchronized (GameStructureCatalog.class) {
                if (current == null) {
                    load(server, settings);
                }
                c = current;
            }
        }
        return c;
    }

    private static final java.util.regex.Pattern UNDERGROUND = java.util.regex.Pattern.compile(
            "crypt|catacomb|bunker|dungeon|mineshaft|stronghold|ancient_city|trial_chamber|underground|cellar|basement|tomb|vault|sewer|"
                    + "underwater|ocean|abandoned|zombie|_ruin|ruins|ruined");
    private static final java.util.regex.Pattern FARM_WORDS = java.util.regex.Pattern.compile("barn|stable|animal_pen|_pen|coop|pasture|shed|silo");

    /** Never put on an island: ruined portals (their broken frames hang off the edge) and Legendary Monuments. */
    static boolean excluded(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        return s.contains("ruined_portal") || s.contains("legendarymonuments") || s.contains("legendary_monuments")
                || s.contains("legendary") && s.contains("monument");
    }

    /** True for a structure that goes down into the ground (crypts, bunkers, cellars...) or belongs under water or in ruins. */
    static boolean buildsDown(String id) {
        return UNDERGROUND.matcher(id.toLowerCase(Locale.ROOT)).find();
    }

    private static List<Holder<Structure>> sorted(Set<Holder<Structure>> set) {
        List<Holder<Structure>> list = new ArrayList<>(set);
        list.sort(Comparator.comparing(GameStructureCatalog::id));
        return list;
    }

    static String id(Holder<Structure> h) {
        return h.unwrapKey().map(k -> k.location().toString()).orElse("?");
    }

    /** The vanilla and modded switches and the blacklist ("somemod:*" for a whole mod). */
    static boolean allowed(String id, SpawnSettings s) {
        boolean vanilla = id.startsWith("minecraft:");
        if (vanilla ? !s.vanillaStructures : !s.modStructures) {
            return false;
        }
        for (String b : s.structureBlacklist) {
            String rule = b.trim().toLowerCase(Locale.ROOT);
            if (rule.equals(id) || rule.endsWith(":*") && id.startsWith(rule.substring(0, rule.length() - 1))) {
                return false;
            }
        }
        return true;
    }

    /** Structures that only appear in the sea, rivers or on beaches need water round them, which an island has not got. */
    private static boolean onlyInWater(Structure s) {
        List<Holder<Biome>> biomes = s.biomes().stream().toList();
        return !biomes.isEmpty() && biomes.stream().allMatch(b -> b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN) || b.is(BiomeTags.IS_BEACH)
                || b.is(BiomeTags.IS_RIVER));
    }

    private static boolean underground(Structure s) {
        GenerationStep.Decoration step = s.step();
        return step == GenerationStep.Decoration.UNDERGROUND_STRUCTURES || step == GenerationStep.Decoration.STRONGHOLDS
                || step == GenerationStep.Decoration.UNDERGROUND_DECORATION;
    }

    boolean hasShops() {
        return !shops.isEmpty();
    }

    boolean hasEndCities() {
        return !endCities.isEmpty();
    }

    private static final String[] INDUSTRY = {"mine", "factory", "workshop", "forge", "smith", "mill", "foundry", "industr", "quarry",
            "refinery", "warehouse", "depot", "rustic", "engine", "furnace", "kiln"};

    /** True for structures whose names sound industrial (for the islands round a tiered village). */
    static boolean industrial(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        for (String w : INDUSTRY) {
            if (path.contains(w)) {
                return true;
            }
        }
        return false;
    }

    /** The server level of a realm, or null. */
    ServerLevel level(Realm realm) {
        return server.getLevel(dimensions.get(realm));
    }

    /** A planned structure, before it is moved onto its island: where its reference point and centre are now. */
    private record Planned(Structure structure, List<StructurePiece> pieces, int refY, int centreX, int centreZ, String id) {
    }

    /**
     * Plans the structures for one build: the build's centre is where structures are laid out, on the world being
     * built (or, for one from another dimension, on that dimension's generator).
     */
    /** What a template looks like: unwanted in the hall, its ground layer, what that layer is made of, its door's side (-1 none). */
    record Look(boolean unwanted, int ground, String block, int door, boolean soiled) {
    }

    /** A town piece's ground layer (counted from its bottom) and the block to lay under it on the floor. */
    record Ground(int layer, String block) {
    }

    /** The deepest a town building's basement goes under the floor. */
    static final int MAX_BASEMENT = 6;

    /** The root hall's town pieces, set on their ground layer: the build lays the ground under them and wraps their basements. */
    static final Map<StructurePiece, Ground> GROUND = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    final class Session implements GameStructures {
        private final ServerLevel level;
        private final ChunkGenerator generator;
        private final RandomState random;
        private final LevelHeightAccessor heights;
        private final Realm realm;
        private final int originX, originZ;
        private final Map<Long, Planned> planned = new HashMap<>();
        private long next = 1;

        Session(ServerLevel level, ChunkGenerator generator, RandomState random, LevelHeightAccessor heights, Realm realm, int originX, int originZ) {
            this.level = level;
            this.generator = generator;
            this.random = random;
            this.heights = heights;
            this.realm = realm;
            this.originX = originX;
            this.originZ = originZ;
        }

        @Override
        public synchronized Footprint plan(Kind kind, Realm home, int x, int z, int maxSide, int maxHeight, long seed, int facing) {
            try {
                return switch (kind) {                                      // the games' own Center and Mart: on their ground layer, door one way
                    case CENTER -> building(prefer(centers.isEmpty() ? shops : centers, "pokecenter"), x, z, maxSide, maxHeight, seed, facing, true);
                    case STORE -> building(prefer(stores.isEmpty() ? shops : stores, "pokemart"), x, z, maxSide, maxHeight, seed, facing, true);
                    case DEPARTMENT -> building(!bigDepartments(departments).isEmpty() ? bigDepartments(departments) : !stores.isEmpty() ? stores : shops, x, z, maxSide, maxHeight,
                            seed, -1, false, true);                       // turned to lie long east-west, along the ring round it
                    default -> plan(kind, home, x, z, maxSide, maxHeight, seed);
                };
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not plan a structure for an island: {}", e.toString());
                return null;
            }
        }

        @Override
        public synchronized Footprint plan(Kind kind, Realm home, int x, int z, int maxSide, int maxHeight, long seed) {
            try {
                return switch (kind) {
                    case SHOP -> building(shops, x, z, maxSide, maxHeight, seed);
                    case CENTER -> building(prefer(centers.isEmpty() ? shops : centers, "pokecenter"), x, z, maxSide, maxHeight, seed);
                    case STORE -> building(prefer(stores.isEmpty() ? shops : stores, "pokemart"), x, z, maxSide, maxHeight, seed);
                    case DEPARTMENT -> building(!bigDepartments(departments).isEmpty() ? bigDepartments(departments) : !stores.isEmpty() ? stores : shops, x, z, maxSide, maxHeight, seed);
                    case HOUSE -> building(houses, x, z, maxSide, maxHeight, seed);
                    case EMBEDDED -> embedded(x, z, maxSide, maxHeight, seed);
                    case END_CITY -> {
                        Footprint f = realm == Realm.END ? pick(endCities, Realm.END, x, z, maxSide, maxHeight, seed, true) : null;
                        yield f != null ? f : pick(endCities, Realm.END, x, z, maxSide, maxHeight, seed, false);
                    }
                    case SURFACE -> pick(surface.getOrDefault(home, List.of()), home, x, z, maxSide, maxHeight, seed, home == realm);
                    case INDUSTRIAL -> pick(surface.getOrDefault(home, List.of()).stream().filter(h -> industrial(id(h))).toList(), home, x, z,
                            maxSide, maxHeight, seed, home == realm);
                };
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not plan a structure for an island: {}", e.toString());
                return null;
            }
        }

        /**
         * Tries a few structures from the list, in an order set by the seed. One from this world must suit the biome
         * where the island is, and stands on the island the way it stood on the ground; one from another world sits on
         * the island's top.
         */
        private Footprint pick(List<Holder<Structure>> list, Realm home, int x, int z, int maxSide, int maxHeight, long seed, boolean native_) {
            if (list.isEmpty()) {
                return null;
            }
            int wx = originX + x, wz = originZ + z;
            List<Holder<Structure>> order = new ArrayList<>(list);
            if (native_) {
                int y = generator.getBaseHeight(wx, wz, Heightmap.Types.WORLD_SURFACE_WG, heights, random);
                Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(wx), QuartPos.fromBlock(y), QuartPos.fromBlock(wz),
                        random.sampler());
                order.removeIf(h -> !h.value().biomes().contains(biome));            // only where it belongs
            }
            java.util.Collections.shuffle(order, new java.util.Random(seed));
            for (int i = 0; i < Math.min(6, order.size()); i++) {
                Footprint f = tryOne(order.get(i), home, wx, wz, maxSide, maxHeight, seed + i, native_);
                if (f != null) {
                    return f;
                }
            }
            return null;
        }

        private Footprint tryOne(Holder<Structure> h, Realm home, int wx, int wz, int maxSide, int maxHeight, long seed, boolean native_) {
            ServerLevel from = native_ ? level : level(home);
            if (from == null) {
                return null;
            }
            ChunkGenerator gen = native_ ? generator : from.getChunkSource().getGenerator();
            RandomState rs = native_ ? random : from.getChunkSource().randomState();
            LevelHeightAccessor hs = native_ ? heights : from;
            ChunkPos at = new ChunkPos(wx >> 4, wz >> 4);
            if (!native_ && home == Realm.END) {
                at = new ChunkPos(100 + (int) Math.floorMod(seed, 40) * 4, 100 + (int) Math.floorMod(seed >> 8, 40) * 4);   // out on the outer islands
            }
            for (int attempt = 0; attempt < (native_ ? 1 : 6); attempt++) {
                ChunkPos c = attempt == 0 ? at : new ChunkPos(at.x + attempt * 7, at.z - attempt * 5);
                StructureStart start = h.value().generate(server.registryAccess(), gen, gen.getBiomeSource(), rs, from.getStructureManager(),
                        seed, c, 0, hs, b -> true);
                if (!start.isValid()) {
                    continue;
                }
                BoundingBox box = start.getBoundingBox();
                int refY;
                if (native_) {
                    int cx = (box.minX() + box.maxX()) / 2, cz = (box.minZ() + box.maxZ()) / 2;
                    refY = gen.getBaseHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG, hs, rs) - 1;
                } else {
                    refY = box.minY() - 1;
                }
                if (box.getXSpan() > maxSide || box.getZSpan() > maxSide || box.maxY() - refY > maxHeight) {
                    continue;
                }
                if (native_ && box.minY() < refY - 6) {
                    return null;                                            // it builds down into the ground: not for an island
                }
                return keep(h.value(), start.getPieces(), refY, box, id(h));
            }
            return null;
        }

        /** One building from a village pool, on its own: a Pokémon Center, a shop, a house. */
        /**
         * The buildings named like the games' own (BCA's red and white Pokemon Center, its blue Poke Mart), the plain
         * village style first; all of them when there are none.
         */
        private List<StructurePoolElement> prefer(List<StructurePoolElement> from, String word) {
            List<StructurePoolElement> named = new ArrayList<>(), plain = new ArrayList<>();
            for (StructurePoolElement e : from) {
                String id = templateId(e).toLowerCase(java.util.Locale.ROOT);
                if (id.contains(word)) {
                    named.add(e);
                    if (id.contains("default/")) {
                        plain.add(e);
                    }
                }
            }
            return !plain.isEmpty() ? plain : !named.isEmpty() ? named : from;
        }

        private Footprint building(List<StructurePoolElement> from, int x, int z, int maxSide, int maxHeight, long seed) {
            return building(from, x, z, maxSide, maxHeight, seed, -1, false);
        }

        /**
         * One building from the list. With a facing (0 north to 3 west), turned so its door looks that way; grounded, set
         * by its ground layer (the one its door stands on, so a basement goes down below the floor).
         */
        /** The department stores that are real buildings: at least sixteen across (one template of that name is nearly empty). */
        private List<StructurePoolElement> bigDepartments(List<StructurePoolElement> all) {
            List<StructurePoolElement> out = new ArrayList<>();
            for (StructurePoolElement e : all) {
                try {
                    net.minecraft.core.Vec3i size = e.getSize(level.getStructureManager(), Rotation.NONE);
                    if (Math.min(size.getX(), size.getZ()) >= 16) {
                        out.add(e);
                    }
                } catch (RuntimeException ex) {
                    // not loadable: left out
                }
            }
            return out;
        }

        private Footprint building(List<StructurePoolElement> from, int x, int z, int maxSide, int maxHeight, long seed, int facing, boolean grounded) {
            return building(from, x, z, maxSide, maxHeight, seed, facing, grounded, false);
        }

        private Footprint building(List<StructurePoolElement> from, int x, int z, int maxSide, int maxHeight, long seed, int facing, boolean grounded,
                                   boolean wide) {
            if (from.isEmpty()) {
                return null;
            }
            RandomSource r = RandomSource.create(seed);
            StructureTemplateManager templates = level.getStructureManager();
            for (int tries = 0; tries < 6; tries++) {
                StructurePoolElement element = from.get(r.nextInt(from.size()));
                Rotation rotation = Rotation.getRandom(r);
                Look look = grounded || facing >= 0 ? look(templates, templateId(element)) : null;
                if (facing >= 0 && look != null && look.door() >= 0) {
                    rotation = Rotation.values()[Math.floorMod(facing - look.door(), 4)];   // each turn clockwise moves the door one side on
                }
                BlockPos pos = new BlockPos(originX + x, 100, originZ + z);
                BoundingBox box = element.getBoundingBox(templates, pos, rotation);
                if (wide && box.getZSpan() > box.getXSpan()) {               // its long side east-west
                    rotation = rotation.getRotated(Rotation.CLOCKWISE_90);
                    box = element.getBoundingBox(templates, pos, rotation);
                }
                if (box.getXSpan() > maxSide || box.getZSpan() > maxSide || box.getYSpan() > maxHeight) {
                    continue;
                }
                StructurePiece piece = new PoolElementStructurePiece(templates, element, pos, element.getGroundLevelDelta(), rotation, box,
                        LiquidSettings.APPLY_WATERLOGGING);
                Structure any = anyStructure();
                if (any == null) {
                    return null;
                }
                List<StructurePiece> pieces = new ArrayList<>(List.of(piece));
                int staff = staff(element, pos, rotation, r, pieces);
                int refY = box.minY() + element.getGroundLevelDelta() - 1;
                if (grounded) {
                    int layer = look == null ? 0 : look.ground();
                    refY = box.minY() + layer;                              // its ground layer becomes the floor, its basement goes below
                    GROUND.put(piece, new Ground(layer, look == null ? "minecraft:dirt" : look.block()));
                }
                Footprint f = keep(any, pieces, refY, box, "building:" + templateId(element));
                if (staff > 0) {
                    staffed.add(f.token());
                }
                return f;
            }
            return null;
        }

        private final Set<Long> staffed = new java.util.HashSet<>();

        @Override
        public synchronized boolean staffed(long token) {
            return staffed.contains(token);
        }

        /**
         * A building's own staff, the way its village would bring them: each jigsaw in it that asks for a worker (a Nurse
         * Joy, a shopkeeper) gets the worker whose jigsaw answers it, standing on it. A worker from a data pack of the same
         * name is used in preference (the CobbleTowns pack's shopkeepers with CobbleDollar trades). Returns how many.
         */
        private int staff(StructurePoolElement building, BlockPos pos, Rotation rotation, RandomSource r, List<StructurePiece> out) {
            StructureTemplateManager templates = level.getStructureManager();
            Registry<StructureTemplatePool> pools = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
            int added = 0;
            for (var jigsaw : building.getShuffledJigsawBlocks(templates, pos, rotation, r)) {
                net.minecraft.nbt.CompoundTag tag = jigsaw.nbt();
                if (tag == null) {
                    continue;
                }
                String pool = tag.getString("pool"), target = tag.getString("target");
                if (!worker(pool) || target.isEmpty()) {
                    continue;
                }
                StructurePoolElement worker = workerFor(pools, templates, pool, target, r);
                if (worker == null) {
                    continue;
                }
                BlockPos at = jigsaw.pos().above();
                BoundingBox box = worker.getBoundingBox(templates, at, Rotation.NONE);
                out.add(new PoolElementStructurePiece(templates, worker, at, worker.getGroundLevelDelta(), Rotation.NONE, box,
                        LiquidSettings.APPLY_WATERLOGGING));
                added++;
            }
            return added;
        }

        /** The worker in a pool whose jigsaw is named target, or its data pack stand-in of the same name. */
        private StructurePoolElement workerFor(Registry<StructureTemplatePool> pools, StructureTemplateManager templates, String pool, String target,
                                               RandomSource r) {
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(pool);
            StructureTemplatePool from = id == null ? null : pools.getOptional(id).orElse(null);
            if (from == null) {
                return null;
            }
            for (StructurePoolElement e : from.getShuffledTemplates(r)) {
                boolean answers = false;
                for (var j : e.getShuffledJigsawBlocks(templates, BlockPos.ZERO, Rotation.NONE, r)) {
                    answers |= j.nbt() != null && target.equals(j.nbt().getString("name"));
                }
                if (!answers) {
                    continue;
                }
                String name = templateId(e);                                // bca:stores/store_workers/nurse_joy
                String older = name.replace("/stores/store_workers", "/store_workers");
                net.minecraft.resources.ResourceLocation alt = net.minecraft.resources.ResourceLocation.tryParse(older);
                if (alt != null && !older.equals(name) && templates.get(alt).isPresent()) {
                    return StructurePoolElement.single(older).apply(StructureTemplatePool.Projection.RIGID);
                }
                return e;
            }
            return null;
        }

        /**
         * The root hall's town (see {@link GameStructures#village}), laid out by us from villages' buildings: one or two
         * villages of a Cobblemon style (never the game's own, never the ice style) are generated on flat land and their
         * buildings taken (no roads, decorations, staff or excluded pieces); more houses from the allowed village houses
         * fill in. Each building is set round the hall in rings, wherever it fits, facing outward (away from the trunk,
         * towards the walls), on its own ground layer, with its own staff.
         */
        @Override
        public synchronized Footprint village(int x, int z, int maxSide, int maxHeight, long seed, Fits fits) {
            try {
                StructureTemplateManager templates = level.getStructureManager();
                RandomSource pick = RandomSource.create(seed ^ 0xF0E57L);
                Map<Holder<Biome>, List<Holder<Structure>>> forests = VillageLayout.forestVillages(server, settings);
                List<Holder<Biome>> woods = new ArrayList<>(forests.keySet());
                List<StructurePoolElement> wanted = new ArrayList<>();
                java.util.Set<String> seen = new java.util.HashSet<>();
                Structure owner = null;
                String ownerId = "town";
                int villages = 0;
                java.util.Set<String> usedStyles = new java.util.HashSet<>();
                // two forest biomes at random, a village from each; then, while the town has under 20 buildings, another
                // village each time, of a style not used yet (the one that takes it past 20 is kept whole)
                for (int i = 0; i < 40 && (villages < 2 || wanted.size() < 20) && !woods.isEmpty(); i++) {
                    Holder<Biome> biome = woods.remove(pick.nextInt(woods.size()));
                    List<Holder<Structure>> here = new ArrayList<>(forests.get(biome));
                    here.removeIf(st -> usedStyles.contains(id(st)));
                    if (here.isEmpty()) {
                        continue;
                    }
                    Holder<Structure> h = here.get(pick.nextInt(here.size()));
                    ChunkGenerator flat = VillageLayout.flat(level, biome, 100, heights);
                    if (flat == null) {
                        continue;
                    }
                    StructureStart start = h.value().generate(server.registryAccess(), flat, flat.getBiomeSource(), random, templates, seed + i,
                            new ChunkPos((originX + x) >> 4, (originZ + z) >> 4), 0, heights, b -> true);
                    if (!start.isValid()) {
                        continue;
                    }
                    int before = wanted.size();
                    for (StructurePiece p : start.getPieces()) {
                        if (p instanceof PoolElementStructurePiece pe && townBuilding(templates, pe.getElement()) && seen.add(templateId(pe.getElement()))) {
                            wanted.add(pe.getElement());
                        }
                    }
                    if (wanted.size() > before) {
                        villages++;
                        usedStyles.add(id(h));
        FloatingIslandsMod.LOG.info("The root hall's town: {} buildings from {} ({})", wanted.size() - before, id(h),
                                biome.unwrapKey().map(k -> k.location().toString()).orElse("?"));
                        if (owner == null) {
                            owner = h.value();
                            ownerId = id(h);
                        }
                    }
                }
                List<StructurePoolElement> extra = new ArrayList<>();
                for (StructurePoolElement e : houses) {
                    if (townBuilding(templates, e) && !seen.contains(templateId(e))) {
                        extra.add(e);
                    }
                }
                if (wanted.size() >= 8) {
                    extra.clear();                                          // the two villages are enough: only their buildings
                }
                RandomSource r = RandomSource.create(seed ^ 0x70A3L);
                for (int i = extra.size() - 1; i > 0; i--) {
                    java.util.Collections.swap(extra, i, r.nextInt(i + 1));
                }
                if (extra.size() > 24) {
                    extra = new ArrayList<>(extra.subList(0, 24));          // a handful, at random
                }
                if (owner == null) {
                    owner = anyStructure();
                }
                if (owner == null || wanted.isEmpty() && extra.isEmpty()) {
                    return null;
                }
                int refY = 100, cxW = originX + x, czW = originZ + z;
                List<StructurePiece> kept = new ArrayList<>();
                List<BoundingBox> taken = new ArrayList<>();
                java.util.Map<StructurePoolElement, Integer> area = new java.util.HashMap<>();
                for (StructurePoolElement e : wanted) {
                    net.minecraft.core.Vec3i size = e.getSize(templates, Rotation.NONE);
                    area.put(e, size.getX() * size.getZ());
                }
                wanted.sort((a, b) -> Integer.compare(area.get(b), area.get(a)));   // the biggest first, while there is most room
                java.util.ArrayDeque<StructurePoolElement> queue = new java.util.ArrayDeque<>(wanted);
                queue.addAll(extra);
                int offered = queue.size();
                double near = 24, far = maxSide / 2.0;                      // anywhere in the space it may use, spread out at random
                while (!queue.isEmpty()) {                                  // (the biggest first), not in rings by the trunk
                    StructurePoolElement e = queue.poll();
                    for (int tries = 0; tries < 400; tries++) {
                        double d = Math.sqrt(near * near + r.nextDouble() * (far * far - near * near)), a = r.nextDouble() * 2 * Math.PI;
                        if (placeBuilding(templates, e, cxW, czW, (int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d), refY,
                                maxHeight, fits, taken, kept, r)) {
                            break;
                        }
                    }
                }
                FloatingIslandsMod.LOG.info("The root hall's town: {} of {} buildings placed ({} from {} village(s), the rest from the allowed village houses)",
                        taken.size(), offered, wanted.size(), villages);
                if (kept.isEmpty()) {
                    return null;
                }
                return keep(owner, kept, refY, new BoundingBox(cxW - 1, refY, czW - 1, cxW + 1, refY + 1, czW + 1), ownerId);
            } catch (RuntimeException e) {
                FloatingIslandsMod.LOG.warn("Could not lay out the root hall's town: {}", e.toString());
            }
            return null;
        }

        /** Village pieces left out of the root hall's town: the styles he chose to drop, decorations, and the big one-offs placed separately. */
        private static final java.util.regex.Pattern NOT_IN_TOWN = java.util.regex.Pattern.compile(
                "^minecraft:|repurposed_structures:villages?/(crimson|warped|badlands|ocean)/|biomeswevegone:village/forgotten/|bca:ice/|bca:general/"
                        + "|/one_off/|/centers/|bench|lamp|cart|wagon|well|stall|berry|picnic|decor|statue|street|road|path|worker|terminator");

        /** True for a building the root hall's town may use. */
        private boolean townBuilding(StructureTemplateManager templates, StructurePoolElement e) {
            String id = templateId(e).toLowerCase(Locale.ROOT);
            if (!id.contains(":") || NOT_IN_TOWN.matcher(id).find() || worker(id) || buildsDown(id) || excluded(id)) {
                return false;
            }
            Look look = look(templates, id);
            if (look == null || look.unwanted()) {
                return false;
            }
            BoundingBox box = e.getBoundingBox(templates, BlockPos.ZERO, Rotation.NONE);
            return box.getXSpan() <= 40 && box.getZSpan() <= 40 && box.getXSpan() >= 3 && box.getZSpan() >= 3;
        }

        /**
         * One building round the hall, centred at (sx, sz) from its middle, facing outward, on its ground layer at refY;
         * kept only where it fits and clear of the buildings already placed. Its staff come with it.
         */
        private boolean placeBuilding(StructureTemplateManager templates, StructurePoolElement e, int cxW, int czW, int sx, int sz, int refY, int maxHeight,
                                      Fits fits, List<BoundingBox> taken, List<StructurePiece> kept, RandomSource r) {
            Look look = look(templates, templateId(e));
            int out = Math.abs(sx) >= Math.abs(sz) ? (sx > 0 ? 1 : 3) : (sz > 0 ? 2 : 0);   // the way out from the trunk: 0 north .. 3 west
            Rotation rotation = look != null && look.door() >= 0 ? Rotation.values()[Math.floorMod(out - look.door(), 4)] : Rotation.getRandom(r);
            BoundingBox b0 = e.getBoundingBox(templates, new BlockPos(0, refY, 0), rotation);
            int layer = look == null ? 0 : look.ground();
            BlockPos pos = new BlockPos(cxW + sx - (b0.minX() + b0.maxX()) / 2, refY, czW + sz - (b0.minZ() + b0.maxZ()) / 2);
            BoundingBox box = e.getBoundingBox(templates, pos, rotation);
            pos = pos.offset(0, refY - (box.minY() + layer), 0);
            box = e.getBoundingBox(templates, pos, rotation);
            BoundingBox room = box.inflatedBy(3);
            for (BoundingBox t : taken) {
                if (t.minX() <= room.maxX() && t.maxX() >= room.minX() && t.minZ() <= room.maxZ() && t.maxZ() >= room.minZ()) {
                    return false;
                }
            }
            if (box.maxY() - refY > maxHeight || !fits.ok(box.minX() - cxW, box.minZ() - czW, box.maxX() - cxW, box.maxZ() - czW)) {
                return false;
            }
            PoolElementStructurePiece piece = new PoolElementStructurePiece(templates, e, pos, e.getGroundLevelDelta(), rotation, box,
                    LiquidSettings.APPLY_WATERLOGGING);
            GROUND.put(piece, new Ground(layer, look == null ? "minecraft:dirt" : look.block()));
            kept.add(piece);
            List<StructurePiece> staff = new ArrayList<>();
            staff(e, pos, rotation, r, staff);
            for (StructurePiece w : staff) {
                kept.add(packWorker(templates, w));
            }
            taken.add(box);
            return true;
        }

        /** A worker swapped for a data pack's of the same name when there is one (the CobbleTowns pack's CobbleDollar shopkeepers). */
        private StructurePiece packWorker(StructureTemplateManager templates, StructurePiece p) {
            if (!(p instanceof PoolElementStructurePiece pe)) {
                return p;
            }
            String id = templateId(pe.getElement()), older = id.replace("/stores/store_workers", "/store_workers");
            net.minecraft.resources.ResourceLocation alt = net.minecraft.resources.ResourceLocation.tryParse(older);
            if (older.equals(id) || alt == null || templates.get(alt).isEmpty()) {
                return p;
            }
            StructurePoolElement swap = StructurePoolElement.single(older).apply(StructureTemplatePool.Projection.RIGID);
            return new PoolElementStructurePiece(templates, swap, pe.getPosition(), pe.getGroundLevelDelta(), pe.getRotation(), pe.getBoundingBox(),
                    LiquidSettings.APPLY_WATERLOGGING);
        }

        /** True for a road: a piece that follows the land, or one named as a path, road or street. */
        private static boolean road(StructurePiece p) {
            if (!(p instanceof PoolElementStructurePiece pe)) {
                return false;
            }
            String id = templateId(pe.getElement()).toLowerCase(Locale.ROOT);
            return pe.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING || id.contains("path") || id.contains("road")
                    || id.contains("street");
        }

        private final Map<String, Look> looks = new java.util.HashMap<>();

        /**
         * True for a piece not wanted in the root hall: a lone wall (a wall with a door and nothing behind it), or one built
         * mostly of terracotta or sandstone, or of Nether wood. Stone buildings are fine. Going by its template's blocks.
         */
        private boolean stoneHut(StructureTemplateManager templates, StructurePiece p) {
            Look look = look(templates, p);
            return look != null && look.unwanted();
        }


        /** The template's look, or null when it has none. */
        private Look look(StructureTemplateManager templates, StructurePiece p) {
            if (!(p instanceof PoolElementStructurePiece pe)) {
                return null;
            }
            return look(templates, templateId(pe.getElement()));
        }

        private Look look(StructureTemplateManager templates, String id) {
            return looks.computeIfAbsent(id, k -> {
                net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(k);
                var template = rl == null ? java.util.Optional.<net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate>empty()
                        : templates.get(rl);
                if (template.isEmpty()) {
                    return null;
                }
                net.minecraft.nbt.CompoundTag tag = template.get().save(new net.minecraft.nbt.CompoundTag());
                net.minecraft.nbt.ListTag palette = tag.getList("palette", 10);
                net.minecraft.nbt.ListTag blocks = tag.getList("blocks", 10);
                net.minecraft.nbt.ListTag size = tag.getList("size", 3);
                int sx = size.size() == 3 ? size.getInt(0) : 99, sy = size.size() == 3 ? size.getInt(1) : 99, sz = size.size() == 3 ? size.getInt(2) : 99;
                int clay = 0, nether = 0, built = 0, webs = 0, mud = 0;
                int[] soil = new int[Math.max(1, Math.min(sy, 64))], rim = new int[soil.length];
                int doorY = Integer.MAX_VALUE;
                List<int[]> doors = new ArrayList<>();
                Map<Long, String> cells = new HashMap<>();
                for (int i = 0; i < blocks.size(); i++) {
                    net.minecraft.nbt.CompoundTag at = blocks.getCompound(i);
                    net.minecraft.nbt.CompoundTag state = palette.getCompound(at.getInt("state"));
                    String name = state.getString("Name");
                    if (name.contains("jigsaw")) {                          // what the jigsaw leaves behind (often the doorstep)
                        String fin = at.getCompound("nbt").getString("final_state");
                        name = fin.isEmpty() ? "minecraft:air" : fin.contains("[") ? fin.substring(0, fin.indexOf('[')) : fin;
                    }
                    if (name.equals("minecraft:air") || name.equals("minecraft:cave_air") || name.equals("minecraft:void_air")
                            || name.contains("structure_void") || name.contains("jigsaw")) {
                        continue;                                           // (not "contains air": that took every stair out)
                    }
                    built++;
                    if (name.contains("terracotta") || name.contains("sandstone")) {
                        clay++;
                    }
                    if (name.contains("crimson") || name.contains("warped")) {
                        nether++;
                    }
                    if (name.endsWith("cobweb")) {
                        webs++;
                    }
                    if (name.endsWith(":mud") || name.endsWith("packed_mud") || name.contains("muddy")) {
                        mud++;
                    }
                    net.minecraft.nbt.ListTag pos = at.getList("pos", 3);
                    if (pos.size() != 3) {
                        continue;
                    }
                    int x = pos.getInt(0), y = pos.getInt(1), z = pos.getInt(2);
                    cells.put(BlockPos.asLong(x, y, z), name);
                    if (name.endsWith("_door") && !name.contains("trapdoor") && "lower".equals(state.getCompound("Properties").getString("half"))
) {
                        doors.add(new int[]{x, y, z});
                        doorY = Math.min(doorY, y);
                    }
                    if (y < soil.length && (name.endsWith("dirt") || name.contains("grass_block") || name.contains("podzol")
                            || name.contains("moss_block") || name.contains("dirt_path") || name.endsWith(":mud") || name.endsWith(":water"))) {
                        soil[y]++;
                        if (x == 0 || z == 0 || x == sx - 1 || z == sz - 1) {
                            rim[y]++;                                       // soil out to its edge: ground, not a planter's earth
                        }
                    }
                }
                int ground = 0, best = 0;                                   // the ground layer: its top layer of soil (grass, dirt, a pond's
                for (int y = 0; y < soil.length; y++) {                     // water) that is nearly as wide as the widest, when it has one
                    best = Math.max(best, soil[y]);                         // (a basement goes below it); else the layer under its lowest
                }                                                           // door; else its bottom. Never more than six up.
                boolean soiled = best * 7 >= sx * sz;
                if (soiled) {
                    ground = -1;
                    for (int y = 0; y < soil.length; y++) {
                        if (soil[y] * 10 >= best * 6 && rim[y] > 0) {
                            ground = y;
                        }
                    }
                    soiled = ground >= 0;                                   // soil boxed in (a planter, a flower bed) is not the ground
                    if (!soiled) {
                        ground = 0;
                    }
                }
                if (!soiled) {
                    ground = doorY != Integer.MAX_VALUE && doorY >= 1 ? doorY - 1 : 0;
                }
                if (ground > MAX_BASEMENT) {
                    ground = 0;
                }
                Map<String, Integer> layer = new HashMap<>();               // what the ground layer is mostly made of: under it goes the same
                for (int i = 0; i < blocks.size(); i++) {
                    net.minecraft.nbt.CompoundTag at = blocks.getCompound(i);
                    net.minecraft.nbt.ListTag pos = at.getList("pos", 3);
                    String name = palette.getCompound(at.getInt("state")).getString("Name");
                    if (pos.size() == 3 && pos.getInt(1) == ground && whole(name)) {
                        layer.merge(name, 1, Integer::sum);
                    }
                }
                String block = layer.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("minecraft:dirt");
                if (block.contains("farmland") || block.contains("dirt_path")) {
                    block = "minecraft:dirt";
                }
                int door = -1, gapBest = Integer.MAX_VALUE;
                int[] front = null;                 // which side its front door is on (0 north, 1 east, 2 south, 3 west):
                for (int pass = 0; pass < 2 && door < 0; pass++) {          // the door nearest an edge, just over the ground first, then any
                    for (int[] d : doors) {
                        if (pass == 0 && (d[1] <= ground || d[1] > ground + 3)) {
                            continue;
                        }
                        int[] gap = {d[2], sx - 1 - d[0], sz - 1 - d[2], d[0]};
                        for (int i = 0; i < 4; i++) {
                            if (gap[i] < gapBest) {
                                gapBest = gap[i];
                                door = i;
                                front = d;
                            }
                        }
                    }
                }
                if (front != null && front[1] == ground) {
                    ground = front[1] - 1;                                  // the front door at the ground's own layer: one down was meant
                }
                if (front != null) {                                        // the doorstep stands on the floor: the ground is under it
                    int[][] outward = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
                    for (int out = 1; out <= 3; out++) {                    // steps just out of the door, at the ground's layer
                        String step = cells.get(BlockPos.asLong(front[0] + outward[door][0] * out, front[1] - 1, front[2] + outward[door][1] * out));
                        if (step != null && (step.contains("stairs") || step.contains("slab")) && front[1] - 1 == ground) {
                            ground = front[1] - 2;                          // (-1: the whole building one up, standing on the floor)
                            break;
                        }
                    }
                    search:
                    for (int out = 1; out <= 3; out++) {                    // just out of the door, or a little further (past a sill)
                        for (int drop = 1; drop <= 2; drop++) {             // one or two below the door
                            int qx = front[0] + outward[door][0] * out, qy = front[1] - drop, qz = front[2] + outward[door][1] * out;
                            String step = cells.get(BlockPos.asLong(qx, qy, qz));
                            if (step == null) {
                                continue;
                            }
                            if (doorstep(step) && qy >= ground && !cells.containsKey(BlockPos.asLong(qx, qy - 1, qz))) {   // nothing under it: on the floor
                                ground = Math.min(ground, qy - 1);          // (-1: the whole building one up); never sunk further
                            }
                            break search;
                        }
                    }
                }
                boolean wall = Math.min(sx, sz) <= 2 && Math.max(sx, sz) >= 3;
                boolean unwanted = built > 0 && (wall || clay * 2 > built || nether * 4 > built || webs > 0 || mud * 5 > built);   // cobwebs: abandoned; mud spots
                return new Look(unwanted, ground, block, door, soiled);
            });
        }

        /** A block a doorstep is made of (stairs, a slab, bricks, planks, stone), not the ground's own soil or a plant. */
        private static boolean doorstep(String name) {
            for (String not : new String[]{"dirt", "grass", "podzol", "mycelium", "sand", "gravel", "farmland", "moss", "mud", "snow", "water",
                    "lava", "flower", "fern", "leaves", "carpet", "torch", "lantern", "door", "fence", "wall", "pane", "bars", "rail", "plate", "sign"}) {
                if (name.contains(not)) {
                    return name.contains("sandstone") || name.contains("mud_brick") || name.contains("mossy_cobblestone") || name.contains("mossy_stone_brick");
                }
            }
            return true;
        }

        /** True for a block that fills its space (dirt, stone, planks), not a slab, a fence, a plant. */
        private static boolean whole(String name) {
            for (String not : new String[]{"air", "void", "jigsaw", "slab", "stairs", "fence", "wall", "door", "carpet", "pane", "torch", "lantern",
                    "flower", "sapling", "leaves", "chest", "bed", "sign", "banner", "button", "plate", "rail", "vine", "short_grass", "tall_grass",
                    "fern", "bush", "glass", "water", "lava", "snow", "ladder", "bars", "chain", "candle", "pot", "head", "skull"}) {
                if (name.contains(not)) {
                    return false;
                }
            }
            return true;
        }


        /** A piece that follows the land (a path) laid flat instead: under a tree its land would be the tree's top. */
        private StructurePiece flatten(StructureTemplateManager templates, StructurePiece p) {
            if (!(p instanceof PoolElementStructurePiece pe) || pe.getElement().getProjection() != StructureTemplatePool.Projection.TERRAIN_MATCHING) {
                return p;
            }
            String id = templateId(pe.getElement());
            if (!id.contains(":")) {
                return p;
            }
            StructurePoolElement rigid;
            if (pe.getElement().toString().startsWith("LegacySingle")) {
                rigid = StructurePoolElement.legacy(id).apply(StructureTemplatePool.Projection.RIGID);
            } else {
                rigid = StructurePoolElement.single(id).apply(StructureTemplatePool.Projection.RIGID);
            }
            return new PoolElementStructurePiece(templates, rigid, pe.getPosition(), pe.getGroundLevelDelta(), pe.getRotation(), pe.getBoundingBox(),
                    LiquidSettings.APPLY_WATERLOGGING);
        }

        /**
         * A piece of an underground structure: the structure is laid out, then only the pieces that fit together inside
         * the island (nearest to its middle first) are kept.
         */
        private Footprint embedded(int x, int z, int maxSide, int maxHeight, long seed) {
            if (underground.isEmpty() || maxSide < 16 || maxHeight < 10) {
                return null;
            }
            ServerLevel overworld = level(Realm.OVERWORLD);
            if (overworld == null) {
                return null;
            }
            ChunkGenerator gen = overworld.getChunkSource().getGenerator();
            RandomState rs = overworld.getChunkSource().randomState();
            Holder<Structure> h = underground.get((int) Math.floorMod(seed, underground.size()));
            StructureStart start = h.value().generate(server.registryAccess(), gen, gen.getBiomeSource(), rs, overworld.getStructureManager(), seed,
                    new ChunkPos((originX + x) >> 4, (originZ + z) >> 4), 0, overworld, b -> true);
            if (!start.isValid() || start.getPieces().isEmpty()) {
                return null;
            }
            List<StructurePiece> all = new ArrayList<>(start.getPieces());
            BlockPos middle = all.get(0).getBoundingBox().getCenter();
            all.sort(Comparator.comparingDouble(p -> p.getBoundingBox().getCenter().distSqr(middle)));
            List<StructurePiece> kept = new ArrayList<>();
            BoundingBox union = null;
            for (StructurePiece p : all) {
                BoundingBox b = p.getBoundingBox();
                BoundingBox grown = union == null ? b : BoundingBox.encapsulatingBoxes(List.of(union, b)).orElse(union);
                if (grown.getXSpan() <= maxSide && grown.getZSpan() <= maxSide && grown.getYSpan() <= maxHeight) {
                    kept.add(p);
                    union = grown;
                }
            }
            if (kept.isEmpty()) {
                return null;
            }
            return keep(h.value(), kept, (union.minY() + union.maxY()) / 2, union, id(h));
        }

        private Structure anyStructure() {
            for (List<Holder<Structure>> list : surface.values()) {
                if (!list.isEmpty()) {
                    return list.get(0).value();
                }
            }
            return endCities.isEmpty() ? null : endCities.get(0).value();
        }

        private Footprint keep(Structure structure, List<StructurePiece> pieces, int refY, BoundingBox box, String id) {
            long token = next++;
            planned.put(token, new Planned(structure, new ArrayList<>(pieces), refY, (box.minX() + box.maxX()) / 2, (box.minZ() + box.maxZ()) / 2, id));
            return new Footprint(token, box.getXSpan(), box.getZSpan(), Math.max(1, box.maxY() - refY), id);
        }

        /**
         * Moves every structure the build placed onto its island: its reference point to the spot the build gave, its
         * middle over that spot. Returns them ready to place, chunk by chunk.
         */
        List<StructureStart> realize(List<long[]> placements, int originX, int originY, int originZ) {
            List<StructureStart> out = new ArrayList<>();
            for (long[] p : placements) {
                Planned s = planned.get(p[0]);
                if (s == null) {
                    continue;
                }
                int dx = originX + (int) p[1] - s.centreX(), dy = originY + (int) p[2] - s.refY(), dz = originZ + (int) p[3] - s.centreZ();
                for (StructurePiece piece : s.pieces()) {
                    piece.move(dx, dy, dz);
                }
                ChunkPos chunk = new ChunkPos((originX + (int) p[1]) >> 4, (originZ + (int) p[3]) >> 4);
                out.add(new StructureStart(s.structure(), chunk, 0, new PiecesContainer(s.pieces())));
                for (StructurePiece piece : s.pieces()) {                   // where each building goes, to find it
                    if (piece instanceof PoolElementStructurePiece pe && (GROUND.containsKey(piece) || s.id().startsWith("building:"))) {
                        BoundingBox b = piece.getBoundingBox();
                        FloatingIslandsMod.LOG.info("Floating Islands: placing {} at {} {} {} (to {} {} {})", templateId(pe.getElement()),
                                b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
                    }
                }
            }
            return out;
        }

        Realm realm() {
            return realm;
        }
    }
}
