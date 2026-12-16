package org.openathar.api.domain;

import java.util.List;
import java.util.Map;

/** A run of verses of one surah, Arabic verbatim, with the requested editions next to it. */
public record QuranPassage(QuranSurah surah, int from, int to, List<Verse> verses, List<QuranEdition> editions) {

    /**
     * @param juz         juz (1-30) the verse is in
     * @param page        page (1-604) of the Medina Mushaf the verse is on
     * @param sajda       "recommended" or "obligatory" for a prostration verse, else null
     * @param translations edition key → text, in the requested order
     */
    public record Verse(int surah, int ayah, String arabic, int juz, int page, String sajda,
            Map<String, Translation> translations) {
    }

    /** Text and footnotes exactly as QuranEnc.com publishes them; footnotes null when there are none. */
    public record Translation(String text, String footnotes) {
    }
}
