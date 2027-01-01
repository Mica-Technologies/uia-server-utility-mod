package com.micatechnologies.minecraft.sum.worlds;

import net.minecraft.world.WorldType;
import net.minecraft.world.storage.DerivedWorldInfo;
import net.minecraft.world.storage.WorldInfo;

/** The overworld's time, weather and rules, with a seed, terrain and spawn point of its own. */
final class SumWorldInfo extends DerivedWorldInfo {

    private final SumWorld world;

    SumWorldInfo(WorldInfo overworld, SumWorld world) {
        super(overworld);
        this.world = world;
    }

    @Override
    public long getSeed() { return world.seed; }

    @Override
    public WorldType getTerrainType() { return world.worldType(); }

    @Override
    public String getGeneratorOptions() { return world.options; }

    @Override
    public boolean isMapFeaturesEnabled() { return world.structures; }

    @Override
    public int getSpawnX() { return world.spawn == null ? super.getSpawnX() : world.spawn[0]; }

    @Override
    public int getSpawnY() { return world.spawn == null ? super.getSpawnY() : world.spawn[1]; }

    @Override
    public int getSpawnZ() { return world.spawn == null ? super.getSpawnZ() : world.spawn[2]; }
}
