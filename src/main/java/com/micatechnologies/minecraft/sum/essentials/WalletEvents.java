package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.economy.WalletService;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import java.util.Locale;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/** Money for new players, money lost by dying, and money a player had with ForgeEssentials. */
public class WalletEvents {

    private static final String CATEGORY = "essentials";
    private static Configuration config;
    private static double startingBalance;
    private static double deathToll;

    public static void load(Configuration configuration) {
        config = configuration;
        startingBalance = config.get(CATEGORY, "startingBalance", 0.0,
            "Money in the wallet of a player who joins for the first time.", 0, 1_000_000_000).getDouble();
        deathToll = config.get(CATEGORY, "deathToll", 0.0, "What dying costs. Below 1 it is a share of the wallet, such as "
            + "0.1 for a tenth; from 1 up it is an amount. Bills a player carries are not touched, they drop.", 0, 1_000_000_000)
            .getDouble();
    }

    static void adopt(double start, double toll) {
        if (config == null) return;
        config.get(CATEGORY, "startingBalance", 0.0).set(start);
        config.get(CATEGORY, "deathToll", 0.0).set(toll);
        load(config);
        config.save();
    }

    /** What dying costs someone with this much. Whole cents, and never more than they have. */
    static double toll(double balance, double toll) {
        if (!(balance > 0) || !(toll > 0)) return 0;
        return Math.min(balance, Math.floor((toll < 1 ? balance * toll : toll) * 100 + 1e-6) / 100);
    }

    /** Late, so that a mod that saves the player's life comes first. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof EntityPlayerMP) || event.getEntity() instanceof FakePlayer
            || !EssentialsEvents.active()) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntity();
        double lost = toll(WalletService.getInvisibleBalance(player), deathToll);
        if (lost > 0 && WalletService.spend(player, lost)) {
            EssentialsCommand.info(player, "Dying cost you " + money(lost) + ".");
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP) || !EssentialsEvents.active()) return;
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        EssentialsSavedData data = EssentialsSavedData.get(player.getServer());
        PlayerRecord record = data.player(player.getUniqueID());
        if (record.owed > 0) {
            double owed = record.owed;
            if (WalletService.credit(player, owed)) {
                record.owed = 0;
                data.markDirty();
                Sum.LOGGER.info("[essentials] gave {} the {} they had with ForgeEssentials", player.getName(), money(owed));
                EssentialsCommand.info(player, money(owed) + " from your old wallet is now in this one.");
            }
        } else if (startingBalance > 0 && ChatEvents.isFirstJoin(player) && WalletService.credit(player, startingBalance)) {
            EssentialsCommand.info(player, "You start with " + money(startingBalance) + ".");
        }
    }

    private static String money(double amount) { return String.format(Locale.US, "$%,.2f", amount); }
}
