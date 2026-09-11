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
 * only.
 */
class SpeechSecondsHintTest {

    private val words = SpeechDurationWords(
        noTimer = AppSourceTree.russianString("settings_speech_no_timer"),
        durationTemplate = AppSourceTree.russianString("settings_speech_duration_template"),
        minuteWord = { n -> AppSourceTree.russianPlural(MINUTE, AppSourceTree.russianQuantity(n)) },
        secondWord = { n -> AppSourceTree.russianPlural(SECOND, AppSourceTree.russianQuantity(n)) },
    )

    @Test
    fun `the unit word agrees with the number the hint prints and the two read back as the setting`() {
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
                        AppSourceTree.russianPlural(resource, AppSourceTree.russianQuantity(printed)),
                    )
            }
            assertEquals(
                1,
                readings.size,
                "seconds=$seconds: '$hint' does not read back as $seconds s in a unit word that agrees " +
                    "with the $printed it prints",
            )
            reached.getOrPut(readings.single().first) { mutableSetOf() } += AppSourceTree.russianQuantity(printed)
        }

        // Precondition: the walk really went through both branches, and through every Russian
        // category of the seconds word — otherwise the loop above proved agreement for one form.
        assertEquals(
            setOf("one", "few", "many"),
            reached[SECOND].orEmpty().toSet(),
            "the walk never reached every category of $SECOND",
        )
        assertTrue(reached[MINUTE].orEmpty().isNotEmpty(), "the walk never reached a whole minute")
    }

    private companion object {
        const val MINUTE = "settings_speech_minute"
        const val SECOND = "common_speech_timer_seconds"

        /** Each `<plurals>` the hint may speak in, with the seconds one unit of it stands for. */
        val UNITS = listOf(MINUTE to 60, SECOND to 1)

        val NUMBER = Regex("""\d+""")
    }
}
