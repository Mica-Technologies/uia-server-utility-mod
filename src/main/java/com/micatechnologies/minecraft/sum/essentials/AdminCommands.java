package com.micatechnologies.minecraft.sum.essentials;

import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.bad;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.good;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.info;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.requireOp;
import static com.micatechnologies.minecraft.sum.essentials.EssentialsCommand.self;

import com.micatechnologies.minecraft.sum.afk.AfkTracker;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import com.micatechnologies.minecraft.sum.jail.JailService;
import com.micatechnologies.minecraft.sum.nbtedit.NbtEdit;
import com.mojang.authlib.GameProfile;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.block.BlockWorkbench;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.Loader;

/** Commands for running a server and looking after its players. */
final class AdminCommands {

    private static final float NORMAL_FLY = 0.05F;
    private static final float NORMAL_WALK = 0.1F;
    private static final int WORLD_EDGE = 30_000_000;

    private AdminCommands() {}

    static List<EssentialsCommand> all() {
        EssentialsCommand.Completer none = (server, sender, args) -> Collections.emptyList();
        EssentialsCommand.Completer player = (server, sender, args) ->
            args.length == 1 ? Arrays.asList(server.getOnlinePlayerNames()) : Collections.emptyList();
        return Arrays.asList(
            new EssentialsCommand("ping", "ping", "/ping [player]", AdminCommands::ping, player),
            new EssentialsCommand("afk", "afk", "/afk", AdminCommands::afk, none),
            new EssentialsCommand("seen", "seen", "/seen <player>", AdminCommands::seen, player),
            new EssentialsCommand("leaderboard", "leaderboard", "/leaderboard [" + String.join("|", Leaderboard.names()) + "]",
                Leaderboard::show, (server, sender, args) -> args.length == 1 ? Leaderboard.names() : Collections.emptyList()),
            new EssentialsCommand("modlist", "modlist", "/modlist", AdminCommands::modList, none),
            new EssentialsCommand("uuid", "uuid", "/uuid [player]", AdminCommands::uuid, player),
            new EssentialsCommand("bed", "bed", "/bed", AdminCommands::bed, none),
            new EssentialsCommand("top", "top", "/top", AdminCommands::top, none),
            new EssentialsCommand("jump", "jump", "/jump", AdminCommands::jump, none),
            new EssentialsCommand("tppos", "tppos", "/tppos <x> <y> <z> [dimension]", AdminCommands::tppos, none),
            new EssentialsCommand("tphere", "tphere", "/tphere <player>", AdminCommands::tphere, player),
            new EssentialsCommand("tpl", "tpl", "/tpl <player>", AdminCommands::tpl, player),
            new EssentialsCommand("fly", "fly", "/fly [player]", AdminCommands::fly, player),
            new EssentialsCommand("god", "god", "/god [player]", AdminCommands::god, player),
            new EssentialsCommand("vanish", "vanish", "/vanish", AdminCommands::vanish, none),
            new EssentialsCommand("heal", "heal", "/heal [player]", AdminCommands::heal, player),
            new EssentialsCommand("burn", "burn", "/burn <player> [seconds]", AdminCommands::burn, player),
            new EssentialsCommand("gm", "gm", "/gm [s|c|a|sp] [player]", AdminCommands::gm,
                (server, sender, args) -> args.length == 1 ? Arrays.asList("s", "c", "a", "sp")
                    : args.length == 2 ? Arrays.asList(server.getOnlinePlayerNames()) : Collections.emptyList()),
            new EssentialsCommand("speed", "speed", "/speed <0.1-10>|reset", AdminCommands::speed,
                (server, sender, args) -> Collections.singletonList("reset")),
            new EssentialsCommand("repair", "repair", "/repair [all]", AdminCommands::repair,
                (server, sender, args) -> Collections.singletonList("all")),
            new EssentialsCommand("rename", "rename", "/rename <name>|reset", AdminCommands::rename,
                (server, sender, args) -> Collections.singletonList("reset")),
            new EssentialsCommand("craft", "craft", "/craft", AdminCommands::craft, none),
            new EssentialsCommand("enderchest", "enderchest", "/enderchest [player]", AdminCommands::enderChest, player)
                .aliases("echest"),
            new EssentialsCommand("invsee", "invsee", "/invsee <player>", AdminCommands::invsee, player),
            new EssentialsCommand("nbtedit", "nbtedit", "/nbtedit [item|block|entity]",
                (server, sender, args) -> NbtEdit.open(self(sender), args.length == 0 ? "" : args[0]),
                (server, sender, args) -> Arrays.asList("item", "block", "entity")));
    }

