package com.micatechnologies.minecraft.sum.essentials;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * A set of items handed out by {@code /kit}. Items are kept as saved data and only turned into
 * stacks when given, so a kit keeps an item whose mod is missing today.
 */
final class Kit {

    /** A cooldown that means each player gets the kit only once. */
    static final int ONCE = -1;

    final int cooldownSeconds;
    final List<NBTTagCompound> items = new ArrayList<>();
    /** Feet, legs, chest, head, as in the player's inventory. An empty tag is an empty slot. */
    final List<NBTTagCompound> armor = new ArrayList<>();

    Kit(int cooldownSeconds) {
        this.cooldownSeconds = cooldownSeconds;
    }

    static Kit fromInventory(EntityPlayerMP player, int cooldownSeconds) {
        Kit kit = new Kit(cooldownSeconds);
        for (ItemStack stack : player.inventory.mainInventory) {
            if (!stack.isEmpty()) kit.items.add(stack.writeToNBT(new NBTTagCompound()));
        }
        for (ItemStack stack : player.inventory.armorInventory) {
            kit.armor.add(stack.isEmpty() ? new NBTTagCompound() : stack.writeToNBT(new NBTTagCompound()));
        }
        return kit;
    }

    boolean isEmpty() {
        return items.isEmpty() && armor.stream().allMatch(NBTTagCompound::isEmpty);
    }

    /** Armour goes on if the slot is free. Anything that does not fit is dropped at the player's feet. */
    void giveTo(EntityPlayerMP player) {
        for (int i = 0; i < armor.size() && i < 4; i++) {
            if (armor.get(i).isEmpty()) continue;
            ItemStack stack = new ItemStack(armor.get(i));
            EntityEquipmentSlot slot = EntityEquipmentSlot.values()[i + 2];
            if (player.getItemStackFromSlot(slot).isEmpty()) {
                player.setItemStackToSlot(slot, stack);
            } else if (!stack.isEmpty()) {
                ItemHandlerHelper.giveItemToPlayer(player, stack);
            }
        }
        for (NBTTagCompound item : items) {
            ItemStack stack = new ItemStack(item);
            if (!stack.isEmpty()) ItemHandlerHelper.giveItemToPlayer(player, stack);
        }
        player.inventoryContainer.detectAndSendChanges();
    }

    NBTTagCompound toNbt() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Cooldown", cooldownSeconds);
        tag.setTag("Items", list(items));
        tag.setTag("Armor", list(armor));
        return tag;
    }

    static Kit fromNbt(NBTTagCompound tag) {
        Kit kit = new Kit(tag.getInteger("Cooldown"));
        read(tag, "Items", kit.items);
        read(tag, "Armor", kit.armor);
        return kit;
    }

    private static NBTTagList list(List<NBTTagCompound> tags) {
        NBTTagList list = new NBTTagList();
        tags.forEach(list::appendTag);
        return list;
    }

    private static void read(NBTTagCompound from, String key, List<NBTTagCompound> into) {
        NBTTagList list = from.getTagList(key, Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            into.add(list.getCompoundTagAt(i));
        }
    }
}
