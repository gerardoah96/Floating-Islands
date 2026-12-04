package dev.floatingislands.core;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Checks the generator without the game: limits, repeatability and basic shape rules. Run with
 * "gradlew coreCheck". Pass a folder to also write side and top pictures of a few islands there.
 */
public final class CoreCheck {
    private static int failures;

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && (args[0].equals("continent") || args[0].equals("arena"))) {   // only these, while working on them
            Mods.cobblemon = true;
            if (args[0].equals("arena")) {
                continentArena();
            } else {
                continent();
            }
            System.out.println(failures == 0 ? "All checks passed." : failures + " check(s) FAILED.");
            return;
        }
        check("age below 0 becomes 0", Limits.clampAge(-40) == 0);
        check("age above 500 becomes 500", Limits.clampAge(900) == 500);
        int[] thin = Limits.clampSize(IslandClass.LARGE, 220, 5);
        check("large side pulled up to the minimum", thin[1] == 110);
        int[] sliver = Limits.clampSize(IslandClass.SMALL, 55, 8);
        check("shorter side is at least 20% of the longer", sliver[1] == 11);
        Rng rng = new Rng(1);
        boolean always = true, inRange = true;
        double low = 0, high = 0;
        for (int i = 0; i < 2000; i++) {
            always &= Limits.satelliteCount(rng, 200, 120) == 50 && Limits.satelliteCount(rng, 130, 215) == 50;
            int a = Limits.satelliteCount(rng, 110, 110), b = Limits.satelliteCount(rng, 190, 190);
            inRange &= a >= 5 && a <= 50 && b >= 5 && b <= 50;
            low += a / 2000.0;
            high += b / 2000.0;
        }
        check("a side of 200 or more always gets 50 small islands", always);
        check("small-island count stays within 5 to 50", inRange);
        check("bigger islands lean toward more small islands (" + Math.round(low) + " vs " + Math.round(high) + ")", high > low + 15);

        IslandPlan small = new IslandPlan(IslandClass.SMALL, IslandType.BLANK, 120, 18, 14, 12, 0.5, 40, 42L);
        IslandPlan large = new IslandPlan(IslandClass.LARGE, IslandType.LAKE, 250, 110, 110, 52, 0.5, 65, 2610L);
        IslandPlan huge = new IslandPlan(IslandClass.LARGE, IslandType.BLANK, 0, 220, 180, 75, 0.3, 90, 7L);
        for (IslandPlan plan : new IslandPlan[]{small, large, huge}) {
            long t0 = System.currentTimeMillis();
            BuildResult first = IslandBuilder.build(plan, 250), again = IslandBuilder.build(plan, 250);
            String name = plan.islandClass() + " " + plan.type() + " " + plan.sizeX() + "x" + plan.sizeZ();
            System.out.println(name + ": " + first.blocks().size() + " cells, " + (System.currentTimeMillis() - t0) / 2 + " ms");
            first.summary().forEach(line -> System.out.println("    " + line));
            check(name + ": same plan gives the same blocks", same(first.blocks(), again.blocks()));
            shapeRules(name, plan, first.blocks());
            if (args.length > 0) {
                picture(first.blocks(), new File(args[0], name.replace(' ', '_') + ".png"));
            }
        }
        long[] order = IslandBuilder.build(small, 250).blocks().sortedKeys();
        boolean rising = true;
        for (int i = 1; i < order.length; i++) {
            rising &= BlockBuffer.keyY(order[i]) >= BlockBuffer.keyY(order[i - 1]);
        }
        check("blocks come out sorted from the bottom up", rising && BlockBuffer.keyY(order[0]) < 0);
        BuildResult pristine = IslandBuilder.build(huge, 250);
        boolean clean = true;
        for (long key : pristine.blocks().sortedKeys()) {
            String b = pristine.blocks().blockAt(key);
            if (Math.abs(BlockBuffer.keyX(key)) > 112 || Math.abs(BlockBuffer.keyZ(key)) > 112) {
                continue;                                                  // small islands around it roll their own age
            }
            clean &= !b.contains("mossy") && !b.contains("cracked");
        }
        check("age 0 has no mossy or cracked blocks on the main island", clean);
        roughLand(huge.withTop(95), args);
        cliff();
        planner();
        keep(args);
        realms();
        smallStructures(args);
        stageFour(args);
        stageFive(args);
        batchSix();
        continent();
        deepRock();
        System.out.println(failures == 0 ? "All checks passed." : failures + " check(s) FAILED.");
        if (failures > 0) {
            System.exit(1);
        }
    }

    /** The world tree redesign, the white forest, the waterfall lake, the keep's cistern, satellite counts and the planner's new rolls. */
    private static void stageFive(String[] args) throws Exception {
        for (IslandType t : new IslandType[]{IslandType.WORLD_TREE, IslandType.WHITE_FOREST, IslandType.WATERFALL_LAKE}) {
            IslandPlan plan = new IslandPlan(IslandClass.LARGE, t, 0, 170, 160, 64, 0.4, 80, 4242L);
            long t0 = System.currentTimeMillis();
            BuildResult r = IslandBuilder.build(plan, 300);
            int above = 0, highest = 0, flowing = 0, water = 0;
            for (long key : r.blocks().sortedKeys()) {
                String b = r.blocks().blockAt(key);
                int y = BlockBuffer.keyY(key);
                if (y > 80 && !b.equals("air")) {
                    above++;
                    highest = Math.max(highest, y);
                }
                flowing += b.equals(WaterfallLake.FLOWING) ? 1 : 0;
                water += b.startsWith("water") ? 1 : 0;
            }
            System.out.println("    " + t.label + ": " + r.blocks().size() + " blocks, " + above + " above the top, top at " + highest + ", "
                    + (System.currentTimeMillis() - t0) + " ms");
            r.summary().forEach(line -> System.out.println("      " + line));
            check(t.label + ": builds and stays under the limit", above > 500 && highest <= 302);
            if (t == IslandType.WATERFALL_LAKE) {
                check("waterfall lake: four medium islands", r.summary().stream().anyMatch(s -> s.contains("Medium islands under the waterfalls: 4")));
                check("waterfall lake: water set to flow over the edges (" + flowing + ")", flowing >= 8);
                check("waterfall lake: four medium biomes painted", r.biomes().size() >= 4);
            }
            if (t == IslandType.WORLD_TREE) {
                check("world tree: farms on its layers", r.summary().stream().anyMatch(s -> s.contains("farm plots")));
                check("world tree: spans from the trunk to the wall", r.summary().stream().anyMatch(s -> s.matches(".*, [1-9]\\d* spans from the trunk.*")));
                check("world tree: covers most of the island", highest > 200);
            }
            if (t == IslandType.WHITE_FOREST) {
                check("white forest: trees and a birch biome", r.summary().stream().anyMatch(s -> s.contains("white trees"))
                        && r.biomes().stream().anyMatch(b -> b.biome().contains("birch")));
            }
            if (args.length > 0) {
                picture(r.blocks(), new File(args[0], "FIVE_" + t + ".png"));
            }
        }
        IslandPlan old = new IslandPlan(IslandClass.LARGE, IslandType.KEEP, 420, 180, 170, 70, 0.4, 70, 99L);
        BuildResult keep = IslandBuilder.build(old, 300);
        check("an old keep's cistern spills through the wall", keep.summary().stream().anyMatch(s -> s.contains("spilling through a breach")));
        IslandPlan young = old.withType(IslandType.KEEP);
        BuildResult fresh = IslandBuilder.build(new IslandPlan(IslandClass.LARGE, IslandType.KEEP, 20, 180, 170, 70, 0.4, 70, 99L), 300);
        check("a young keep has a cistern that does not spill", fresh.summary().stream().anyMatch(s -> s.contains("a cistern in the courtyard,") || s.contains("a cistern in the courtyard, domes"))
                && fresh.summary().stream().noneMatch(s -> s.contains("breach")));
        int[] counts = new int[51];
        Rng rng = new Rng(5);
        for (int i = 0; i < 20000; i++) {
            counts[Limits.satelliteCount(rng, 110, 110)]++;
        }
        int peak = 0;
        for (int i = 0; i <= 50; i++) {
            peak = counts[i] > counts[peak] ? i : peak;
        }
        check("satellite counts run from 5, peak near 15 (" + peak + "), few at 5 (" + counts[5] + ")", peak >= 13 && peak <= 17 && counts[5] > 0
                && counts[5] < counts[peak] / 5 && counts[4] == 0);
        SpawnSettings s = new SpawnSettings();
        s.largeChance = 1;
        s.foreignIslandChance = 0.05;
        s.foreignNetherStructureChance = 0.03;
        s.foreignEndCityChance = 0.02;
        s.enabledTypes.put(IslandType.KEEP, false);
        WorldPlanner p = new WorldPlanner(77, s.clamp(), Realm.OVERWORLD);
        int foreign = 0, nether = 0, endCity = 0, keeps = 0, total = 0;
        for (int rx = 0; rx < 60; rx++) {
            for (int rz = 0; rz < 60; rz++) {
                WorldPlanner.Site site = p.large(rx, rz);
                if (site == null) {
                    continue;
                }
                total++;
                foreign += site.foreign(Realm.OVERWORLD) ? 1 : 0;
                nether += site.home() == Realm.NETHER && site.type() == IslandType.STRUCTURE ? 1 : 0;
                endCity += site.type() == IslandType.END_CITY ? 1 : 0;
                keeps += site.type() == IslandType.KEEP ? 1 : 0;
            }
        }
        System.out.println("    planner: " + total + " large islands, " + foreign + " from other worlds (" + nether + " Nether structures, " + endCity
                + " End cities)");
        check("a switched-off type never comes up", keeps == 0);
        check("islands from other worlds come up at about the configured rate", foreign > total * 0.06 && foreign < total * 0.14 && endCity > 0
                && nether > 0);
        WorldPlanner end = new WorldPlanner(77, new SpawnSettings().clamp(), Realm.END);
        int cities = 0;
        for (int rx = 0; rx < 40; rx++) {
            for (int rz = 0; rz < 40; rz++) {
                WorldPlanner.Site site = end.large(rx, rz);
                cities += site != null && site.type() == IslandType.END_CITY ? 1 : 0;
            }
        }
        check("End cities are a regular type in the End (" + cities + ")", cities > 20);
    }

    /** The world tree, tiered village, research tower and the newer small islands build and stay under the height limit. */
    private static void stageFour(String[] args) throws Exception {
        IslandType[] large = {IslandType.WORLD_TREE, IslandType.VILLAGE, IslandType.RESEARCH_TOWER};
        for (IslandType t : large) {
            for (int age : new int[]{0, 400}) {
                IslandPlan plan = new IslandPlan(IslandClass.LARGE, t, age, 140, 130, 60, 0.4, 70, 41L);
                long t0 = System.currentTimeMillis();
                BuildResult r = IslandBuilder.build(plan, 240);
                int above = 0, highest = 0;
                for (long key : r.blocks().sortedKeys()) {
                    int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
                    if (y > 70 && Math.abs(x) < 75 && Math.abs(z) < 75 && !r.blocks().blockAt(key).equals("air")) {
                        above++;
                        highest = Math.max(highest, y);
                    }
                }
                System.out.println("    " + t.label + " age " + age + ": " + above + " blocks, top at " + highest + ", " + (System.currentTimeMillis() - t0) + " ms");
                check(t.label + " age " + age + ": builds and stays under the limit", above > 500 && highest <= 242);
                if (age == 0 && args.length > 0) {
                    picture(r.blocks(), new File(args[0], "LARGE_" + t + ".png"));
                }
            }
        }
        IslandType[] small = {IslandType.OBSERVATORY, IslandType.LIGHTHOUSE, IslandType.FARM, IslandType.SHIPWRECK, IslandType.MINE,
                IslandType.BRIDGE_RUIN, IslandType.LIBRARY_RUIN, IslandType.HERMIT_TOWER};
        for (IslandType t : small) {
            IslandPlan plan = new IslandPlan(IslandClass.SMALL, t, 60, 28, 26, 16, 0.4, 40, 78L);
            BuildResult r = IslandBuilder.build(plan, 200);
            int above = 0;
            for (long key : r.blocks().sortedKeys()) {
                above += BlockBuffer.keyY(key) > 40 && !r.blocks().blockAt(key).equals("air") ? 1 : 0;
            }
            check(t.label + ": builds something (" + above + " blocks)", above > (t == IslandType.MINE ? 10 : 20));
            if (args.length > 0) {
                picture(r.blocks(), new File(args[0], "SMALL_" + t + ".png"));
            }
        }
    }

    /** Every small-island building, at age 0 and 400: builds, stays on its island, ages. */
    private static void smallStructures(String[] args) throws Exception {
        IslandType[] kinds = {IslandType.HALL, IslandType.COTTAGE, IslandType.GARDEN, IslandType.SHRINE, IslandType.WORKSHOP,
                IslandType.RUIN, IslandType.BIOME};
        for (IslandType t : kinds) {
            int young = 0, old = 0;
            for (int age : new int[]{0, 400}) {
                IslandPlan plan = new IslandPlan(IslandClass.SMALL, t, age, 26, 24, 14, 0.4, 40, 77L);
                BuildResult r = IslandBuilder.build(plan, 200);
                int above = 0;
                for (long key : r.blocks().sortedKeys()) {
                    above += BlockBuffer.keyY(key) > 40 && !r.blocks().blockAt(key).equals("air") ? 1 : 0;
                }
                if (age == 0) {
                    young = above;
                    if (args.length > 0) {
                        picture(r.blocks(), new File(args[0], "SMALL_" + t + ".png"));
                    }
                } else {
                    old = above;
                }
                if (t == IslandType.BIOME) {
                    check("biome island: it changes the real biome (" + r.biomes().size() + " area)", r.biomes().size() == 1);
                }
            }
            System.out.println("    " + t.label + ": " + young + " blocks at age 0, " + old + " at age 400");
            check(t.label + ": builds something", young > 20);
            check(t.label + ": wears down with age", old <= young);
        }
    }

    /** Islands in the Nether and the End are made of their own materials, and a floating village keeps to its island. */
    private static void realms() {
        for (Realm realm : new Realm[]{Realm.NETHER, Realm.END}) {
            IslandPlan plan = new IslandPlan(IslandClass.LARGE, IslandType.BLANK, 200, 120, 110, 54, 0.6, 70, 5L, realm);
            BuildResult r = IslandBuilder.build(plan, 200);
            boolean foreign = false, own = false;
            for (long key : r.blocks().sortedKeys()) {
                String b = r.blocks().blockAt(key);
                if (Math.abs(BlockBuffer.keyX(key)) > 70 || Math.abs(BlockBuffer.keyZ(key)) > 70) {
                    continue;                                              // small islands around it may be biome islands
                }
                foreign |= b.equals("grass_block") || b.equals("dirt") || b.equals("stone") || b.equals("deepslate");
                own |= b.equals(realm.top);
            }
            check(realm + ": made of its own materials, no grass, dirt or stone", own && !foreign);
        }
        IslandPlan village = new IslandPlan(IslandClass.LARGE, IslandType.FLOATING_VILLAGE, 100, 130, 120, 54, 0.4, 70, 9L);
        BuildResult v = IslandBuilder.build(village, 250);
        check("floating village: small islands around it, like any large island", v.summary().stream().anyMatch(l -> l.startsWith("Small islands")));
    }

    /** The castle: fits by cutting floors, carves its hollow, ages from pristine to ruin. */
    private static void keep(String[] args) throws Exception {
        int[][] cases = {{0, 70, 259}, {250, 70, 246}, {500, 70, 233}};      // age, top, highest top (sets the room)
        int previous = Integer.MAX_VALUE;
        for (int[] c : cases) {
            IslandPlan plan = new IslandPlan(IslandClass.LARGE, IslandType.KEEP, c[0], 130, 120, 58, 0.4, c[1], 31L);
            long t0 = System.currentTimeMillis();
            BuildResult r = IslandBuilder.build(plan, c[2]);
            int castle = 0, highest = 0, mossy = 0;
            boolean hollow = "air".equals(r.blocks().get(10, c[1] - 20, 0));
            for (long key : r.blocks().sortedKeys()) {
                int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
                String b = r.blocks().blockAt(key);
                if (y > c[1] && Math.abs(x) < 40 && Math.abs(z) < 40 && !b.equals("air")) {
                    castle++;
                    highest = Math.max(highest, y);
                    mossy += b.startsWith("mossy") || b.startsWith("cracked") ? 1 : 0;
                }
            }
            System.out.println("    keep age " + c[0] + ": " + castle + " castle blocks, top at " + highest + " (limit " + (c[2] + 2) + "), "
                    + mossy + " weathered, " + (System.currentTimeMillis() - t0) + " ms");
            r.summary().stream().filter(l -> l.startsWith("Keep")).forEach(l -> System.out.println("      " + l));
            String domes = r.summary().stream().filter(l -> l.startsWith("Keep")).findFirst().orElse("");
            String[] picked = domes.contains("domes: ") ? domes.substring(domes.indexOf("domes: ") + 7).split(", ") : new String[0];
            check("keep age " + c[0] + ": four domes, four different biomes", picked.length == 4 && java.util.Set.of(picked).size() == 4);
            check("keep age " + c[0] + ": stays under the height limit", highest <= c[2] + 2);
            check("keep age " + c[0] + ": has its hollow under it", hollow);
            check("keep age " + c[0] + ": older keeps have fewer blocks", castle < previous);
            if (c[0] == 0) {
                check("keep age 0: pristine, no weathered blocks", mossy == 0);
            }
            previous = castle;
            if (args.length > 0) {
                picture(r.blocks(), new File(args[0], "KEEP_age" + c[0] + ".png"));
            }
        }
    }

    /** World placement: repeatable, rare enough, small islands keep away from large ones, chosen quantities are placed. */
    private static void planner() {
        SpawnSettings settings = new SpawnSettings().clamp();
        WorldPlanner a = new WorldPlanner(12345L, settings), b = new WorldPlanner(12345L, settings);
        int large = 0, small = 0, tooClose = 0, regions = 40;
        boolean same = true;
        for (int rx = -regions / 2; rx < regions / 2; rx++) {
            for (int rz = -regions / 2; rz < regions / 2; rz++) {
                WorldPlanner.Site s = a.large(rx, rz), t = b.large(rx, rz);
                same &= s == null ? t == null : s.equals(t);
                large += s == null ? 0 : 1;
            }
        }
        int span = regions * settings.largeSpacingChunks * 16;
        java.util.List<WorldPlanner.Site> all = a.sitesNear(-span / 2, -span / 2, span / 2, span / 2);
        for (WorldPlanner.Site s : all) {
            if (s.islandClass() == IslandClass.SMALL) {
                small++;
                for (WorldPlanner.Site l : all) {
                    if (l.islandClass() == IslandClass.LARGE && Math.hypot(l.x() - s.x(), l.z() - s.z()) < l.reach()) {
                        tooClose++;
                    }
                }
            }
        }
        double km2 = Math.pow(span / 1000.0, 2);
        System.out.println("    per 1000 by 1000 blocks: " + String.format("%.2f", large / km2) + " large, " + String.format("%.1f", small / km2) + " small");
        check("planner: same seed gives the same islands", same);
        check("planner: no standalone small island inside a large island's reach", tooClose == 0);
        check("planner: large islands are rare (under 1 per 1000 by 1000 blocks)", large / km2 < 1.0 && large > 0);
        settings.mode = SpawnSettings.Mode.CHOSEN;
        settings.chosen.put(IslandType.LAKE, 3);
        WorldPlanner c = new WorldPlanner(99L, settings);
        int lakes = 0;
        for (int rx = 0; rx < SpawnSettings.AREA; rx++) {
            for (int rz = 0; rz < SpawnSettings.AREA; rz++) {
                WorldPlanner.Site s = c.large(rx, rz);
                lakes += s != null && s.type() == IslandType.LAKE ? 1 : 0;
            }
        }
        check("planner: chosen mode places at least the chosen 3 lakes per area (" + lakes + ")", lakes >= 3);
        SpawnSettings bad = new SpawnSettings();
        bad.ageMin = 700;
        bad.ageMax = -20;
        bad.clamp();
        check("planner: config age outside 0 to 500 is clamped and ordered", bad.ageMin == 0 && bad.ageMax == 500);
    }

    /** A cliff through the middle: a blank island must not carry it up, and must get a flat top instead. */
    private static void cliff() {
        Terrain cliff = new Terrain() {
            @Override
            public int height(int x, int z) {
                return x == 0 && z == 0 ? 0 : x > 3 ? 22 : 0;
            }

            @Override
            public boolean real() {
                return true;
            }
        };
        Terrain slope = new Terrain() {
            @Override
            public int height(int x, int z) {
                return (int) Math.round(x * 0.04);
            }

            @Override
            public boolean real() {
                return true;
            }
        };
        IslandPlan plan = new IslandPlan(IslandClass.SMALL, IslandType.BLANK, 100, 30, 26, 14, 0.3, 40, 5L);
        BuildResult onCliff = IslandBuilder.build(plan, cliff, 250), onSlope = IslandBuilder.build(plan, slope, 250);
        onCliff.summary().stream().filter(l -> l.startsWith("Top")).forEach(l -> System.out.println("    cliff: " + l));
        check("cliff: a blank island on a cliff does not carry the land", onCliff.lifts().isEmpty());
        check("cliff: it says why it got a flat top", onCliff.summary().stream().anyMatch(l -> l.contains("too steep")));
        check("gentle slope: a blank island still carries the land", !onSlope.lifts().isEmpty());
    }

    /** Rolling hills, to check that fallen chains follow the land and that a blank island carries the land's surface. */
    private static void roughLand(IslandPlan plan, String[] args) throws Exception {
        Terrain hills = new Terrain() {
            @Override
            public int height(int x, int z) {
                return x == 0 && z == 0 ? 0 : (int) Math.round(3 * Math.sin(x / 23.0) + 2 * Math.cos(z / 17.0) - 2);
            }

            @Override
            public boolean real() {
                return true;
            }
        };
        IslandPlan old = new IslandPlan(plan.islandClass(), plan.type(), 400, 150, 130, 60, 0.4, 80, 99L);
        BuildResult r = IslandBuilder.build(old, hills, 250);
        r.summary().forEach(line -> System.out.println("    " + line));
        IslandShape shape = IslandShape.of(old, new Rng(old.seed()).fork("shape"), old.wear());
        int columns = 0, wrong = 0;
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                if (shape.depthAt(dx, dz) > 0) {
                    columns++;
                    int surface = old.topAboveGround() + hills.height(dx, dz);
                    String kept = r.blocks().get(dx, surface - 3, dz), first = r.blocks().get(dx, surface - 4, dz);
                    boolean thin = surface - 4 < old.topAboveGround() - shape.depthAt(dx, dz) + 1;
                    boolean metal = kept != null && (kept.contains("blackstone") || kept.contains("copper"));   // a chain's eye
                    if (!(kept == null || metal) || !(first != null || thin)) {
                        wrong++;
                    }
                }
            }
        }
        long hostLifts = r.lifts().stream().filter(l -> Math.abs(l[0]) <= shape.reachX && Math.abs(l[1]) <= shape.reachZ).count();
        check("rough land: every column of a blank island carries the land above it", hostLifts == columns);
        check("rough land: generated rock starts right under the carried layers (" + wrong + " columns off)", wrong == 0);
        check("rough land: each lift raises the land by the island's height", r.lifts().stream().allMatch(l -> l[3] >= Limits.SMALL_TOP_MIN));
        int chainCells = 0, floating = 0;
        for (long key : r.blocks().sortedKeys()) {                          // chain lying outside the craters must hug the land
            int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
            String b = r.blocks().blockAt(key);
            int land = hills.height(x, z);
            if ((b.equals(ChainPainter.METAL) || b.equals(ChainPainter.RUST)) && y <= land + 12 && y >= land - 8) {
                chainCells++;
                boolean supported = false;
                for (int down = 1; down <= 9 && !supported; down++) {
                    String under = r.blocks().get(x, y - down, z);
                    supported = y - down <= land && (under == null || !under.equals("air")) || under != null && !under.equals("air");
                }
                floating += supported ? 0 : 1;
            }
        }
        System.out.println("    chain cells near the ground: " + chainCells + ", floating: " + floating);
        check("rough land: chains on the ground rest on the land", chainCells > 200 && floating < chainCells / 15);
        if (args.length > 0) {
            picture(r.blocks(), new File(args[0], "ROUGH_LAND.png"));
        }
    }

    private static void shapeRules(String name, IslandPlan plan, BlockBuffer blocks) {
        IslandShape shape = IslandShape.of(plan, new Rng(plan.seed()).fork("shape"), plan.wear());
        int minX = 0, maxX = 0, minZ = 0, maxZ = 0, deepest = 0;
        for (int dx = -shape.reachX; dx <= shape.reachX; dx++) {
            for (int dz = -shape.reachZ; dz <= shape.reachZ; dz++) {
                if (shape.depthAt(dx, dz) > 0) {
                    minX = Math.min(minX, dx);
                    maxX = Math.max(maxX, dx);
                    minZ = Math.min(minZ, dz);
                    maxZ = Math.max(maxZ, dz);
                    deepest = Math.max(deepest, shape.depthAt(dx, dz));
                }
            }
        }
        System.out.println("    footprint " + (maxX - minX + 1) + " by " + (maxZ - minZ + 1) + ", deepest " + deepest);
        check(name + ": footprint fits the size asked for", maxX - minX + 1 <= plan.sizeX() + 1 && maxZ - minZ + 1 <= plan.sizeZ() + 1);
        check(name + ": never deeper than planned", deepest <= plan.depth());
        boolean flat = true, falling = false;
        for (long key : blocks.sortedKeys()) {
            int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
            String b = blocks.blockAt(key);
            if (shape.depthAt(x, z) > 0 && b.equals("grass_block") && y > 5) {
                flat &= y == plan.topAboveGround();
            }
            if ((b.equals("gravel") || b.equals("sand")) && y > 8) {
                String below = blocks.get(x, y - 1, z);
                falling |= below == null || below.equals("air") || below.equals("water");
            }
        }
        check(name + ": the top is flat", flat);
        check(name + ": no sand or gravel left hanging in the air", !falling);
    }

    private static boolean same(BlockBuffer a, BlockBuffer b) {
        long[] ka = a.sortedKeys(), kb = b.sortedKeys();
        if (ka.length != kb.length) {
            return false;
        }
        for (int i = 0; i < ka.length; i++) {
            if (ka[i] != kb[i] || !a.blockAt(ka[i]).equals(b.blockAt(kb[i]))) {
                return false;
            }
        }
        return true;
    }

    /** The small-island counts by kind, from a build's summary line. */
    private static Map<String, Integer> kinds(BuildResult r) {
        Map<String, Integer> out = new java.util.TreeMap<>();
        for (String line : r.summary()) {
            if (line.startsWith("Small islands") && line.contains("(")) {
                for (String part : line.substring(line.indexOf('(') + 1).split("[,;)]")) {
                    String p = part.trim();
                    int sp = p.indexOf(' ');
                    if (sp > 0 && Character.isDigit(p.charAt(0)) && !p.contains("with a snapped")) {
                        out.merge(p.substring(sp + 1), Integer.parseInt(p.substring(0, sp)), Integer::sum);
                    }
                }
            }
        }
        return out;
    }

    private static int loose(BuildResult r) {
        int bad = 0;
        BlockBuffer b = r.blocks();
        for (long key : b.sortedKeys()) {
            String s = b.blockAt(key);
            if (s.equals("gravel") || s.equals("sand") || s.equals("red_sand") || s.endsWith("_concrete_powder")) {
                String below = b.get(BlockBuffer.keyX(key), BlockBuffer.keyY(key) - 1, BlockBuffer.keyZ(key));
                if (below != null && (below.startsWith("air") || below.startsWith("water") || below.startsWith("lava"))) {
                    bad++;
                }
            }
        }
        return bad;
    }

    /** The batch of 27 November: ore islands, two of a kind, jail buttons, greenhouses, keep loot, no loose blocks. */
    private static long ownWindmills;

    private static void batchSix() {
        int over = 0, ore = 0, total = 0, looseBlocks = 0, villageGravel = 0;
        for (long seed = 1; seed <= 6; seed++) {
            IslandType[] types = {IslandType.KEEP, IslandType.WORLD_TREE, IslandType.LAKE, IslandType.BLANK, IslandType.VILLAGE, IslandType.RESEARCH_TOWER};
            IslandType t = types[(int) (seed - 1)];
            BuildResult r = IslandBuilder.build(new IslandPlan(IslandClass.LARGE, t, t == IslandType.KEEP ? 0 : 100, 170, 160, 60, 0.4, 80, 900L + seed), 300);
            Map<String, Integer> k = kinds(r);
            ownWindmills += k.keySet().stream().filter(n -> n.startsWith("windmill")).count();
            if (t == IslandType.WORLD_TREE) {
                java.util.List<String> floorBiomes = new java.util.ArrayList<>();
                for (BiomeArea area : r.biomes()) {
                    if (area.biome().startsWith("biomeswevegone:")) {           // the tree's own (not its small islands')
                        floorBiomes.add(area.biome().split("\\|")[0]);
                    }
                }
                String topOne = floorBiomes.isEmpty() ? "" : floorBiomes.get(floorBiomes.size() - 1);
                boolean magical = java.util.Arrays.stream(WorldTree.MAGICAL).anyMatch(m -> topOne.equals("biomeswevegone:" + m));
                check("world tree: each floor its own biome, none repeated, the top (and trunk) a magical one (" + floorBiomes + ")",
                        floorBiomes.size() >= 3 && new java.util.HashSet<>(floorBiomes).size() == floorBiomes.size() && magical);
                int posts = 0;
                for (long key : r.blocks().sortedKeys()) {
                    posts += r.blocks().blockAt(key).equals("lantern") ? 1 : 0;
                }
                check("world tree: lamp posts on its floors (" + posts + " lanterns)", posts >= 10);
            }
            for (Map.Entry<String, Integer> e : k.entrySet()) {
                String n = e.getKey();
                boolean unlimited = n.startsWith("blank") || n.startsWith("biome") || n.startsWith("ore");
                if (!unlimited && e.getValue() > 2) {
                    over++;
                    System.out.println("      too many: " + t.label + " " + e);
                }
            }
            int lz = loose(r);
            if (lz > 0) {
                System.out.println("      loose blocks over air: " + t.label + " " + lz);
            }
            looseBlocks += lz;
            if (t == IslandType.VILLAGE) {
                for (Map.Entry<String, Integer> e : k.entrySet()) {
                    total += e.getValue();
                    ore += e.getKey().startsWith("ore") ? e.getValue() : 0;
                }
                int buttons = 0, plates = 0, beds = 0, villagers = 0;
                for (long key : r.blocks().sortedKeys()) {
                    String b = r.blocks().blockAt(key);
                    buttons += b.startsWith("stone_button") ? 1 : 0;
                    plates += b.startsWith("polished_blackstone_pressure_plate") ? 1 : 0;
                    beds += b.contains("_bed[") ? 1 : 0;
                    villagers += b.endsWith("#villager") ? 1 : 0;
                    if (b.startsWith("gravel") && Math.abs(BlockBuffer.keyX(key)) <= 85 && Math.abs(BlockBuffer.keyZ(key)) <= 80) {
                        villageGravel++;
                    }
                }
                System.out.println("    tiered village: " + k + "; " + buttons + " buttons, " + plates + " plates, " + villagers + " villagers");
                check("tiered village: jail cells have buttons, other rooms pressure plates", buttons > 0 && plates > 0);
                check("tiered village: villagers in it", villagers > 0);
            }
            if (t == IslandType.RESEARCH_TOWER) {
                String line = r.summary().stream().filter(l -> l.contains("greenhouses")).findFirst().orElse("");
                System.out.println("    research tower: " + line);
                check("research tower: greenhouses cover the island", line.matches(".*\\b([5-9]|\\d\\d+) greenhouses.*"));
            }
            if (t == IslandType.KEEP) {
                int chests = 0, looted = 0;
                for (long key : r.blocks().sortedKeys()) {
                    String b = r.blocks().blockAt(key);
                    if ((b.startsWith("chest") || b.startsWith("barrel")) && Math.abs(BlockBuffer.keyX(key)) < 60 && Math.abs(BlockBuffer.keyZ(key)) < 60) {
                        chests++;
                        looted += b.contains("#loot=") ? 1 : 0;
                    }
                }
                System.out.println("    keep: " + looted + " of " + chests + " chests and barrels with a loot table");
                check("keep: chests and barrels name their loot", chests > 0 && looted == chests);
                int doors = 0, gaps = 0, plates = 0, floating = 0, furniture = 0;
                BlockBuffer kb = r.blocks();
                for (long key : kb.sortedKeys()) {
                    String b = kb.blockAt(key);
                    int x = BlockBuffer.keyX(key), y = BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key);
                    if (Math.abs(x) >= 60 || Math.abs(z) >= 60) {
                        continue;
                    }
                    if (b.contains("_door") && b.contains("half=lower")) {
                        doors++;
                        boolean alongX = b.contains("facing=north") || b.contains("facing=south");
                        for (int side = -1; side <= 1; side += 2) {
                            for (int up = 0; up <= 1; up++) {
                                String n = kb.get(x + (alongX ? side : 0), y + up, z + (alongX ? 0 : side));
                                gaps += n == null || n.equals("air") ? 1 : 0;
                            }
                        }
                    }
                    if (b.contains("pressure_plate")) {
                        plates++;
                        String under = kb.get(x, y - 1, z);
                        floating += under != null && under.contains("carpet") ? 1 : 0;
                    }
                    furniture += b.equals("air#furniture") ? 1 : 0;
                }
                check("keep: every door walled in on both sides (" + gaps + " gaps by " + doors + " doors)", doors > 0 && gaps == 0);
                check("keep: no pressure plate on a carpet (" + floating + " of " + plates + ")", plates > 0 && floating == 0);
                check("keep: spots for furniture along the rooms' walls (" + furniture + ")", furniture > 10);
                BuildResult ruin = IslandBuilder.build(new IslandPlan(IslandClass.LARGE, IslandType.KEEP, 400, 170, 160, 60, 0.4, 80, 900L + seed), 300);
                int ruinDoors = 0;
                for (long key : ruin.blocks().sortedKeys()) {
                    boolean keepItself = Math.abs(BlockBuffer.keyX(key)) < 60 && Math.abs(BlockBuffer.keyZ(key)) < 60;
                    ruinDoors += keepItself && ruin.blocks().blockAt(key).contains("_door") ? 1 : 0;
                }
                check("keep: a ruined keep has no doors left (" + ruinDoors + ")", ruinDoors == 0);
            }
        }
        check("at most 2 of each kind of small island round a large island", over == 0);
        check("no windmills round a large island (scrapped) (" + ownWindmills + ")", ownWindmills == 0);
        check("tiered village: most small islands are ore islands (" + ore + " of " + total + ")", total > 0 && ore * 2 > total);
        check("no loose gravel or sand left over air or water (" + looseBlocks + ")", looseBlocks == 0);
        check("tiered village: no gravel on its island (" + villageGravel + ")", villageGravel == 0);
    }

    // ---- the floating continent --------------------------------------------------------------------------------

    private static BlockBuffer world;

    private static boolean pass(int x, int y, int z) {
        String b = world.get(x, y, z);
        if (b == null || b.equals("air") || b.startsWith("snow[") || b.equals("snow")) {
            return true;
        }
        if (b.contains("leaves") || b.contains("stairs")) {
            return false;
        }
        for (String w : new String[]{"torch", "short_grass", "fern", "sapling", "#tree", "carpet", "vines", "vine[", "poppy", "dandelion",
                "berry_bush", "wheat", "torchflower", "pep_up_flower", "carrots", "potatoes", "beetroots", "mint", "pink_petals", "daisy", "bluet", "allium", "dead_bush",
                "orchid", "cornflower", "lily", "hanging_roots", "melon_stem", "pumpkin_stem", "sugar_cane", "water"}) {
            if (b.contains(w)) {
                return true;
            }
        }
        return false;
    }

    private static boolean stand(int x, int y, int z) {
        return pass(x, y, z) && pass(x, y + 1, z) && !pass(x, y - 1, z);
    }

    /**
     * The floating continent: its rings, its pieces, the tree reaching the height limit with its top floor 10 under it,
     * the taproot down into the ground, and that a player can walk from the root hall through the root tunnels into
     * every ring island's chamber, up its tree to its top and its deck, and up the central tree to its top floor.
     */
    private static void continent() {
        long t0 = System.currentTimeMillis();
        int limitTop = 256;
        Mods.cobblemon = true;                                              // the courts, the arena's court and the Poke Ball marks
        Continent c = new Continent(7, limitTop, BiomePicker.DEFAULT, BiomePicker.DEFAULT, new SpawnSettings());
        c.summary().forEach(l -> System.out.println("    " + l));
        long ring1 = c.islands().stream().filter(i -> i.kind().equals("ring 1")).count();
        long ring2 = c.islands().stream().filter(i -> i.kind().equals("ring 2")).count();
        long small = c.islands().stream().filter(i -> i.kind().equals("small")).count();
        check("continent: ring 1 has 10 to 16 islands (" + ring1 + "), ring 2 16 to 26 (" + ring2 + "), two small per ring 2 island (" + small + ")",
                ring1 >= 10 && ring1 <= 16 && ring2 >= 16 && ring2 <= 26 && small == 2 * ring2);
        world = new BlockBuffer();
        int biggest = 0;
        boolean overlap = false;
        java.util.List<Continent.Island> big = c.islands().stream().filter(i -> !i.kind().equals("small")).toList();
        for (int a = 0; a < big.size(); a++) {
            for (int b = a + 1; b < big.size(); b++) {
                Continent.Island p = big.get(a), q = big.get(b);
                overlap |= Math.hypot(p.x() - q.x(), p.z() - q.z()) < p.reach() + q.reach() - (p.kind().equals("centre") || q.kind().equals("centre") ? 30 : 0);
            }
        }
        check("continent: no two large islands overlap", !overlap);
        int clipped = 0, underCanopy = 0, badPlots = 0, plots = 0, lights = 0, marks = 0;
        for (Continent.Piece p : c.pieces()) {
            BlockBuffer b = p.build().get().blocks();
            biggest = Math.max(biggest, b.size());
            boolean ring = p.label().contains("ring"), centre = p.label().contains("central");
            for (long k : b.sortedKeys()) {
                int x = BlockBuffer.keyX(k) + p.x(), y = BlockBuffer.keyY(k), z = BlockBuffer.keyZ(k) + p.z();
                String block = b.blockAt(k);
                world.set(x, y, z, block);
                if (ring && !block.equals("air")) {                         // nothing on a ring island reaches the central tree's leaves
                    int over = c.canopy(x, z);
                    if (over != Integer.MAX_VALUE) {
                        underCanopy++;
                        clipped += y >= over ? 1 : 0;
                    }
                }
                if (centre && block.startsWith("farmland")) {               // no plot where a branch or root comes up
                    plots++;
                    for (int q = 1; q <= 4; q++) {
                        String up = b.get(BlockBuffer.keyX(k), y + q, BlockBuffer.keyZ(k));
                        badPlots += up != null && (up.contains("_wood") || up.contains("_log")) ? 1 : 0;
                    }
                }
                if (centre && (block.startsWith("glow_lichen") || block.startsWith("cave_vines") || block.equals("shroomlight"))) {
                    lights++;
                }
                if (block.equals("green_concrete")) {
                    marks++;
                }
            }
        }
        check("continent: ring islands under the central tree keep below its leaves (" + clipped + " of " + underCanopy + " blocks above)",
                underCanopy > 0 && clipped == 0);
        check("continent: no farmland under a branch or root (" + badPlots + " of " + plots + " plots' cells)", plots > 0 && badPlots == 0);
        check("continent: the central tree is lit under its canopy (" + lights + " lights)", lights > 20000);
        int others = c.islands().size() - 1;                                // one arrow per island, on its way home (a head of 4 green)
        check("continent: an arrow on each island's way home through the root tunnels (" + marks + " head blocks, " + others + " islands)",
                marks >= others * 3 && marks <= others * 4);
        System.out.println("    " + world.size() + " blocks in " + c.pieces().size() + " pieces, the biggest " + biggest + ", in "
                + (System.currentTimeMillis() - t0) + " ms");
        check("continent: no piece is bigger than 13 million blocks", biggest < 13_000_000);
        int highest = Integer.MIN_VALUE, lowest = Integer.MAX_VALUE;
        for (int y = limitTop + 5; y > 0 && highest == Integer.MIN_VALUE; y--) {
            for (int x = -40; x <= 40 && highest == Integer.MIN_VALUE; x++) {
                if (world.get(x, y, 0) != null && !world.get(x, y, 0).equals("air")) {
                    highest = y;
                }
            }
        }
        for (int y = -40; y < 200 && lowest == Integer.MAX_VALUE; y++) {
            for (int x = -30; x <= 30; x++) {
                if (world.get(x, y, 0) != null && world.get(x, y, 0).contains("wood")) {
                    lowest = y;
                    break;
                }
            }
        }
        check("continent: the tree reaches the height limit (" + highest + " of " + limitTop + ")", highest == limitTop);
        check("continent: the braided root hangs below the island and ends in the air, above the ground (" + lowest + ")",
                lowest > 5 && lowest < c.centreTop() - Continent.CENTRE_DEPTH - 10);
        Continent.Island centre = c.islands().get(0);
        BlockBuffer seen = new BlockBuffer();
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        int[] start = {0, centre.floor() + 1, 100};
        check("continent: the root hall has a floor", stand(start[0], start[1], start[2]));
        queue.add(start);
        seen.set(start[0], start[1], start[2], "x");
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int[] d : dirs) {
                int nx = p[0] + d[0], nz = p[2] + d[1];
                for (int dy = 1; dy >= -3; dy--) {
                    int ny = p[1] + dy;
                    if (dy == 1 && !pass(p[0], p[1] + 2, p[2])) {
                        continue;
                    }
                    if (stand(nx, ny, nz)) {
                        if (seen.get(nx, ny, nz) == null) {
                            seen.set(nx, ny, nz, "x");
                            queue.add(new int[]{nx, ny, nz});
                        }
                        break;
                    }
                    if (dy <= 0 && !pass(nx, ny, nz)) {
                        break;
                    }
                }
            }
        }
        int rings = 0, chambers = 0, decks = 0, tops = 0;
        for (Continent.Island i : c.islands()) {
            if (!i.kind().startsWith("ring")) {
                continue;
            }
            rings++;
            int top = i.plan().topAboveGround();
            boolean ch = false, dk = false, tp = false;
            for (int dx = -12; dx <= 12; dx++) {
                for (int dz = -12; dz <= 12; dz++) {
                    ch |= seen.get(i.x() + dx, i.floor() + 1, i.z() + dz) != null;
                    for (int y = top + 13; y <= top + 40; y++) {             // its deck (lower under the central tree's leaves)
                        dk |= seen.get(i.x() + dx, y, i.z() + dz) != null;
                    }
                }
            }
            for (int dx = -40; dx <= 40 && !tp; dx++) {
                for (int dz = -40; dz <= 40 && !tp; dz++) {
                    tp = Math.hypot(dx, dz) > 20 && seen.get(i.x() + dx, top + 1, i.z() + dz) != null;
                }
            }
            chambers += ch ? 1 : 0;
            decks += dk ? 1 : 0;
            tops += tp ? 1 : 0;
        }
        int domes = 0, smalls = 0;
        for (Continent.Island i : c.islands()) {
            if (!i.kind().equals("small")) {
                continue;
            }
            smalls++;
            boolean in = false;
            int r = i.plan().sizeX() / 2;
            for (int dx = -r; dx <= r && !in; dx++) {
                for (int dz = -r; dz <= r && !in; dz++) {
                    in = seen.get(i.x() + dx, i.plan().topAboveGround() + 1, i.z() + dz) != null;
                }
            }
            domes += in ? 1 : 0;
        }
        check("continent: walk through the roots into every small island's dome (" + domes + " of " + smalls + ")", domes == smalls);
        boolean summit = false;
        int summitY = limitTop - 11 + 1;
        for (int dx = -150; dx <= 150 && !summit; dx++) {
            for (int dz = -150; dz <= 150 && !summit; dz++) {
                summit = seen.get(dx, summitY, dz) != null;
            }
        }
        check("continent: walk from the root hall into every ring island's chamber (" + chambers + " of " + rings + ")", chambers == rings);
        check("continent: and up every ring island's tree to its top (" + tops + ") and its deck (" + decks + ")", tops == rings && decks == rings);
        check("continent: and up the central tree's ramp to its top floor, 10 under the limit", summit);
        continentArena();
        world = null;
    }

    /** Every island has ore veins from the depth of its rock, and some are torn from deep ground (deepslate). */
    /**
     * The arena under a continent with room below it (a world as tall as the pack's): only the central island is built,
     * then walked from its root hall down a spiral root onto the arena floor.
     */
    private static void continentArena() {
        Continent c = new Continent(7, 560, BiomePicker.DEFAULT, BiomePicker.DEFAULT, new SpawnSettings());
        world = c.pieces().get(0).build().get().blocks();
        Continent.Island centre = c.islands().get(0);
        int arenaY = Integer.MIN_VALUE, court = 0, balls = 0;
        for (int y = centre.floor() - 30; y > 0 && arenaY == Integer.MIN_VALUE; y--) {
            String here = world.get(5, y, 10);                              // on the court, off its Poke Ball
            if (here != null && here.equals("light_blue_concrete")) {
                arenaY = y;
            }
        }
        for (int x = -200; x <= 200; x++) {
            for (int z = -200; z <= 200; z++) {
                String f = world.get(x, centre.floor(), z);
                court += f != null && f.equals("green_terracotta") ? 1 : 0;
                for (int y = centre.floor() + 3; y <= centre.floor() + 12 && Math.hypot(x, z) < 70; y++) {
                    String b2 = world.get(x, y, z);
                    balls += b2 != null && b2.equals("red_concrete") ? 1 : 0;
                }
            }
        }
        BlockBuffer seen = new BlockBuffer();
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        int[] start = {0, centre.floor() + 1, 100};
        queue.add(start);
        seen.set(start[0], start[1], start[2], "x");
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            if (p[1] > centre.floor() + 4) {
                continue;                                                   // only the hall and what is under it
            }
            for (int[] d : dirs) {
                int nx = p[0] + d[0], nz = p[2] + d[1];
                for (int dy = 1; dy >= -1; dy--) {                    // never more than a block up or down: no jumping, no falling
                    int ny = p[1] + dy;
                    if (dy == 1 && !pass(p[0], p[1] + 2, p[2])) {
                        continue;
                    }
                    if (stand(nx, ny, nz)) {
                        if (seen.get(nx, ny, nz) == null) {
                            seen.set(nx, ny, nz, "x");
                            queue.add(new int[]{nx, ny, nz});
                        }
                        break;
                    }
                    if (dy <= 0 && !pass(nx, ny, nz)) {
                        break;
                    }
                }
            }
        }
        if (System.getProperty("debugArena") != null) {
            int lowest = Integer.MAX_VALUE; int[] at = null;
            for (long k : seen.sortedKeys()) {
                if (BlockBuffer.keyY(k) < lowest) { lowest = BlockBuffer.keyY(k); at = new int[]{BlockBuffer.keyX(k), BlockBuffer.keyZ(k)}; }
            }
            System.out.println("   lowest reached " + lowest + " at " + java.util.Arrays.toString(at) + " (arena court top " + arenaY + ")");
            for (int y = lowest - 3; y <= lowest + 2; y++) {
                StringBuilder sb = new StringBuilder("   y" + y + ": ");
                for (int dx = -3; dx <= 3; dx++) { String q = world.get(at[0] + dx, y, at[1]); sb.append(q == null ? "." : q.replaceAll("\\[.*", "")).append(' '); }
                System.out.println(sb);
            }
        }
        boolean reached = false;
        for (int x = -30; x <= 30 && arenaY != Integer.MIN_VALUE; x++) {
            for (int z = -40; z <= 40; z++) {
                reached |= seen.get(x, arenaY + 1, z) != null;
            }
        }
        int lava = 0, unsafe = 0;
        java.util.ArrayDeque<long[]> gaps = new java.util.ArrayDeque<>();
        java.util.function.Predicate<String> burns = n -> n != null && !n.startsWith("mud_brick") && !n.contains("copper") && (n.contains("planks") || n.contains("_log") || n.contains("_wood")
                || n.contains("leaves") || n.contains("stairs") || n.contains("slab") || n.contains("fence") || n.contains("wool") || n.contains("carpet"));
        for (long k : world.sortedKeys()) {
            if (!world.blockAt(k).equals("lava")) {
                continue;
            }
            lava++;
            int x = BlockBuffer.keyX(k), y = BlockBuffer.keyY(k), z = BlockBuffer.keyZ(k);
            int[][] flow = {{1, 0, 0}, {-1, 0, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            for (int[] o : flow) {                                          // the gaps it flows into once
                String n = world.get(x + o[0], y + o[1], z + o[2]);
                if (n == null || n.equals("air")) {
                    gaps.add(new long[]{x + o[0], y + o[1], z + o[2]});
                }
            }
            for (int dx = -3; dx <= 3; dx++) {                              // nothing that burns within three blocks, every way
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        if (WorldTree.burns(world.get(x + dx, y + dy, z + dz))) {
                            unsafe++;
                            if (Boolean.getBoolean("debugArena")) System.out.println("burns " + world.get(x + dx, y + dy, z + dz) + " at " + (x+dx) + "," + (y+dy) + "," + (z+dz));
                        }
                    }
                }
            }
        }
        java.util.Set<String> flowed = new java.util.HashSet<>();            // where it flows: shut in, under glass, never far
        while (!gaps.isEmpty() && flowed.size() < 20000) {
            long[] g = gaps.poll();
            int gx = (int) g[0], gy = (int) g[1], gz = (int) g[2];
            if (!flowed.add(gx + "," + gy + "," + gz)) {
                continue;
            }
            String over = world.get(gx, gy + 1, gz);
            if ((over == null || over.equals("air")) && !flowed.contains(gx + "," + (gy + 1) + "," + gz)) {
                boolean fed = false;                                        // above it is open: fine only if lava reaches that from the side
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    String side = world.get(gx + o[0], gy + 1, gz + o[1]);
                    fed |= "lava".equals(side);
                }
                if (!fed) {
                    unsafe++;
                    if (Boolean.getBoolean("debugArena")) System.out.println("spill at " + gx + "," + gy + "," + gz);
                }
            }
            for (int[] o : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                String n = world.get(gx + o[0], gy + o[1], gz + o[2]);
                if (n == null || n.equals("air")) {
                    gaps.add(new long[]{gx + o[0], gy + o[1], gz + o[2]});
                }
            }
        }
        if (flowed.size() >= 20000) {
            unsafe += 1000;                                                 // it would run off somewhere
        }
        check("continent: the stadium's lava sealed in glass and concrete, nothing that burns within three blocks (" + unsafe + " open sides of " + lava + " lava)",
                lava > 500 && unsafe == 0);
        check("continent: an arena court in the big root, well under the island (" + (arenaY == Integer.MIN_VALUE ? "none" : arenaY) + ")",
                arenaY != Integer.MIN_VALUE && arenaY < c.centreTop() - Continent.CENTRE_DEPTH - 15);
        check("continent: walk from the root hall down a spiral root onto the arena's court and back, never a step of more than one block",
                reached);
        check("continent: four battle courts on the root hall's floor (" + court + " field blocks) and Poke Balls over the arena's ways down ("
                + balls + ")", court > 4 * 500 && balls >= 4 * 6);
    }

    private static void deepRock() {
        int deep = 0, withOre = 0, deepOres = 0, n = 30;
        for (long seed = 1; seed <= n; seed++) {
            BuildResult r = IslandBuilder.build(new IslandPlan(IslandClass.LARGE, IslandType.BLANK, 0, 130, 120, 55, 0.4, 100, 5000L + seed), 300);
            int slate = 0, stone = 0, ores = 0, slateOres = 0;
            for (long key : r.blocks().sortedKeys()) {
                int x = BlockBuffer.keyX(key), z = BlockBuffer.keyZ(key);
                if (Math.abs(x) > 70 || Math.abs(z) > 70) {
                    continue;                                               // the large island only
                }
                String b = r.blocks().blockAt(key);
                slate += b.equals("deepslate") ? 1 : 0;
                stone += b.equals("stone") ? 1 : 0;
                if (b.endsWith("_ore") || b.contains("_ore|") || b.contains("#modore")) {
                    ores++;
                    slateOres += b.startsWith("deepslate_") || b.contains("deepslate_") ? 1 : 0;
                }
            }
            deep += slate > stone ? 1 : 0;
            withOre += ores > 0 ? 1 : 0;
            deepOres += slate > stone && slateOres > 0 ? 1 : 0;
        }
        System.out.println("    " + deep + " of " + n + " islands torn from deep ground, " + withOre + " with ore veins");
        check("islands: every island has ore veins (" + withOre + " of " + n + ")", withOre == n);
        check("islands: some are torn from deep ground, with deepslate ores (" + deep + ", " + deepOres + ")", deep >= 2 && deep <= 14 && deepOres == deep);
    }

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
        failures += ok ? 0 : 1;
    }

    /** Side view (looking north) above a top view, one pixel per block. */
    private static void picture(BlockBuffer blocks, File file) throws Exception {
        Map<String, Integer> colours = new HashMap<>();
        colours.put("grass_block", 0x5d9b3a);
        colours.put("dirt", 0x8a6042);
        colours.put("stone", 0x8c8c8c);
        colours.put("deepslate", 0x4c4c52);
        colours.put("water", 0x3f76e4);
        colours.put("sand", 0xe3d9a6);
        colours.put("polished_blackstone", 0x26232b);
        colours.put("waxed_exposed_copper", 0xb06f55);
        colours.put("amethyst_block", 0x8b5fc7);
        colours.put("air", 0xdfe9f5);
        long[] keys = blocks.sortedKeys();
        int r = 0, lowY = 0, highY = 0;
        for (long key : keys) {
            r = Math.max(r, Math.max(Math.abs(BlockBuffer.keyX(key)), Math.abs(BlockBuffer.keyZ(key))));
            lowY = Math.min(lowY, BlockBuffer.keyY(key));
            highY = Math.max(highY, BlockBuffer.keyY(key));
        }
        int w = 2 * r + 1, h = highY - lowY + 1;
        BufferedImage img = new BufferedImage(w, h + 4 + w, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h + 4 + w; y++) {
                img.setRGB(x, y, y < h && highY - y <= 0 ? 0x6b5a48 : 0xffffff);
            }
        }
        int[][] depthSeen = new int[w][h];
        for (long key : keys) {                                            // side view: nearest block to the viewer wins
            int x = BlockBuffer.keyX(key) + r, y = highY - BlockBuffer.keyY(key), z = BlockBuffer.keyZ(key) + r + 1;
            String b = blocks.blockAt(key);
            if (!b.equals("air") && z > depthSeen[x][y]) {
                depthSeen[x][y] = z;
                img.setRGB(x, y, colours.getOrDefault(b, 0xa9a39a));
            }
        }
        for (long key : keys) {                                            // top view: keys run bottom-up, so the highest wins
            String b = blocks.blockAt(key);
            img.setRGB(BlockBuffer.keyX(key) + r, h + 4 + BlockBuffer.keyZ(key) + r, colours.getOrDefault(b, 0xa9a39a));
        }
        ImageIO.write(img, "png", file);
    }
}
