package com.micatechnologies.minecraft.sum.permissions;

import com.micatechnologies.minecraft.sum.essentials.Signs;
import com.micatechnologies.minecraft.sum.graves.BlockGrave;
import com.micatechnologies.minecraft.sum.plots.SumPlot;
import com.micatechnologies.minecraft.sum.plots.SumPlotsWorldSavedData;
import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemHangingEntity;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.fml.common.eventhandler.Event.Result;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Who may change the world. Everything is allowed until a group is refused one of these, where
 * {@code <id>} is a block, item or entity such as {@code minecraft.chest}:
 * <ul>
 *   <li>{@code sum.protect.break.<id>}, {@code sum.protect.place.<id>}: blocks, buckets, and things
 *       that hang or stand, such as item frames and armor stands</li>
 *   <li>{@code sum.protect.interact.<id>}: right-clicking a block or entity</li>
 *   <li>{@code sum.protect.use.<id>}: using an item</li>
 *   <li>{@code sum.protect.trample}, {@code sum.protect.pvp}</li>
 *   <li>{@code sum.protect.explosion}: explosions breaking blocks. Those nobody set off, such as a
 *       creeper's, go by the {@code everyone} group</li>
 * </ul>
 * Inside a plot that is theirs, or where they are trusted, players are never refused.
 */
public class ProtectionHandler {

    private static final String ROOT = "sum.protect.";

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBreak(BlockEvent.BreakEvent event) {
        if (refused(event.getPlayer(), event.getPos(), "break", event.getState().getBlock().getRegistryName())) {
            event.setCanceled(true);
            tell(event.getPlayer(), "You can't break that here.");
        }
    }

