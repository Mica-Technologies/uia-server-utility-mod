package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.SumConstants;
import com.micatechnologies.minecraft.sum.SumRegistry;
import com.micatechnologies.minecraft.sum.SumTab;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Celebration Firework: a rack of mortars that fires large fireworks on holidays, from the
 * Firework Remote, or on a redstone pulse. It never runs out, so only operators can place it and it
 * cannot be broken in survival.
 */
public class BlockCelebrationFirework extends Block {

    static final PropertyBool POWERED = PropertyBool.create("powered");

    private static final AxisAlignedBB BOUNDS = new AxisAlignedBB(0, 0, 0, 1, 14 / 16.0, 1);

    public BlockCelebrationFirework() {
        super(Material.IRON);
        setRegistryName(SumConstants.MOD_NAMESPACE, "celebration_firework");
        setTranslationKey(SumConstants.MOD_NAMESPACE + ".celebration_firework");
        setBlockUnbreakable();
        setResistance(6_000_000.0F);
        setSoundType(SoundType.METAL);
        setCreativeTab(SumTab.TAB);
        setDefaultState(blockState.getBaseState().withProperty(POWERED, false));

        SumRegistry.registerBlock(this);
        ItemBlock itemBlock = new OperatorItemBlock(this);
        itemBlock.setRegistryName(getRegistryName());
        SumRegistry.registerItem(itemBlock);
    }

    static boolean mayUse(EntityPlayer player) {
        return player.canUseCommand(2, "sum.celebrate");
    }

    private static final class OperatorItemBlock extends ItemBlock {

        OperatorItemBlock(Block block) { super(block); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                          EnumFacing facing, float hitX, float hitY, float hitZ) {
            if (!world.isRemote && !mayUse(player)) {
                player.sendMessage(new TextComponentString(TextFormatting.RED
                    + "Only operators can place Celebration Fireworks."));
                // The client has already drawn the block; put back what is really there.
                BlockPos placed = world.getBlockState(pos).getBlock().isReplaceable(world, pos)
                    ? pos : pos.offset(facing);
                world.notifyBlockUpdate(placed, world.getBlockState(placed), world.getBlockState(placed), 3);
                return EnumActionResult.FAIL;
            }
            return super.onItemUse(player, world, pos, hand, facing, hitX, hitY, hitZ);
        }
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            CelebrationSavedData.get(world).add(world.provider.getDimension(), pos);
            // Placed next to live redstone: take that as the starting state, not as a pulse.
            boolean powered = world.isBlockPowered(pos);
            if (powered != state.getValue(POWERED)) {
                world.setBlockState(pos, state.withProperty(POWERED, powered), 2);
            }
        }
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            CelebrationSavedData.get(world).remove(world.provider.getDimension(), pos);
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (world.isRemote) return;
        boolean powered = world.isBlockPowered(pos);
        if (powered == state.getValue(POWERED)) return;
        world.setBlockState(pos, state.withProperty(POWERED, powered), 2);
        if (powered) FireworkShows.fireFromRedstone(world, pos);
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + "Fires large fireworks on holidays,");
        tooltip.add(TextFormatting.GRAY + "by Firework Remote, or by redstone pulse.");
        tooltip.add(TextFormatting.GRAY + "Operators only.");
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return BOUNDS;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return face == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(POWERED, (meta & 1) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(POWERED) ? 1 : 0;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, POWERED);
    }
}
