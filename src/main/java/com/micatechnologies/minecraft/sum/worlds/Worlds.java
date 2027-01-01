package com.micatechnologies.minecraft.sum.worlds;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.essentials.EssentialsConfig;
import com.micatechnologies.minecraft.sum.mixin.AccessorRegionFileCache;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.MinecraftException;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.storage.RegionFile;
import net.minecraft.world.chunk.storage.RegionFileCache;
import net.minecraft.world.storage.ThreadedFileIOBase;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.network.ForgeMessage;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLEmbeddedChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.FMLOutboundHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Extra worlds: {@code /sum world}. Each is a dimension with its own folder. They load when someone
 * goes there and unload again when empty, as the game does with any dimension.
 */
public class Worlds {

    /** Where the files of worlds made here go. */
    static final String FOLDER = "sum/worlds/";

    private static DimensionType type;
    /** The worlds in use. Read by world loading on more than one thread. */
    private static final Map<Integer, SumWorld> ACTIVE = new ConcurrentHashMap<>();
    private static WorldList list = new WorldList();
    @Nullable
    private static File save;
    /** Why worlds can't be changed, or null. */
    @Nullable
    private static String broken;

    /** On both sides, as the client has to know the kind of dimension by name. */
    public static void preInit() {
        int id = 2;
        for (DimensionType other : DimensionType.values()) id = Math.max(id, other.getId() + 1);
        type = DimensionType.register("sum_world", "_sum", id, WorldProviderSum.class, false);
    }

    static DimensionType type() { return type; }

    @Nullable
    static SumWorld byDimension(int dimension) { return ACTIVE.get(dimension); }

    static Collection<SumWorld> all() { return ACTIVE.values(); }

    @Nullable
    static SumWorld find(String name) {
        SumWorld world = list.find(name);
        return world != null && ACTIVE.get(world.dimension) == world ? world : null;
    }

    private static File file() { return new File(save, "sum/worlds.json"); }

    // --- Starting and stopping ---

    /** Before any player joins: one who left in an extra world is put back there. */
    public static void start(MinecraftServer server) {
        stop();
        save = server.getWorld(0).getSaveHandler().getWorldDirectory();
        try {
            list = WorldList.read(file());
        } catch (IOException e) {
            broken = "sum/worlds.json can't be read";
            Sum.LOGGER.error("[worlds] can't read the list of extra worlds: {}. None of them are available. Their files "
                + "are untouched. Fix the file and restart.", e.getMessage());
            return;
        }
        boolean withForgeEssentials = Loader.isModLoaded("forgeessentials");
        if (!withForgeEssentials && !list.forgeEssentialsImported && EssentialsConfig.isImportForgeEssentials()
            && new File(save, "FEData").isDirectory()) {
            List<String> added = list.addForgeEssentials(save);
            list.forgeEssentialsImported = true;
            try {
                list.write(file());
                Sum.LOGGER.info("[worlds] took over ForgeEssentials' worlds: {}. Their files stay where they are.", added);
            } catch (IOException e) {
                Sum.LOGGER.error("[worlds] can't write the list of extra worlds", e);
            }
        }
        for (SumWorld world : list.worlds) {
            // Put back, ForgeEssentials loads its own.
            if (withForgeEssentials && world.folder != null && world.folder.startsWith(WorldList.FE_FOLDER + "/")) continue;
            String problem = world.problem();
            if (problem == null && DimensionManager.isDimensionRegistered(world.dimension)) {
                problem = "dimension " + world.dimension + " belongs to another mod";
            }
            if (problem != null) {
                Sum.LOGGER.error("[worlds] not loading {}: {}. Its files are untouched.", world.name, problem);
            } else {
                register(world);
            }
        }
    }

    public static void stop() {
        ACTIVE.clear();
        list = new WorldList();
        save = null;
        broken = null;
        unregisterAll();
    }

    /** Also clears away what a server this client was on had announced. */
    private static void unregisterAll() {
        for (int dimension : DimensionManager.getDimensions(type)) {
            DimensionManager.unregisterDimension(dimension);
        }
    }

    private static void register(SumWorld world) {
        // First, as the provider looks itself up.
        ACTIVE.put(world.dimension, world);
        DimensionManager.registerDimension(world.dimension, type);
    }

    // --- Telling clients ---

    /** Posted before the packet that puts the player in a world, which the client can't build without this. */
    @SubscribeEvent
    public void onConnect(FMLNetworkEvent.ServerConnectionFromClientEvent event) {
        if (event.isLocal()) return;
        for (SumWorld world : ACTIVE.values()) announce(world, event.getManager());
    }

