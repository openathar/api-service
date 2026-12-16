package org.openathar.api.adapter.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.openathar.api.adapter.web.dto.ErrorResponse;
import org.openathar.api.adapter.web.dto.RamadanResponse;
import org.openathar.api.adapter.web.dto.RamadanResponse.DayResponse;
import org.openathar.api.domain.RamadanCalendar;
import org.openathar.api.port.in.CalendarFeedUseCase;
import org.openathar.api.port.in.RamadanUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Ramadan", description = "Suhur and iftar times for a whole Ramadan.")
public class RamadanController {

    private static final MediaType CALENDAR = new MediaType("text", "calendar", StandardCharsets.UTF_8);
    private static final CacheControl FOREVER = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();
    /** Without `year` the answer means "this or the next Ramadan" and turns over on Eid. */
    private static final CacheControl HOURLY = CacheControl.maxAge(Duration.ofHours(1)).cachePublic();

    private final RamadanUseCase useCase;
    private final CalendarFeedUseCase feed;

    public RamadanController(RamadanUseCase useCase, CalendarFeedUseCase feed) {
        this.useCase = useCase;
        this.feed = feed;
    }

    @Operation(
        summary = "Ramadan timetable",
        description = """
            Every day of one Ramadan with the end of suhur (Fajr), iftar (Maghrib) \
            and Isha, as local HH:mm wall-clock strings — the same calculation as \
            `GET /v1/prayer-times`. The month is the Umm al-Qura month 9; `adjust` \
            shifts it by a day either way where the local moon sighting differs \
            (start, Eid and every date move together, the length stays). Without \
            `year` it is the Ramadan running today (in the location's local date) \
            or, if none is, the next one; on Eid day that is already next year's. \
            Where Fajr, Maghrib or Isha does not occur (polar day or night) the \
            field is `null`. With `year` the response is cached forever, \
            otherwise for an hour.""")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The timetable",
            content = @Content(schema = @Schema(implementation = RamadanResponse.class))),
        @ApiResponse(responseCode = "400", description = "Invalid parameters, an `adjust` other than -1/0/1, or a year outside 1300-1600 AH",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "ApiKeyAuth")
    @GetMapping("/v1/ramadan")
    public ResponseEntity<RamadanResponse> ramadan(
            @Parameter(description = "Latitude in decimal degrees.", example = "52.52") @RequestParam double lat,
            @Parameter(description = "Longitude in decimal degrees.", example = "13.405") @RequestParam double lon,
            @Parameter(description = "Calculation method (see `GET /v1/methods`).", schema = @Schema(defaultValue = "MWL"))
            @RequestParam(defaultValue = "MWL") String method,
            @Parameter(description = "Location's UTC offset in hours (-12..14).", example = "1") @RequestParam(defaultValue = "0") double utcOffset,
            @Parameter(description = "Hijri year. Defaults to the current Ramadan, or the next one.", example = "1448")
            @RequestParam(required = false) Integer year,
            @Parameter(description = "Shift the calculated month by -1, 0 or 1 days (moon sighting).", schema = @Schema(allowableValues = {"-1", "0", "1"}, defaultValue = "0"))
            @RequestParam(defaultValue = "0") int adjust) {
        // An out-of-range offset is rejected by the use case; "today" then only needs to be any valid date.
        LocalDate today = utcOffset >= -12 && utcOffset <= 14
            ? LocalDate.now(ZoneOffset.ofTotalSeconds((int) Math.round(utcOffset * 3600)))
            : LocalDate.now(ZoneOffset.UTC);
        RamadanCalendar r = useCase.ramadan(lat, lon, method, utcOffset, year, adjust, today);
        var days = r.days().stream()
            .map(d -> new DayResponse(d.day(), d.date(), d.weekday().name(), d.suhurEnds(), d.iftar(), d.isha()))
            .toList();
        RamadanResponse body = new RamadanResponse(r.hijriYear(), r.method(), r.latitude(), r.longitude(),
            r.utcOffsetHours(), r.adjust(), r.start(), r.eidAlFitr(), days);
        return ResponseEntity.ok().cacheControl(year != null ? FOREVER : HOURLY).body(body);
    }

    @Operation(
        summary = "Ramadan as a calendar feed (iCalendar)",
        description = """
            An iCalendar (`text/calendar`) feed with two short events for every \
            day of one Ramadan: the end of suhur (Fajr) and iftar (Maghrib). \
            Apple Calendar, Google Calendar and Outlook can subscribe to it by \
            URL. Event times are in UTC, so no UTC offset is needed. `year` and \
            `adjust` work as in `GET /v1/ramadan`; without `year` the feed is \
            the current or next Ramadan (by today's UTC date). A day without \
            Fajr or Maghrib (polar day or night) has no event for it. With \
            `year` the feed is cached forever, otherwise for an hour.""")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The feed",
            content = @Content(mediaType = "text/calendar", schema = @Schema(type = "string"))),
        @ApiResponse(responseCode = "400", description = "Invalid parameters",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "ApiKeyAuth")
    @GetMapping(value = "/v1/ramadan.ics", produces = "text/calendar;charset=UTF-8")
    public ResponseEntity<String> feed(
            @Parameter(example = "52.52") @RequestParam double lat,
            @Parameter(example = "13.405") @RequestParam double lon,
            @Parameter(description = "Calculation method (see `GET /v1/methods`).", schema = @Schema(defaultValue = "MWL"))
            @RequestParam(defaultValue = "MWL") String method,
            @Parameter(description = "Hijri year. Defaults to the current Ramadan, or the next one.", example = "1448")
            @RequestParam(required = false) Integer year,
            @Parameter(description = "Shift the calculated month by -1, 0 or 1 days (moon sighting).", schema = @Schema(allowableValues = {"-1", "0", "1"}, defaultValue = "0"))
            @RequestParam(defaultValue = "0") int adjust,
            @Parameter(description = "Language of the event names.", schema = @Schema(allowableValues = {"en", "de", "ar"}, defaultValue = "en"))
            @RequestParam(defaultValue = "en") String lang) {
        String body = feed.ramadan(lat, lon, method, year, adjust, lang, LocalDate.now(ZoneOffset.UTC));
        return ResponseEntity.ok().contentType(CALENDAR).cacheControl(year != null ? FOREVER : HOURLY).body(body);
    }
}
