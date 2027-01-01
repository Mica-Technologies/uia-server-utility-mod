package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.celebrate.Holiday.Place;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import javax.annotation.Nullable;

/** Works out when there is something to celebrate. Plain date arithmetic; knows nothing of Minecraft. */
final class CelebrationCalendar {

    /** Most places named in one message. */
    private static final int MAX_PLACES = 3;

    private CelebrationCalendar() {}

    /** A moment to celebrate. */
    static final class Moment {
        final Holiday holiday;
        final Instant at;
        /** Chat message, or null for a repeat show later in the day. */
        @Nullable
        final String message;
        /** True when the holiday reaches this server, rather than somewhere else in the world. */
        final boolean here;
        /** The year being celebrated. */
        final int year;

        Moment(Holiday holiday, Instant at, @Nullable String message, boolean here, int year) {
            this.holiday = holiday;
            this.at = at;
            this.message = message;
            this.here = here;
            this.year = year;
        }
    }

    /**
     * Every moment after {@code from} up to and including {@code to}, in order.
     *
     * @param home      the server's time zone
     * @param showTimes times of day, in that zone, for a show on the day itself; the first one is
     *                  also when the day is announced. Midnight is added if it is missing.
     */
    static List<Moment> between(Instant from, Instant to, Collection<Holiday> holidays, ZoneId home,
                                Collection<LocalTime> showTimes) {
        List<Moment> moments = new ArrayList<>();
        int firstYear = from.atZone(home).getYear() - 1;
        int lastYear = to.atZone(home).getYear() + 1;
        for (Holiday holiday : holidays) {
            for (int year = firstYear; year <= lastYear; year++) {
                addMoments(moments, holiday, year, from, to, home, showTimes);
            }
        }
        moments.sort(Comparator.comparing(m -> m.at));
        return moments;
    }

    private static void addMoments(List<Moment> out, Holiday holiday, int year, Instant from, Instant to,
                                   ZoneId home, Collection<LocalTime> showTimes) {
        Map<Instant, List<String>> byInstant = new TreeMap<>();
        for (Place place : holiday.places) {
            LocalDate date = holiday.rule.dateIn(year, place.tradition);
            if (date == null) continue;
            Instant at;
            try {
                at = date.atStartOfDay(ZoneId.of(place.zone)).toInstant();
            } catch (DateTimeException unknownToThisJava) {
                continue;
            }
            byInstant.computeIfAbsent(at, k -> new ArrayList<>()).add(place.name);
        }

        LocalDate date = holiday.dateIn(year);
        if (date != null) {
            Instant midnight = date.atStartOfDay(home).toInstant();
            List<String> alsoThere = pick(byInstant.remove(midnight), midnight);
            add(out, from, to, new Moment(holiday, midnight, alsoThere.isEmpty() ? holiday.greeting
                : holiday.greeting + " It has just arrived here, and in " + join(alsoThere) + ".", true, year));
            for (LocalTime time : showTimes) {
                if (!time.equals(LocalTime.MIDNIGHT)) {
                    add(out, from, to, new Moment(holiday, date.atTime(time).atZone(home).toInstant(), null, true, year));
                }
            }
        }
        for (Map.Entry<Instant, List<String>> entry : byInstant.entrySet()) {
            String message = String.format(holiday.placeGreeting, join(pick(entry.getValue(), entry.getKey())));
            add(out, from, to, new Moment(holiday, entry.getKey(), message, false, year));
        }
    }

    private static void add(List<Moment> out, Instant from, Instant to, Moment moment) {
        if (moment.at.isAfter(from) && !moment.at.isAfter(to)) {
            out.add(moment);
        }
    }

    /** A few of the names, a different few each year but always the same for the same moment. */
    private static List<String> pick(@Nullable List<String> names, Instant at) {
        if (names == null) return Collections.emptyList();
        List<String> shuffled = new ArrayList<>(names);
        Collections.shuffle(shuffled, new Random(at.getEpochSecond()));
        return shuffled.subList(0, Math.min(MAX_PLACES, shuffled.size()));
    }

    /** "A", "A and B", "A, B and C". */
    static String join(List<String> names) {
        int n = names.size();
        if (n <= 1) return n == 0 ? "" : names.get(0);
        return String.join(", ", names.subList(0, n - 1)) + " and " + names.get(n - 1);
    }

    /** The holidays that fall on {@code date}. */
    static List<Holiday> on(LocalDate date, Collection<Holiday> holidays) {
        List<Holiday> today = new ArrayList<>();
        for (Holiday holiday : holidays) {
            if (date.equals(holiday.dateIn(date.getYear()))) {
                today.add(holiday);
            }
        }
        return today;
    }
}
