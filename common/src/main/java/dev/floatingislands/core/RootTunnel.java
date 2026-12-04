package dev.floatingislands.core;

import java.util.List;

/**
 * The floating continent's roots, which hold its islands together instead of chains.
 *
 * Between large islands a root is a tunnel you can walk through: a thick wooden tube with a flat floor (stairs where it
 * climbs), room to stand and lanterns along its ceiling, running from one island's chamber (or the central tree's root
 * hall) to the other's. It crosses each island's hollow on its way in, and cuts its doorway through the chamber's wall.
 * The roots out to the small islands are solid and thinner.
 */
public final class RootTunnel {
    private static final double SHELL = 4.6, HALF_WIDTH = 2.6;
    private static final int INSIDE = 4, LAMP_EVERY = 12;

    /** A round space the tunnel's shell must stay out of (a chamber or the central tree's hall): centre and radius. */
    public record KeepOut(double x, double z, double radius) {
        boolean holds(double px, double pz) {
            return Math.hypot(px - x, pz - z) < radius;
        }
    }

    private RootTunnel() {
    }

    /**
     * A walkable root from a to b, each {x, floor y, z}: the floor of the tunnel at its ends is level with the floor it
     * opens onto. It sags a little in the middle, like a root.
     */
    public static void walkable(BlockBuffer buffer, double[] a, double[] b, List<KeepOut> keepOut) {
        walkable(buffer, a, b, keepOut, List.of());
    }

    /**
     * As above; where the tunnel passes through one of the given rings round an island's middle, {x, z, from, to} (the
     * floor of a ring island's hollow, round its chamber), it opens out on both sides onto a small landing, so the
     * hollow can be reached from the tunnel.
     */
    public static void walkable(BlockBuffer buffer, double[] a, double[] b, List<KeepOut> keepOut, List<double[]> hollows) {
        walkable(buffer, a, b, keepOut, hollows, null);
    }

