package dev.floatingislands.core;

/** Solid shapes painted straight into a block buffer: balls and thick tubes. */
final class Shapes {
    private Shapes() {
    }

    /** A solid ball; with onlyEmpty set it fills only cells nothing else holds yet. */
    static void ball(BlockBuffer b, double x, double y, double z, double r, String block, boolean onlyEmpty) {
        int rr = (int) Math.ceil(r);
        for (int dx = -rr; dx <= rr; dx++) {
            for (int dy = -rr; dy <= rr; dy++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    int bx = (int) Math.round(x) + dx, by = (int) Math.round(y) + dy, bz = (int) Math.round(z) + dz;
                    if ((bx - x) * (bx - x) + (by - y) * (by - y) + (bz - z) * (bz - z) <= r * r && !(onlyEmpty && b.get(bx, by, bz) != null)) {
                        b.set(bx, by, bz, block);
                    }
                }
            }
        }
    }

    /** A thick line from a to b, its radius going from r0 to r1. */
    static void tube(BlockBuffer b, double[] a, double[] c, double r0, double r1, String block) {
        double len = Math.sqrt(Math.pow(c[0] - a[0], 2) + Math.pow(c[1] - a[1], 2) + Math.pow(c[2] - a[2], 2));
        int n = Math.max(1, (int) Math.ceil(len * 2));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            ball(b, a[0] + (c[0] - a[0]) * t, a[1] + (c[1] - a[1]) * t, a[2] + (c[2] - a[2]) * t, r0 + (r1 - r0) * t, block, false);
        }
    }

    /** The compass word for a direction. */
    static String facing(double dx, double dz) {
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
    }
}
