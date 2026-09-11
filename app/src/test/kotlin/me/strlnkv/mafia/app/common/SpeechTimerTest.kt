package me.strlnkv.mafia.app.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.data.MAX_SPEECH_SECONDS

/**
 * Минута речи: как она читается глазом и как вслух.
 *
 * Часы стоят вплотную к краю строки дня и меняются каждую секунду — прыгающая строка
 * двигала бы соседний текст шестьдесят раз за речь.
 */
class SpeechTimerTest {

    // Task 19, Stage 3: words read from values-ru/strings.xml by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words.
    //
    // remainingSecondsTemplate is read a category at a time from a <plurals> element
    // (AppSourceTree.russianPlural) rather than as one fixed string with a borrowed noun —
    // AppSourceTree.russianQuantity picks the category for a given count the same way the
    // platform's own rule does.
    private val words = SpeechTimerWords(
        stop = AppSourceTree.russianString("common_speech_timer_stop"),
        start = AppSourceTree.russianString("common_speech_timer_start"),
        expired = AppSourceTree.russianString("common_speech_timer_expired"),
        remainingSecondsTemplate = { n ->
            AppSourceTree.russianPlural("common_speech_timer_remaining_seconds", AppSourceTree.russianQuantity(n)).format(n)
        },
        remainingMinutesTemplate = AppSourceTree.russianString("common_speech_timer_remaining_minutes"),
    )

    private fun speechTimerAloud(left: Int): String = speechTimerAloud(left, words)

    @Test
    fun `секунды всегда двумя знаками`() {
        assertEquals("1:00", speechTimerLine(60))
        assertEquals("0:07", speechTimerLine(7))
        assertEquals("0:00", speechTimerLine(0))
        assertEquals("1:30", speechTimerLine(90))
    }

    /**
     * **Строка не меняет длины ни на одном значении.** Иначе номер дня слева ездил бы
     * туда-сюда всю минуту: строка одна, и часы стоят в ней справа.
     */
    @Test
    fun `длина строки одна на всю минуту`() {
        val lengths = (0..MAX_SPEECH_SECONDS).map { speechTimerLine(it).length }.distinct()

        assertEquals(
            listOf(4),
            lengths,
            "строка часов меняет длину: $lengths — номер дня рядом с ней поедет",
        )
    }

    /** Двоеточие вслух не читается: TalkBack произнёс бы «один двоеточие ноль ноль». */
    @Test
    fun `вслух часы говорят словами, а не знаками`() {
        assertTrue(":" !in speechTimerAloud(90), speechTimerAloud(90))
        assertTrue("минута вышла" == speechTimerAloud(0), speechTimerAloud(0))
        assertTrue("секунд" in speechTimerAloud(7), speechTimerAloud(7))
        assertTrue("21 секунда" in speechTimerAloud(21), speechTimerAloud(21))
        assertTrue("5 секунд" in speechTimerAloud(5), speechTimerAloud(5))
    }

    /**
     * The spoken "left" phrase agrees with the count: `common_speech_timer_remaining_seconds`
     * carries the verb as well as the noun, so the whole phrase — not just the noun — must
     * come from the count's own CLDR category.
     */
    @Test
    fun `the remaining-seconds phrase reads the resource's own item for one, few and many`() {
        assertEquals(
            AppSourceTree.russianPlural(REMAINING_SECONDS, "one").format(21),
            speechTimerAloud(21),
            "1/21 seconds left must read the resource's \"one\" item",
        )
        assertEquals(
            AppSourceTree.russianPlural(REMAINING_SECONDS, "few").format(2),
            speechTimerAloud(2),
            "2 seconds left must read the resource's \"few\" item",
        )
        assertEquals(
            AppSourceTree.russianPlural(REMAINING_SECONDS, "many").format(5),
            speechTimerAloud(5),
            "5 seconds left must read the resource's \"many\" item",
        )
    }

    /**
     * **Ноль секунд — не «часы на нуле», а «часов нет».** Ведущий, выключивший минуту,
     * не должен видеть застывший «0:00» в углу: он читается как сломанный таймер.
     */
    @Test
    fun `при нуле часов на экране нет вовсе`() {
        val code = AppSourceTree.file(TIMER).readText()
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { it.substringBefore("//") }

        assertTrue(
            "if (seconds <= 0) return" in code,
            "часы рисуются и при выключенной минуте — застывший 0:00 читается как поломка:\n$code",
        )
    }

    /**
     * Гонг отпускает системный ресурс. `ToneGenerator` держит канал вывода; не отпустив его,
     * экран оставляет канал за собой, и на десятой партии их не остаётся вовсе.
     */
    @Test
    fun `гонг отпускает свой канал`() {
        val code = AppSourceTree.file(TIMER).readText()

        assertTrue("ToneGenerator(" in code, "гонга больше нет — проверка смотрит в пустоту")
        assertTrue("onDispose" in code && "release()" in code, "канал тона не отпускается:\n$code")
    }

    private companion object {
        const val TIMER = "app/src/main/kotlin/me/strlnkv/mafia/app/common/SpeechTimer.kt"
        const val REMAINING_SECONDS = "common_speech_timer_remaining_seconds"
    }
}
