package com.micatechnologies.minecraft.sum.mixin;

import com.micatechnologies.minecraft.sum.essentials.Signs;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.play.client.CPacketUpdateSign;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Signs} about a sign once its new text is in place. Forge has no event for it. */
@Mixin(NetHandlerPlayServer.class)
public abstract class MixinSignWriting {

    @Shadow
    public EntityPlayerMP player;

    @Inject(method = "processUpdateSign",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/tileentity/TileEntitySign;markDirty()V"))
    private void sum$onSignWritten(CPacketUpdateSign packet, CallbackInfo callback) {
        TileEntity tile = player.world.getTileEntity(packet.getPosition());
        if (tile instanceof TileEntitySign) {
            // Once per opening of the editor.
            ((AccessorTileEntitySign) tile).sum$setEditable(false);
            Signs.onWritten(player, (TileEntitySign) tile);
        }
    }
}