    /** The named player, which takes an operator, or the sender. */
    private static EntityPlayerMP target(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) return self(sender);
        EntityPlayerMP player = CommandBase.getPlayer(server, sender, args[0]);
        if (player != sender) requireOp(sender);
        return player;
    }

    /** Tells the sender, and the player it is about if that is someone else. */
    private static void tell(ICommandSender sender, EntityPlayerMP about, String you, String them) {
        good(about, you);
        if (sender != about) good(sender, about.getName() + " " + them);
    }

    // --- Information ---

    private static void ping(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = args.length == 0 ? self(sender) : CommandBase.getPlayer(server, sender, args[0]);
        if (player != sender && hidden(player, sender)) throw new net.minecraft.command.PlayerNotFoundException("commands.generic.player.notFound", args[0]);
        info(sender, (player == sender ? "Your ping: " : player.getName() + "'s ping: ") + player.ping + " ms");
    }

    private static boolean hidden(EntityPlayerMP player, ICommandSender from) {
        return from instanceof EntityPlayerMP && Vanish.isHiddenFrom(player, (EntityPlayerMP) from);
    }

    private static void afk(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!AfkTracker.goAfk(self(sender))) bad(sender, "AFK tracking is turned off on this server.");
    }

    private static void seen(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 1) throw new WrongUsageException("/seen <player>");
        GameProfile profile = ChatCommands.known(server, args[0]);
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(profile.getId());
        if (online != null && !hidden(online, sender)) {
            info(sender, profile.getName() + " is online" + (AfkTracker.isAfk(online) ? " and AFK." : "."));
            return;
        }
        // The game saves a player when they leave, and while they are on.
        long saved = playerFile(server, profile).lastModified();
        info(sender, saved == 0 ? profile.getName() + " has never been seen here."
            : profile.getName() + " was last seen " + JailService.formatDuration(System.currentTimeMillis() - saved) + " ago.");
    }

    private static File playerFile(MinecraftServer server, GameProfile profile) {
        return new File(server.getWorld(0).getSaveHandler().getWorldDirectory(), "playerdata/" + profile.getId() + ".dat");
    }

    private static void modList(MinecraftServer server, ICommandSender sender, String[] args) {
        info(sender, "Mods: " + Loader.instance().getActiveModList().stream()
            .map(mod -> mod.getName()).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", ")));
    }

    private static void uuid(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        GameProfile profile = args.length == 0 ? self(sender).getGameProfile() : ChatCommands.known(server, args[0]);
        info(sender, profile.getName() + ": " + profile.getId());
    }

    // --- Getting about ---

    private static void bed(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        int dimension = player.getSpawnDimension();
        BlockPos bed = player.getBedLocation(dimension);
        World world = bed == null ? null : server.getWorld(dimension);
        BlockPos beside = world == null ? null
            : EntityPlayer.getBedSpawnLocation(world, bed, player.isSpawnForced(dimension));
        if (beside == null) {
            bad(sender, "You have no bed to go to, or something is in the way.");
            return;
        }
        Teleports.start(player, () -> middle(dimension, beside, player), "Welcome back to bed.");
    }

    private static Spot middle(int dimension, BlockPos pos, Entity facing) {
        return new Spot(dimension, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, facing.rotationYaw, facing.rotationPitch);
    }

    private static void top(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        Teleports.start(player, () -> middle(player.dimension,
            player.world.getTopSolidOrLiquidBlock(new BlockPos(player)), player), "Up you go.");
    }

    private static void jump(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        Vec3d eye = player.getPositionEyes(1.0F);
        RayTraceResult hit = player.world.rayTraceBlocks(eye, eye.add(player.getLookVec().scale(200)));
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            bad(sender, "You aren't looking at a block within 200 blocks.");
            return;
        }
        BlockPos pos = hit.getBlockPos().up();
        while (pos.getY() < 255 && (blocks(player.world, pos) || blocks(player.world, pos.up()))) pos = pos.up();
        BlockPos to = pos;
        Teleports.start(player, () -> middle(player.dimension, to, player), "Jumped.");
    }

    private static boolean blocks(World world, BlockPos pos) {
        return world.getBlockState(pos).getMaterial().blocksMovement();
    }

    private static void tppos(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 3 || args.length > 4) throw new WrongUsageException("/tppos <x> <y> <z> [dimension]");
        EntityPlayerMP player = self(sender);
        double x = CommandBase.parseDouble(player.posX, args[0], -WORLD_EDGE, WORLD_EDGE, true);
        double y = CommandBase.parseDouble(player.posY, args[1], -64, 4096, false);
        double z = CommandBase.parseDouble(player.posZ, args[2], -WORLD_EDGE, WORLD_EDGE, true);
        int dimension = args.length == 4 ? CommandBase.parseInt(args[3]) : player.dimension;
        // Other worlds are not open to everyone who may go elsewhere in this one.
        if (dimension != player.dimension) requireOp(sender);
        Spot to = new Spot(dimension, x, y, z, player.rotationYaw, player.rotationPitch);
        Teleports.start(player, () -> to, "Teleported to " + to + ".");
    }

    private static void tphere(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 1) throw new WrongUsageException("/tphere <player>");
        EntityPlayerMP to = self(sender);
        EntityPlayerMP who = CommandBase.getPlayer(server, sender, args[0]);
        if (who == to) throw new CommandException("You are already there.");
        Teleports.now(who, Spot.of(to), "You were brought to " + to.getName() + ".");
        good(sender, "Brought " + who.getName() + " here.");
    }

    private static void tpl(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 1) throw new WrongUsageException("/tpl <player>");
        GameProfile profile = ChatCommands.known(server, args[0]);
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(profile.getId());
        Spot to;
        if (online != null) {
            to = Spot.of(online);
        } else {
            NBTTagCompound saved;
            try (InputStream in = new FileInputStream(playerFile(server, profile))) {
                saved = CompressedStreamTools.readCompressed(in);
            } catch (IOException e) {
                throw new CommandException("There is no record of where " + profile.getName() + " was.");
            }
            NBTTagList pos = saved.getTagList("Pos", Constants.NBT.TAG_DOUBLE);
            to = new Spot(saved.getInteger("Dimension"), pos.getDoubleAt(0), pos.getDoubleAt(1), pos.getDoubleAt(2), 0, 0);
        }
        Teleports.start(self(sender), () -> to, profile.getName() + (online == null ? " left the game here." : " is here."));
    }

    // --- Players ---

    private static void fly(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = target(server, sender, args);
        EssentialsSavedData data = EssentialsSavedData.get(server);
        PlayerRecord record = data.player(player.getUniqueID());
        record.fly = !record.fly;
        data.markDirty();
        AdminEvents.applyFly(player, record.fly);
        tell(sender, player, record.fly ? "You can fly." : "You can no longer fly.",
            record.fly ? "can fly." : "can no longer fly.");
    }

    private static void god(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = target(server, sender, args);
        EssentialsSavedData data = EssentialsSavedData.get(server);
        PlayerRecord record = data.player(player.getUniqueID());
        record.god = !record.god;
        data.markDirty();
        tell(sender, player, record.god ? "Nothing can hurt you." : "You can be hurt again.",
            record.god ? "can't be hurt." : "can be hurt again.");
    }

    private static void vanish(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        boolean hide = !Vanish.isVanished(player);
        Vanish.set(player, hide);
        good(sender, hide ? "Players who aren't operators can't see you. This ends when you leave."
            : "Everyone can see you again.");
    }

    private static void heal(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = target(server, sender, args);
        player.setHealth(player.getMaxHealth());
        player.getFoodStats().addStats(20, 1.0F);
        player.extinguish();
        player.setAir(300);
        player.getActivePotionEffects().stream().map(effect -> effect.getPotion()).filter(potion -> potion.isBadEffect())
            .collect(Collectors.toList()).forEach(player::removePotionEffect);
        tell(sender, player, "You are healed.", "is healed.");
    }

    private static void burn(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0 || args.length > 2) throw new WrongUsageException("/burn <player> [seconds]");
        EntityPlayerMP player = CommandBase.getPlayer(server, sender, args[0]);
        int seconds = args.length == 2 ? CommandBase.parseInt(args[1], 1, 600) : 15;
        player.setFire(seconds);
        good(sender, player.getName() + " is on fire for " + seconds + " seconds.");
    }

    private static void gm(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length > 2) throw new WrongUsageException("/gm [s|c|a|sp] [player]");
        // With nothing said, the other of the two that are used most.
        String mode = args.length > 0 ? args[0] : self(sender).isCreative() ? "s" : "c";
        // The game's own command does the work, and checks the right to do it.
        server.getCommandManager().executeCommand(sender, "gamemode " + mode + (args.length > 1 ? " " + args[1] : ""));
    }

    private static void speed(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 1) throw new WrongUsageException("/speed <0.1-10>|reset");
        EntityPlayerMP player = self(sender);
        double times = "reset".equalsIgnoreCase(args[0]) ? 1 : CommandBase.parseDouble(args[0], 0.1, 10);
        // The setters are only there on the client, but reading them from saved data works anywhere.
        NBTTagCompound tag = new NBTTagCompound();
        player.capabilities.writeCapabilitiesToNBT(tag);
        NBTTagCompound abilities = tag.getCompoundTag("abilities");
        abilities.setFloat("flySpeed", (float) (NORMAL_FLY * times));
        abilities.setFloat("walkSpeed", (float) (NORMAL_WALK * times));
        player.capabilities.readCapabilitiesFromNBT(tag);
        player.sendPlayerAbilities();
        good(sender, times == 1 ? "Back to normal speed." : "Walking and flying at " + times + " times normal speed.");
    }

    // --- Items ---

    private static void repair(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        List<ItemStack> items = new ArrayList<>();
        if (args.length > 0 && "all".equalsIgnoreCase(args[0])) {
            for (int i = 0; i < player.inventory.getSizeInventory(); i++) items.add(player.inventory.getStackInSlot(i));
        } else {
            items.add(player.getHeldItemMainhand());
        }
        int repaired = 0;
        for (ItemStack stack : items) {
            if (!stack.isEmpty() && stack.isItemStackDamageable() && stack.isItemDamaged()) {
                stack.setItemDamage(0);
                repaired++;
            }
        }
        if (repaired == 0) bad(sender, "There is nothing to repair.");
        else good(sender, "Repaired " + repaired + " item" + (repaired == 1 ? "." : "s."));
    }

    private static void rename(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) throw new WrongUsageException("/rename <name>|reset");
        ItemStack stack = self(sender).getHeldItemMainhand();
        if (stack.isEmpty()) throw new CommandException("Hold the item you want to rename.");
        if (args.length == 1 && "reset".equalsIgnoreCase(args[0])) {
            stack.clearCustomName();
        } else {
            stack.setStackDisplayName(String.join(" ", args).replaceAll("&([0-9a-fk-orA-FK-OR])", "\u00a7$1"));
        }
        good(sender, "It is now called " + stack.getDisplayName());
    }

    private static void craft(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = self(sender);
        player.displayGui(new BlockWorkbench.InterfaceCraftingTable(player.world, player.getPosition()) {
            @Override
            public Container createContainer(InventoryPlayer inventory, EntityPlayer user) {
                return new ContainerWorkbench(inventory, user.world, user.getPosition()) {
                    @Override
                    public boolean canInteractWith(EntityPlayer anyone) { return true; }
                };
            }
        });
    }

    private static void enderChest(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP owner = target(server, sender, args);
        self(sender).displayGUIChest(owner.getInventoryEnderChest());
    }

    private static void invsee(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 1) throw new WrongUsageException("/invsee <player>");
        EntityPlayerMP viewer = self(sender);
        EntityPlayerMP owner = CommandBase.getPlayer(server, sender, args[0]);
        if (owner == viewer) throw new CommandException("That is your own inventory.");
        viewer.displayGUIChest(new InventoryOfPlayer(owner, viewer));
    }
}
