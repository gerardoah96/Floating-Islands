package dev.floatingislands.core;

/**
 * Structures that come from the game or other mods rather than from this generator: a temple, a Nether fortress, an
 * End city, a Pokémon Center. The generator only needs to know how much room one takes, so it can size the island
 * under it; the game side plans the structure itself, keeps it under a token, and places it where the build says.
 */
public interface GameStructures {
    /** What kind of structure is wanted. */
    enum Kind {
        /** A structure that stands on the land (a temple, a ruined portal, a Nether fortress piece...). */
        SURFACE,
        /** One building from a mod's village: a Pokémon Center or a shop. */
        SHOP,
        /** A piece of an underground structure (a stronghold, a mineshaft) set inside an island's rock. */
        EMBEDDED,
        /** A whole End city. */
        END_CITY,
        /** A structure that stands on the land and looks industrial (a mine, a factory, a forge...), round a tiered village. */
        INDUSTRIAL,
        /** One building from a mod's village: a Pokémon Center (any shop building if there is none). */
        CENTER,
        /** One building from a mod's village: a store, like a Poké Mart (any shop building if there is none). */
        STORE,
        /** One building from a mod's village: a department store (a store if there is none). */
        DEPARTMENT,
        /** One house from a village (a mod's, or the game's own). */
        HOUSE
    }

    /** Which pieces of a village to keep: their rectangle, relative to the village's centre, must pass. */
    interface Fits {
        boolean ok(int minX, int minZ, int maxX, int maxZ);
    }

    /**
     * The room a planned structure takes: its token, its size across, how high it stands above its reference point, and
     * which structure it is (its id, so a large island can keep count of each one).
     */
    record Footprint(long token, int sizeX, int sizeZ, int height, String id) {
    }

    /**
     * Plans a structure for an island centred at (x, z) relative to the build's centre, or returns null if none fits.
     *
     * @param home      the world the structure comes from
     * @param maxSide   the widest it may be
     * @param maxHeight the tallest it may be
     */
    Footprint plan(Kind kind, Realm home, int x, int z, int maxSide, int maxHeight, long seed);

    /**
     * As {@link #plan(Kind, Realm, int, int, int, int, long)}, turned so its door faces one way (0 north, 1 east,
     * 2 south, 3 west) when its door can be found.
     */
    default Footprint plan(Kind kind, Realm home, int x, int z, int maxSide, int maxHeight, long seed, int facing) {
        return plan(kind, home, x, z, maxSide, maxHeight, seed);
    }

    /**
     * A whole village, laid out on flat land (a Cobblemon village style when one is installed), keeping only its pieces
     * that fit; it is placed with its centre and ground at the spot a placement gives. Null if there is none.
     */
    default Footprint village(int x, int z, int maxSide, int maxHeight, long seed, Fits fits) {
        return null;
    }

    /** True if the building planned under this token brings its own staff (a mod's Nurse Joy or shopkeeper). */
    default boolean staffed(long token) {
        return false;
    }

    /** Without the game (the checks): no structures. */
    GameStructures NONE = (kind, home, x, z, maxSide, maxHeight, seed) -> null;
}
