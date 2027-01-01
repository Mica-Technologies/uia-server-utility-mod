package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.Sum;
import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraftforge.common.config.Configuration;

/** The {@code celebrations} section of {@code sum.cfg}. */
public final class CelebrationConfig {

    private static final String CATEGORY = "celebrations";
    private static final String CATEGORY_HOLIDAYS = CATEGORY + ".holidays";

    private static boolean enabled;
    private static boolean chatMessages;
    private static boolean launcherShows;
    private static boolean playerShows;
    private static int awayShowSeconds;
    private static int homeShowSeconds;
    private static ZoneId timeZone = ZoneId.systemDefault();
    private static List<LocalTime> showTimes = Collections.emptyList();
    private static List<Holiday> holidays = Collections.emptyList();
    /** Goes up on every (re)load, so the schedule knows to start over. */
    private static int generation;

    private CelebrationConfig() {}

    public static void load(Configuration config) {
        config.setCategoryComment(CATEGORY, "Holiday greetings in chat, and fireworks. Fireworks come from "
            + "Celebration Firework blocks, which only operators can place.");
        enabled = config.getBoolean("enabled", CATEGORY, true, "Celebrate holidays automatically. When false, "
            + "Celebration Firework blocks still work by hand, by remote and by redstone.");
        chatMessages = config.getBoolean("chatMessages", CATEGORY, true, "Send greetings in chat.");
        launcherShows = config.getBoolean("launcherShows", CATEGORY, true,
            "Fire Celebration Firework blocks on holidays. A block can also opt out, from the Firework Remote.");
        playerShows = config.getBoolean("playerShows", CATEGORY, true,
            "Give each player a short show of small fireworks nearby, once per holiday, while they are outdoors.");
        awayShowSeconds = config.getInt("awayShowSeconds", CATEGORY, 12, 0, 600,
            "Length of the show each time New Year or Lunar New Year reaches another part of the world.");
        homeShowSeconds = config.getInt("homeShowSeconds", CATEGORY, 90, 0, 1800,
            "Length of the show when a holiday begins on this server.");

        String zone = config.getString("timeZone", CATEGORY, "", "The server's time zone, such as America/New_York. "
            + "Decides when a holiday begins here. Empty uses the time zone of the machine.").trim();
        timeZone = ZoneId.systemDefault();
        if (!zone.isEmpty()) {
            try {
                timeZone = ZoneId.of(zone);
            } catch (DateTimeException e) {
                Sum.LOGGER.warn("[celebrations] unknown timeZone '{}'; using the machine's, {}", zone, timeZone);
            }
        }
        showTimes = parseTimes(config.getStringList("showTimes", CATEGORY, new String[] {"00:00"},
            "Times of day (HH:mm, in timeZone) for the full show on a holiday. The greeting always goes out at "
                + "midnight, when the day begins. Add 20:00, for example, for an evening show as well."));

        List<Holiday> on = new ArrayList<>();
        for (Holiday holiday : Holidays.BUILT_IN) {
            if (config.getBoolean(holiday.id, CATEGORY_HOLIDAYS, holiday.onByDefault, holiday.name + ".")) {
                on.add(holiday);
            }
        }
        for (String entry : config.getStringList("custom", CATEGORY, new String[0],
            "Your own yearly celebrations, one per line: MM-DD|greeting|colours. Colours are optional RRGGBB values "
                + "separated by commas. Example: 05-09|Happy birthday, Alto!|35E0FF,FFFFFF")) {
            Holiday holiday = parseCustom(entry);
            if (holiday != null) {
                on.add(holiday);
            } else if (!entry.trim().isEmpty()) {
                Sum.LOGGER.warn("[celebrations] ignoring custom entry '{}'; expected MM-DD|greeting|colours", entry);
            }
        }
        holidays = Collections.unmodifiableList(on);
        generation++;
    }

    static List<LocalTime> parseTimes(String[] entries) {
        List<LocalTime> times = new ArrayList<>();
        for (String entry : entries) {
            try {
                LocalTime time = LocalTime.parse(entry.trim());
                if (!times.contains(time)) times.add(time);
            } catch (DateTimeException e) {
                Sum.LOGGER.warn("[celebrations] ignoring show time '{}'; expected HH:mm, such as 20:00", entry);
            }
        }
        return Collections.unmodifiableList(times);
    }

    @Nullable
    static Holiday parseCustom(String entry) {
        String[] parts = entry.split("\\|", 3);
        if (parts.length < 2 || parts[1].trim().isEmpty()) return null;
        MonthDay day;
        List<Integer> colors = new ArrayList<>();
        try {
            day = MonthDay.parse("--" + parts[0].trim());
            if (parts.length == 3) {
                for (String color : parts[2].split(",")) {
                    String hex = color.trim().replace("#", "");
                    if (!hex.isEmpty()) colors.add(Integer.parseInt(hex, 16) & 0xFFFFFF);
                }
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
        String greeting = parts[1].trim();
        // The id is how a player's "already seen it" mark is kept, so it must not depend on the
        // position in the list.
        String id = "custom_" + parts[0].trim() + "_" + Integer.toHexString(greeting.toLowerCase(Locale.ROOT).hashCode());
        int[] palette = colors.isEmpty() ? new int[] {0xFFC53A, 0xFFFFFF, 0x35E0FF}
            : colors.stream().mapToInt(Integer::intValue).toArray();
        // atYear turns Feb 29 into Feb 28 outside leap years.
        return Holiday.day(id, greeting, greeting, true, (year, tradition) -> day.atYear(year), palette);
    }

    static boolean isEnabled() { return enabled; }

    static boolean isChatMessages() { return chatMessages; }

    static boolean isLauncherShows() { return launcherShows; }

    static boolean isPlayerShows() { return playerShows; }

    static int getAwayShowSeconds() { return awayShowSeconds; }

    static int getHomeShowSeconds() { return homeShowSeconds; }

    static ZoneId getTimeZone() { return timeZone; }

    static List<LocalTime> getShowTimes() { return showTimes; }

    /** The holidays that are switched on, custom ones included. */
    static List<Holiday> getHolidays() { return holidays; }

    static int getGeneration() { return generation; }
}
