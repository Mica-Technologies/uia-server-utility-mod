package com.micatechnologies.minecraft.sum.essentials;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;

/** A place to teleport to, and which way to face there. */
final class Spot {

    final int dimension;
    final double x;
    final double y;
    final double z;
    final float yaw;
    final float pitch;

    Spot(int dimension, double x, double y, double z, float yaw, float pitch) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    static Spot of(Entity entity) {
        return new Spot(entity.dimension, entity.posX, entity.posY, entity.posZ, entity.rotationYaw, entity.rotationPitch);
    }

    NBTTagCompound toNbt() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Dim", dimension);
        tag.setDouble("X", x);
        tag.setDouble("Y", y);
        tag.setDouble("Z", z);
        tag.setFloat("Yaw", yaw);
        tag.setFloat("Pitch", pitch);
        return tag;
    }

    static Spot fromNbt(NBTTagCompound tag) {
        return new Spot(tag.getInteger("Dim"), tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"),
            tag.getFloat("Yaw"), tag.getFloat("Pitch"));
    }

    @Override
    public String toString() {
        return (int) Math.floor(x) + " " + (int) Math.floor(y) + " " + (int) Math.floor(z)
            + (dimension == 0 ? "" : " (dimension " + dimension + ")");
    }
}
