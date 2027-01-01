package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.celebrate.Holiday.DateRule;
import com.micatechnologies.minecraft.sum.celebrate.Holiday.Place;
import com.micatechnologies.minecraft.sum.celebrate.Holiday.Tradition;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The built-in holidays.
 *
 * <p>Holidays whose date moves with a lunar calendar use tables rather than arithmetic. Java 8 has
 * no Chinese or Hindu calendar, and general-purpose ones get the close calls wrong: the new moon of
 * 2027 falls at 23:56 in Beijing, and libraries that round it put Chinese New Year a day late.
 */
public final class Holidays {

    private static final int RED = 0xFF2A2A;
    private static final int WHITE = 0xFFFFFF;
    private static final int BLUE = 0x3A6BFF;
    private static final int GOLD = 0xFFC53A;
    private static final int GREEN = 0x2FE05A;
    private static final int ORANGE = 0xFF7A1A;
    private static final int PURPLE = 0xA63CFF;
    private static final int PINK = 0xFF5FB0;
    private static final int CYAN = 0x35E0FF;
    private static final int YELLOW = 0xFFF04A;

    private Holidays() {}

    public static final List<Holiday> BUILT_IN = Collections.unmodifiableList(Arrays.asList(
        Holiday.aroundTheWorld("new_years", "New Year's Day", "Happy New Year!", "Happy New Year, %s!",
            newYearPlaces(), fixed(1, 1), GOLD, WHITE, CYAN, PINK, PURPLE),
        Holiday.aroundTheWorld("lunar_new_year", "Lunar New Year", "Happy Lunar New Year!",
            "Happy Lunar New Year, %s!", lunarNewYearPlaces(), Holidays::lunarNewYear, RED, GOLD, ORANGE),
        Holiday.day("christmas", "Christmas", "Merry Christmas!", true, fixed(12, 25), RED, GREEN, WHITE, GOLD),
        Holiday.day("halloween", "Halloween", "Happy Halloween!", true, fixed(10, 31), ORANGE, PURPLE, GREEN),
        Holiday.day("independence_day", "US Independence Day", "Happy Fourth of July!", true, fixed(7, 4),
            RED, WHITE, BLUE),
        Holiday.day("thanksgiving", "US Thanksgiving", "Happy Thanksgiving!", true,
            nthWeekday(Month.NOVEMBER, DayOfWeek.THURSDAY, 4), ORANGE, GOLD, RED),

        Holiday.day("valentines_day", "Valentine's Day", "Happy Valentine's Day!", false, fixed(2, 14),
            PINK, RED, WHITE),
        Holiday.day("mardi_gras", "Mardi Gras", "Happy Mardi Gras!", false, easterPlus(-47), PURPLE, GREEN, GOLD),
        Holiday.day("st_patricks_day", "St. Patrick's Day", "Happy St. Patrick's Day!", false, fixed(3, 17),
            GREEN, WHITE, GOLD),
        Holiday.day("easter", "Easter", "Happy Easter!", false, easterPlus(0), PINK, YELLOW, CYAN, GREEN),
        Holiday.day("earth_day", "Earth Day", "Happy Earth Day!", false, fixed(4, 22), GREEN, BLUE, CYAN),
        Holiday.day("cinco_de_mayo", "Cinco de Mayo", "Happy Cinco de Mayo!", false, fixed(5, 5), GREEN, WHITE, RED),
        Holiday.day("juneteenth", "Juneteenth", "Happy Juneteenth!", false, fixed(6, 19), RED, GREEN, GOLD),
        Holiday.day("canada_day", "Canada Day", "Happy Canada Day!", false, fixed(7, 1), RED, WHITE),
        Holiday.day("bastille_day", "Bastille Day", "Happy Bastille Day!", false, fixed(7, 14), BLUE, WHITE, RED),
        Holiday.day("labor_day", "US Labor Day", "Happy Labor Day!", false,
            nthWeekday(Month.SEPTEMBER, DayOfWeek.MONDAY, 1), RED, WHITE, BLUE),
        Holiday.day("bonfire_night", "Bonfire Night", "Happy Bonfire Night!", false, fixed(11, 5),
            ORANGE, GOLD, RED),
        Holiday.day("christmas_eve", "Christmas Eve", "Happy Christmas Eve!", false, fixed(12, 24),
            RED, GREEN, WHITE),
        Holiday.day("new_years_eve", "New Year's Eve", "Happy New Year's Eve!", false, fixed(12, 31),
            GOLD, WHITE, CYAN),
        Holiday.day("diwali", "Diwali", "Happy Diwali!", false, table(
            "2027-10-29 2028-10-17 2029-11-05 2030-10-26 2031-11-14 2032-11-02 2033-10-22 2034-11-10 2035-10-30"),
            GOLD, ORANGE, PINK, PURPLE),
        Holiday.day("hanukkah", "Hanukkah", "Happy Hanukkah!", false, table(
            "2027-12-25 2028-12-13 2029-12-02 2030-12-21 2031-12-10 2032-11-28 2033-12-17 2034-12-07 2035-12-26 "
                + "2036-12-14 2037-12-03 2038-12-22 2039-12-12 2040-11-30"), BLUE, WHITE, GOLD),
        // Saudi Arabia's Umm al-Qura calendar. Countries that go by sighting may be a day apart.
        Holiday.day("eid_al_fitr", "Eid al-Fitr", "Eid Mubarak!", false, table(
            "2027-03-09 2028-02-26 2029-02-14 2030-02-04 2031-01-24 2032-01-14 2033-01-03 2034-12-12 2035-12-01 "
                + "2036-11-19 2037-11-09 2038-10-29 2039-10-19 2040-10-07"), GREEN, WHITE, GOLD),
        Holiday.day("eid_al_adha", "Eid al-Adha", "Eid Mubarak!", false, table(
            "2027-05-16 2028-05-05 2029-04-24 2030-04-13 2031-04-02 2032-03-22 2033-03-12 2034-03-01 2035-02-19 "
                + "2036-02-08 2037-01-27 2038-01-16 2039-01-05 2040-12-15"), GREEN, WHITE, GOLD)
    ));

