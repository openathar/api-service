package org.openathar.api.adapter.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.openathar.api.application.CalendarFeedService;
import org.openathar.api.application.HijriService;
import org.openathar.api.application.PrayerTimesService;
import org.openathar.api.application.QuranService;
import org.openathar.api.application.RamadanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The Ramadan and Qur'an endpoints over the real services (no mocks below the controller). */
@WebMvcTest({RamadanController.class, QuranController.class})
@Import({RamadanService.class, HijriService.class, PrayerTimesService.class, CalendarFeedService.class, QuranService.class})
class RamadanQuranWebMvcTest {

    private static final String IMMUTABLE = "max-age=31536000, public, immutable";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    StringRedisTemplate redis;

    @Test
    void ramadanWithYearFollowsTheContractAndIsImmutable() throws Exception {
        mvc.perform(get("/v1/ramadan").param("lat", "52.52").param("lon", "13.405").param("utcOffset", "1").param("year", "1448"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", IMMUTABLE))
            .andExpect(jsonPath("$.hijriYear").value(1448))
            .andExpect(jsonPath("$.method").value("MWL"))
            .andExpect(jsonPath("$.lat").value(52.52))
            .andExpect(jsonPath("$.lon").value(13.405))
            .andExpect(jsonPath("$.utcOffset").value(1.0))
            .andExpect(jsonPath("$.adjust").value(0))
            .andExpect(jsonPath("$.start").value("2027-02-08"))
            .andExpect(jsonPath("$.eidAlFitr").value("2027-03-09"))
            .andExpect(jsonPath("$.days.length()").value(29))
            .andExpect(jsonPath("$.days[0].day").value(1))
            .andExpect(jsonPath("$.days[0].date").value("2027-02-08"))
            .andExpect(jsonPath("$.days[0].weekday").value("MONDAY"))
            .andExpect(jsonPath("$.days[0].suhurEnds").value("05:40"))
            .andExpect(jsonPath("$.days[0].iftar").value("17:06"))
            .andExpect(jsonPath("$.days[0].isha").value("18:55"));
    }

    @Test
    void ramadanWithoutYearIsCachedForAnHour() throws Exception {
        mvc.perform(get("/v1/ramadan").param("lat", "52.52").param("lon", "13.405"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "max-age=3600, public"))
            .andExpect(jsonPath("$.hijriYear").isNumber());
    }

    @Test
    void ramadanAdjustAndPolarNulls() throws Exception {
        mvc.perform(get("/v1/ramadan").param("lat", "52.52").param("lon", "13.405").param("year", "1448").param("adjust", "-1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.adjust").value(-1))
            .andExpect(jsonPath("$.start").value("2027-02-07"))
            .andExpect(jsonPath("$.eidAlFitr").value("2027-03-08"));
        mvc.perform(get("/v1/ramadan").param("lat", "78.22").param("lon", "15.65").param("utcOffset", "1").param("year", "1448"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.days[0].iftar").doesNotExist())
            .andExpect(jsonPath("$.days[0].suhurEnds").isString());
    }

    @Test
    void ramadanInvalidParametersAre400WithTheErrorShape() throws Exception {
        mvc.perform(get("/v1/ramadan").param("lat", "52.52").param("lon", "13.405").param("adjust", "2"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value(containsString("adjust")))
            .andExpect(header().doesNotExist("Cache-Control"));
        mvc.perform(get("/v1/ramadan").param("lat", "95").param("lon", "13.405"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value(containsString("latitude")));
        mvc.perform(get("/v1/ramadan").param("lat", "52.52").param("lon", "13.405").param("year", "1700"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").exists());
        mvc.perform(get("/v1/ramadan").param("lat", "52.52").param("lon", "13.405").param("year", "abc"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value(containsString("year")));
        mvc.perform(get("/v1/ramadan").param("lon", "13.405"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("missing required parameter: lat"));
        mvc.perform(get("/v1/ramadan").param("lat", "52.52").param("lon", "13.405").param("utcOffset", "20"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value(containsString("utcOffset")));
    }

    @Test
    void ramadanFeedIsACalendar() throws Exception {
        mvc.perform(get("/v1/ramadan.ics").param("lat", "52.52").param("lon", "13.405").param("year", "1448").param("lang", "de"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", startsWith("text/calendar")))
            .andExpect(header().string("Cache-Control", IMMUTABLE))
            .andExpect(content().string(containsString("SUMMARY:Ende des Suhur · Ramadan 1\r\n")));
        mvc.perform(get("/v1/ramadan.ics").param("lat", "52.52").param("lon", "13.405"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "max-age=3600, public"));
        mvc.perform(get("/v1/ramadan.ics").param("lat", "52.52").param("lon", "13.405").param("lang", "fr"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value(containsString("lang")));
    }

    @Test
    void quranVerseWithTranslationAndAttribution() throws Exception {
        mvc.perform(get("/v1/quran/2/255").param("translation", "english_saheeh"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "max-age=86400, public"))
            .andExpect(jsonPath("$.surah.number").value(2))
            .andExpect(jsonPath("$.surah.transliteration").value("Al-Baqara"))
            .andExpect(jsonPath("$.from").value(255))
            .andExpect(jsonPath("$.to").value(255))
            .andExpect(jsonPath("$.verses.length()").value(1))
            .andExpect(jsonPath("$.verses[0].key").value("2:255"))
            .andExpect(jsonPath("$.verses[0].arabic").isString())
            .andExpect(jsonPath("$.verses[0].juz").value(3))
            .andExpect(jsonPath("$.verses[0].page").value(42))
            .andExpect(jsonPath("$.verses[0].translations.english_saheeh.text").value(startsWith("Allāh - there is no deity except Him")))
            .andExpect(jsonPath("$.sources.arabic.credit").value("Tanzil Project"))
            .andExpect(jsonPath("$.sources.arabic.url").value("https://tanzil.net"))
            .andExpect(jsonPath("$.sources.arabic.copyright").value(containsString("CHANGING IT IS NOT ALLOWED")))
            .andExpect(jsonPath("$.sources.metadata.name").value("Tanzil Quran Metadata (ver 1.0)"))
            .andExpect(jsonPath("$.sources.translations[0].key").value("english_saheeh"))
            .andExpect(jsonPath("$.sources.translations[0].version").value("1.1.2"))
            .andExpect(jsonPath("$.sources.translations[0].source").value("QuranEnc.com"))
            .andExpect(jsonPath("$.sources.translations[0].url").value("https://quranenc.com/en/browse/english_saheeh"))
            .andExpect(jsonPath("$.sources.translations[0].terms").value(containsString("no modification")));
    }

    @Test
    void quranSurahRangeAndMultipleTranslations() throws Exception {
        mvc.perform(get("/v1/quran/112"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.verses.length()").value(4))
            .andExpect(jsonPath("$.sources.translations.length()").value(0));
        mvc.perform(get("/v1/quran/1/1-7").param("translation", "german_bubenheim,english_saheeh"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.verses.length()").value(7))
            .andExpect(jsonPath("$.verses[6].key").value("1:7"))
            .andExpect(jsonPath("$.verses[0].translations.german_bubenheim.text").value("Im Namen Allahs, des Allerbarmers, des Barmherzigen."))
            .andExpect(jsonPath("$.sources.translations[1].key").value("english_saheeh"));
        mvc.perform(get("/v1/quran/1/1").param("translation", "english_saheeh").param("translation", "arabic_moyassar"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sources.translations[1].type").value("tafsir"));
    }

    @Test
    void quranCatalogues() throws Exception {
        mvc.perform(get("/v1/quran"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.surahs.length()").value(114))
            .andExpect(jsonPath("$.surahs[113].englishName").value("Mankind"))
            .andExpect(jsonPath("$.source.credit").value("Tanzil Project"));
        mvc.perform(get("/v1/quran/translations"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.translations[0].key").value("english_saheeh"))
            .andExpect(jsonPath("$.translations.length()").value(3));
    }

    @Test
    void quranErrors() throws Exception {
        mvc.perform(get("/v1/quran/0")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(containsString("surah")));
        mvc.perform(get("/v1/quran/115")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        mvc.perform(get("/v1/quran/abc")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(containsString("surah")));
        mvc.perform(get("/v1/quran/2/x")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(containsString("ayah")));
        mvc.perform(get("/v1/quran/2/0")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        mvc.perform(get("/v1/quran/2/7-3")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        mvc.perform(get("/v1/quran/2/287"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value(containsString("286")));
        mvc.perform(get("/v1/quran/1/5-9")).andExpect(status().isNotFound());
        mvc.perform(get("/v1/quran/1").param("translation", "english_yusufali"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value(containsString("unknown translation")));
    }
}
