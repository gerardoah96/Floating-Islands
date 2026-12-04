package dev.floatingislands.mc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.Fluids;

/**
 * What happens to one of the generator's blocks around its placing, shared by world generation and the build command.
 * The generator marks some blocks with a note after '#':
 * - "flow": water told to start flowing (the end of a channel, at an island's edge, so it spills as a waterfall);
 * - "loot=...": the chest's or barrel's loot table (any chest or barrel without one gets an ordinary one), so mods like
 *   Lootr can give each player their own loot;
 * - "modore": a random ore from those every installed mod registers (the shared ore tags), or plain rock without any;
 * - "tree" (or "tree=12": at most 12 tall, so it stays under a floor above): grown into a random tree from any installed
 *   mod or vanilla (a sapling stays if none fits);
 * - "furniture": a random piece of furniture from an installed furniture mod (Cobblemon's and Create's add-ons, Macaw's,
 *   Another Furniture...), or nothing without one;
 * - "villager": a villager is added there ("villager=cleric": one with that job, kept for good).
 */
final class Placing {
    private static final TagKey<Block> ORES_STONE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/stone"));
    private static final TagKey<Block> ORES_DEEP = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores_in_ground/deepslate"));
    private static final String[] TOO_BIG = {"mega", "giant", "huge", "fancy", "tall", "large", "big", "super", "fallen", "dead", "bush", "fungus"};
    private static volatile List<BlockState> stoneOres, deepOres;
    private static volatile List<Holder<ConfiguredFeature<?, ?>>> trees;

    private Placing() {
    }

    /** The block to place for a name, with "modore" turned into a modded ore picked by the position. */
    static BlockState resolve(String name, BlockState state, BlockPos pos) {
        if (!"modore".equals(BlockLookup.note(name))) {
            return state;
        }
        List<BlockState> ores = state.is(Blocks.DEEPSLATE) ? deepOres() : stoneOres();
        return ores.isEmpty() ? state : ores.get(Math.floorMod(pos.hashCode() * 31 + 7, ores.size()));
    }

    private static List<BlockState> stoneOres() {
        if (stoneOres == null) {
            stoneOres = modded(ORES_STONE);
        }
        return stoneOres;
    }

    private static List<BlockState> deepOres() {
        if (deepOres == null) {
            deepOres = modded(ORES_DEEP);
        }
        return deepOres;
    }

