package com.micatechnologies.minecraft.sum.essentials;

import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.bad;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.good;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.info;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.isOp;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.requireOp;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.self;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsConfig.key;

import com.micatechnologies.minecraft.sum.PlayerLookup;
import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.essentials.EssentialsConfig.Access;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.Mail;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import com.micatechnologies.minecraft.sum.essentials.Teleports.Request;
import com.micatechnologies.minecraft.sum.jail.JailService;
import com.mojang.authlib.GameProfile;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

/** The everyday commands: getting about, kits, mail and replying to private messages. */
public final class EssentialsCommands {

    private static final int MAX_MAIL = 50;
    private static final int MAX_NAME = 32;
    private static final String HOME = "home";

    /** Who each player last wrote to or heard from, for /r. */
    private static final Map<UUID, String> LAST_CONTACT = new HashMap<>();

    private EssentialsCommands() {}

    /**
     * Brings ForgeEssentials data over if that is called for, then registers the commands. Runs once
     * the server has started, when every other mod has registered its own, so clashes can be seen.
     */
    public static void start(MinecraftServer server) {
        if (!EssentialsConfig.isEnabled()) return;
        if (Loader.isModLoaded("forgeessentials")) {
            Sum.LOGGER.info("[essentials] ForgeEssentials is installed, so SUM leaves /spawn, /home, /warp, /tpa, "
                + "/back, /kit, /mail and /r to it.");
            return;
        }
        ForgeEssentialsImport.runOnce(server);
        CommandHandler handler = (CommandHandler) server.getCommandManager();
        List<EssentialsCommand> commands = new ArrayList<>(all());
        commands.addAll(ChatCommands.all());
        commands.addAll(AdminCommands.all());
        commands.add(Tickets.command());
        for (EssentialsCommand command : commands) {
            if (command.who() == Access.OFF) continue;
            ICommand other = handler.getCommands().get(command.getName());
            if (other != null) {
                boolean replace = EssentialsConfig.isReplaceOtherMods();
                Sum.LOGGER.warn("[essentials] /{} is already provided by {}; {}. See essentials.replaceOtherMods and "
                    + "essentials.access in sum.cfg.", command.getName(), other.getClass().getName(),
                    replace ? "SUM is taking it over" : "SUM is leaving it alone");
                if (!replace) continue;
            }
            handler.registerCommand(command);
        }
    }

    public static void clear() {
        LAST_CONTACT.clear();
        Teleports.clear();
        ChatEvents.clear();
        Vanish.clear();
        Leaderboard.clear();
        com.micatechnologies.minecraft.sum.nbtedit.NbtEdit.clear();
    }

    static void rememberContact(EntityPlayerMP from, EntityPlayerMP to) {
        LAST_CONTACT.put(from.getUniqueID(), to.getName());
        LAST_CONTACT.put(to.getUniqueID(), from.getName());
    }

    private static List<String> players(MinecraftServer server) {
        return Arrays.asList(server.getOnlinePlayerNames());
    }

    private static EssentialsSavedData data(MinecraftServer server) {
        return EssentialsSavedData.get(server);
    }

    private static List<EssentialsCommand> all() {
        EssentialsCommand.Completer none = (server, sender, args) -> Collections.emptyList();
        EssentialsCommand.Completer player = (server, sender, args) ->
            args.length == 1 ? players(server) : Collections.emptyList();
        return Arrays.asList(
            new EssentialsCommand("spawn", "spawn", "/spawn", EssentialsCommands::spawn, player),
            new EssentialsCommand("setspawn", "setspawn", "/setspawn [clear]", EssentialsCommands::setSpawn,
                (server, sender, args) -> Collections.singletonList("clear")),
            new EssentialsCommand("home", "home", "/home [name] | set [name] | delete <name> | list",
                EssentialsCommands::home, EssentialsCommands::completeHome),
            new EssentialsCommand("sethome", "home", "/sethome [name]",
                (server, sender, args) -> setHome(server, sender, args.length == 0 ? HOME : args[0]), none),
            new EssentialsCommand("warp", "warp", "/warp <name> | list | <name> set | <name> delete",
                EssentialsCommands::warp, EssentialsCommands::completeWarp),
            new EssentialsCommand("tpa", "tpa", "/tpa <player>",
                (server, sender, args) -> ask(server, sender, args, false), player),
            new EssentialsCommand("tpahere", "tpahere", "/tpahere <player>",
                (server, sender, args) -> ask(server, sender, args, true), player),
            new EssentialsCommand("tpaccept", "tpa", "/tpaccept [player]",
                (server, sender, args) -> answer(server, sender, args, true), player),
            new EssentialsCommand("tpdeny", "tpa", "/tpdeny [player]",
                (server, sender, args) -> answer(server, sender, args, false), player),
            new EssentialsCommand("back", "back", "/back", EssentialsCommands::back, none),
            new EssentialsCommand("kit", "kit", "/kit [name] | <name> set [cooldown seconds] | <name> delete",
                EssentialsCommands::kit, EssentialsCommands::completeKit),
            new EssentialsCommand("mail", "mail", "/mail read | send <player> <message> | clear",
                EssentialsCommands::mail, (server, sender, args) -> args.length == 1
                    ? Arrays.asList("read", "send", "clear")
                    : args.length == 2 && "send".equalsIgnoreCase(args[0]) ? players(server) : Collections.emptyList()),
            new EssentialsCommand("r", "reply", "/r <message>", EssentialsCommands::reply, player).aliases("reply"));
    }

