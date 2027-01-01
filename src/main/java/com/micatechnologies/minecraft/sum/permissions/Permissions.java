package com.micatechnologies.minecraft.sum.permissions;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.essentials.EssentialsConfig;
import com.micatechnologies.minecraft.sum.permissions.PermissionStore.Answer;
import com.mojang.authlib.GameProfile;
import java.io.File;
import java.io.IOException;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.ICommand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.server.permission.PermissionAPI;

/**
 * Who may do what. Answers for commands (through {@link
 * com.micatechnologies.minecraft.sum.mixin.MixinEntityPlayerMP}), Forge's {@link PermissionAPI} and
 * WorldEdit. Where the store has no entry, whatever would have happened without SUM happens.
 */
public final class Permissions {

    private static final String CATEGORY = "permissions";
    private static final String OWN_PACKAGE = "com.micatechnologies.minecraft.sum.";

    private static boolean enabled = true;
    /** Null while no server runs, or when groups are off or left to ForgeEssentials. */
    @Nullable
    private static volatile PermissionStore store;
    /** True when the file is there but cannot be read: only operators may build until it is fixed. */
    private static volatile boolean locked;
    private static MinecraftServer server;
    private static File file;

    public static void load(Configuration config) {
        config.setCategoryComment(CATEGORY, "Groups of players, what each may do, and who may build. Managed in game "
            + "with /perm and kept with the world in sum/permissions.json. SUM leaves all of this to "
            + "ForgeEssentials while that is installed.");
        enabled = config.getBoolean("enabled", CATEGORY, true,
            "Use SUM's groups and permissions. With no groups set up, nothing changes for anyone.");
    }

    private static boolean isOff() { return !enabled || Loader.isModLoaded("forgeessentials"); }

    /** Forge only takes a permission handler this early. */
    public static void preInit() {
        if (!isOff()) PermissionAPI.setPermissionHandler(new SumPermissionHandler(PermissionAPI.getPermissionHandler()));
    }

    public static void start(MinecraftServer started) {
        if (isOff()) {
            if (enabled) Sum.LOGGER.info("[permissions] ForgeEssentials is installed, so SUM leaves groups, permissions "
                + "and building rights to it.");
            return;
        }
        server = started;
        file = new File(DimensionManager.getCurrentSaveRootDirectory(), "sum/permissions.json");
        reload();
        CommandHandler commands = (CommandHandler) server.getCommandManager();
        ICommand other = commands.getCommands().get("perm");
        if (other != null) {
            Sum.LOGGER.warn("[permissions] taking /perm over from {}", other.getClass().getName());
        }
        commands.registerCommand(new CommandPerm());
        if (!(PermissionAPI.getPermissionHandler() instanceof SumPermissionHandler)) {
            Sum.LOGGER.warn("[permissions] {} answers other mods' permission questions instead of SUM, so SUM's groups "
                + "count only for commands, building and WorldEdit.", PermissionAPI.getPermissionHandler().getClass().getName());
        }
        WorldEditLink.install();
    }

    /** Reads the file again, or brings ForgeEssentials' groups over if there is none yet. False if it is broken. */
    static boolean reload() {
        try {
            if (file.isFile()) {
                store = PermissionStore.read(file);
            } else {
                PermissionStore fresh = new PermissionStore();
                File old = new File(DimensionManager.getCurrentSaveRootDirectory(), "FEData/permissions.json");
                if (old.isFile() && EssentialsConfig.isImportForgeEssentials()) {
                    ForgeEssentialsGroups.read(old, fresh, server);
                    fresh.write(file);
                }
                store = fresh;
            }
            locked = false;
        } catch (IOException | RuntimeException e) {
            // An earlier good copy, if there is one, stays in use.
            if (store == null) {
                store = new PermissionStore();
                locked = true;
            }
            Sum.LOGGER.error("[permissions] can't read the permissions: {}. {} Fix the file and run /perm reload.",
                e.getMessage(), locked ? "Only operators can build until then." : "The ones already loaded stay in use.");
            return false;
        }
        return true;
    }

