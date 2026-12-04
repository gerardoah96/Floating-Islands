package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * What stands on an island. "height" is how many blocks the structure needs above the island top, and "minHeight"
 * is the least it can be cut down to (a keep may lose two floors). Types that are not ported yet are listed so the
 * command can show them, but cannot be picked.
 */
public enum IslandType {
    BLANK(null, "Blank island", "nothing on top, for your own builds", 0, 0, true),
    LAKE(IslandClass.LARGE, "Large lake", "a deep lake with sand, gravel and clay, and trees on the side", 12, 12, true),
    KEEP(IslandClass.LARGE, "Castle and keep", "the castle, keep, outer wall and four domes", 191, 163, true),
    FLOATING_VILLAGE(IslandClass.LARGE, "Floating village", "our own village, laid out on the real land and carried up with it", 32, 32, true),
    WORLD_TREE(IslandClass.LARGE, "World tree", "spiralling trunks round a hollow trunk, a vast canopy, roots through the island", 90, 50, true),
    VILLAGE(IslandClass.LARGE, "Tiered village", "dystopian streets, up to 3 decks of houses above, rooms cut into the island", 48, 20, true),
    RESEARCH_TOWER(IslandClass.LARGE, "Research tower", "a lab on every floor, an observatory dome and a tesla spire", 100, 60, true),
    WHITE_FOREST(IslandClass.LARGE, "White forest", "tall white trees with twisted trunks and round, puffy crowns", 74, 44, true),
    WATERFALL_LAKE(IslandClass.LARGE, "Waterfall lake", "a high island whose lake spills off four sides onto four medium islands", 6, 6, true),
    END_CITY(IslandClass.LARGE, "End city", "a whole End city on an End island (from the game, or a mod that changes it)", 90, 90, true),
    STRUCTURE(null, "Game or mod structure", "a structure from the game or another mod that fits on an island here", 40, 20, true),
    ORE(IslandClass.SMALL, "Ore island", "a chunk of deep ground with ore veins through it (vanilla, Cobblemon and modded ores)", 0, 0, true, 8),
    SHOP(IslandClass.SMALL, "Pok\u00e9mon Center or shop", "one building from a mod's village (a Pok\u00e9mon Center or a shop), when installed", 16, 12, true, 12),
    HALL(IslandClass.SMALL, "Hall", "three floors, arched windows, a spiral stair and a pyramid roof", 27, 27, true, 16),
    COTTAGE(IslandClass.SMALL, "Cottage", "a timber cottage with a chimney, a yard fence and a tree", 12, 12, true, 14),
    GARDEN(IslandClass.SMALL, "Garden", "a pond with lily pads, trees, flowers and lanterns", 9, 9, true, 10),
    SHRINE(IslandClass.SMALL, "Shrine", "a ring of pillars round a glowing centre", 10, 10, true, 10),
    WINDMILL(IslandClass.SMALL, "Windmill", "removed in 0.6.1 (kept only so old settings still read)", 24, 12, false, 12),
    WORKSHOP(IslandClass.SMALL, "Workshop", "a steampunk brick workshop with a smokestack and a copper gear", 19, 19, true, 12),
    RUIN(IslandClass.SMALL, "Ruin", "a broken hall with rubble", 14, 14, true, 16),
    BIOME(IslandClass.SMALL, "Biome island", "a piece of another biome (random, modded ones too)", 14, 14, true, 8),
    OBSERVATORY(IslandClass.SMALL, "Observatory", "a small domed observatory with a telescope", 14, 14, true, 12),
    LIGHTHOUSE(IslandClass.SMALL, "Lighthouse", "a striped tower with a lamp room", 27, 27, true, 10),
    FARM(IslandClass.SMALL, "Small farm", "crops, water channels, a scarecrow and hay", 7, 7, true, 12),
    SHIPWRECK(IslandClass.SMALL, "Shipwreck", "a tilted, broken hull with a snapped mast", 15, 15, true, 14),
    MINE(IslandClass.SMALL, "Mine entrance", "a timber frame, rails and stairs down into the island", 8, 8, true, 10),
    BRIDGE_RUIN(IslandClass.SMALL, "Bridge ruin", "a broken stone arch out over the edge", 12, 12, true, 10),
    LIBRARY_RUIN(IslandClass.SMALL, "Ruined library", "a half-fallen hall of bookshelves", 12, 12, true, 14),
    HERMIT_TOWER(IslandClass.SMALL, "Hermit tower", "a thin stone tower with a room and campfire on top", 30, 30, true, 8);

    /** The class this type belongs to, or null if it fits both. */
    public final IslandClass islandClass;
    public final String label, note;
    public final int height, minHeight;
    public final boolean implemented;
    /** The smallest island side this type fits on. */
    public final int minSide;

    /** True for types whose building comes from the game (a structure, a shop) rather than from this mod's generator. */
    public boolean fromGame() {
        return this == STRUCTURE || this == SHOP || this == END_CITY || this == FLOATING_VILLAGE;
    }

    IslandType(IslandClass islandClass, String label, String note, int height, int minHeight, boolean implemented) {
        this(islandClass, label, note, height, minHeight, implemented, 0);
    }

    IslandType(IslandClass islandClass, String label, String note, int height, int minHeight, boolean implemented, int minSide) {
        this.minSide = minSide;
        this.islandClass = islandClass;
        this.label = label;
        this.note = note;
        this.height = height;
        this.minHeight = minHeight;
        this.implemented = implemented;
    }

    public boolean fits(IslandClass cls) {
        return islandClass == null || islandClass == cls;
    }

    public static List<IslandType> forClass(IslandClass cls) {
        List<IslandType> out = new ArrayList<>();
        for (IslandType t : values()) {
            if (t.fits(cls)) {
                out.add(t);
            }
        }
        return out;
    }

    public static IslandType byName(String name) {
        for (IslandType t : values()) {
            if (t.name().equalsIgnoreCase(name)) {
                return t;
            }
        }
        return null;
    }
}
