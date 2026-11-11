package me.strlnkv.mafia.app.archive

import me.strlnkv.mafia.app.TEST_ZONE
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * **A calendar caption is written in the language of the pack the words around it came from.**
 *
 * `ArchiveText.kt` built its three `DateTimeFormatter`s from a locale of its own —
 * `Locale.Builder().setLanguage("ru")` — so an English phone read an English heading with a
 * Russian month under it. The locale now arrives from `common/ResourceLanguage.kt`'s
 * `resourceLocale()`, which is `R.string.resources_language` resolved like any other word; here
 * that same key is read off each pack by [AppSourceTree.packLocale], so this check drives the
 * production functions with exactly the value production gives them.
 *
 * The month table is written as `Month.getDisplayName(TextStyle.FULL, …)` rather than as twelve
 * spelled-out names for two reasons, one of each kind. It keeps the expected value out of the
 * check's own hands — a table typed beside the assertion is a second copy of the calendar, and
 * `AppSourceTree`'s own rule is that a word is read, never retyped. And it keeps this file in
 * the project's language: the two Russian anchors this migration's invariant rests on
 * ("not one word changes on a Russian phone") are pinned verbatim where they already were, in
 * [ArchiveViewModelTest] and `stats/StatsTextTest`, which now reach the formatter through this
 * very locale and would go red the moment it stopped being Russian.
 *
 * [theTwoLanguagesDoNotAgree] is the statement that cannot be satisfied by accident: a check
 * that only asserted per-language shapes would pass just as happily over the hard-coded locale
 * it exists to have removed.
 *
 * The two languages driven here are the two the app ships packs for, and nothing drives a
 * third. A `ja` phone reads the English pack with its own plural rule, which is the defect
 * `common/ResourceLanguage.kt` describes and was measured on a model of the platform rather
 * than in this tree; the one place a third language appears below is the test that sets the
 * JVM's own default to `ja`, and there it stands for the machine the suite runs on, not for
 * a phone.
 */
class DateLanguageTest {

    @Test
    fun `the packs declare two different languages`() {
        assertTrue(
            AppSourceTree.russianLocale != AppSourceTree.englishLocale,
            "both packs declare \"${AppSourceTree.russianLocale.toLanguageTag()}\" in " +
                "\"${AppSourceTree.RESOURCE_LANGUAGE}\" — every assertion below would pass on one " +
                "locale used for both, which is the defect",
        )
    }

    @Test
    fun `an evening heading names the month in the pack's own language, all twelve`() {
        for (locale in LOCALES) {
            val expected = (1..12).map { "28 ${Month.of(it).getDisplayName(TextStyle.FULL, locale)}" }
            val read = (1..12).map { eveningTitle(LocalDate.of(YEAR, it, 28), TODAY, TODAY_WORD, YESTERDAY_WORD, locale) }
            assertEquals(expected, read, "wrong month names for ${locale.toLanguageTag()}")
        }
    }

    @Test
    fun `an evening heading names the year only outside it`() {
        for (locale in LOCALES) {
            val august = "28 ${Month.AUGUST.getDisplayName(TextStyle.FULL, locale)}"
            assertEquals(august, eveningTitle(LocalDate.of(YEAR, 8, 28), TODAY, TODAY_WORD, YESTERDAY_WORD, locale))
            assertEquals(
                "$august 2025",
                eveningTitle(LocalDate.of(2025, 8, 28), TODAY, TODAY_WORD, YESTERDAY_WORD, locale),
            )
        }
    }

    /** The English side spelled out, since English is the language this file is written in. */
    @Test
    fun `an English evening heading reads an English date`() {
        val locale = AppSourceTree.englishLocale
        assertEquals("28 August", eveningTitle(LocalDate.of(YEAR, 8, 28), TODAY, TODAY_WORD, YESTERDAY_WORD, locale))
        assertEquals("28 August 2025", eveningTitle(LocalDate.of(2025, 8, 28), TODAY, TODAY_WORD, YESTERDAY_WORD, locale))
    }

    /**
     * Whatever each pack's language spells, the two must not spell the same thing — the one
     * assertion here a formatter built from a locale of its own could not pass.
     */
    @Test
    fun `theTwoLanguagesDoNotAgree`() {
        val date = LocalDate.of(YEAR, 8, 28)
        val russian = eveningTitle(date, TODAY, TODAY_WORD, YESTERDAY_WORD, AppSourceTree.russianLocale)
        val english = eveningTitle(date, TODAY, TODAY_WORD, YESTERDAY_WORD, AppSourceTree.englishLocale)
        assertTrue(russian != english, "both packs formatted the same date as \"$russian\"")
    }

    /**
     * The clock is the one caption both the archive row and the main screen's resume card read,
     * and its pattern (`HH:mm`) holds no word — so this asserts that it is stable across the two
     * languages rather than that it changes, which is why it may stay one pattern.
     */
    @Test
    fun `the clock reads the same in both languages`() {
        val at = LocalDate.of(YEAR, 8, 28).atTime(21, 0).atZone(ZONE).toInstant().toEpochMilli()
        for (locale in LOCALES) {
            assertEquals("21:00", timeText(at, ZONE, locale), "wrong clock for ${locale.toLanguageTag()}")
        }
    }

    /**
     * The formatter takes a locale and nothing else — no fallback to the machine's own. A run on
     * a JVM whose default is Japanese must read the same as any other, because that machine
     * stands here for the phone the app ships no pack for: the one whose words come out of
     * `values/` while its configuration says something else entirely.
     */
    @Test
    fun `the machine's own language does not reach the formatter`() {
        val date = LocalDate.of(YEAR, 8, 28)
        val before = LOCALES.map { eveningTitle(date, TODAY, TODAY_WORD, YESTERDAY_WORD, it) }
        val restore = Locale.getDefault()
        val under = try {
            Locale.setDefault(Locale.forLanguageTag("ja"))
            LOCALES.map { eveningTitle(date, TODAY, TODAY_WORD, YESTERDAY_WORD, it) }
        } finally {
            Locale.setDefault(restore)
        }
        assertEquals(before, under, "the JVM's own default language changed what the formatter printed")
    }

    private companion object {
        const val YEAR = 2026
        val TODAY: LocalDate = LocalDate.of(YEAR, 9, 12)
        val ZONE: ZoneId = TEST_ZONE
        /**
         * Every language the app ships, from [AppSourceTree.LANGUAGES] rather than the two
         * written out here: a hand-kept pair is the shape three files in this tree carried a
         * copy of, and a third pack added would have been formatted by nothing while this list
         * went on reading "the two languages".
         */
        val LOCALES: List<Locale> get() = AppSourceTree.LANGUAGES.map { it.locale }

        /**
         * The two words the calendar fallback is *not* about: any date that is neither of them
         * takes the formatter, and these stand here only to fill that branch. Deliberately not
         * read from a pack — the subject is the month name, and a real "today" would hide it.
         */
        const val TODAY_WORD = "<today>"
        const val YESTERDAY_WORD = "<yesterday>"
    }
}