    @SubscribeEvent
    public void onLeaveServer(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        if (!event.getManager().isLocalChannel()) unregisterAll();
    }

    private static void announce(SumWorld world, NetworkManager to) {
        NetworkDispatcher dispatcher = NetworkDispatcher.get(to);
        if (dispatcher == null) return;
        FMLEmbeddedChannel channel = NetworkRegistry.INSTANCE.getChannel("FORGE", Side.SERVER);
        channel.attr(FMLOutboundHandler.FML_MESSAGETARGET).set(FMLOutboundHandler.OutboundTarget.DISPATCHER);
        channel.attr(FMLOutboundHandler.FML_MESSAGETARGETARGS).set(dispatcher);
        channel.writeOutbound(new ForgeMessage.DimensionRegisterMessage(world.dimension, type.name()));
    }

    // --- Changing ---

    @Nullable
    static String problem() { return broken; }

    private static void checkUsable() throws IOException {
        if (broken != null) throw new IOException(broken);
        if (save == null) throw new IOException("no world is running");
    }

    static SumWorld create(MinecraftServer server, String name, String terrain, long seed, String options) throws IOException {
        checkUsable();
        // It hands out dimension numbers of its own.
        if (Loader.isModLoaded("forgeessentials")) throw new IOException("ForgeEssentials looks after extra worlds here");
        if (list.find(name) != null) throw new IOException("there already is a world called " + name);
        SumWorld world = new SumWorld(name, DimensionManager.getNextFreeDimId(), FOLDER + name, terrain, seed, options);
        String problem = world.problem();
        if (problem != null) throw new IOException(problem);
        if (new File(save, world.folder).exists()) throw new IOException("there are files in " + world.folder + " already");
        list.worlds.add(world);
        try {
            list.write(file());
        } catch (IOException e) {
            list.worlds.remove(world);
            throw e;
        }
        register(world);
        server.getPlayerList().getPlayers().forEach(player -> {
            if (!player.connection.netManager.isLocalChannel()) announce(world, player.connection.netManager);
        });
        return world;
    }

    static void setSpawn(SumWorld world, BlockPos pos) throws IOException {
        checkUsable();
        world.spawn = new int[] {pos.getX(), pos.getY(), pos.getZ()};
        list.write(file());
    }

    /**
     * Takes a world out of use. Its files are moved aside, never erased, and anyone in it has to have
     * left. If they can't be moved everything stays as it was.
     *
     * @return where its files are now, inside the save folder
     */
    static String remove(SumWorld world) throws IOException {
        checkUsable();
        WorldServer loaded = DimensionManager.getWorld(world.dimension);
        if (loaded != null) {
            if (!loaded.playerEntities.isEmpty()) throw new IOException("there are still players in it");
            unload(loaded);
        }
        Path from = new File(save, world.folder).toPath();
        String to = "sum/deleted_worlds/" + world.name + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        if (Files.exists(from)) {
            Path target = new File(save, to).toPath();
            Files.createDirectories(target.getParent());
            Files.move(from, target);
        }
        list.worlds.remove(world);
        try {
            list.write(file());
        } catch (IOException e) {
            list.worlds.add(world);
            if (Files.exists(new File(save, to).toPath())) Files.move(new File(save, to).toPath(), from);
            throw e;
        }
        DimensionManager.unregisterDimension(world.dimension);
        ACTIVE.remove(world.dimension);
        return to;
    }

    /** What the game does with an empty dimension after a while, but now, and with its files closed. */
    private static void unload(WorldServer world) throws IOException {
        int dimension = world.provider.getDimension();
        File folder = world.getChunkSaveLocation();
        try {
            world.saveAllChunks(true, null);
        } catch (MinecraftException e) {
            throw new IOException("it can't be saved", e);
        }
        MinecraftForge.EVENT_BUS.post(new WorldEvent.Unload(world));
        world.flush();
        DimensionManager.setWorld(dimension, null, world.getMinecraftServer());
        try {
            ThreadedFileIOBase.getThreadedIOInstance().waitForFinish();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while saving", e);
        }
        // Only this world's: the others are in use.
        synchronized (RegionFileCache.class) {
            Iterator<Map.Entry<File, RegionFile>> open = AccessorRegionFileCache.sum$getRegions().entrySet().iterator();
            while (open.hasNext()) {
                Map.Entry<File, RegionFile> region = open.next();
                if (region.getKey().toPath().startsWith(folder.toPath())) {
                    region.getValue().close();
                    open.remove();
                }
            }
        }
    }
}
