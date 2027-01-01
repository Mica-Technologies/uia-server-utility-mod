package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Keeps up what /fly, /god and /vanish have set. */
public class AdminEvents {

    /** The game takes flight away on dying, changing worlds and changing game mode, so it is given again. */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)
            || event.player.ticksExisted % 20 != 0 || event.player.capabilities.allowFlying) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (EssentialsEvents.active() && record(player).fly) applyFly(player, true);
    }

    static void applyFly(EntityPlayerMP player, boolean fly) {
        boolean byMode = player.isCreative() || player.isSpectator();
        player.capabilities.allowFlying = fly || byMode;
        if (!player.capabilities.allowFlying) player.capabilities.isFlying = false;
        player.sendPlayerAbilities();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAttack(LivingAttackEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP) || event.getSource().canHarmInCreative()) return;
        if (EssentialsEvents.active() && record((EntityPlayerMP) event.getEntityLiving()).god) event.setCanceled(true);
    }

    private static PlayerRecord record(EntityPlayerMP player) {
        return EssentialsSavedData.get(player.getServer()).player(player.getUniqueID());
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) Vanish.onJoin((EntityPlayerMP) event.player);
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Vanish.forget(event.player.getUniqueID());
    }
}
