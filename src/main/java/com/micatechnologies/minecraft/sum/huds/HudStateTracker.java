package com.micatechnologies.minecraft.sum.huds;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Client-side event subscriber for SUM's HUDs. Registered once from the client proxy.
 *
 * <p>The counter HUDs it used to feed (CPS, clicks, blocks placed, session playtime) moved to
 * LDIC with the other general-purpose HUDs; what is left is priming the phone-cloud data once
 * per session, so {@link PhoneNumberHud} has a number without the player opening the phone.</p>
 */
public class HudStateTracker {

    private static boolean primed;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || primed || Minecraft.getMinecraft().player == null) {
            return;
        }
        primed = true;
        // One-shot fetch: the server replies with PhoneCloudSync, which feeds GuiSumPhone.lastCloud.
        try {
            com.micatechnologies.minecraft.sum.phone.GuiSumPhone.requestCloudSync();
        } catch (Throwable ignored) {
            // Defensive: SUM might be running in a context without networking (eg. a unit
            // test or stripped dev env); a best-effort prefetch must not crash the tick loop.
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        primed = false;
    }
}
