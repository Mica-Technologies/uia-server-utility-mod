package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.afk.AfkTracker;
import com.micatechnologies.minecraft.sum.celebrate.CelebrationCalendar.Moment;
import com.micatechnologies.minecraft.sum.celebrate.CelebrationSavedData.Launcher;
import com.micatechnologies.minecraft.sum.celebrate.FireworkShell.Size;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Watches the clock on the server and starts each celebration when its moment comes. */
public class CelebrationService {

    private static final String HOLIDAY_SHOW = "holiday";
    private static final Duration LOOK_AHEAD = Duration.ofHours(6);
    /**
     * Moments older than this are dropped. The clock stops for SUM while an empty server is paused,
     * and the first player back should not be met by half a day of greetings.
     */
    private static final Duration STALE = Duration.ofMinutes(2);

    private static final Deque<Moment> QUEUE = new ArrayDeque<>();
    private static Instant queuedUntil;
    private static int queuedGeneration = -1;

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) return;
        FireworkShows.tick(server);
        int tick = server.getTickCounter();
        if (!CelebrationConfig.isEnabled()) return;
        if (tick % 20 == 0) runDueMoments(server, Instant.now());
        if (tick % 100 == 50 && CelebrationConfig.isPlayerShows()) startPlayerShows(server);
    }

    /** Forgets everything, so the next world starts clean. */
    public static void clear() {
        QUEUE.clear();
        queuedUntil = null;
        FireworkShows.clear();
    }

    private static void runDueMoments(MinecraftServer server, Instant now) {
        if (queuedGeneration != CelebrationConfig.getGeneration()) {
            queuedGeneration = CelebrationConfig.getGeneration();
            QUEUE.clear();
            queuedUntil = null;
        }
        if (queuedUntil == null || !now.isBefore(queuedUntil)) {
            Instant oldest = now.minus(STALE);
            Instant from = queuedUntil == null ? now : queuedUntil.isBefore(oldest) ? oldest : queuedUntil;
            queuedUntil = now.plus(LOOK_AHEAD);
            QUEUE.addAll(CelebrationCalendar.between(from, queuedUntil, CelebrationConfig.getHolidays(),
                CelebrationConfig.getTimeZone(), CelebrationConfig.getShowTimes()));
        }
        while (!QUEUE.isEmpty() && !QUEUE.peek().at.isAfter(now)) {
            Moment moment = QUEUE.poll();
            if (!moment.at.isBefore(now.minus(STALE))) celebrate(server, moment);
        }
    }

    private static void celebrate(MinecraftServer server, Moment moment) {
        if (moment.message != null && CelebrationConfig.isChatMessages()) {
            announce(server, moment.message);
        }
        // Midnight always brings the greeting, but only brings a show if it is one of the show times.
        boolean show = !moment.here || moment.message == null
            || CelebrationConfig.getShowTimes().contains(LocalTime.MIDNIGHT);
        if (show && CelebrationConfig.isLauncherShows()) {
            startHolidayShow(server, moment.holiday, moment.here);
        }
    }

    private static void announce(MinecraftServer server, String message) {
        TextComponentString text = new TextComponentString("* " + message + " *");
        text.getStyle().setColor(TextFormatting.GOLD);
        server.getPlayerList().sendMessage(text);
    }

    private static int startHolidayShow(MinecraftServer server, Holiday holiday, boolean here) {
        List<Launcher> launchers = new ArrayList<>();
        for (Launcher launcher : CelebrationSavedData.get(server.getWorld(0)).all()) {
            if (launcher.holidays) launchers.add(launcher);
        }
        FireworkShows.start(HOLIDAY_SHOW, launchers, holiday.colors, Size.LARGE,
            here ? CelebrationConfig.getHomeShowSeconds() : CelebrationConfig.getAwayShowSeconds());
        return launchers.size();
    }

    /** Gives each player who has not had one yet today's show, once they are somewhere they can see it. */
    private static void startPlayerShows(MinecraftServer server) {
        LocalDate today = LocalDate.now(CelebrationConfig.getTimeZone());
        List<Holiday> holidays = CelebrationCalendar.on(today, CelebrationConfig.getHolidays());
        if (holidays.isEmpty()) return;
        CelebrationSavedData data = CelebrationSavedData.get(server.getWorld(0));
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || player.ticksExisted < 200 || AfkTracker.isAfk(player)
                || !player.world.provider.hasSkyLight() || !player.world.canSeeSky(new BlockPos(player).up())) {
                continue;
            }
            for (Holiday holiday : holidays) {
                if (!data.hasSeen(player.getUniqueID(), holiday.id, today.getYear())) {
                    data.markSeen(player.getUniqueID(), holiday.id, today.getYear());
                    FireworkShows.startForPlayer(player, holiday.colors);
                    break;
                }
            }
        }
    }

    /** Today's holiday colours, or a mix on an ordinary day. */
    static int[] todaysColors() {
        List<Holiday> today = CelebrationCalendar.on(LocalDate.now(CelebrationConfig.getTimeZone()),
            CelebrationConfig.getHolidays());
        return today.isEmpty() ? FireworkShows.MIXED : today.get(0).colors;
    }

    // --- For /sum celebrate ---

    /** Runs a holiday's celebration now, as if it had just begun here. Returns how many launchers took part. */
    public static int celebrateNow(MinecraftServer server, Holiday holiday) {
        announce(server, holiday.greeting);
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            FireworkShows.startForPlayer(player, holiday.colors);
        }
        return startHolidayShow(server, holiday, true);
    }

    public static int stopShows() {
        return FireworkShows.stopAll();
    }

    /** What is coming up in the next {@code days} days on this server, one line each. */
    public static List<String> upcoming(int days) {
        List<String> lines = new ArrayList<>();
        LocalDate today = LocalDate.now(CelebrationConfig.getTimeZone());
        for (int i = 0; i <= days; i++) {
            for (Holiday holiday : CelebrationCalendar.on(today.plusDays(i), CelebrationConfig.getHolidays())) {
                lines.add(today.plusDays(i) + "  " + holiday.getName());
            }
        }
        return lines;
    }
}
