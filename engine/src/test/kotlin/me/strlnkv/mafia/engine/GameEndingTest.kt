package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Итог проверяется на настоящих партиях, а не на собранном руками состоянии: он выводится
 * из событий, и подделанная история проверила бы сама себя. Фаза в итоге — та, в которой
 * сделан решивший ход, а не та, в которой партия оказалась после него: ночь, сведясь,
 * уже переводит часы на день, а `GameFinished` — на `Finished`.
 */
class GameEndingTest {

    private fun game(roles: List<RoleId>): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val seats = roles.mapIndexed { i, _ -> Seat(seat(i + 1), "Игрок ${i + 1}") }
        val game = Game(catalog)
        game.start(config(roster), seats, roster.keys.map { catalog.role(it) })
        game.assignRoles(roles.mapIndexed { i, r -> seat(i + 1) to r }.toMap())
        return game
    }

    private fun shot(actor: Int, role: RoleId, target: Int) =
        NightAction(seat(actor), role, abilityIndex = 0, target = seat(target))

    /** Мафия и пять мирных: каждую ночь одного уводят, паритет приходит на четвёртой. */
    private fun blackParityOnNightFour(): Game {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        for (target in listOf(1, 2, 3)) {
            game.commitNight(listOf(shot(6, BuiltInRoles.MAFIA, target)))
            game.endDay()
        }
        game.commitNight(listOf(shot(6, BuiltInRoles.MAFIA, 4)))
        return game
    }

    @Test
    fun `black parity is reported with the night it happened on`() {
        val game = blackParityOnNightFour()

        assertEquals(
            GameEnding(Faction.BLACK, EndingCause.PARITY, Phase.Night(4)),
            game.ending(),
        )
    }

    /** Закрытие партии — запись, а не событие игры: итог от неё не меняется. */
    @Test
    fun `closing the game does not move the ending to the finished phase`() {
        val game = blackParityOnNightFour()
        val before = game.ending()

        game.finish()

        assertEquals(Phase.Finished, game.state.phase)
        assertEquals(before, game.ending())
    }

    @Test
    fun `red win on the day the last black was voted out`() {
        val game = game(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 4)))
        game.commitVote(listOf(VoteRound(candidates = listOf(seat(1)), votes = mapOf(seat(1) to 2))))

        assertEquals(
            GameEnding(Faction.RED, EndingCause.TABLE_CLEARED, Phase.Day(1)),
            game.ending(),
        )
    }

    /**
     * Расклад по порядку проверок ([[what-computes-what#The win conditions and their order]]): на трёх живых 1 нейтрал + 1 чёрный + 1 красный — ещё не победа.
     * Мафия убивает мирного, маньяк — мафию, и нейтрал остаётся один.
     */
    @Test
    fun `the last neutral standing wins on the night the rest died`() {
        val game = game(
            listOf(
                BuiltInRoles.MAFIA,
                BuiltInRoles.MANIAC,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
            )
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 3), shot(2, BuiltInRoles.MANIAC, 4)))
        assertEquals(WinState.Continue, game.winState())
        game.endDay()
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 5), shot(2, BuiltInRoles.MANIAC, 1)))

        assertEquals(
            GameEnding(Faction.NEUTRAL, EndingCause.LAST_NEUTRAL, Phase.Night(2)),
            game.ending(),
        )
    }

    /** Два маньяка добирают мирных, а потом друг друга: за столом не остаётся никого. */
    @Test
    fun `nobody left alive is a draw with no winner`() {
        val game = game(
            listOf(BuiltInRoles.MANIAC, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MANIAC, 3), shot(2, BuiltInRoles.MANIAC, 4)))
        game.endDay()
        game.commitNight(listOf(shot(1, BuiltInRoles.MANIAC, 2), shot(2, BuiltInRoles.MANIAC, 1)))

        assertEquals(
            GameEnding(null, EndingCause.NO_ONE_ALIVE, Phase.Night(2)),
            game.ending(),
        )
    }

    @Test
    fun `a game still running has no ending`() {
        val game = game(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 4)))

        assertEquals(WinState.Continue, game.winState())
        assertNull(game.ending())
    }

    /**
     * Стол собран, роли не розданы: у `WinChecker` место без роли ни за кого не играет,
     * и такой стол читается как «чёрных ноль, нейтралов ноль» — победа красных. Это
     * терпимость к недораздаче, а не итог, и итогом она становиться не должна.
     */
    @Test
    fun `a table whose roles are not dealt yet has no ending`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.start(
            config(roster),
            listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря"), Seat(seat(3), "Вика")),
            roster.keys.map { catalog.role(it) },
        )

        assertEquals(Phase.RoleAssignment, game.state.phase)
        assertNull(game.ending())
    }
}
