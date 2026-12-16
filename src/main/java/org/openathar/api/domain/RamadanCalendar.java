package org.openathar.api.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

/**
 * One Ramadan, day by day, with the end of suhur (Fajr), iftar (Maghrib) and Isha
 * as local wall-clock "HH:mm" strings — null where the event does not occur.
 * {@code adjust} shifts the calculated Umm al-Qura month by whole days (local moon sighting).
 */
public record RamadanCalendar(
        int hijriYear,
        String method,
        double latitude,
        double longitude,
        double utcOffsetHours,
        int adjust,
        LocalDate start,
        LocalDate eidAlFitr,
        List<Day> days) {

    public record Day(int day, LocalDate date, DayOfWeek weekday, String suhurEnds, String iftar, String isha) {
    }
}