    // --- Spawn ---

    static Spot spawnSpot(MinecraftServer server) {
        Spot set = data(server).getSpawn();
        return set != null ? set : overworldSpawn(server);
    }

    static Spot overworldSpawn(MinecraftServer server) {
        WorldServer world = server.getWorld(0);
        BlockPos pos = world.getTopSolidOrLiquidBlock(world.getSpawnPoint());
        return new Spot(0, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
    }

    private static void spawn(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        if (args.length > 0) {
            requireOp(sender);
            player = CommandBase.getPlayer(server, sender, args[0]);
            Teleports.start(player, () -> spawnSpot(server), "You were sent to spawn.");
            good(sender, "Sending " + player.getName() + " to spawn.");
            return;
        }
        Teleports.start(player, () -> spawnSpot(server), "Welcome to spawn.");
    }

    private static void setSpawn(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length > 0 && "clear".equalsIgnoreCase(args[0])) {
            data(server).setSpawn(null);
            good(sender, "/spawn now goes to the world's own spawn point.");
            return;
        }
        Spot here = Spot.of(self(sender));
        applySpawn(server, here);
        good(sender, "Spawn set to " + here + ".");
    }

    /** In the overworld this moves the world's spawn point too, so new and bedless players arrive there. */
    static void applySpawn(MinecraftServer server, Spot spot) {
        data(server).setSpawn(spot);
        if (spot.dimension == 0) {
            server.getWorld(0).setSpawnPoint(new BlockPos(spot.x, spot.y, spot.z));
        }
    }

    // --- Homes ---

    private static void home(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        Map<String, Spot> homes = data(server).player(player.getUniqueID()).homes;
        String first = args.length == 0 ? "" : key(args[0]);
        switch (first) {
            case "set":
                setHome(server, sender, args.length < 2 ? HOME : args[1]);
                return;
            case "list":
                info(sender, homes.isEmpty() ? "You have no homes. Set one with /home set."
                    : "Homes: " + String.join(", ", homes.keySet()));
                return;
            case "delete":
                if (args.length < 2) throw new WrongUsageException("/home delete <name>");
                if (homes.remove(key(args[1])) == null) {
                    bad(sender, "You have no home called " + key(args[1]) + ".");
                } else {
                    data(server).markDirty();
                    good(sender, "Deleted home " + key(args[1]) + ".");
                }
                return;
            default:
                break;
        }
        // With a single home there is no need to remember what it is called.
        String name = !first.isEmpty() ? first
            : homes.size() == 1 ? homes.keySet().iterator().next() : HOME;
        Spot spot = homes.get(name);
        if (spot == null) {
            bad(sender, homes.isEmpty() ? "You have no home yet. Set one with /home set."
                : "You have no home called " + name + ". Yours: " + String.join(", ", homes.keySet()));
            return;
        }
        Teleports.start(player, () -> spot, HOME.equals(name) ? "Welcome home." : "Welcome to " + name + ".");
    }

    private static void setHome(MinecraftServer server, ICommandSender sender, String rawName) throws CommandException {
        EntityPlayerMP player = self(sender);
        String name = checkName(rawName);
        Map<String, Spot> homes = data(server).player(player.getUniqueID()).homes;
        int max = EssentialsConfig.getMaxHomes();
        if (!homes.containsKey(name) && homes.size() >= max && !isOp(sender)) {
            bad(sender, "You can have " + max + " home" + (max == 1 ? "" : "s")
                + ". Delete one first with /home delete <name>.");
            return;
        }
        homes.put(name, Spot.of(player));
        data(server).markDirty();
        good(sender, HOME.equals(name) ? "Home set." : "Home " + name + " set.");
    }

