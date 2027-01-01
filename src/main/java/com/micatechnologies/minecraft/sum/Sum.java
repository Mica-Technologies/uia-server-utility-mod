package com.micatechnologies.minecraft.sum;

import com.micatechnologies.minecraft.sum.afk.AfkTracker;
import com.micatechnologies.minecraft.sum.atm.SumGuiHandler;
import com.micatechnologies.minecraft.sum.atm.SumNetwork;
import com.micatechnologies.minecraft.sum.bank.TileEntityVaultDoor;
import com.micatechnologies.minecraft.sum.beaches.BeachesHandler;
import com.micatechnologies.minecraft.sum.border.BorderHandler;
import com.micatechnologies.minecraft.sum.dropper.TileEntityAutoDropper;
import com.micatechnologies.minecraft.sum.command.CommandBalance;
import com.micatechnologies.minecraft.sum.command.CommandLightning;
import com.micatechnologies.minecraft.sum.command.CommandPay;
import com.micatechnologies.minecraft.sum.command.CommandSum;
import com.micatechnologies.minecraft.sum.economy.BillsLootInjector;
import com.micatechnologies.minecraft.sum.economy.CapabilitySumMoney;
import com.micatechnologies.minecraft.sum.economy.SumMoneyEvents;
import com.micatechnologies.minecraft.sum.economy.TileEntityBillChanger;
import com.micatechnologies.minecraft.sum.economy.TileEntityBillsDisplay;
import com.micatechnologies.minecraft.sum.jail.CommandDelJail;
import com.micatechnologies.minecraft.sum.jail.CommandJail;
import com.micatechnologies.minecraft.sum.jail.CommandJails;
import com.micatechnologies.minecraft.sum.jail.CommandSetJail;
import com.micatechnologies.minecraft.sum.jail.CommandUnjail;
import com.micatechnologies.minecraft.sum.jail.JailEventHandler;
import com.micatechnologies.minecraft.sum.loyalty.LoyaltyHandler;
import com.micatechnologies.minecraft.sum.mailbox.TileEntityMailbox;
import com.micatechnologies.minecraft.sum.plots.PlotsProtectionHandler;
import com.micatechnologies.minecraft.sum.pocket.CapabilityPocket;
import com.micatechnologies.minecraft.sum.pocket.PocketEvents;
import com.micatechnologies.minecraft.sum.roadrunner.RoadRunnerHandler;
import com.micatechnologies.minecraft.sum.sleep.SleepVoteHandler;
import com.micatechnologies.minecraft.sum.roamer.EntityAIRoamerFireEvacuate;
import com.micatechnologies.minecraft.sum.roamer.EntityAIRoamerStormShelter;
import com.micatechnologies.minecraft.sum.roamer.EntityRoamer;
import com.micatechnologies.minecraft.sum.roamer.RoamerExitCache;
import com.micatechnologies.minecraft.sum.roamer.RoamerShelterCache;
import com.micatechnologies.minecraft.sum.roamer.TileEntityStormShelterSign;
import com.micatechnologies.minecraft.sum.shop.TileEntityServerShop;
import com.micatechnologies.minecraft.sum.shop.TileEntityShop;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;
import net.minecraftforge.fml.common.registry.GameRegistry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

// OneConfig is deliberately a SOFT dependency ("after", not "required-after"). It is a
// client-only mod, so a dedicated server never has it and a hard requirement would abort
// server startup with MissingModsException. Nothing on the server touches it: SumOneConfig
// is constructed only by SumClientProxy. On clients it is still guaranteed present, because
// SUM embeds OneConfig's stage0 bootstrap and cascades it via SumOneConfigTweaker — so the
// hard requirement bought us nothing there either, while breaking servers outright.
// FTB Utilities and WorldEdit go first because both have a say in permissions that SUM's groups
// take precedence over.
// LDIC is soft too and client-only: SUM loads after it when it is there, so LDIC's HUD layout and
// API are set up first, and runs the same without it (servers, clients without LDIC).
@Mod(modid = SumConstants.MOD_NAMESPACE, version = SumConstants.MOD_VERSION, name = SumConstants.MOD_NAME,
     acceptedMinecraftVersions = "[1.12.2]",
     dependencies = "after:oneconfig;after:csm;after:ldic;after:ftbutilities;after:worldedit")
public class Sum {

    public static final Logger LOGGER = LogManager.getLogger(SumConstants.MOD_NAMESPACE);

