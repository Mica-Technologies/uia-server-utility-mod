package com.micatechnologies.minecraft.sum.worlds;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.essentials.Teleports;
import com.micatechnologies.minecraft.sum.jail.JailService;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.DimensionManager;

/** {@code /sum world}. Going to one and listing them has a permission of its own, sum.world.teleport. */
public final class WorldCommand {

    private static final int LAND_STEP = 48;
    private static final int LAND_RINGS = 12;
    private static final String USAGE = "/sum world <list|visit|create|spawn|delete>";

    private WorldCommand() {}

    public static void run(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        String action = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
        boolean going = "list".equals(action) || "visit".equals(action);
        if (!sender.canUseCommand(2, going ? "sum.world.teleport" : "sum.world.manage")) {
            throw new CommandException("commands.generic.permission");
        }
        switch (action) {
            case "list": list(sender); break;
            case "visit": visit(server, sender, args); break;
            case "create": create(server, sender, args); break;
            case "spawn": spawn(sender); break;
            case "delete": delete(server, sender, args); break;
            default: throw new WrongUsageException(USAGE);
        }
    }

    public static List<String> complete(String[] args) {
        if (args.length == 2) return Arrays.asList("list", "visit", "create", "spawn", "delete");
        if (args.length == 3 && ("visit".equalsIgnoreCase(args[1]) || "delete".equalsIgnoreCase(args[1]))) {
            List<String> names = new ArrayList<>();
            Worlds.all().forEach(world -> names.add(world.name));
            return names;
        }
        if (args.length == 4 && "create".equalsIgnoreCase(args[1])) {
            return Arrays.asList("default", "flat", "void", "largeBiomes", "amplified");
        }
        return Collections.emptyList();
    }

    private static void say(ICommandSender sender, TextFormatting color, String text) {
        JailService.send(sender, color, text);
    }

    private static SumWorld named(String name) throws CommandException {
        SumWorld world = Worlds.find(name);
        if (world == null) throw new CommandException("There is no extra world called " + name + ".");
        return world;
    }

    private static void list(ICommandSender sender) {
        if (Worlds.all().isEmpty()) {
            String problem = Worlds.problem();
            say(sender, problem == null ? TextFormatting.GRAY : TextFormatting.RED,
                problem == null ? "There are no extra worlds." : "No extra worlds are available: " + problem + ".");
            return;
        }
        for (SumWorld world : Worlds.all()) {
            WorldServer loaded = DimensionManager.getWorld(world.dimension);
            say(sender, TextFormatting.GRAY, world.name + ": dimension " + world.dimension + ", " + world.type + ", "
                + (loaded == null ? "not loaded" : loaded.playerEntities.size() + " player(s)"));
        }
    }

