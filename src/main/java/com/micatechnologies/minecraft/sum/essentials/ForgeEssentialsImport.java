package com.micatechnologies.minecraft.sum.essentials;

import static com.micatechnologies.minecraft.sum.essentials.EssentialsConfig.key;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micatechnologies.minecraft.sum.Sum;
import com.micatechnologies.minecraft.sum.essentials.EssentialsConfig.Access;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.Mail;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import com.micatechnologies.minecraft.sum.graves.Graves;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.config.Configuration;

/**
 * Brings a world's ForgeEssentials data over, once, after ForgeEssentials has been taken out.
 *
 * <p>Written from the files ForgeEssentials saves and its public documentation, not from its code.
 * Only reads its files, so putting ForgeEssentials back finds everything as it was. Anything SUM
 * already has under the same name is kept, and a file that cannot be read is skipped with a warning.
 */
final class ForgeEssentialsImport {

    private static final Pattern IDENT = Pattern.compile("\\(([0-9a-fA-F-]{36})\\|(.*)\\)");
    private static final Pattern SPAWN = Pattern.compile(
        "\\[([-\\d.E]+),([-\\d.E]+),([-\\d.E]+),dim=(-?\\d+)(?:,pitch=([-\\d.E]+),yaw=([-\\d.E]+))?]");
    /** The groups an ordinary player is in, most important first. */
    private static final String[] ORDINARY_GROUPS = {"_GUESTS_", "_PLAYERS_", "_ALL_"};

    private final File json;
    private final EssentialsSavedData data;

    ForgeEssentialsImport(File feData, EssentialsSavedData data) {
        this.json = new File(feData, "json");
        this.data = data;
    }

    static void runOnce(MinecraftServer server) {
        EssentialsSavedData data = EssentialsSavedData.get(server);
        if (data.isImported() && data.isChatImported() && data.isExtrasImported() || !EssentialsConfig.isImportForgeEssentials()) return;
        File feData = new File(DimensionManager.getCurrentSaveRootDirectory(), "FEData");
        File config = new File(server.getDataDirectory(), "ForgeEssentials");
        // Not marked as done when there is nothing to import, so data copied in later still counts.
        if (!feData.isDirectory() && !config.isDirectory()) return;

        Sum.LOGGER.info("[essentials] found ForgeEssentials data, and ForgeEssentials is not installed; importing it.");
        JsonObject permissions = read(new File(feData, "permissions.json"));
        if (!data.isChatImported()) {
            adoptChat(permissions == null ? new JsonObject() : permissions, config);
            data.setChatImported();
        }
        if (!data.isExtrasImported()) {
            new ForgeEssentialsImport(feData, data).importExtras(permissions == null ? new JsonObject() : permissions, config);
            data.setExtrasImported();
        }
        if (data.isImported()) return;
        new ForgeEssentialsImport(feData, data).importData();
        Spot spawn = permissions == null ? null : spawn(permissions);
        if (spawn != null && data.getSpawn() == null) {
            EssentialsCommands.applySpawn(server, spawn);
            Sum.LOGGER.info("[essentials] imported spawn: {}", spawn);
        }
        adoptSettings(permissions == null ? new JsonObject() : permissions, config);
        data.setImported();
        Sum.LOGGER.info("[essentials] import finished. It will not run again for this world, and the ForgeEssentials "
            + "files were not changed. Groups and building rights are brought over "
            + "separately. Portals were left alone.");
    }

