package com.micatechnologies.minecraft.sum.mixin;

import net.minecraft.tileentity.TileEntitySign;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets a sign be written again. The game's own method for it is missing on servers. */
@Mixin(TileEntitySign.class)
public interface AccessorTileEntitySign {

    @Accessor("isEditable")
    void sum$setEditable(boolean editable);
}
