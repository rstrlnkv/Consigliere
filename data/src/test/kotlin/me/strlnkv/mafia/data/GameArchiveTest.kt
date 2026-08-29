package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class GameArchiveTest {

    private val catalog = RoleCatalog.builtIn()

    private fun startedGame(): Game {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            listOf(
                Seat(SeatNo(1), "Аня", playerId = "p1"),
                Seat(SeatNo(2), "Боря", playerId = "p2"),
                Seat(SeatNo(3), "Вика", playerId = "p3"),
            ),
            roster.keys.map { catalog.role(it) },
        )
        game.assignRoles(
            mapOf(
                SeatNo(1) to BuiltInRoles.MAFIA,
                SeatNo(2) to BuiltInRoles.CIVILIAN,
                SeatNo(3) to BuiltInRoles.CIVILIAN,
            )
        )
        return game
    }

    private fun archive() = testDatabase().let { RoomGameArchive(it.games()) }

    @Test
    fun `a saved game comes back with the same state`() = runTest {
        val archive = archive()
        val game = startedGame()
        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))

        archive.save("g1", game, startedAt = 1000L, finishedAt = null)
        val loaded = archive.load("g1")

        assertEquals(game.state, loaded?.state)
        assertEquals(game.events, loaded?.events)
    }

    @Test
    fun `the list summarises without decoding the events`() = runTest {
        val archive = archive()
        val game = startedGame()
        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        game.finish()

        archive.save("g1", game, startedAt = 1000L, finishedAt = 2000L)

        val row = archive.observeAll().first().single()
        assertEquals("g1", row.id)
        assertEquals(1000L, row.startedAt)
        assertEquals(2000L, row.finishedAt)
        assertEquals(3, row.playerCount)
        assertEquals(Faction.BLACK, row.winner)
    }

    @Test
    fun `an unfinished game is the one that can be resumed`() = runTest {
        val archive = archive()
        archive.save("done", startedGame().also { it.commitNight(emptyList()) }, 1000L, 2000L)
        archive.save("live", startedGame(), 3000L, null)

        assertEquals("live", archive.unfinished()?.id)
    }

    @Test
    fun `there is no unfinished game when everything is done`() = runTest {
        val archive = archive()
        archive.save("done", startedGame(), 1000L, 2000L)

        assertNull(archive.unfinished())
    }

    @Test
    fun `saving twice under one id replaces the game`() = runTest {
        val archive = archive()
        val game = startedGame()
        archive.save("g1", game, 1000L, null)

        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        archive.save("g1", game, 1000L, null)

        assertEquals(1, archive.observeAll().first().size, "партия одна, а не две версии одной")
        assertEquals(game.state, archive.load("g1")?.state)
    }

    @Test
    fun `a deleted game is gone`() = runTest {
        val archive = archive()
        archive.save("g1", startedGame(), 1000L, null)
        archive.delete("g1")

        assertNull(archive.load("g1"))
        assertEquals(emptyList(), archive.observeAll().first())
    }

    @Test
    fun `a missing game loads as null rather than throwing`() = runTest {
        assertNull(archive().load("нет такой"))
    }

    @Test
    fun `newest games come first`() = runTest {
        val archive = archive()
        archive.save("old", startedGame(), 1000L, null)
        archive.save("new", startedGame(), 5000L, null)

        assertEquals(listOf("new", "old"), archive.observeAll().first().map { it.id })
    }
}