    void importData() {
        int warps = 0;
        for (File file : files("Warp")) {
            JsonObject warp = read(file);
            if (warp != null && data.warps.putIfAbsent(nameOf(file), spot(warp)) == null) warps++;
        }
        int kits = 0;
        for (File file : files("Kit")) {
            Kit kit = kit(read(file));
            if (kit != null && data.kits.putIfAbsent(nameOf(file), kit) == null) kits++;
        }
        int homes = 0;
        for (File file : files("PlayerInfo")) {
            UUID id = uuid(file);
            JsonObject info = id == null ? null : read(file);
            if (info == null) continue;
            PlayerRecord record = data.player(id);
            if (info.has("home") && record.homes.putIfAbsent("home", spot(info.getAsJsonObject("home"))) == null) homes++;
            if (info.has("lastTeleportOrigin") && record.back == null) {
                record.back = spot(info.getAsJsonObject("lastTeleportOrigin"));
            }
            if (info.has("namedTimeout")) importCooldowns(info.getAsJsonObject("namedTimeout"), record);
        }
        for (File file : files("PersonalWarp")) {
            UUID id = uuid(file);
            JsonObject personal = id == null ? null : read(file);
            if (personal == null) continue;
            for (Map.Entry<String, JsonElement> entry : personal.entrySet()) {
                if (data.player(id).homes.putIfAbsent(key(entry.getKey()), spot(entry.getValue().getAsJsonObject())) == null) {
                    homes++;
                }
            }
        }
        int mails = 0;
        for (File file : files("Mails")) {
            JsonObject box = read(file);
            UUID id = uuid(file);
            if (box == null || id == null || !box.has("mails")) continue;
            for (JsonElement element : box.getAsJsonArray("mails")) {
                JsonObject mail = element.getAsJsonObject();
                Long sent = date(text(mail, "timestamp"));
                data.player(id).mail.add(new Mail(playerName(text(mail, "sender")), text(mail, "message"),
                    sent == null ? System.currentTimeMillis() : sent));
                mails++;
            }
        }
        data.markDirty();
        Sum.LOGGER.info("[essentials] imported {} warp(s), {} home(s), {} kit(s) and {} mail(s).", warps, homes, kits, mails);
    }

    /** Wallets, and the settings for graves, signs, tickets and money. */
    void importExtras(JsonObject permissions, File configDir) {
        int wallets = 0;
        for (File file : files("PlayerWallet")) {
            UUID id = uuid(file);
            JsonObject wallet = id == null ? null : read(file);
            double amount = wallet == null ? 0 : wallet(wallet);
            if (amount <= 0) continue;
            data.player(id).owed = amount;
            wallets++;
        }
        data.markDirty();
        Map<String, Access> access = new LinkedHashMap<>();
        access.put("signcolors", who(permissions, "fe.signs.colorize", true));
        access.put("signedit", who(permissions, "fe.signs.edit", true));
        access.put("ticket", who(permissions, "fe.tickets.new", true));
        EssentialsConfig.adoptAccess(access);
        // Left off unless ForgeEssentials has something to say about them.
        if (value(permissions, "fe.afterlife.deathchest") != null) {
            Graves.adopt(who(permissions, "fe.afterlife.deathchest", true) == Access.EVERYONE,
                number(value(permissions, "fe.afterlife.deathchest.safetime"), 300),
                decimal(value(permissions, "fe.afterlife.deathchest.xp"), 0.25));
        }
        WalletEvents.adopt(decimal(value(permissions, "fe.economy.startbudget"), 0),
            decimal(value(permissions, "fe.economy.deathtoll"), 0));
        File tickets = new File(configDir, "Tickets.cfg");
        if (tickets.isFile()) {
            Tickets.adopt(new Configuration(tickets).get("tickets", "categories", new String[0]).getStringList());
        }
        Sum.LOGGER.info("[essentials] took over {} wallet(s), which players get when they next join, and the settings for "
            + "graves, signs, tickets and money.", wallets);
    }

    static double wallet(JsonObject wallet) {
        double amount = (wallet.has("amount") ? wallet.get("amount").getAsDouble() : 0)
            + (wallet.has("fraction") ? wallet.get("fraction").getAsDouble() : 0);
        return amount > 0 && amount < 1e12 ? Math.round(amount * 100) / 100.0 : 0;
    }

