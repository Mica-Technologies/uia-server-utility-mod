package com.micatechnologies.minecraft.sum.graves;

import com.micatechnologies.minecraft.sum.SumConstants;
import com.micatechnologies.minecraft.sum.SumRegistry;
import com.micatechnologies.minecraft.sum.jail.JailService;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Holds a dead player's things until they are fetched. Placed by dying, so there is no item for it. */
public class BlockGrave extends Block {

    private static final AxisAlignedBB SHAPE = new AxisAlignedBB(0, 0, 0, 1, 0.875, 1);

    public BlockGrave() {
        super(Material.ROCK);
        setRegistryName(SumConstants.MOD_NAMESPACE, "grave");
        setTranslationKey(SumConstants.MOD_NAMESPACE + ".grave");
        setBlockUnbreakable();
        setResistance(6_000_000F);
        setSoundType(SoundType.STONE);
        SumRegistry.registerBlock(this);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new TileEntityGrave(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing side, float hitX, float hitY, float hitZ) {
        if (!world.isRemote && hand == EnumHand.MAIN_HAND) open(world, pos, player);
        return true;
    }

    private static void open(World world, BlockPos pos, EntityPlayer player) {
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof TileEntityGrave)) {
            world.setBlockToAir(pos);
            return;
        }
        TileEntityGrave grave = (TileEntityGrave) tile;
        long wait = grave.waitFor(player, System.currentTimeMillis());
        if (wait > 0) {
            JailService.send(player, TextFormatting.RED, "This is " + grave.getOwnerName()
                + "'s grave. Others can open it in " + JailService.formatDuration(wait) + ".");
            return;
        }
        // Stays behind with whatever does not fit, rather than strewing it about.
        grave.items.removeIf(stack -> player.inventory.addItemStackToInventory(stack) || stack.isEmpty());
        player.inventoryContainer.detectAndSendChanges();
        if (grave.experience > 0) player.addExperience(grave.experience);
        grave.experience = 0;
        grave.markDirty();
        if (grave.items.isEmpty()) {
            world.setBlockToAir(pos);
        } else {
            JailService.send(player, TextFormatting.YELLOW, "You can't carry any more. The rest stays in the grave.");
        }
    }

    /** In creative mode even this can be broken, but not before it may be opened. */
    @Override
    public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean harvest) {
        TileEntity tile = world.getTileEntity(pos);
        if (!world.isRemote && tile instanceof TileEntityGrave
            && ((TileEntityGrave) tile).waitFor(player, System.currentTimeMillis()) > 0) {
            return false;
        }
        return super.removedByPlayer(state, world, pos, player, harvest);
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityGrave) {
            for (ItemStack stack : ((TileEntityGrave) tile).items) {
                InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean canEntityDestroy(IBlockState state, IBlockAccess world, BlockPos pos, Entity entity) { return false; }

    @Override
    public void onBlockExploded(World world, BlockPos pos, Explosion explosion) {}

    @Override
    public boolean canDropFromExplosion(Explosion explosion) { return false; }

    @Override
    public EnumPushReaction getPushReaction(IBlockState state) { return EnumPushReaction.BLOCK; }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Items.AIR; }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return SHAPE; }

    /** To walk over, as one may come back to it in a narrow tunnel. */
    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return NULL_AABB; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }
}
