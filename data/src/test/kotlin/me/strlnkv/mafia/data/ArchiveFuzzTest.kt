package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightPlanner
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleDealer
import me.strlnkv.mafia.engine.RosterSuggester
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound
import me.strlnkv.mafia.engine.WinState
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ArchiveFuzzTest {

    private val catalog = RoleCatalog.builtIn()

    @Test
    fun `a hundred random games survive the archive`() = runTest {
        val archive = testDatabase().let { RoomGameArchive(it.games()) }

        repeat(100) { iteration ->
            val random = Random(iteration)
            val game = playRandomGame(random, iteration)

            archive.create("g$iteration", startedAt = iteration.toLong())
            archive.save("g$iteration", game, finishedAt = null)
            val loaded = archive.load("g$iteration") ?: fail("партия $iteration не нашлась")

            assertEquals(game.state, loaded.state, "партия $iteration изменилась в хранилище")
            assertEquals(game.events, loaded.events, "события партии $iteration изменились")
        }
    }

    private fun playRandomGame(random: Random, iteration: Int): Game {
        val playerCount = random.nextInt(4, 16)
        val roster = RosterSuggester.suggest(playerCount)
        val seats = (1..playerCount).map { Seat(SeatNo(it), "И$it", playerId = "p$it") }

        val game = Game(catalog)
        game.start(TableConfig(roster, raiseAllOnTie = random.nextBoolean()), seats, roster.keys.map { catalog.role(it) })
        game.assignRoles(RoleDealer.deal(roster, seats, random))

        var phases = 0
        while (game.winState() == WinState.Continue) {
            if (++phases > 200) fail("партия $iteration не закончилась")
            when (game.state.phase) {
                is Phase.Night -> game.commitNight(randomActions(game, random))
                is Phase.Day -> {
                    if (random.nextInt(4) == 0) {
                        game.endDay()
                    } else {
                        val victim = game.state.alivePlayers.map { it.seat }.random(random)
                        game.commitVote(listOf(VoteRound(listOf(victim), mapOf(victim to game.state.alivePlayers.size))))
                    }
                }
                else -> fail("неожиданная фаза в партии $iteration")
            }
        }
        game.finish()
        return game
    }

    private fun randomActions(game: Game, random: Random): List<NightAction> =
        NightPlanner.plan(game.state, catalog).mapNotNull { step ->
            val actor = step.actorSeats.random(random)
            val targets = NightPlanner.allowedTargets(game.state, catalog, step, actor)
            if (targets.isEmpty()) null
            else NightAction(actor, step.roleId, step.abilityIndex, targets.random(random))
        }
}
