package com.micatechnologies.minecraft.sum.mixin;

import java.io.File;
import java.util.Map;
import net.minecraft.world.chunk.storage.RegionFile;
import net.minecraft.world.chunk.storage.RegionFileCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The open region files, so those of one world can be closed without touching the others. */
@Mixin(RegionFileCache.class)
public interface AccessorRegionFileCache {

    @Accessor("REGIONS_BY_FILE")
    static Map<File, RegionFile> sum$getRegions() {
        throw new AssertionError();
    }
}
