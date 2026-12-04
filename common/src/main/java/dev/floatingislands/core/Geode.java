package dev.floatingislands.core;

/** The glowing floatstone that keeps an island aloft: a thin crystal shell with a copper flange round its middle. */
public final class Geode {
    private static final String[] SHELL = {"amethyst_block", "amethyst_block", "amethyst_block", "amethyst_block", "amethyst_block",
            "amethyst_block", "glowstone", "glowstone", "glowstone", "sea_lantern"};

    private Geode() {
    }

    public static void paint(BlockBuffer buffer, int cx, int cy, int cz, double r, Rng rng) {
        int reach = (int) Math.ceil(r) + 2;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dy = -reach; dy <= reach; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz), flat = Math.hypot(dx, dz);
                    if (d > r - 1.3 && d <= r) {
                        buffer.set(cx + dx, cy + dy, cz + dz, rng.pick(SHELL));
                    } else if (dy == 0 && flat > r && flat <= r + 1.2) {
                        buffer.set(cx + dx, cy + dy, cz + dz, "waxed_exposed_copper");
                    }
                }
            }
        }
    }
}