    // --- Date rules ---

    static DateRule fixed(int month, int day) {
        return (year, tradition) -> LocalDate.of(year, month, day);
    }

    private static DateRule nthWeekday(Month month, DayOfWeek weekday, int n) {
        return (year, tradition) -> LocalDate.of(year, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(n, weekday));
    }

    private static DateRule easterPlus(int days) {
        return (year, tradition) -> easter(year).plusDays(days);
    }

    /** Western Easter Sunday, by the anonymous Gregorian algorithm. */
    static LocalDate easter(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30;
        int l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int n = h + l - 7 * m + 114;
        return LocalDate.of(year, n / 31, n % 31 + 1);
    }

    private static DateRule table(String dates) {
        Map<Integer, LocalDate> byYear = parseTable(dates);
        return (year, tradition) -> byYear.get(year);
    }

    private static Map<Integer, LocalDate> parseTable(String dates) {
        Map<Integer, LocalDate> byYear = new HashMap<>();
        for (String entry : dates.split(" ")) {
            LocalDate date = LocalDate.parse(entry);
            byYear.put(date.getYear(), date);
        }
        return byYear;
    }

    private static final Map<Integer, LocalDate> LUNAR_NEW_YEAR = parseTable(
        "2027-02-06 2028-01-26 2029-02-13 2030-02-03 2031-01-23 2032-02-11 2033-01-31 2034-02-19 2035-02-08 "
            + "2036-01-28 2037-02-15 2038-02-04 2039-01-24 2040-02-12 2041-02-01 2042-01-22 2043-02-10 2044-01-30 "
            + "2045-02-17 2046-02-06 2047-01-26 2048-02-14 2049-02-02 2050-01-23");

    /**
     * The day begins with the new moon, as seen from Beijing, Seoul or Hanoi. Those are an hour
     * apart, so when it falls close to midnight they disagree about the date.
     */
    private static LocalDate lunarNewYear(int year, Tradition tradition) {
        if (tradition == Tradition.KOREA) {
            if (year == 2027) return LocalDate.of(2027, 2, 7);
            if (year == 2028) return LocalDate.of(2028, 1, 27);
        }
        if (tradition == Tradition.VIETNAM && year == 2030) {
            return LocalDate.of(2030, 2, 2);
        }
        return LUNAR_NEW_YEAR.get(year);
    }

    // --- Places ---

