package com.micatechnologies.minecraft.sum.essentials;

import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.bad;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.good;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.info;

import com.micatechnologies.minecraft.sum.PlayerLookup;
import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import com.micatechnologies.minecraft.sum.jail.JailService;
import com.micatechnologies.minecraft.sum.permissions.Permissions;
import com.mojang.authlib.GameProfile;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.UserListBans;
import net.minecraft.server.management.UserListBansEntry;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.UsernameCache;

/** /rules, /nick, /announce, /mute, /unmute and /tempban. */
final class ChatCommands {

    private static final int MAX_NICK = 24;

    private ChatCommands() {}

    static List<EssentialsCommand> all() {
        EssentialsCommand.Completer none = (server, sender, args) -> Collections.emptyList();
        EssentialsCommand.Completer player = (server, sender, args) ->
            args.length == 1 ? Arrays.asList(server.getOnlinePlayerNames()) : Collections.emptyList();
        return Arrays.asList(
            new EssentialsCommand("rules", "rules", "/rules", ChatCommands::rules, none),
            new EssentialsCommand("nick", "nick", "/nick <name>|off, or for operators /nick <player> <name>|off",
                ChatCommands::nick, player).aliases("nickname"),
            new EssentialsCommand("announce", "announce", "/announce [message]", ChatCommands::announce, none),
            new EssentialsCommand("mute", "mute", "/mute <player> [30m|2h|7d] [reason]", ChatCommands::mute, player),
            new EssentialsCommand("unmute", "mute", "/unmute <player>", ChatCommands::unmute, player),
            new EssentialsCommand("tempban", "tempban", "/tempban <player> <30m|2h|7d> [reason]",
                ChatCommands::tempban, player));
    }

    private static void rules(MinecraftServer server, ICommandSender sender, String[] args) {
        String[] rules = ChatConfig.getRules();
        if (rules.length == 0) info(sender, "No rules have been set.");
        for (int i = 0; i < rules.length; i++) {
            sender.sendMessage(ChatText.format("&e" + (i + 1) + ". &r" + rules[i]));
        }
    }

    private static void announce(MinecraftServer server, ICommandSender sender, String[] args) {
        if (args.length > 0) {
            ChatEvents.announce(server, String.join(" ", args));
        } else if (!ChatEvents.announceNext(server)) {
            bad(sender, "There are no announcements in chat.announcements in sum.cfg.");
        }
    }

    // --- Nicknames ---

