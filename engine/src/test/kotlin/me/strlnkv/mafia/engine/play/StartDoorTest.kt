package me.strlnkv.mafia.engine.play

import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.TargetRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * **Стол проверяется на входе, а не на первой ночи.**
 *
 * `Game.start` не проверял ничего, кроме «стол уже собран». `RosterValidator` существовал
 * и звал его **только экран настройки** — то есть правило держала вёрстка. Собственный
 * комментарий валидатора это и признаёт: «роль с `CHECK` без `reveals`… настройку стола
 * проходит молча и роняет движок посреди первой же ночи. `RoleValidator` этого не ловит
 * сам — его никто не звал».
 *
 * Живой путь спасало то, что и состав, и роли берутся из одного каталога, — то есть
 * согласованность двух экранов, а не тип. Это ровно класс «механизм построен, проводки нет».
 */
class StartDoorTest {

    /** Роль, у которой проверка ничего не показывает: `CHECK` без `reveals`. */
    private val brokenSeer = Role(
        id = RoleId("seer-broken"),
        name = "Ясновидящий",
        faction = Faction.RED,
        wakeOrder = 30,
        abilities = listOf(
            Ability(
                action = ActionKind.CHECK,
                reveals = null,
                target = TargetRule.NOT_SELF,
                cadence = Cadence.EVERY_NIGHT,
                actor = Actor.SOLO,
                priority = 20,
            ),
        ),
        passive = Passive.NONE,
        builtIn = false,
    )

    @Test
    fun `стол с неисправной ролью не собирается`() {
        val catalog = RoleCatalog.builtIn().withCustom(listOf(brokenSeer))
        val roster = mapOf(brokenSeer.id to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 1)
        val game = Game(catalog)

        val refusal = runCatching {
            game.start(
                config = TableConfig(roster = roster),
                seats = (1..3).map { Seat(SeatNo(it), "Место $it") },
                roles = roster.keys.map { catalog.role(it) },
            )
        }.exceptionOrNull()

        assertTrue(
            refusal is IllegalArgumentException,
            "стол с ролью «проверка без ответа» собрался — он упадёт посреди первой ночи: $refusal",
        )
    }

    /**
     * **Стол без чёрных фасад пропускает — и это решение, а не пропуск.**
     *
     * `RosterError` смешивает два разных сорта: невозможное (`UnknownRole`, `UnusableRole`,
     * `CountMismatch` — партия несчитаема) и неразумное (`NoBlack`, `NoRed` — совет ведущему).
     * Фасад отказывает в первом. Второе движок считает честно: стол из маньяков и мирных
     * доигрывается до `NO_ONE_ALIVE`, и такая партия описана `GameEndingTest`. Запретить её
     * здесь значило бы отнять у движка законный исход ради правила, место которому — экран
     * настройки.
     */
    @Test
    fun `стол без чёрных собирается — это совет ведущему, а не запрет`() {
        val catalog = RoleCatalog.builtIn()
        val roster = mapOf(BuiltInRoles.CIVILIAN to 2, BuiltInRoles.MANIAC to 1)
        val game = Game(catalog)

        game.start(
            config = TableConfig(roster = roster),
            seats = (1..3).map { Seat(SeatNo(it), "Место $it") },
            roles = roster.keys.map { catalog.role(it) },
        )

        assertEquals(
            listOf(GameEvent.TableSet::class), game.events.map { it::class },
            "стол без чёрных перестал собираться: старт обязан записать ровно одно событие — рассадку",
        )
    }

    @Test
    fun `состав, не сходящийся с числом мест, не собирается`() {
        val catalog = RoleCatalog.builtIn()
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 5)
        val game = Game(catalog)

        val refusal = runCatching {
            game.start(
                config = TableConfig(roster = roster),
                seats = (1..3).map { Seat(SeatNo(it), "Место $it") },   // мест три, ролей шесть
                roles = roster.keys.map { catalog.role(it) },
            )
        }.exceptionOrNull()

        assertTrue(refusal is IllegalArgumentException, "состав на шестерых сел за стол на троих")
    }

    @Test
    fun `два места с одним номером не собираются`() {
        val catalog = RoleCatalog.builtIn()
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)

        val refusal = runCatching {
            game.start(
                config = TableConfig(roster = roster),
                seats = listOf(Seat(SeatNo(1), "А"), Seat(SeatNo(1), "Б"), Seat(SeatNo(2), "В")),
                roles = roster.keys.map { catalog.role(it) },
            )
        }.exceptionOrNull()

        assertTrue(refusal is IllegalArgumentException, "два места под одним номером сели за стол")
    }

    /**
     * **Ответ пишется только на заданный вопрос.**
     *
     * Ветки `commitVote` разбирались по порядку, и когда голосование решалось само,
     * а ответ на «поднимать всех» приходил непустым, в архив всё равно уезжал ответ —
     * против того, что обещает поле события: «null, если до вопроса не дошло». Архив
     * утверждал, что город отвечал на вопрос, которого ему не задавали.
     */
    @Test
    fun `ответ на незаданный вопрос не записывается`() {
        val t = Table.classicTen()
        t.night(t.shoots(by = 1, at = 10))   // партия начинается ночью, голосуют днём

        val refusal = runCatching { t.vote(1 to 6, raiseAll = true) }.exceptionOrNull()

        assertTrue(
            refusal is IllegalArgumentException,
            "ответ на «поднимать всех» записан в день, который решился сам: $refusal",
        )
    }

    /** Место, которого за столом нет, не удаляется — и в архиве не появляется. */
    @Test
    fun `удалить можно только живое место этого стола`() {
        val t = Table.classicTen()

        val noSuchSeat = runCatching {
            t.remove(seat = 42)
        }.exceptionOrNull()
        assertTrue(noSuchSeat is IllegalArgumentException, "удалилось место, которого нет за столом")

        t.night(t.shoots(by = 1, at = 6))
        val alreadyGone = runCatching { t.remove(seat = 6) }.exceptionOrNull()
        assertTrue(alreadyGone is IllegalArgumentException, "удалилось место, которое уже выбыло")
    }

    /** И то, ради чего дверь: законный стол собирается молча. */
    @Test
    fun `законный стол собирается`() {
        val t = Table.classicTen()
        assertTrue(t.alive.size == 10, "классическая десятка перестала собираться")
    }
}
