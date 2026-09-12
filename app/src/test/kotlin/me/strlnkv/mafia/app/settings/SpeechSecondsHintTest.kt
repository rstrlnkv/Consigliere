package me.strlnkv.mafia.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.data.MAX_SPEECH_SECONDS

/**
 * **The speech duration hint reads back as the setting it describes** (Task 19, Stage 4, part B,
 * tester).
 *
 * `speechSecondsHint` picks between two `<plurals>` — `settings_speech_minute` for a whole number
 * of minutes, the borrowed `common_speech_timer_seconds` otherwise — and must feed each the very
 * count it prints. No check read either resource through this caller: a unit word handed `seconds`
 * where the phrase prints `seconds / 60`, or the two unit words exchanged, left the suite green.
 *
 * The expectation is a reading, not a word and not a copy of the branch: the number is taken back
 * out of the phrase, and the phrase must be exactly the template filled with that number and the
 * item it selects from one of the two resources — the one whose unit times the number gives back
 * the setting. The walk covers every second up to the repository's own ceiling rather than the
 * stepper's multiples of ten, whose seconds always end in zero and so reach one Russian category
 * only. The whole of it runs in every language the app ships, not in the one the fixture used to
 * be written in.
 */
class SpeechSecondsHintTest {

    /**
     * Run once per language through [AppSourceTree.eachLanguage] (Standard §6, part b-2). It
     * read only `values-ru/` before, with [AppSourceTree.russianQuantity] picking the item: a
     * hint that lost its unit word in English, or an English `settings_speech_duration_template`
     * that printed its two arguments the other way round, was outside everything this file said.
     * The statement did not need a language — "the phrase reads back as the setting" is true in
     * any — and only the fixture did.
     *
     * Every word, every plural item and the plural rule itself now come off the language being
     * walked, so each pack's own words are driven through the same production function with its
     * own CLDR categories.
     */
    @Test
    fun `the unit word agrees with the number the hint prints and the two read back as the setting`() {
        AppSourceTree.eachLanguage { language ->
            val words = SpeechDurationWords(
                noTimer = language.string("settings_speech_no_timer"),
                durationTemplate = language.string("settings_speech_duration_template"),
                minuteWord = { n -> language.plural(MINUTE, language.quantity(n)) },
                secondWord = { n -> language.plural(SECOND, language.quantity(n)) },
            )
            val reached = mutableMapOf<String, MutableSet<String>>()
            for (seconds in 1..MAX_SPEECH_SECONDS) {
                val hint = speechSecondsHint(seconds, words)
                val printed = NUMBER.find(hint)?.value?.toInt()
                assertTrue(printed != null, "seconds=$seconds: the hint '$hint' prints no number at all")
                val readings = UNITS.filter { (resource, factor) ->
                    printed * factor == seconds &&
                        hint == String.format(
                            words.durationTemplate,
                            printed,
                            language.plural(resource, language.quantity(printed)),
                        )
                }
                assertEquals(
                    1,
                    readings.size,
                    "seconds=$seconds: '$hint' does not read back as $seconds s in a unit word that agrees " +
                        "with the $printed it prints",
                )
                // And the unit word is on the screen at all. The read-back above builds its
                // expectation out of the same template it drives, so both sides lose the unit
                // together: with `%2$s` dropped from `settings_speech_duration_template` in both
                // packs, the whole of `./gradlew test lint` stayed green while the setting read
                // "5 for a speech" with nothing saying seconds (tester, Standard §6 part b-2).
                val unit = language.plural(readings.single().first, language.quantity(printed))
                assertTrue(
                    unit in hint,
                    "seconds=$seconds: '$hint' prints the number without the unit word '$unit' — " +
                        "the phrase says how many and not of what",
                )
                reached.getOrPut(readings.single().first) { mutableSetOf() } += language.quantity(printed)
            }

            // Precondition: the walk really went through both branches, and through every
            // category this language's own rule can produce over the ceiling — otherwise the
            // loop above proved agreement for one form. Taken from the rule rather than written
            // down: Russian answers one/few/many over these counts and English one/other, and a
            // set typed here would be one of the two languages' answer given to both.
            assertEquals(
                (1..MAX_SPEECH_SECONDS).map { language.quantity(it) }.toSet(),
                reached.values.flatten().toSet(),
                "the walk never reached every plural category this language selects between",
            )
            assertTrue(reached[MINUTE].orEmpty().isNotEmpty(), "the walk never reached a whole minute")
            assertTrue(reached[SECOND].orEmpty().isNotEmpty(), "the walk never reached a bare second")
        }
    }

    private companion object {
        const val MINUTE = "settings_speech_minute"
        const val SECOND = "common_speech_timer_seconds"

        /** Each `<plurals>` the hint may speak in, with the seconds one unit of it stands for. */
        val UNITS = listOf(MINUTE to 60, SECOND to 1)

        val NUMBER = Regex("""\d+""")
    }
}
