package org.openathar.api.application;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import org.openathar.api.domain.PrayerTimes;
import org.openathar.api.domain.PrayerTimesQuery;
import org.openathar.api.domain.RamadanCalendar;
import org.openathar.api.port.in.CalendarFeedUseCase;
import org.openathar.api.port.in.PrayerTimesUseCase;
import org.openathar.api.port.in.RamadanUseCase;
import org.springframework.stereotype.Service;

/**
 * iCalendar (RFC 5545) feeds of prayer times and of one Ramadan's suhur/iftar. Event times are written in UTC
 * (the calculation yields local wall-clock times plus the given UTC offset),
 * so every calendar app shows the right moment without a time zone database.
 * Each prayer is a short event; calendars re-fetch the feed on their own, so
 * it stays current as long as the subscription URL is used.
 */
@Service
public class CalendarFeedService implements CalendarFeedUseCase {

    static final int MAX_DAYS = 62;
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final int EVENT_MINUTES = 10;

    private static final Map<String, Map<String, String>> NAMES = Map.of(
        "en", Map.of("fajr", "Fajr", "sunrise", "Sunrise", "dhuhr", "Dhuhr", "asr", "Asr", "maghrib", "Maghrib", "isha", "Isha"),
        "de", Map.of("fajr", "Fadschr", "sunrise", "Sonnenaufgang", "dhuhr", "Dhuhr", "asr", "Asr", "maghrib", "Maghrib", "isha", "Ischa"),
        "ar", Map.of("fajr", "الفجر", "sunrise", "الشروق", "dhuhr", "الظهر", "asr", "العصر", "maghrib", "المغرب", "isha", "العشاء"));
    private static final Map<String, String> CALNAME = Map.of(
        "en", "Prayer times", "de", "Gebetszeiten", "ar", "مواقيت الصلاة");
    private static final Map<String, Map<String, String>> RAMADAN_NAMES = Map.of(
        "en", Map.of("calendar", "Ramadan", "suhur", "Suhur ends", "iftar", "Iftar"),
        "de", Map.of("calendar", "Ramadan", "suhur", "Ende des Suhur", "iftar", "Iftar"),
        "ar", Map.of("calendar", "رمضان", "suhur", "انتهاء السحور", "iftar", "الإفطار"));

    private final PrayerTimesUseCase prayerTimes;
    private final RamadanUseCase ramadan;

    public CalendarFeedService(PrayerTimesUseCase prayerTimes, RamadanUseCase ramadan) {
        this.prayerTimes = prayerTimes;
        this.ramadan = ramadan;
    }

    @Override
    public String prayerTimes(double lat, double lon, LocalDate from, int days, String method, double utcOffsetHours,
            String lang, boolean includeSunrise) {
        if (days < 1 || days > MAX_DAYS) throw new IllegalArgumentException("days must be between 1 and " + MAX_DAYS);
        Map<String, String> names = NAMES.get(lang);
        if (names == null) throw new IllegalArgumentException("unknown lang: " + lang + " (valid: en, de, ar)");
        String[] order = includeSunrise
            ? new String[] {"fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha"}
            : new String[] {"fajr", "dhuhr", "asr", "maghrib", "isha"};
        long offsetSeconds = Math.round(utcOffsetHours * 3600);
        String stamp = UTC.format(LocalDateTime.now(ZoneOffset.UTC));
        StringBuilder sb = new StringBuilder();
        header(sb, "Prayer times", CALNAME.get(lang));
        for (int i = 0; i < days; i++) {
            LocalDate day = from.plusDays(i);
            PrayerTimes t = prayerTimes.calculate(new PrayerTimesQuery(lat, lon, day, method, utcOffsetHours));
            LocalTime prev = null;
            LocalDate date = day;
            for (String name : order) {
                String value = switch (name) {
                    case "fajr" -> t.fajr();
                    case "sunrise" -> t.sunrise();
                    case "dhuhr" -> t.dhuhr();
                    case "asr" -> t.asr();
                    case "maghrib" -> t.maghrib();
                    default -> t.isha();
                };
                if (value == null) continue;
                LocalTime time = LocalTime.parse(value);
                if (prev != null && time.isBefore(prev)) date = date.plusDays(1);
                prev = time;
                event(sb, name + "-" + day + "-" + lat + "," + lon + "-" + t.method(), stamp,
                    LocalDateTime.of(date, time).minusSeconds(offsetSeconds), names.get(name));
            }
        }
        line(sb, "END:VCALENDAR");
        return sb.toString();
    }

