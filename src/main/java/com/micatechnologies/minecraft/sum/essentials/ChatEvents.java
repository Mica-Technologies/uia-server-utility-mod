package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import com.micatechnologies.minecraft.sum.jail.JailService;
import com.micatechnologies.minecraft.sum.permissions.Permissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Chat lines, muting, nicknames, messages on joining, and announcements. */
public class ChatEvents {

    private static final Pattern TOKEN = Pattern.compile("\\{(prefix|suffix|name|message)}");

    /** What is left to announce this round. */
    private static final List<String> QUEUE = new ArrayList<>();
    private static int ticks;

    static boolean active() {
        return ChatConfig.isEnabled() && !Loader.isModLoaded("forgeessentials");
    }

    static void clear() {
        QUEUE.clear();
        ticks = 0;
    }

    // --- Chat ---

    /** Before anything else, so that a muted player's words are not passed on to Discord and the like. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onMutedChat(ServerChatEvent event) {
        if (refuseMuted(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onCommand(CommandEvent event) {
        if (!(event.getSender() instanceof EntityPlayerMP) || !active()) return;
        if (Arrays.asList(ChatConfig.getMutedCommands()).contains(event.getCommand().getName())
            && refuseMuted((EntityPlayerMP) event.getSender())) {
            event.setCanceled(true);
        } else if ("me".equals(event.getCommand().getName())) {
            String said = String.join(" ", event.getParameters());
            String clean = ChatConfig.getFilter().clean(said);
            if (!clean.equals(said)) event.setParameters(clean.split(" "));
        }
    }

    private static boolean refuseMuted(EntityPlayerMP player) {
        // A mute holds however it was given, so it does not depend on the chat settings being on.
        if (Loader.isModLoaded("forgeessentials")) return false;
        PlayerRecord record = EssentialsSavedData.get(player.getServer()).player(player.getUniqueID());
        long now = System.currentTimeMillis();
        if (record.mutedUntil <= now) return false;
        EssentialsCommand.bad(player, "You are muted" + (record.mutedUntil == Long.MAX_VALUE ? ""
            : " for another " + JailService.formatDuration(record.mutedUntil - now))
            + (record.muteReason.isEmpty() ? "." : ": " + record.muteReason));
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onChat(ServerChatEvent event) {
        if (!active()) return;
        EntityPlayerMP player = event.getPlayer();
        String said = event.getMessage();
        String clean = ChatConfig.getFilter().cleanColored(said);
        boolean colors = !ChatText.strip(clean).equals(clean)
            && Permissions.allows(player, "sum.chat.color", EssentialsCommand.isOp(player));
        String prefix = Permissions.prefix(player);
        String suffix = Permissions.suffix(player);
        // With nothing to add, the line stays exactly what the game made of it.
        if (clean.equals(said) && !colors && prefix.isEmpty() && suffix.isEmpty()
            && ChatConfig.DEFAULT_FORMAT.equals(ChatConfig.getFormat())) {
            return;
        }
        ITextComponent message = colors ? ChatText.format(clean) : net.minecraftforge.common.ForgeHooks.newChatWithLinks(clean);
        event.setComponent(line(ChatConfig.getFormat(), prefix, player.getDisplayName(), suffix, message));
        if (!clean.equals(said) && ChatConfig.getFilterDamage() > 0) {
            player.attackEntityFrom(DamageSource.GENERIC, ChatConfig.getFilterDamage());
        }
    }

    static ITextComponent line(String format, String prefix, ITextComponent name, String suffix, ITextComponent message) {
        ITextComponent out = new TextComponentString("");
        Matcher m = TOKEN.matcher(format);
        int from = 0;
        while (m.find()) {
            out.appendSibling(ChatText.format(format.substring(from, m.start())));
            from = m.end();
            switch (m.group(1)) {
                case "prefix": out.appendSibling(ChatText.format(prefix)); break;
                case "suffix": out.appendSibling(ChatText.format(suffix)); break;
                case "name": out.appendSibling(name); break;
                default: out.appendSibling(message); break;
            }
        }
        return out.appendSibling(ChatText.format(format.substring(from)));
    }

    /** Nicknames. The ~ shows it is not the account's name; pointing at it in chat shows that one. */
    @SubscribeEvent
    public void onName(net.minecraftforge.event.entity.player.PlayerEvent.NameFormat event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP) || !active()) return;
        MinecraftServer server = event.getEntityPlayer().getServer();
        if (server == null || server.getWorld(0) == null) return;
        String nick = EssentialsSavedData.get(server).player(event.getEntityPlayer().getUniqueID()).nick;
        if (!nick.isEmpty()) event.setDisplayname("~" + nick + net.minecraft.util.text.TextFormatting.RESET);
    }

    // --- Joining ---

    /** The game's own statistics say whether someone is new, so adding SUM to an old world greets nobody twice. */
    static boolean isFirstJoin(EntityPlayerMP player) {
        return player.getStatFile().readStat(StatList.LEAVE_GAME) == 0
            && player.getStatFile().readStat(StatList.PLAY_ONE_MINUTE) == 0;
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP) || !active()) return;
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        MinecraftServer server = player.getServer();
        if (!ChatConfig.getFirstJoinMessage().isEmpty() && isFirstJoin(player)) {
            server.getPlayerList().sendMessage(
                ChatText.format(ChatText.fill(ChatConfig.getFirstJoinMessage(), server, player)));
        }
        for (String text : ChatConfig.getLoginMessages()) {
            player.sendMessage(ChatText.format(ChatText.fill(text, server, player)));
        }
    }

    // --- Announcements ---

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ChatConfig.getAnnouncementSeconds() == 0 || !active()) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || server.getCurrentPlayerCount() == 0) return;
        if (++ticks < ChatConfig.getAnnouncementSeconds() * 20) return;
        ticks = 0;
        announceNext(server);
    }

    static boolean announceNext(MinecraftServer server) {
        String next = next(QUEUE, ChatConfig.getAnnouncements(), ChatConfig.isAnnouncementsShuffled());
        if (next != null) announce(server, next);
        return next != null;
    }

    static void announce(MinecraftServer server, String text) {
        server.getPlayerList().sendMessage(ChatText.format(ChatText.fill(text, server, null)));
    }

    /** Every message once before any comes again, also when the list changed in between. */
    @Nullable
    static String next(List<String> queue, String[] all, boolean shuffled) {
        queue.retainAll(Arrays.asList(all));
        if (queue.isEmpty()) {
            queue.addAll(Arrays.asList(all));
            if (shuffled) Collections.shuffle(queue);
        }
        return queue.isEmpty() ? null : queue.remove(0);
    }
}
