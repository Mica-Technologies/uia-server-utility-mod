package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.atm.SumNetwork;
import com.micatechnologies.minecraft.sum.celebrate.CelebrationSavedData.Launcher;
import com.micatechnologies.minecraft.sum.celebrate.FireworkShell.Size;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Client→server: a button on the Firework Remote's screen. The server checks again that the sender
 * is an operator holding a remote, and only ever acts on launchers linked to that remote.
 */
public class PacketFireworkRemoteAction implements IMessage {

    enum Action { FIRE_ONE, FIRE_ALL, START_SHOW, STOP_SHOW, TOGGLE_HOLIDAYS, UNLINK }

    private static final int MAX_SHOW_SECONDS = 600;

    private Action action;
    private int dimension;
    private BlockPos pos;
    private Size size;
    /** Index into {@link Holidays#BUILT_IN} for the colours, or -1 for today's. */
    private int theme;
    private int seconds;

    public PacketFireworkRemoteAction() {}

    PacketFireworkRemoteAction(Action action, int dimension, BlockPos pos, Size size, int theme, int seconds) {
        this.action = action;
        this.dimension = dimension;
        this.pos = pos;
        this.size = size;
        this.theme = theme;
        this.seconds = seconds;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = Action.values()[Math.floorMod(buf.readByte(), Action.values().length)];
        dimension = buf.readInt();
        pos = BlockPos.fromLong(buf.readLong());
        size = Size.values()[Math.floorMod(buf.readByte(), Size.values().length)];
        theme = buf.readInt();
        seconds = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action.ordinal());
        buf.writeInt(dimension);
        buf.writeLong(pos.toLong());
        buf.writeByte(size.ordinal());
        buf.writeInt(theme);
        buf.writeInt(seconds);
    }

    static String showId(EntityPlayerMP player) {
        return "remote:" + player.getUniqueID();
    }

    public static class Handler implements IMessageHandler<PacketFireworkRemoteAction, IMessage> {

        @Override
        public IMessage onMessage(PacketFireworkRemoteAction msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServer().addScheduledTask(() -> handle(player, msg));
            return null;
        }

        private static void handle(EntityPlayerMP player, PacketFireworkRemoteAction msg) {
            ItemStack remote = heldRemote(player);
            if (remote.isEmpty() || !BlockCelebrationFirework.mayUse(player)) return;
            CelebrationSavedData data = CelebrationSavedData.get(player.world);
            List<Launcher> launchers = ItemFireworkRemote.linked(remote, data);
            Launcher chosen = data.find(msg.dimension, msg.pos);
            if (!launchers.contains(chosen)) chosen = null;
            int[] palette = msg.theme >= 0 && msg.theme < Holidays.BUILT_IN.size()
                ? Holidays.BUILT_IN.get(msg.theme).colors : CelebrationService.todaysColors();

            switch (msg.action) {
                case FIRE_ONE:
                    if (chosen != null) FireworkShows.fire(player.getServer(), chosen, palette, msg.size);
                    break;
                case FIRE_ALL:
                    for (Launcher launcher : launchers) {
                        FireworkShows.fire(player.getServer(), launcher, palette, msg.size);
                    }
                    break;
                case START_SHOW:
                    FireworkShows.start(showId(player), launchers, palette, msg.size,
                        Math.max(1, Math.min(MAX_SHOW_SECONDS, msg.seconds)));
                    break;
                case STOP_SHOW:
                    FireworkShows.stop(showId(player));
                    break;
                case TOGGLE_HOLIDAYS:
                    if (chosen != null) data.setHolidays(chosen, !chosen.holidays);
                    break;
                case UNLINK:
                    if (chosen != null) {
                        launchers.remove(chosen);
                        ItemFireworkRemote.setLinked(remote, launchers);
                    }
                    break;
                default:
                    break;
            }
            SumNetwork.CHANNEL.sendTo(PacketOpenFireworkRemote.build(player, remote, true), player);
        }

        private static ItemStack heldRemote(EntityPlayerMP player) {
            for (EnumHand hand : EnumHand.values()) {
                ItemStack stack = player.getHeldItem(hand);
                if (stack.getItem() instanceof ItemFireworkRemote) return stack;
            }
            return ItemStack.EMPTY;
        }
    }
}