    @Override
    public String ramadan(double lat, double lon, String method, Integer hijriYear, int adjust, String lang, LocalDate today) {
        Map<String, String> names = RAMADAN_NAMES.get(lang);
        if (names == null) throw new IllegalArgumentException("unknown lang: " + lang + " (valid: en, de, ar)");
        // The feed has no UTC offset: events are written in UTC anyway. The offset only decides which
        // calendar day a time belongs to, so the solar one (longitude / 15, whole hours) keeps Fajr and
        // Maghrib on their own day everywhere. Out-of-range longitudes are rejected by the calculation.
        double solarOffset = Math.max(-12, Math.min(12, Math.round(lon / 15)));
        RamadanCalendar r = ramadan.ramadan(lat, lon, method, solarOffset, hijriYear, adjust, today);
        long offsetSeconds = Math.round(solarOffset * 3600);
        String stamp = UTC.format(LocalDateTime.now(ZoneOffset.UTC));
        StringBuilder sb = new StringBuilder();
        header(sb, "Ramadan", names.get("calendar") + " " + r.hijriYear());
        for (RamadanCalendar.Day d : r.days()) {
            String id = d.date() + "-" + lat + "," + lon + "-" + r.method() + "-" + adjust;
            LocalTime suhur = d.suhurEnds() == null ? null : LocalTime.parse(d.suhurEnds());
            if (suhur != null) {
                event(sb, "suhur-" + id, stamp, LocalDateTime.of(d.date(), suhur).minusSeconds(offsetSeconds),
                    names.get("suhur") + " · " + names.get("calendar") + " " + d.day());
            }
            if (d.iftar() != null) {
                LocalTime iftar = LocalTime.parse(d.iftar());
                // HH:mm only: an iftar earlier than the end of suhur is past midnight.
                LocalDate date = suhur != null && iftar.isBefore(suhur) ? d.date().plusDays(1) : d.date();
                event(sb, "iftar-" + id, stamp, LocalDateTime.of(date, iftar).minusSeconds(offsetSeconds),
                    names.get("iftar") + " · " + names.get("calendar") + " " + d.day());
            }
        }
        line(sb, "END:VCALENDAR");
        return sb.toString();
    }

    private static void header(StringBuilder sb, String product, String name) {
        line(sb, "BEGIN:VCALENDAR");
        line(sb, "VERSION:2.0");
        line(sb, "PRODID:-//Athar//" + product + "//EN");
        line(sb, "CALSCALE:GREGORIAN");
        line(sb, "METHOD:PUBLISH");
        line(sb, "X-WR-CALNAME:" + escape(name));
        line(sb, "REFRESH-INTERVAL;VALUE=DURATION:PT12H");
        line(sb, "X-PUBLISHED-TTL:PT12H");
    }

    /** One short event starting at {@code startUtc}. */
    private static void event(StringBuilder sb, String uid, String stamp, LocalDateTime startUtc, String summary) {
        line(sb, "BEGIN:VEVENT");
        line(sb, "UID:" + uid + "@openathar.org");
        line(sb, "DTSTAMP:" + stamp);
        line(sb, "DTSTART:" + UTC.format(startUtc));
        line(sb, "DTEND:" + UTC.format(startUtc.plusMinutes(EVENT_MINUTES)));
        line(sb, "SUMMARY:" + escape(summary));
        line(sb, "TRANSP:TRANSPARENT");
        line(sb, "END:VEVENT");
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n");
    }

    /** RFC 5545 line: CRLF-terminated, folded at 75 octets (all our lines are short; fold defensively). */
    private static void line(StringBuilder sb, String s) {
        byte[] bytes = s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length <= 75) {
            sb.append(s).append("\r\n");
            return;
        }
        int start = 0;
        boolean first = true;
        while (start < s.length()) {
            int budget = first ? 75 : 74;
            int end = start;
            int used = 0;
            while (end < s.length()) {
                int cp = s.codePointAt(end);
                int len = new String(Character.toChars(cp)).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                if (used + len > budget) break;
                used += len;
                end += Character.charCount(cp);
            }
            sb.append(first ? "" : " ").append(s, start, end).append("\r\n");
            start = end;
            first = false;
        }
    }
}
