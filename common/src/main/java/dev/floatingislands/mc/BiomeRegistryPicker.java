package dev.floatingislands.mc;

import dev.floatingislands.core.BiomePicker;
import dev.floatingislands.core.BiomeStyle;
import dev.floatingislands.core.Rng;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

/**
 * Picks random biomes from what the world can actually make right now: every biome its generator lists, which
 * includes biomes added by other mods. Oceans, rivers and beaches are left out (a dome holds land). Each biome's look
 * (top block, plants, trees) is worked out from its tags and climate, so modded biomes get a sensible look; the
 * dome's real biome is then changed to it, so its colours, weather and mobs are that biome's.
 */
final class BiomeRegistryPicker implements BiomePicker {
    private final List<BiomeStyle> styles = new ArrayList<>();

    BiomeRegistryPicker(Set<Holder<Biome>> possible) {
        List<Holder<Biome>> sorted = new ArrayList<>(possible);
        sorted.sort(Comparator.comparing(h -> h.unwrapKey().map(k -> k.location().toString()).orElse("")));   // same order every time
        for (Holder<Biome> h : sorted) {
            if (h.unwrapKey().isEmpty() || is(h, "minecraft", "is_ocean") || is(h, "minecraft", "is_deep_ocean") || is(h, "minecraft", "is_river")
                    || is(h, "minecraft", "is_beach") || is(h, "c", "is_aquatic") || is(h, "c", "is_void")
                    || h.unwrapKey().get().location().getPath().contains("void")) {
                continue;
            }
            styles.add(style(h));
        }
        if (styles.isEmpty()) {
            styles.add(BiomePicker.DEFAULT.pick(new Rng(0)));
        }
    }

    @Override
    public BiomeStyle pick(Rng rng) {
        return styles.get(rng.range(0, styles.size() - 1));
    }

    int size() {
        return styles.size();
    }

    private static boolean is(Holder<Biome> h, String namespace, String path) {
        return h.is(TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(namespace, path)));
    }

    /** A biome's look, from its tags first, then words in its name, then its temperature and rain. */
    private static BiomeStyle style(Holder<Biome> h) {
        String id = h.unwrapKey().get().location().toString(), name = id.toLowerCase(Locale.ROOT);
        float t = h.value().getBaseTemperature();
        boolean rain = h.value().hasPrecipitation();
        String[] flowers = {"short_grass", "short_grass", "dandelion", "poppy", "oxeye_daisy", "cornflower", "azure_bluet"};
        if (is(h, "minecraft", "is_nether") || is(h, "c", "is_nether") || name.contains("nether") || name.contains("crimson") || name.contains("warped")) {
            boolean warped = name.contains("warped"), crimson = name.contains("crimson");
            return new BiomeStyle(id, warped ? "warped_nylium" : crimson ? "crimson_nylium" : name.contains("soul") ? "soul_soil" : "netherrack",
                    "netherrack", new String[]{warped ? "warped_roots" : "crimson_roots", warped ? "warped_fungus" : "crimson_fungus"},
                    warped ? "warped" : crimson ? "crimson" : null, false, false, warped || crimson ? 0.6 : 0, 0.3);
        }
        if (is(h, "minecraft", "is_end") || is(h, "c", "is_end") || name.contains("end_")) {
            return new BiomeStyle(id, "end_stone", "end_stone", new String[]{"chorus_flower[age=5]"}, null, false, false, 0, 0.03);
        }
        if (is(h, "c", "is_mushroom") || name.contains("mushroom")) {
            return new BiomeStyle(id, "mycelium", "dirt", new String[]{"red_mushroom", "brown_mushroom"}, null, false, false, 0, 0.15);
        }
        if (is(h, "minecraft", "is_badlands") || is(h, "c", "is_badlands") || name.contains("badlands") || name.contains("mesa")) {
            return new BiomeStyle(id, "red_sand", "orange_terracotta", new String[]{"dead_bush"}, null, true, false, 0.3, 0.05);
        }
        if (is(h, "c", "is_desert") || name.contains("desert") || name.contains("dune") || t >= 1.5f && !rain) {
            return new BiomeStyle(id, "sand", "sandstone", new String[]{"dead_bush"}, null, true, false, 0.5, 0.06);
        }
        if (is(h, "c", "is_snowy") || is(h, "c", "is_icy") || t < 0.15f || name.contains("snow") || name.contains("frozen") || name.contains("ice")) {
            boolean trees = is(h, "minecraft", "is_taiga") || is(h, "minecraft", "is_forest") || name.contains("taiga") || name.contains("grove");
            return new BiomeStyle(id, "grass_block[snowy=true]", "dirt", new String[]{"fern"}, trees ? "spruce" : null, false, true,
                    trees ? 0.8 : 0, 0.05);
        }
        if (is(h, "minecraft", "is_jungle") || is(h, "c", "is_jungle") || name.contains("jungle") || name.contains("bamboo") || name.contains("tropic")) {
            return new BiomeStyle(id, "grass_block", "dirt", new String[]{"fern", "short_grass", "short_grass", "bamboo"}, "jungle", false, false, 1.2, 0.5);
        }
        if (is(h, "c", "is_swamp") || name.contains("swamp") || name.contains("marsh") || name.contains("bog") || name.contains("mangrove")) {
            return new BiomeStyle(id, "grass_block", "mud", new String[]{"blue_orchid", "short_grass", "fern"}, name.contains("mangrove") ? "mangrove" : "oak",
                    false, false, 0.5, 0.35);
        }
        if (is(h, "minecraft", "is_savanna") || is(h, "c", "is_savanna") || name.contains("savanna") || name.contains("steppe")) {
            return new BiomeStyle(id, "grass_block", "coarse_dirt", new String[]{"short_grass", "short_grass", "short_grass"}, "acacia", false, false, 0.3, 0.45);
        }
        if (name.contains("cherry") || name.contains("blossom") || name.contains("sakura")) {
            return new BiomeStyle(id, "grass_block", "dirt", new String[]{"pink_petals[flower_amount=4,facing=north]", "short_grass"}, "cherry", false, false,
                    0.7, 0.45);
        }
        if (is(h, "minecraft", "is_taiga") || is(h, "c", "is_taiga") || name.contains("taiga") || name.contains("pine") || name.contains("conifer")) {
            return new BiomeStyle(id, "podzol", "dirt", new String[]{"fern", "fern", "sweet_berry_bush[age=3]"}, "spruce", false, false, 0.9, 0.3);
        }
        if (is(h, "minecraft", "is_forest") || is(h, "c", "is_forest") || name.contains("forest") || name.contains("wood")) {
            String wood = name.contains("birch") ? "birch" : name.contains("dark") ? "dark_oak" : "oak";
            return new BiomeStyle(id, "grass_block", "dirt", flowers, wood, false, false, 1.0, 0.35);
        }
        if (name.contains("meadow") || name.contains("flower") || is(h, "c", "is_floral")) {
            return new BiomeStyle(id, "grass_block", "dirt", flowers, "birch", false, false, 0.15, 0.6);
        }
        if (is(h, "minecraft", "is_mountain") || is(h, "c", "is_mountain") || name.contains("peak") || name.contains("slope") || name.contains("stony")) {
            return new BiomeStyle(id, "stone", "stone", new String[]{"short_grass"}, null, false, false, 0, 0.05);
        }
        return new BiomeStyle(id, "grass_block", "dirt", flowers, "oak", false, false, 0.35, 0.4);
    }
}
