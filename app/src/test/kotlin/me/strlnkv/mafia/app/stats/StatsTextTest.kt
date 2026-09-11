package me.strlnkv.mafia.app.stats

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import me.strlnkv.mafia.app.common.percentText

/**
 * Слова, которые статистика говорит поверх своих чисел. Числа проверяет [StatsTallyTest],
 * здесь проверяется только русский язык: склонение числительных и прочерк вместо нуля.
 *
 * Счётчик наверху растёт вместе с архивом, а не стоит на маленьких значениях: у владельца
 * архива незакрытые партии составляют большинство, и двадцать первая незакрытая партия —
 * обычное число, а не выдуманный край.
 */
class StatsTextTest {

    private val zone = ZoneId.of("Europe/Moscow")

    // Task 19, Stage 4, part A: words read from values-ru/strings.xml's <plurals> by key and
    // category, never a second, hand-typed copy (StatsTestWords.testStatsWords).
    private val words = testStatsWords()

    @Test
    fun `счётчик склоняет число партий`() {
        assertEquals("в счёт: 0 партий из 0", statsScope(0, 0, 0, 0, words = words))
        assertEquals("в счёт: 1 партия из 1", statsScope(1, 1, 0, 0, words = words))
        assertEquals("в счёт: 2 партии из 2", statsScope(2, 2, 0, 0, words = words))
        assertEquals("в счёт: 5 партий из 5", statsScope(5, 5, 0, 0, words = words))
        assertEquals("в счёт: 11 партий из 11", statsScope(11, 11, 0, 0, words = words))
        assertEquals("в счёт: 21 партия из 21", statsScope(21, 21, 0, 0, words = words))
    }

    @Test
    fun `причины названы поимённо`() {
        assertEquals(
            "в счёт: 1 партия из 4 · 2 не закрыты · одна не читается",
            statsScope(counted = 1, total = 4, unfinished = 2, unreadable = 1, words = words),
        )
    }

    @Test
    fun `незакрытые склоняются вместе со своим числом`() {
        assertEquals("в счёт: 0 партий из 1 · одна не закрыта", statsScope(0, 1, 1, 0, words = words))
        assertEquals("в счёт: 0 партий из 2 · 2 не закрыты", statsScope(0, 2, 2, 0, words = words))
        assertEquals("в счёт: 0 партий из 5 · 5 не закрыты", statsScope(0, 5, 5, 0, words = words))
        assertEquals("в счёт: 0 партий из 11 · 11 не закрыты", statsScope(0, 11, 11, 0, words = words))
        // Двадцать первая незакрытая партия — одна партия, а не двадцать одна сразу:
        // «21 не закрыты» ломается ровно там, где архив вырастает до обычного размера.
        assertEquals("в счёт: 0 партий из 21 · 21 не закрыта", statsScope(0, 21, 21, 0, words = words))
        assertEquals("в счёт: 0 партий из 22 · 22 не закрыты", statsScope(0, 22, 22, 0, words = words))
    }

    @Test
    fun `нечитаемые склоняются вместе со своим числом`() {
        assertEquals("в счёт: 0 партий из 1 · одна не читается", statsScope(0, 1, 0, 1, words = words))
        assertEquals("в счёт: 0 партий из 2 · 2 не читаются", statsScope(0, 2, 0, 2, words = words))
        assertEquals("в счёт: 0 партий из 11 · 11 не читаются", statsScope(0, 11, 0, 11, words = words))
        assertEquals("в счёт: 0 партий из 21 · 21 не читается", statsScope(0, 21, 0, 21, words = words))
    }

    @Test
    fun `винрейт печатается процентами, а его отсутствие — прочерком`() {
        // Пробел перед знаком процента неразрывный: число и знак не расходятся по строкам.
        assertEquals("—", percentText(null))
        assertEquals("0\u00A0%", percentText(0.0))
        assertEquals("100\u00A0%", percentText(1.0))
        assertEquals("67\u00A0%", percentText(2.0 / 3))
        assertEquals("33\u00A0%", percentText(1.0 / 3))
    }

    @Test
    fun `последний вечер — календарная подпись, а его отсутствие — «ни разу»`() {
        val today = LocalDate.of(2026, 8, 30)
        val at = today.atStartOfDay(zone).toInstant().toEpochMilli()

        assertEquals("ни разу", lastCalledText(null, zone, today, words))
        assertEquals("сегодня", lastCalledText(at, zone, today, words))
        assertEquals("вчера", lastCalledText(at - 86_400_000, zone, today, words))
        assertEquals("28 августа", lastCalledText(at - 2 * 86_400_000, zone, today, words))
    }

    @Test
    fun `роли идут одной строкой и подрезаются`() {
        val roles = listOf(
            RoleTally(me.strlnkv.mafia.engine.RoleId("mafia"), "Мафия", 3),
            RoleTally(me.strlnkv.mafia.engine.RoleId("civilian"), "Мирный", 2),
            RoleTally(me.strlnkv.mafia.engine.RoleId("sheriff"), "Шериф", 1),
            RoleTally(me.strlnkv.mafia.engine.RoleId("don"), "Дон", 1),
        )

        assertEquals("Мафия 3 · Мирный 2 · Шериф 1", rolesText(roles))
        assertEquals("", rolesText(emptyList()))
    }

    /**
     * Гостевая партия названа своим словом. Молчать о ней нельзя по той же причине,
     * по какой не молчат о незакрытой: «в счёт: 2 партии из 3» без объяснения выглядит
     * потерей записи.
     */
    @Test
    fun `a guest-only game is named, not swallowed`() {
        assertEquals(
            "в счёт: 2 партии из 3 · одна гостевая",
            statsScope(counted = 2, total = 3, unfinished = 0, unreadable = 0, guestOnly = 1, words = words),
        )
        assertEquals(
            "в счёт: 2 партии из 5 · 2 гостевые · одна не закрыта",
            statsScope(counted = 2, total = 5, unfinished = 1, unreadable = 0, guestOnly = 2, words = words),
        )
    }
}
