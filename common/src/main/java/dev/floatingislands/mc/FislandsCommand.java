package dev.floatingislands.mc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.server.level.ServerPlayer;

/**
 * /fislands build starts the questions. Each answer is its own sub-command, so the chat buttons can run them and a
 * player can also type them. /fislands undo removes the most recent creation. /fislands pregen builds the islands into an
 * already generated world (when exploreMode is off), and can be run from the server console too. /fislands tp takes a
 * player to the continent's arena or root hall, or to the nearest island of a kind.
 */
final class FislandsCommand {
    private FislandsCommand() {
    }

    /** What a sub-command does once the player is known. */
    private interface Action {
        void run(ServerPlayer player, CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, BuildWizard wizard) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("fislands").requires(source -> source.hasPermission(2));
        root.then(Commands.literal("build").executes(ctx -> run(ctx, (p, c) -> wizard.start(p))));
        root.then(Commands.literal("cancel").executes(ctx -> run(ctx, (p, c) -> wizard.cancel(p))));
        root.then(Commands.literal("confirm").executes(ctx -> run(ctx, (p, c) -> wizard.confirm(p))));
        root.then(Commands.literal("here").executes(ctx -> run(ctx, (p, c) -> wizard.position(p, p.blockPosition().below()))));
        root.then(Commands.literal("at").then(Commands.argument("pos", BlockPosArgument.blockPos())
                .executes(ctx -> run(ctx, (p, c) -> wizard.position(p, BlockPosArgument.getBlockPos(c, "pos"))))));
        LiteralArgumentBuilder<CommandSourceStack> islandClass = Commands.literal("class");
        for (String value : new String[]{"small", "large", "random"}) {
            islandClass.then(Commands.literal(value).executes(ctx -> run(ctx, (p, c) -> wizard.islandClass(p, value))));
        }
        root.then(islandClass);
        root.then(Commands.literal("age")
                .then(Commands.literal("random").executes(ctx -> run(ctx, (p, c) -> wizard.age(p, null))))
                .then(Commands.argument("value", IntegerArgumentType.integer())
                        .executes(ctx -> run(ctx, (p, c) -> wizard.age(p, IntegerArgumentType.getInteger(c, "value"))))));
        root.then(Commands.literal("size")
                .then(Commands.literal("random").executes(ctx -> run(ctx, (p, c) -> wizard.size(p, null, null))))
                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                        .executes(ctx -> run(ctx, (p, c) -> wizard.size(p, IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "z")))))));
        root.then(Commands.literal("variance").then(Commands.argument("value", IntegerArgumentType.integer())
                .executes(ctx -> run(ctx, (p, c) -> wizard.variance(p, IntegerArgumentType.getInteger(c, "value"))))));
        root.then(Commands.literal("type").then(Commands.argument("name", StringArgumentType.word())
                .executes(ctx -> run(ctx, (p, c) -> wizard.type(p, StringArgumentType.getString(c, "name"))))));
        root.then(Commands.literal("height").then(Commands.argument("value", IntegerArgumentType.integer())
                .executes(ctx -> run(ctx, (p, c) -> wizard.height(p, IntegerArgumentType.getInteger(c, "value"))))));
        root.then(Commands.literal("undo").executes(ctx -> run(ctx, (p, c) -> wizard.undo(p, false)))
                .then(Commands.literal("confirm").executes(ctx -> run(ctx, (p, c) -> wizard.undo(p, true))))
                .then(Commands.literal("keep").executes(ctx -> run(ctx, (p, c) -> p.sendSystemMessage(Chat.note("Kept."))))));
        root.then(Commands.literal("continent").executes(ctx -> run(ctx, (p, c) -> wizard.continent(p)))
                .then(Commands.literal("confirm").executes(ctx -> run(ctx, (p, c) -> wizard.continentConfirm(p))))
                .then(Commands.literal("where").executes(ctx -> reply(ctx, BuildWizard.continentWhere())))
                .then(Commands.literal("undo").executes(ctx -> run(ctx, (p, c) -> wizard.continentUndo(p, false)))
                        .then(Commands.literal("confirm").executes(ctx -> run(ctx, (p, c) -> wizard.continentUndo(p, true))))));
        root.then(Commands.literal("structures").executes(ctx -> structures(ctx)));
        root.then(Commands.literal("tp").then(Commands.argument("where", StringArgumentType.word())
                .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Teleport.places(), builder))
                .executes(ctx -> run(ctx, (p, c) -> Teleport.go(p, StringArgumentType.getString(c, "where"))))));
        root.then(Commands.literal("pregen")
                .then(Commands.literal("start").executes(ctx -> reply(ctx, Pregen.start(ctx.getSource().getServer()))))
                .then(Commands.literal("pause").executes(ctx -> reply(ctx, Pregen.pause(true))))
                .then(Commands.literal("resume").executes(ctx -> reply(ctx, Pregen.pause(false))))
                .then(Commands.literal("stop").executes(ctx -> reply(ctx, Pregen.stop())))
                .then(Commands.literal("status").executes(ctx -> reply(ctx, Pregen.status())))
                .then(Commands.literal("undo").executes(ctx -> reply(ctx, Pregen.undoLast(ctx.getSource().getLevel(), null)))));
        dispatcher.register(root);
    }

    /** Sends a reply to whoever ran the command (a player, or the server console). */
    /** Lists the Pokemon buildings, houses, barns and village styles found in the installed mods. */
    private static int structures(CommandContext<CommandSourceStack> ctx) {
        GameStructureCatalog catalog = GameStructureCatalog.get();
        if (catalog == null) {
            return reply(ctx, Chat.warning("The game's structures have not been read yet. Try again in a moment."));
        }
        catalog.listing().forEach((kind, names) -> {
            String shown = names.isEmpty() ? "none" : String.join(", ", names.subList(0, Math.min(12, names.size())))
                    + (names.size() > 12 ? " and " + (names.size() - 12) + " more" : "");
            ctx.getSource().sendSuccess(() -> Chat.note(kind + " (" + names.size() + "): " + shown), false);
        });
        return 1;
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, net.minecraft.network.chat.Component message) {
        ctx.getSource().sendSuccess(() -> message, false);
        return 1;
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Action action) throws CommandSyntaxException {
        action.run(ctx.getSource().getPlayerOrException(), ctx);
        return 1;
    }
}
