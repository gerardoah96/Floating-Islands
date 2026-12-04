package dev.floatingislands.mc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Furniture from whatever furniture mods are installed (Cobblemon's and Create's add-ons, Macaw's, Another Furniture,
 * Furnitury, Design n' Decor...), for the keep's rooms. Only single blocks: nothing in two halves (tall cabinets, beds)
 * and nothing that is really a building block (stairs, slabs, doors, panes). Each turned a random way.
 */
final class Furniture {
    private static final String[] MODS = {"furni", "createdeco", "design_decor", "cobblefurni", "another_furniture"};
    private static final String[] NOT = {"door", "stairs", "slab", "wall", "fence", "pane", "glass", "log", "planks", "ore", "button", "pressure",
            "sign", "banner", "bed", "ladder", "tall", "upper", "lower", "_top", "bottom", "brick", "tile", "block", "pillar", "beam", "frame", "rail",
            "roof", "window", "carpet", "curtain", "awning"};
    private static volatile List<Block> blocks;

    private Furniture() {
    }

    /** A random piece, turned a random way, or null without any furniture mod. */
    static BlockState pick(RandomSource random) {
        List<Block> list = blocks();
        if (list.isEmpty()) {
            return null;
        }
        BlockState state = list.get(random.nextInt(list.size())).defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random));
        }
        return state;
    }

    private static List<Block> blocks() {
        List<Block> list = blocks;
        if (list == null) {
            list = new ArrayList<>();
            for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
                var id = entry.getKey().location();
                String ns = id.getNamespace().toLowerCase(Locale.ROOT), path = id.getPath().toLowerCase(Locale.ROOT);
                boolean mod = false;
                for (String m : MODS) {
                    mod |= ns.contains(m);
                }
                boolean skip = false;
                for (String n : NOT) {
                    skip |= path.contains(n);
                }
                if (!mod || skip || twoPart(entry.getValue().defaultBlockState())) {
                    continue;
                }
                list.add(entry.getValue());
            }
            list.sort(java.util.Comparator.comparing(b -> BuiltInRegistries.BLOCK.getKey(b).toString()));
            blocks = list;
            FloatingIslandsMod.LOG.info("Floating Islands: {} pieces of furniture for the keeps' rooms", list.size());
        }
        return list;
    }

    /** True for blocks made of two or more parts (a tall cabinet's halves, a bed's head and foot, a sofa's sections). */
    private static boolean twoPart(BlockState state) {
        for (Property<?> p : state.getProperties()) {
            String name = p.getName();
            if (name.equals("half") || name.equals("part") || name.contains("section") || name.equals("type") || name.contains("connect")) {
                return true;
            }
        }
        return false;
    }

    static void reset() {
        blocks = null;
    }
}
