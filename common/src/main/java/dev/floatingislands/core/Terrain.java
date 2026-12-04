package dev.floatingislands.core;

/**
 * The real land a creation is built on. Heights are relative to the build's ground level: 0 means the same height
 * as the centre, 5 means a hill five blocks higher, -3 a dip. The game side answers from the world; without a
 * game, the land is taken to be perfectly flat.
 */
public interface Terrain {
    /** Height of the top ground block at a column, ignoring trees, plants and water. */
    int height(int x, int z);

    /**
     * The height read exactly for this column. Where a carried island copies the real ground, this is what is used;
     * everywhere else an estimate between sampled columns (height) is close enough and much faster to read.
     */
    default int exact(int x, int z) {
        return height(x, z);
    }

    /** How deep water stands over the ground at a column (0 on dry land): an island over water counts its height from the surface. */
    default int water(int x, int z) {
        return 0;
    }

    /** True when heights come from a real world, so an island can carry the land's own surface up with it. */
    boolean real();

    Terrain FLAT = new Terrain() {
        @Override
        public int height(int x, int z) {
            return 0;
        }

        @Override
        public boolean real() {
            return false;
        }
    };
}
