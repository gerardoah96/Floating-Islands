package dev.floatingislands.core;

/**
 * Paints ship-anchor chain along a path. Links alternate, one lying flat and the next on edge, each passing
 * through the hole of its neighbours.
 */
public final class ChainPainter {
    public static final String METAL = "polished_blackstone", RUST = "waxed_exposed_copper";
    private static final int RUST_EVERY = 5;

    private ChainPainter() {
    }

    /** Paints the chain and returns how many links it has. With snapped set, the last link is a broken half. */
    public static int paint(BlockBuffer buffer, Polyline path, LinkSpec spec, boolean snapped) {
        double end = path.length() - spec.pitch() / 2.0 + 1e-6;
        int count = 0;
        for (double s = spec.pitch() / 2.0; s <= end; s += spec.pitch()) {
            count++;
        }
        int n = 0;
        for (double s = spec.pitch() / 2.0; s <= end; s += spec.pitch(), n++) {
            double[] a = path.at(Math.max(s - 2, 0)), b = path.at(Math.min(s + 2, path.length()));
            double[] tangent = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
            String block = n % RUST_EVERY == RUST_EVERY - 1 ? RUST : METAL;
            link(buffer, path.at(s), tangent, n % 2 == 0, spec, block, snapped && n == count - 1);
        }
        return count;
    }

    private static void link(BlockBuffer buffer, double[] c, double[] tangent, boolean flat, LinkSpec spec, String block, boolean half) {
        double[] t = unit(tangent);
        double[] v = {-t[1] * t[0], 1 - t[1] * t[1], -t[1] * t[2]};        // "up", made square to the chain
        if (len(v) < 1e-3) {                                               // the chain is vertical: any sideways axis will do
            v = new double[]{-t[2] * t[0], -t[2] * t[1], 1 - t[2] * t[2]};
        }
        v = unit(v);
        double[] s = {t[1] * v[2] - t[2] * v[1], t[2] * v[0] - t[0] * v[2], t[0] * v[1] - t[1] * v[0]};
        int r = (int) Math.ceil(Math.hypot(spec.length() / 2.0, spec.width() / 2.0)) + 2;
        int bx = (int) Math.floor(c[0]), by = (int) Math.floor(c[1]), bz = (int) Math.floor(c[2]);
        for (int x = bx - r; x <= bx + r; x++) {
            for (int y = by - r; y <= by + r; y++) {
                for (int z = bz - r; z <= bz + r; z++) {
                    double px = x - c[0], py = y - c[1], pz = z - c[2];
                    double along = px * t[0] + py * t[1] + pz * t[2];
                    double side = px * s[0] + py * s[1] + pz * s[2], up = px * v[0] + py * v[1] + pz * v[2];
                    if (!flat) {
                        double swap = side;
                        side = up;
                        up = swap;
                    }
                    boolean ring = within(spec.length(), along) && within(spec.width(), side) && within(spec.thick(), up);
                    boolean hole = within(spec.holeLength(), along) && within(spec.holeWidth(), side);
                    if (ring && !hole && !(half && along >= spec.length() * 0.12)) {
                        buffer.set(x, y, z, block);
                    }
                }
            }
        }
    }

    private static boolean within(double width, double q) {
        return q >= -width / 2 && q < width / 2;
    }

    private static double len(double[] a) {
        return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
    }

    private static double[] unit(double[] a) {
        double l = Math.max(1e-9, len(a));
        return new double[]{a[0] / l, a[1] / l, a[2] / l};
    }
}