    private static void visit(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 3 || args.length > 4) throw new WrongUsageException("/sum world visit <name> [player]");
        SumWorld world = named(args[2]);
        EntityPlayerMP player = args.length == 4 ? CommandBase.getPlayer(server, sender, args[3])
            : CommandBase.getCommandSenderAsPlayer(sender);
        if (player != sender && !sender.canUseCommand(2, "sum.world.manage")) {
            throw new CommandException("commands.generic.permission");
        }
        BlockPos to = arrival(server, world);
        Teleports.visit(player, world.dimension, to, "Welcome to " + world.name + ".");
        if (player != sender) say(sender, TextFormatting.GREEN, "Sending " + player.getName() + " to " + world.name + ".");
    }

    private static BlockPos arrival(MinecraftServer server, SumWorld definition) throws CommandException {
        WorldServer world = server.getWorld(definition.dimension);
        if (world == null) throw new CommandException(definition.name + " can't be loaded. The log says why.");
        BlockPos spawn = world.getSpawnPoint();
        world.getChunk(spawn);
        if (definition.spawn != null && isOpen(world, spawn) && isOpen(world, spawn.up())) {
            // It may be up in the air, and not everyone can fly.
            BlockPos below = spawn;
            while (isOpen(world, below.down())) below = below.down();
            if (below.getY() > 1) return below;
        }
        BlockPos ground = world.getTopSolidOrLiquidBlock(spawn);
        if (ground.getY() > 0) {
            if (!isLiquid(world, ground)) return ground;
            BlockPos dry = dryLand(world, spawn);
            if (dry != null) {
                // Looking took a while, so once is enough.
                if (definition.spawn == null) keepSpawn(definition, dry);
                return dry;
            }
            // Open sea. At least not at the bottom of it.
            while (isLiquid(world, ground.up())) ground = ground.up();
            return ground;
        }
        // Nothing but air, as in a new void world. One that was made elsewhere is not SUM's to build in.
        if (!definition.folder.startsWith(Worlds.FOLDER)) {
            throw new CommandException("There is no ground at its spawn point. Go somewhere better in dimension "
                + definition.dimension + " with /tppos and use /sum world spawn there.");
        }
        BlockPos floor = new BlockPos(spawn.getX(), 63, spawn.getZ());
        for (BlockPos pos : BlockPos.getAllInBox(floor.add(-1, 0, -1), floor.add(1, 0, 1))) {
            if (world.isAirBlock(pos)) world.setBlockState(pos, Blocks.STONE.getDefaultState());
        }
        return floor.up();
    }

    private static void keepSpawn(SumWorld definition, BlockPos pos) {
        try {
            Worlds.setSpawn(definition, pos);
        } catch (IOException e) {
            Sum.LOGGER.warn("[worlds] can't save where visitors of {} arrive: {}", definition.name, e.getMessage());
        }
    }

    /** The nearest place out of the water, a few hundred blocks around at most. */
    @Nullable
    private static BlockPos dryLand(WorldServer world, BlockPos from) {
        for (int ring = 1; ring <= LAND_RINGS; ring++) {
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
                    BlockPos pos = from.add(x * LAND_STEP, 0, z * LAND_STEP);
                    // Generating the land itself would take too long. Its biome says enough to begin with.
                    Biome biome = world.getBiomeProvider().getBiome(pos);
                    if (biome.getBaseHeight() < 0) continue;
                    BlockPos ground = world.getTopSolidOrLiquidBlock(pos);
                    if (ground.getY() > 0 && !isLiquid(world, ground)) return ground;
                }
            }
        }
        return null;
    }

    private static boolean isLiquid(WorldServer world, BlockPos pos) {
        return world.getBlockState(pos).getMaterial().isLiquid();
    }

    private static boolean isOpen(WorldServer world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return pos.getY() > 0 && !state.getMaterial().blocksMovement() && !state.getMaterial().isLiquid();
    }

    private static void create(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 3) {
            throw new WrongUsageException("/sum world create <name> [default|flat|void|largeBiomes|amplified] [seed] [options]");
        }
        String name = args[2].toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_]{1,32}")) throw new CommandException("A name is up to 32 letters, digits and underscores.");
        String terrain = args.length > 3 ? args[3] : "default";
        if (!"void".equalsIgnoreCase(terrain) && Arrays.stream(WorldType.WORLD_TYPES)
            .noneMatch(type -> type != null && type.getName().equalsIgnoreCase(terrain))) {
            throw new CommandException("There is no kind of world called " + terrain + ".");
        }
        long seed = args.length > 4 ? seed(args[4]) : server.getWorld(0).rand.nextLong();
        String options = args.length > 5 ? String.join(" ", Arrays.copyOfRange(args, 5, args.length)) : "";
        try {
            SumWorld world = Worlds.create(server, name, terrain, seed, options);
            Sum.LOGGER.info("[worlds] {} created {}, dimension {}", sender.getName(), name, world.dimension);
            say(sender, TextFormatting.GREEN, "Created " + name + ". Go there with /sum world visit " + name + ".");
        } catch (IOException e) {
            throw new CommandException("Can't create it: " + e.getMessage() + ".");
        }
    }

    /** As on the screen for creating a world: a number, or any text. */
    static long seed(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return text.hashCode();
        }
    }

    private static void spawn(ICommandSender sender) throws CommandException {
        EntityPlayerMP player = CommandBase.getCommandSenderAsPlayer(sender);
        SumWorld world = Worlds.byDimension(player.dimension);
        if (world == null) throw new CommandException("You are not in an extra world. For this one there is /setspawn.");
        try {
            Worlds.setSpawn(world, new BlockPos(player));
            say(sender, TextFormatting.GREEN, "Visitors of " + world.name + " now arrive here.");
        } catch (IOException e) {
            throw new CommandException("Can't save that: " + e.getMessage() + ".");
        }
    }

    private static void delete(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        // A command block runs while the worlds are being updated, which is no time to take one out.
        if (!(sender instanceof EntityPlayerMP) && !(sender instanceof MinecraftServer)) {
            throw new CommandException("Only a player or the console can delete a world.");
        }
        if (args.length < 3) throw new WrongUsageException("/sum world delete <name> confirm");
        SumWorld world = named(args[2]);
        if (args.length < 4 || !"confirm".equalsIgnoreCase(args[3])) {
            say(sender, TextFormatting.YELLOW, "This takes " + world.name + " out of use and sends anyone in it to spawn. Its "
                + "files are moved to sum/deleted_worlds. To go ahead: /sum world delete " + world.name + " confirm");
            return;
        }
        WorldServer loaded = DimensionManager.getWorld(world.dimension);
        if (loaded != null) {
            for (EntityPlayerMP player : new ArrayList<>(loaded.getPlayers(EntityPlayerMP.class, one -> true))) {
                Teleports.toSpawn(player, world.name + " was closed, so you are back at spawn.");
            }
        }
        try {
            String to = Worlds.remove(world);
            Sum.LOGGER.info("[worlds] {} deleted {}; its files are in {}", sender.getName(), world.name, to);
            say(sender, TextFormatting.GREEN, "Deleted " + world.name + ". Its files are in " + to + ".");
        } catch (IOException e) {
            Sum.LOGGER.error("[worlds] can't delete {}", world.name, e);
            throw new CommandException("Can't delete it: " + e.getMessage() + ".");
        }
    }
}
