package com.micatechnologies.minecraft.sum.mixin;

import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives an extra world a seed and terrain of its own, where the game would use the overworld's. */
@Mixin(World.class)
public interface AccessorWorld {

    @Accessor("worldInfo")
    void sum$setWorldInfo(WorldInfo info);
}