    public static void clear() {
        store = null;
        locked = false;
        server = null;
        file = null;
    }

    static boolean isLocked() { return locked; }

    @Nullable
    static PermissionStore store() { return store; }

    static void save() throws IOException {
        if (locked) throw new IOException("the permissions file can't be read; fix it and run /perm reload first");
        store.write(file);
    }

    static boolean isOp(GameProfile profile) {
        return server != null && server.getPlayerList().canSendCommands(profile);
    }

    // --- Answers ---

    /** What the store says, or null if it has nothing to say. */
    @Nullable
    static Answer ask(@Nullable UUID id, boolean op, String node) {
        PermissionStore current = store;
        return current == null || id == null ? null : current.resolve(id, op, node);
    }

    @Nullable
    static Boolean check(GameProfile profile, String node) {
        Answer answer = ask(profile.getId(), isOp(profile), node);
        return answer == null ? null : answer.allowed;
    }

    /**
     * For {@code canUseCommand}, which is asked both with command names ({@code give}) and, mostly by
     * SUM itself, with permissions ({@code sum.jail}).
     */
    @Nullable
    public static Boolean checkCommand(EntityPlayerMP player, String name) {
        if (store == null) return null;
        return check(player.getGameProfile(), name.isEmpty() ? "*" : name.indexOf('.') > 0 ? name : "command." + name);
    }

    /** Whether an entry allows or refuses this, or {@code fallback} if there is none. */
    public static boolean allows(EntityPlayer player, String node, boolean fallback) {
        Boolean answer = check(player.getGameProfile(), node);
        return answer == null ? fallback : answer;
    }

    /** What goes before this player's name in chat: that of their most important group that has one. */
    public static String prefix(EntityPlayer player) { return decoration(player, true); }

    public static String suffix(EntityPlayer player) { return decoration(player, false); }

    private static String decoration(EntityPlayer player, boolean prefix) {
        PermissionStore current = store;
        if (current == null) return "";
        for (String name : current.groupsOf(player.getUniqueID(), isOp(player.getGameProfile()))) {
            PermissionStore.Group group = current.group(name);
            String text = group == null ? "" : prefix ? group.prefix : group.suffix;
            if (!text.isEmpty()) return text;
        }
        return "";
    }

    /** Whether a player may do something in the world. Allowed unless an entry says no. */
    static boolean mayInWorld(EntityPlayer player, String node) {
        // Machines act through fake players. Who may build a machine is the question, not what it does.
        if (store == null || player instanceof FakePlayer) return true;
        if (locked) return isOp(player.getGameProfile());
        Boolean answer = check(player.getGameProfile(), node);
        return answer == null || answer;
    }

    /** For what no player started, such as a creeper exploding: the {@code everyone} group decides. */
    static boolean worldAllows(String node) {
        PermissionStore current = store;
        if (current == null) return true;
        if (locked) return false;
        PermissionStore.Group everyone = current.group(PermissionStore.EVERYONE);
        String entry = PermissionStore.match(everyone.nodes, node);
        return entry == null || everyone.nodes.get(entry);
    }

    /** Many commands open to all never ask {@code canUseCommand}, so a refusal has to be made here. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onCommand(CommandEvent event) {
        if (store == null || !(event.getSender() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getSender();
        ICommand command = event.getCommand();
        if (command instanceof CommandPerm) return;
        Answer answer = ask(player.getUniqueID(), isOp(player.getGameProfile()), "command." + command.getName());
        if (answer == null || answer.allowed) return;
        // SUM's own commands decide for themselves who may use which part, so "nothing but what is
        // listed" does not cover them. Naming one does.
        if ("*".equals(answer.entry) && command.getClass().getName().startsWith(OWN_PACKAGE)) return;
        event.setCanceled(true);
        TextComponentTranslation text = new TextComponentTranslation("commands.generic.permission");
        text.getStyle().setColor(TextFormatting.RED);
        player.sendMessage(text);
    }
}
