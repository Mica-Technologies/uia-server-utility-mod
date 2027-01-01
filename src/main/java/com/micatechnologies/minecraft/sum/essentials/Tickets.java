package com.micatechnologies.minecraft.sum.essentials;

import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.good;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.info;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.self;

import com.micatechnologies.minecraft.sum.jail.JailService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.config.Configuration;

/** {@code /ticket}: players ask for help, and those with sum.tickets see to it. */
final class Tickets {

    private static final int MAX_OPEN = 5;
    private static final int PER_PAGE = 8;
    private static final String USAGE = "/ticket <new|list|view|tp|close>";

    private static String[] categories = {};
    private static Configuration config;

    static final class Ticket {
        final int id;
        final UUID by;
        final String name;
        final String category;
        final String text;
        final Spot where;
        final long at;

        Ticket(int id, UUID by, String name, String category, String text, Spot where, long at) {
            this.id = id;
            this.by = by;
            this.name = name;
            this.category = category;
            this.text = text;
            this.where = where;
            this.at = at;
        }

        NBTTagCompound toNbt() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Id", id);
            tag.setUniqueId("By", by);
            tag.setString("Name", name);
            tag.setString("Category", category);
            tag.setString("Text", text);
            tag.setTag("Where", where.toNbt());
            tag.setLong("At", at);
            return tag;
        }

        static Ticket fromNbt(NBTTagCompound tag) {
            return new Ticket(tag.getInteger("Id"), tag.getUniqueId("By"), tag.getString("Name"), tag.getString("Category"),
                tag.getString("Text"), Spot.fromNbt(tag.getCompoundTag("Where")), tag.getLong("At"));
        }

        String title() { return "#" + id + (category.isEmpty() ? "" : " [" + category + "]") + " " + name; }
    }

    private Tickets() {}

    static void load(Configuration configuration) {
        config = configuration;
        categories = Arrays.stream(config.getStringList("ticketCategories", "essentials", new String[0],
            "What a /ticket can be about, one word each. Empty to not ask."))
            .map(EssentialsConfig::key).filter(text -> !text.isEmpty()).toArray(String[]::new);
    }

    static void adopt(String[] from) {
        if (config == null) return;
        config.get("essentials", "ticketCategories", new String[0]).set(from);
        load(config);
        config.save();
    }

    static EssentialsCommand command() {
        return new EssentialsCommand("ticket", "ticket", USAGE, Tickets::run, (server, sender, args) ->
            args.length == 1 ? Arrays.asList("new", "list", "view", "tp", "close")
                : args.length == 2 && "new".equals(args[0]) ? Arrays.asList(categories) : new ArrayList<>());
    }

    private static boolean handles(ICommandSender sender) { return sender.canUseCommand(2, "sum.tickets"); }

    private static void run(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EssentialsSavedData data = EssentialsSavedData.get(server);
        switch (args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT)) {
            case "new": open(server, data, self(sender), args); break;
            case "list": list(data, sender, args); break;
            case "view": {
                Ticket ticket = find(data, sender, args);
                good(sender, ticket.title() + ", " + JailService.formatDuration(System.currentTimeMillis() - ticket.at) + " ago at " + ticket.where);
                info(sender, ticket.text);
                break;
            }
            case "tp": {
                // For whoever helps. A player could otherwise use tickets as extra homes.
                if (!handles(sender)) throw new CommandException("commands.generic.permission");
                Ticket ticket = find(data, sender, args);
                Teleports.start(self(sender), () -> ticket.where, "This is where " + ticket.name + " wrote ticket #" + ticket.id + ".");
                break;
            }
            case "close": {
                Ticket ticket = find(data, sender, args);
                data.tickets.remove(ticket);
                data.markDirty();
                good(sender, "Closed ticket #" + ticket.id + ".");
                EntityPlayerMP by = server.getPlayerList().getPlayerByUUID(ticket.by);
                if (by != null && by != sender) good(by, "Your ticket #" + ticket.id + " was closed by " + sender.getName() + ".");
                break;
            }
            default: throw new WrongUsageException(USAGE);
        }
    }

    private static void open(MinecraftServer server, EssentialsSavedData data, EntityPlayerMP player, String[] args)
        throws CommandException {
        boolean asks = categories.length > 0;
        String category = asks && args.length > 1 ? EssentialsConfig.key(args[1]) : "";
        if (args.length < (asks ? 3 : 2) || asks && !Arrays.asList(categories).contains(category)) {
            throw new WrongUsageException("/ticket new " + (asks ? "<" + String.join("|", categories) + "> " : "") + "<message>");
        }
        if (!handles(player) && data.tickets.stream().filter(ticket -> ticket.by.equals(player.getUniqueID())).count() >= MAX_OPEN) {
            throw new CommandException("You already have " + MAX_OPEN + " open tickets. Close one with /ticket close <number>.");
        }
        Ticket ticket = new Ticket(data.nextTicket++, player.getUniqueID(), player.getName(), category,
            String.join(" ", Arrays.copyOfRange(args, asks ? 2 : 1, args.length)), Spot.of(player), System.currentTimeMillis());
        data.tickets.add(ticket);
        data.markDirty();
        good(player, "Ticket #" + ticket.id + " is open. Somebody will look at it.");
        for (EntityPlayerMP other : server.getPlayerList().getPlayers()) {
            if (other != player && handles(other)) info(other, "New ticket " + ticket.title() + ": " + ticket.text);
        }
    }

    private static List<Ticket> visible(EssentialsSavedData data, ICommandSender sender) {
        if (handles(sender)) return data.tickets;
        UUID id = sender instanceof EntityPlayerMP ? ((EntityPlayerMP) sender).getUniqueID() : null;
        return data.tickets.stream().filter(ticket -> ticket.by.equals(id)).collect(Collectors.toList());
    }

    private static Ticket find(EssentialsSavedData data, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 2) throw new WrongUsageException("/ticket " + args[0] + " <number>");
        int id = CommandBase.parseInt(args[1].replace("#", ""));
        return visible(data, sender).stream().filter(ticket -> ticket.id == id).findFirst()
            .orElseThrow(() -> new CommandException("There is no open ticket #" + id + "."));
    }

    private static void list(EssentialsSavedData data, ICommandSender sender, String[] args) throws CommandException {
        List<Ticket> all = visible(data, sender);
        if (all.isEmpty()) {
            info(sender, "There are no open tickets.");
            return;
        }
        int pages = (all.size() + PER_PAGE - 1) / PER_PAGE;
        int page = args.length > 1 ? CommandBase.parseInt(args[1], 1, pages) : 1;
        good(sender, "Open tickets" + (pages > 1 ? " (" + page + "/" + pages + ")" : "") + ":");
        for (Ticket ticket : all.subList((page - 1) * PER_PAGE, Math.min(all.size(), page * PER_PAGE))) {
            info(sender, ticket.title() + ": " + ticket.text);
        }
    }

    static void remind(EntityPlayerMP player, EssentialsSavedData data) {
        int open = data.tickets.size();
        if (open > 0 && handles(player)) {
            info(player, open + " ticket" + (open == 1 ? " is" : "s are") + " open. Type /ticket list.");
        }
    }
}
