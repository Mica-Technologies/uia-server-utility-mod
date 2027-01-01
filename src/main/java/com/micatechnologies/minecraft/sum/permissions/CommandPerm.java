package com.micatechnologies.minecraft.sum.permissions;

import com.micatechnologies.minecraft.sum.PlayerLookup;
import com.micatechnologies.minecraft.sum.jail.JailService;
import com.micatechnologies.minecraft.sum.permissions.PermissionStore.Answer;
import com.micatechnologies.minecraft.sum.permissions.PermissionStore.Group;
import com.micatechnologies.minecraft.sum.permissions.PermissionStore.Player;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;

/** {@code /perm}: groups, members and permissions. */
final class CommandPerm extends CommandBase {

    private static final int PAGE = 12;
    private static final String GROUP_USAGE = "/perm group <group> [create|delete|add <player>|remove <player>|"
        + "allow <permission>|deny <permission>|clear <permission>|prefix <text>|suffix <text>|priority <number>|"
        + "include <group>|exclude <group>|page <number>]";
    private static final String USER_USAGE = "/perm user <player> [allow|deny|clear <permission>]";
    private static final String USAGE = "/perm groups | group <group> ... | user <player> ... | check <player> <permission> | reload";

    @Override
    public String getName() { return "perm"; }

    @Override
    public String getUsage(ICommandSender sender) { return USAGE; }

