package com.micatechnologies.minecraft.sum.graves;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.Constants;

/** What a player had on them when they died. */
public class TileEntityGrave extends TileEntity {

    final List<ItemStack> items = new ArrayList<>();
    int experience;
    @Nullable
    private UUID owner;
    private String ownerName = "";
    /** When others may open it, in milliseconds. */
    private long protectedUntil;

    void fill(EntityPlayer player, List<ItemStack> stacks, int xp, long until) {
        owner = player.getUniqueID();
        ownerName = player.getName();
        items.addAll(stacks);
        experience = xp;
        protectedUntil = until;
        markDirty();
    }

    String getOwnerName() { return ownerName; }

    /** How long this player still has to wait. Zero when they may open it. */
    long waitFor(EntityPlayer player, long now) {
        return player.getUniqueID().equals(owner) || player.canUseCommand(2, "sum.graves") ? 0
            : Math.max(0, protectedUntil - now);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        items.clear();
        NBTTagList list = tag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            ItemStack stack = new ItemStack(one);
            if (!stack.isEmpty()) items.add(stack);
        }
        experience = tag.getInteger("Xp");
        owner = tag.hasUniqueId("Owner") ? tag.getUniqueId("Owner") : null;
        ownerName = tag.getString("OwnerName");
        protectedUntil = tag.getLong("ProtectedUntil");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagList list = new NBTTagList();
        for (ItemStack stack : items) list.appendTag(stack.writeToNBT(new NBTTagCompound()));
        tag.setTag("Items", list);
        tag.setInteger("Xp", experience);
        if (owner != null) tag.setUniqueId("Owner", owner);
        tag.setString("OwnerName", ownerName);
        tag.setLong("ProtectedUntil", protectedUntil);
        return tag;
    }
}