    private static List<String> completeHome(MinecraftServer server, ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) return Collections.emptyList();
        List<String> options = new ArrayList<>(
            data(server).player(((EntityPlayerMP) sender).getUniqueID()).homes.keySet());
        if (args.length == 1) options.addAll(Arrays.asList("set", "delete", "list"));
        return options;
    }

    /** Names that are also words the commands look for could never be reached. */
    private static String checkName(String raw) throws CommandException {
        String name = key(raw);
        if (name.isEmpty() || name.length() > MAX_NAME
            || Arrays.asList("set", "list", "delete", "del").contains(name)) {
            throw new CommandException("\"" + raw + "\" can't be used as a name.");
        }
        return name;
    }

    // --- Warps ---

    private static void warp(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        Map<String, Spot> warps = data(server).warps;
        if (args.length == 0 || args.length == 1 && "list".equalsIgnoreCase(args[0])) {
            info(sender, warps.isEmpty() ? "There are no warps." : "Warps: " + String.join(", ", warps.keySet()));
            return;
        }
        if (args.length > 1) {
            requireOp(sender);
            String action = key(args[1]);
            if (action.equals("set")) {
                String name = checkName(args[0]);
                Spot here = Spot.of(self(sender));
                warps.put(name, here);
                data(server).markDirty();
                good(sender, "Warp " + name + " set to " + here + ".");
            } else if (action.equals("delete") || action.equals("del")) {
                if (warps.remove(key(args[0])) == null) {
                    bad(sender, "There is no warp called " + key(args[0]) + ".");
                } else {
                    data(server).markDirty();
                    good(sender, "Deleted warp " + key(args[0]) + ".");
                }
            } else {
                throw new WrongUsageException("/warp <name> [set|delete]");
            }
            return;
        }
        String name = key(args[0]);
        Spot spot = warps.get(name);
        if (spot == null) {
            bad(sender, "There is no warp called " + name + ". See /warp list.");
            return;
        }
        Teleports.start(self(sender), () -> spot, "Warped to " + name + ".");
    }

    private static List<String> completeWarp(MinecraftServer server, ICommandSender sender, String[] args) {
        if (args.length == 2 && isOp(sender)) return Arrays.asList("set", "delete");
        if (args.length != 1) return Collections.emptyList();
        List<String> options = new ArrayList<>(data(server).warps.keySet());
        options.add("list");
        return options;
    }

    // --- Requests ---

    private static void ask(MinecraftServer server, ICommandSender sender, String[] args, boolean here)
        throws CommandException {
        if (args.length != 1) throw new WrongUsageException(here ? "/tpahere <player>" : "/tpa <player>");
        EntityPlayerMP from = self(sender);
        EntityPlayerMP to = CommandBase.getPlayer(server, sender, args[0]);
        if (to == from) {
            bad(sender, "You are already there.");
            return;
        }
        Teleports.ask(from, to, here);
        good(sender, "Asked " + to.getName() + ".");
        good(to, from.getName() + (here ? " would like you to teleport to them." : " would like to teleport to you.")
            + " Type /tpaccept or /tpdeny within " + EssentialsConfig.getTpaTimeoutSeconds() + " seconds.");
    }

    private static void answer(MinecraftServer server, ICommandSender sender, String[] args, boolean yes)
        throws CommandException {
        EntityPlayerMP asked = self(sender);
        Map.Entry<UUID, Request> taken = Teleports.take(asked.getUniqueID(), args.length == 0 ? null : args[0]);
        EntityPlayerMP asker = taken == null ? null : server.getPlayerList().getPlayerByUUID(taken.getKey());
        if (asker == null) {
            bad(sender, "There is no request to answer.");
            return;
        }
        if (!yes) {
            good(sender, "Turned down " + asker.getName() + ".");
            bad(asker, asked.getName() + " turned down your request.");
            return;
        }
        boolean here = taken.getValue().here;
        EntityPlayerMP mover = here ? asked : asker;
        UUID host = here ? asker.getUniqueID() : asked.getUniqueID();
        good(asker, asked.getName() + " accepted.");
        if (!here) good(asked, "Accepted. " + asker.getName() + " is on the way.");
        Teleports.start(mover, () -> {
            EntityPlayerMP there = server.getPlayerList().getPlayerByUUID(host);
            return there == null ? null : Spot.of(there);
        }, "Teleported to " + (here ? asker : asked).getName() + ".");
    }

    // --- Back ---

    private static void back(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        Spot spot = data(server).player(player.getUniqueID()).back;
        if (spot == null) {
            bad(sender, "There is nowhere to go back to yet.");
            return;
        }
        if (spot.y < 0) {
            bad(sender, "The last place you were is in the void.");
            return;
        }
        Teleports.start(player, () -> spot, "Back where you were.");
    }

    // --- Kits ---

    private static void kit(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EssentialsSavedData data = data(server);
        if (args.length == 0) {
            info(sender, data.kits.isEmpty() ? "There are no kits." : "Kits: " + String.join(", ", data.kits.keySet()));
            return;
        }
        String name = key(args[0]);
        if (args.length > 1) {
            requireOp(sender);
            editKit(data, sender, args);
            return;
        }
        Kit kit = data.kits.get(name);
        if (kit == null) {
            bad(sender, "There is no kit called " + name + ".");
            return;
        }
        EntityPlayerMP player = self(sender);
        PlayerRecord record = data.player(player.getUniqueID());
        long now = System.currentTimeMillis();
        long ready = record.kitReadyAt.getOrDefault(name, 0L);
        if (ready > now && !isOp(sender)) {
            bad(sender, kit.cooldownSeconds == Kit.ONCE ? "You have already had kit " + name + "."
                : "You can have kit " + name + " again in " + JailService.formatDuration(ready - now) + ".");
            return;
        }
        record.kitReadyAt.put(name, readyAfter(kit, now));
        data.markDirty();
        kit.giveTo(player);
        good(sender, "Here is kit " + name + ".");
    }

    static long readyAfter(Kit kit, long now) {
        return kit.cooldownSeconds == Kit.ONCE ? Long.MAX_VALUE : now + kit.cooldownSeconds * 1000L;
    }

    private static void editKit(EssentialsSavedData data, ICommandSender sender, String[] args) throws CommandException {
        String action = key(args[1]);
        if (action.equals("set")) {
            String name = checkName(args[0]);
            int cooldown = args.length < 3 ? Kit.ONCE : CommandBase.parseInt(args[2], 0);
            Kit kit = Kit.fromInventory(self(sender), cooldown);
            if (kit.isEmpty()) {
                bad(sender, "A kit is made from what you are carrying, and you are carrying nothing.");
                return;
            }
            data.kits.put(name, kit);
            data.markDirty();
            good(sender, "Saved kit " + name + " from your inventory. " + (cooldown == Kit.ONCE
                ? "Each player can have it once." : cooldown == 0 ? "It has no cooldown."
                : "Cooldown: " + JailService.formatDuration(cooldown * 1000L) + "."));
        } else if (action.equals("delete") || action.equals("del")) {
            if (data.kits.remove(key(args[0])) == null) {
                bad(sender, "There is no kit called " + key(args[0]) + ".");
            } else {
                data.markDirty();
                good(sender, "Deleted kit " + key(args[0]) + ".");
            }
        } else {
            throw new WrongUsageException("/kit <name> [set [cooldown seconds]|delete]");
        }
    }

    private static List<String> completeKit(MinecraftServer server, ICommandSender sender, String[] args) {
        if (args.length == 1) return new ArrayList<>(data(server).kits.keySet());
        return args.length == 2 && isOp(sender) ? Arrays.asList("set", "delete") : Collections.emptyList();
    }

    // --- Mail and messages ---

    private static void mail(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        EssentialsSavedData data = data(server);
        Collection<Mail> mine = data.player(player.getUniqueID()).mail;
        String action = args.length == 0 ? "read" : key(args[0]);
        switch (action) {
            case "read":
            case "readall":
                if (mine.isEmpty()) {
                    info(sender, "You have no mail.");
                    return;
                }
                SimpleDateFormat when = new SimpleDateFormat("MMM d, HH:mm");
                for (Mail mail : mine) {
                    info(sender, when.format(new Date(mail.sentAt)) + "  " + mail.sender + ": " + mail.text);
                }
                info(sender, "Type /mail clear to delete " + (mine.size() == 1 ? "it." : "them."));
                return;
            case "clear":
                mine.clear();
                data.markDirty();
                good(sender, "Your mailbox is empty.");
                return;
            case "send":
                if (args.length < 3) throw new WrongUsageException("/mail send <player> <message>");
                GameProfile to = PlayerLookup.findKnown(server, args[1]);
                if (to == null) {
                    bad(sender, "Nobody called " + args[1] + " has played here.");
                    return;
                }
                Collection<Mail> theirs = data.player(to.getId()).mail;
                if (theirs.size() >= MAX_MAIL) {
                    bad(sender, to.getName() + "'s mailbox is full.");
                    return;
                }
                theirs.add(new Mail(player.getName(), CommandBase.buildString(args, 2), System.currentTimeMillis()));
                data.markDirty();
                good(sender, "Mail sent to " + to.getName() + ".");
                EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(to.getId());
                if (online != null) info(online, "You have new mail from " + player.getName() + ". Type /mail read.");
                return;
            default:
                throw new WrongUsageException("/mail read | send <player> <message> | clear");
        }
    }

    private static void reply(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        String to = LAST_CONTACT.get(player.getUniqueID());
        if (args.length == 0) throw new WrongUsageException("/r <message>");
        if (to == null) {
            bad(sender, "There is nobody to reply to. Use /tell <player> <message> first.");
            return;
        }
        // Through the game's own /tell, so anything that logs or mutes private messages still sees it.
        server.getCommandManager().executeCommand(sender, "tell " + to + " " + CommandBase.buildString(args, 0));
    }
}
