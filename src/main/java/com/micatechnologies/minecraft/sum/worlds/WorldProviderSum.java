package com.micatechnologies.minecraft.sum.worlds;

import com.micatechnologies.minecraft.sum.mixin.AccessorWorld;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.gen.IChunkGenerator;

/** An extra world. On a client connected to a server it is just like the overworld. */
public class WorldProviderSum extends WorldProviderSurface {

    @Override
    protected void init() {
        SumWorld definition = world.isRemote ? null : Worlds.byDimension(getDimension());
        if (definition == null) {
            super.init();
            return;
        }
        // Before anything asks for the seed or the kind of terrain.
        ((AccessorWorld) world).sum$setWorldInfo(new SumWorldInfo(world.getWorldInfo(), definition));
        hasSkyLight = true;
        biomeProvider = definition.worldType().getBiomeProvider(world);
    }

    @Override
    public IChunkGenerator createChunkGenerator() {
        return world.getWorldInfo().getTerrainType().getChunkGenerator(world, world.getWorldInfo().getGeneratorOptions());
    }

    @Override
    public String getSaveFolder() {
        SumWorld definition = Worlds.byDimension(getDimension());
        return definition == null ? super.getSaveFolder() : definition.folder;
    }

    @Override
    public DimensionType getDimensionType() { return Worlds.type(); }

    /** Whoever dies here wakes up where they otherwise would. */
    @Override
    public boolean canRespawnHere() { return false; }

    /** Not being able to respawn would make beds explode, as in the Nether. */
    @Override
    public WorldSleepResult canSleepAt(EntityPlayer player, BlockPos pos) { return WorldSleepResult.DENY; }
}