    /** Operators can always get in, whatever the groups say, or a wrong entry could lock everyone out. */
    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        if (!(sender instanceof EntityPlayerMP)) return sender.canUseCommand(3, getName());
        EntityPlayerMP player = (EntityPlayerMP) sender;
        return Permissions.isOp(player.getGameProfile())
            || Boolean.TRUE.equals(Permissions.check(player.getGameProfile(), "command.perm"));
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        PermissionStore store = Permissions.store();
        if (args.length == 0 || store == null) throw new WrongUsageException(USAGE);
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "groups":
                for (String name : store.groupNames()) {
                    Group group = store.group(name);
                    List<String> members = store.members(name);
                    say(sender, name + " (priority " + group.priority + "): " + describe(name, members));
                }
                break;
            case "group":
                if (args.length < 2) throw new WrongUsageException(GROUP_USAGE);
                group(server, sender, store, PermissionStore.key(args[1]), Arrays.copyOfRange(args, 2, args.length));
                break;
            case "user":
                if (args.length < 2) throw new WrongUsageException(USER_USAGE);
                user(sender, store, profile(server, args[1]), Arrays.copyOfRange(args, 2, args.length));
                break;
            case "check":
                if (args.length != 3) throw new WrongUsageException("/perm check <player> <permission>");
                GameProfile profile = profile(server, args[1]);
                Answer answer = Permissions.ask(profile.getId(), Permissions.isOp(profile), args[2]);
                say(sender, answer == null
                    ? profile.getName() + " has no entry for " + args[2] + ", so the usual rule holds."
                    : args[2] + " is " + (answer.allowed ? "allowed" : "refused") + " for " + profile.getName() + ", by "
                        + answer.entry + " of " + answer.from + ".");
                break;
            case "reload":
                if (!Permissions.reload()) throw new CommandException("The permissions file can't be read. The log says why.");
                good(sender, "Permissions read again.");
                break;
            default:
                throw new WrongUsageException(USAGE);
        }
        if (Permissions.isLocked()) {
            JailService.send(sender, TextFormatting.RED, "The permissions file can't be read, so only operators can build. "
                + "Fix it and run /perm reload.");
        }
    }

    private static String describe(String name, List<String> members) {
        switch (name) {
            case PermissionStore.EVERYONE: return "every player";
            case PermissionStore.GUESTS: return "players in no other group";
            case PermissionStore.OPS: return "operators" + (members.isEmpty() ? "" : ", " + String.join(", ", members));
            default: return members.isEmpty() ? "nobody" : String.join(", ", members);
        }
    }

    private static void group(MinecraftServer server, ICommandSender sender, PermissionStore store, String name,
                              String[] args) throws CommandException {
        Group group = store.group(name);
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if ("create".equals(action)) {
            if (group != null) throw new CommandException("There already is a group called " + name + ".");
            if (!name.matches("[a-z0-9_-]{1,32}")) {
                throw new CommandException("Group names are up to 32 letters, digits, - and _.");
            }
            store.createGroup(name, 20);
            save();
            good(sender, "Created " + name + " with priority 20.");
            return;
        }
        if (group == null) throw new CommandException("There is no group called " + name + ".");
        String rest = args.length < 2 ? "" : String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        if (rest.isEmpty() && !Arrays.asList("", "delete", "prefix", "suffix").contains(action)) {
            throw new WrongUsageException(GROUP_USAGE);
        }
        String done;
        switch (action) {
            case "":
            case "page":
                say(sender, name + ": priority " + group.priority + ", prefix \"" + group.prefix + "\", suffix \""
                    + group.suffix + "\", includes " + (group.includes.isEmpty() ? "nothing" : String.join(", ", group.includes))
                    + ", members: " + describe(name, store.members(name)));
                list(sender, group.nodes, action.isEmpty() ? 1 : parseInt(rest, 1));
                return;
            case "delete":
                if (PermissionStore.isBuiltIn(name)) throw new CommandException("The group " + name + " is always there.");
                store.deleteGroup(name);
                done = "Deleted " + name + ".";
                break;
            case "add":
            case "remove": {
                if (PermissionStore.EVERYONE.equals(name) || PermissionStore.GUESTS.equals(name)) {
                    throw new CommandException("Nobody is added to " + name + ": it is " + describe(name, Collections.emptyList()) + ".");
                }
                GameProfile profile = profile(server, rest);
                Player player = store.player(profile.getId(), profile.getName());
                boolean add = "add".equals(action);
                if (!store.change(player.groups, name, add)) {
                    throw new CommandException(profile.getName() + (add ? " is already in " : " is not in ") + name + ".");
                }
                done = profile.getName() + (add ? " is now in " : " is no longer in ") + name + ".";
                break;
            }
            case "allow":
            case "deny":
            case "clear":
                done = node(store, group.nodes, action, rest, name);
                break;
            case "prefix":
                group.prefix = rest;
                done = "Prefix of " + name + ": \"" + rest + "\"";
                break;
            case "suffix":
                group.suffix = rest;
                done = "Suffix of " + name + ": \"" + rest + "\"";
                break;
            case "priority":
                group.priority = parseInt(rest);
                done = name + " now has priority " + group.priority + ".";
                break;
            case "include":
            case "exclude": {
                boolean add = "include".equals(action);
                if (add && store.group(rest) == null) throw new CommandException("There is no group called " + rest + ".");
                store.change(group.includes, rest, add);
                done = name + (add ? " now includes " : " no longer includes ") + PermissionStore.key(rest) + ".";
                break;
            }
            default:
                throw new WrongUsageException(GROUP_USAGE);
        }
        save();
        good(sender, done);
    }

    private static void user(ICommandSender sender, PermissionStore store, GameProfile profile, String[] args)
        throws CommandException {
        if (args.length == 0) {
            Player known = store.knownPlayer(profile.getId());
            say(sender, profile.getName() + " is in: "
                + String.join(", ", store.groupsOf(profile.getId(), Permissions.isOp(profile))));
            list(sender, known == null ? Collections.emptyMap() : known.nodes, 1);
            return;
        }
        if (args.length != 2 || !Arrays.asList("allow", "deny", "clear").contains(args[0].toLowerCase(Locale.ROOT))) {
            throw new WrongUsageException(USER_USAGE);
        }
        Player player = store.player(profile.getId(), profile.getName());
        String done = node(store, player.nodes, args[0].toLowerCase(Locale.ROOT), args[1], profile.getName());
        save();
        good(sender, done);
    }

    private static String node(PermissionStore store, Map<String, Boolean> nodes, String action, String node, String who)
        throws CommandException {
        if (node.indexOf(' ') >= 0) throw new CommandException("A permission has no spaces in it.");
        store.set(nodes, node, "clear".equals(action) ? null : Boolean.valueOf("allow".equals(action)));
        return PermissionStore.key(node) + ("clear".equals(action) ? " has no entry any more for "
            : "allow".equals(action) ? " is now allowed for " : " is now refused for ") + who + ".";
    }

    private static void list(ICommandSender sender, Map<String, Boolean> nodes, int page) {
        List<String> lines = new ArrayList<>();
        nodes.forEach((node, allowed) -> lines.add((allowed ? "+ " : "- ") + node));
        int pages = Math.max(1, (lines.size() + PAGE - 1) / PAGE);
        int shown = Math.min(page, pages);
        say(sender, lines.isEmpty() ? "No permissions of its own." : "Permissions, page " + shown + " of " + pages + ":");
        lines.stream().skip((shown - 1L) * PAGE).limit(PAGE).forEach(line -> say(sender, line));
    }

    private static GameProfile profile(MinecraftServer server, String name) throws CommandException {
        GameProfile profile = PlayerLookup.findKnown(server, name);
        if (profile == null) throw new CommandException("No player called " + name + " has been on this server.");
        return profile;
    }

    private static void save() throws CommandException {
        try {
            Permissions.save();
        } catch (IOException e) {
            throw new CommandException("Changed for now, but not saved: " + e.getMessage());
        }
    }

    private static void say(ICommandSender sender, String text) { JailService.send(sender, TextFormatting.GRAY, text); }

    private static void good(ICommandSender sender, String text) { JailService.send(sender, TextFormatting.GREEN, text); }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos target) {
        PermissionStore store = Permissions.store();
        if (store == null) return Collections.emptyList();
        String[] players = server.getOnlinePlayerNames();
        boolean group = "group".equalsIgnoreCase(args[0]);
        switch (args.length) {
            case 1:
                return getListOfStringsMatchingLastWord(args, "groups", "group", "user", "check", "reload");
            case 2:
                return group ? getListOfStringsMatchingLastWord(args, store.groupNames())
                    : getListOfStringsMatchingLastWord(args, players);
            case 3:
                if ("user".equalsIgnoreCase(args[0])) return getListOfStringsMatchingLastWord(args, "allow", "deny", "clear");
                return !group ? Collections.emptyList() : getListOfStringsMatchingLastWord(args, "create", "delete", "add",
                    "remove", "allow", "deny", "clear", "prefix", "suffix", "priority", "include", "exclude", "page");
            case 4:
                if (group && "add".equalsIgnoreCase(args[2])) return getListOfStringsMatchingLastWord(args, players);
                if (group && "remove".equalsIgnoreCase(args[2])) {
                    return getListOfStringsMatchingLastWord(args, store.members(args[1]));
                }
                if (group && args[2].toLowerCase(Locale.ROOT).endsWith("clude")) {
                    return getListOfStringsMatchingLastWord(args, store.groupNames());
                }
                return Collections.emptyList();
            default:
                return Collections.emptyList();
        }
    }
}
