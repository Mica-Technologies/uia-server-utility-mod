package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.atm.SumNetwork;
import com.micatechnologies.minecraft.sum.celebrate.CelebrationSavedData.Launcher;
import com.micatechnologies.minecraft.sum.celebrate.FireworkShell.Size;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

/** The shows now running on the server, and everything that gets a shell into the air. */
final class FireworkShows {

    /** Blocks away, level, from which a launcher's shells are worth drawing. */
    private static final double VIEW_RANGE = 256.0;
    private static final double SMALL_VIEW_RANGE = 96.0;
    /** The last part of a long show, when shells come thick and fast. */
    private static final int FINALE_TICKS = 100;
    /** Shortest gap between two shells from one launcher set off by redstone. */
    private static final int REDSTONE_GAP_TICKS = 10;
    private static final int PLAYER_SHOW_SHELLS = 10;

    /** Used when there is no holiday to take colours from. */
    static final int[] MIXED = {0xFF2A2A, 0xFFC53A, 0x2FE05A, 0x35E0FF, 0x3A6BFF, 0xA63CFF, 0xFF5FB0, 0xFFFFFF};

    private static final Random RANDOM = new Random();
    private static final Map<String, Show> SHOWS = new HashMap<>();
    private static final List<PlayerShow> PLAYER_SHOWS = new ArrayList<>();
    private static final Map<String, Integer> LAST_REDSTONE = new HashMap<>();

    private FireworkShows() {}

    private static final class Show {
        final List<Launcher> launchers;
        final int[] palette;
        final Size size;
        final int length;
        int age;
        int nextVolley;

        Show(List<Launcher> launchers, int[] palette, Size size, int length) {
            this.launchers = launchers;
            this.palette = palette;
            this.size = size;
            this.length = length;
        }
    }

    private static final class PlayerShow {
        final UUID player;
        final int[] palette;
        int shellsLeft = PLAYER_SHOW_SHELLS;
        int wait;

        PlayerShow(UUID player, int[] palette) {
            this.player = player;
            this.palette = palette;
        }
    }

    /** Starts a show, in place of any running under the same {@code id}. */
    static void start(String id, Collection<Launcher> launchers, int[] palette, Size size, int seconds) {
        if (launchers.isEmpty() || seconds <= 0) return;
        SHOWS.put(id, new Show(new ArrayList<>(launchers), palette, size, seconds * 20));
    }

    /** Stops a show. Shells already in the air still burst. */
    static boolean stop(String id) {
        return SHOWS.remove(id) != null;
    }

    static boolean isRunning(String id) {
        return SHOWS.containsKey(id);
    }

    static int stopAll() {
        int count = SHOWS.size() + PLAYER_SHOWS.size();
        SHOWS.clear();
        PLAYER_SHOWS.clear();
        return count;
    }

    static void startForPlayer(EntityPlayerMP player, int[] palette) {
        PLAYER_SHOWS.add(new PlayerShow(player.getUniqueID(), palette));
    }

    static void clear() {
        stopAll();
        LAST_REDSTONE.clear();
    }

    static void tick(MinecraftServer server) {
        for (Iterator<Show> it = SHOWS.values().iterator(); it.hasNext(); ) {
            Show show = it.next();
            if (show.age >= show.length) {
                it.remove();
                continue;
            }
            if (show.age++ >= show.nextVolley) {
                // A short show has no finale; it would be nothing but.
                boolean finale = show.length > FINALE_TICKS * 2 && show.length - show.age <= FINALE_TICKS;
                volley(server, show, finale ? 3 : 1 + RANDOM.nextInt(2));
                show.nextVolley = show.age + (finale ? 6 + RANDOM.nextInt(5) : 14 + RANDOM.nextInt(16));
            }
        }
        for (Iterator<PlayerShow> it = PLAYER_SHOWS.iterator(); it.hasNext(); ) {
            PlayerShow show = it.next();
            if (show.wait-- > 0) continue;
            show.wait = 12 + RANDOM.nextInt(14);
            EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(show.player);
            if (player == null || show.shellsLeft-- <= 0) {
                it.remove();
                continue;
            }
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            double distance = 7 + RANDOM.nextDouble() * 7;
            send(player.getServerWorld(), Collections.singletonList(FireworkShell.random(
                player.posX + Math.cos(angle) * distance, player.posY + 0.5,
                player.posZ + Math.sin(angle) * distance, Size.SMALL, show.palette, RANDOM)));
        }
    }

    /** Fires up to {@code shells} launchers, chosen from those that somebody can see. */
    private static void volley(MinecraftServer server, Show show, int shells) {
        List<Launcher> seen = new ArrayList<>();
        for (Launcher launcher : show.launchers) {
            WorldServer world = DimensionManager.getWorld(launcher.dimension);
            if (world != null && anyoneNear(world, launcher.pos)) {
                seen.add(launcher);
            }
        }
        Collections.shuffle(seen, RANDOM);
        for (Launcher launcher : seen.subList(0, Math.min(shells, seen.size()))) {
            fire(server, launcher, show.palette, show.size);
        }
    }

    private static boolean anyoneNear(WorldServer world, BlockPos pos) {
        return world.playerEntities.stream().anyMatch(p -> inRange(p.posX, p.posZ, pos.getX(), pos.getZ(), VIEW_RANGE));
    }

    private static boolean inRange(double x, double z, double x2, double z2, double range) {
        return (x - x2) * (x - x2) + (z - z2) * (z - z2) <= range * range;
    }

    /** Fires one shell from a launcher. False if the launcher is gone or its world is not loaded. */
    static boolean fire(MinecraftServer server, Launcher launcher, @Nullable int[] palette, Size size) {
        WorldServer world = DimensionManager.getWorld(launcher.dimension);
        if (world == null) return false;
        if (world.isBlockLoaded(launcher.pos)
            && !(world.getBlockState(launcher.pos).getBlock() instanceof BlockCelebrationFirework)) {
            // Removed by something that skipped breakBlock, such as a world editor.
            CelebrationSavedData.get(world).remove(launcher.dimension, launcher.pos);
            return false;
        }
        send(world, Collections.singletonList(FireworkShell.random(launcher.pos.getX() + 0.5,
            launcher.pos.getY() + 0.9, launcher.pos.getZ() + 0.5, size,
            palette == null ? CelebrationService.todaysColors() : palette, RANDOM)));
        return true;
    }

    /** A redstone pulse: one large shell, but not so often that a fast clock floods clients. */
    static void fireFromRedstone(World world, BlockPos pos) {
        MinecraftServer server = world.getMinecraftServer();
        if (server == null) return;
        int dimension = world.provider.getDimension();
        String key = dimension + ":" + pos.toLong();
        int now = server.getTickCounter();
        Integer last = LAST_REDSTONE.get(key);
        if (last != null && now - last < REDSTONE_GAP_TICKS) return;
        LAST_REDSTONE.put(key, now);
        fire(server, CelebrationSavedData.get(world).add(dimension, pos), null, Size.LARGE);
    }

    private static void send(WorldServer world, List<FireworkShell> shells) {
        FireworkShell first = shells.get(0);
        double range = first.size == Size.SMALL ? SMALL_VIEW_RANGE : VIEW_RANGE;
        PacketFireworkShells packet = new PacketFireworkShells(shells);
        for (net.minecraft.entity.player.EntityPlayer player : world.playerEntities) {
            if (player instanceof EntityPlayerMP && inRange(player.posX, player.posZ, first.x, first.z, range)) {
                SumNetwork.CHANNEL.sendTo(packet, (EntityPlayerMP) player);
            }
        }
    }
}
