package dev.floatingislands.mc;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Small helpers for chat messages with clickable choices. */
final class Chat {
    private Chat() {
    }

    /** A choice that runs a command when clicked. */
    static MutableComponent button(String label, String command) {
        return Component.literal(label + " ").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command))));
    }

    /** A choice that puts a command in the chat box, for the player to finish typing. */
    static MutableComponent typed(String label, String command) {
        return Component.literal(label + " ").withStyle(style -> style.withColor(ChatFormatting.YELLOW)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click, then type: " + command + "..."))));
    }

    /** A choice that cannot be picked here: greyed out and struck through, with the reason on hover. */
    static MutableComponent disabled(String label, String reason) {
        return Component.literal(label + " ").withStyle(style -> style.withColor(ChatFormatting.DARK_GRAY).withStrikethrough(true)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(reason))));
    }

    static MutableComponent question(String text) {
        return Component.literal(text + " ").withStyle(ChatFormatting.GOLD);
    }

    static MutableComponent note(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    static MutableComponent warning(String text) {
        return Component.literal(text).withStyle(ChatFormatting.RED);
    }
}
