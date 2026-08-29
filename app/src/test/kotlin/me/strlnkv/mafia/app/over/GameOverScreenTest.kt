package me.strlnkv.mafia.app.over

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.WinState
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Экран конца партии проверяется на настоящих партиях, а не на собранном руками состоянии:
 * судьбы он читает из событий, и подделанный список событий проверил бы только сам себя.
 */
class GameOverScreenTest {

    private val catalog = RoleCatalog.builtIn()

    private fun game(roles: List<RoleId>): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val seats = roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "Игрок ${i + 1}") }
        val game = Game(catalog)
        game.start(TableConfig(roster), seats, roster.keys.map(catalog::role))
        game.assignRoles(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap())
        return game
    }

    private fun shot(actor: Int, role: RoleId, target: Int) =
        NightAction(SeatNo(actor), role, abilityIndex = 0, target = SeatNo(target))

    private fun fatesOf(game: Game) = seatFates(game.state.players, game.events, catalog)

    private fun fateOf(game: Game, seat: Int) = fatesOf(game).first { it.seat == SeatNo(seat) }.fate

    @Test
    fun `winner lines name the side, not the rule`() {
        assertEquals("Победили красные", winnerLine(WinState.Won(Faction.RED)))
        assertEquals("Победили чёрные", winnerLine(WinState.Won(Faction.BLACK)))
        assertEquals("Победил нейтрал", winnerLine(WinState.Won(Faction.NEUTRAL)))
        assertEquals("Ничья", winnerLine(WinState.Draw))
    }

    @Test
    fun `reveal covers every seat with place, name, role and fate`() {
        val game = game(listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))
        val fates = fatesOf(game)

        assertEquals(listOf(1, 2, 3), fates.map { it.seat.value })
        assertEquals(listOf("Игрок 1", "Игрок 2", "Игрок 3"), fates.map { it.name })
        assertEquals(listOf("Мафия", "Шериф", "Мирный"), fates.map { it.roleName })
        assertEquals(listOf(Faction.BLACK, Faction.RED, Faction.RED), fates.map { it.faction })
        assertEquals(listOf("жив", "жив", "жив"), fates.map { it.fate })
    }

    /** Ночь, голосование и рука ведущего — три разные строки, а не общее «мёртв». */
    @Test
    fun `each way out of the game gets its own line`() {
        val game = game(
            listOf(
                BuiltInRoles.MAFIA,
                BuiltInRoles.MAFIA,
                BuiltInRoles.SHERIFF,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
            )
        )
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 4)))
        game.commitVote(listOf(VoteRound(candidates = listOf(SeatNo(5)), votes = mapOf(SeatNo(5) to 3))))
        game.removePlayer(SeatNo(6), RemovalReason.LEFT_TABLE)
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 3)))

        assertEquals("убит в ночь 1", fateOf(game, 4))
        assertEquals("изгнан в день 1", fateOf(game, 5))
        assertEquals("ушёл со стола", fateOf(game, 6))
        assertEquals("убит в ночь 2", fateOf(game, 3))
        assertEquals("жив", fateOf(game, 1))
    }

    @Test
    fun `the host removing a player reads differently from a player leaving`() {
        val game = game(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)
        )
        game.removePlayer(SeatNo(4), RemovalReason.HOST_DECISION)

        assertEquals("снят ведущим", fateOf(game, 4))
    }

    /**
     * Расклад из спеки §7: на трёх живых стоят 1 нейтрал + 1 чёрный + 1 красный —
     * паритета нет, идёт ночь. Мафия убивает мирного, маньяк — мафию, живым остаётся
     * один маньяк. Экран обязан назвать нейтрала победителем и при этом рассказать,
     * что случилось с каждым.
     */
    @Test
    fun `the neutral wins alone and the reveal still tells the whole table`() {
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
        // 1 чёрный, 1 нейтрал, 1 красный — по §7 это ещё не победа никому.
        assertEquals(WinState.Continue, game.winState())
        game.endDay()
        game.commitNight(listOf(shot(1, BuiltInRoles.MAFIA, 5), shot(2, BuiltInRoles.MANIAC, 1)))

        assertEquals(WinState.Won(Faction.NEUTRAL), game.winState())
        game.finish()

        val fates = fatesOf(game)
        assertEquals(
            listOf("убит в ночь 2", "жив", "убит в ночь 1", "убит в ночь 1", "убит в ночь 2"),
            fates.map { it.fate },
        )
        assertEquals(
            listOf("Мафия", "Маньяк", "Мирный", "Мирный", "Мирный"),
            fates.map { it.roleName },
        )
    }

    /**
     * `GameReducer` держит первую причину смерти настоящей — раскрытие обязано держать ту же.
     * Рука ведущего на уже изгнанном месте не переписывает «изгнан» на «снят ведущим».
     */
    @Test
    fun `a later removal does not rewrite an already recorded fate`() {
        val game = game(
            listOf(
                BuiltInRoles.MAFIA,
                BuiltInRoles.MAFIA,
                BuiltInRoles.SHERIFF,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
                BuiltInRoles.CIVILIAN,
            )
        )
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(VoteRound(candidates = listOf(SeatNo(5)), votes = mapOf(SeatNo(5) to 3))))
        game.removePlayer(SeatNo(5), RemovalReason.HOST_DECISION)

        assertEquals("изгнан в день 1", fateOf(game, 5))
    }
}
