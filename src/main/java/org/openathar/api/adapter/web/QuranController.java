package org.openathar.api.adapter.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.openathar.api.adapter.web.dto.ErrorResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.EditionResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.PassageResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.SourceResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.SourcesResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.SurahIndexResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.SurahResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.TranslationResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.TranslationsResponse;
import org.openathar.api.adapter.web.dto.QuranResponses.VerseResponse;
import org.openathar.api.domain.QuranEdition;
import org.openathar.api.domain.QuranPassage;
import org.openathar.api.domain.QuranSource;
import org.openathar.api.domain.QuranSurah;
import org.openathar.api.port.in.QuranUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/quran")
@Tag(name = "Qur'an", description = "The Arabic text verbatim (Tanzil) with QuranEnc.com translations.")
public class QuranController {

    /** QuranEnc.com's republishing terms, passed on to every client with each edition. */
    static final String QURANENC_TERMS = "Republished verbatim from QuranEnc.com. Its terms: no modification, addition "
        + "or deletion of the content (footnotes included); clearly name the publisher and the source (QuranEnc.com); "
        + "mention the version number; keep this information with the text; update to the latest version issued by "
        + "the source; no inappropriate advertisements alongside it.";
    /**
     * The text only changes with a release (a new QuranEnc version is bundled then), so a day is safe —
     * and short enough that a corrected translation reaches clients quickly.
     */
    private static final CacheControl DAILY = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();
    private static final Pattern AYAH = Pattern.compile("(\\d{1,4})(?:-(\\d{1,4}))?");

    private final QuranUseCase useCase;

    public QuranController(QuranUseCase useCase) {
        this.useCase = useCase;
    }

    @Operation(
        summary = "List the surahs",
        description = """
            The 114 surahs in mushaf order with their Arabic, transliterated and \
            English names, Meccan/Medinan, revelation order and verse count. \
            Data: Tanzil Quran Metadata (CC BY 3.0). Cached for a day.""")
    @ApiResponse(responseCode = "200", description = "All surahs",
        content = @Content(schema = @Schema(implementation = SurahIndexResponse.class)))
    @SecurityRequirement(name = "ApiKeyAuth")
    @GetMapping
    public ResponseEntity<SurahIndexResponse> surahs() {
        var surahs = useCase.surahs().stream().map(QuranController::surah).toList();
        return ResponseEntity.ok().cacheControl(DAILY).body(new SurahIndexResponse(surahs, source(useCase.metadata())));
    }

    @Operation(
        summary = "List the translations",
        description = """
            The translations (and the Arabic tafsir al-Muyassar) that can be \
            requested next to the Arabic text, each with its QuranEnc.com version, \
            credit and the terms that come with it. Cached for a day.""")
    @ApiResponse(responseCode = "200", description = "The bundled editions",
        content = @Content(schema = @Schema(implementation = TranslationsResponse.class)))
    @SecurityRequirement(name = "ApiKeyAuth")
    @GetMapping("/translations")
    public ResponseEntity<TranslationsResponse> translations() {
        var list = useCase.editions().stream().map(QuranController::edition).toList();
        return ResponseEntity.ok().cacheControl(DAILY).body(new TranslationsResponse(list));
    }

    @Operation(
        summary = "A whole surah",
        description = """
            Every verse of a surah: the Arabic text exactly as the Tanzil Project \
            publishes it (Uthmani script, verbatim — its licence forbids any \
            change), juz, Mushaf page and prostration marks, plus the requested \
            translations exactly as QuranEnc.com publishes them, footnotes \
            included. `sources` carries the credit, version, URL and terms each \
            source requires — show them where you show the text. Cached for a day.""")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The surah",
            content = @Content(schema = @Schema(implementation = PassageResponse.class))),
        @ApiResponse(responseCode = "400", description = "Surah outside 1-114 or an unknown translation",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "ApiKeyAuth")
    @GetMapping("/{surah}")
    public ResponseEntity<PassageResponse> surah(
            @Parameter(description = "Surah number (1-114).", example = "112") @PathVariable int surah,
            @Parameter(description = "Edition key(s) from `GET /v1/quran/translations`; comma-separated or repeated. Default: Arabic only.",
                example = "english_saheeh")
            @RequestParam(name = "translation", required = false) List<String> translation) {
        return passage(useCase.passage(surah, null, null, translation));
    }

    @Operation(
        summary = "One verse or a range of verses",
        description = """
            Like `GET /v1/quran/{surah}`, limited to one verse (`255`) or an \
            inclusive range (`1-7`). A verse past the end of the surah is 404.""")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The verses",
            content = @Content(schema = @Schema(implementation = PassageResponse.class))),
        @ApiResponse(responseCode = "400", description = "Surah outside 1-114, a malformed verse or range, or an unknown translation",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "404", description = "The surah has fewer verses",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @SecurityRequirement(name = "ApiKeyAuth")
    @GetMapping("/{surah}/{ayah}")
    public ResponseEntity<PassageResponse> verses(
            @Parameter(description = "Surah number (1-114).", example = "2") @PathVariable int surah,
            @Parameter(description = "Verse number, or an inclusive range `from-to`.", example = "255") @PathVariable String ayah,
            @Parameter(description = "Edition key(s) from `GET /v1/quran/translations`; comma-separated or repeated. Default: Arabic only.",
                example = "english_saheeh")
            @RequestParam(name = "translation", required = false) List<String> translation) {
        Matcher m = AYAH.matcher(ayah);
        if (!m.matches()) throw new IllegalArgumentException("invalid ayah: " + ayah + " (use a number like 255 or a range like 1-7)");
        int from = Integer.parseInt(m.group(1));
        int to = m.group(2) != null ? Integer.parseInt(m.group(2)) : from;
        return passage(useCase.passage(surah, from, to, translation));
    }

    private ResponseEntity<PassageResponse> passage(QuranPassage p) {
        var verses = p.verses().stream().map(v -> {
            Map<String, TranslationResponse> translations = new LinkedHashMap<>();
            v.translations().forEach((key, t) -> translations.put(key, new TranslationResponse(t.text(), t.footnotes())));
            return new VerseResponse(v.surah() + ":" + v.ayah(), v.surah(), v.ayah(), v.arabic(), v.juz(), v.page(), v.sajda(),
                translations);
        }).toList();
        var sources = new SourcesResponse(source(useCase.text()), source(useCase.metadata()),
            p.editions().stream().map(QuranController::edition).toList());
        return ResponseEntity.ok().cacheControl(DAILY)
            .body(new PassageResponse(surah(p.surah()), p.from(), p.to(), verses, sources));
    }

    private static SurahResponse surah(QuranSurah s) {
        return new SurahResponse(s.number(), s.name(), s.transliteration(), s.englishName(), s.revelationType(),
            s.revelationOrder(), s.ayahs(), s.rukus());
    }

    private static SourceResponse source(QuranSource s) {
        return new SourceResponse(s.name(), s.credit(), s.url(), s.licence(), s.copyright());
    }

    private static EditionResponse edition(QuranEdition e) {
        return new EditionResponse(e.key(), e.language(), e.type(), e.title(), e.credit(), e.version(), e.lastUpdate(),
            "QuranEnc.com", e.url(), QURANENC_TERMS);
    }
}
