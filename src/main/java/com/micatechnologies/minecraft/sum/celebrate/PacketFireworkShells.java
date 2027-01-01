package com.micatechnologies.minecraft.sum.celebrate;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Server→client: draw these fireworks, launching now. */
public class PacketFireworkShells implements IMessage {

    private List<FireworkShell> shells = new ArrayList<>();

    public PacketFireworkShells() {}

    PacketFireworkShells(List<FireworkShell> shells) {
        this.shells = shells;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int count = buf.readUnsignedByte();
        for (int i = 0; i < count; i++) {
            shells.add(FireworkShell.readFrom(buf));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        int count = Math.min(255, shells.size());
        buf.writeByte(count);
        for (int i = 0; i < count; i++) {
            shells.get(i).writeTo(buf);
        }
    }

    public static class Handler implements IMessageHandler<PacketFireworkShells, IMessage> {

        @Override
        public IMessage onMessage(PacketFireworkShells msg, MessageContext ctx) {
            ClientHandler.handle(msg);
            return null;
        }

        @SideOnly(Side.CLIENT)
        private static class ClientHandler {
            static void handle(PacketFireworkShells msg) {
                Minecraft.getMinecraft().addScheduledTask(() -> FireworkRenderer.launch(msg.shells));
            }
        }
    }
}