    private static void nick(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0 || args.length > 2) throw new WrongUsageException("/nick [player] <name>|off");
        GameProfile target;
        if (args.length == 2) {
            EssentialsCommand.requireOp(sender);
            target = known(server, args[0]);
        } else {
            target = EssentialsCommand.self(sender).getGameProfile();
        }
        String nick = args[args.length - 1];
        boolean off = "off".equalsIgnoreCase(nick);
        if (!off) {
            boolean colors = !(sender instanceof EntityPlayerMP)
                || Permissions.allows((EntityPlayerMP) sender, "sum.chat.color", EssentialsCommand.isOp(sender));
            if (!colors) nick = ChatText.strip(nick);
            String problem = problem(nick, target, server);
            if (problem != null) {
                bad(sender, problem);
                return;
            }
        }
        EssentialsSavedData data = EssentialsSavedData.get(server);
        data.player(target.getId()).nick = off ? "" : nick.replaceAll("&([0-9a-fk-orA-FK-OR])", "\u00a7$1");
        data.markDirty();
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(target.getId());
        if (online != null) online.refreshDisplayName();
        good(sender, off ? target.getName() + " has no nickname now."
            : target.getName() + " is now known as ~" + ChatText.strip(nick) + ".");
    }

    private static String problem(String nick, GameProfile target, MinecraftServer server) {
        String plain = ChatText.strip(nick);
        if (!plain.matches("[\\p{L}\\p{N}_.-]{2," + MAX_NICK + "}")) {
            return "A nickname is 2 to " + MAX_NICK + " letters, digits, dots, - and _.";
        }
        if (!ChatConfig.getFilter().clean(plain).equals(plain)) return "That nickname isn't allowed.";
        for (String taken : UsernameCache.getMap().values()) {
            if (plain.equalsIgnoreCase(taken) && !plain.equalsIgnoreCase(target.getName())) {
                return "That is another player's name.";
            }
        }
        return null;
    }

    // --- Moderation ---

    private static void mute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) throw new WrongUsageException("/mute <player> [30m|2h|7d] [reason]");
        GameProfile target = known(server, args[0]);
        long length = args.length > 1 ? JailService.parseDuration(args[1]) : -1;
        String reason = String.join(" ", Arrays.copyOfRange(args, length > 0 ? 2 : 1, args.length));
        EssentialsSavedData data = EssentialsSavedData.get(server);
        PlayerRecord record = data.player(target.getId());
        record.mutedUntil = until(length);
        record.muteReason = reason;
        data.markDirty();
        String how = (length > 0 ? " for " + JailService.formatDuration(length) : "")
            + (reason.isEmpty() ? "." : ": " + reason);
        good(sender, "Muted " + target.getName() + how);
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(target.getId());
        if (online != null) bad(online, "You have been muted" + how);
    }

    /** The end of something that lasts this long from now. Without a length it never ends. */
    private static long until(long length) {
        long now = System.currentTimeMillis();
        return length <= 0 || length > Long.MAX_VALUE - now ? Long.MAX_VALUE : now + length;
    }

    private static void unmute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 1) throw new WrongUsageException("/unmute <player>");
        GameProfile target = known(server, args[0]);
        EssentialsSavedData data = EssentialsSavedData.get(server);
        PlayerRecord record = data.player(target.getId());
        if (record.mutedUntil <= System.currentTimeMillis()) {
            bad(sender, target.getName() + " is not muted.");
            return;
        }
        record.mutedUntil = 0;
        record.muteReason = "";
        data.markDirty();
        good(sender, target.getName() + " can talk again.");
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(target.getId());
        if (online != null) good(online, "You can talk again.");
    }

    /** An ordinary ban with an end date, so /pardon and /banlist work on it. */
    private static void tempban(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        long length = args.length < 2 ? -1 : JailService.parseDuration(args[1]);
        if (length <= 0) throw new WrongUsageException("/tempban <player> <30m|2h|7d> [reason]");
        GameProfile target = known(server, args[0]);
        String reason = args.length == 2 ? "No reason given" : String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        // Beyond this the saved date would no longer have a four-digit year.
        Date end = new Date(Math.min(until(length), System.currentTimeMillis() + 100L * 365 * 86_400_000L));
        server.getPlayerList().getBannedPlayers().addEntry(
            new UserListBansEntry(target, new Date(), sender.getName(), end, reason));
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(target.getId());
        String time = JailService.formatDuration(length);
        if (online != null) {
            online.connection.disconnect(new TextComponentString("You are banned for " + time + ": " + reason));
        }
        good(sender, "Banned " + target.getName() + " for " + time + ": " + reason);
    }

    /**
     * The game never lifts a ban that has run out: it looks for the entry to remove under the
     * player's profile, while entries are kept under their id.
     */
    static void liftExpiredBans(MinecraftServer server) {
        UserListBans bans = server.getPlayerList().getBannedPlayers();
        if (bans.isEmpty()) return;
        Date now = new Date();
        for (String name : bans.getKeys()) {
            GameProfile profile = bans.getBannedProfile(name);
            UserListBansEntry ban = profile == null ? null : bans.getEntry(profile);
            if (ban != null && ban.getBanEndDate() != null && ban.getBanEndDate().before(now)) {
                bans.removeEntry(profile);
                Sum.LOGGER.info("[essentials] the ban of {} has run out", name);
            }
        }
    }

    static GameProfile known(MinecraftServer server, String name) throws CommandException {
        GameProfile profile = PlayerLookup.findKnown(server, name);
        if (profile == null) throw new CommandException("No player called " + name + " has been on this server.");
        return profile;
    }
}
