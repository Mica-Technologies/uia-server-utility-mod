package com.micatechnologies.minecraft.sum.command;

import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.SumConfig;
import com.micatechnologies.minecraft.sum.bank.BlockVaultDoor;
import com.micatechnologies.minecraft.sum.bank.TileEntityVaultDoor;
import com.micatechnologies.minecraft.sum.beaches.BeachesHandler;
import com.micatechnologies.minecraft.sum.celebrate.CelebrationService;
import com.micatechnologies.minecraft.sum.celebrate.Holiday;
import com.micatechnologies.minecraft.sum.celebrate.Holidays;
import com.micatechnologies.minecraft.sum.api.EconomyScope;
import com.micatechnologies.minecraft.sum.api.EscrowTicket;
import com.micatechnologies.minecraft.sum.bank.BankService;
import com.micatechnologies.minecraft.sum.economy.EconomyBridge;
import com.micatechnologies.minecraft.sum.economy.WalletService;
import com.micatechnologies.minecraft.sum.economy.apiimpl.EconomyApiRegistry;
import com.micatechnologies.minecraft.sum.economy.apiimpl.EscrowService;
import com.micatechnologies.minecraft.sum.favorites.FavoriteKey;
import com.micatechnologies.minecraft.sum.favorites.FavoritesStore;
import com.micatechnologies.minecraft.sum.jobs.JobBoardSavedData;
import com.micatechnologies.minecraft.sum.jobs.JobListing;
import com.micatechnologies.minecraft.sum.jobs.JobStatus;
import com.micatechnologies.minecraft.sum.plots.ItemPlotWand;
import com.micatechnologies.minecraft.sum.plots.PlotStatus;
import com.micatechnologies.minecraft.sum.plots.SumPlot;
import com.micatechnologies.minecraft.sum.plots.SumPlotsWorldSavedData;
import com.micatechnologies.minecraft.sum.roamer.EntityRoamer;
import com.micatechnologies.minecraft.sum.roamer.RoamerRole;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;

public class CommandSum extends CommandBase {

    @Override
    public String getName() {
        return "sum";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/sum <help|reloadconfig|addroamerblock|rmroamerblock|roamer|favorites|econ|vault|migrate-economy|job|plots|sealevel|beaches|celebrate|world>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    /** Most subcommands stay op-only via {@link #getRequiredPermissionLevel}, but the
     *  {@code job} subcommand lets any player post a listing. We override
     *  {@code checkPermission} to short-circuit to true when args[0] == "job" and otherwise
     *  defer to the default level-2 check. */
    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return true;  // dispatcher allows entry; per-subcommand checks gate the rest
    }

    private static boolean requireOp(ICommandSender sender, String name) {
        if (sender.canUseCommand(2, name)) return true;
        sendMessage(sender, TextFormatting.RED, "You don't have permission for /sum " + name + ".");
        return false;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            sendMessage(sender, TextFormatting.RED, getUsage(sender));
            return;
        }

