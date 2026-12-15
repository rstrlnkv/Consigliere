package me.strlnkv.mafia.app.archive

import me.strlnkv.mafia.app.TEST_ZONE
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.engine.EndingCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEnding
import me.strlnkv.mafia.engine.Phase

/**
 * Что видно в строке архива с одного взгляда.
 *
 * Два утверждения, и оба про беглое чтение. **Строку ведёт фракционный знак**: три силуэта
 * дают списку опору, которой у него не было, — вечер, где три ромба подряд, виден не читая,
 * а «победила мафия» вдоль всего списка читать приходится. И **заголовок вечера считает
 * партии**: вечер — та единица, которой ведущий помнит свою историю.
 *
 * Слова при этом никуда не делись: победитель назван подписью знака для TalkBack. Знак
 * экономит место на экране, а не смысл, — то же правило, что у знака в строке списка.
 */
class ArchiveRowTest {

    private val zone = TEST_ZONE
    private val today = LocalDate.of(2026, 8, 30)

    // Words read from values-ru/'s <plurals> by key
    // and category, never a second, hand-typed copy (ArchiveTestWords.testArchiveWords).
    private val words = testArchiveWords()

    private val factionWords = testFactionWords()


    private fun entry(outcome: ArchiveOutcome, players: Int = 10) = ArchiveEntry(
        id = "g1",
        // 30 августа 2026, 21:00 по Москве.
        startedAt = LocalDate.of(2026, 8, 30).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(),
        playerCount = players,
        finished = outcome is ArchiveOutcome.Ended,
        outcome = outcome,
    )

    private val ended = ArchiveOutcome.Ended(GameEnding(Faction.BLACK, EndingCause.PARITY, Phase.Night(4)))

    private fun heading(date: LocalDate, games: Int) =
        "${eveningTitle(date, today, words)} · ${words.gameCount(games)}"

    // ── Заголовок вечера ─────────────────────────────────────────────────────────

    @Test
    fun `an imported game id cannot reuse an evening header key`() {
        val header = "evening $today"
        assertTrue(header != archiveRowKey(header))
    }

    @Test
    fun `заголовок вечера считает партии`() {
        assertEquals(heading(today, 3), eveningHeading(today, today, games = 3, words = words))
        assertEquals(heading(today.minusDays(1), 1), eveningHeading(today.minusDays(1), today, games = 1, words = words))
        assertEquals(
            heading(LocalDate.of(2026, 8, 27), 4),
            eveningHeading(LocalDate.of(2026, 8, 27), today, games = 4, words = words),
        )
        assertEquals(
            heading(LocalDate.of(2025, 8, 27), 5),
            eveningHeading(LocalDate.of(2025, 8, 27), today, games = 5, words = words),
        )
    }

    /** Одиннадцать партий за вечер — «партий», как и везде: правило склонения одно на приложение. */
    @Test
    fun `счёт партий склоняется тем же правилом, что и всюду`() {
        assertEquals(heading(today, 11), eveningHeading(today, today, games = 11, words = words))
        assertEquals(heading(today, 21), eveningHeading(today, today, games = 21, words = words))
    }

    // ── Первая строка партии ─────────────────────────────────────────────────────

    /**
     * Победителя в первой строке больше нет — его называет знак. Проверяется по всем четырём
     * исходам сразу, а не по одному: словарь `winnerText` закрыт фракциями движка, и пятый
     * победитель, просочившийся в строку, должен уронить тест, а не разъехаться молча.
     */
    @Test
    fun `первая строка называет победителя одним словом`() {
        val red = AppSourceTree.russianString("common_faction_label_red")
        val black = AppSourceTree.russianString("common_faction_label_black")
        assertEquals("$red · 21:00 · ${playersText(10, words)}", gameLine(entry(ended(Faction.RED)), zone, words, factionWords))
        assertEquals("$black · 21:00 · ${playersText(10, words)}", gameLine(entry(ended(Faction.BLACK)), zone, words, factionWords))
    }

    /**
     * У прерванной партии победителя нет вовсе, и строка не выдумывает его: она начинается
     * временем, как начиналась раньше у всех.
     */
    @Test
    fun `у прерванной партии слова победителя нет`() {
        assertEquals(
            "21:00 · ${playersText(10, words)}",
            gameLine(entry(ArchiveOutcome.Interrupted(Phase.Night(1))), zone, words, factionWords),
        )
    }


    // ── Знак победителя ──────────────────────────────────────────────────────────

    @Test
    fun `знак победителя ведёт строку архива`() {
        val screen = AppSourceTree.stripComments(source("archive/ArchiveScreen.kt").readText())

        assertTrue("WinnerMark(" in screen, "строка архива осталась без знака победителя")
        assertTrue(
            "FactionGlyph(" in screen,
            "знак обязан быть тем же, что на плитках: второй экземпляр силуэтов разойдётся с первым",
        )
    }

    /**
     * Знак без подписи — знак, которого нет для TalkBack: экран прочитался бы вслух так,
     * будто победителя у партии не было вовсе.
     */
    @Test
    fun `у знака есть подпись словами`() {
        val screen = AppSourceTree.stripComments(source("archive/ArchiveScreen.kt").readText())

        assertTrue("contentDescription = " in screen, "знак победителя онемел для TalkBack")
        assertTrue("markLabel(" in screen, "подпись обязана приходить из словаря, а не собираться в вёрстке")
    }

    /**
     * Что скажет TalkBack на месте знака. Три исхода строки, и молчащего среди них нет:
     * слот знака у партии без победителя пуст на вид, но не на слух.
     */
    @Test
    fun `подпись знака есть у каждого исхода строки`() {
        assertEquals(words.winnerBlack, markLabel(ended, words))
        assertEquals(
            words.winnerRed,
            markLabel(ArchiveOutcome.Ended(GameEnding(Faction.RED, EndingCause.TABLE_CLEARED, Phase.Night(2))), words),
        )
        assertEquals(
            words.draw,
            markLabel(ArchiveOutcome.Ended(GameEnding(null, EndingCause.NO_ONE_ALIVE, Phase.Night(2))), words),
        )
        assertEquals(words.markUnfinished, markLabel(ArchiveOutcome.Interrupted(Phase.Night(2)), words))
        assertEquals(words.markUnreadable, markLabel(ArchiveOutcome.Unreadable(recordedByNewerBuild = true), words))
    }

    /** Словарь победителей закрыт фракциями движка плюс ничья, и цвета в нём нет. */
    @Test
    fun `победитель назван выводом, а не цветом`() {
        val colours = Regex("чёрн|черн|красн", RegexOption.IGNORE_CASE)
        val said = Faction.entries.map { winnerText(it, words) } + winnerText(null, words)

        assertEquals(4, said.toSet().size, "у каждого исхода своё слово")
        for (line in said) {
            assertFalse(colours.containsMatchIn(line), "«$line» называет цвет вместо вывода")
        }
    }

    private fun source(path: String): File = File(sourceRoot, path).also {
        assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }

    /** Доигранная партия с названным победителем. */
    private fun ended(winner: Faction?) =
        ArchiveOutcome.Ended(GameEnding(winner, EndingCause.PARITY, Phase.Night(4)))
}
