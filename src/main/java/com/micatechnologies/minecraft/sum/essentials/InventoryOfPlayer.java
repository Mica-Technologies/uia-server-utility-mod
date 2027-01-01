package com.micatechnologies.minecraft.sum.essentials;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Another player's inventory as a chest of five rows: their bag, hotbar, armor and off hand, then
 * four places that hold nothing.
 */
final class InventoryOfPlayer extends InventoryBasic {

    private final EntityPlayerMP owner;
    private final EntityPlayer viewer;

    InventoryOfPlayer(EntityPlayerMP owner, EntityPlayer viewer) {
        super(owner.getName(), true, 45);
        this.owner = owner;
        this.viewer = viewer;
    }

    /** The bag on top and the hotbar below it, as on the player's own screen. Negative for an unused place. */
    static int slot(int shown) {
        return shown < 27 ? shown + 9 : shown < 36 ? shown - 27 : shown < 41 ? shown : -1;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return slot(index) < 0 ? ItemStack.EMPTY : owner.inventory.getStackInSlot(slot(index));
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        return slot(index) < 0 ? ItemStack.EMPTY : owner.inventory.decrStackSize(slot(index), count);
    }

    @Override
    public ItemStack removeStackFromSlot(int index) {
        return slot(index) < 0 ? ItemStack.EMPTY : owner.inventory.removeStackFromSlot(slot(index));
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (slot(index) >= 0) {
            owner.inventory.setInventorySlotContents(slot(index), stack);
        } else if (!stack.isEmpty()) {
            // A chest's places take anything, so what is put in an unused one goes back.
            ItemHandlerHelper.giveItemToPlayer(viewer, stack);
        }
    }

    @Override
    public boolean isEmpty() { return owner.inventory.isEmpty(); }

    @Override
    public void markDirty() { owner.inventory.markDirty(); }

    /** Closes when its owner dies or leaves, after which changes would be lost or make copies. */
    @Override
    public boolean isUsableByPlayer(EntityPlayer player) {
        return owner.isEntityAlive() && !owner.hasDisconnected()
            && owner.getServer().getPlayerList().getPlayerByUUID(owner.getUniqueID()) == owner;
    }

    @Override
    public void clear() { owner.inventory.clear(); }
}
