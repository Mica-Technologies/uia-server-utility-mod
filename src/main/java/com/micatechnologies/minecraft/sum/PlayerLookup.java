package com.micatechnologies.minecraft.sum;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.UsernameCache;

/**
 * Finds players by name without ever leaving the server.
 *
 * <p>{@code PlayerProfileCache.getGameProfileForUsername} asks Mojang over HTTP, on the calling
 * thread, for any name it does not know. From a packet or a command any player may run, that lets
 * one player stall the whole server by typing made-up names. Everything here reads only the online
 * list and Forge's record of who has logged in before.
 */
public final class PlayerLookup {

    private PlayerLookup() {}

    /** The player with this name if they are online or have been on this server before, else null. */
    @Nullable
    public static GameProfile findKnown(@Nullable MinecraftServer server, String name) {
        if (server == null || name == null || name.isEmpty()) {
            return null;
        }
        EntityPlayerMP online = server.getPlayerList().getPlayerByUsername(name);
        if (online != null) {
            return online.getGameProfile();
        }
        return findByName(UsernameCache.getMap(), name);
    }

    /** Case-insensitive search of a uuid-to-name map. */
    @Nullable
    static GameProfile findByName(Map<UUID, String> known, String name) {
        for (Map.Entry<UUID, String> entry : known.entrySet()) {
            if (name.equalsIgnoreCase(entry.getValue())) {
                return new GameProfile(entry.getKey(), entry.getValue());
            }
        }
        return null;
    }
}
