package org.openathar.api.domain;

import java.time.LocalDate;

/** A QuranEnc.com translation or tafsir bundled with the API, with everything its terms require to be shown. */
public record QuranEdition(
        String key,
        String language,
        String type,
        String title,
        String credit,
        String version,
        LocalDate lastUpdate,
        String url,
        LocalDate fetchedAt) {
}
