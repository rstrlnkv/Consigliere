package me.strlnkv.mafia.app

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Тестовый двойник `GameArchive` из `:data`. Считает вызовы `save` и помнит последний
 * `finishedAt`, чтобы тесты могли проверять автосохранение, не поднимая Room.
 */
class FakeArchive : GameArchive {

    var saves = 0
        private set
    var lastFinishedAt: Long? = null
        private set

    /** Заставляет `save` падать — проверить, что несохранённый ход не остаётся в памяти. */
    var failOnSave: Boolean = false

    private val games = mutableMapOf<String, Game>()
    private val startedAt = mutableMapOf<String, Long>()

    override fun observeAll(): Flow<List<ArchivedGame>> = MutableStateFlow(emptyList())

    override suspend fun create(id: String, startedAt: Long) {
        this.startedAt[id] = startedAt
    }

    override suspend fun save(id: String, game: Game, finishedAt: Long?) {
        if (failOnSave) throw IllegalStateException("диск недоступен")
        check(id in startedAt) { "Партия $id не заведена: сначала create(id, startedAt)" }
        saves++
        lastFinishedAt = finishedAt
        games[id] = game
    }

    override suspend fun load(id: String): Game? = games[id]

    override suspend fun loadEvents(id: String): List<GameEvent>? = games[id]?.events

    override suspend fun unfinished(): ArchivedGame? = null

    override suspend fun delete(id: String) {
        games.remove(id)
        startedAt.remove(id)
    }
}

class GameSessionTest {

    private val catalog = RoleCatalog.builtIn()

    private suspend fun session(archive: FakeArchive = FakeArchive()): Pair<GameSession, FakeArchive> {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            (1..3).map { Seat(SeatNo(it), "И$it") },
            roster.keys.map { catalog.role(it) },
        )
        game.assignRoles(
            mapOf(
                SeatNo(1) to BuiltInRoles.MAFIA,
                SeatNo(2) to BuiltInRoles.CIVILIAN,
                SeatNo(3) to BuiltInRoles.CIVILIAN,
            )
        )
        archive.create("g1", startedAt = 0L)
        return GameSession("g1", game, catalog, archive) to archive
    }

    @Test
    fun `state follows the game`() = runTest {
        val (session, _) = session()
        assertEquals(Phase.Night(1), session.state.value.phase)

        session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        assertEquals(Phase.Day(1), session.state.value.phase)
    }

    @Test
    fun `every move reaches the archive`() = runTest {
        val (session, archive) = session()
        val before = archive.saves

        session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))

        assertEquals(before + 1, archive.saves, "ход, не доехавший до архива, теряется при убийстве приложения")
    }

    @Test
    fun `undo reaches the archive too`() = runTest {
        val (session, archive) = session()
        session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        val before = archive.saves

        session.undo()

        assertEquals(Phase.Night(1), session.state.value.phase)
        assertEquals(before + 1, archive.saves, "иначе отменённый ход воскреснет после перезапуска")
    }

    @Test
    fun `a finished game is stamped as finished`() = runTest {
        val (session, archive) = session()
        session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        session.finish(finishedAt = 5000L)

        assertEquals(5000L, archive.lastFinishedAt)
        assertTrue(session.state.value.phase == Phase.Finished)
    }

    @Test
    fun `an unfinished game is stamped as unfinished`() = runTest {
        val (session, archive) = session()
        session.commitNight(emptyList())

        assertEquals(null, archive.lastFinishedAt, "недоигранная партия — та, у которой нет времени конца")
    }

    @Test
    fun `the night plan comes from the engine, not from the screen`() = runTest {
        val (session, _) = session()
        assertEquals(listOf(BuiltInRoles.MAFIA), session.nightPlan().map { it.roleId })
    }

    @Test
    fun `a move that cannot be saved does not happen`() = runTest {
        val (session, archive) = session()
        archive.failOnSave = true

        assertFailsWith<IllegalStateException> {
            session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        }

        assertEquals(
            Phase.Night(1),
            session.state.value.phase,
            "ход, не доехавший до архива, не должен остаться в памяти",
        )
    }

    @Test
    fun `a failed save does not undo more than the move that failed`() = runTest {
        val (session, archive) = session()
        session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        assertEquals(Phase.Day(1), session.state.value.phase)

        archive.failOnSave = true
        assertFailsWith<IllegalStateException> { session.undo() }

        // `undo` сам не добавляет событий: если бы откат срабатывал безусловно, неудачная
        // запись отменённого хода сняла бы ещё один — и партия откатилась бы на два хода,
        // а не на один.
        assertEquals(
            Phase.Night(1),
            session.state.value.phase,
            "неудачная запись отменённого хода не должна снимать ещё один ход",
        )
    }
}
