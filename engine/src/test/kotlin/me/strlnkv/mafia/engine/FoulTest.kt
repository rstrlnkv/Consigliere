package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Фолы: счёт, порог стола и удаление.
 *
 * Правило взято из регламента, а не придумано: фол дают за речь не в свою минуту,
 * жестикуляцию, прикосновения, стуки, неэтичное поведение и нарушения при голосовании;
 * четвёртый (порог стола) выводит место из партии; часть нарушений выводит немедленно,
 * минуя счёт. Клубы расходятся только в пороге — поэтому он число в `TableConfig`,
 * а не константа.
 */
class FoulTest {

    private fun game(limit: Int = 4): Game {
        val roles = listOf(
            BuiltInRoles.MAFIA, BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF,
            BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN,
        )
        val g = Game(catalog)
        g.start(
            config(roles.groupingBy { it }.eachCount()).copy(foulLimit = limit),
            roles.mapIndexed { i, _ -> Seat(seat(i + 1), "Игрок ${i + 1}") },
            roles.map(catalog::role),
        )
        g.assignRoles(roles.mapIndexed { i, r -> seat(i + 1) to r }.toMap())
        return g
    }

    // ── Счёт ────────────────────────────────────────────────────────────────────

    @Test
    fun `fouls accumulate on the seat and nowhere else`() {
        val g = game()
        g.giveFoul(seat(1), FoulReason.GESTURES)
        g.giveFoul(seat(1), FoulReason.TABLE_KNOCK)
        g.giveFoul(seat(2), FoulReason.SPOKE_OUT_OF_TURN)

        assertEquals(2, g.state.foulsOf(seat(1)))
        assertEquals(1, g.state.foulsOf(seat(2)))
        assertEquals(0, g.state.foulsOf(seat(3)), "место без фолов не заводится в карте само")
    }

