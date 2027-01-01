package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.SumConstants;
import com.micatechnologies.minecraft.sum.SumRegistry;
import com.micatechnologies.minecraft.sum.SumTab;
import com.micatechnologies.minecraft.sum.atm.SumNetwork;
import com.micatechnologies.minecraft.sum.celebrate.CelebrationSavedData.Launcher;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

/**
 * Firework Remote: sneak and right-click Celebration Fireworks to link them, then right-click for a
 * screen that fires them one at a time, all together, or as a timed show. Links are kept on the
 * remote, so an operator can carry one remote per display. Operators only.
 */
public class ItemFireworkRemote extends Item {

    static final int MAX_LINKS = 64;
    private static final String NBT_LINKS = "Launchers";

    public ItemFireworkRemote() {
        setRegistryName(SumConstants.MOD_NAMESPACE, "firework_remote");
        setTranslationKey(SumConstants.MOD_NAMESPACE + ".firework_remote");
        setMaxStackSize(1);
        setCreativeTab(SumTab.TAB);
        SumRegistry.registerItem(this);
    }

    /** The linked launchers that still exist, in the order they were linked. */
    static List<Launcher> linked(ItemStack remote, CelebrationSavedData data) {
        List<Launcher> launchers = new ArrayList<>();
        NBTTagList list = links(remote);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            Launcher launcher = data.find(tag.getInteger("Dim"), BlockPos.fromLong(tag.getLong("Pos")));
            if (launcher != null) launchers.add(launcher);
        }
        return launchers;
    }

    private static NBTTagList links(ItemStack remote) {
        NBTTagCompound tag = remote.getTagCompound();
        return tag == null ? new NBTTagList() : tag.getTagList(NBT_LINKS, Constants.NBT.TAG_COMPOUND);
    }

    static void setLinked(ItemStack remote, List<Launcher> launchers) {
        NBTTagList list = new NBTTagList();
        for (Launcher launcher : launchers) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Dim", launcher.dimension);
            tag.setLong("Pos", launcher.pos.toLong());
            list.appendTag(tag);
        }
        NBTTagCompound root = remote.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            remote.setTagCompound(root);
        }
        root.setTag(NBT_LINKS, list);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!world.isRemote && player instanceof EntityPlayerMP && allowed(player)) {
            SumNetwork.CHANNEL.sendTo(PacketOpenFireworkRemote.build((EntityPlayerMP) player, stack, false),
                (EntityPlayerMP) player);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                      EnumFacing facing, float hitX, float hitY, float hitZ) {
        // As with the Jail Control Tool, anything but a linking click must PASS on both sides, or
        // pointing at a wall would never open the screen.
        if (!player.isSneaking()) return EnumActionResult.PASS;
        if (!(world.getBlockState(pos).getBlock() instanceof BlockCelebrationFirework)) return EnumActionResult.PASS;
        if (world.isRemote) return EnumActionResult.SUCCESS;
        if (!allowed(player)) return EnumActionResult.FAIL;

        CelebrationSavedData data = CelebrationSavedData.get(world);
        // add, not find: this also picks up a launcher that was pasted in by a world editor.
        Launcher launcher = data.add(world.provider.getDimension(), pos);
        ItemStack stack = player.getHeldItem(hand);
        List<Launcher> launchers = linked(stack, data);
        boolean wasLinked = launchers.remove(launcher);
        if (!wasLinked) {
            if (launchers.size() >= MAX_LINKS) {
                tell(player, TextFormatting.RED, "This remote already has " + MAX_LINKS + " launchers linked.");
                return EnumActionResult.SUCCESS;
            }
            launchers.add(launcher);
        }
        setLinked(stack, launchers);
        tell(player, TextFormatting.GOLD, (wasLinked ? "Unlinked" : "Linked") + " the launcher at " + pos.getX()
            + " " + pos.getY() + " " + pos.getZ() + ". This remote has " + launchers.size() + ".");
        return EnumActionResult.SUCCESS;
    }

    private static boolean allowed(EntityPlayer player) {
        if (BlockCelebrationFirework.mayUse(player)) return true;
        tell(player, TextFormatting.RED, "Only operators can use the Firework Remote.");
        return false;
    }

    static void tell(EntityPlayer player, TextFormatting color, String message) {
        player.sendMessage(new TextComponentString(color + message));
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + "Sneak+right-click a Celebration Firework: link it.");
        tooltip.add(TextFormatting.GRAY + "Right-click: fire one, fire all, or run a show.");
        tooltip.add(TextFormatting.GRAY + "Linked: " + links(stack).tagCount());
    }
}
