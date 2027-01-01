package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.stats.StatList;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** What the everyday commands need to notice: deaths, joins, leaves, private messages and time passing. */
public class EssentialsEvents {

    private static boolean active() {
        return EssentialsConfig.isEnabled() && !Loader.isModLoaded("forgeessentials");
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            Teleports.tick(FMLCommonHandler.instance().getMinecraftServerInstance());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof EntityPlayerMP) || !active() || !EssentialsConfig.isBackOnDeath()) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntity();
        EssentialsSavedData data = EssentialsSavedData.get(player.getServer());
        data.player(player.getUniqueID()).back = Spot.of(player);
        data.markDirty();
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP) || !active()) return;
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        EssentialsSavedData data = EssentialsSavedData.get(player.getServer());
        PlayerRecord record = data.player(player.getUniqueID());
        int mail = record.mail.size();
        if (mail > 0) {
            EssentialsCommand.info(player, "You have " + mail + " message" + (mail == 1 ? "" : "s")
                + " in the mail. Type /mail read.");
        }
        // The game's own statistics say whether someone is new, so adding SUM to an old world does
        // not hand the welcome kit to everybody.
        Kit kit = data.kits.get(EssentialsConfig.getNewPlayerKit());
        if (kit != null && player.getStatFile().readStat(StatList.LEAVE_GAME) == 0
            && player.getStatFile().readStat(StatList.PLAY_ONE_MINUTE) == 0) {
            record.kitReadyAt.put(EssentialsConfig.getNewPlayerKit(),
                EssentialsCommands.readyAfter(kit, System.currentTimeMillis()));
            data.markDirty();
            kit.giveTo(player);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Teleports.forget(event.player.getUniqueID());
    }

    /** Notes who is talking to whom, for /r. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onCommand(CommandEvent event) {
        if (!"tell".equals(event.getCommand().getName()) || event.getParameters().length < 2
            || !(event.getSender() instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP from = (EntityPlayerMP) event.getSender();
        try {
            EssentialsCommands.rememberContact(from,
                CommandBase.getPlayer(from.getServer(), from, event.getParameters()[0]));
        } catch (CommandException e) {
            // No such player; /tell is about to say so itself.
        }
    }
}
