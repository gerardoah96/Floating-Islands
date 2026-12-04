package dev.floatingislands.mc;

import dev.floatingislands.core.SpawnSettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Lays out our own village for a floating village, the way the game lays out its villages. The game's villages and
 * every mod's village styles are on the game's village list; this picks one and asks the game to lay it out.
 *
 * The only check is the biome: the style is picked at random among those that suit the biome at the spot (now and
 * then, on purpose, one that does not; and a random one when none does). Ruins and abandoned villages that mods put on
 * the village list (like Oh The Biomes We've Gone's Forgotten Village) are never used, nor styles in villageBlacklist.
 * The village is then always made: on the real land if that works, otherwise on a perfectly flat stand-in world at the
 * same height (so the style's own rules about the land pass), and the island gets a flat top for it.
 */
final class VillageLayout {
    private static final String[] NOT_VILLAGES = {"ruin", "abandon", "forgotten", "destroyed", "broken", "derelict", "haunted"};

    /**
     * A laid-out village: its pieces (not placed yet), which style it is, whether it was laid out on flat land, and the
     * biome to paint its island with (one its style belongs in, when the land's own does not suit it), or null.
     */
    record Choice(StructureStart start, String style, boolean flat, String paint) {
    }

    /** True for a Cobblemon village style (Brocraft's Cobblemon Additions, CobbleTowns and the like). */
    static boolean cobble(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        return (s.startsWith("bca:") || s.contains("cobble")) && !s.contains("witch") && !s.contains("hut");
    }

    /**
     * Every village style: the game's village list, plus the Cobblemon add-ons' own lists (Brocraft's add-on keeps its
     * villages under bca:villages), without ruins or blacklisted styles. When any Cobblemon style is installed, only
     * those: a floating village is then always a Cobblemon village.
     */
    static List<Holder<Structure>> styles(MinecraftServer server, SpawnSettings settings) {
        Registry<Structure> registry = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder<Structure>> villages = new ArrayList<>();
        java.util.function.Consumer<Holder<Structure>> add = h -> {
            String id = GameStructureCatalog.id(h);
            if (real(id) && !blacklisted(id, settings) && !villages.contains(h) && !id.contains("witch")) {
                villages.add(h);
            }
        };
        registry.getTagOrEmpty(StructureTags.VILLAGE).forEach(add);
        registry.getTagOrEmpty(net.minecraft.tags.TagKey.create(Registries.STRUCTURE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("bca", "villages")))
                .forEach(add);
        for (var entry : registry.entrySet()) {                             // other Cobblemon towns, found by name
            String id = entry.getKey().location().toString();
            if (cobble(id) && (id.contains("village") || id.contains("town"))) {
                registry.getHolder(entry.getKey()).ifPresent(add);
            }
        }
        villages.sort(Comparator.comparing(GameStructureCatalog::id));      // the same order every time, then shuffled by the seed
        List<Holder<Structure>> cobble = villages.stream().filter(h -> cobble(GameStructureCatalog.id(h))).toList();
        return cobble.isEmpty() ? villages : new ArrayList<>(cobble);
    }

    /** Village styles the root hall's town never uses: the styles he left out, and ice. */
    private static final java.util.regex.Pattern NOT_FOR_TOWN = java.util.regex.Pattern.compile("crimson|warped|badlands|ocean|forgotten|ice|snow|igloo");

    /**
     * Every village style, the game's and every mod's (not only Cobblemon ones), without ruins, blacklisted styles or
     * the ones the root hall's town leaves out: for the town's forest villages.
     */
    static List<Holder<Structure>> allStyles(MinecraftServer server, SpawnSettings settings) {
        Registry<Structure> registry = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder<Structure>> villages = new ArrayList<>();
        java.util.function.Consumer<Holder<Structure>> add = h -> {
            String id = GameStructureCatalog.id(h);
            if (real(id) && !blacklisted(id, settings) && !villages.contains(h) && !id.contains("witch")
                    && !NOT_FOR_TOWN.matcher(id.toLowerCase(Locale.ROOT)).find()) {
                villages.add(h);
            }
        };
        registry.getTagOrEmpty(StructureTags.VILLAGE).forEach(add);
        registry.getTagOrEmpty(net.minecraft.tags.TagKey.create(Registries.STRUCTURE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("bca", "villages")))
                .forEach(add);
        for (var entry : registry.entrySet()) {                             // villages found by name (mods that keep their own lists)
            String id = entry.getKey().location().toString();
            if (id.contains("village") || cobble(id) && id.contains("town")) {
                registry.getHolder(entry.getKey()).ifPresent(add);
            }
        }
        villages.sort(Comparator.comparing(GameStructureCatalog::id));
        return villages;
    }

    /**
     * The forest and wooded biomes the game and mods have (by the game's forest and taiga tags, and by name: forest,
     * wood, grove, taiga), each with the village styles that spawn in it: a mod's or data pack's first, the game's own
     * only where no other does.
     */
    private static final java.util.regex.Pattern SNOWY = java.util.regex.Pattern.compile("snow|frozen|ice|icy|wintry|winter|frost|glacial|tundra|arctic|boreal_snow");

    static Map<Holder<Biome>, List<Holder<Structure>>> forestVillages(MinecraftServer server, SpawnSettings settings) {
        Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        List<Holder<Structure>> styles = allStyles(server, settings);
        Map<Holder<Biome>, List<Holder<Structure>>> out = new java.util.LinkedHashMap<>();
        List<Holder.Reference<Biome>> all = new ArrayList<>(biomes.holders().toList());
        all.sort(Comparator.comparing(h -> h.key().location().toString()));
        for (Holder.Reference<Biome> b : all) {
            String name = b.key().location().getPath();
            boolean wooded = b.is(net.minecraft.tags.BiomeTags.IS_FOREST) || b.is(net.minecraft.tags.BiomeTags.IS_TAIGA)
                    || name.contains("forest") || name.contains("wood") || name.contains("grove") || name.contains("taiga");
            if (!wooded || SNOWY.matcher(name).find() || b.value().getBaseTemperature() < 0.15f) {   // no snowy forests
                continue;
            }
            List<Holder<Structure>> mods = new ArrayList<>(), game = new ArrayList<>();
            for (Holder<Structure> s : styles) {
                if (s.value().biomes().contains(b)) {
                    (GameStructureCatalog.id(s).startsWith("minecraft:") ? game : mods).add(s);
                }
            }
            if (!mods.isEmpty() || !game.isEmpty()) {
                out.put(b, mods.isEmpty() ? game : mods);
            }
        }
        return out;
    }

    /** The styles' names, for the structures command. */
    static List<String> styleIds(MinecraftServer server, SpawnSettings settings) {
        return styles(server, settings).stream().map(GameStructureCatalog::id).toList();
    }

    /**
     * The styles for the continent's root hall, best first: a Cobblemon default (large, then medium) style, any other
     * Cobblemon style, or the game's plains village.
     */
    static List<Holder<Structure>> hallStyles(MinecraftServer server, SpawnSettings settings) {
        List<Holder<Structure>> all = new ArrayList<>(styles(server, settings));
        all.sort(Comparator.comparingInt((Holder<Structure> h) -> {
            String id = GameStructureCatalog.id(h);
            int rank = id.contains("default") || id.contains("plains") ? 0 : 4;
            return rank + (id.contains("large") ? 0 : id.contains("mid") ? 1 : id.contains("small") ? 3 : 2);
        }).thenComparing(GameStructureCatalog::id));
        return all;
    }

    private VillageLayout() {
    }

    /** The village for a spot, or null only if there is no village style at all. */
    static Choice plan(ServerLevel level, ChunkGenerator generator, RandomState random, LevelHeightAccessor heights, int x, int y, int z, long seed,
                       SpawnSettings settings) {
        List<Holder<Structure>> villages = styles(level.getServer(), settings);
        if (villages.isEmpty()) {
            return null;
        }
        boolean cobble = villages.stream().anyMatch(h -> cobble(GameStructureCatalog.id(h)));
        Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), random.sampler());
        java.util.Random roll = new java.util.Random(seed ^ 0x7111A6EL);
        List<Holder<Structure>> suited = new ArrayList<>(), others = new ArrayList<>();
        for (Holder<Structure> v : villages) {
            (v.value().biomes().contains(biome) ? suited : others).add(v);
        }
        Collections.shuffle(suited, roll);
        Collections.shuffle(others, roll);
        java.util.Comparator<Holder<Structure>> bigFirst = java.util.Comparator.comparingInt(h -> {   // the large layouts first: they fill an island
            String id = GameStructureCatalog.id(h);
            return id.contains("large") ? 0 : id.contains("mid") || id.contains("medium") ? 1 : id.contains("small") ? 3 : 2;
        });
        suited.sort(bigFirst);
        others.sort(bigFirst);
        List<Holder<Structure>> order = new ArrayList<>();
        String paint = null;
        if (cobble && suited.isEmpty() && !others.isEmpty()) {              // no Cobblemon style suits the land: the island gets one that does
            paint = others.get(0).value().biomes().stream().findFirst().flatMap(Holder::unwrapKey).map(k -> k.location().toString()).orElse(null);
            Holder<Biome> painted = others.get(0).value().biomes().stream().findFirst().orElse(null);
            if (painted != null) {
                biome = painted;
            }
        }
        if (!cobble && !suited.isEmpty() && !others.isEmpty() && roll.nextDouble() < settings.villageForeignStyleChance) {
            order.add(others.get(0));                                       // now and then a style from somewhere else
        }
        order.addAll(suited);
        order.addAll(others);
        Holder<Structure> chosen = order.get(0);
        for (int i = 0; i < Math.min(3, order.size()); i++) {               // on the real land, if the style takes it
            Holder<Structure> h = order.get(i);
            if (i > 0 && suited.isEmpty()) {
                break;                                                      // (a painted island's village still takes the real land's hills)
            }
            StructureStart start = h.value().generate(level.registryAccess(), generator, generator.getBiomeSource(), random, level.getStructureManager(),
                    seed, new ChunkPos(x >> 4, z >> 4), 0, heights, b -> true);
            if (start.isValid()) {
                return new Choice(start, GameStructureCatalog.id(h), false, paint);
            }
            if (i == 0) {
                chosen = h;
            }
        }
        ChunkGenerator flat = flat(level, biome, y, heights);                // otherwise on flat land at the same height
        if (flat != null) {
            for (int i = 0; i < Math.min(4, order.size()); i++) {
                Holder<Structure> h = i == 0 ? chosen : order.get(i);
                StructureStart start = h.value().generate(level.registryAccess(), flat, flat.getBiomeSource(), random, level.getStructureManager(),
                        seed + i, new ChunkPos(x >> 4, z >> 4), 0, heights, b -> true);
                if (start.isValid()) {
                    return new Choice(start, GameStructureCatalog.id(h), true, paint);
                }
            }
        }
        return null;
    }

    /** True for real villages: not ruins or abandoned ones that a mod put on the village list. */
    static boolean real(String id) {
        String path = id.toLowerCase(Locale.ROOT);
        for (String w : NOT_VILLAGES) {
            if (path.contains(w)) {
                return false;
            }
        }
        return true;
    }

    private static boolean blacklisted(String id, SpawnSettings s) {
        for (String b : s.villageBlacklist) {
            String rule = b.trim().toLowerCase(Locale.ROOT);
            if (rule.equals(id) || rule.endsWith(":*") && id.startsWith(rule.substring(0, rule.length() - 1))) {
                return true;
            }
        }
        return false;
    }

    /** A perfectly flat stand-in world with its grass at height y, in the given biome, for laying a village out on. */
    static ChunkGenerator flat(ServerLevel level, Holder<Biome> biome, int y, LevelHeightAccessor heights) {
        try {
            var access = level.registryAccess();
            FlatLevelGeneratorSettings base = FlatLevelGeneratorSettings.getDefault(access.lookupOrThrow(Registries.BIOME),
                    access.lookupOrThrow(Registries.STRUCTURE_SET), access.lookupOrThrow(Registries.PLACED_FEATURE));
            int stone = Math.max(1, y - heights.getMinBuildHeight() - 3);
            List<FlatLayerInfo> layers = List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(stone, Blocks.STONE),
                    new FlatLayerInfo(2, Blocks.DIRT), new FlatLayerInfo(1, (Block) Blocks.GRASS_BLOCK));
            return new FlatLevelSource(base.withBiomeAndLayers(layers, Optional.empty(), biome));
        } catch (RuntimeException e) {
            FloatingIslandsMod.LOG.warn("Could not make flat land for a floating village: {}", e.toString());
            return null;
        }
    }
}
