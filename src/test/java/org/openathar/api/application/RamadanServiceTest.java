package org.openathar.api.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.openathar.api.domain.PrayerTimes;
import org.openathar.api.domain.PrayerTimesQuery;
import org.openathar.api.domain.RamadanCalendar;

class RamadanServiceTest {

    private static final double LAT = 52.52;
    private static final double LON = 13.405;
    /** 1 Ramadan 1448 (Umm al-Qura); the month has 29 days, Eid al-Fitr is 1 Shawwal. */
    private static final LocalDate START_1448 = LocalDate.of(2027, 2, 8);
    private static final LocalDate EID_1448 = LocalDate.of(2027, 3, 9);

    private final PrayerTimesService prayer = new PrayerTimesService();
    private final HijriService hijri = new HijriService();
    private final RamadanService ramadan = new RamadanService(hijri, prayer);

    private RamadanCalendar berlin(Integer year, int adjust, LocalDate today) {
        return ramadan.ramadan(LAT, LON, "MWL", 1, year, adjust, today);
    }

    @Test
    void explicitYearGivesEveryDayWithFajrAndMaghribOfThePrayerTimeCalculation() {
        RamadanCalendar r = berlin(1448, 0, LocalDate.of(2020, 1, 1));
        assertEquals(1448, r.hijriYear());
        assertEquals(START_1448, r.start());
        assertEquals(EID_1448, r.eidAlFitr());
        assertEquals(ChronoUnit.DAYS.between(START_1448, EID_1448), r.days().size());
        assertEquals("MWL", r.method());
        for (int i = 0; i < r.days().size(); i++) {
            RamadanCalendar.Day d = r.days().get(i);
            assertEquals(i + 1, d.day());
            assertEquals(START_1448.plusDays(i), d.date());
            assertEquals(d.date().getDayOfWeek(), d.weekday());
            PrayerTimes t = prayer.calculate(new PrayerTimesQuery(LAT, LON, d.date(), "MWL", 1));
            assertEquals(t.fajr(), d.suhurEnds());
            assertEquals(t.maghrib(), d.iftar());
            assertEquals(t.isha(), d.isha());
        }
        assertEquals(DayOfWeek.MONDAY, r.days().getFirst().weekday());
        assertEquals("05:40", r.days().getFirst().suhurEnds());
        assertEquals("17:06", r.days().getFirst().iftar());
    }

    @Test
    void defaultYearIsTheRunningRamadanElseTheNext() {
        // Before Ramadan: the coming one.
        assertEquals(1448, berlin(null, 0, LocalDate.of(2026, 12, 16)).hijriYear());
        // Inside Ramadan: this one, first and last day included.
        assertEquals(1448, berlin(null, 0, START_1448).hijriYear());
        assertEquals(1448, berlin(null, 0, EID_1448.minusDays(1)).hijriYear());
        // On Eid day Ramadan is over: next year's (1449 starts 2028-01-28).
        RamadanCalendar next = berlin(null, 0, EID_1448);
        assertEquals(1449, next.hijriYear());
        assertEquals(LocalDate.of(2028, 1, 28), next.start());
    }

    @Test
    void adjustShiftsTheWholeMonthAndTheDefaultYearFollowsIt() {
        RamadanCalendar plain = berlin(1448, 0, START_1448);
        for (int adjust : new int[] {-1, 1}) {
            RamadanCalendar r = berlin(1448, adjust, START_1448);
            assertEquals(adjust, r.adjust());
            assertEquals(START_1448.plusDays(adjust), r.start());
            assertEquals(EID_1448.plusDays(adjust), r.eidAlFitr());
            assertEquals(plain.days().size(), r.days().size());
            assertEquals(START_1448.plusDays(adjust), r.days().getFirst().date());
        }
        // With +1 the unadjusted Eid date is still the last day of Ramadan.
        assertEquals(1448, berlin(null, 1, EID_1448).hijriYear());
        // With -1 the day before the unadjusted Eid is already Eid.
        assertEquals(1449, berlin(null, -1, EID_1448.minusDays(1)).hijriYear());
    }

    @Test
    void polarLocationGivesNullInsteadOfMadeUpTimes() {
        // Longyearbyen, Svalbard: the sun does not rise until mid-February, so there is no Maghrib.
        RamadanCalendar r = ramadan.ramadan(78.22, 15.65, "MWL", 1, 1448, 0, START_1448);
        assertNull(r.days().getFirst().iftar());
        assertTrue(r.days().stream().anyMatch(d -> d.iftar() != null), "the sun is back later in the month");
        assertEquals(r.days().size(), ChronoUnit.DAYS.between(r.start(), r.eidAlFitr()));
    }

    @Test
    void invalidInputIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> berlin(1448, 2, START_1448));
        assertThrows(IllegalArgumentException.class, () -> berlin(1448, -2, START_1448));
        assertThrows(IllegalArgumentException.class, () -> berlin(1700, 0, START_1448));
        assertThrows(IllegalArgumentException.class, () -> ramadan.ramadan(95, LON, "MWL", 1, 1448, 0, START_1448));
        assertThrows(IllegalArgumentException.class, () -> ramadan.ramadan(LAT, LON, "NOPE", 1, 1448, 0, START_1448));
        assertThrows(IllegalArgumentException.class, () -> ramadan.ramadan(LAT, LON, "MWL", 15, 1448, 0, START_1448));
    }

    @Test
    void feedHasSuhurAndIftarEventsInUtc() {
        CalendarFeedService feed = new CalendarFeedService(prayer, ramadan);
        String ics = feed.ramadan(LAT, LON, "MWL", 1448, 0, "en", START_1448);
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"));
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"));
        assertTrue(ics.contains("X-WR-CALNAME:Ramadan 1448\r\n"));
        assertEquals(2 * 29, ics.split("BEGIN:VEVENT", -1).length - 1);
        // Day 1 in Berlin: Fajr 05:40 and Maghrib 17:06 at UTC+1.
        assertTrue(ics.contains("DTSTART:20270208T044000Z\r\nDTEND:20270208T045000Z\r\nSUMMARY:Suhur ends · Ramadan 1\r\n"));
        assertTrue(ics.contains("DTSTART:20270208T160600Z\r\nDTEND:20270208T161600Z\r\nSUMMARY:Iftar · Ramadan 1\r\n"));
        assertTrue(feed.ramadan(LAT, LON, "MWL", 1448, 0, "ar", START_1448).contains("SUMMARY:الإفطار · رمضان 1\r\n"));
        // adjust moves the first event a day earlier.
        assertTrue(feed.ramadan(LAT, LON, "MWL", 1448, -1, "de", START_1448).contains("SUMMARY:Ende des Suhur · Ramadan 1"));
        assertTrue(feed.ramadan(LAT, LON, "MWL", 1448, -1, "en", START_1448).contains("DTSTART:20270207T"));
        assertThrows(IllegalArgumentException.class, () -> feed.ramadan(LAT, LON, "MWL", 1448, 0, "fr", START_1448));
        assertThrows(IllegalArgumentException.class, () -> feed.ramadan(LAT, 200, "MWL", 1448, 0, "en", START_1448));
    }

    @Test
    void feedSkipsEventsThatDoNotOccur() {
        CalendarFeedService feed = new CalendarFeedService(prayer, ramadan);
        String ics = feed.ramadan(78.22, 15.65, "MWL", 1448, 0, "en", START_1448);
        assertFalse(ics.contains("SUMMARY:Iftar · Ramadan 1\r\n"));
        assertTrue(ics.contains("SUMMARY:Suhur ends · Ramadan 1\r\n"));
    }
}
