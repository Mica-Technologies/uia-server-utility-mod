package com.micatechnologies.minecraft.sum.essentials;

import java.util.List;
import java.util.Map;
import net.minecraftforge.common.config.Configuration;

/** The {@code chat} section of {@code sum.cfg}. */
public final class ChatConfig {

    private static final String CATEGORY = "chat";
    static final String DEFAULT_FORMAT = "{prefix}<{name}>{suffix} {message}";

    private static Configuration config;
    private static boolean enabled = true;
    private static String format = DEFAULT_FORMAT;
    private static String[] loginMessages = {};
    private static String firstJoinMessage = "";
    private static String[] rules = {};
    private static String[] mutedCommands = {"me", "say", "tell", "r", "mail"};
    private static WordFilter filter = new WordFilter(new String[0], "#");
    private static int filterDamage;
    private static int announcementSeconds;
    private static boolean announcementsShuffled = true;
    private static String[] announcements = {};

    private ChatConfig() {}

    public static void load(Configuration configuration) {
        config = configuration;
        config.setCategoryComment(CATEGORY, "Chat: prefixes, messages on joining, announcements, a word filter and "
            + "/rules. Texts take the usual color codes, such as &c, and @player, @online, @worldtimeclock@ and "
            + "@realtime@. SUM leaves chat to ForgeEssentials while that is installed.");
        enabled = config.getBoolean("enabled", CATEGORY, true, "Use the settings below.");
        format = config.getString("format", CATEGORY, DEFAULT_FORMAT,
            "How a chat line looks. Prefixes and suffixes are set per group: /perm group <group> prefix <text>.");
        if (!format.contains("{message}")) format += " {message}";
        loginMessages = config.getStringList("loginMessages", CATEGORY, new String[0],
            "Lines shown to a player who joins.");
        firstJoinMessage = config.getString("firstJoinMessage", CATEGORY, "",
            "Shown to everyone when a player joins for the first time.");
        rules = config.getStringList("rules", CATEGORY, new String[0], "The server rules, one per line, for /rules.");
        mutedCommands = config.getStringList("mutedCommands", CATEGORY, new String[] {"me", "say", "tell", "r", "mail"},
            "Commands a muted player can't use.");
        filter = new WordFilter(config.getStringList("filteredWords", CATEGORY, new String[0],
            "Words to cover up in chat, as regular expressions. Whole words only, unless it starts with !."),
            config.getString("filterSymbol", CATEGORY, "#", "What to cover each letter with."));
        filterDamage = config.getInt("filterDamage", CATEGORY, 0, 0, 20,
            "Half hearts taken from a player each time the filter covers one of their words.");
        announcementSeconds = config.getInt("announcementSeconds", CATEGORY, 300, 0, 86400,
            "Time between announcements. 0 turns them off. There are none while nobody is online.");
        announcementsShuffled = config.getBoolean("announcementsShuffled", CATEGORY, true,
            "Announce in a new random order each round instead of from top to bottom.");
        announcements = config.getStringList("announcements", CATEGORY, new String[0],
            "Messages shown to everyone, one at a time.");
    }

    /** Settings brought over from ForgeEssentials, written to sum.cfg so they can be seen and changed there. */
    static void adopt(Map<String, Object> values) {
        if (config == null) return;
        values.forEach((key, value) -> {
            if (value instanceof List) {
                config.get(CATEGORY, key, new String[0]).set(((List<?>) value).toArray(new String[0]));
            } else if (value instanceof Integer) {
                config.get(CATEGORY, key, 0).set((Integer) value);
            } else if (value instanceof Boolean) {
                config.get(CATEGORY, key, false).set((Boolean) value);
            } else {
                config.get(CATEGORY, key, "").set(String.valueOf(value));
            }
        });
        load(config);
        config.save();
    }

    static boolean isEnabled() { return enabled; }

    static String getFormat() { return format; }

    static String[] getLoginMessages() { return loginMessages; }

    static String getFirstJoinMessage() { return firstJoinMessage; }

    static String[] getRules() { return rules; }

    static String[] getMutedCommands() { return mutedCommands; }

    static WordFilter getFilter() { return filter; }

    static int getFilterDamage() { return filterDamage; }

    static int getAnnouncementSeconds() { return announcementSeconds; }

    static boolean isAnnouncementsShuffled() { return announcementsShuffled; }

    static String[] getAnnouncements() { return announcements; }
}
