package org.openathar.api.port.in;

import java.time.LocalDate;

import org.openathar.api.domain.RamadanCalendar;

/** Use case: suhur and iftar times for every day of one Ramadan. */
public interface RamadanUseCase {

    /**
     * @param hijriYear the Hijri year, or {@code null} for the Ramadan that is running on {@code today}
     *                  or, if none is, the next one
     * @param adjust    -1, 0 or 1: days the calculated start (and Eid) is shifted
     */
    RamadanCalendar ramadan(double lat, double lon, String method, double utcOffsetHours, Integer hijriYear, int adjust,
            LocalDate today);
}
