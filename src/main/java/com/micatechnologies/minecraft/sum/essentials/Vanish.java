package com.micatechnologies.minecraft.sum.essentials;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketPlayerListItem;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

/** Operators who do not want to be seen. Others lose them from the world and from the player list. */
public final class Vanish {

    private static final Set<UUID> VANISHED = ConcurrentHashMap.newKeySet();

    private Vanish() {}

    static boolean isVanished(EntityPlayerMP player) { return VANISHED.contains(player.getUniqueID()); }

    /** Asked each time the game decides whom to show a player to. */
    public static boolean isHiddenFrom(EntityPlayerMP player, EntityPlayerMP viewer) {
        return !VANISHED.isEmpty() && player != viewer && isVanished(player) && !sees(viewer);
    }

    private static boolean sees(EntityPlayerMP viewer) { return viewer.canUseCommand(2, "sum.vanish"); }

    static void set(EntityPlayerMP player, boolean hide) {
        if (hide ? !VANISHED.add(player.getUniqueID()) : !VANISHED.remove(player.getUniqueID())) return;
        TextComponentTranslation message = new TextComponentTranslation(
            hide ? "multiplayer.player.left" : "multiplayer.player.joined", player.getDisplayName());
        message.getStyle().setColor(TextFormatting.YELLOW);
        for (EntityPlayerMP viewer : player.getServer().getPlayerList().getPlayers()) {
            if (viewer == player || sees(viewer)) continue;
            viewer.connection.sendPacket(new SPacketPlayerListItem(hide
                ? SPacketPlayerListItem.Action.REMOVE_PLAYER : SPacketPlayerListItem.Action.ADD_PLAYER, player));
            viewer.sendMessage(message);
        }
        player.getServerWorld().getEntityTracker().updateVisibility(player);
    }

    /** A player who joins is told about everyone. Takes back those they should not know of. */
    static void onJoin(EntityPlayerMP viewer) {
        if (VANISHED.isEmpty() || sees(viewer)) return;
        for (EntityPlayerMP player : viewer.getServer().getPlayerList().getPlayers()) {
            if (isHiddenFrom(player, viewer)) {
                viewer.connection.sendPacket(
                    new SPacketPlayerListItem(SPacketPlayerListItem.Action.REMOVE_PLAYER, player));
            }
        }
    }

    static void forget(UUID player) { VANISHED.remove(player); }

    static void clear() { VANISHED.clear(); }
}
