package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.celebrate.CelebrationSavedData.Launcher;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Server→client: open the Firework Remote's screen, or refresh it after an action. */
public class PacketOpenFireworkRemote implements IMessage {

    List<Launcher> launchers = new ArrayList<>();
    boolean showRunning;
    /** An answer to a button, which must not reopen a screen the player has since closed. */
    private boolean refresh;

    public PacketOpenFireworkRemote() {}

    static PacketOpenFireworkRemote build(EntityPlayerMP player, ItemStack remote, boolean refresh) {
        PacketOpenFireworkRemote packet = new PacketOpenFireworkRemote();
        packet.refresh = refresh;
        packet.launchers = ItemFireworkRemote.linked(remote, CelebrationSavedData.get(player.world));
        packet.showRunning = FireworkShows.isRunning(PacketFireworkRemoteAction.showId(player));
        return packet;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        refresh = buf.readBoolean();
        showRunning = buf.readBoolean();
        int count = buf.readUnsignedByte();
        for (int i = 0; i < count; i++) {
            Launcher launcher = new Launcher(buf.readInt(), BlockPos.fromLong(buf.readLong()));
            launcher.holidays = buf.readBoolean();
            launchers.add(launcher);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(refresh);
        buf.writeBoolean(showRunning);
        buf.writeByte(launchers.size());
        for (Launcher launcher : launchers) {
            buf.writeInt(launcher.dimension);
            buf.writeLong(launcher.pos.toLong());
            buf.writeBoolean(launcher.holidays);
        }
    }

    public static class Handler implements IMessageHandler<PacketOpenFireworkRemote, IMessage> {

        @Override
        public IMessage onMessage(PacketOpenFireworkRemote msg, MessageContext ctx) {
            ClientHandler.handle(msg);
            return null;
        }

        @SideOnly(Side.CLIENT)
        private static class ClientHandler {
            static void handle(PacketOpenFireworkRemote msg) {
                Minecraft mc = Minecraft.getMinecraft();
                mc.addScheduledTask(() -> {
                    if (mc.currentScreen instanceof GuiFireworkRemote) {
                        ((GuiFireworkRemote) mc.currentScreen).update(msg);
                    } else if (!msg.refresh && mc.currentScreen == null) {
                        mc.displayGuiScreen(new GuiFireworkRemote(msg));
                    }
                });
            }
        }
    }
}
