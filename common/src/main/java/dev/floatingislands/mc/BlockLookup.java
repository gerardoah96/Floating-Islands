package dev.floatingislands.mc;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Turns the generator's block names, such as "oak_leaves[persistent=true]", into game block states. Shared by the
 * build command and the world-generation threads, so the cache is thread-safe.
 */
final class BlockLookup {
    static final BlockLookup INSTANCE = new BlockLookup();
    private final Map<String, BlockState> cache = new ConcurrentHashMap<>();

    private BlockLookup() {
    }

    /**
     * The block for a name. "a|b|c" means the first of those the game knows (so a modded block can be preferred, with a
     * vanilla one to fall back on); anything after a '#' is a note for the placer (loot, flowing water), not part of the block.
     */
    BlockState get(String name) {
        return cache.computeIfAbsent(name, BlockLookup::resolve);
    }

    /** The note after '#' in a block name ("flow", "loot=chests/simple_dungeon"), or null if there is none. */
    static String note(String name) {
        int hash = name.indexOf('#');
        return hash < 0 ? null : name.substring(hash + 1);
    }

    private static BlockState resolve(String full) {
        int hash = full.indexOf('#');
        String name = hash < 0 ? full : full.substring(0, hash);
        String[] options = name.split("\\|");
        for (int i = 0; i < options.length; i++) {
            String option = options[i].startsWith("iron_chain") ? "chain" + options[i].substring(10) : options[i];
            BlockState state = parse(option, i == options.length - 1);
            if (state != null) {
                return state;
            }
        }
        return Blocks.STONE.defaultBlockState();
    }

    /** Null if the block is unknown and another option follows; the last option falls back to stone with a warning. */
    private static BlockState parse(String name, boolean last) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), name, false).blockState();
        } catch (CommandSyntaxException e) {
            if (!last) {
                return null;
            }
            FloatingIslandsMod.LOG.warn("Unknown block '{}', using stone instead", name);
            return Blocks.STONE.defaultBlockState();
        }
    }
}