    /**
     * As above, with a tree laid into the floor near each end, its crown pointing the way to the central world tree:
     * towards a when homeAtA is true, towards b when false (none when null). Following the crowns leads home.
     */
    public static void walkable(BlockBuffer buffer, double[] a, double[] b, List<KeepOut> keepOut, List<double[]> hollows, Boolean homeAtA) {
        double dx = b[0] - a[0], dz = b[2] - a[2], flat = Math.hypot(dx, dz);
        if (flat < 1) {
            return;
        }
        double ux = dx / flat, uz = dz / flat, px = -uz, pz = ux;
        double sag = Math.min(10, 0.02 * flat);
        int n = (int) Math.ceil(flat);
        int[] floor = new int[n + 1];
        double[][] at = new double[n + 1][];
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            at[i] = new double[]{a[0] + dx * t, a[1] + (b[1] - a[1]) * t - sag * 4 * t * (1 - t), a[2] + dz * t};
            floor[i] = (int) Math.round(at[i][1]);
        }
        for (int i = 1; i <= n; i++) {                                    // never more than one block up or down per block along
            floor[i] = Math.max(floor[i - 1] - 1, Math.min(floor[i - 1] + 1, floor[i]));
        }
        floor[n] = (int) Math.round(b[1]);
        for (int i = n - 1; i >= 0; i--) {
            floor[i] = Math.max(floor[i + 1] - 1, Math.min(floor[i + 1] + 1, floor[i]));
        }
        int rr = (int) Math.ceil(SHELL);
        for (int i = 0; i <= n; i++) {                                     // the shell: a thick tube of wood
            double x = at[i][0], y = floor[i] + 2.5, z = at[i][2];
            for (int ox = -rr; ox <= rr; ox++) {
                for (int oy = -rr; oy <= rr; oy++) {
                    for (int oz = -rr; oz <= rr; oz++) {
                        int bx = (int) Math.round(x) + ox, by = (int) Math.round(y) + oy, bz = (int) Math.round(z) + oz;
                        if ((bx - x) * (bx - x) + (by - y) * (by - y) + (bz - z) * (bz - z) <= SHELL * SHELL && !inside(keepOut, bx, bz)) {
                            buffer.set(bx, by, bz, ContinentIsland.WOOD);
                        }
                    }
                }
            }
        }
        for (int i = 0; i <= n; i++) {                                     // inside: a floor, then air to the ceiling
            for (double w = -HALF_WIDTH; w <= HALF_WIDTH; w += 0.5) {
                int x = (int) Math.round(at[i][0] + px * w), z = (int) Math.round(at[i][2] + pz * w);
                int y = floor[i];
                boolean up = i > 0 && floor[i] > floor[i - 1], down = i < n && floor[i] > floor[i + 1];
                String block = (up || down) && !(up && down) ? SLAB : ContinentIsland.PLANK;   // half steps: no jumping, any angle
                buffer.set(x, y, z, block);
                for (int k = 1; k <= INSIDE; k++) {
                    buffer.set(x, y + k, z, BlockBuffer.AIR);
                }
            }
        }
        for (double[] h : hollows) {                                       // openings out into a ring island's hollow
            int best = -1;
            for (int i = 0; i <= n; i++) {
                double r = Math.hypot(at[i][0] - h[0], at[i][2] - h[1]);
                if (r >= h[2] && r <= h[3]) {
                    best = i;
                    break;
                }
            }
            if (best < 0) {
                continue;
            }
            int y = floor[best];
            for (int side = -1; side <= 1; side += 2) {
                for (double along = -1.5; along <= 1.5; along += 0.5) {
                    for (double w = HALF_WIDTH; w <= SHELL + 3; w += 0.5) {
                        int x = (int) Math.round(at[best][0] + ux * along + px * w * side), z = (int) Math.round(at[best][2] + uz * along + pz * w * side);
                        if (w > SHELL + 0.5) {
                            buffer.set(x, y, z, ContinentIsland.PLANK);       // the landing outside
                        }
                        for (int k = 1; k <= 3; k++) {
                            buffer.set(x, y + k, z, BlockBuffer.AIR);
                        }
                    }
                }
            }
        }
        if (homeAtA != null && n >= 16) {                                  // at the entrance away from home, pointing the way in
            int dir = homeAtA ? -1 : 1, in = Math.min(4, n / 4);
            int mid = homeAtA ? n - in : in;
            treeMark(buffer, at, floor, mid - 4 * dir, dir, n, px, pz);
        }
        for (int i = LAMP_EVERY; i < n - LAMP_EVERY; i += LAMP_EVERY) {
            if (!inside(keepOut, at[i][0], at[i][2])) {
                buffer.set((int) Math.round(at[i][0]), floor[i] + INSIDE, (int) Math.round(at[i][2]), "lantern[hanging=true]");
            }
        }
    }

    static final String SLAB = "dark_oak_slab[type=bottom]";

    /**
     * An arrow laid into the tunnel's floor, one block deep and flush with it: a green head of four (the tip, the two
     * barbs and the middle) and a brown tail, square to the blocks, its tip in the direction dir (along the tunnel's
     * samples), the shortest way to the world tree. Only flat floor is replaced.
     */
    private static void treeMark(BlockBuffer buffer, double[][] at, int[] floor, int start, int dir, int n, double px, double pz) {
        int c = -1;
        for (int reach = 2; reach >= 1 && c < 0; reach--) {                 // where the floor is flat (nearest the entrance), not on a step
            for (int k = 0; k < n - 4 && c < 0; k++) {
                int i = Math.max(2, Math.min(n - 2, start + dir * (1 + k)));
                boolean flat = true;
                for (int o = -reach; o <= reach; o++) {
                    flat &= floor[i + o] == floor[i];
                }
                c = flat ? i : -1;
            }
        }
        if (c < 0) {
            c = Math.max(0, Math.min(n, start + dir));
        }
        int ahead = Math.max(0, Math.min(n, c + 4 * dir));
        double dx = at[ahead][0] - at[c][0], dz = at[ahead][2] - at[c][2];
        int ax = Math.abs(dx) >= Math.abs(dz) ? (int) Math.signum(dx) : 0, az = ax == 0 ? (int) Math.signum(dz) : 0;
        if (ax == 0 && az == 0) {
            return;
        }
        int x0 = (int) Math.round(at[c][0]), z0 = (int) Math.round(at[c][2]), y = floor[c];
        int[][] cells = {{-1, 0}, {0, 0}, {0, -1}, {0, 1}, {1, 0}};          // {along, across}: tail, middle, barbs, tip
        for (int[] cell : cells) {
            int x = x0 + ax * cell[0] - az * cell[1], z = z0 + az * cell[0] + ax * cell[1];
            for (int yy = y + 2; yy >= y - 2; yy--) {                         // the floor where it stands (a sloping tunnel)
                String above = buffer.get(x, yy + 1, z);
                if (ContinentIsland.PLANK.equals(buffer.get(x, yy, z)) && (above == null || BlockBuffer.AIR.equals(above))) {
                    buffer.set(x, yy, z, cell[0] < 0 ? "brown_concrete" : "green_concrete");
                    break;
                }
            }
        }
    }

    /** A solid root from a to b, thinning from r0 to r1, sagging a little (out to a small island). */
    public static void solid(BlockBuffer buffer, double[] a, double[] b, double r0, double r1) {
        double flat = Math.hypot(b[0] - a[0], b[2] - a[2]), sag = Math.min(8, 0.04 * flat);
        double[] mid = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - sag, (a[2] + b[2]) / 2};
        Shapes.tube(buffer, a, mid, r0, (r0 + r1) / 2, ContinentIsland.WOOD);
        Shapes.tube(buffer, mid, b, (r0 + r1) / 2, r1, ContinentIsland.WOOD);
    }

    private static boolean inside(List<KeepOut> keepOut, double x, double z) {
        for (KeepOut k : keepOut) {
            if (k.holds(x, z)) {
                return true;
            }
        }
        return false;
    }
}
