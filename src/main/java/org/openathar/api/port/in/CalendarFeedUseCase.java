package org.openathar.api.port.in;

import java.time.LocalDate;

/** Use case: iCalendar feeds. */
public interface CalendarFeedUseCase {

    String prayerTimes(double lat, double lon, LocalDate from, int days, String method, double utcOffsetHours,
            String lang, boolean includeSunrise);

    /**
     * Two events per day of one Ramadan: end of suhur (Fajr) and iftar (Maghrib).
     *
     * @param hijriYear the Hijri year, or {@code null} for the current or next Ramadan as of {@code today}
     */
    String ramadan(double lat, double lon, String method, Integer hijriYear, int adjust, String lang, LocalDate today);
}
