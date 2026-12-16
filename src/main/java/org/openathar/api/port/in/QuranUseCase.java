package org.openathar.api.port.in;

import java.util.List;

import org.openathar.api.domain.QuranEdition;
import org.openathar.api.domain.QuranPassage;
import org.openathar.api.domain.QuranSource;
import org.openathar.api.domain.QuranSurah;

/** Use case: verbatim Qur'an text (Tanzil) with QuranEnc.com translations. */
public interface QuranUseCase {

    /** All 114 surahs in mushaf order. */
    List<QuranSurah> surahs();

    /** The bundled translations and tafsir. */
    List<QuranEdition> editions();

    /**
     * Verses {@code from}..{@code to} (inclusive) of a surah; {@code null} bounds mean the whole surah.
     *
     * @param editions edition keys to add next to the Arabic, possibly empty
     * @throws IllegalArgumentException for a surah outside 1-114, a malformed range or an unknown edition
     * @throws org.openathar.api.domain.ContentNotFoundException for a verse past the end of the surah
     */
    QuranPassage passage(int surah, Integer from, Integer to, List<String> editions);

    /** Attribution of the Arabic text (Tanzil Quran Text) incl. its verbatim copyright block. */
    QuranSource text();

    /** Attribution of the surah/juz/page metadata (Tanzil Quran Metadata). */
    QuranSource metadata();
}
