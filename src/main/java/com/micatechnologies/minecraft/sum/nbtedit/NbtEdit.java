package com.micatechnologies.minecraft.sum.nbtedit;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.atm.SumNetwork;
import com.micatechnologies.minecraft.sum.jail.JailService;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/**
 * {@code /nbtedit}: the saved data of the item in hand, or of the block or entity looked at. What is
 * being edited is remembered here, so a client can only send back what it was given to edit.
 */
public class NbtEdit {

    /** More than this does not fit in one packet from a client. */
    static final int MAX_BYTES = 30_000;
    private static final double REACH = 8;

    private static final class Session {
        final int id;
        /** Puts the data in place and says what went wrong, or null. */
        final Function<NBTTagCompound, String> save;
        final String what;

        Session(int id, String what, Function<NBTTagCompound, String> save) {
            this.id = id;
            this.what = what;
            this.save = save;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static int nextId;

    public static void clear() { SESSIONS.clear(); }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) { SESSIONS.remove(event.player.getUniqueID()); }

    private static boolean mayEdit(EntityPlayerMP player) {
        return player.canUseCommand(2, "nbtedit");
    }

    /** {@code what} is item, block or entity, or empty for whichever is in front of the player. */
    public static void open(EntityPlayerMP player, String what) throws CommandException {
        Entity entity = what.isEmpty() || "entity".equals(what) ? lookedAtEntity(player) : null;
        BlockPos block = entity == null && (what.isEmpty() || "block".equals(what)) ? lookedAtBlock(player) : null;
        TileEntity tile = block == null ? null : player.world.getTileEntity(block);
        if (entity != null) {
            if (entity instanceof EntityPlayer) throw new CommandException("Players can't be edited.");
            start(player, entity.getName(), entity.writeToNBT(new NBTTagCompound()), tag -> save(entity, tag));
        } else if (tile != null) {
            start(player, tile.getBlockType().getLocalizedName(), tile.writeToNBT(new NBTTagCompound()),
                tag -> save(tile, tag));
        } else if (what.isEmpty() || "item".equals(what)) {
            ItemStack stack = player.getHeldItemMainhand();
            if (stack.isEmpty()) {
                throw new CommandException(what.isEmpty()
                    ? "Look at an entity or a block that keeps data, or hold an item." : "Hold the item you want to edit.");
            }
            ItemStack before = stack.copy();
            start(player, stack.getDisplayName(), stack.writeToNBT(new NBTTagCompound()), tag -> save(player, before, tag));
        } else if ("block".equals(what) || "entity".equals(what)) {
            throw new CommandException("block".equals(what) ? "Look at a block that keeps data, such as a chest."
                : "Look at an entity.");
        } else {
            throw new WrongUsageException("/nbtedit [item|block|entity]");
        }
    }

    private static void start(EntityPlayerMP player, String what, NBTTagCompound tag, Function<NBTTagCompound, String> save)
        throws CommandException {
        byte[] bytes = NbtText.pack(tag);
        if (bytes.length > MAX_BYTES) throw new CommandException(what + " holds too much data to edit this way.");
        Session session = new Session(++nextId, what, save);
        SESSIONS.put(player.getUniqueID(), session);
        SumNetwork.CHANNEL.sendTo(new PacketNbtEdit(session.id, what, bytes), player);
    }

    static void receive(EntityPlayerMP player, PacketNbtEdit packet) {
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null || session.id != packet.id || !mayEdit(player)) return;
        SESSIONS.remove(player.getUniqueID());
        String problem;
        try {
            problem = session.save.apply(NbtText.unpack(packet.data));
        } catch (IOException | RuntimeException e) {
            // Blocks and entities from any mod read this, and some do not check what they are given.
            Sum.LOGGER.warn("[nbtedit] {} could not take the data {} sent", session.what, player.getName(), e);
            problem = "It can't take that data: " + e.getMessage();
        }
        if (problem != null) {
            JailService.send(player, net.minecraft.util.text.TextFormatting.RED, problem);
            return;
        }
        Sum.LOGGER.info("[nbtedit] {} edited {} at {}", player.getName(), session.what, player.getPosition());
        JailService.send(player, net.minecraft.util.text.TextFormatting.GREEN, "Saved " + session.what + ".");
    }

    // --- Putting it back ---

    @Nullable
    private static String save(Entity entity, NBTTagCompound tag) {
        if (entity.isDead) return "It is gone.";
        // Two entities with one id, or one that thinks it is elsewhere, break the world they are in.
        UUID id = entity.getUniqueID();
        tag.setInteger("Dimension", entity.dimension);
        entity.readFromNBT(tag);
        entity.setUniqueId(id);
        entity.setPositionAndUpdate(entity.posX, entity.posY, entity.posZ);
        return null;
    }

    @Nullable
    private static String save(TileEntity tile, NBTTagCompound tag) {
        World world = tile.getWorld();
        BlockPos pos = tile.getPos();
        if (tile.isInvalid() || world.getTileEntity(pos) != tile) return "The block is gone.";
        // It stays the same kind of block, where it is.
        NBTTagCompound now = tile.writeToNBT(new NBTTagCompound());
        for (String key : new String[] {"id", "x", "y", "z"}) tag.setTag(key, now.getTag(key));
        try {
            tile.readFromNBT(tag);
        } catch (RuntimeException e) {
            tile.readFromNBT(now);
            throw e;
        }
        tile.markDirty();
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
        return null;
    }

    @Nullable
    private static String save(EntityPlayerMP player, ItemStack before, NBTTagCompound tag) {
        if (!ItemStack.areItemStacksEqual(before, player.getHeldItemMainhand())) {
            return "You are no longer holding the same item.";
        }
        ItemStack after = new ItemStack(tag);
        if (after.isEmpty()) return "That would not be an item any more.";
        player.setHeldItem(EnumHand.MAIN_HAND, after);
        player.inventoryContainer.detectAndSendChanges();
        return null;
    }

    // --- What the player looks at ---

    @Nullable
    private static BlockPos lookedAtBlock(EntityPlayerMP player) {
        RayTraceResult hit = trace(player);
        return hit == null ? null : hit.getBlockPos();
    }

    @Nullable
    private static RayTraceResult trace(EntityPlayerMP player) {
        Vec3d eye = player.getPositionEyes(1.0F);
        RayTraceResult hit = player.world.rayTraceBlocks(eye, eye.add(player.getLookVec().scale(REACH)));
        return hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK ? null : hit;
    }

    @Nullable
    private static Entity lookedAtEntity(EntityPlayerMP player) {
        Vec3d eye = player.getPositionEyes(1.0F);
        RayTraceResult wall = trace(player);
        Vec3d end = eye.add(player.getLookVec().scale(REACH));
        double nearest = wall == null ? REACH * REACH : eye.squareDistanceTo(wall.hitVec);
        Entity found = null;
        List<Entity> near = player.world.getEntitiesWithinAABBExcludingEntity(player,
            player.getEntityBoundingBox().expand(end.x - eye.x, end.y - eye.y, end.z - eye.z).grow(1));
        for (Entity entity : near) {
            RayTraceResult hit = entity.getEntityBoundingBox().grow(0.1).calculateIntercept(eye, end);
            if (hit != null && eye.squareDistanceTo(hit.hitVec) < nearest) {
                nearest = eye.squareDistanceTo(hit.hitVec);
                found = entity;
            }
        }
        return found;
    }
}
