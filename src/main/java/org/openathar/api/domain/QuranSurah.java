package org.openathar.api.domain;

/** Surah metadata from the Tanzil Quran Metadata. */
public record QuranSurah(
        int number,
        String name,
        String transliteration,
        String englishName,
        String revelationType,
        int revelationOrder,
        int ayahs,
        int rukus) {
}
