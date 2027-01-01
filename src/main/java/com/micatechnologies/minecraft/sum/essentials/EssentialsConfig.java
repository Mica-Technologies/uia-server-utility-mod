package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.Sum;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraftforge.common.config.Configuration;

/** The {@code essentials} section of {@code sum.cfg}. */
public final class EssentialsConfig {

    private static final String CATEGORY = "essentials";
    private static final String CATEGORY_ACCESS = CATEGORY + ".access";

    enum Access { EVERYONE, OPS, OFF }

    /** Each command, and who may use it unless the config says otherwise. */
    private static final Map<String, Access> DEFAULTS = new LinkedHashMap<>();

    static {
        for (String command : new String[] {"spawn", "home", "warp", "tpa", "tpahere", "back", "kit", "mail", "reply",
            "rules", "ping", "afk", "seen", "leaderboard", "modlist", "bed", "ticket"}) {
            DEFAULTS.put(command, Access.EVERYONE);
        }
        for (String command : new String[] {"setspawn", "nick", "announce", "mute", "tempban", "uuid", "top",
            "jump", "tppos", "tphere", "tpl", "fly", "god", "vanish", "heal", "burn", "gm", "speed", "repair", "rename",
            "craft", "enderchest", "invsee", "nbtedit",
            "signcolors", "signedit", "signcommands"}) {
            DEFAULTS.put(command, Access.OPS);
        }
    }

    private static Configuration config;
    private static final Map<String, Access> ACCESS = new LinkedHashMap<>(DEFAULTS);
    private static boolean enabled = true;
    private static boolean replaceOtherMods;
    private static boolean importForgeEssentials = true;
    private static boolean backOnDeath = true;
    private static int warmupSeconds = 3;
    private static int cooldownSeconds = 5;
    private static int tpaTimeoutSeconds = 30;
    private static int maxHomes = 3;
    private static String newPlayerKit = "";

    private EssentialsConfig() {}

    public static void load(Configuration configuration) {
        config = configuration;
        config.setCategoryComment(CATEGORY, "Everyday commands: /spawn, /home, /warp, /tpa, /back, /kit, /mail, "
            + "/rules and the like, and commands for operators. 'access' below lists them all. SUM leaves all of them to ForgeEssentials while that is installed.");
        config.setCategoryComment(CATEGORY_ACCESS, "Who may use each command: everyone, ops or off. Setting or "
            + "deleting a warp or kit always needs an operator. Turning a command on again needs a restart. signcolors is "
            + "for &c-style colors on signs, signedit for changing a sign by sneaking and clicking it with a sign in "
            + "hand, and signcommands for writing signs with [command] on the first line.");
        enabled = config.getBoolean("enabled", CATEGORY, true, "Provide the everyday commands.");
        replaceOtherMods = config.getBoolean("replaceOtherMods", CATEGORY, false,
            "Take a command over even if another mod, such as FTB Utilities, already provides it. When false, SUM "
                + "leaves that command alone and says so in the log.");
        importForgeEssentials = config.getBoolean("importForgeEssentials", CATEGORY, true,
            "If this world has ForgeEssentials data but ForgeEssentials is no longer installed, bring its spawn, "
                + "warps, homes, kits, mail, teleport settings, groups and building rights over, once.");
        backOnDeath = config.getBoolean("backOnDeath", CATEGORY, true, "Let /back return to where you died.");
        warmupSeconds = config.getInt("teleportWarmupSeconds", CATEGORY, 3, 0, 300,
            "How long to stand still before a teleport. Operators never wait.");
        cooldownSeconds = config.getInt("teleportCooldownSeconds", CATEGORY, 5, 0, 86400,
            "Shortest time between teleports. Operators never wait.");
        tpaTimeoutSeconds = config.getInt("tpaTimeoutSeconds", CATEGORY, 30, 5, 600,
            "How long a /tpa or /tpahere request stays open.");
        maxHomes = config.getInt("maxHomes", CATEGORY, 3, 1, 1000, "Homes per player. Operators have no limit.");
        newPlayerKit = key(config.getString("newPlayerKit", CATEGORY, "",
            "A kit to give players the first time they join. Empty for none."));
        WalletEvents.load(config);
        Tickets.load(config);
        DEFAULTS.forEach((command, fallback) -> {
            String value = config.getString(command, CATEGORY_ACCESS, lower(fallback), "everyone, ops or off");
            Access access = fallback;
            try {
                access = Access.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                Sum.LOGGER.warn("[essentials] access.{}={} is not everyone, ops or off; using {}", command, value,
                    lower(fallback));
            }
            ACCESS.put(command, access);
        });
    }

    /** Warp, home and kit names are not case sensitive. */
    static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private static String lower(Access access) {
        return access.name().toLowerCase(Locale.ROOT);
    }

    /** Settings brought over from ForgeEssentials, written to sum.cfg so they can be seen and changed there. */
    static void adopt(Map<String, Access> access, int warmup, int cooldown, int tpaTimeout, int homes, String firstKit) {
        if (config == null) return;
        config.get(CATEGORY, "replaceOtherMods", false).set(true);
        config.get(CATEGORY, "teleportWarmupSeconds", 3).set(warmup);
        config.get(CATEGORY, "teleportCooldownSeconds", 5).set(cooldown);
        config.get(CATEGORY, "tpaTimeoutSeconds", 30).set(tpaTimeout);
        config.get(CATEGORY, "maxHomes", 3).set(homes);
        config.get(CATEGORY, "newPlayerKit", "").set(firstKit);
        access.forEach((command, who) -> config.get(CATEGORY_ACCESS, command, "everyone").set(lower(who)));
        load(config);
        config.save();
    }

    /** Opens or closes single commands, as {@link #adopt} does. */
    static void adoptAccess(Map<String, Access> access) {
        if (config == null) return;
        access.forEach((command, who) -> config.get(CATEGORY_ACCESS, command, "everyone").set(lower(who)));
        load(config);
        config.save();
    }

    static Access access(String command) { return ACCESS.getOrDefault(command, Access.OPS); }

    static boolean isEnabled() { return enabled; }

    static boolean isReplaceOtherMods() { return replaceOtherMods; }

    public static boolean isImportForgeEssentials() { return importForgeEssentials; }

    static boolean isBackOnDeath() { return backOnDeath; }

    static int getWarmupSeconds() { return warmupSeconds; }

    static int getCooldownSeconds() { return cooldownSeconds; }

    static int getTpaTimeoutSeconds() { return tpaTimeoutSeconds; }

    static int getMaxHomes() { return maxHomes; }

    static String getNewPlayerKit() { return newPlayerKit; }
}
