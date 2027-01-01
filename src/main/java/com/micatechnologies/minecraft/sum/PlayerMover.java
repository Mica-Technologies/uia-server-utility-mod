package com.micatechnologies.minecraft.sum;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketEntityVelocity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ITeleporter;

/** Puts a player somewhere exact, in any dimension. */
public final class PlayerMover {

    private PlayerMover() {}

    public static void move(EntityPlayerMP player, int dimension, double x, double y, double z, float yaw, float pitch) {
        if (player.isRiding()) {
            player.dismountRidingEntity();
        }
        player.fallDistance = 0.0F;
        if (player.dimension != dimension) {
            player.changeDimension(dimension, new ExactTeleporter(x, y, z, yaw));
        }
        player.connection.setPlayerLocation(x, y, z, yaw, pitch);
        // A teleport keeps momentum, so a sprinting or flying player would coast on from where
        // they land. Stop them.
        player.motionX = 0.0;
        player.motionY = 0.0;
        player.motionZ = 0.0;
        player.connection.sendPacket(new SPacketEntityVelocity(player));
    }

    /** Arrives without building or searching for a portal. */
    private static final class ExactTeleporter implements ITeleporter {
        private final double x;
        private final double y;
        private final double z;
        private final float yaw;

        ExactTeleporter(double x, double y, double z, float yaw) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }

        @Override
        public void placeEntity(World world, Entity entity, float ignoredYaw) {
            entity.setLocationAndAngles(x, y, z, yaw, entity.rotationPitch);
        }

        @Override
        public boolean isVanilla() { return false; }
    }
}
