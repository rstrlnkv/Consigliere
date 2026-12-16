package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.setup.FoulLimitWords
import me.strlnkv.mafia.app.setup.foulLimitHint
import me.strlnkv.mafia.engine.FoulReason

/**
 * Лист фола: что на нём написано и чего на нём быть не должно.
 *
 * Проверяется и текст, и **исходный текст экрана**: разница между «жест даёт фол» и «жест
 * показывает роль» живёт в одном параметре и на кадре не видна никак.
 */
class FoulSheetTest {

    // Words read from values-ru/ by key — the same shape
    // ClubRecordTest already draws, never a second, hand-typed copy of the words.
    private val foulLimitWords = FoulLimitWords(
        zero = AppSourceTree.russianString("setup_foul_limit_zero"),
        standard = AppSourceTree.russianString("setup_foul_limit_standard"),
        custom = AppSourceTree.russianString("setup_foul_limit_custom"),
    )
    private val foulScoreNotCounted = AppSourceTree.russianString("common_foul_score_not_counted")
    private val foulScoreTemplate = AppSourceTree.russianString("common_foul_score_template")

    private fun foulScoreLine(fouls: Int, limit: Int): String =
        foulScoreLine(fouls, limit, foulScoreNotCounted, foulScoreTemplate)

    // ── Счёт словами ────────────────────────────────────────────────────────────

    @Test
    fun `a single allowed foul does not read as multiple fouls`() {
        val template = AppSourceTree.englishString("common_foul_score_template")
        val score = foulScoreLine(0, 1, "off", template)
        assertTrue("0 of 1" in score && "1 fouls" !in score, score)
    }

    @Test
    fun `счёт места назван числом и порогом`() {
        assertEquals("фолов 2 из 4", foulScoreLine(2, 4))
        assertEquals("фолов 0 из 3", foulScoreLine(0, 3))
    }

    /**
     * Ноль-порог назван словами, а не пропуском: пустая строка на его месте читалась бы
     * как «фолов нет», а это другое утверждение — их не считают вовсе.
     */
    @Test
    fun `порог ноль сказан словами`() {
        val line = foulScoreLine(0, 0)

        assertTrue(line.isNotBlank(), "строка счёта пуста — ведущий прочтёт это как «фолов нет»")
        assertTrue("не считают" in line, "«$line» не говорит, что счёт не ведут")
        assertTrue("из 0" !in line, "«$line» показывает порог, которого нет")
    }

    @Test
    fun `подпись порога объясняет ноль, а не молчит о нём`() {
        assertTrue("не считают" in foulLimitHint(0, foulLimitWords), foulLimitHint(0, foulLimitWords))
        assertTrue("удаля" in foulLimitHint(0, foulLimitWords), "ноль обязан сказать, что грубое всё равно удаляет")
        assertTrue(foulLimitHint(4, foulLimitWords).isNotBlank() && foulLimitHint(3, foulLimitWords).isNotBlank())
        assertTrue(
            foulLimitHint(3, foulLimitWords) != foulLimitHint(4, foulLimitWords),
            "клубный порог и регламентный подписаны одинаково — подпись тогда ничего не говорит",
        )
    }

    // ── Список причин ───────────────────────────────────────────────────────────

    @Test
    fun `лист показывает все причины и ни одной лишней`() {
        val text = code(AppSourceTree.file(SHEET))

        assertTrue("FoulReason.counted" in text, "счётные причины на листе не показываются")
        assertTrue("FoulReason.disqualifying" in text, "дисквалифицирующие на листе не показываются")
        assertEquals(
            FoulReason.entries.size,
            FoulReason.counted.size + FoulReason.disqualifying.size,
            "причина не попала ни в один из двух списков — на лист она не выйдет",
        )
    }

    /**
     * **Счётные причины при пороге ноль не показываются вовсе.** Показать и отказать хуже,
     * чем не показать: ведущий нажимает во время речи и узнаёт про правило стола уже после
     * собственного нажатия.
     */
    @Test
    fun `при пороге ноль счётных причин на листе нет`() {
        val text = code(AppSourceTree.file(SHEET))

        assertTrue(
            "if (limit > 0)" in text,
            "счётные причины показываются при любом пороге — при нуле фасад их не примет:\n$text",
        )
    }

    // ── Reason labels: a key on both languages, a branch naming itself ────────────

    /**
     * Every reason must carry a label in both languages, and no two reasons may share one —
     * otherwise the table could not tell them apart (`FoulReason.label`
     * left the engine for `stringResource`).
     */
    @Test
    fun `every reason has a label in both languages, and labels do not repeat`() {
        val keys = FoulReason.entries.map { "common_foul_reason_${it.name.lowercase()}" }
        val russian = keys.map(AppSourceTree::russianString)
        val english = keys.map(AppSourceTree::englishString)

        assertTrue(russian.all { it.isNotBlank() }, "a reason with no Russian label: $russian")
        assertTrue(english.all { it.isNotBlank() }, "a reason with no English label: $english")
        assertEquals(russian.size, russian.toSet().size, "two reasons share one Russian label: $russian")
        assertEquals(english.size, english.toSet().size, "two reasons share one English label: $english")
    }

    /**
     * `foulReasonLabel`'s mapping is anchored on the branch, not on a bare name: a crossed
     * wire — `PEEKED` reading `ABUSE`'s key — would still compile and would still find
     * a key, since every key this test above confirms exists; only the branch itself,
     * `FoulReason.X -> R.string.common_foul_reason_x`, can catch it naming the wrong pair.
     */
    @Test
    fun `foulReasonLabel names each reason's own key`() {
        val text = code(AppSourceTree.file(SHEET))
        val branches = REASON_DICTIONARY.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }

        assertEquals(
            FoulReason.entries.size,
            branches.size,
            "foulReasonLabel's branches are no longer ${FoulReason.entries.size}: $branches",
        )
        for (reason in FoulReason.entries) {
            assertEquals(
                "common_foul_reason_${reason.name.lowercase()}",
                branches[reason.name],
                "FoulReason.${reason.name} does not name its own key",
            )
        }
    }

    // ── Жест ────────────────────────────────────────────────────────────────────

    /**
     * **Один жест — одно действие.** На сетке ночи долгое нажатие показывает роль, пока
     * палец держат; на сетке дня роли нет, и жест достаётся фолу. Обоих сразу не бывает,
     * и выбор делает экран, а не плитка.
     */
    @Test
    fun `фол по долгому нажатию живёт там, где плитка не носит роль`() {
        val day = code(AppSourceTree.file(VOTE))
        val night = code(AppSourceTree.file(NIGHT))

        assertTrue("onLongPress = onFoul" in day, "днём долгое нажатие не даёт фола")
        assertTrue(
            "onLongPress" !in night,
            "на сетке ночи занят жест, которым она показывает роль под пальцем",
        )
        assertTrue("roleName = role?.name" in night, "сетка ночи перестала носить роль — жест освободился")
    }

    private fun code(file: File): String = file.readText()
        .let { AppSourceTree.stripComments(it) }

    private companion object {
        const val SHEET = "app/src/main/kotlin/me/strlnkv/mafia/app/common/FoulSheet.kt"
        const val VOTE = "app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt"
        const val NIGHT = "app/src/main/kotlin/me/strlnkv/mafia/app/night/NightScreen.kt"

        /** A branch shaped `FoulReason.PEEKED -> R.string.common_foul_reason_peeked`. */
        val REASON_DICTIONARY = Regex("""FoulReason\.(\w+)\s*->\s*R\.string\.(common_foul_reason_\w+)""")
    }
}
