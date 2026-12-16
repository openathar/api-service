package org.openathar.api.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.openathar.api.domain.HijriMonth;
import org.openathar.api.domain.PrayerTimes;
import org.openathar.api.domain.PrayerTimesQuery;
import org.openathar.api.domain.RamadanCalendar;
import org.openathar.api.port.in.HijriUseCase;
import org.openathar.api.port.in.PrayerTimesUseCase;
import org.openathar.api.port.in.RamadanUseCase;
import org.springframework.stereotype.Service;

/**
 * Ramadan timetable. The month comes from the Umm al-Qura calendar (Hijri month 9),
 * the times from the prayer-time calculation: suhur ends at Fajr, iftar is Maghrib.
 * No arithmetic of its own beyond shifting the calculated month by {@code adjust} days.
 */
@Service
public class RamadanService implements RamadanUseCase {

    private static final int RAMADAN = 9;

    private final HijriUseCase hijri;
    private final PrayerTimesUseCase prayerTimes;

    public RamadanService(HijriUseCase hijri, PrayerTimesUseCase prayerTimes) {
        this.hijri = hijri;
        this.prayerTimes = prayerTimes;
    }

    @Override
    public RamadanCalendar ramadan(double lat, double lon, String method, double utcOffsetHours, Integer hijriYear,
            int adjust, LocalDate today) {
        if (adjust < -1 || adjust > 1) throw new IllegalArgumentException("adjust must be -1, 0 or 1: " + adjust);
        // Validates location, method and offset before any calendar work.
        new PrayerTimesQuery(lat, lon, LocalDate.EPOCH, method, utcOffsetHours);

        HijriMonth month;
        if (hijriYear != null) {
            month = hijri.month(hijriYear, RAMADAN, "en");
        } else {
            // The Ramadan running today, else the next one. On Eid day itself Ramadan is over.
            month = hijri.month(hijri.convert(today, "en").year(), RAMADAN, "en");
            if (!today.isBefore(eid(month, adjust))) month = hijri.month(month.year() + 1, RAMADAN, "en");
        }

        LocalDate start = month.days().getFirst().gregorianDate().plusDays(adjust);
        List<RamadanCalendar.Day> days = new ArrayList<>(month.length());
        String methodName = null;
        for (int i = 0; i < month.length(); i++) {
            LocalDate date = start.plusDays(i);
            PrayerTimes t = prayerTimes.calculate(new PrayerTimesQuery(lat, lon, date, method, utcOffsetHours));
            methodName = t.method();
            days.add(new RamadanCalendar.Day(i + 1, date, date.getDayOfWeek(), t.fajr(), t.maghrib(), t.isha()));
        }
        return new RamadanCalendar(month.year(), methodName, lat, lon, utcOffsetHours, adjust, start,
            eid(month, adjust), List.copyOf(days));
    }

    /** 1 Shawwal: the day after the last day of the (shifted) month. */
    private static LocalDate eid(HijriMonth ramadan, int adjust) {
        return ramadan.days().getLast().gregorianDate().plusDays(1L + adjust);
    }
}