        String sub = args[0].toLowerCase();
        // Open subcommands (any player): help, job, plots, vault. plots dispatches per-action perms
        // below; vault checks ownership per action, and unlocking with a code is for everyone.
        boolean isOpenSub = "help".equals(sub) || "job".equals(sub) || "plots".equals(sub)
            || "vault".equals(sub) || "world".equals(sub);
        if (!isOpenSub && !requireOp(sender, sub)) {
            return;
        }
        switch (sub) {
            case "reloadconfig":
                handleReloadConfig(sender);
                break;
            case "addroamerblock":
                handleAddRoamerBlock(sender, args);
                break;
            case "rmroamerblock":
                handleRemoveRoamerBlock(sender, args);
                break;
            case "roamer":
                handleRoamer(sender, args);
                break;
            case "favorites":
                handleFavorites(sender, args);
                break;
            case "econ":
                handleEcon(server, sender, args);
                break;
            case "vault":
                handleVault(sender, args);
                break;
            case "migrate-economy":
                handleMigrateEconomy(server, sender, args);
                break;
            case "job":
                handleJob(sender, args);
                break;
            case "plots":
                handlePlots(sender, args);
                break;
            case "sealevel":
                handleSealevel(sender);
                break;
            case "beaches":
                handleBeaches(sender, args);
                break;
            case "celebrate":
                handleCelebrate(server, sender, args);
                break;
            case "world":
                com.micatechnologies.minecraft.sum.worlds.WorldCommand.run(server, sender, args);
                break;
            case "help":
                handleHelp(sender, args);
                break;
            default:
                sendMessage(sender, TextFormatting.RED, "Unknown subcommand. Usage: " + getUsage(sender));
                break;
        }
    }

    private void handleCelebrate(MinecraftServer server, ICommandSender sender, String[] args) {
        String what = args.length < 2 ? "" : args[1].toLowerCase(java.util.Locale.ROOT);
        if (what.equals("stop")) {
            sendMessage(sender, TextFormatting.GREEN, "Stopped " + CelebrationService.stopShows() + " firework show(s).");
            return;
        }
        if (what.equals("upcoming")) {
            java.util.List<String> lines = CelebrationService.upcoming(365);
            sendMessage(sender, TextFormatting.GOLD, lines.isEmpty() ? "No holidays are switched on."
                : "Holidays in the next year:");
            lines.forEach(line -> sendMessage(sender, TextFormatting.GRAY, line));
            return;
        }
        for (Holiday holiday : Holidays.BUILT_IN) {
            if (holiday.getId().equals(what)) {
                int launchers = CelebrationService.celebrateNow(server, holiday);
                sendMessage(sender, TextFormatting.GREEN, "Celebrating " + holiday.getName() + " with "
                    + launchers + " launcher(s).");
                return;
            }
        }
        sendMessage(sender, TextFormatting.RED, "Usage: /sum celebrate <holiday>|upcoming|stop");
    }

    private void handleReloadConfig(ICommandSender sender) {
        SumConfig.reloadConfig();
        sendMessage(sender, TextFormatting.GREEN, "SUM configuration reloaded.");
    }

    private void handleAddRoamerBlock(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum addroamerblock <block>");
            return;
        }
        String block = args[1];
        if (SumConfig.addRoamerWalkableBlock(block)) {
            sendMessage(sender, TextFormatting.GREEN, "Added '" + block + "' to roamer walkable blocks.");
        } else {
            sendMessage(sender, TextFormatting.YELLOW, "'" + block + "' is already a roamer walkable block.");
        }
    }

    private void handleRemoveRoamerBlock(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum rmroamerblock <block>");
            return;
        }
        String block = args[1];
        if (SumConfig.removeRoamerWalkableBlock(block)) {
            sendMessage(sender, TextFormatting.GREEN, "Removed '" + block + "' from roamer walkable blocks.");
        } else {
            sendMessage(sender, TextFormatting.YELLOW, "'" + block + "' is not a roamer walkable block.");
        }
    }

    // --- /sum favorites subcommands ---

    private void handleFavorites(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum favorites <list|clear|export|importfile|file>");
            return;
        }
        if (!FavoritesStore.isLoaded()) {
            sendMessage(sender, TextFormatting.YELLOW,
                "Favorites are stored client-side. Use the Toggle Favorite keybind in your creative inventory.");
            return;
        }
        switch (args[1].toLowerCase()) {
            case "list":
                handleFavoritesList(sender);
                break;
            case "clear":
                handleFavoritesClear(sender, args);
                break;
            case "export":
                handleFavoritesExport(sender);
                break;
            case "importfile":
                handleFavoritesImportFile(sender, args);
                break;
            case "file":
                handleFavoritesFile(sender);
                break;
            default:
                sendMessage(sender, TextFormatting.RED,
                    "Unknown favorites subcommand. Usage: /sum favorites <list|clear|export|importfile|file>");
                break;
        }
    }

    private void handleFavoritesList(ICommandSender sender) {
        List<FavoriteKey> all = FavoritesStore.snapshot();
        sendMessage(sender, TextFormatting.GOLD, "Favorites (" + all.size() + "):");
        if (all.isEmpty()) {
            sendMessage(sender, TextFormatting.GRAY, "  (none)");
            return;
        }
        for (int i = 0; i < all.size(); i++) {
            sendMessage(sender, TextFormatting.WHITE, "  " + (i + 1) + ". " + all.get(i).toString());
        }
    }

    private void handleFavoritesClear(ICommandSender sender, String[] args) {
        if (args.length < 3 || !"yes".equalsIgnoreCase(args[2])) {
            sendMessage(sender, TextFormatting.YELLOW,
                "This will wipe " + FavoritesStore.size()
                    + " favorites. Confirm with: /sum favorites clear yes");
            return;
        }
        int count = FavoritesStore.size();
        FavoritesStore.clear();
        FavoritesStore.save();
        sendMessage(sender, TextFormatting.GREEN, "Cleared " + count + " favorites.");
    }

    private void handleFavoritesExport(ICommandSender sender) {
        List<FavoriteKey> all = FavoritesStore.snapshot();
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < all.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append('"').append(all.get(i).toString()).append('"');
        }
        sb.append("]");
        File file = FavoritesStore.getStorageFile();
        sendMessage(sender, TextFormatting.GOLD,
            "Favorites JSON array (or read the file at " + (file != null ? file.getAbsolutePath() : "(unset)") + "):");
        sendMessage(sender, TextFormatting.WHITE, sb.toString());
    }

    private void handleFavoritesImportFile(ICommandSender sender, String[] args) {
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum favorites importfile <path>");
            return;
        }
        StringBuilder pathBuilder = new StringBuilder(args[2]);
        for (int i = 3; i < args.length; i++) {
            pathBuilder.append(' ').append(args[i]);
        }
        File source = new File(pathBuilder.toString());
        if (!source.isFile()) {
            sendMessage(sender, TextFormatting.RED, "File does not exist: " + source.getAbsolutePath());
            return;
        }
        File target = FavoritesStore.getStorageFile();
        if (target == null) {
            sendMessage(sender, TextFormatting.RED, "Favorites storage file is not configured.");
            return;
        }
        try {
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            FavoritesStore.load();
            sendMessage(sender, TextFormatting.GREEN,
                "Imported " + FavoritesStore.size() + " favorites from " + source.getName() + ".");
        } catch (IOException e) {
            sendMessage(sender, TextFormatting.RED, "Import failed: " + e.getMessage());
        }
    }

    private void handleFavoritesFile(ICommandSender sender) {
        File file = FavoritesStore.getStorageFile();
        sendMessage(sender, TextFormatting.GOLD,
            "Favorites file: " + (file != null ? file.getAbsolutePath() : "(not configured)"));
    }

    // --- /sum econ subcommands (EconomyInc smoke-test surface) ---

    private void handleEcon(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum econ <balance|add|set|api> [args...]");
            return;
        }
        // Before the wallet-availability guard on purpose: inspecting which mods are authorized,
        // and refunding money they are holding, is exactly what an operator needs when the
        // economy is misbehaving.
        if (args[1].equalsIgnoreCase("api")) {
            handleEconApi(sender, args);
            return;
        }
        if (!WalletService.isAvailable()) {
            sendMessage(sender, TextFormatting.YELLOW,
                "EconomyInc bridge unavailable (mod not loaded or reflection bind failed). "
                    + "See server log for details.");
            return;
        }
        switch (args[1].toLowerCase()) {
            case "balance":
                handleEconBalance(server, sender, args);
                break;
            case "add":
                handleEconAdd(server, sender, args);
                break;
            case "set":
                handleEconSet(server, sender, args);
                break;
            default:
                sendMessage(sender, TextFormatting.RED,
                    "Unknown econ subcommand. Usage: /sum econ <balance|add|set|api> [args...]");
                break;
        }
    }

    // --- /sum econ api — the public economy API's operator surface ---

    private void handleEconApi(ICommandSender sender, String[] args) {
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum econ api <mods|escrow|refund|reload> [args...]");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "mods":
                handleEconApiMods(sender);
                break;
            case "escrow":
                handleEconApiEscrow(sender, args);
                break;
            case "refund":
                handleEconApiRefund(sender, args);
                break;
            case "reload":
                SumConfig.reloadConfig();
                sendMessage(sender, TextFormatting.GREEN,
                    "Reloaded SUM's config. Economy authorization now allows "
                        + SumConfig.getEconomyIntegrationAllowedMods().size() + " mod(s).");
                break;
            default:
                sendMessage(sender, TextFormatting.RED,
                    "Unknown api subcommand. Usage: /sum econ api <mods|escrow|refund|reload>");
                break;
        }
    }

    /** Lists authorized mods, their scopes, and whether each has actually taken a handle. */
    private void handleEconApiMods(ICommandSender sender) {
        Map<String, Set<EconomyScope>> allowed = SumConfig.getEconomyIntegrationAllowedMods();
        if (allowed.isEmpty()) {
            sendMessage(sender, TextFormatting.YELLOW,
                "No mods are authorized to use SUM's economy. Add entries to "
                    + "economy_integration.allowedMods in SUM's config, then run "
                    + "/sum econ api reload.");
            return;
        }
        Set<String> acquired = EconomyApiRegistry.getAcquiredModIds();
        sendMessage(sender, TextFormatting.GREEN, allowed.size() + " authorized mod(s):");
        for (Map.Entry<String, Set<EconomyScope>> entry : allowed.entrySet()) {
            String modId = entry.getKey();
            boolean loaded = Loader.isModLoaded(modId);
            boolean connected = acquired.contains(modId);
            StringBuilder scopes = new StringBuilder();
            for (EconomyScope scope : entry.getValue()) {
                if (scopes.length() > 0) {
                    scopes.append(", ");
                }
                scopes.append(scope.getToken());
            }
            // The distinction matters when an integration "isn't working": not installed, or
            // installed but never asked for a handle, are different problems with different fixes.
            String state = !loaded ? "not installed"
                : connected ? "connected" : "installed, has not asked for access";
            sendMessage(sender, connected ? TextFormatting.GREEN : TextFormatting.YELLOW,
                "  " + modId + " [" + state + "] - " + scopes);
        }
    }

    /** Lists money currently held in escrow, optionally filtered to one mod. */
    private void handleEconApiEscrow(ICommandSender sender, String[] args) {
        String filter = args.length >= 4 ? args[3].toLowerCase(Locale.ROOT) : null;
        List<EscrowTicket> tickets = EscrowService.adminListAll();
        if (filter != null) {
            List<EscrowTicket> filtered = new ArrayList<>();
            for (EscrowTicket ticket : tickets) {
                if (ticket.getOwningModId().equals(filter)) {
                    filtered.add(ticket);
                }
            }
            tickets = filtered;
        }
        if (tickets.isEmpty()) {
            sendMessage(sender, TextFormatting.GREEN, filter == null
                ? "No money is being held in escrow."
                : "'" + filter + "' is holding no money in escrow.");
            return;
        }
        double total = 0.0;
        for (EscrowTicket ticket : tickets) {
            total += ticket.getAmount();
        }
        sendMessage(sender, TextFormatting.GREEN,
            tickets.size() + " hold(s), $" + formatMoney(total) + " total:");
        for (EscrowTicket ticket : tickets) {
            long ageMinutes = (System.currentTimeMillis() - ticket.getOpenedAtMillis()) / 60_000L;
            sendMessage(sender, TextFormatting.GRAY,
                "  " + ticket.getId() + "  $" + formatMoney(ticket.getAmount())
                    + "  " + ticket.getOwningModId() + "  " + ageMinutes + "m ago  "
                    + ticket.getReason());
        }
        sendMessage(sender, TextFormatting.GRAY,
            "Use /sum econ api refund <id> to return a hold to whoever put it up.");
    }

    /** Force-refunds one hold, for a ticket nothing is ever going to settle. */
    private void handleEconApiRefund(ICommandSender sender, String[] args) {
        if (args.length < 4) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum econ api refund <ticketId>");
            return;
        }
        UUID ticketId;
        try {
            ticketId = UUID.fromString(args[3]);
        } catch (IllegalArgumentException e) {
            sendMessage(sender, TextFormatting.RED,
                "'" + args[3] + "' is not a ticket id. Run /sum econ api escrow to list them.");
            return;
        }
        String problem = EscrowService.adminForceRefund(ticketId);
        if (problem != null) {
            sendMessage(sender, TextFormatting.RED, problem);
            return;
        }
        sendMessage(sender, TextFormatting.GREEN, "Refunded that hold to its owner.");
    }

    private void handleEconBalance(MinecraftServer server, ICommandSender sender, String[] args)
        throws CommandException {
        EntityPlayerMP target = (args.length >= 3)
            ? getPlayer(server, sender, args[2])
            : asPlayer(sender);
        if (target == null) {
            return;
        }
        double balance = EconomyBridge.getBalance(target);
        if (Double.isNaN(balance)) {
            sendMessage(sender, TextFormatting.YELLOW,
                target.getName() + " has no IMoney capability (offline or capability not attached).");
            return;
        }
        sendMessage(sender, TextFormatting.GREEN,
            target.getName() + "'s wallet: $" + formatMoney(WalletService.getTotal(target))
                + " (bank: $" + formatMoney(BankService.getBalance(target)) + ")");
    }

    private void handleEconAdd(MinecraftServer server, ICommandSender sender, String[] args)
        throws CommandException {
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum econ add <amount> [player] [--bank]");
            return;
        }
        boolean bank = hasBankFlag(args);
        double delta = parseMoneyArg(sender, args[2]);
        if (Double.isNaN(delta)) {
            return;
        }
        EntityPlayerMP target = targetOf(server, sender, args);
        if (target == null) {
            return;
        }
        if (adjustTargetBalance(target, delta, bank)) {
            sendMessage(sender, TextFormatting.GREEN,
                "Adjusted " + target.getName() + "'s " + label(bank) + " by $" + formatMoney(delta)
                    + " (now $" + formatMoney(readBalance(target, bank)) + ").");
        } else {
            sendMessage(sender, TextFormatting.RED, adjustFailureReason(bank));
        }
    }

    private void handleEconSet(MinecraftServer server, ICommandSender sender, String[] args)
        throws CommandException {
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum econ set <amount> [player]");
            return;
        }
        boolean bank = hasBankFlag(args);
        double amount = parseMoneyArg(sender, args[2]);
        if (Double.isNaN(amount) || amount < 0.0) {
            sendMessage(sender, TextFormatting.RED, "Amount must be a non-negative number.");
            return;
        }
        EntityPlayerMP target = targetOf(server, sender, args);
        if (target == null) {
            return;
        }
        double current = readBalance(target, bank);
        if (Double.isNaN(current)) {
            sendMessage(sender, TextFormatting.YELLOW,
                target.getName() + " has no " + label(bank) + " available.");
            return;
        }
        if (adjustTargetBalance(target, amount - current, bank)) {
            sendMessage(sender, TextFormatting.GREEN,
                "Set " + target.getName() + "'s " + label(bank) + " to $" + formatMoney(amount) + ".");
        } else {
            sendMessage(sender, TextFormatting.RED, adjustFailureReason(bank));
        }
    }

    /**
     * Admin balance commands act on the wallet by default and the bank account with {@code --bank}.
     *
     * <p>Two balances now exist, so "add $100" is ambiguous without saying which. The wallet is the
     * default because it is the one players spend.
     */
    private static boolean hasBankFlag(String[] args) {
        for (String arg : args) {
            if ("--bank".equalsIgnoreCase(arg)) {
                return true;
            }
        }
        return false;
    }

    /** Resolves the optional player argument, skipping the {@code --bank} flag if present. */
    @Nullable
    private EntityPlayerMP targetOf(MinecraftServer server, ICommandSender sender, String[] args)
        throws CommandException {
        for (int i = 3; i < args.length; i++) {
            if (!"--bank".equalsIgnoreCase(args[i])) {
                return getPlayer(server, sender, args[i]);
            }
        }
        return asPlayer(sender);
    }

    private static String label(boolean bank) {
        return bank ? "bank account" : "wallet";
    }

    private static double readBalance(EntityPlayerMP target, boolean bank) {
        return bank ? BankService.getBalance(target) : WalletService.getInvisibleBalance(target);
    }

    /**
     * Applies an administrative adjustment to whichever balance was named.
     *
     * <p>Wallet adjustments touch the invisible balance rather than the total, since handing a
     * player bills is a different operation. Bank adjustments are refused outright when a remote
     * service owns the account: that ledger is not ours to write to directly.
     */
    private static boolean adjustTargetBalance(EntityPlayerMP target, double delta, boolean bank) {
        if (bank) {
            return BankService.adminAdjust(target, delta, "Admin adjustment");
        }
        return delta >= 0.0
            ? WalletService.credit(target, delta)
            : EconomyBridge.adjustBalance(target, delta);
    }

    private static String adjustFailureReason(boolean bank) {
        return bank
            ? "Bank adjustment failed. A remote economy service owns this account, so its balance "
                + "must be changed on the service side."
            : "Wallet adjustment failed (no balance backend, or it would overdraft).";
    }

    @Nullable
    private EntityPlayerMP asPlayer(ICommandSender sender) {
        if (sender instanceof EntityPlayerMP) {
            return (EntityPlayerMP) sender;
        }
        sendMessage(sender, TextFormatting.RED, "This subcommand requires a player target when run from console.");
        return null;
    }

    private double parseMoneyArg(ICommandSender sender, String arg) {
        try {
            return Double.parseDouble(arg);
        } catch (NumberFormatException e) {
            sendMessage(sender, TextFormatting.RED, "'" + arg + "' is not a number.");
            return Double.NaN;
        }
    }

    private static String formatMoney(double amount) {
        return String.format(java.util.Locale.ROOT, "%.2f", amount);
    }

    // --- /sum vault subcommands ---

    private void handleVault(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum vault <unlock|setcode|info|disown> [args...]");
            return;
        }
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Vault commands must be run by a player.");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        switch (args[1].toLowerCase()) {
            case "unlock":
                handleVaultUnlock(player, args);
                break;
            case "setcode":
                handleVaultSetCode(player, args);
                break;
            case "info":
                handleVaultInfo(player);
                break;
            case "disown":
                handleVaultDisown(player);
                break;
            default:
                sendMessage(sender, TextFormatting.RED,
                    "Unknown vault subcommand. Usage: /sum vault <unlock|setcode|info|disown> [args...]");
                break;
        }
    }

    /** After a wrong code, how long the same player waits before the next try. */
    private static final long VAULT_GUESS_DELAY_MS = 2_000L;
    private final java.util.Map<UUID, Long> vaultGuessBlockedUntil = new java.util.HashMap<>();

    private void handleVaultUnlock(EntityPlayerMP player, String[] args) {
        if (args.length < 3) {
            sendMessage(player, TextFormatting.RED, "Usage: /sum vault unlock <code> [x y z]");
            return;
        }
        long now = System.currentTimeMillis();
        Long blockedUntil = vaultGuessBlockedUntil.get(player.getUniqueID());
        if (blockedUntil != null && now < blockedUntil) {
            sendMessage(player, TextFormatting.YELLOW, "Wait a moment before trying another code.");
            return;
        }
        BlockPos at = args.length >= 6 ? trailingPos(player, args) : null;
        TileEntityVaultDoor vault = at == null ? getTargetedVault(player) : getVaultAt(player, at);
        if (vault == null) {
            return;
        }
        if (!vault.hasPasscode()) {
            sendMessage(player, TextFormatting.YELLOW,
                "This vault has no passcode set. Right-click it to open.");
            return;
        }
        // A code may contain spaces; with coordinates given, they are the last three words.
        String code = at == null ? joinFromIndex(args, 2)
            : joinFromIndex(java.util.Arrays.copyOf(args, args.length - 3), 2);
        if (vault.checkPasscode(code)) {
            vaultGuessBlockedUntil.remove(player.getUniqueID());
            BlockVaultDoor.openDoor(vault.getWorld(), vault.getPos());
            sendMessage(player, TextFormatting.GREEN, "Vault unlocked.");
        } else {
            vaultGuessBlockedUntil.values().removeIf(until -> until < now);
            vaultGuessBlockedUntil.put(player.getUniqueID(), now + VAULT_GUESS_DELAY_MS);
            sendMessage(player, TextFormatting.RED, "Incorrect code.");
        }
    }

    private void handleVaultSetCode(EntityPlayerMP player, String[] args) {
        TileEntityVaultDoor vault = getTargetedVault(player);
        if (vault == null) {
            return;
        }
        if (!vault.isClaimed()) {
            sendMessage(player, TextFormatting.YELLOW,
                "This vault is not claimed yet. Right-click it to claim.");
            return;
        }
        if (!vault.isOwner(player)) {
            sendMessage(player, TextFormatting.RED,
                "Only the owner (" + vault.getOwnerName() + ") can change this vault's passcode.");
            return;
        }
        if (args.length < 3) {
            // Empty code = clear
            for (TileEntityVaultDoor door : BlockVaultDoor.opening(vault.getWorld(), vault.getPos())) {
                door.setPasscode("");
            }
            sendMessage(player, TextFormatting.GREEN,
                "Vault passcode cleared. Anyone with right-click can now open it.");
            return;
        }
        String code = joinFromIndex(args, 2);
        List<TileEntityVaultDoor> doors = BlockVaultDoor.opening(vault.getWorld(), vault.getPos());
        for (TileEntityVaultDoor door : doors) {
            door.setPasscode(code);
        }
        sendMessage(player, TextFormatting.GREEN, doors.size() > 1
            ? "Vault passcode set on all " + doors.size() + " doors of this opening."
            : "Vault passcode set.");
    }

    private void handleVaultInfo(EntityPlayerMP player) {
        TileEntityVaultDoor vault = getTargetedVault(player);
        if (vault == null) {
            return;
        }
        if (!vault.isClaimed()) {
            sendMessage(player, TextFormatting.GOLD, "Vault: unclaimed.");
            return;
        }
        sendMessage(player, TextFormatting.GOLD, "Vault owner: " + vault.getOwnerName());
        sendMessage(player, TextFormatting.GOLD,
            "Passcode: " + (vault.hasPasscode() ? "set" : "(none)"));
    }

    private void handleVaultDisown(EntityPlayerMP player) {
        TileEntityVaultDoor vault = getTargetedVault(player);
        if (vault == null) {
            return;
        }
        if (!vault.isClaimed()) {
            sendMessage(player, TextFormatting.YELLOW, "This vault is not claimed.");
            return;
        }
        if (!vault.isOwner(player) && !player.canUseCommand(2, "vault")) {
            sendMessage(player, TextFormatting.RED,
                "Only the owner (" + vault.getOwnerName() + ") can disown this vault.");
            return;
        }
        for (TileEntityVaultDoor door : BlockVaultDoor.opening(vault.getWorld(), vault.getPos())) {
            door.disown();
        }
        sendMessage(player, TextFormatting.GREEN,
            "Vault disowned. The next player to right-click claims it.");
    }

    /** Ray-trace from the player's eye for up to 5 blocks; return the targeted vault TE
     *  or null (with a chat error sent on miss). */
    @Nullable
    private TileEntityVaultDoor getTargetedVault(EntityPlayer player) {
        // Not Entity.rayTrace: that method only exists on the client.
        Vec3d eyes = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3d end = eyes.add(player.getLookVec().scale(5.0));
        RayTraceResult result = player.world.rayTraceBlocks(eyes, end, false, true, false);
        if (result == null || result.typeOfHit != RayTraceResult.Type.BLOCK) {
            sendMessage(player, TextFormatting.RED, "Look at a vault door first (within 5 blocks).");
            return null;
        }
        TileEntity te = player.world.getTileEntity(result.getBlockPos());
        if (!(te instanceof TileEntityVaultDoor)) {
            sendMessage(player, TextFormatting.RED, "That's not a vault door.");
            return null;
        }
        return (TileEntityVaultDoor) te;
    }

    /** The vault door at {@code pos} if it is within reach; otherwise says why not. */
    @Nullable
    private static TileEntityVaultDoor getVaultAt(EntityPlayerMP player, BlockPos pos) {
        if (!com.micatechnologies.minecraft.sum.PacketGuards.canReach(player, pos)) {
            sendMessage(player, TextFormatting.RED, "That's too far away. Stand next to the vault door.");
            return null;
        }
        TileEntity te = player.world.getTileEntity(pos);
        if (!(te instanceof TileEntityVaultDoor)) {
            sendMessage(player, TextFormatting.RED, "There is no vault door at " + describePos(pos) + ".");
            return null;
        }
        return (TileEntityVaultDoor) te;
    }

    /** The last three arguments as a position ({@code ~} allowed), or null if they are not one. */
    @Nullable
    private static BlockPos trailingPos(ICommandSender sender, String[] args) {
        try {
            return parseBlockPos(sender, args, args.length - 3, false);
        } catch (CommandException e) {
            return null;   // part of a code with spaces in it
        }
    }

    // --- /sum sealevel & /sum beaches debug — testing helpers ---

    private void handleSealevel(ICommandSender sender) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Sealevel command must be run by a player.");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        World world = player.world;
        int seaLevel = world.getSeaLevel();
        int playerY = (int) Math.floor(player.posY);
        int targetY = seaLevel - 1;
        sendMessage(sender, TextFormatting.GOLD, "Dim " + player.dimension + " sea level: " + seaLevel);
        sendMessage(sender, TextFormatting.GOLD,
            "Pretty Beaches spreads at Y=" + targetY + " (sea level - 1).");
        sendMessage(sender, TextFormatting.WHITE,
            "Your feet are at Y=" + playerY + " (head at " + (playerY + 1) + ").");
        if (playerY == targetY) {
            sendMessage(sender, TextFormatting.GREEN,
                "You're standing on Y=" + targetY + ". Break sand at this Y next to water to test.");
        } else {
            sendMessage(sender, TextFormatting.YELLOW,
                "Move to Y=" + targetY + " to be at sea-level - 1. Currently "
                    + (playerY > targetY ? "above" : "below") + " by "
                    + Math.abs(playerY - targetY) + ".");
        }
    }

    private void handleBeaches(ICommandSender sender, String[] args) {
        if (args.length < 2 || !"debug".equalsIgnoreCase(args[1])) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum beaches debug");
            return;
        }
        BeachesHandler.debug = !BeachesHandler.debug;
        sendMessage(sender, TextFormatting.GOLD,
            "Beaches debug logging: " + (BeachesHandler.debug ? "ON" : "OFF")
                + ". Break a block to see per-decision chat output.");
    }

    private static String joinFromIndex(String[] args, int from) {
        StringBuilder sb = new StringBuilder(args[from]);
        for (int i = from + 1; i < args.length; i++) {
            sb.append(' ').append(args[i]);
        }
        return sb.toString();
    }

    // --- /sum roamer subcommands ---

    private void handleRoamer(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum roamer <greet|role> ...");
            return;
        }

        if ("greet".equalsIgnoreCase(args[1])) {
            handleRoamerGreet(sender, args);
        } else if ("role".equalsIgnoreCase(args[1])) {
            handleRoamerRole(sender, args);
        } else {
            sendMessage(sender, TextFormatting.RED,
                "Unknown roamer subcommand. Usage: /sum roamer <greet|role> ...");
        }
    }

    private void handleRoamerRole(ICommandSender sender, String[] args) {
        // /sum roamer role <set|get> <nearest|uuid> [role-id]
        if (args.length < 4) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum roamer role <set|get> <nearest|uuid> [role]");
            return;
        }
        String action = args[2].toLowerCase();
        String target = args[3];

        EntityRoamer roamer = findRoamer(sender, target);
        if (roamer == null) {
            sendMessage(sender, TextFormatting.RED, "No roamer found for target '" + target + "'.");
            return;
        }

        switch (action) {
            case "set":
                if (args.length < 5) {
                    sendMessage(sender, TextFormatting.RED,
                        "Usage: /sum roamer role set <nearest|uuid> <role>");
                    return;
                }
                RoamerRole newRole = RoamerRole.fromId(args[4]);
                roamer.setRole(newRole);
                sendMessage(sender, TextFormatting.GREEN,
                    "Set " + getRoamerDisplayName(roamer) + " role to " + newRole.getId()
                        + ". Greetings replaced with the role defaults.");
                break;
            case "get":
                sendMessage(sender, TextFormatting.GOLD,
                    getRoamerDisplayName(roamer) + " role: " + roamer.getRole().getId());
                break;
            default:
                sendMessage(sender, TextFormatting.RED,
                    "Unknown action '" + action + "'. Use set or get.");
                break;
        }
    }

    private void handleRoamerGreet(ICommandSender sender, String[] args) {
        // /sum roamer greet <add|list|clear> [nearest|uuid] [message...]
        if (args.length < 4) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum roamer greet <add|list|clear> <nearest|uuid> [message]");
            return;
        }

        String action = args[2].toLowerCase();
        String target = args[3];

        EntityRoamer roamer = findRoamer(sender, target);
        if (roamer == null) {
            sendMessage(sender, TextFormatting.RED, "No roamer found for target '" + target + "'.");
            return;
        }

        switch (action) {
            case "add":
                if (args.length < 5) {
                    sendMessage(sender, TextFormatting.RED,
                        "Usage: /sum roamer greet add <nearest|uuid> <message>");
                    return;
                }
                StringBuilder message = new StringBuilder(args[4]);
                for (int i = 5; i < args.length; i++) {
                    message.append(' ').append(args[i]);
                }
                roamer.addGreeting(message.toString());
                sendMessage(sender, TextFormatting.GREEN,
                    "Added greeting to " + getRoamerDisplayName(roamer) + ": " + message);
                break;
            case "list":
                List<String> greetings = roamer.getGreetings();
                sendMessage(sender, TextFormatting.GOLD,
                    "Greetings for " + getRoamerDisplayName(roamer) + " (" + greetings.size() + "):");
                for (int i = 0; i < greetings.size(); i++) {
                    sendMessage(sender, TextFormatting.WHITE, "  " + (i + 1) + ". " + greetings.get(i));
                }
                break;
            case "clear":
                roamer.clearGreetings();
                sendMessage(sender, TextFormatting.GREEN,
                    "Cleared all greetings for " + getRoamerDisplayName(roamer) + ".");
                break;
            default:
                sendMessage(sender, TextFormatting.RED,
                    "Unknown action '" + action + "'. Use add, list, or clear.");
                break;
        }
    }

    @Nullable
    private EntityRoamer findRoamer(ICommandSender sender, String target) {
        World world = sender.getEntityWorld();
        if ("nearest".equalsIgnoreCase(target)) {
            BlockPos pos = sender.getPosition();
            double searchRadius = 32.0;
            AxisAlignedBB box = new AxisAlignedBB(pos).grow(searchRadius);
            List<EntityRoamer> roamers = world.getEntitiesWithinAABB(EntityRoamer.class, box);
            if (roamers.isEmpty()) {
                return null;
            }
            EntityRoamer nearest = null;
            double nearestDist = Double.MAX_VALUE;
            for (EntityRoamer r : roamers) {
                double dist = r.getDistanceSq(pos);
                if (dist < nearestDist) {
                    nearestDist = dist;
                    nearest = r;
                }
            }
            return nearest;
        } else {
            // Try to parse as UUID
            UUID uuid;
            try {
                uuid = UUID.fromString(target);
            } catch (IllegalArgumentException e) {
                return null;
            }
            for (Entity entity : world.loadedEntityList) {
                if (entity instanceof EntityRoamer && entity.getUniqueID().equals(uuid)) {
                    return (EntityRoamer) entity;
                }
            }
            return null;
        }
    }

    private static String getRoamerDisplayName(EntityRoamer roamer) {
        return roamer.hasCustomName() ? roamer.getCustomNameTag() : "(unnamed)";
    }

    // --- /sum migrate-economy ---

    private void handleMigrateEconomy(MinecraftServer server, ICommandSender sender, String[] args) {
        boolean verify = args.length >= 2 && "verify".equalsIgnoreCase(args[1]);
        // This command moves balances from EconomyInc into SUM's own capability, which is only
        // meaningful when that capability is the authority. With a remote economy connected it is
        // not: getBalance below would read the REMOTE balance and adjustBalance would debit the
        // remote service, moving real money into a local mirror nothing reads. Refuse outright.
        if (EconomyBridge.isRemoteBackend()) {
            sendMessage(sender, TextFormatting.RED,
                "A remote economy service is the authority for balances, so migrating into SUM's "
                + "local capability would destroy money. Disable economy_api first, or migrate "
                + "the balances on the service side.");
            return;
        }
        if (!EconomyBridge.isEconomyIncBackend()) {
            sendMessage(sender, TextFormatting.YELLOW,
                "EconomyInc is not loaded — there's nothing to migrate from. SUM is already the active economy.");
            return;
        }
        if (server.getPlayerList().getCurrentPlayerCount() == 0) {
            sendMessage(sender, TextFormatting.YELLOW,
                "No online players to migrate. Migration only runs for currently-online players; have everyone log in, then run this command.");
            return;
        }
        sendMessage(sender, TextFormatting.GOLD,
            (verify ? "[verify] " : "") + "Migrating EconomyInc data → SUM for "
            + server.getPlayerList().getCurrentPlayerCount() + " online players...");

        int playersDone = 0;
        double totalBalance = 0.0;
        int totalBills = 0;

        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            // Read EconomyInc balance (the bridge's getBalance routes to EconomyInc when it's
            // the active backend, which it is at this point).
            double balance = WalletService.getTotal(player);
            if (Double.isNaN(balance)) balance = 0.0;
            int bills = countEconomyIncBills(player);

            if (verify) {
                sendMessage(sender, TextFormatting.AQUA, "  " + player.getName()
                    + ": balance=$" + String.format(Locale.ROOT, "%.2f", balance)
                    + ", bill items=" + bills);
            } else {
                // Move balance: zero EconomyInc, credit SUM.
                if (balance > 0.0) {
                    EconomyBridge.adjustBalance(player, -balance);
                    com.micatechnologies.minecraft.sum.economy.ISumMoney sum =
                        player.getCapability(
                            com.micatechnologies.minecraft.sum.economy.CapabilitySumMoney.CAPABILITY,
                            null);
                    if (sum != null) {
                        sum.setBalance(sum.getBalance() + balance);
                        sum.sync(player);
                    }
                }
                // Convert any EconomyInc bills in main inventory + offhand to SUM bills.
                int converted = convertEconomyIncBillsToSum(player);
                player.inventoryContainer.detectAndSendChanges();
                sendMessage(sender, TextFormatting.AQUA, "  " + player.getName()
                    + ": migrated $" + String.format(Locale.ROOT, "%.2f", balance)
                    + ", converted " + converted + " bill items");
            }

            playersDone++;
            totalBalance += balance;
            totalBills += bills;
        }

        if (verify) {
            sendMessage(sender, TextFormatting.GREEN,
                "[verify] Total: $" + String.format(Locale.ROOT, "%.2f", totalBalance)
                + " across " + playersDone + " players, " + totalBills + " bill items would be converted.");
            sendMessage(sender, TextFormatting.GRAY,
                "Run without 'verify' to actually migrate. After migration, restart the server with EconomyInc removed from the modpack.");
        } else {
            sendMessage(sender, TextFormatting.GREEN, "Migration complete. Total: $"
                + String.format(Locale.ROOT, "%.2f", totalBalance)
                + " across " + playersDone + " players.");
            sendMessage(sender, TextFormatting.GRAY,
                "Now safe to remove EconomyInc from the modpack. Restart the server; SUM will own the economy.");
        }
    }

    /** Returns the total count of EconomyInc bill items in the player's main inventory + offhand. */
    private static int countEconomyIncBills(EntityPlayerMP player) {
        int total = 0;
        for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
            net.minecraft.item.ItemStack stack = player.inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            net.minecraft.util.ResourceLocation reg = stack.getItem().getRegistryName();
            if (reg != null && "economy".equals(reg.getNamespace())
                && com.micatechnologies.minecraft.sum.atm.Bills.denominationOf(stack.getItem()) > 0) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** Replaces every EconomyInc bill in the player's main inventory + offhand with the
     *  equivalent SUM bill of the same denomination. Returns the total bill count converted. */
    private static int convertEconomyIncBillsToSum(EntityPlayerMP player) {
        int converted = 0;
        for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
            net.minecraft.item.ItemStack stack = player.inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            net.minecraft.util.ResourceLocation reg = stack.getItem().getRegistryName();
            if (reg == null || !"economy".equals(reg.getNamespace())) continue;
            int denom = com.micatechnologies.minecraft.sum.atm.Bills.denominationOf(stack.getItem());
            if (denom <= 0) continue;
            net.minecraft.item.Item sumBill = net.minecraft.item.Item.REGISTRY.getObject(
                new net.minecraft.util.ResourceLocation("sum", "bill_" + denom));
            if (sumBill == null) continue;
            int count = stack.getCount();
            player.inventory.setInventorySlotContents(slot, new net.minecraft.item.ItemStack(sumBill, count));
            converted += count;
        }
        return converted;
    }

    // --- /sum job ---

    /** Default 7-day expiry for new listings. */
    private static final long JOB_EXPIRY_MILLIS = 7L * 24L * 60L * 60L * 1000L;
    /** Maximum description length to avoid spam/oversize NBT. */
    private static final int JOB_MAX_DESCRIPTION = 200;

    private void handleJob(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum job <post|list|clear-mine> ...");
            return;
        }
        switch (args[1].toLowerCase()) {
            case "post":
                handleJobPost(sender, args);
                break;
            case "list":
                handleJobList(sender);
                break;
            case "clear-mine":
                handleJobClearMine(sender);
                break;
            default:
                sendMessage(sender, TextFormatting.RED,
                    "Unknown action. Usage: /sum job <post|list|clear-mine>");
                break;
        }
    }

    private void handleJobPost(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Only players can post job listings.");
            return;
        }
        if (args.length < 4) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum job post <reward> <description...>");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        double reward;
        try {
            reward = Double.parseDouble(args[2]);
        } catch (NumberFormatException e) {
            sendMessage(sender, TextFormatting.RED, "Reward must be a number.");
            return;
        }
        if (reward < 0) {
            sendMessage(sender, TextFormatting.RED, "Reward can't be negative.");
            return;
        }
        StringBuilder desc = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (desc.length() > 0) desc.append(' ');
            desc.append(args[i]);
        }
        String description = desc.toString().trim();
        if (description.isEmpty()) {
            sendMessage(sender, TextFormatting.RED, "Description can't be empty.");
            return;
        }
        if (description.length() > JOB_MAX_DESCRIPTION) {
            description = description.substring(0, JOB_MAX_DESCRIPTION);
        }
        // Minted before the charge when there is one, so the rejection callback can name the
        // listing it must remove. Null when the job is unpaid and nothing needs escrowing.
        // Escrow the reward up front so the payout is guaranteed when a worker completes the job.
        if (reward > 0.0) {
            if (!WalletService.isAvailable()) {
                sendMessage(sender, TextFormatting.RED,
                    "No economy backend is loaded — the reward can't be escrowed.");
                return;
            }
            double balance = WalletService.getTotal(player);
            double have = Double.isNaN(balance) ? 0.0 : balance;
            if (have < reward) {
                sendMessage(sender, TextFormatting.RED,
                    "Insufficient funds to escrow $" + formatMoney(reward)
                    + " (you have $" + formatMoney(have) + ").");
                return;
            }
            if (!WalletService.spend(player, reward)) {
                sendMessage(sender, TextFormatting.RED, "Could not hold the escrow; listing not posted.");
                return;
            }
        }
        long now = System.currentTimeMillis();
        JobListing listing = new JobListing(
            UUID.randomUUID(),
            player.getUniqueID(),
            player.getName(),
            description,
            reward,
            now,
            now + JOB_EXPIRY_MILLIS);
        JobBoardSavedData.get(player.world).addListing(listing);
        sendMessage(sender, TextFormatting.GREEN,
            "Posted listing — $" + formatMoney(reward)
            + (reward > 0.0 ? " held in escrow" : "")
            + " — expires in 7 days. Cancel from a job board to refund.");
    }

    private void handleJobList(ICommandSender sender) {
        JobBoardSavedData data = JobBoardSavedData.get(sender.getEntityWorld());
        List<JobListing> active = data.getActive(System.currentTimeMillis());
        if (active.isEmpty()) {
            sendMessage(sender, TextFormatting.YELLOW, "No active job listings.");
            return;
        }
        sendMessage(sender, TextFormatting.GOLD, "Active listings (" + active.size() + "):");
        for (JobListing l : active) {
            String status = l.status == JobStatus.OPEN ? ""
                : " [" + l.status.name()
                    + (l.workerName.isEmpty() ? "" : " by " + l.workerName) + "]";
            sendMessage(sender, TextFormatting.AQUA,
                "  $" + String.format(Locale.ROOT, "%.2f", l.reward)
                + " — " + l.description + " (by " + l.posterName + ")" + status);
        }
    }

    private void handleJobClearMine(ICommandSender sender) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Only players can clear their listings.");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        JobBoardSavedData data = JobBoardSavedData.get(player.world);
        List<JobListing> mine = data.takeByPoster(player.getUniqueID());
        double refund = 0.0;
        for (JobListing l : mine) {
            refund += l.reward;
        }
        if (refund > 0.0) {
            WalletService.credit(player, refund);
        }
        sendMessage(sender, TextFormatting.GREEN,
            "Removed " + mine.size() + " listing(s)"
            + (refund > 0.0 ? " — refunded $" + formatMoney(refund) + " escrow." : "."));
    }

    // --- /sum plots ---

    private void handlePlots(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum plots <create|delete|list|info|buy|sell|trust|untrust|transfer|gui>");
            return;
        }
        String action = args[1].toLowerCase();
        switch (action) {
            // Op-only actions
            case "create":
            case "delete":
                if (!requireOp(sender, "plots " + action)) return;
                if ("create".equals(action)) handlePlotsCreate(sender, args);
                else handlePlotsDelete(sender, args);
                break;
            // Open actions
            case "list":
                handlePlotsList(sender, args);
                break;
            case "info":
                handlePlotsInfo(sender, args);
                break;
            case "buy":
                handlePlotsBuy(sender, args);
                break;
            case "sell":
                handlePlotsSell(sender, args);
                break;
            case "trust":
                handlePlotsTrust(sender, args, true);
                break;
            case "untrust":
                handlePlotsTrust(sender, args, false);
                break;
            case "transfer":
                handlePlotsTransfer(sender, args);
                break;
            case "gui":
            case "browse":
                handlePlotsGui(sender);
                break;
            default:
                sendMessage(sender, TextFormatting.RED, "Unknown plots action.");
                break;
        }
    }

    private void handlePlotsGui(ICommandSender sender) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Only players can open the plot browser.");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(player.world);
        java.util.List<com.micatechnologies.minecraft.sum.plots.PlotSnapshot> snapshots =
            new java.util.ArrayList<>();
        for (SumPlot p : data.getPlotsForSale()) {
            if (p.getDimensionId() == player.dimension) {
                snapshots.add(com.micatechnologies.minecraft.sum.plots.PlotSnapshot.from(p));
            }
        }
        com.micatechnologies.minecraft.sum.atm.SumNetwork.CHANNEL.sendTo(
            new com.micatechnologies.minecraft.sum.plots.PacketOpenPlotBrowser(snapshots),
            player);
    }

    private void handlePlotsCreate(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Run from a player; the plot wand selection is per-player.");
            return;
        }
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum plots create <name> [price]");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        ItemStack wand = findHeldWand(player);
        if (wand.isEmpty()) {
            sendMessage(sender, TextFormatting.RED,
                "Hold a plot wand. Get one with /give @s sum:plot_wand.");
            return;
        }
        BlockPos a = ItemPlotWand.getCornerA(wand);
        BlockPos b = ItemPlotWand.getCornerB(wand);
        if (a == null || b == null) {
            sendMessage(sender, TextFormatting.RED,
                "Set both corners with the wand first (sneak + right-click one block, right-click the other).");
            return;
        }
        int dim = ItemPlotWand.getDimensionId(wand, player.dimension);
        if (dim != player.dimension) {
            sendMessage(sender, TextFormatting.RED,
                "Wand selection is in a different dimension. Re-select in the current dimension.");
            return;
        }
        // Default to full-column claim (y0=0..255). Custom 3D claims are supported by passing
        // a wand selection that explicitly sets non-default y values; we keep it simple here
        // and always full-column for the v1 admin UX.
        BlockPos cornerA = new BlockPos(a.getX(), 0, a.getZ());
        BlockPos cornerB = new BlockPos(b.getX(), 255, b.getZ());

        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(player.world);
        if (data.overlapsAny(cornerA, cornerB, dim)) {
            sendMessage(sender, TextFormatting.RED,
                "That selection overlaps an existing plot. Delete the conflict first.");
            return;
        }

        String name = args[2];
        double price = 0.0;
        if (args.length >= 4) {
            try {
                price = Double.parseDouble(args[3]);
            } catch (NumberFormatException e) {
                sendMessage(sender, TextFormatting.RED, "Price must be a number.");
                return;
            }
            if (price < 0) price = 0;
        }
        PlotStatus status = price > 0 ? PlotStatus.FOR_SALE : PlotStatus.RESERVED;
        SumPlot plot = new SumPlot(UUID.randomUUID(), name, cornerA, cornerB,
            dim, price, status, System.currentTimeMillis());
        data.addPlot(plot);
        sendMessage(sender, TextFormatting.GREEN, "Plot created: " + name
            + " (id " + plot.getPlotId().toString().substring(0, 8) + ", "
            + (price > 0 ? "$" + String.format(Locale.ROOT, "%.2f", price) + " for sale" : "reserved")
            + ").");
    }

    private void handlePlotsDelete(ICommandSender sender, String[] args) {
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum plots delete <id-prefix>");
            return;
        }
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(sender.getEntityWorld());
        SumPlot plot = findPlotByPrefix(data, args[2]);
        if (plot == null) {
            sendMessage(sender, TextFormatting.RED, "No plot matches '" + args[2] + "'.");
            return;
        }
        data.removePlot(plot.getPlotId());
        sendMessage(sender, TextFormatting.GREEN, "Deleted plot " + plot.getDisplayName() + ".");
    }

    private void handlePlotsList(ICommandSender sender, String[] args) {
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(sender.getEntityWorld());
        boolean nearOnly = args.length >= 3 && "near".equalsIgnoreCase(args[2]);
        java.util.Collection<SumPlot> plots;
        if (nearOnly && sender instanceof EntityPlayerMP) {
            plots = data.getPlotsNear(((EntityPlayerMP) sender).getPosition(), 64);
        } else {
            plots = data.getAll();
        }
        if (plots.isEmpty()) {
            sendMessage(sender, TextFormatting.YELLOW, "No plots.");
            return;
        }
        sendMessage(sender, TextFormatting.GOLD, "Plots (" + plots.size() + "):");
        for (SumPlot p : plots) {
            String idHash = p.getPlotId().toString().substring(0, 8);
            String summary = idHash + "  " + p.getDisplayName()
                + " [" + p.getStatus().name() + "]"
                + (p.getOwnerName().isEmpty() ? "" : " — owned by " + p.getOwnerName())
                + (p.getStatus() == PlotStatus.FOR_SALE
                    ? " — $" + String.format(Locale.ROOT, "%.2f", p.getPrice())
                    : "");
            sendMessage(sender, TextFormatting.AQUA, "  " + summary);
        }
    }

    private void handlePlotsInfo(ICommandSender sender, String[] args) {
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum plots info <id-prefix>");
            return;
        }
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(sender.getEntityWorld());
        SumPlot plot = findPlotByPrefix(data, args[2]);
        if (plot == null) {
            sendMessage(sender, TextFormatting.RED, "No plot matches '" + args[2] + "'.");
            return;
        }
        sendMessage(sender, TextFormatting.GOLD, "--- " + plot.getDisplayName() + " ---");
        sendMessage(sender, TextFormatting.AQUA, "Id: " + plot.getPlotId());
        sendMessage(sender, TextFormatting.AQUA, "Status: " + plot.getStatus().name());
        sendMessage(sender, TextFormatting.AQUA,
            "Owner: " + (plot.getOwnerName().isEmpty() ? "(none)" : plot.getOwnerName()));
        sendMessage(sender, TextFormatting.AQUA, "Dimension: " + plot.getDimensionId());
        sendMessage(sender, TextFormatting.AQUA, "Corner A: " + describePos(plot.getCornerA()));
        sendMessage(sender, TextFormatting.AQUA, "Corner B: " + describePos(plot.getCornerB()));
        sendMessage(sender, TextFormatting.AQUA, "Volume: " + plot.volume() + " blocks");
        sendMessage(sender, TextFormatting.AQUA, "Price: $"
            + String.format(Locale.ROOT, "%.2f", plot.getPrice()));
        sendMessage(sender, TextFormatting.AQUA, "Trusted: " + plot.getTrustedBuilders().size());
    }

    private void handlePlotsBuy(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Only players can buy plots.");
            return;
        }
        if (args.length < 3) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum plots buy <id-prefix>");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(player.world);
        SumPlot plot = findPlotByPrefix(data, args[2]);
        if (plot == null) {
            sendMessage(sender, TextFormatting.RED, "No plot matches '" + args[2] + "'.");
            return;
        }
        if (plot.getDimensionId() != player.dimension) {
            sendMessage(sender, TextFormatting.RED,
                "That plot is in a different dimension. Travel there to buy it.");
            return;
        }
        if (plot.getStatus() != PlotStatus.FOR_SALE) {
            sendMessage(sender, TextFormatting.RED,
                "That plot isn't for sale (status: " + plot.getStatus() + ").");
            return;
        }
        if (plot.getPrice() <= 0) {
            sendMessage(sender, TextFormatting.RED,
                "That plot has no listed price; ask an admin to set one.");
            return;
        }
        if (!WalletService.isAvailable()) {
            sendMessage(sender, TextFormatting.RED, "No economy backend is loaded.");
            return;
        }
        double balance = WalletService.getTotal(player);
        if (Double.isNaN(balance) || balance < plot.getPrice()) {
            sendMessage(sender, TextFormatting.RED,
                "Insufficient funds. Need $"
                + String.format(Locale.ROOT, "%.2f", plot.getPrice())
                + ", have $" + String.format(Locale.ROOT, "%.2f", balance) + ".");
            return;
        }
        if (!WalletService.spend(player, plot.getPrice())) {
            sendMessage(sender, TextFormatting.RED, "Charge failed; purchase aborted.");
            return;
        }
        plot.setOwner(player.getUniqueID(), player.getName());
        plot.setStatus(PlotStatus.OWNED);
        data.touch();
        sendMessage(sender, TextFormatting.GREEN, "Bought " + plot.getDisplayName()
            + " for $" + String.format(Locale.ROOT, "%.2f", plot.getPrice()) + ".");
    }

    private void handlePlotsSell(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Only players can list plots.");
            return;
        }
        if (args.length < 4) {
            sendMessage(sender, TextFormatting.RED, "Usage: /sum plots sell <id-prefix> <price>");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(player.world);
        SumPlot plot = findPlotByPrefix(data, args[2]);
        if (plot == null) {
            sendMessage(sender, TextFormatting.RED, "No plot matches '" + args[2] + "'.");
            return;
        }
        if (!player.getUniqueID().equals(plot.getOwnerUuid())
            && !player.canUseCommand(2, "sum.plots.admin")) {
            sendMessage(sender, TextFormatting.RED, "You don't own that plot.");
            return;
        }
        double price;
        try {
            price = Double.parseDouble(args[3]);
        } catch (NumberFormatException e) {
            sendMessage(sender, TextFormatting.RED, "Price must be a number.");
            return;
        }
        if (price < 0) {
            sendMessage(sender, TextFormatting.RED, "Price can't be negative.");
            return;
        }
        plot.setPrice(price);
        plot.setStatus(PlotStatus.FOR_SALE);
        data.touch();
        sendMessage(sender, TextFormatting.GREEN, "Listed " + plot.getDisplayName()
            + " for sale at $" + String.format(Locale.ROOT, "%.2f", price) + ".");
    }

    private void handlePlotsTrust(ICommandSender sender, String[] args, boolean trust) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Only players can manage plot trust.");
            return;
        }
        if (args.length < 4) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum plots " + (trust ? "trust" : "untrust") + " <id-prefix> <player>");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(player.world);
        SumPlot plot = findPlotByPrefix(data, args[2]);
        if (plot == null) {
            sendMessage(sender, TextFormatting.RED, "No plot matches '" + args[2] + "'.");
            return;
        }
        if (!player.getUniqueID().equals(plot.getOwnerUuid())
            && !player.canUseCommand(2, "sum.plots.admin")) {
            sendMessage(sender, TextFormatting.RED, "You don't own that plot.");
            return;
        }
        UUID targetUuid = resolvePlayerUuid(player.getServer(), args[3]);
        if (targetUuid == null) {
            sendMessage(sender, TextFormatting.RED,
                "Couldn't resolve player '" + args[3] + "'. They must have logged in once.");
            return;
        }
        if (trust) {
            plot.addTrustedBuilder(targetUuid);
            data.touch();
            sendMessage(sender, TextFormatting.GREEN,
                "Trusted " + args[3] + " on " + plot.getDisplayName() + ".");
        } else {
            if (plot.removeTrustedBuilder(targetUuid)) {
                data.touch();
                sendMessage(sender, TextFormatting.GREEN,
                    "Removed " + args[3] + " from " + plot.getDisplayName() + "'s trust list.");
            } else {
                sendMessage(sender, TextFormatting.YELLOW,
                    args[3] + " wasn't trusted on that plot.");
            }
        }
    }

    private void handlePlotsTransfer(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            sendMessage(sender, TextFormatting.RED, "Only players can transfer plot ownership.");
            return;
        }
        if (args.length < 4) {
            sendMessage(sender, TextFormatting.RED,
                "Usage: /sum plots transfer <id-prefix> <player>");
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        SumPlotsWorldSavedData data = SumPlotsWorldSavedData.get(player.world);
        SumPlot plot = findPlotByPrefix(data, args[2]);
        if (plot == null) {
            sendMessage(sender, TextFormatting.RED, "No plot matches '" + args[2] + "'.");
            return;
        }
        if (!player.getUniqueID().equals(plot.getOwnerUuid())
            && !player.canUseCommand(2, "sum.plots.admin")) {
            sendMessage(sender, TextFormatting.RED, "You don't own that plot.");
            return;
        }
        UUID targetUuid = resolvePlayerUuid(player.getServer(), args[3]);
        if (targetUuid == null) {
            sendMessage(sender, TextFormatting.RED,
                "Couldn't resolve player '" + args[3] + "'. They must have logged in once.");
            return;
        }
        plot.setOwner(targetUuid, args[3]);
        plot.setStatus(PlotStatus.OWNED);
        data.touch();
        sendMessage(sender, TextFormatting.GREEN,
            "Transferred " + plot.getDisplayName() + " to " + args[3] + ".");
    }

    /** Resolve a player name to a UUID via the online players first, then the server's
     *  profile cache. Returns null if the name isn't recognized. */
    @Nullable
    private static UUID resolvePlayerUuid(MinecraftServer server, String name) {
        if (server == null) return null;
        EntityPlayerMP online = server.getPlayerList().getPlayerByUsername(name);
        if (online != null) return online.getUniqueID();
        com.mojang.authlib.GameProfile profile = server.getPlayerProfileCache().getGameProfileForUsername(name);
        return profile == null ? null : profile.getId();
    }

    private static String describePos(BlockPos p) {
        return p.getX() + ", " + p.getY() + ", " + p.getZ();
    }

    // --- /sum help ---

    /** A single help entry: a usage line and a one-sentence description. The {@code [op]}
     *  tag in the usage is shown verbatim; we don't filter by permission so non-ops still
     *  see what's available, just with the op tag attached. */
    private static final class HelpEntry {
        final String usage;
        final String description;
        HelpEntry(String usage, String description) {
            this.usage = usage;
            this.description = description;
        }
    }

    private static final class HelpPage {
        final String title;
        final HelpEntry[] entries;
        HelpPage(String title, HelpEntry[] entries) {
            this.title = title;
            this.entries = entries;
        }
    }

    private static HelpEntry h(String usage, String description) {
        return new HelpEntry(usage, description);
    }

    private static final HelpPage[] HELP_PAGES = new HelpPage[] {
        new HelpPage("Index", new HelpEntry[] {
            h("Bank & ATM", "page 2 — balance, econ, vault, migrate"),
            h("Roamer NPCs", "page 3 — greetings, roles, walkable blocks"),
            h("Jobs & Mail", "page 4 — job listings, mailbox notes"),
            h("Plots", "page 5 — land claims, buy/sell, trust"),
            h("Items & blocks", "page 6 — phone/card/wand, shop, changer, signs"),
            h("Admin", "page 7 — reloadconfig, favorites, migrate-economy"),
        }),
        new HelpPage("Bank & ATM", new HelpEntry[] {
            h("/balance [player]", "Check balance. Self with no arg; admin (op) can target another player."),
            h("/sum econ balance [player]", "[op] Same as /balance with explicit subcommand."),
            h("/sum econ add <player> <amount>", "[op] Add to a player's balance."),
            h("/sum econ set <player> <amount>", "[op] Set a player's balance to an exact amount."),
            h("/sum vault unlock <code> [x y z]", "Unlock the vault door you're looking at, or the one there (5s auto-close)."),
            h("/sum vault setcode <code>", "Set passcode on a vault door you own."),
            h("/sum vault info", "Show owner + passcode-set status of the targeted vault."),
            h("/sum vault disown", "Wipe owner + passcode on a vault door you own (ops: any)."),
            h("/sum migrate-economy [verify]", "[op] Move EconomyInc balances + bills to SUM. 'verify' for dry-run."),
        }),
        new HelpPage("Roamer NPCs", new HelpEntry[] {
            h("/sum roamer greet add <target> <message>", "[op] Append a greeting line. <target> = nearest|<uuid>."),
            h("/sum roamer greet list <target>", "[op] List a roamer's greetings."),
            h("/sum roamer greet clear <target>", "[op] Clear a roamer's greetings."),
            h("/sum roamer role set <target> <role-id>", "[op] Set role (generic, bank_teller). Also auto-names unnamed roamers."),
            h("/sum roamer role get <target>", "[op] Show a roamer's current role."),
            h("/sum addroamerblock <block>", "[op] Add a block (e.g. minecraft:concrete) to roamer-walkable list."),
            h("/sum rmroamerblock <block>", "[op] Remove a block from the roamer-walkable list."),
        }),
        new HelpPage("Jobs & Mail", new HelpEntry[] {
            h("/sum job post <reward> <description>", "Post a job listing. Anyone can post; expires in 7 days."),
            h("/sum job list", "Print active listings to chat."),
            h("/sum job clear-mine", "Remove all listings you posted."),
            h("Mailbox block", "Place + right-click to claim. Owner reads inbox; non-owners can deposit only."),
            h("Job board block", "Place + right-click to browse server-wide listings. Posters get a Remove button."),
        }),
        new HelpPage("Plots", new HelpEntry[] {
            h("/give @s sum:plot_wand", "(creative) Get the plot wand. Sneak+right-click = corner A, right-click = corner B."),
            h("/sum plots create <name> [price]", "[op] Create a plot from the held wand's selection. price=0 → reserved."),
            h("/sum plots delete <id>", "[op] Delete a plot by id-prefix or display name."),
            h("/sum plots list [near]", "List plots in this dimension; 'near' filters to ~64 blocks of you."),
            h("/sum plots info <id>", "Show name, owner, status, corners, volume, price, trust count."),
            h("/sum plots buy <id>", "Buy a FOR_SALE plot in this dimension; deducts the listed price."),
            h("/sum plots gui", "Open the plot browser: scroll FOR_SALE plots in this dimension and click Buy."),
            h("/sum plots sell <id> <price>", "Re-list your owned plot at a chosen price (FOR_SALE again)."),
            h("/sum plots trust <id> <player>", "Owner adds a trusted builder (bypasses your protection)."),
            h("/sum plots untrust <id> <player>", "Remove a trusted builder."),
            h("/sum plots transfer <id> <player>", "Transfer ownership outright. Trust list carries over."),
        }),
        new HelpPage("Items & blocks", new HelpEntry[] {
            h("Phone", "Right-click to bind, again to open. Home screen with Banking, Notes, Calculator, Weather, Contacts, Messages — contacts/messages/notes live in your server-side cloud and follow you across devices."),
            h("Desk phone", "Place block, right-click to use as a shared phone. Same apps as the phone item except Banking; opens each player's own cloud."),
            h("Debit card", "Right-click to bind, again to open the ATM GUI directly (no phone shell)."),
            h("Shop block", "Vending machine. Owner sets template+stock+price; buyers see item + price + Buy button. The sale item is visible through the glass. Craft: iron down both sides, glass on top, chest in the middle, a $20 bill at the bottom."),
            h("Server shop", "Ownerless vending machine, not craftable — ops /give it. Ops sneak + right-click (empty hand) to set it up; everyone, ops included, pays the price. Takings are destroyed, not banked."),
            h("Bill changer", "Drop 64 bills + Bundle → packet. Drop a packet + Unbundle → 64 bills."),
            h("Bills display", "Decorative tray; right-click bills/packet to insert, right-click empty to take."),
            h("Trash can", "Right-click for ephemeral 9-slot inventory. Closing the GUI destroys contents."),
            h("Storm-shelter sign", "Roamers seek this during storm alarms; preferred over auto-discovered shelters."),
            h("Business card", "Right-click air to personalize; right-click another player to give them a copy."),
            h("Celebration Firework", "[op] Fires large fireworks on holidays, by Firework Remote, or on a redstone pulse."),
            h("Firework Remote", "[op] Sneak + right-click Celebration Fireworks to link them; right-click to fire one, all, or a timed show."),
            h("Auto dropper", "Drops items continuously unless redstone-powered. Inverse of vanilla; no scatter."),
        }),
        new HelpPage("Admin", new HelpEntry[] {
            h("/sum reloadconfig", "[op] Re-read sum.cfg without a server restart."),
            h("/sum celebrate <holiday>", "[op] Run a holiday's greeting and fireworks now."),
            h("/sum celebrate upcoming", "[op] List the holidays switched on for the next year."),
            h("/sum celebrate stop", "[op] Stop every running firework show."),
            h("/sum world list | visit <name>", "See the extra worlds and go to one. Needs sum.world.teleport."),
            h("/sum world create <name> [type] [seed]", "[op] Make an extra world: default, flat, void and so on."),
            h("/sum world spawn", "[op] Visitors of this extra world arrive here."),
            h("/sum world delete <name>", "[op] Close an extra world. Its files are kept aside."),
            h("/sum favorites list", "[op] List server-wide favorites file contents."),
            h("/sum favorites clear", "[op] Wipe the server-wide favorites file."),
            h("/sum favorites export", "[op] Print the favorites file path."),
            h("/sum favorites importfile <path>", "[op] Replace favorites with the contents of a file."),
            h("/sum favorites file", "[op] Print the favorites file path."),
            h("Permissions: sum.plots.bypass", "Op-2+ default. Lets ops build inside protected plots; revoke via permissions mod if not wanted."),
            h("Permissions: sum.plots.admin", "Lets non-owners run trust/untrust/transfer/sell on any plot."),
            h("Permissions: sum.jobs.remove_any", "Lets a holder remove any job listing, not just their own."),
            h("Permissions: sum.server_shop.manage", "Op-2+ default. Lets a holder set up and break Server Shop blocks. Does not exempt them from paying."),
        }),
    };

    private void handleHelp(ICommandSender sender, String[] args) {
        int totalPages = HELP_PAGES.length;
        int page = 1;
        if (args.length >= 2) {
            try {
                page = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                sendMessage(sender, TextFormatting.RED, "Page must be a number 1-" + totalPages + ".");
                return;
            }
        }
        if (page < 1 || page > totalPages) {
            sendMessage(sender, TextFormatting.RED, "Page out of range. Use 1-" + totalPages + ".");
            return;
        }
        HelpPage p = HELP_PAGES[page - 1];
        sendMessage(sender, TextFormatting.GOLD,
            "─── SUM Help: " + p.title + " (" + page + "/" + totalPages + ") ───");
        for (HelpEntry e : p.entries) {
            sendMessage(sender, TextFormatting.AQUA, e.usage);
            sendMessage(sender, TextFormatting.GRAY, "  " + e.description);
        }
        if (page < totalPages) {
            sendMessage(sender, TextFormatting.YELLOW,
                "Next: /sum help " + (page + 1));
        } else {
            sendMessage(sender, TextFormatting.YELLOW,
                "Back to index: /sum help 1");
        }
    }

    @Nullable
    private static SumPlot findPlotByPrefix(SumPlotsWorldSavedData data, String prefix) {
        String p = prefix.toLowerCase();
        SumPlot match = null;
        for (SumPlot plot : data.getAll()) {
            String id = plot.getPlotId().toString().toLowerCase();
            if (id.startsWith(p) || plot.getDisplayName().equalsIgnoreCase(prefix)) {
                if (match != null) {
                    // ambiguous; bail
                    return null;
                }
                match = plot;
            }
        }
        return match;
    }

    private static ItemStack findHeldWand(EntityPlayerMP player) {
        ItemStack main = player.getHeldItemMainhand();
        if (!main.isEmpty() && main.getItem() instanceof ItemPlotWand) return main;
        ItemStack off = player.getHeldItemOffhand();
        if (!off.isEmpty() && off.getItem() instanceof ItemPlotWand) return off;
        return ItemStack.EMPTY;
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args,
                "help", "reloadconfig", "addroamerblock", "rmroamerblock", "roamer", "favorites", "econ", "vault",
                "migrate-economy", "job", "plots", "celebrate", "world");
        }
        if (args.length > 1 && "world".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args,
                com.micatechnologies.minecraft.sum.worlds.WorldCommand.complete(args));
        }
        if (args.length == 2 && "celebrate".equalsIgnoreCase(args[0])) {
            List<String> options = new java.util.ArrayList<>();
            options.add("upcoming");
            options.add("stop");
            Holidays.BUILT_IN.forEach(holiday -> options.add(holiday.getId()));
            return getListOfStringsMatchingLastWord(args, options);
        }
        if (args.length == 2 && "job".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "post", "list", "clear-mine");
        }
        if (args.length == 2 && "migrate-economy".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "verify");
        }
        if (args.length == 2 && "vault".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "unlock", "setcode", "info", "disown");
        }
        if (args.length == 2 && "plots".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args,
                "create", "delete", "list", "info", "buy", "sell", "trust", "untrust", "transfer", "gui");
        }
        if (args.length == 2 && "rmroamerblock".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, SumConfig.getRoamerWalkableBlocks());
        }
        if (args.length == 2 && "roamer".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "greet", "role");
        }
        if (args.length == 3 && "roamer".equalsIgnoreCase(args[0]) && "role".equalsIgnoreCase(args[1])) {
            return getListOfStringsMatchingLastWord(args, "set", "get");
        }
        if (args.length == 4 && "roamer".equalsIgnoreCase(args[0]) && "role".equalsIgnoreCase(args[1])) {
            return getListOfStringsMatchingLastWord(args, "nearest");
        }
        if (args.length == 5 && "roamer".equalsIgnoreCase(args[0]) && "role".equalsIgnoreCase(args[1])
            && "set".equalsIgnoreCase(args[2])) {
            String[] roleIds = new String[RoamerRole.values().length];
            for (int i = 0; i < roleIds.length; i++) {
                roleIds[i] = RoamerRole.values()[i].getId();
            }
            return getListOfStringsMatchingLastWord(args, roleIds);
        }
        if (args.length == 2 && "favorites".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args,
                "list", "clear", "export", "importfile", "file");
        }
        if (args.length == 2 && "econ".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "balance", "add", "set");
        }
        if (args.length >= 3 && "econ".equalsIgnoreCase(args[0])
            && ("balance".equalsIgnoreCase(args[1]) && args.length == 3
                || ("add".equalsIgnoreCase(args[1]) || "set".equalsIgnoreCase(args[1])) && args.length == 4)) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 3 && "roamer".equalsIgnoreCase(args[0]) && "greet".equalsIgnoreCase(args[1])) {
            return getListOfStringsMatchingLastWord(args, "add", "list", "clear");
        }
        if (args.length == 4 && "roamer".equalsIgnoreCase(args[0]) && "greet".equalsIgnoreCase(args[1])) {
            return getListOfStringsMatchingLastWord(args, "nearest");
        }
        return Collections.emptyList();
    }

    private static void sendMessage(ICommandSender sender, TextFormatting color, String message) {
        TextComponentString text = new TextComponentString(message);
        text.getStyle().setColor(color);
        sender.sendMessage(text);
    }
}
