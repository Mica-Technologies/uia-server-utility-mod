package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.PlayerMover;
import com.micatechnologies.minecraft.sum.SumConfig;
import com.micatechnologies.minecraft.sum.jail.JailService;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.DimensionManager;

/** Teleports that wait for the player to stand still, and the requests behind /tpa. */
public final class Teleports {

    /** How far a player may drift, by being nudged for instance, and still count as standing still. */
    private static final double STILL = 0.7;

    private static final class Pending {
        final Spot from;
        /** Asked at the last moment, so /tpa finds the other player where they are by then. */
        final Supplier<Spot> to;
        final String arrival;
        int ticksLeft;

        Pending(Spot from, Supplier<Spot> to, String arrival, int ticksLeft) {
            this.from = from;
            this.to = to;
            this.arrival = arrival;
            this.ticksLeft = ticksLeft;
        }
    }

    static final class Request {
        final String from;
        /** True for /tpahere: the player who accepts is the one who moves. */
        final boolean here;
        final long expires;

        Request(String from, boolean here, long expires) {
            this.from = from;
            this.here = here;
            this.expires = expires;
        }
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> LAST_TELEPORT = new HashMap<>();
    /** Who was asked, to who asked, to what. */
    private static final Map<UUID, Map<UUID, Request>> REQUESTS = new HashMap<>();

    private Teleports() {}

    static void start(EntityPlayerMP player, Supplier<Spot> to, String arrival) {
        boolean waits = !player.canUseCommand(2, "sum.essentials.nowait");
        Long last = LAST_TELEPORT.get(player.getUniqueID());
        if (waits && last != null) {
            long left = last + EssentialsConfig.getCooldownSeconds() * 1000L - System.currentTimeMillis();
            if (left > 0) {
                tell(player, TextFormatting.RED, "You can teleport again in " + JailService.formatDuration(left) + ".");
                return;
            }
        }
        int warmup = waits ? EssentialsConfig.getWarmupSeconds() : 0;
        Pending pending = new Pending(Spot.of(player), to, arrival, warmup * 20);
        if (warmup == 0) {
            finish(player, pending);
        } else {
            PENDING.put(player.getUniqueID(), pending);
            tell(player, TextFormatting.GRAY, "Stand still for " + warmup + " second" + (warmup == 1 ? "" : "s") + "...");
        }
    }

    /** To a place in an extra world, waiting as for any other teleport. */
    public static void visit(EntityPlayerMP player, int dimension, net.minecraft.util.math.BlockPos pos, String arrival) {
        Spot to = new Spot(dimension, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.rotationYaw, 0);
        start(player, () -> to, arrival);
    }

    /** Out of a world that is about to go. Not a teleport that anything may refuse. */
    public static void toSpawn(EntityPlayerMP player, String why) {
        Spot to = EssentialsCommands.spawnSpot(player.getServer());
        if (to.dimension == player.dimension) to = EssentialsCommands.overworldSpawn(player.getServer());
        com.micatechnologies.minecraft.sum.PlayerMover.move(player, to.dimension, to.x, to.y, to.z, to.yaw, to.pitch);
        tell(player, TextFormatting.GRAY, why);
    }

    /** At once, for a player someone else moves. */
    static void now(EntityPlayerMP player, Spot to, String arrival) {
        finish(player, new Pending(Spot.of(player), () -> to, arrival, 0));
    }

    static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        // Finishing one fires events that other mods may answer with another teleport.
        Map<EntityPlayerMP, Pending> due = new LinkedHashMap<>();
        for (Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Pending> entry = it.next();
            Pending pending = entry.getValue();
            EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(entry.getKey());
            if (player == null || !player.isEntityAlive()) {
                it.remove();
            } else if (player.dimension != pending.from.dimension
                || player.getDistanceSq(pending.from.x, pending.from.y, pending.from.z) > STILL * STILL) {
                it.remove();
                tell(player, TextFormatting.RED, "You moved, so the teleport was called off.");
            } else if (--pending.ticksLeft <= 0) {
                it.remove();
                due.put(player, pending);
            }
        }
        due.forEach(Teleports::finish);
    }

    private static void finish(EntityPlayerMP player, Pending pending) {
        Spot to = pending.to.get();
        if (to == null) {
            tell(player, TextFormatting.RED, "That player has left.");
            return;
        }
        if (!DimensionManager.isDimensionRegistered(to.dimension)) {
            tell(player, TextFormatting.RED, "That is in dimension " + to.dimension + ", which no longer exists.");
            return;
        }
        if (SumConfig.isJailEnabled() && JailService.data(player.getServer()).isJailed(player.getUniqueID())) {
            tell(player, TextFormatting.RED, "You can't teleport while in jail.");
            return;
        }
        Spot from = Spot.of(player);
        PlayerMover.move(player, to.dimension, to.x, to.y, to.z, to.yaw, to.pitch);
        LAST_TELEPORT.put(player.getUniqueID(), System.currentTimeMillis());
        EssentialsSavedData data = EssentialsSavedData.get(player.getServer());
        data.player(player.getUniqueID()).back = from;
        data.markDirty();
        tell(player, TextFormatting.GREEN, pending.arrival);
    }

    // --- Requests ---

    static void ask(EntityPlayerMP from, EntityPlayerMP to, boolean here) {
        long expires = System.currentTimeMillis() + EssentialsConfig.getTpaTimeoutSeconds() * 1000L;
        Map<UUID, Request> requests = REQUESTS.computeIfAbsent(to.getUniqueID(), k -> new LinkedHashMap<>());
        // Removed first so that asking again makes it the newest.
        requests.remove(from.getUniqueID());
        requests.put(from.getUniqueID(), new Request(from.getName(), here, expires));
    }

    /**
     * Takes the request {@code name} made of {@code asked}, or the newest one if no name is given.
     *
     * @return who made it and what it was, or null if there is no such request still open
     */
    @Nullable
    static Map.Entry<UUID, Request> take(UUID asked, @Nullable String name) {
        Map<UUID, Request> requests = REQUESTS.get(asked);
        if (requests == null) return null;
        long now = System.currentTimeMillis();
        requests.values().removeIf(request -> request.expires < now);
        Map.Entry<UUID, Request> found = null;
        for (Map.Entry<UUID, Request> entry : requests.entrySet()) {
            if (name == null || entry.getValue().from.equalsIgnoreCase(name)) found = entry;
        }
        if (found == null) return null;
        found = new java.util.AbstractMap.SimpleEntry<>(found);
        requests.remove(found.getKey());
        return found;
    }

    static void forget(UUID player) {
        PENDING.remove(player);
        REQUESTS.remove(player);
        REQUESTS.values().forEach(requests -> requests.remove(player));
    }

    static void clear() {
        PENDING.clear();
        LAST_TELEPORT.clear();
        REQUESTS.clear();
    }

    private static void tell(EntityPlayerMP player, TextFormatting color, String text) {
        JailService.send(player, color, text);
    }
}