    /** Every UTC offset people live in, so New Year makes the whole trip around the world. */
    private static List<Place> newYearPlaces() {
        return places(
            "Pacific/Kiritimati", "Kiritimati",
            "Pacific/Chatham", "the Chatham Islands",
            "Pacific/Auckland", "Auckland", "Pacific/Auckland", "Wellington", "Pacific/Apia", "Samoa",
            "Pacific/Tongatapu", "Tonga",
            "Pacific/Fiji", "Fiji", "Pacific/Majuro", "the Marshall Islands", "Pacific/Tarawa", "Tarawa",
            "Australia/Sydney", "Sydney", "Australia/Melbourne", "Melbourne", "Pacific/Noumea", "New Caledonia",
            "Australia/Adelaide", "Adelaide",
            "Australia/Brisbane", "Brisbane", "Pacific/Guam", "Guam", "Pacific/Port_Moresby", "Port Moresby",
            "Australia/Darwin", "Darwin",
            "Asia/Tokyo", "Tokyo", "Asia/Tokyo", "Osaka", "Asia/Seoul", "Seoul", "Pacific/Palau", "Palau",
            "Asia/Shanghai", "Beijing", "Asia/Shanghai", "Shanghai", "Asia/Hong_Kong", "Hong Kong",
            "Asia/Singapore", "Singapore", "Asia/Manila", "Manila", "Asia/Taipei", "Taipei", "Australia/Perth", "Perth",
            "Asia/Bangkok", "Bangkok", "Asia/Jakarta", "Jakarta", "Asia/Ho_Chi_Minh", "Hanoi",
            "Asia/Yangon", "Yangon",
            "Asia/Dhaka", "Dhaka", "Asia/Thimphu", "Bhutan",
            "Asia/Kathmandu", "Kathmandu",
            "Asia/Kolkata", "Mumbai", "Asia/Kolkata", "New Delhi", "Asia/Colombo", "Colombo",
            "Asia/Karachi", "Karachi", "Asia/Tashkent", "Tashkent", "Indian/Maldives", "the Maldives",
            "Asia/Kabul", "Kabul",
            "Asia/Dubai", "Dubai", "Indian/Mauritius", "Mauritius", "Asia/Tbilisi", "Tbilisi",
            "Asia/Tehran", "Tehran",
            "Europe/Istanbul", "Istanbul", "Africa/Nairobi", "Nairobi", "Asia/Riyadh", "Riyadh",
            "Africa/Addis_Ababa", "Addis Ababa",
            "Europe/Athens", "Athens", "Africa/Cairo", "Cairo", "Africa/Johannesburg", "Cape Town",
            "Europe/Helsinki", "Helsinki", "Europe/Kiev", "Kyiv",
            "Europe/Paris", "Paris", "Europe/Berlin", "Berlin", "Europe/Rome", "Rome", "Europe/Madrid", "Madrid",
            "Africa/Lagos", "Lagos", "Europe/Stockholm", "Stockholm", "Europe/Amsterdam", "Amsterdam",
            "Europe/London", "London", "Europe/Dublin", "Dublin", "Europe/Lisbon", "Lisbon",
            "Atlantic/Reykjavik", "Reykjavik", "Africa/Accra", "Accra",
            "Atlantic/Azores", "the Azores", "Atlantic/Cape_Verde", "Cape Verde",
            "America/Noronha", "Fernando de Noronha", "Atlantic/South_Georgia", "South Georgia",
            "America/Sao_Paulo", "Rio de Janeiro", "America/Argentina/Buenos_Aires", "Buenos Aires",
            "America/Santiago", "Santiago",
            "America/St_Johns", "St. John's, Newfoundland",
            "America/Halifax", "Halifax", "America/Puerto_Rico", "San Juan", "Atlantic/Bermuda", "Bermuda",
            "America/New_York", "New York", "America/New_York", "Boston", "America/Toronto", "Toronto",
            "America/Bogota", "Bogotá", "America/Jamaica", "Kingston",
            "America/Chicago", "Chicago", "America/Mexico_City", "Mexico City", "America/Winnipeg", "Winnipeg",
            "America/Costa_Rica", "San José",
            "America/Denver", "Denver", "America/Phoenix", "Phoenix", "America/Edmonton", "Calgary",
            "America/Los_Angeles", "Los Angeles", "America/Los_Angeles", "Seattle", "America/Vancouver", "Vancouver",
            "America/Anchorage", "Anchorage", "Pacific/Gambier", "the Gambier Islands",
            "Pacific/Marquesas", "the Marquesas Islands",
            "Pacific/Honolulu", "Honolulu", "Pacific/Tahiti", "Tahiti",
            "Pacific/Pago_Pago", "American Samoa", "Pacific/Niue", "Niue",
            "Etc/GMT+12", "Baker Island");
    }

    private static List<Place> lunarNewYearPlaces() {
        List<Place> places = places(
            "Australia/Sydney", "Sydney", "Australia/Melbourne", "Melbourne",
            "Asia/Shanghai", "Beijing", "Asia/Shanghai", "Shanghai", "Asia/Hong_Kong", "Hong Kong",
            "Asia/Taipei", "Taipei", "Asia/Singapore", "Singapore", "Asia/Kuala_Lumpur", "Kuala Lumpur",
            "Asia/Manila", "Manila",
            "Asia/Bangkok", "Bangkok", "Asia/Jakarta", "Jakarta",
            "Europe/Paris", "Paris", "Europe/London", "London",
            "America/New_York", "New York", "America/New_York", "Boston", "America/Toronto", "Toronto",
            "America/Chicago", "Chicago",
            "America/Los_Angeles", "San Francisco", "America/Los_Angeles", "Los Angeles",
            "America/Vancouver", "Vancouver",
            "Pacific/Honolulu", "Honolulu");
        places.add(new Place("Seoul", "Asia/Seoul", Tradition.KOREA));
        places.add(new Place("Busan", "Asia/Seoul", Tradition.KOREA));
        places.add(new Place("Hanoi", "Asia/Ho_Chi_Minh", Tradition.VIETNAM));
        places.add(new Place("Ho Chi Minh City", "Asia/Ho_Chi_Minh", Tradition.VIETNAM));
        return places;
    }

    private static List<Place> places(String... zonesAndNames) {
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < zonesAndNames.length; i += 2) {
            places.add(new Place(zonesAndNames[i + 1], zonesAndNames[i], Tradition.DEFAULT));
        }
        return places;
    }
}
