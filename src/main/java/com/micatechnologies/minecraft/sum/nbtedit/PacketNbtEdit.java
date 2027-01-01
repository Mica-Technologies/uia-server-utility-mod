package com.micatechnologies.minecraft.sum.nbtedit;

import io.netty.buffer.ByteBuf;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Data to edit, on its way to the editor, and back again when it is saved. */
public class PacketNbtEdit implements IMessage {

    int id;
    String what = "";
    byte[] data = {};

    public PacketNbtEdit() {}

    PacketNbtEdit(int id, String what, byte[] data) {
        this.id = id;
        this.what = what;
        this.data = data;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        id = buf.readInt();
        what = ByteBufUtils.readUTF8String(buf);
        data = new byte[buf.readableBytes()];
        buf.readBytes(data);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(id);
        ByteBufUtils.writeUTF8String(buf, what);
        buf.writeBytes(data);
    }

    public static class Open implements IMessageHandler<PacketNbtEdit, IMessage> {

        @Override
        public IMessage onMessage(PacketNbtEdit msg, MessageContext ctx) {
            ClientHandler.open(msg);
            return null;
        }

        @SideOnly(Side.CLIENT)
        private static class ClientHandler {
            static void open(PacketNbtEdit msg) {
                Minecraft mc = Minecraft.getMinecraft();
                mc.addScheduledTask(() -> {
                    try {
                        mc.displayGuiScreen(new GuiNbtEdit(msg.id, msg.what, NbtText.unpack(msg.data)));
                    } catch (IOException e) {
                        com.micatechnologies.minecraft.sum.Sum.LOGGER.warn("[nbtedit] can't read what the server sent", e);
                    }
                });
            }
        }
    }

    public static class Save implements IMessageHandler<PacketNbtEdit, IMessage> {

        @Override
        public IMessage onMessage(PacketNbtEdit msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServer().addScheduledTask(() -> NbtEdit.receive(player, msg));
            return null;
        }
    }
}