    /**
     * Регламент фолы между кругами не сбрасывает, и за столом их помнят до конца игры.
     * Проверяется через ночь: если бы счёт жил только внутри круга, он бы её не пережил.
     */
    @Test
    fun `fouls survive the night`() {
        val g = game()
        g.giveFoul(seat(4), FoulReason.GESTURES)
        g.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(5))))

        assertEquals(1, g.state.foulsOf(seat(4)), "фол забылся к утру")
    }

    // ── Порог ───────────────────────────────────────────────────────────────────

    @Test
    fun `the table threshold takes the seat out of the game`() {
        val g = game(limit = 4)
        repeat(3) { assertFalse(g.giveFoul(seat(1), FoulReason.GESTURES), "рано") }
        assertTrue(g.state.player(seat(1)).alive, "три фола при пороге четыре — ещё в игре")

        assertTrue(g.giveFoul(seat(1), FoulReason.GESTURES), "четвёртый фол выводит из партии")
        assertFalse(g.state.player(seat(1)).alive)
        assertEquals(DeathCause.FOULED_OUT, g.state.player(seat(1)).death?.cause)
    }

    @Test
    fun `a club that plays to three removes on the third`() {
        val g = game(limit = 3)
        repeat(2) { g.giveFoul(seat(1), FoulReason.GESTURES) }
        assertTrue(g.state.player(seat(1)).alive)

        assertTrue(g.giveFoul(seat(1), FoulReason.GESTURES))
        assertFalse(g.state.player(seat(1)).alive)
    }

    /**
     * **Порог едет внутри партии.** Партия, сыгранная на пороге четыре, обязана переиграться
     * по четырём и после того, как ведущий поставил три, — иначе архив пересчитается
     * по сегодняшнему правилу и покажет партию, которой не было.
     */
    @Test
    fun `an archived game replays by its own threshold`() {
        val g = game(limit = 4)
        repeat(3) { g.giveFoul(seat(1), FoulReason.GESTURES) }

        val replayed = GameReducer.fold(g.events, catalog)

        assertTrue(replayed.player(seat(1)).alive, "три фола при пороге четыре — место в игре")
        assertEquals(3, replayed.foulsOf(seat(1)))
    }

    // ── Дисквалифицирующие ──────────────────────────────────────────────────────

    @Test
    fun `a disqualifying foul does not wait for the count`() {
        val g = game(limit = 4)

        assertTrue(g.giveFoul(seat(2), FoulReason.PEEKED), "подглядывание выводит сразу")
        assertFalse(g.state.player(seat(2)).alive)
        assertEquals(1, g.state.foulsOf(seat(2)), "фол при этом записан, а не пропущен")
    }

    @Test
    fun `a disqualifying foul works at a table that does not count fouls`() {
        val g = game(limit = 0)

        val refusal = assertFailsWith<IllegalArgumentException> { g.giveFoul(seat(1), FoulReason.GESTURES) }
        assertTrue("не считают" in (refusal.message ?: ""), refusal.message ?: "")

        assertTrue(
            g.giveFoul(seat(1), FoulReason.ABUSE),
            "«фолы не копят» — правило клуба, а не разрешение оскорблять",
        )
    }

    // ── Отказы фасада ───────────────────────────────────────────────────────────

    @Test
    fun `the facade refuses a foul on a seat that is out`() {
        val g = game()
        g.giveFoul(seat(1), FoulReason.PEEKED)

        val refusal = assertFailsWith<IllegalArgumentException> { g.giveFoul(seat(1), FoulReason.GESTURES) }
        assertTrue("уже выбыло" in (refusal.message ?: ""), refusal.message ?: "")
    }

    @Test
    fun `the facade refuses a foul on a seat that is not at the table`() {
        val g = game()
        assertFailsWith<IllegalArgumentException> { g.giveFoul(seat(99), FoulReason.GESTURES) }
        assertTrue(g.events.none { it is GameEvent.FoulGiven }, "отказавший фасад не пишет событий")
    }

    // ── Отмена ──────────────────────────────────────────────────────────────────

    /**
     * **Одно нажатие ведущего — одно событие.** Первая редакция писала удаление отдельным
     * событием следом, и отмена возвращала игрока, оставляя фол: ведущий видел живое место
     * с четырьмя фолами при пороге четыре.
     */
    @Test
    fun `undo takes back the foul and the removal together`() {
        val g = game(limit = 4)
        repeat(4) { g.giveFoul(seat(1), FoulReason.GESTURES) }
        assertFalse(g.state.player(seat(1)).alive)

        g.undo()

        assertTrue(g.state.player(seat(1)).alive, "отмена вернула место")
        assertEquals(3, g.state.foulsOf(seat(1)), "и счёт вернулся вместе с ним")
    }

    // ── Список причин ───────────────────────────────────────────────────────────

    /**
     * Порядок объявления — часть договора: экран показывает причины тем же порядком,
     * и вперемешку они заставили бы ведущего помнить, какие из четырнадцати работают иначе.
     */
    @Test
    fun `disqualifying reasons stand as one tail, not scattered`() {
        val flags = FoulReason.entries.map { it.disqualifying }

        assertEquals(
            flags.sortedBy { it },
            flags,
            "дисквалифицирующие причины перемешаны с обычными: ${FoulReason.entries.map { it.label to it.disqualifying }}",
        )
        assertTrue(FoulReason.counted.isNotEmpty() && FoulReason.disqualifying.isNotEmpty())
        assertEquals(FoulReason.entries.size, FoulReason.counted.size + FoulReason.disqualifying.size)
    }

    @Test
    fun `every reason says what it is out loud`() {
        val blank = FoulReason.entries.filter { it.label.isBlank() }
        assertEquals(emptyList(), blank, "причина без подписи ведущему не читается")
        assertEquals(
            FoulReason.entries.size,
            FoulReason.entries.map { it.label }.distinct().size,
            "две причины названы одинаково — за столом их не различить",
        )
    }
}
