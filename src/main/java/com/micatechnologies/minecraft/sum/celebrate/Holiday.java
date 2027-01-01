package com.micatechnologies.minecraft.sum.celebrate;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;

/** A day SUM can celebrate: when it falls, what to say, and what colours to fire. */
public final class Holiday {

    /** When a holiday falls in a given year. */
    interface DateRule {
        /**
         * @param tradition which reckoning to use where countries differ, see {@link Place#tradition}
         * @return the date, or null if it is not known for that year
         */
        @Nullable
        LocalDate dateIn(int year, Tradition tradition);
    }

    /** Whose calendar a place follows, for the few dates that differ between countries. */
    enum Tradition { DEFAULT, KOREA, VIETNAM }

    /** Somewhere that reaches midnight, and gets a mention in chat when it does. */
    static final class Place {
        final String name;
        final String zone;
        final Tradition tradition;

        Place(String name, String zone, Tradition tradition) {
            this.name = name;
            this.zone = zone;
            this.tradition = tradition;
        }
    }

    final String id;
    final String name;
    /** What chat says when the day starts on this server. */
    final String greeting;
    /** What chat says as the day reaches other places, with %s for their names. Null for a holiday
     *  that is only marked in the server's own time zone. */
    @Nullable
    final String placeGreeting;
    final List<Place> places;
    final boolean onByDefault;
    final int[] colors;
    final DateRule rule;

    private Holiday(String id, String name, String greeting, @Nullable String placeGreeting, List<Place> places,
                    boolean onByDefault, int[] colors, DateRule rule) {
        this.id = id;
        this.name = name;
        this.greeting = greeting;
        this.placeGreeting = placeGreeting;
        this.places = Collections.unmodifiableList(places);
        this.onByDefault = onByDefault;
        this.colors = colors;
        this.rule = rule;
    }

    static Holiday day(String id, String name, String greeting, boolean onByDefault, DateRule rule, int... colors) {
        return new Holiday(id, name, greeting, null, Collections.emptyList(), onByDefault, colors, rule);
    }

    static Holiday aroundTheWorld(String id, String name, String greeting, String placeGreeting, List<Place> places,
                                  DateRule rule, int... colors) {
        return new Holiday(id, name, greeting, placeGreeting, places, true, colors, rule);
    }

    public String getId() { return id; }

    public String getName() { return name; }

    @Nullable
    LocalDate dateIn(int year) {
        return rule.dateIn(year, Tradition.DEFAULT);
    }
}
