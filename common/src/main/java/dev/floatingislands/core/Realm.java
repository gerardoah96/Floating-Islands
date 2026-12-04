package dev.floatingislands.core;

/**
 * The kind of world an island is in, which decides what it is made of: the overworld (grass, dirt, stone,
 * deepslate), the Nether (netherrack, blackstone, basalt, soul soil) or the End (end stone).
 */
public enum Realm {
    OVERWORLD("grass_block", "dirt", "stone", "deepslate", new String[]{"coarse_dirt", "clay", "mud", "rooted_dirt", "gravel"},
            new String[]{"andesite", "tuff", "cobblestone", "gravel", "deepslate", "andesite", "tuff", "diorite", "granite", "calcite",
                    "dripstone_block"},
            new String[]{"tuff", "cobbled_deepslate", "stone", "tuff", "smooth_basalt", "deepslate"}),
    NETHER("netherrack", "netherrack", "netherrack", "blackstone", new String[]{"soul_soil", "netherrack", "gravel"},
            new String[]{"basalt", "blackstone", "soul_soil", "magma_block", "netherrack", "basalt", "nether_quartz_ore"},
            new String[]{"basalt", "polished_blackstone", "netherrack", "gilded_blackstone"}),
    END("end_stone", "end_stone", "end_stone", "end_stone", new String[]{"end_stone"},
            new String[]{"end_stone_bricks", "end_stone", "obsidian", "end_stone"},
            new String[]{"end_stone", "obsidian", "purpur_block"});

    public final String top, soil, stone, deep;
    final String[] soilSwaps, stoneSwaps, deepSwaps;

    Realm(String top, String soil, String stone, String deep, String[] soilSwaps, String[] stoneSwaps, String[] deepSwaps) {
        this.top = top;
        this.soil = soil;
        this.stone = stone;
        this.deep = deep;
        this.soilSwaps = soilSwaps;
        this.stoneSwaps = stoneSwaps;
        this.deepSwaps = deepSwaps;
    }

    /** What grows back over an old crater floor. */
    public String regrowth(boolean rare) {
        return switch (this) {
            case OVERWORLD -> rare ? "moss_block" : "grass_block";
            case NETHER -> rare ? "crimson_nylium" : "netherrack";
            case END -> "end_stone";
        };
    }
}
