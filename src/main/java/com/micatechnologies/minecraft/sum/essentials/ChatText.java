package com.micatechnologies.minecraft.sum.essentials;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.ForgeHooks;

/** Turns text with {@code &c}-style codes into chat, with links that can be clicked. */
final class ChatText {

    private static final Pattern CODE = Pattern.compile("[&\u00a7]([0-9a-fk-or])", Pattern.CASE_INSENSITIVE);

    private ChatText() {}

    /**
     * Codes become styles rather than staying in the text, because links are looked for in the text:
     * in {@code &nhttps://a.b} the n would become part of the address.
     */
    static ITextComponent format(String text) {
        ITextComponent out = new TextComponentString("");
        Style style = new Style();
        Matcher m = CODE.matcher(text);
        int from = 0;
        while (m.find()) {
            append(out, text.substring(from, m.start()), style);
            from = m.end();
            style = apply(style, m.group(1).toLowerCase(Locale.ROOT).charAt(0));
        }
        append(out, text.substring(from), style);
        return out;
    }

    private static Style apply(Style before, char code) {
        Style style = before.createShallowCopy();
        switch (code) {
            case 'k': return style.setObfuscated(true);
            case 'l': return style.setBold(true);
            case 'm': return style.setStrikethrough(true);
            case 'n': return style.setUnderlined(true);
            case 'o': return style.setItalic(true);
            case 'r': return new Style();
            // As in the game itself, a color also ends bold and the like.
            default: return new Style().setColor(TextFormatting.values()[Character.digit(code, 16)]);
        }
    }

    private static void append(ITextComponent out, String text, Style style) {
        if (text.isEmpty()) return;
        ITextComponent part = new TextComponentString("").setStyle(style);
        ITextComponent linked = ForgeHooks.newChatWithLinks(text);
        if (style.getColor() != null) {
            // A link keeps the color it was given instead of turning blue.
            for (ITextComponent piece : linked.getSiblings()) {
                if (piece.getStyle().getClickEvent() != null) piece.getStyle().setColor(null);
            }
        }
        out.appendSibling(part.appendSibling(linked));
    }

    static String strip(String text) { return CODE.matcher(text).replaceAll(""); }

    /** Fills in what a text says about the server and, if there is one, the player it is for. */
    static String fill(String text, MinecraftServer server, @Nullable EntityPlayer player) {
        return text.replace("@player", player == null ? "everyone" : player.getName())
            .replace("@online", String.valueOf(server.getCurrentPlayerCount()))
            .replace("@worldtimeclock@", worldClock(server.getWorld(0).getWorldTime()))
            .replace("@realtime@", LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)));
    }

    /** Time in the world, where a day of 24000 ticks starts at six in the morning. */
    static String worldClock(long ticks) {
        long minutes = (Math.floorMod(ticks, 24000L) + 6000L) % 24000L * 60L / 1000L;
        return LocalTime.of((int) (minutes / 60), (int) (minutes % 60))
            .format(DateTimeFormatter.ofPattern("h:mm a", Locale.US));
    }
}
