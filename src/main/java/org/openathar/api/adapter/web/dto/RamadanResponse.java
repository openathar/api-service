package org.openathar.api.adapter.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/** REST response for GET /v1/ramadan. */
@Schema(description = "One Ramadan day by day: end of suhur (Fajr), iftar (Maghrib) and Isha as local HH:mm wall-clock strings.")
public record RamadanResponse(
        @Schema(description = "Hijri year of this Ramadan.", example = "1448") int hijriYear,
        @Schema(description = "Calculation method used.", example = "MWL") String method,
        @Schema(description = "Latitude echoed back.", example = "52.52") double lat,
        @Schema(description = "Longitude echoed back.", example = "13.405") double lon,
        @Schema(description = "UTC offset applied to render local wall-clock times.", example = "1") double utcOffset,
        @Schema(description = "Days the calculated Umm al-Qura month was shifted (-1, 0 or 1).", example = "0") int adjust,
        @Schema(description = "Gregorian date of 1 Ramadan (after `adjust`).", example = "2027-02-08") LocalDate start,
        @Schema(description = "Gregorian date of Eid al-Fitr, 1 Shawwal (after `adjust`).", example = "2027-03-10") LocalDate eidAlFitr,
        List<DayResponse> days) {

    @Schema(description = "One fasting day.")
    public record DayResponse(
            @Schema(description = "Day of Ramadan (1-30).", example = "1") int day,
            @Schema(example = "2027-02-08") LocalDate date,
            @Schema(description = "English weekday name.", example = "MONDAY") String weekday,
            @Schema(description = "End of suhur = Fajr. null where Fajr does not occur (polar day or night).", nullable = true, example = "05:31") String suhurEnds,
            @Schema(description = "Iftar = Maghrib. null where Maghrib does not occur (polar day or night).", nullable = true, example = "17:21") String iftar,
            @Schema(description = "Isha. null where it does not occur.", nullable = true, example = "18:59") String isha) {
    }
}
