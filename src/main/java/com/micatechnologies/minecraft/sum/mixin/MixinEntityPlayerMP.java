package com.micatechnologies.minecraft.sum.mixin;

import com.micatechnologies.minecraft.sum.essentials.Vanish;
import com.micatechnologies.minecraft.sum.permissions.Permissions;
import net.minecraft.entity.player.EntityPlayerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets SUM's groups grant or refuse commands, where vanilla decides if they have no entry, and hides the vanished. */
@Mixin(EntityPlayerMP.class)
public abstract class MixinEntityPlayerMP {

    @Inject(method = "canUseCommand", at = @At("HEAD"), cancellable = true)
    private void sum$askGroups(int level, String name, CallbackInfoReturnable<Boolean> result) {
        Boolean answer = Permissions.checkCommand((EntityPlayerMP) (Object) this, name);
        if (answer != null) result.setReturnValue(answer);
    }

    /** Keeps a vanished operator from being sent to other players. */
    @Inject(method = "isSpectatedByPlayer", at = @At("HEAD"), cancellable = true)
    private void sum$hideVanished(EntityPlayerMP viewer, CallbackInfoReturnable<Boolean> result) {
        if (Vanish.isHiddenFrom((EntityPlayerMP) (Object) this, viewer)) result.setReturnValue(false);
    }
}
