package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Engine
import me.strlnkv.mafia.engine.EventCodec
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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

        archive.create("g1", startedAt = 1000L)
        archive.save("g1", game, finishedAt = null)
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

        archive.create("g1", startedAt = 1000L)
        archive.save("g1", game, finishedAt = 2000L)

        val row = archive.observeAll().first().single()
        assertEquals("g1", row.id)
        assertEquals(1000L, row.startedAt)
        assertEquals(2000L, row.finishedAt)
        assertEquals(3, row.playerCount)
        assertEquals(Faction.BLACK, row.winner)
        assertEquals(true, row.readable)
    }

    @Test
    fun `an unfinished game is the one that can be resumed`() = runTest {
        val archive = archive()
        archive.create("done", startedAt = 1000L)
        archive.save("done", startedGame().also { it.commitNight(emptyList()) }, finishedAt = 2000L)
        archive.create("live", startedAt = 3000L)
        archive.save("live", startedGame(), finishedAt = null)

        assertEquals("live", archive.unfinished()?.id)
    }

    @Test
    fun `there is no unfinished game when everything is done`() = runTest {
        val archive = archive()
        archive.create("done", startedAt = 1000L)
        archive.save("done", startedGame(), finishedAt = 2000L)

        assertNull(archive.unfinished())
    }

    @Test
    fun `saving twice under one id replaces the game`() = runTest {
        val archive = archive()
        val game = startedGame()
        archive.create("g1", startedAt = 1000L)
        archive.save("g1", game, finishedAt = null)

        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        archive.save("g1", game, finishedAt = null)

        assertEquals(1, archive.observeAll().first().size, "партия одна, а не две версии одной")
        assertEquals(game.state, archive.load("g1")?.state)
    }

    @Test
    fun `saving repeatedly does not move the startedAt set at creation`() = runTest {
        // create() ставит время один раз; save() зовётся десятками раз за партию
        // и не получает startedAt вовсе — переписать его молча он не может.
        val archive = archive()
        val game = startedGame()
        archive.create("g1", startedAt = 1000L)

        archive.save("g1", game, finishedAt = null)
        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        archive.save("g1", game, finishedAt = null)
        game.finish()
        archive.save("g1", game, finishedAt = 9000L)

        assertEquals(1000L, archive.observeAll().first().single().startedAt)
    }

    @Test
    fun `saving a game that was never created throws instead of silently inventing one`() = runTest {
        assertFailsWith<IllegalStateException> { archive().save("никогда не заводили", startedGame(), null) }
    }

    @Test
    fun `a deleted game is gone`() = runTest {
        val archive = archive()
        archive.create("g1", startedAt = 1000L)
        archive.save("g1", startedGame(), finishedAt = null)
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
        archive.create("old", startedAt = 1000L)
        archive.save("old", startedGame(), finishedAt = null)
        archive.create("new", startedAt = 5000L)
        archive.save("new", startedGame(), finishedAt = null)

        assertEquals(listOf("new", "old"), archive.observeAll().first().map { it.id })
    }

    @Test
    fun `loadEvents returns the same events as the full game, without folding them`() = runTest {
        val archive = archive()
        val game = startedGame()
        game.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        archive.create("g1", startedAt = 1000L)
        archive.save("g1", game, finishedAt = null)

        assertEquals(game.events, archive.loadEvents("g1"))
    }

    @Test
    fun `loadEvents on a missing game returns null rather than throwing`() = runTest {
        assertNull(archive().loadEvents("нет такой"))
    }

    // Строки ниже пишутся напрямую через DAO: `save` не может завести незнакомую фракцию,
    // строку из будущей схемы или испорченный JSON — это состояние приходит только
    // с диска (откат сборки, восстановленный бэкап, установка рядом более новой версии).

    @Test
    fun `an unrecognised winner does not kill the archive list`() = runTest {
        val db = testDatabase()
        db.games().upsert(
            GameEntity(
                id = "g1",
                startedAt = 1000L,
                finishedAt = 2000L,
                playerCount = 3,
                winner = "JESTER", // фракция из сборки новее этой
                schemaVersion = Engine.SCHEMA_VERSION,
                events = EventCodec.encode(emptyList()),
            )
        )

        val row = RoomGameArchive(db.games()).observeAll().first().single()

        assertEquals(null, row.winner, "незнакомую фракцию нельзя разобрать — не повод уронить список")
    }

    @Test
    fun `a row from a newer schema shows in the list as unreadable`() = runTest {
        val db = testDatabase()
        db.games().upsert(
            GameEntity(
                id = "future",
                startedAt = 1000L,
                finishedAt = null,
                playerCount = 3,
                winner = null,
                schemaVersion = Engine.SCHEMA_VERSION + 1,
                // Валидные события — иначе decode сам бросил бы, и тест ничего не пинил бы.
                events = EventCodec.encode(startedGame().events),
            )
        )

        val row = RoomGameArchive(db.games()).observeAll().first().single()

        assertEquals(false, row.readable)
    }

    @Test
    fun `loading a row from a newer schema throws instead of misreading it`() = runTest {
        val db = testDatabase()
        db.games().upsert(
            GameEntity(
                id = "future",
                startedAt = 1000L,
                finishedAt = null,
                playerCount = 3,
                winner = null,
                // Колонка schemaVersion — из будущей сборки. Сами события валидны и несут
                // текущую (не будущую) встроенную версию: EventCodec.decode() их бы прочёл
                // без единой жалобы. Бросить здесь обязана только собственная проверка
                // GameArchive.load() над колонкой — что и пинует этот тест.
                schemaVersion = Engine.SCHEMA_VERSION + 1,
                events = EventCodec.encode(startedGame().events),
            )
        )

        assertFailsWith<IllegalArgumentException> { RoomGameArchive(db.games()).load("future") }
    }

    @Test
    fun `loading a row with corrupted json throws rather than returning something wrong`() = runTest {
        val db = testDatabase()
        db.games().upsert(
            GameEntity(
                id = "corrupt",
                startedAt = 1000L,
                finishedAt = null,
                playerCount = 3,
                winner = null,
                schemaVersion = Engine.SCHEMA_VERSION,
                events = "точно не json",
            )
        )

        assertFailsWith<SerializationException> { RoomGameArchive(db.games()).load("corrupt") }
    }
}
