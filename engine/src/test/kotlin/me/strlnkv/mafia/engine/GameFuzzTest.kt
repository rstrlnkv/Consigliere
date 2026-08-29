package me.strlnkv.mafia.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class GameFuzzTest {

    private val maxPhases = 200

    @Test
    fun `random games always terminate without crashing`() {
        repeat(2000) { iteration ->
            val random = Random(iteration)
            val playerCount = random.nextInt(4, 19)
            val roster = RosterSuggester.suggest(playerCount)

            val roles = roster.flatMap { (id, n) -> List(n) { id } }.shuffled(random)
            val game = Game(catalog)
            game.apply(
                tableSet(
                    roster,
                    roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "И${i + 1}") },
                    TableConfig(roster, raiseAllOnTie = random.nextBoolean()),
                )
            )
            game.apply(GameEvent.RolesAssigned(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap()))

            var phases = 0
            while (game.winState() == WinState.Continue) {
                if (++phases > maxPhases) fail("Партия $iteration не закончилась за $maxPhases фаз")
                when (val phase = game.state.phase) {
                    is Phase.Night -> game.commitNight(randomActions(game.state, random))
                    is Phase.Day -> {
                        val alive = game.state.alivePlayers.map { it.seat }
                        if (random.nextInt(4) == 0) {
                            game.endDay()
                        } else {
                            val victim = alive.random(random)
                            game.commitVote(
                                rounds = listOf(VoteRound(listOf(victim), mapOf(victim to alive.size))),
                                eliminated = if (victim in game.state.voteProtected) emptyList() else listOf(victim),
                            )
                        }
                    }
                    else -> fail("Неожиданная фаза $phase в партии $iteration")
                }
                assertTrue(game.state.players.all { it.alive || it.death != null }, "Мертвец без причины смерти, партия $iteration")
            }

            // Партия должна пережить запись и чтение. Это единственное место, где кодек
            // проверяется на тысячах настоящих партий, а не на одном наборе из руки.
            val restored = Game.from(EventCodec.decode(EventCodec.encode(game.events)))
            assertEquals(game.state, restored.state, "партия $iteration не пережила архив")
        }
    }

    private fun randomActions(state: GameState, random: Random): List<NightAction> =
        NightPlanner.plan(state, catalog).mapNotNull { step ->
            val actor = step.actorSeats.random(random)
            val targets = NightPlanner.allowedTargets(state, catalog, step, actor)
            if (targets.isEmpty()) null
            else NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
        }

    @Test
    fun `undo always returns to the previous state`() {
        val random = Random(42)
        val roster = RosterSuggester.suggest(10)
        val roles = roster.flatMap { (id, n) -> List(n) { id } }.shuffled(random)
        val game = Game(catalog)
        game.apply(tableSet(roster, roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "И${i + 1}") }, TableConfig(roster)))
        game.apply(GameEvent.RolesAssigned(roles.mapIndexed { i, r -> SeatNo(i + 1) to r }.toMap()))

        repeat(5) {
            if (game.winState() != WinState.Continue) return@repeat
            val before = game.state
            when (game.state.phase) {
                is Phase.Night -> game.commitNight(randomActions(game.state, random))
                is Phase.Day -> {
                    val victim = game.state.alivePlayers.map { it.seat }.random(random)
                    game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to 5))), listOf(victim))
                }
                else -> return@repeat
            }
            game.undo()
            assertTrue(game.state == before, "Отмена не вернула прежнее состояние")
        }
    }
}
