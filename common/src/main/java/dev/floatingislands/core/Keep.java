package dev.floatingislands.core;

/**
 * The castle and keep from the original build, with its four glass domes, standing on a large island. The castle
 * itself is baked from the datapack generator; what changes per island is done here:
 * - one or two 14-block floors are cut out when the height limit leaves less room than the full 191 blocks;
 * - the hollow room under the keep is carved into the island, so the keep's stair can go down into it;
 * - an outer wall is built along this island's own rim, with turrets and a gate facing the castle's gate;
 * - everything is aged to the island's age, from pristine to an almost-gone ruin.
 */
public final class Keep extends SurfaceFeature {
    /** How far from the centre the domes reach, so small islands keep away from them. */
    public static final int DOME_REACH = 104;

    public Keep(Context c) {
        super(c);
    }

    @Override
    public String build() {
        Prefab keep = Prefab.keep();
        int floors = keep.top <= room ? 0 : (int) Math.ceil((keep.top - room) / 14.0);
        if (floors > 2) {
            return "Keep: not enough room under the height limit here, left blank";
        }
        int cutFrom = keep.cutFrom(floors), cut = 14 * floors;
        Hollow.carve(buffer, shape, cx, cz, top, keep.cavity);
        Weathering age = new Weathering(plan.age(), plan.seed(), keep.floor, keep.top - cut, keep.stairs);
        for (int i = 0; i < keep.size(); i++) {
            int y = keep.ys[i];
            if (floors > 0 && y >= cutFrom && y < cutFrom + cut) {
                continue;
            }
            int placedY = floors > 0 && y >= cutFrom + cut ? y - cut : y;
            String block = keep.palette[keep.ids[i]];
            if (placedY >= 1) {
                block = age.apply(block, keep.xs[i], placedY, keep.zs[i]);
            }
            if (block != null) {
                if ((block.startsWith("chest") || block.startsWith("barrel")) && !block.contains("#")) {
                    block += "#loot=" + loot(keep.xs[i], placedY, keep.zs[i]);           // better the newer the keep
                }
                buffer.set(cx + keep.xs[i], top + placedY, cz + keep.zs[i], block);
            }
        }
        finish(keep, floors, cutFrom, cut);
        RimWall rim = new RimWall(buffer, shape, cx, cz, top);
        int wall = rim.build(new Weathering(plan.age(), plan.seed() ^ 0x77, 1, RimWall.HEIGHT + 5, new Prefab.Zone[0]));
        String cistern = cistern(rim, rng.fork("cistern"));
        age.rubble(buffer, shape, cx, top, cz, rng);
        StringBuilder biomes = new StringBuilder();
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Prefab.Dome d : keep.domes) {                                  // each dome island gets a different random biome
            BiomeStyle style = context.biomes().pick(rng);
            for (int tries = 0; tries < 60 && used.contains(style.id()); tries++) {
                style = context.biomes().pick(rng);
            }
            used.add(style.id());
            new DomeGarden(buffer, rng).paint(cx + d.x(), top + d.top() - cut, cz + d.z(), d.radius(), d.doorX(), d.doorZ(), style);
            context.biomeAreas().add(new BiomeArea(style.id(), cx + d.x(), cz + d.z(), d.radius() + 1, top + d.top() - cut - 32,
                    top + d.top() - cut + 30));
            biomes.append(biomes.length() == 0 ? "" : ", ").append(style.id());
        }
        return "Keep: " + (floors == 0 ? "full height" : floors + (floors == 1 ? " floor" : " floors") + " cut to fit under the height limit")
                + ", outer wall with " + wall + " turrets, " + cistern + (furnished > 0 ? ", " + furnished + " spots for furniture" : "") + (beds > 0 ? ", " + beds + " beds in the towers' top rooms" : "") + ", domes: " + biomes;
    }

    /** From this age the keep is a ruin: its doorways may gape, and its rooms are bare. */
    private static final int RUIN_AGE = 350, FURNISHED_UNTIL = 300;

    /**
     * After the keep is placed: every door stands in a proper doorway, walled in on both sides and above (a ruin has no
     * doors left at all); no pressure plate floats on a carpet (the carpet under it becomes the table's leg); and the rooms get
     * furniture along their walls from whatever furniture mods are installed (nothing without one).
     */
    private void finish(Prefab keep, int floors, int cutFrom, int cut) {
        Rng r = rng.fork("furnish");
        boolean ruin = plan.age() >= RUIN_AGE, furnish = plan.age() < FURNISHED_UNTIL;
        java.util.List<int[]> doors = new java.util.ArrayList<>();
        for (int i = 0; i < keep.size(); i++) {
            int y = keep.ys[i];
            if (floors > 0 && y >= cutFrom && y < cutFrom + cut) {
                continue;
            }
            int py = floors > 0 && y >= cutFrom + cut ? y - cut : y;
            int x = cx + keep.xs[i], z = cz + keep.zs[i], wy = top + py;
            String block = keep.palette[keep.ids[i]];
            if (block.contains("_door") && block.contains("half=lower")) {
                doors.add(new int[]{x, wy, z});
                String here = buffer.get(x, wy, z);
                if (here == null || !here.contains("_door")) {
                    continue;
                }
                if (ruin) {                                                 // a ruin's doors have long gone: the doorway stands open
                    buffer.set(x, wy, z, BlockBuffer.AIR);
                    String upper = buffer.get(x, wy + 1, z);
                    if (upper != null && upper.contains("_door")) {
                        buffer.set(x, wy + 1, z, BlockBuffer.AIR);
                    }
                    continue;
                }
                boolean alongX = block.contains("facing=north") || block.contains("facing=south");
                String lintel = buffer.get(x, wy + 2, z);
                String wall = lintel != null && !lintel.equals(BlockBuffer.AIR) && !lintel.contains("door") && !lintel.contains("torch")
                        && !lintel.contains("lantern") ? lintel : "stone_bricks";
                for (int side = -1; side <= 1; side += 2) {
                    int sx = x + (alongX ? side : 0), sz = z + (alongX ? 0 : side);
                    for (int k = 0; k <= 2; k++) {
                        String b = buffer.get(sx, wy + k, sz);
                        if (b == null || b.equals(BlockBuffer.AIR) || b.contains("carpet")) {
                            buffer.set(sx, wy + k, sz, wall);
                        }
                    }
                }
            } else if (block.contains("pressure_plate")) {
                String under = buffer.get(x, wy - 1, z);
                if (under != null && under.contains("carpet")) {
                    buffer.set(x, wy - 1, z, "dark_oak_fence");                    // a table, not a plate floating on a carpet
                }
            }
        }
        if (!ruin) {
            bedrooms(keep, floors, cutFrom, cut, r);
        }
        if (!furnish) {
            return;
        }
        for (int i = 0; i < keep.size(); i++) {                            // furniture along the rooms' walls
            int y = keep.ys[i];
            if (!keep.palette[keep.ids[i]].equals("dark_oak_planks") || floors > 0 && y >= cutFrom && y < cutFrom + cut + 1) {
                continue;
            }
            int py = floors > 0 && y >= cutFrom + cut ? y - cut : y;
            int x = cx + keep.xs[i], z = cz + keep.zs[i], wy = top + py;
            if (py < 1 || !open(x, wy + 1, z) || !open(x, wy + 2, z) || !r.chance(0.05) || onStairs(keep, keep.xs[i], keep.zs[i])) {
                continue;
            }
            boolean byWall = false;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                String n = buffer.get(x + d[0], wy + 1, z + d[1]);
                byWall |= n != null && (n.contains("brick") || n.contains("stone") || n.contains("bookshelf"));
            }
            boolean nearDoor = doors.stream().anyMatch(d -> Math.abs(d[0] - x) <= 2 && Math.abs(d[2] - z) <= 2 && Math.abs(d[1] - wy - 1) <= 2);
            if (byWall && !nearDoor && roofed(x, wy + 1, z)) {             // in a room, not out on a bridge
                buffer.set(x, wy + 1, z, "air#furniture");
                furnished++;
            }
        }
    }

    private int furnished, beds;

    /** True if something roofs this cell over within fifteen blocks: a room, not a bridge out under the sky. */
    private boolean roofed(int x, int y, int z) {
        for (int k = 2; k <= 15; k++) {
            if (!open(x, y + k, z)) {
                return true;
            }
        }
        return false;
    }

    /** The four towers' top rooms under their roofs (the floor 85 up in the keep), and how far out their floors reach. */
    private static final int[][] TOWERS = {{20, 20}, {-20, 20}, {20, -20}, {-20, -20}};
    private static final int TOWER_TOP_FLOOR = 85;
    private static final String[] BED_COLOURS = {"red", "blue", "white", "light_gray", "brown", "cyan", "green", "purple"};

    /**
     * The top room of each of the four towers (under the roof, not the loft in it) becomes a bedroom: two beds side by
     * side, their heads to the outer wall, off the stair.
     */
    private void bedrooms(Prefab keep, int floors, int cutFrom, int cut, Rng r) {
        int y = TOWER_TOP_FLOOR;
        if (floors > 0 && y >= cutFrom && y < cutFrom + cut) {
            return;                                                         // that floor was cut out to fit the height limit
        }
        int wy = top + (floors > 0 && y >= cutFrom + cut ? y - cut : y);
        for (int[] t : TOWERS) {
            String colour = BED_COLOURS[r.range(0, BED_COLOURS.length - 1)];
            int[][] dirs = {{Integer.signum(t[0]), 0}, {0, Integer.signum(t[1])}};   // towards the tower's outer walls
            int placed = 0;
            java.util.List<int[]> used = new java.util.ArrayList<>();
            for (int tries = 0; tries < 40 && placed < 2; tries++) {
                int[] dir = dirs[r.range(0, 1)];
                int side = r.range(-5, 5);                                  // across the room
                int px = -dir[1], pz = dir[0];
                int[] head = null;
                for (int d = 4; d <= 14 && head == null; d++) {              // out from the tower's middle to its wall
                    int hx = t[0] + dir[0] * d + px * side, hz = t[1] + dir[1] * d + pz * side;
                    if (floorCell(hx, wy, hz) && !open(cx + hx + dir[0], wy + 1, cz + hz + dir[1])) {
                        head = new int[]{hx, hz};
                    }
                }
                if (head == null) {
                    continue;
                }
                int fx = head[0] - dir[0], fz = head[1] - dir[1];
                String facing = dir[0] > 0 ? "east" : dir[0] < 0 ? "west" : dir[1] > 0 ? "south" : "north";
                final int hx0 = head[0], hz0 = head[1];
                boolean clash = used.stream().anyMatch(u -> u[0] == hx0 && u[1] == hz0 || u[0] == fx && u[1] == fz);
                if (clash || !floorCell(fx, wy, fz) || onStairs(keep, head[0], head[1]) || onStairs(keep, fx, fz)) {
                    continue;
                }
                buffer.set(cx + head[0], wy + 1, cz + head[1], colour + "_bed[facing=" + facing + ",part=head]");
                buffer.set(cx + fx, wy + 1, cz + fz, colour + "_bed[facing=" + facing + ",part=foot]");
                used.add(head);
                used.add(new int[]{fx, fz});
                placed++;
                beds++;
            }
        }
    }

    /** True for a plank floor cell (keep coordinates) with two open blocks over it. */
    private boolean floorCell(int x, int wy, int z) {
        String f = buffer.get(cx + x, wy, cz + z);
        return f != null && f.contains("planks") && open(cx + x, wy + 1, cz + z) && open(cx + x, wy + 2, cz + z);
    }

    private boolean open(int x, int y, int z) {
        String b = buffer.get(x, y, z);
        return b == null || b.equals(BlockBuffer.AIR);
    }

    private static boolean onStairs(Prefab keep, int x, int z) {
        for (Prefab.Zone s : keep.stairs) {
            if (Math.hypot(x - s.x(), z - s.z()) <= s.r() + 1.5) {
                return true;
            }
        }
        return false;
    }

    /** A new keep's chests: ordinary Nether bastion chests and village smiths' chests (never the bastion's treasure room). */
    private static final String[] NEW_LOOT = {"chests/bastion_other", "chests/bastion_bridge", "chests/bastion_hoglin_stable",
            "chests/village/village_armorer", "chests/village/village_weaponsmith", "chests/village/village_toolsmith"};
    /** A ruined keep's chests: ordinary village houses and dungeons. */
    private static final String[] OLD_LOOT = {"chests/village/village_plains_house", "chests/village/village_desert_house",
            "chests/village/village_savanna_house", "chests/village/village_snowy_house", "chests/village/village_taiga_house",
            "chests/simple_dungeon"};

    /**
     * Each chest picks a loot table from the game's own (so mods that add to them come along): from the new list while
     * the keep is new (up to 149), the old list once it is a ruin (350 on), a mix of both in between.
     */
    private String loot(int x, int y, int z) {
        long h = (x * 73856093L) ^ (y * 19349663L) ^ (z * 83492791L) ^ plan.seed();
        Rng r = new Rng(h);
        boolean fresh = plan.age() < 150 || plan.age() < 350 && r.chance(0.5);
        String[] from = fresh ? NEW_LOOT : OLD_LOOT;
        return from[r.range(0, from.length - 1)];
    }

    /** Age from which the outer wall by the cistern has crumbled enough for its water to spill out over the edge. */
    private static final int SPILL_AGE = 300;

    /**
     * The keep's water: a stone cistern sunk into the courtyard against the outer wall. Once the keep is old enough, the
     * wall in front of it has fallen and the water runs out through the breach and off the island as a waterfall.
     */
    private String cistern(RimWall rim, Rng r) {
        for (int tries = 0; tries < 40; tries++) {
            double a = r.uniform(0, 2 * Math.PI);
            if (Math.abs(Math.atan2(Math.sin(a - Math.PI / 2), Math.cos(a - Math.PI / 2))) < 0.5) {
                continue;                                                   // not by the gate
            }
            double ca = Math.cos(a), sa = Math.sin(a), d = 0;
            while (d < 400 && rim.fromEdge(ca * d, sa * d) > RimWall.innerFace() + 4.5) {
                d++;
            }
            int x0 = (int) Math.round(ca * d), z0 = (int) Math.round(sa * d);
            if (!clear(x0, z0)) {
                continue;
            }
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    boolean ring = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                    for (int y = -3; y <= 0; y++) {
                        set(x0 + dx, y, z0 + dz, ring || y == -3 ? "stone_bricks" : "water");
                    }
                    if (ring) {
                        set(x0 + dx, 1, z0 + dz, (dx + dz) % 2 == 0 ? "stone_brick_wall" : "stone_brick_slab[type=bottom]");
                    }
                }
            }
            if (plan.age() < SPILL_AGE) {
                return "a cistern in the courtyard";
            }
            int edge = (int) d;                                             // the breach, and the run of water out through it
            while (edge < 400 && shape.depthAt((int) Math.round(ca * (edge + 1)), (int) Math.round(sa * (edge + 1))) > 0) {
                edge++;
            }
            for (double s = d + 2.5; s <= edge + 0.5; s += 0.5) {
                for (double w = -1.5; w <= 1.5; w += 0.5) {
                    int x = (int) Math.round(ca * s - sa * w), z = (int) Math.round(sa * s + ca * w);
                    if (shape.depthAt(x, z) < 2) {
                        continue;
                    }
                    for (int y = 1; y <= RimWall.HEIGHT + 2; y++) {
                        set(x, y, z, BlockBuffer.AIR);
                    }
                    set(x, 0, z, s >= edge - 1.5 ? WaterfallLake.FLOWING : "water");
                    set(x, -1, z, "stone_bricks");
                }
            }
            for (double w = -4; w <= 4; w += 1) {                           // fallen stones beside the breach
                int x = (int) Math.round(ca * (d + 6) - sa * w), z = (int) Math.round(sa * (d + 6) + ca * w);
                if (Math.abs(w) > 2 && r.chance(0.6) && shape.depthAt(x, z) > 2) {
                    set(x, 1, z, r.chance(0.5) ? "cobblestone" : "mossy_stone_bricks");
                }
            }
            return "a cistern in the courtyard, its water spilling through a breach in the outer wall";
        }
        return "no room for a cistern";
    }

    /** True if a 7 by 7 patch of the courtyard is deep enough and has nothing standing on it. */
    private boolean clear(int x0, int z0) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (shape.depthAt(x0 + dx, z0 + dz) < 7) {
                    return false;
                }
                for (int y = 1; y <= 4; y++) {
                    if (buffer.get(cx + x0 + dx, top + y, cz + z0 + dz) != null) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