    private static double decimal(@Nullable String text, double fallback) {
        try {
            double number = text == null || text.trim().isEmpty() ? fallback : Double.parseDouble(text.trim());
            return number >= 0 && number <= 1_000_000_000 ? number : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void importCooldowns(JsonObject timeouts, PlayerRecord record) {
        for (Map.Entry<String, JsonElement> entry : timeouts.entrySet()) {
            if (!entry.getKey().startsWith("KIT_")) continue;
            String name = key(entry.getKey().substring(4));
            Long until = date(entry.getValue().getAsString());
            Kit kit = data.kits.get(name);
            if (until == null || kit == null || until < System.currentTimeMillis()) continue;
            // ForgeEssentials writes "once only" as a date ten years out.
            record.kitReadyAt.putIfAbsent(name, kit.cooldownSeconds == Kit.ONCE ? Long.MAX_VALUE : until);
        }
    }

    // --- Settings ---

    private static void adoptSettings(JsonObject permissions, File configDir) {
        Map<String, Access> access = new LinkedHashMap<>();
        access.put("spawn", who(permissions, "fe.teleport.spawn", true));
        access.put("home", who(permissions, "fe.teleport.home", true));
        // ForgeEssentials keeps warps to operators until told otherwise, and wants a second
        // permission for the warps themselves.
        access.put("warp", who(permissions, "fe.teleport.warp", false) == Access.EVERYONE
            && who(permissions, "fe.teleport.warp.warp.*", false) == Access.EVERYONE ? Access.EVERYONE : Access.OPS);
        access.put("tpa", who(permissions, "fe.teleport.tpa", true));
        access.put("tpahere", who(permissions, "fe.teleport.tpahere.sendrequest", true));
        access.put("back", who(permissions, "fe.teleport.back", true));
        access.put("kit", who(permissions, "fe.commands.kit", true));
        access.put("mail", who(permissions, "fe.chat.mail", true));
        access.put("reply", who(permissions, "fe.chat.pm", true));

        String warmup = "";
        String cooldown = "";
        File settings = new File(configDir, "Settings.cfg");
        if (settings.isFile()) {
            Configuration cfg = new Configuration(settings);
            warmup = cfg.get("teleport", "warmup", "").getString();
            cooldown = cfg.get("teleport", "cooldown", "").getString();
        }
        String firstKit = "";
        File commands = new File(configDir, "Commands.cfg");
        if (commands.isFile()) {
            firstKit = kitForNewPlayers(commands);
        }
        // Personal warps became homes, so an ordinary player's allowance is the one home plus those.
        int homes = 1 + (who(permissions, "fe.teleport.personalwarp", false) == Access.EVERYONE
            ? number(value(permissions, "fe.teleport.personalwarp.max"), 10) : 0);
        EssentialsConfig.adopt(access,
            number(warmup.isEmpty() ? value(permissions, "fe.teleport.warmup") : warmup, 3),
            number(cooldown.isEmpty() ? value(permissions, "fe.teleport.cooldown") : cooldown, 5),
            number(value(permissions, "fe.teleport.tpa.timeout"), 20), homes, key(firstKit));
        Sum.LOGGER.info("[essentials] took over its teleport settings. Who may use what now: {}. Change it under "
            + "essentials.access in sum.cfg.", access);
    }

    private static void adoptChat(JsonObject permissions, File configDir) {
        Map<String, Access> access = new LinkedHashMap<>();
        access.put("nick", who(permissions, "fe.chat.nickname", true));
        access.put("rules", who(permissions, "fe.commands.rules", true));
        for (String command : new String[] {"ping", "afk", "seen", "modlist"}) {
            access.put(command, who(permissions, "fe.commands." + command, true));
        }
        access.put("bed", who(permissions, "fe.teleport.bed", true));
        access.put("top", who(permissions, "fe.teleport.top", false));
        access.put("tppos", who(permissions, "fe.teleport.tppos", false));
        EssentialsConfig.adoptAccess(access);
        Map<String, Object> chat = chatSettings(new File(configDir, "Chat.cfg"), new File(configDir, "rules.txt"));
        if (chat.isEmpty()) return;
        ChatConfig.adopt(chat);
        Sum.LOGGER.info("[chat] took over ForgeEssentials' {}. Change them under chat in sum.cfg.", chat.keySet());
    }

    /** SUM's chat settings as ForgeEssentials had them. Only what its files mention. */
    static Map<String, Object> chatSettings(File chat, File rules) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (chat.isFile()) {
            Configuration cfg = new Configuration(chat);
            out.put("loginMessages", lines(cfg.get("chat", "LoginMessage", new String[0]).getStringList()));
            out.put("firstJoinMessage", cfg.get("chat", "WelcomeMessage", "").getString());
            out.put("mutedCommands", lines(cfg.get("chat.mute", "mutedCommands", new String[0]).getStringList()));
            if (cfg.get("chat.censor", "enable", true).getBoolean()) {
                out.put("filteredWords", lines(cfg.get("chat.censor", "words", new String[0]).getStringList()));
                out.put("filterSymbol", cfg.get("chat.censor", "censorSymbol", "#").getString());
                out.put("filterDamage", Math.max(0, Math.min(20, cfg.get("chat.censor", "slapDamage", 0).getInt())));
            }
            // The name of this setting is misspelled in the file itself.
            int seconds = cfg.get("chat.timedmessage", "inverval", 60).getInt();
            out.put("announcementSeconds",
                cfg.get("chat.timedmessage", "enabled", false).getBoolean() ? Math.max(0, Math.min(86400, seconds)) : 0);
            out.put("announcementsShuffled", cfg.get("chat.timedmessage", "shuffle", false).getBoolean());
            out.put("announcements", lines(cfg.get("chat.timedmessage", "messages", new String[0]).getStringList()));
        }
        if (rules.isFile()) {
            try {
                List<String> read = new ArrayList<>();
                for (String line : Files.readAllLines(rules.toPath(), StandardCharsets.UTF_8)) {
                    if (!line.trim().isEmpty() && !line.startsWith("#")) read.add(line.trim());
                }
                out.put("rules", read);
            } catch (IOException e) {
                Sum.LOGGER.warn("[chat] skipping {}, which can't be read: {}", rules, e.toString());
            }
        }
        return out;
    }

    private static List<String> lines(String[] texts) {
        List<String> out = new ArrayList<>();
        for (String text : texts) {
            if (!text.trim().isEmpty()) out.add(text.trim());
        }
        return out;
    }

    private static String kitForNewPlayers(File commands) {
        Configuration cfg = new Configuration(commands);
        for (String category : cfg.getCategoryNames()) {
            if (cfg.hasKey(category, "kitForNewPlayers")) {
                return cfg.get(category, "kitForNewPlayers", "").getString();
            }
        }
        return "";
    }

    static Access who(JsonObject permissions, String node, boolean fallback) {
        String value = value(permissions, node);
        return (value == null ? fallback : !"false".equalsIgnoreCase(value)) ? Access.EVERYONE : Access.OPS;
    }

    /** What an ordinary player has for a permission: an exact entry, or the nearest wildcard above it. */
    @Nullable
    static String value(JsonObject permissions, String node) {
        JsonObject groups = permissions.has("groupPermissions") ? permissions.getAsJsonObject("groupPermissions") : null;
        if (groups == null) return null;
        for (String group : ORDINARY_GROUPS) {
            if (!groups.has(group)) continue;
            JsonObject entries = groups.getAsJsonObject(group);
            if (entries.has(node)) return entries.get(node).getAsString();
            for (int dot = node.lastIndexOf('.'); dot > 0; dot = node.lastIndexOf('.', dot - 1)) {
                String wildcard = node.substring(0, dot) + ".*";
                if (entries.has(wildcard)) return entries.get(wildcard).getAsString();
            }
        }
        return null;
    }

    @Nullable
    static Spot spawn(JsonObject permissions) {
        String text = value(permissions, "fe.internal.spawn.location");
        Matcher m = text == null ? null : SPAWN.matcher(text);
        if (m == null || !m.matches()) return null;
        return new Spot(Integer.parseInt(m.group(4)), Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)),
            Double.parseDouble(m.group(3)), m.group(6) == null ? 0 : Float.parseFloat(m.group(6)),
            m.group(5) == null ? 0 : Float.parseFloat(m.group(5)));
    }

    private static int number(@Nullable String text, int fallback) {
        try {
            return text == null ? fallback : Math.max(0, (int) Double.parseDouble(text.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // --- Reading the files ---

    private File[] files(String folder) {
        File[] files = new File(json, folder).listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return new File[0];
        Arrays.sort(files);
        return files;
    }

    private static String nameOf(File file) {
        return key(file.getName().substring(0, file.getName().length() - ".json".length()));
    }

    @Nullable
    private static UUID uuid(File file) {
        try {
            return UUID.fromString(nameOf(file));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    private static JsonObject read(File file) {
        if (!file.isFile()) return null;
        try {
            return new JsonParser().parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))
                .getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            // ForgeEssentials itself leaves half-written files behind when saving fails.
            Sum.LOGGER.warn("[essentials] skipping {}, which can't be read: {}", file, e.toString());
            return null;
        }
    }

    private static String text(JsonObject from, String name) {
        return from.has(name) && !from.get(name).isJsonNull() ? from.get(name).getAsString() : "";
    }

    private static String playerName(String ident) {
        Matcher m = IDENT.matcher(ident);
        return m.matches() ? m.group(2) : ident.isEmpty() ? "someone" : ident;
    }

    private static Spot spot(JsonObject from) {
        return new Spot(from.get("dim").getAsInt(), from.get("xd").getAsDouble(), from.get("yd").getAsDouble(),
            from.get("zd").getAsDouble(), from.get("yaw").getAsFloat(), from.get("pitch").getAsFloat());
    }

    /** Dates are in the US style, such as "Jan 1, 2027 12:31:23 PM". Newer Javas put a thin space before PM. */
    @Nullable
    static Long date(String text) {
        try {
            return new SimpleDateFormat("MMM d, yyyy h:mm:ss a", Locale.US).parse(text.replace('\u202f', ' ')).getTime();
        } catch (ParseException e) {
            return null;
        }
    }

    @Nullable
    static Kit kit(@Nullable JsonObject from) {
        if (from == null || !from.has("items")) return null;
        Kit kit = new Kit(from.has("cooldown") ? Math.max(Kit.ONCE, from.get("cooldown").getAsInt()) : Kit.ONCE);
        for (JsonElement item : from.getAsJsonArray("items")) {
            if (!item.isJsonNull()) kit.items.add(item(item.getAsJsonObject()));
        }
        if (from.has("armor")) {
            for (JsonElement item : from.getAsJsonArray("armor")) {
                kit.armor.add(item.isJsonNull() ? new NBTTagCompound() : item(item.getAsJsonObject()));
            }
        }
        return kit;
    }

    private static NBTTagCompound item(JsonObject from) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", from.get("itemID").getAsString());
        tag.setByte("Count", (byte) (from.has("stackSize") ? from.get("stackSize").getAsInt() : 1));
        tag.setShort("Damage", (short) (from.has("damage") ? from.get("damage").getAsInt() : 0));
        if (from.has("compound")) tag.setTag("tag", compound(from.getAsJsonObject("compound")));
        return tag;
    }

    /** Each key starts with a letter for its type: {@code "s:lvl": 3} is a short called lvl. */
    static NBTTagCompound compound(JsonObject from) {
        NBTTagCompound tag = new NBTTagCompound();
        for (Map.Entry<String, JsonElement> entry : from.entrySet()) {
            String name = entry.getKey();
            if (name.length() < 2 || name.charAt(1) != ':') continue;
            char type = name.charAt(0);
            JsonElement value = entry.getValue();
            NBTBase read;
            if (value.isJsonArray() && type != 'B' && type != 'I') {
                NBTTagList list = new NBTTagList();
                for (JsonElement element : value.getAsJsonArray()) {
                    NBTBase one = single(type, element);
                    if (one != null) list.appendTag(one);
                }
                read = list;
            } else {
                read = single(type, value);
            }
            if (read != null) tag.setTag(name.substring(2), read);
        }
        return tag;
    }

    @Nullable
    private static NBTBase single(char type, JsonElement value) {
        switch (type) {
            case 'b': return new NBTTagByte(value.getAsByte());
            case 's': return new NBTTagShort(value.getAsShort());
            case 'i': return new NBTTagInt(value.getAsInt());
            case 'l': return new NBTTagLong(value.getAsLong());
            case 'f': return new NBTTagFloat(value.getAsFloat());
            case 'd': return new NBTTagDouble(value.getAsDouble());
            case 'S': return new NBTTagString(value.getAsString());
            case 'c': return compound(value.getAsJsonObject());
            case 'B': {
                JsonArray array = value.getAsJsonArray();
                byte[] bytes = new byte[array.size()];
                for (int i = 0; i < bytes.length; i++) bytes[i] = array.get(i).getAsByte();
                return new NBTTagByteArray(bytes);
            }
            case 'I': {
                JsonArray array = value.getAsJsonArray();
                int[] ints = new int[array.size()];
                for (int i = 0; i < ints.length; i++) ints[i] = array.get(i).getAsInt();
                return new NBTTagIntArray(ints);
            }
            default: return null;
        }
    }
}
