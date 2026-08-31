package me.strlnkv.mafia.app.archive

import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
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

    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 8, 30)

    private fun entry(outcome: ArchiveOutcome, players: Int = 10) = ArchiveEntry(
        id = "g1",
        // 30 августа 2026, 21:00 по Москве.
        startedAt = LocalDate.of(2026, 8, 30).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(),
        playerCount = players,
        finished = outcome is ArchiveOutcome.Ended,
        outcome = outcome,
    )

    private val ended = ArchiveOutcome.Ended(GameEnding(Faction.BLACK, EndingCause.PARITY, Phase.Night(4)))

    // ── Заголовок вечера ─────────────────────────────────────────────────────────

    @Test
    fun `заголовок вечера считает партии`() {
        assertEquals("Сегодня · 3 партии", eveningHeading(today, today, games = 3))
        assertEquals("Вчера · 1 партия", eveningHeading(today.minusDays(1), today, games = 1))
        assertEquals("27 августа · 4 партии", eveningHeading(LocalDate.of(2026, 8, 27), today, games = 4))
        assertEquals("27 августа 2025 · 5 партий", eveningHeading(LocalDate.of(2025, 8, 27), today, games = 5))
    }

    /** Одиннадцать партий за вечер — «партий», как и везде: правило склонения одно на приложение. */
    @Test
    fun `счёт партий склоняется тем же правилом, что и всюду`() {
        assertEquals("Сегодня · 11 партий", eveningHeading(today, today, games = 11))
        assertEquals("Сегодня · 21 партия", eveningHeading(today, today, games = 21))
    }

    // ── Первая строка партии ─────────────────────────────────────────────────────

    /**
     * Победителя в первой строке больше нет — его называет знак. Проверяется по всем четырём
     * исходам сразу, а не по одному: словарь `winnerText` закрыт фракциями движка, и пятый
     * победитель, просочившийся в строку, должен уронить тест, а не разъехаться молча.
     */
    @Test
    fun `первая строка называет победителя одним словом`() {
        assertEquals("Красные · 21:00 · 10 игроков", gameLine(entry(ended(Faction.RED)), zone))
        assertEquals("Чёрные · 21:00 · 10 игроков", gameLine(entry(ended(Faction.BLACK)), zone))
    }

    /**
     * У прерванной партии победителя нет вовсе, и строка не выдумывает его: она начинается
     * временем, как начиналась раньше у всех.
     */
    @Test
    fun `у прерванной партии слова победителя нет`() {
        assertEquals("21:00 · 10 игроков", gameLine(entry(ArchiveOutcome.Interrupted(Phase.Night(1))), zone))
    }


    // ── Знак победителя ──────────────────────────────────────────────────────────

    @Test
    fun `знак победителя ведёт строку архива`() {
        val screen = source("archive/ArchiveScreen.kt").readText()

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
        val screen = source("archive/ArchiveScreen.kt").readText()

        assertTrue("contentDescription" in screen, "знак победителя онемел для TalkBack")
        assertTrue("markLabel(" in screen, "подпись обязана приходить из словаря, а не собираться в вёрстке")
    }

    /**
     * Что скажет TalkBack на месте знака. Три исхода строки, и молчащего среди них нет:
     * слот знака у партии без победителя пуст на вид, но не на слух.
     */
    @Test
    fun `подпись знака есть у каждого исхода строки`() {
        assertEquals("победила мафия", markLabel(ended))
        assertEquals("победил город", markLabel(ArchiveOutcome.Ended(GameEnding(Faction.RED, EndingCause.TABLE_CLEARED, Phase.Night(2)))))
        assertEquals("ничья", markLabel(ArchiveOutcome.Ended(GameEnding(null, EndingCause.NO_ONE_ALIVE, Phase.Night(2)))))
        assertEquals("не доиграна", markLabel(ArchiveOutcome.Interrupted(Phase.Night(2))))
        assertEquals("не открывается", markLabel(ArchiveOutcome.Unreadable(recordedByNewerBuild = true)))
    }

    /** Словарь победителей закрыт фракциями движка плюс ничья, и цвета в нём нет. */
    @Test
    fun `победитель назван выводом, а не цветом`() {
        val colours = Regex("чёрн|черн|красн", RegexOption.IGNORE_CASE)
        val said = Faction.entries.map { winnerText(it) } + winnerText(null)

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
