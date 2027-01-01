package com.micatechnologies.minecraft.sum;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;

/** Checks every client-to-server packet naming a block must pass before the block is looked at. */
public final class PacketGuards {

    /** Same reach as opening a container: 8 blocks. */
    private static final double MAX_DISTANCE_SQ = 64.0;

    private PacketGuards() {}

    /**
     * True when {@code pos} is within reach of the player and already loaded. The distance comes
     * first: looking up a block or tile entity at a position the client made up loads, or even
     * generates, the chunk there.
     */
    public static boolean canReach(EntityPlayerMP player, BlockPos pos) {
        return player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= MAX_DISTANCE_SQ
            && player.world.isBlockLoaded(pos);
    }
}
