package com.micatechnologies.minecraft.sum.graves;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.SumTab;
import com.micatechnologies.minecraft.sum.jail.JailService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerDropsEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Puts what a dying player drops into a grave. */
public class Graves {

    private static final String CATEGORY = "graves";
    private static final int SEARCH = 4;

    private static Configuration config;
    private static boolean enabled;
    private static int protectedSeconds = 300;
    private static double experienceKept = 0.25;

    /** Players whose experience went into a grave and should not drop as well. */
    private static final Set<UUID> BURIED = new HashSet<>();

    public static void load(Configuration configuration) {
        config = configuration;
        config.setCategoryComment(CATEGORY, "A grave keeps what a player had on them when they died. SUM leaves this to "
            + "ForgeEssentials while that is installed.");
        enabled = config.getBoolean("enabled", CATEGORY, false, "Leave a grave instead of scattered items.");
        protectedSeconds = config.getInt("protectedSeconds", CATEGORY, 300, 0, 31_536_000,
            "How long only its owner and operators can open a grave. After that anyone can. Time counts while the server is off.");
        experienceKept = config.get(CATEGORY, "experienceKept", 0.25,
            "The share of a player's experience the grave keeps, from 0 to 1. The rest is lost.", 0, 1).getDouble();
    }

    /** Settings brought over from ForgeEssentials. */
    public static void adopt(boolean graves, int seconds, double experience) {
        if (config == null) return;
        config.get(CATEGORY, "enabled", false).set(graves);
        config.get(CATEGORY, "protectedSeconds", 300).set(seconds);
        config.get(CATEGORY, "experienceKept", 0.25).set(Math.max(0, Math.min(1, experience)));
        load(config);
        config.save();
    }

    /** Last, when every other mod has added or kept back what it wants. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDrops(PlayerDropsEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        if (!enabled || !(player instanceof EntityPlayerMP) || player instanceof FakePlayer
            || Loader.isModLoaded("forgeessentials")) {
            return;
        }
        List<ItemStack> items = event.getDrops().stream().map(EntityItem::getItem).filter(stack -> !stack.isEmpty())
            .collect(Collectors.toCollection(ArrayList::new));
        int experience = (int) (experience(player.experienceLevel, player.experience) * experienceKept);
        if (items.isEmpty() && experience == 0) return;
        World world = player.world;
        BlockPos pos = place(world, new BlockPos(player));
        if (pos == null) {
            Sum.LOGGER.info("[graves] no room for a grave for {} at {}; the items were dropped", player.getName(), player.getPosition());
            return;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof TileEntityGrave)) {
            world.setBlockToAir(pos);
            return;
        }
        ((TileEntityGrave) tile).fill(player, items, experience, System.currentTimeMillis() + protectedSeconds * 1000L);
        event.getDrops().clear();
        BURIED.add(player.getUniqueID());
        Sum.LOGGER.info("[graves] {} left a grave at {} in dimension {}", player.getName(), pos, player.dimension);
        JailService.send(player, TextFormatting.YELLOW, "Your things are in a grave at " + pos.getX() + " " + pos.getY() + " "
            + pos.getZ() + (player.dimension == 0 ? "" : " in dimension " + player.dimension) + "." + (protectedSeconds == 0 ? ""
            : " Only you can open it for " + JailService.formatDuration(protectedSeconds * 1000L) + "."));
    }

    @SubscribeEvent
    public void onExperience(LivingExperienceDropEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer && BURIED.remove(event.getEntityLiving().getUniqueID())) {
            event.setCanceled(true);
        }
    }

    /** Puts a grave as close as it can without replacing anything that matters. */
    @Nullable
    private static BlockPos place(World world, BlockPos died) {
        // Whoever fell out of the world needs it somewhere they can get to.
        BlockPos from = died.getY() < 1 ? new BlockPos(died.getX(), 64, died.getZ())
            : new BlockPos(died.getX(), Math.min(died.getY(), world.getHeight() - 1), died.getZ());
        BlockPos best = null;
        for (BlockPos pos : BlockPos.getAllInBox(from.add(-SEARCH, -SEARCH, -SEARCH), from.add(SEARCH, SEARCH, SEARCH))) {
            if (pos.getY() < 1 || pos.getY() >= world.getHeight() || !world.isBlockLoaded(pos)) continue;
            if (best != null && pos.distanceSq(from) >= best.distanceSq(from)) continue;
            IBlockState state = world.getBlockState(pos);
            if (state.getBlock().isReplaceable(world, pos) && !state.getBlock().hasTileEntity(state)) best = pos;
        }
        return best != null && world.setBlockState(best, SumTab.grave.getDefaultState()) ? best : null;
    }

    /** All the experience it took to get to a level, and a share of the way to the next. */
    static int experience(int level, float progress) {
        double total = level <= 16 ? level * level + 6.0 * level
            : level <= 31 ? 2.5 * level * level - 40.5 * level + 360 : 4.5 * level * level - 162.5 * level + 2220;
        int next = level >= 30 ? 112 + (level - 30) * 9 : level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
        return (int) Math.min(Integer.MAX_VALUE, total + next * progress);
    }
}
