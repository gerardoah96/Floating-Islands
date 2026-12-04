package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * An outer wall that follows an island's own rim. It is hollow: a corridor runs inside it all the way round (lit, with
 * arrow slits looking out and doors to the courtyard), and a walkway with battlements runs along its top. Round
 * turrets spaced along it are hollow too, with ladders from the corridor up to the walkway. A gate on the south side
 * (facing +Z, where the castle's gate is) has a path to it. It stands a few blocks in from the edge, on solid ground.
 */
public final class RimWall {
    public static final int HEIGHT = 8;                 // the walkway on top is at this height
    private static final int TURRET_HEIGHT = 13, GATE_HALF = 2, GATE_HEIGHT = 6, CORRIDOR_TOP = HEIGHT - 2;
    private static final double INSET = 2.0, THICK = 5.0, TURRET_R = 4.5, TURRET_SPACING = 38;
    private final BlockBuffer buffer;
    private final IslandShape shape;
    private final int cx, cz, top;
    private final double radius;
    private final double[][] fromRim;              // distance from each column to the island's real (worn) edge

    public RimWall(BlockBuffer buffer, IslandShape shape, int cx, int cz, int top) {
        this.buffer = buffer;
        this.shape = shape;
        this.cx = cx;
        this.cz = cz;
        this.top = top;
        this.radius = (shape.sizeX + shape.sizeZ) / 4.0;
        this.fromRim = distances(shape);
    }

    /** Distance from every column to the nearest column outside the island: a two-pass chamfer over the grid. */
    private static double[][] distances(IslandShape shape) {
        int w = 2 * shape.reachX + 3, h = 2 * shape.reachZ + 3;
        double[][] d = new double[w][h];
        double far = 1e9, side = 1, diag = Math.sqrt(2);
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < h; j++) {
                d[i][j] = shape.depthAt(i - shape.reachX - 1, j - shape.reachZ - 1) > 0 ? far : 0;
            }
        }
        for (int i = 1; i < w; i++) {
            for (int j = 1; j < h - 1; j++) {
                d[i][j] = Math.min(d[i][j], Math.min(d[i - 1][j] + side, Math.min(d[i][j - 1] + side,
                        Math.min(d[i - 1][j - 1] + diag, d[i - 1][j + 1] + diag))));
            }
        }
        for (int i = w - 2; i >= 0; i--) {
            for (int j = h - 2; j >= 1; j--) {
                d[i][j] = Math.min(d[i][j], Math.min(d[i + 1][j] + side, Math.min(d[i][j + 1] + side,
                        Math.min(d[i + 1][j + 1] + diag, d[i + 1][j - 1] + diag))));
            }
        }
        return d;
    }

    private double rim(double x, double z) {
        int i = (int) Math.round(x) + shape.reachX + 1, j = (int) Math.round(z) + shape.reachZ + 1;
        return i < 0 || j < 0 || i >= fromRim.length || j >= fromRim[0].length ? 0 : fromRim[i][j] - 0.5;
    }

    /** How far a column is from the island's edge, in blocks. */
    public double fromEdge(double x, double z) {
        return rim(x, z);
    }

    /** How far the wall's inner face is from the island's edge. */
    public static double innerFace() {
        return INSET + THICK;
    }

    /** Builds the wall, aged by the given weathering, and returns how many turrets it has. */
    public int build(Weathering age) {
        List<int[]> turrets = turrets();
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                if (shape.depthAt(dx, dz) < 3) {
                    continue;
                }
                double fromRim = rim(dx, dz);
                if (fromRim < INSET || fromRim >= INSET + THICK || nearTurret(turrets, dx, dz, TURRET_R - 0.5)) {
                    continue;
                }
                boolean gate = dz > 0 && Math.abs(dx) <= GATE_HALF;
                double angle = Math.atan2(dz, dx), layer = fromRim - INSET;       // 0 at the outer face, THICK at the inner
                int along = (int) Math.floor(angle * radius);                     // blocks along the wall
                boolean outer = layer < 1, inner = layer >= THICK - 1, corridor = !outer && !inner;
                boolean middle = corridor && layer >= 2 && layer < 3;
                for (int y = 1; y <= HEIGHT; y++) {
                    if (gate && y <= GATE_HEIGHT) {
                        continue;
                    }
                    String b;
                    if (y == HEIGHT) {
                        b = "polished_andesite";                                // the walkway on top
                    } else if (y == 1) {
                        b = corridor ? "spruce_planks" : "stone_bricks";        // the corridor's floor
                    } else if (corridor && y <= CORRIDOR_TOP) {
                        b = middle && y == CORRIDOR_TOP && Math.floorMod(along, 8) == 0 ? "lantern[hanging=true]" : null;
                    } else if (outer && y == 4 && Math.floorMod(along, 6) == 3) {
                        b = "iron_bars";                                       // arrow slits looking out
                    } else if (inner && y <= 3 && Math.floorMod(along, 24) <= 1 && !gate) {
                        b = null;                                              // doors from the courtyard into the corridor
                    } else {
                        b = gate && y == GATE_HEIGHT + 1 ? "stone_brick_slab[type=top]" : "stone_bricks";
                    }
                    if (b != null) {
                        put(dx, y, dz, b, age);
                    }
                }
                if (outer && Math.floorMod((int) Math.floor(angle * radius / 2), 2) == 0) {
                    put(dx, HEIGHT + 1, dz, "stone_brick_wall", age);           // battlements on the outer edge
                }
                if (inner && Math.floorMod(along, 12) == 0) {
                    put(dx, HEIGHT + 1, dz, "lantern", age);                    // lights along the walkway
                }
            }
        }
        for (int[] t : turrets) {
            turret(t[0], t[1], age);
        }
        for (int z = 24; z < shape.reachZ; z++) {                              // the path from the castle gate out to the wall's gate
            for (int x = -1; x <= 1; x++) {
                if (shape.depthAt(x, z) >= 3 && rim(x, z) >= INSET) {
                    buffer.set(cx + x, top, cz + z, "dirt_path");
                }
            }
        }
        return turrets.size();
    }

    /** Evenly spaced points along the wall's line, leaving the gate clear. */
    private List<int[]> turrets() {
        List<int[]> out = new ArrayList<>();
        int count = Math.max(6, (int) Math.round(2 * Math.PI * radius / TURRET_SPACING));
        for (int i = 0; i < count; i++) {
            double a = 2 * Math.PI * (i + 0.5) / count + Math.PI / 2;
            if (Math.abs(Math.atan2(Math.sin(a - Math.PI / 2), Math.cos(a - Math.PI / 2))) < 0.18) {
                continue;
            }
            double r = 0;
            while (r < radius * 1.5 && rim(Math.cos(a) * (r + 1), Math.sin(a) * (r + 1)) > INSET + THICK / 2) {
                r++;
            }
            int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
            if (shape.depthAt(x, z) >= 3) {
                out.add(new int[]{x, z});
            }
        }
        return out;
    }

    private static boolean nearTurret(List<int[]> turrets, int x, int z, double r) {
        for (int[] t : turrets) {
            if (Math.hypot(x - t[0], z - t[1]) <= r) {
                return true;
            }
        }
        return false;
    }

    /**
     * A round turret: hollow, with a floor at the corridor and one at the walkway, doorways for both, a ladder between
     * them on the side toward the island's middle, battlements and a lantern on top.
     */
    private void turret(int tx, int tz, Weathering age) {
        int reach = (int) Math.ceil(TURRET_R) + 1;
        double len = Math.max(1e-6, Math.hypot(tx, tz)), ux = -tx / len, uz = -tz / len;     // toward the middle
        int lx = tx + (int) Math.round(ux * (TURRET_R - 2.0)), lz = tz + (int) Math.round(uz * (TURRET_R - 2.0));
        String ladder = "ladder[facing=" + (Math.abs(ux) >= Math.abs(uz) ? (ux > 0 ? "west" : "east") : (uz > 0 ? "north" : "south")) + "]";
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                int x = tx + dx, z = tz + dz;
                if (d > TURRET_R || shape.depthAt(x, z) < 2) {
                    continue;
                }
                boolean ring = d > TURRET_R - 1.2;
                double fromRim = rim(x, z), layer = fromRim - INSET;
                boolean inWall = layer >= 1 && layer < THICK - 1;
                for (int y = 1; y <= TURRET_HEIGHT; y++) {
                    if (ring) {
                        boolean door = inWall && (y >= 2 && y <= 4 || y > HEIGHT && y <= HEIGHT + 3);
                        if (!door) {
                            put(x, y, z, y == TURRET_HEIGHT ? "polished_andesite" : "stone_bricks", age);
                        }
                    } else if ((y == 1 || y == HEIGHT) && !(x == lx && z == lz && y == HEIGHT)) {
                        put(x, y, z, "spruce_planks", age);
                    }
                }
                if (ring && Math.floorMod((int) Math.round(Math.atan2(dz, dx) * 4), 2) == 0) {
                    put(x, TURRET_HEIGHT + 1, z, "stone_brick_wall", age);
                }
            }
        }
        for (int y = 2; y <= HEIGHT; y++) {
            put(lx, y, lz, ladder, age);
        }
        put(tx, HEIGHT + 4, tz, "lantern[hanging=true]", age);
        put(tx, CORRIDOR_TOP, tz, "lantern[hanging=true]", age);
    }

    private void put(int x, int y, int z, String block, Weathering age) {
        String b = age.apply(block, x, y, z);
        if (b != null) {
            buffer.set(cx + x, top + y, cz + z, b);
        }
    }
}
