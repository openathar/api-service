package org.openathar.api.adapter.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** REST responses for GET /v1/quran/**. */
public final class QuranResponses {

    private QuranResponses() {
    }

    @Schema(description = "The 114 surahs in mushaf order.")
    public record SurahIndexResponse(List<SurahResponse> surahs, SourceResponse source) {
    }

    @Schema(description = "The bundled translations and tafsir. Use `key` as `translation`.")
    public record TranslationsResponse(List<EditionResponse> translations) {
    }

    @Schema(description = "Verses of one surah: the Arabic text verbatim (Tanzil, Uthmani script), the requested translations next to it, and the attribution every licence asks for.")
    public record PassageResponse(
            SurahResponse surah,
            @Schema(description = "First verse returned.", example = "255") int from,
            @Schema(description = "Last verse returned (inclusive).", example = "255") int to,
            List<VerseResponse> verses,
            SourcesResponse sources) {
    }

    @Schema(description = "Surah metadata (Tanzil Quran Metadata).")
    public record SurahResponse(
            @Schema(example = "2") int number,
            @Schema(description = "Arabic name.", example = "البقرة") String name,
            @Schema(example = "Al-Baqara") String transliteration,
            @Schema(example = "The Cow") String englishName,
            @Schema(allowableValues = {"Meccan", "Medinan"}, example = "Medinan") String revelationType,
            @Schema(description = "Position in the order of revelation.", example = "87") int revelationOrder,
            @Schema(description = "Number of verses.", example = "286") int ayahs,
            @Schema(example = "40") int rukus) {
    }

    @Schema(description = "One verse.")
    public record VerseResponse(
            @Schema(example = "2:255") String key,
            @Schema(example = "2") int surah,
            @Schema(example = "255") int ayah,
            @Schema(description = "Arabic text, verbatim from Tanzil (Uthmani). Tanzil puts the basmala at the start of the first verse of every surah except 1 and 9; it is kept, as the licence forbids changes.",
                example = "ٱللَّهُ لَآ إِلَٰهَ إِلَّا هُوَ ٱلْحَىُّ ٱلْقَيُّومُ ۚ …") String arabic,
            @Schema(description = "Juz (1-30).", example = "3") int juz,
            @Schema(description = "Page of the 604-page Medina Mushaf.", example = "42") int page,
            @Schema(description = "\"recommended\" or \"obligatory\" on a verse of prostration, else null.", nullable = true) String sajda,
            @Schema(description = "Requested editions by key, in request order. Empty without `translation`.")
            Map<String, TranslationResponse> translations) {
    }

    @Schema(description = "A translation or tafsir of one verse, exactly as QuranEnc.com publishes it.")
    public record TranslationResponse(
            @Schema(description = "Text including its footnote markers.") String text,
            @Schema(description = "Footnotes, null when there are none.", nullable = true) String footnotes) {
    }

    @Schema(description = "Attribution for everything in the response.")
    public record SourcesResponse(SourceResponse arabic, SourceResponse metadata, List<EditionResponse> translations) {
    }

    @Schema(description = "A Tanzil source with its licence and copyright notice.")
    public record SourceResponse(
            @Schema(example = "Tanzil Quran Text (Uthmani, Version 1.1)") String name,
            @Schema(example = "Tanzil Project") String credit,
            @Schema(example = "https://tanzil.net") String url,
            String licence,
            @Schema(description = "Copyright notice, verbatim. Must stay with any copy of the text.") String copyright) {
    }

    @Schema(description = "A QuranEnc.com edition: credit, version and source, as its terms require on every republication.")
    public record EditionResponse(
            @Schema(example = "english_saheeh") String key,
            @Schema(description = "ISO 639-1 language.", example = "en") String language,
            @Schema(allowableValues = {"translation", "tafsir"}, example = "translation") String type,
            @Schema(example = "English Translation - Noor International Center") String title,
            @Schema(description = "Publisher / translator to credit.", example = "Saheeh International · Noor International Center") String credit,
            @Schema(example = "1.1.2") String version,
            @Schema(description = "Date of this version at QuranEnc.com.", example = "2025-06-24") LocalDate lastUpdate,
            @Schema(example = "QuranEnc.com") String source,
            @Schema(example = "https://quranenc.com/en/browse/english_saheeh") String url,
            @Schema(description = "QuranEnc.com's terms for republishing, which apply to you as well.") String terms) {
    }
}