    @SidedProxy(clientSide = "com.micatechnologies.minecraft.sum.SumClientProxy",
                serverSide = "com.micatechnologies.minecraft.sum.SumCommonProxy")
    public static SumProxy proxy;

    @Mod.Instance(SumConstants.MOD_NAMESPACE)
    public static Sum instance;

    private static int entityId = 0;

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        SumConfig.init(event.getSuggestedConfigurationFile());
        CapabilitySumMoney.register();
        CapabilityPocket.register();
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new RoadRunnerHandler());
        MinecraftForge.EVENT_BUS.register(new SumMoneyEvents());
        MinecraftForge.EVENT_BUS.register(new PocketEvents());
        MinecraftForge.EVENT_BUS.register(new BillsLootInjector());
        MinecraftForge.EVENT_BUS.register(new SleepVoteHandler());
        MinecraftForge.EVENT_BUS.register(new PlotsProtectionHandler());
        MinecraftForge.EVENT_BUS.register(new BeachesHandler());
        MinecraftForge.EVENT_BUS.register(new LoyaltyHandler());
        MinecraftForge.EVENT_BUS.register(new BorderHandler());
        MinecraftForge.EVENT_BUS.register(new AfkTracker());
        MinecraftForge.EVENT_BUS.register(new JailEventHandler());
        com.micatechnologies.minecraft.sum.permissions.Permissions.preInit();
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.permissions.Permissions());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.permissions.ProtectionHandler());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.essentials.EssentialsEvents());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.essentials.ChatEvents());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.essentials.AdminEvents());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.nbtedit.NbtEdit());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.essentials.WalletEvents());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.essentials.Signs());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.graves.Graves());
        com.micatechnologies.minecraft.sum.worlds.Worlds.preInit();
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.worlds.Worlds());
        MinecraftForge.EVENT_BUS.register(new com.micatechnologies.minecraft.sum.celebrate.CelebrationService());
        MinecraftForge.EVENT_BUS.register(
            new com.micatechnologies.minecraft.sum.huds.snapshot.PlayerStatusTracker());
        MinecraftForge.EVENT_BUS.register(
            new com.micatechnologies.minecraft.sum.serverconfig.ServerConfigBridge());
        MinecraftForge.EVENT_BUS.register(
            new com.micatechnologies.minecraft.sum.omceapi.service.OmceEconomyEvents());
        MinecraftForge.EVENT_BUS.register(
            new com.micatechnologies.minecraft.sum.economy.apiimpl.EscrowEvents());
        proxy.preInit(event);
        SumTab.initTabElements();
        SumNetwork.init();
        GameRegistry.registerTileEntity(TileEntityVaultDoor.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "vault_door"));
        GameRegistry.registerTileEntity(TileEntityShop.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "shop"));
        GameRegistry.registerTileEntity(TileEntityServerShop.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "server_shop"));
        GameRegistry.registerTileEntity(TileEntityBillChanger.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "bill_changer"));
        GameRegistry.registerTileEntity(TileEntityBillsDisplay.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "bills_display"));
        GameRegistry.registerTileEntity(TileEntityStormShelterSign.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "storm_shelter_sign"));
        GameRegistry.registerTileEntity(TileEntityMailbox.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "mailbox"));
        GameRegistry.registerTileEntity(TileEntityAutoDropper.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "auto_dropper"));
        GameRegistry.registerTileEntity(
            com.micatechnologies.minecraft.sum.phone.TileEntityDeskPhone.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "desk_phone"));
        GameRegistry.registerTileEntity(
            com.micatechnologies.minecraft.sum.picture.TileEntityPictureFrame.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "picture_frame"));
        GameRegistry.registerTileEntity(com.micatechnologies.minecraft.sum.graves.TileEntityGrave.class,
            new ResourceLocation(SumConstants.MOD_NAMESPACE, "grave"));
        LOGGER.info("I am " + SumConstants.MOD_NAME + " at version " + SumConstants.MOD_VERSION);
    }

    @SubscribeEvent
    public void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        event.getRegistry().register(
            EntityEntryBuilder.create()
                .entity(EntityRoamer.class)
                .id(new ResourceLocation(SumConstants.MOD_NAMESPACE, "roamer"), entityId++)
                .name("roamer")
                .tracker(80, 3, true)
                .build()
        );
    }

    @SubscribeEvent
    public void registerItems(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(SumRegistry.getItems().toArray(new Item[0]));
    }

    @SubscribeEvent
    public void registerBlocks(RegistryEvent.Register<Block> event) {
        event.getRegistry().registerAll(SumRegistry.getBlocks().toArray(new Block[0]));
    }

    /**
     * Intentionally empty. SUM's recipes are JSON under {@code assets/sum/recipes/}, which Forge
     * loads on its own — this hook only exists for recipes that can't be expressed that way.
     */
    @SubscribeEvent
    public void registerRecipes(RegistryEvent.Register<IRecipe> event) {
    }

    @EventHandler
    public void init(FMLInitializationEvent event) {
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new SumGuiHandler());
        proxy.init(event);
    }

    @EventHandler
    public void postInit(FMLPostInitializationEvent event) {
    }

    @EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        com.micatechnologies.minecraft.sum.worlds.Worlds.start(event.getServer());
        event.registerServerCommand(new CommandSum());
        event.registerServerCommand(new CommandBalance());
        event.registerServerCommand(new CommandPay());
        event.registerServerCommand(new CommandLightning());
        event.registerServerCommand(new CommandJail());
        event.registerServerCommand(new CommandUnjail());
        event.registerServerCommand(new CommandSetJail());
        event.registerServerCommand(new CommandDelJail());
        event.registerServerCommand(new CommandJails());
        // Started here rather than in preInit because it needs the live MinecraftServer: the
        // dedicated-vs-integrated check, the world save that holds the rollback counter, and the
        // player list all come from it.
        com.micatechnologies.minecraft.sum.economy.EconomyBridge.setRemoteService(
            com.micatechnologies.minecraft.sum.omceapi.service.OmceEconomyService
                .startIfEnabled(event.getServer()));
        // After the backend is chosen, so the first mod to acquire a handle sees the real economy
        // rather than "unavailable". See docs/SUM_ECONOMY_API.md.
        com.micatechnologies.minecraft.sum.economy.apiimpl.EconomyApiRegistry.install();
    }

    /** After every mod's FMLServerStartingEvent, so the everyday commands can see who else has them. */
    @EventHandler
    public void serverStarted(net.minecraftforge.fml.common.event.FMLServerStartedEvent event) {
        com.micatechnologies.minecraft.sum.permissions.Permissions.start(
            net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance());
        com.micatechnologies.minecraft.sum.essentials.EssentialsCommands.start(
            net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance());
    }

    /**
     * Drops the roamer subsystem's in-memory world state when the server stops.
     *
     * <p>These caches are plain statics holding {@link net.minecraft.util.math.BlockPos} values
     * with no world attached, so carrying them across a server lifetime is wrong: on a client,
     * leaving one singleplayer world and opening another would hand the second world the first
     * world's shelters, exits and claims. Their javadoc has always said "cleared on world unload";
     * nothing actually called them until now.
     *
     * <p>{@code FMLServerStoppedEvent} rather than {@code WorldEvent.Unload} on purpose — the
     * caches are not keyed by dimension, so unloading the Nether must not wipe the overworld's
     * entries.
     */
    @EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        com.micatechnologies.minecraft.sum.celebrate.CelebrationService.clear();
        com.micatechnologies.minecraft.sum.essentials.EssentialsCommands.clear();
        com.micatechnologies.minecraft.sum.permissions.Permissions.clear();
        com.micatechnologies.minecraft.sum.worlds.Worlds.stop();
        // Close the economy API before tearing the backend down, so an integrating mod cannot be
        // handed a handle onto a half-stopped economy during shutdown.
        com.micatechnologies.minecraft.sum.economy.apiimpl.EconomyApiRegistry.uninstall();
        // Stop the economy client first: it holds background threads and an in-memory balance
        // cache tied to this server instance, and a single-player client that opens a second
        // world must not inherit either.
        com.micatechnologies.minecraft.sum.omceapi.service.OmceEconomyService remote =
            com.micatechnologies.minecraft.sum.economy.EconomyBridge.getRemoteService();
        if (remote != null) {
            remote.stop();
        }
        com.micatechnologies.minecraft.sum.economy.EconomyBridge.clearRemoteService();
        EntityAIRoamerFireEvacuate.clearClaims();
        EntityAIRoamerStormShelter.clearClaims();
        RoamerExitCache.clear();
        RoamerShelterCache.clear();
        com.micatechnologies.minecraft.sum.roamer.RoamerSearchBudget.clear();
        com.micatechnologies.minecraft.sum.jail.JailAlarms.clear();
    }
}
