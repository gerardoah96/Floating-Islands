package dev.floatingislands.core;

/** The size of one chain link: a rectangular ring with a hole, in blocks. */
public record LinkSpec(int length, int width, int bar, int thick, int pitch) {
    public static final LinkSpec BIG = new LinkSpec(10, 6, 2, 2, 6);       // large-island chains
    public static final LinkSpec SMALL = new LinkSpec(5, 3, 1, 1, 3);      // small-island chains

    public int holeLength() {
        return length - 2 * bar;
    }

    public int holeWidth() {
        return width - 2 * bar;
    }
}