    /** Also posted for everything else an item does to blocks: fire, seeds, hoes, bone meal. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onPlace(BlockEvent.PlaceEvent event) {
        if (refused(event.getPlayer(), event.getPos(), "place", event.getPlacedBlock().getBlock().getRegistryName())) {
            event.setCanceled(true);
            refuseItem(event.getPlayer(), "You can't build here.");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBucket(FillBucketEvent event) {
        if (event.getTarget() == null || event.getTarget().getBlockPos() == null) return;
        ItemStack bucket = event.getEmptyBucket();
        String kind = bucket.getItem() == Items.BUCKET ? "break" : "place";
        if (refused(event.getEntityPlayer(), event.getTarget().getBlockPos(), kind, bucket.getItem().getRegistryName())) {
            event.setCanceled(true);
            refuseItem(event.getEntityPlayer(), "You can't build here.");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBlock(PlayerInteractEvent.RightClickBlock event) {
        EntityPlayer player = event.getEntityPlayer();
        BlockPos pos = event.getPos();
        // A grave knows whose it is, and a command sign runs what the clicker may run anyway.
        if (event.getWorld().getBlockState(pos).getBlock() instanceof BlockGrave || Signs.isCommandSign(event.getWorld(), pos)) return;
        if (refused(player, pos, "interact", event.getWorld().getBlockState(pos).getBlock().getRegistryName())) {
            event.setUseBlock(Result.DENY);
            tell(player, "You can't use that.");
            // The client has already opened it on its side. Vanilla sends this block again, but not
            // the other half of a door.
            resend(player, pos.up());
            resend(player, pos.down());
        }
        if (!event.getItemStack().isEmpty() && (refused(player, pos, "use", event.getItemStack().getItem().getRegistryName())
            || placesEntity(event.getItemStack().getItem()) && refused(player, pos.offset(event.getFace() == null
                ? net.minecraft.util.EnumFacing.UP : event.getFace()), "place", event.getItemStack().getItem().getRegistryName()))) {
            event.setUseItem(Result.DENY);
            refuseItem(player, "You can't use that here.");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onItem(PlayerInteractEvent.RightClickItem event) {
        if (refused(event.getEntityPlayer(), event.getPos(), "use", event.getItemStack().getItem().getRegistryName())) {
            event.setCanceled(true);
            refuseItem(event.getEntityPlayer(), "You can't use that here.");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onEntity(PlayerInteractEvent.EntityInteract event) {
        if (mayNotTouch(event.getEntityPlayer(), event.getTarget())) event.setCanceled(true);
    }

    /** Armor stands answer to this one, which comes first. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onEntityAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (mayNotTouch(event.getEntityPlayer(), event.getTarget())) event.setCanceled(true);
    }

    private static boolean mayNotTouch(EntityPlayer player, Entity target) {
        // Turning a framed item or dressing an armor stand is building, not looking.
        boolean refused = refused(player, target.getPosition(), isFurniture(target) ? "place" : "interact", id(target));
        if (refused) tell(player, "You can't use that.");
        return refused;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAttack(AttackEntityEvent event) {
        Entity target = event.getTarget();
        if (target instanceof EntityPlayer
            ? refused(event.getEntityPlayer(), null, "pvp", null)
            : isFurniture(target) && refused(event.getEntityPlayer(), target.getPosition(), "break", id(target))) {
            event.setCanceled(true);
            tell(event.getEntityPlayer(), "You can't hit that.");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onShot(ProjectileImpactEvent event) {
        Entity target = event.getRayTraceResult().entityHit;
        Entity shooter = event instanceof ProjectileImpactEvent.Arrow
            ? ((ProjectileImpactEvent.Arrow) event).getArrow().shootingEntity
            : event instanceof ProjectileImpactEvent.Throwable
                ? ((ProjectileImpactEvent.Throwable) event).getThrowable().getThrower()
                : event instanceof ProjectileImpactEvent.Fireball
                    ? ((ProjectileImpactEvent.Fireball) event).getFireball().shootingEntity : null;
        if (target == null || !(shooter instanceof EntityPlayer) || shooter == target) return;
        EntityPlayer player = (EntityPlayer) shooter;
        if (target instanceof EntityPlayer ? refused(player, null, "pvp", null)
            : isFurniture(target) && refused(player, target.getPosition(), "break", id(target))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (event.getEntity() instanceof EntityPlayer
            && refused((EntityPlayer) event.getEntity(), event.getPos(), "trample", null)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getWorld().isRemote) return;
        Entity by = event.getExplosion().getExplosivePlacedBy();
        boolean allowed = by instanceof EntityPlayer ? Permissions.mayInWorld((EntityPlayer) by, ROOT + "explosion")
            : Permissions.worldAllows(ROOT + "explosion");
        if (allowed) return;
        // People and animals still get hurt; only what is built stays.
        event.getAffectedBlocks().clear();
        event.getAffectedEntities().removeIf(ProtectionHandler::isFurniture);
    }

    // --- Shared ---

    private static boolean refused(@Nullable EntityPlayer player, @Nullable BlockPos pos, String kind,
                                   @Nullable ResourceLocation id) {
        if (player == null || player.world.isRemote) return false;
        String node = ROOT + kind + (id == null ? "" : "." + id.getNamespace() + "." + id.getPath());
        return !Permissions.mayInWorld(player, node) && !(pos != null && ownsPlotAt(player, pos));
    }

    /** For changing something without placing it: building rights and plots, as for a block placed there. */
    public static boolean mayBuild(EntityPlayer player, BlockPos pos, Block block) {
        if (refused(player, pos, "place", block.getRegistryName())) return false;
        for (SumPlot plot : SumPlotsWorldSavedData.get(player.world).getPlotsContaining(pos)) {
            if (!plot.canBuild(player) && !player.canUseCommand(2, "sum.plots.bypass")) return false;
        }
        return true;
    }

    private static boolean ownsPlotAt(EntityPlayer player, BlockPos pos) {
        World world = player.world;
        boolean owns = false;
        for (SumPlot plot : SumPlotsWorldSavedData.get(world).getPlotsContaining(pos)) {
            if (plot.getOwnerUuid() == null) continue;
            if (!plot.canBuild(player)) return false;
            owns = true;
        }
        return owns;
    }

    private static boolean isFurniture(Entity entity) {
        return entity instanceof EntityHanging || entity instanceof EntityArmorStand;
    }

    private static boolean placesEntity(Item item) {
        return item instanceof ItemHangingEntity || item == Items.ARMOR_STAND || item == Items.END_CRYSTAL
            || item instanceof ItemMonsterPlacer;
    }

    private static ResourceLocation id(Entity entity) {
        ResourceLocation id = net.minecraft.entity.EntityList.getKey(entity);
        return id == null ? new ResourceLocation("unknown") : id;
    }

    /** The client already took one from the stack, so it needs the real count. */
    private static void refuseItem(EntityPlayer player, String text) {
        tell(player, text);
        if (player instanceof EntityPlayerMP) ((EntityPlayerMP) player).sendContainerToPlayer(player.inventoryContainer);
    }

    private static void resend(EntityPlayer player, BlockPos pos) {
        if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).connection != null) {
            ((EntityPlayerMP) player).connection.sendPacket(new SPacketBlockChange(player.world, pos));
        }
    }

    private static void tell(EntityPlayer player, String text) {
        player.sendStatusMessage(new TextComponentString(TextFormatting.RED + text), true);
    }
}
