package com.micatechnologies.minecraft.sum.celebrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.micatechnologies.minecraft.sum.celebrate.CelebrationCalendar.Moment;
import com.micatechnologies.minecraft.sum.celebrate.Holiday.Place;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class CelebrationCalendarTest {

    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final List<LocalTime> MIDNIGHT = Collections.singletonList(LocalTime.MIDNIGHT);

    private static Holiday holiday(String id) {
        return Holidays.BUILT_IN.stream().filter(h -> h.id.equals(id)).findFirst().orElseThrow(AssertionError::new);
    }

    private static List<Moment> between(String from, String to, String id) {
        return CelebrationCalendar.between(Instant.parse(from), Instant.parse(to),
            Collections.singletonList(holiday(id)), NEW_YORK, MIDNIGHT);
    }

    @Test
    void newYearGoesRoundTheWorldOnce() {
        List<Moment> moments = between("2027-12-31T00:00:00Z", "2028-01-02T00:00:00Z", "new_years");
        assertEquals(Instant.parse("2027-12-31T10:00:00Z"), moments.get(0).at);
        assertEquals("Happy New Year, Kiritimati!", moments.get(0).message);
        assertEquals(Instant.parse("2028-01-01T12:00:00Z"), moments.get(moments.size() - 1).at);
        // 27 whole hours from UTC+14 to UTC-12, and the half and quarter hours between them.
        assertTrue(moments.size() >= 36, "only " + moments.size());
        assertEquals(1, moments.stream().filter(m -> m.here).count());
        assertEquals(moments.size(), moments.stream().map(m -> m.at).distinct().count());
    }

    @Test
    void theServersOwnMidnightGetsItsOwnGreeting() {
        Moment here = between("2028-01-01T04:59:00Z", "2028-01-01T05:00:00Z", "new_years").get(0);
        assertTrue(here.here);
        assertTrue(here.message.startsWith("Happy New Year! It has just arrived here, and in "), here.message);
    }

    @Test
    void aMomentBelongsToExactlyOneWindow() {
        assertEquals(1, between("2028-01-01T04:00:00Z", "2028-01-01T05:00:00Z", "new_years").size());
        assertEquals(0, between("2028-01-01T05:00:00Z", "2028-01-01T05:59:00Z", "new_years").size());
    }

    @Test
    void lunarNewYearFollowsEachCountrysCalendar() {
        List<Moment> moments = between("2027-02-05T00:00:00Z", "2027-02-08T00:00:00Z", "lunar_new_year");
        Moment seoul = moments.stream().filter(m -> m.message.contains("Seoul")).findFirst().orElseThrow(AssertionError::new);
        // Seollal 2027 is February 7, the day after it is New Year in Beijing.
        assertEquals(Instant.parse("2027-02-06T15:00:00Z"), seoul.at);
        assertTrue(moments.stream().anyMatch(m -> m.at.equals(Instant.parse("2027-02-05T16:00:00Z"))));
    }

    @Test
    void extraShowTimesCarryNoMessage() {
        List<Moment> moments = CelebrationCalendar.between(Instant.parse("2027-07-04T00:00:00Z"),
            Instant.parse("2027-07-05T12:00:00Z"), Collections.singletonList(holiday("independence_day")), NEW_YORK,
            Collections.singletonList(LocalTime.of(20, 0)));
        assertEquals(2, moments.size());
        assertEquals("Happy Fourth of July!", moments.get(0).message);
        assertNull(moments.get(1).message);
        assertEquals(Instant.parse("2027-07-05T00:00:00Z"), moments.get(1).at);
    }

    @Test
    void movableDates() {
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.easter(2027));
        assertEquals(LocalDate.of(2028, 4, 16), Holidays.easter(2028));
        assertEquals(LocalDate.of(2038, 4, 25), Holidays.easter(2038));
        assertEquals(LocalDate.of(2027, 11, 25), holiday("thanksgiving").dateIn(2027));
        assertEquals(LocalDate.of(2027, 9, 6), holiday("labor_day").dateIn(2027));
        assertEquals(LocalDate.of(2027, 2, 9), holiday("mardi_gras").dateIn(2027));
        assertNull(holiday("diwali").dateIn(2099));
    }

    @Test
    void everyZoneIsRealAndEveryIdIsUnique() {
        Set<String> ids = new HashSet<>();
        for (Holiday holiday : Holidays.BUILT_IN) {
            assertTrue(ids.add(holiday.id), holiday.id);
            assertNotNull(holiday.dateIn(2027), holiday.id);
            for (Place place : holiday.places) {
                ZoneId.of(place.zone);
            }
        }
        Set<String> onByDefault = Holidays.BUILT_IN.stream().filter(h -> h.onByDefault).map(h -> h.id)
            .collect(Collectors.toSet());
        assertEquals(new HashSet<>(Arrays.asList("new_years", "lunar_new_year", "christmas", "halloween",
            "independence_day", "thanksgiving")), onByDefault);
    }

    @Test
    void joinsNames() {
        assertEquals("A", CelebrationCalendar.join(Collections.singletonList("A")));
        assertEquals("A and B", CelebrationCalendar.join(Arrays.asList("A", "B")));
        assertEquals("A, B and C", CelebrationCalendar.join(Arrays.asList("A", "B", "C")));
    }

    @Test
    void customHolidays() {
        Holiday birthday = CelebrationConfig.parseCustom("05-09|Happy birthday!|35E0FF, #FFFFFF");
        assertNotNull(birthday);
        assertEquals(LocalDate.of(2027, 5, 9), birthday.dateIn(2027));
        assertEquals(2, birthday.colors.length);
        assertEquals(0x35E0FF, birthday.colors[0]);
        assertFalse(CelebrationConfig.parseCustom("05-09|No colours").colors.length == 0);
        assertNull(CelebrationConfig.parseCustom("13-40|Nope"));
        assertNull(CelebrationConfig.parseCustom("05-09"));
        assertNull(CelebrationConfig.parseCustom("05-09|Hi|notacolour"));
    }
}