    /** The ores in a shared tag that come from mods (vanilla ores are placed by name, with their own rarity). */
    private static List<BlockState> modded(TagKey<Block> tag) {
        List<BlockState> out = new ArrayList<>();
        for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) {
            if (h.unwrapKey().isPresent() && !h.unwrapKey().get().location().getNamespace().equals("minecraft")) {
                out.add(h.value().defaultBlockState());
            }
        }
        return out;
    }

    /** Forgets the lists read from tags and registries, when the server stops (another world may have other mods' data). */
    static void reset() {
        stoneOres = null;
        deepOres = null;
        trees = null;
        Furniture.reset();
    }

    static void after(LevelAccessor level, BlockPos pos, BlockState state, String name, boolean loot, RandomSource random) {
        String note = BlockLookup.note(name);
        if ("flow".equals(note)) {
            level.scheduleTick(pos, Fluids.WATER, 2);
            return;
        }
        boolean container = state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.BARREL);
        boolean marked = note != null && note.startsWith("loot=");
        if (!loot || !container) {
            return;
        }
        String table = marked ? note.substring(5) : defaultTable(level);
        ResourceLocation id = ResourceLocation.tryParse(table.contains(":") ? table : "minecraft:" + table);
        if (id != null) {
            RandomizableContainer.setBlockEntityLootTable(level, random, pos, ResourceKey.create(Registries.LOOT_TABLE, id));
        }
    }

    /** True if the block's note asks for a tree or a villager, which need the level itself (handled by the caller). */
    static boolean needsLevel(String name) {
        String note = BlockLookup.note(name);
        return note != null && (note.startsWith("tree") || note.startsWith("villager") || note.equals("furniture"));
    }

    /**
     * Grows a random tree from any installed mod (or vanilla) at a sapling marked "tree", or adds a villager at a cell
     * marked "villager". Trees too big for an island floor are left out; if none takes, the sapling stays.
     */
    static void living(WorldGenLevel level, ChunkGenerator generator, BlockPos pos, String name, RandomSource random) {
        String note = BlockLookup.note(name);
        if ("furniture".equals(note)) {
            BlockState piece = Furniture.pick(random);
            if (piece != null && piece.canSurvive(level, pos)) {
                level.setBlock(pos, piece, Block.UPDATE_CLIENTS);
            }
        } else if (note != null && note.startsWith("tree")) {
            List<Holder<ConfiguredFeature<?, ?>>> all = trees(level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE));
            if (all.isEmpty()) {
                return;
            }
            int limit = note.startsWith("tree=") ? Integer.parseInt(note.substring(5)) : 40;
            BlockState sapling = level.getBlockState(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            int reach = 7, high = 45;
            BlockState[] before = new BlockState[(2 * reach + 1) * (2 * reach + 1) * high];
            if (limit < 40) {
                for (int i = 0; i < before.length; i++) {
                    before[i] = level.getBlockState(cell(pos, i, reach, high));
                }
            }
            for (int tries = 0; tries < 4; tries++) {
                Holder<ConfiguredFeature<?, ?>> tree = all.get(random.nextInt(all.size()));
                try {
                    if (!tree.value().place(level, generator, random, pos)) {
                        continue;
                    }
                    if (limit >= 40 || fits(level, pos, before, limit, reach, high)) {
                        return;
                    }
                    for (int i = 0; i < before.length; i++) {               // too tall for the room under the floor above: taken back
                        BlockPos p = cell(pos, i, reach, high);
                        if (level.getBlockState(p) != before[i]) {
                            level.setBlock(p, before[i], Block.UPDATE_CLIENTS);
                        }
                    }
                } catch (RuntimeException e) {
                    FloatingIslandsMod.LOG.debug("A tree could not grow on an island: {}", e.toString());
                }
            }
            level.setBlock(pos, sapling, Block.UPDATE_CLIENTS);                   // none fitted: the sapling grows on its own later
        } else if (note != null && note.startsWith("villager")) {
            Level world = level.getLevel();
            Villager villager = EntityType.VILLAGER.create(world);
            if (villager != null) {
                villager.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360, 0);
                if (level instanceof ServerLevelAccessor server) {
                    villager.finalizeSpawn(server, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null);
                }
                if (note.startsWith("villager=")) {                             // a villager with a job, kept for good (as if it had traded)
                    ResourceLocation job = ResourceLocation.tryParse(note.substring(9).contains(":") ? note.substring(9) : "minecraft:" + note.substring(9));
                    net.minecraft.world.entity.npc.VillagerProfession profession = job == null ? null
                            : BuiltInRegistries.VILLAGER_PROFESSION.getOptional(job).orElse(null);
                    if (profession != null) {
                        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
                        villager.setVillagerXp(1);
                    }
                }
                level.addFreshEntity(villager);
                lastVillager = villager.getUUID();
            }
        }
    }

    /** The i-th cell of the box round a tree's spot: reach either side, high blocks up from it. */
    private static BlockPos cell(BlockPos pos, int i, int reach, int high) {
        int side = 2 * reach + 1;
        return pos.offset(i % side - reach, i / (side * side), (i / side) % side - reach);
    }

    /** True if the tree that just grew changed nothing higher than limit above its spot. */
    private static boolean fits(WorldGenLevel level, BlockPos pos, BlockState[] before, int limit, int reach, int high) {
        int side = 2 * reach + 1;
        for (int i = side * side * (limit + 1); i < before.length; i++) {
            if (level.getBlockState(cell(pos, i, reach, high)) != before[i]) {
                return false;
            }
        }
        return true;
    }

    /** The last villager added, so the build command can remember it for undo. */
    static java.util.UUID lastVillager;

    /** Every tree the game and installed mods can grow with the ordinary tree feature, leaving out the huge ones. */
    private static List<Holder<ConfiguredFeature<?, ?>>> trees(Registry<ConfiguredFeature<?, ?>> registry) {
        List<Holder<ConfiguredFeature<?, ?>>> list = trees;
        if (list == null) {
            list = new ArrayList<>();
            for (var entry : registry.entrySet()) {
                String path = entry.getKey().location().getPath().toLowerCase(Locale.ROOT);
                boolean big = false;
                for (String w : TOO_BIG) {
                    big |= path.contains(w);
                }
                if (entry.getValue().feature() == Feature.TREE && !big) {
                    registry.getHolder(entry.getKey()).ifPresent(list::add);
                }
            }
            list.sort(java.util.Comparator.comparing(h -> h.unwrapKey().map(k -> k.location().toString()).orElse("")));
            trees = list;
            FloatingIslandsMod.LOG.info("Floating Islands: {} kinds of tree for the world tree's floors", list.size());
        }
        return list;
    }

    /** A chest with no loot named: an ordinary dungeon chest's worth, or a ruined portal's out of the overworld. */
    private static String defaultTable(LevelAccessor level) {
        Level l = level instanceof Level direct ? direct : level instanceof WorldGenLevel gen ? gen.getLevel() : null;
        return l != null && l.dimension() != Level.OVERWORLD ? "chests/ruined_portal" : "chests/simple_dungeon";
    }
}
