package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.NightResolver
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * **Доска говорит, что проверяющий увидел, а не только что он проверил.**
 *
 * До этой правки строка кончалась на цели: «Шериф проверяет, цель: Глеб». Ведущий приходит
 * на доску в том числе за ответом — и не находил его нигде, кроме собственной памяти.
 *
 * Ответ считает **тот же резолвер**, которым ночь сведётся по «Закончить ночь», и называет
 * тот же `checkVerdict`, что и разбор. Второй расчёт на его месте был бы вторым изложением
 * правил ночи, расходящимся с первым в тот день, когда правила поправят.
 */
class BoardVerdictTest {

    private val catalog = RoleCatalog.builtIn()

    /** Мафия, шериф и путана за одним столом: есть кому проверять и есть кому снимать. */
    private val table = listOf(
        PlayerState(SeatNo(1), "Кирилл", roleId = BuiltInRoles.MAFIA),
        PlayerState(SeatNo(2), "Аня", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(3), "Глеб", roleId = BuiltInRoles.CIVILIAN),
        PlayerState(SeatNo(4), "Даша", roleId = BuiltInRoles.CIVILIAN),
        PlayerState(SeatNo(5), "Ира", roleId = BuiltInRoles.COURTESAN),
        PlayerState(SeatNo(6), "Лена", roleId = BuiltInRoles.CIVILIAN),
    )

    private val state = GameState(
        config = TableConfig(table.mapNotNull { it.roleId }.groupingBy { it }.eachCount()),
        players = table,
        phase = Phase.Night(2),
    )

    private val names = SeatNames.of(
        table.map { Seat(it.seat, it.name) },
        unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )
    private val words = testNightWords()
    private val factionWords = testFactionWords()

    private fun board(vararg claims: Pair<Int, Int>): List<String> {
        val steps = NightPlanner.plan(state, catalog)
        var draft = NightDraft(steps)
        for ((actor, target) in claims) {
            val step = steps.first { SeatNo(actor) in it.actorSeats }
            draft = draft.choose(step, SeatNo(actor), SeatNo(target))
        }
        val verdicts = NightResolver.resolve(state, catalog, draft.actions())
            .checks
            .associate { it.checkerSeat to checkVerdict(it.revealed, catalog, words, factionWords) }
        return boardStages(table, steps, draft, catalog, names, words, factionWords, verdicts)
            .flatMap { it.claims }
            .map { it.text }
    }

    @Test
    fun `строка проверки несёт ответ`() {
        // Шериф на месте 2 смотрит место 1 — мафию.
        val lines = board(2 to 1)
        val check = lines.single { "роверя" in it || "роверк" in it }

        assertTrue("Мафия" in check, "ответ проверки не попал в строку: «$check»")
        assertTrue(" — " in check, "ответ приписан не тире, а чем-то другим: «$check»")
    }

    @Test
    fun `строка проверки на мирном несёт другой ответ`() {
        val check = board(2 to 3).single { "роверя" in it || "роверк" in it }

        assertTrue("Мафии нет" in check, "ответ на мирном не тот: «$check»")
    }

    /**
     * **Снятая блоком проверка ответа не даёт**, и доска его не выдумывает. Резолвер такую
     * проверку не считает вовсе — значит и приписывать нечего, и тире, ведущее в пустоту,
     * соврало бы про расчёт.
     */
    @Test
    fun `снятая блоком проверка остаётся без ответа`() {
        val blocked = board(5 to 2, 2 to 1)
        val check = blocked.single { "роверя" in it || "роверк" in it }

        assertTrue(" — " !in check, "у снятой блоком проверки появился ответ: «$check»")
    }

    /**
     * Заявки не-проверок остаются как были: ответа у них нет по смыслу, и тире после цели
     * читалось бы обещанием, которого никто не давал.
     */
    @Test
    fun `у выстрела ответа нет`() {
        val shot = board(1 to 3).single { "трел" in it }

        assertTrue(" — " !in shot, "у выстрела появился ответ: «$shot»")
    }

    /** Ответ берётся тем же словарём, что и в разборе: два слова на один расчёт разойдутся. */
    @Test
    fun `ответ назван тем же словарём, что и в разборе`() {
        val steps = NightPlanner.plan(state, catalog)
        val step = steps.first { SeatNo(2) in it.actorSeats }
        val draft = NightDraft(steps).choose(step, SeatNo(2), SeatNo(1))
        val resolved = NightResolver.resolve(state, catalog, draft.actions())

        assertEquals(1, resolved.checks.size)
        assertEquals(
            "Мафия",
            checkVerdict(resolved.checks.single().revealed, catalog, words, factionWords),
            "словарь ответа проверки разошёлся с разбором",
        )
    }
}
