package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.essentials.EssentialsConfig.Access;
import com.micatechnologies.minecraft.sum.mixin.AccessorTileEntitySign;
import com.micatechnologies.minecraft.sum.permissions.ProtectionHandler;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Signs with colors, signs that can be changed, and signs that run a command for whoever clicks.
 *
 * <p>A command runs with the rights of the player who clicks, so a sign is only as trustworthy as
 * whoever wrote it: anyone could otherwise write one that an operator regrets touching. A sign
 * therefore only works if it was marked when somebody allowed to make one wrote it.
 */
public class Signs {

    private static final String FIRST_LINE = "[command]";
    private static final String MARK = "SumCommandSign";

    private static boolean may(EntityPlayer player, String access) {
        Access who = EssentialsConfig.access(access);
        return who == Access.EVERYONE || who == Access.OPS && player.canUseCommand(2, "sum.signs." + access.substring(4));
    }

    public static boolean isCommandSign(World world, net.minecraft.util.math.BlockPos pos) {
        TileEntity tile = world.getTileEntity(pos);
        return tile instanceof TileEntitySign && tile.getTileData().getBoolean(MARK);
    }

    /** After a player has written a sign, before anyone is shown it. */
    public static void onWritten(EntityPlayerMP player, TileEntitySign sign) {
        if (!EssentialsEvents.active()) return;
        boolean command = FIRST_LINE.equalsIgnoreCase(line(sign.signText[0]).trim());
        if (command && !may(player, "signcommands")) {
            sign.signText[0] = new TextComponentString("");
            EssentialsCommand.bad(player, "You can't make signs that run commands.");
            command = false;
        }
        if (command) sign.getTileData().setBoolean(MARK, true);
        else sign.getTileData().removeTag(MARK);
        if (command) {
            EssentialsCommand.good(player, "Clicking this sign runs " + command(sign) + " as the player who clicks.");
            Sum.LOGGER.info("[signs] {} made a sign at {} that runs {}", player.getName(), sign.getPos(), command(sign));
        } else if (may(player, "signcolors")) {
            for (int i = 0; i < sign.signText.length; i++) {
                sign.signText[i] = new TextComponentString(colored(line(sign.signText[i])));
            }
        }
    }

    static String colored(String text) { return text.replaceAll("&([0-9a-fk-orA-FK-OR])", "\u00a7$1"); }

    static String plain(String text) { return text.replace('\u00a7', '&'); }

    /** Signs that commands or other mods placed can lack some of their lines. */
    static String line(@Nullable ITextComponent text) { return text == null ? "" : text.getUnformattedText(); }

    /** The lines below the first, as one command. */
    private static String command(TileEntitySign sign) {
        return command(line(sign.signText[1]), line(sign.signText[2]), line(sign.signText[3]));
    }

    static String command(String... lines) {
        String text = String.join(" ", lines).trim().replaceAll(" +", " ");
        return text.startsWith("/") ? text : "/" + text;
    }

    /** After building rights have had their say. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onClick(PlayerInteractEvent.RightClickBlock event) {
        World world = event.getWorld();
        if (world.isRemote || !(event.getEntityPlayer() instanceof EntityPlayerMP) || !EssentialsEvents.active()) return;
        TileEntity tile = world.getTileEntity(event.getPos());
        if (!(tile instanceof TileEntitySign)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        TileEntitySign sign = (TileEntitySign) tile;
        if (player.isSneaking()) {
            if (event.getHand() == EnumHand.MAIN_HAND && event.getItemStack().getItem() == Items.SIGN && edit(player, sign)) {
                stop(event);
            }
        } else if (isCommandSign(world, event.getPos())) {
            if (event.getHand() == EnumHand.MAIN_HAND) player.getServer().getCommandManager().executeCommand(player, command(sign));
            stop(event);
        }
    }

    private static void stop(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.util.EnumActionResult.SUCCESS);
        event.setUseItem(Event.Result.DENY);
    }

    private static boolean edit(EntityPlayerMP player, TileEntitySign sign) {
        boolean marked = sign.getTileData().getBoolean(MARK);
        if (!may(player, "signedit") || marked && !may(player, "signcommands")
            || !ProtectionHandler.mayBuild(player, sign.getPos(), sign.getBlockType())) {
            return false;
        }
        // Shown to this player alone with & for colors, as the editor would lose the real ones.
        TileEntitySign shown = new TileEntitySign();
        shown.setWorld(sign.getWorld());
        shown.setPos(sign.getPos());
        for (int i = 0; i < 4; i++) shown.signText[i] = new TextComponentString(sign.signText[i] == null ? ""
            : plain(sign.signText[i].getFormattedText()).replaceAll("&r$", ""));
        player.connection.sendPacket(shown.getUpdatePacket());
        ((AccessorTileEntitySign) sign).sum$setEditable(true);
        player.openEditSign(sign);
        return true;
    }
}
