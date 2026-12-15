package me.strlnkv.mafia.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.setup.FakeCustomRoleRepository
import me.strlnkv.mafia.data.ArchivedGame
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Тестовый двойник `GameArchive` из `:data`. Считает вызовы `save`, помнит последний
 * `finishedAt` и умеет отдавать «недоигранную партию» и притворяться испорченной записью,
 * чтобы тесты могли проверять автосохранение и восстановление, не поднимая Room.
 */
class FakeArchive : GameArchive {

    /**
     * Запись хранит **снимок событий**, а не ссылку на живую партию.
     *
     * Ссылка выглядела бы честнее и была бы подделкой: `save` тогда «сохранял» бы и те
     * ходы, которые до него не доехали, — читатель архива видел бы их просто потому, что
     * держит в руках ту же `Game`. Тест на восстановление после убитого приложения на
     * таком двойнике проверял бы сам себя.
     */
    private class Row(val startedAt: Long) {
        var finishedAt: Long? = null
        var events: List<GameEvent>? = null
        var playerCount: Int = 0
        var winner: Faction? = null
        var corrupt: Boolean = false

        /**
         * Запись сделана более новой сборкой: в списке она видна и помечена нечитаемой,
         * а `loadEvents` падает — ровно как в `RoomGameArchive`, где схему проверяет
         * `readableRow`, а `ArchivedGame.readable` считается по тому же условию.
         */
        var newerBuild: Boolean = false
    }

    var saves = 0
        private set
    var lastFinishedAt: Long? = null
        private set

    /** Заставляет `save` падать — проверить, что несохранённый ход не остаётся в памяти. */
    var failOnSave: Boolean = false

    private val rows = LinkedHashMap<String, Row>()

    /** Как `SELECT * FROM games ORDER BY startedAt DESC` — снимок на момент вызова. */
    override fun observeAll(): Flow<List<ArchivedGame>> = MutableStateFlow(
        rows.entries
            .sortedByDescending { it.value.startedAt }
            .map { (id, row) -> row.toArchivedGame(id) }
    )

    override suspend fun create(id: String, startedAt: Long, game: Game?) {
        rows[id] = Row(startedAt)
        if (game != null) save(id, game, finishedAt = null)
    }

    override suspend fun save(id: String, game: Game, finishedAt: Long?) {
        if (failOnSave) throw IllegalStateException("disk unavailable")
        val row = checkNotNull(rows[id]) { "Game $id was never created: call create(id, startedAt) first" }
        saves++
        lastFinishedAt = finishedAt
        row.finishedAt = finishedAt
        row.events = game.events
        row.playerCount = game.state.players.size
        row.winner = game.state.winner
    }

    override suspend fun load(id: String): Game? = loadEvents(id)
        ?.takeIf { it.isNotEmpty() }
        ?.let(Game::from)

    override suspend fun loadEvents(id: String): List<GameEvent>? {
        val row = rows[id] ?: return null
        if (row.newerBuild) throw IllegalArgumentException("The game was recorded by a newer version of the app")
        if (row.corrupt) throw IllegalArgumentException("Game $id is corrupt")
        return row.events
    }

    /** Самая свежая незаконченная партия — как `SELECT ... WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1`. */
    override suspend fun unfinished(): ArchivedGame? = rows.entries
        .filter { it.value.finishedAt == null }
        .maxByOrNull { it.value.startedAt }
        ?.let { (id, row) -> row.toArchivedGame(id) }

    override suspend fun delete(id: String) {
        rows.remove(id)
    }

    /** Помечает запись испорченной: `load`/`loadEvents` начинают падать, как на битом диске. */
    fun corrupt(id: String) {
        rows[id]?.corrupt = true
    }

    /** Помечает запись сделанной более новой сборкой: `readable = false`, читать нечем. */
    fun recordedByNewerBuild(id: String) {
        rows[id]?.newerBuild = true
    }

    private fun Row.toArchivedGame(id: String) = ArchivedGame(
        id = id,
        startedAt = startedAt,
        finishedAt = finishedAt,
        playerCount = playerCount,
        winner = winner,
        readable = !newerBuild,
    )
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
    fun `a winning vote never offers a replay while waiting for the archive close`() = runTest {
        val (s, archive) = session()
        s.commitNight(emptyList())
        s.commitVote(listOf(VoteRound(emptyList(), mapOf(SeatNo(1) to 2))))
        assertNull(s.voteToReplay())
        assertNull(assertNotNull(GameSession.restore(s.id, archive)).voteToReplay())
        s.finish(1000L)
        assertNull(s.voteToReplay())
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
    fun `a failed finish keeps the winning move and can be retried`() = runTest {
        val (session, archive) = session()
        session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        val before = session.state.value
        val events = session.events.toList()
        archive.failOnSave = true
        assertFailsWith<IllegalStateException> { session.finish(5000L) }
        assertEquals(before, session.state.value)
        assertEquals(events, session.events)
        archive.failOnSave = false
        session.finish(6000L)
        assertEquals(6000L, archive.lastFinishedAt)
        assertEquals(session.events, archive.loadEvents(session.id))
    }

    @Test
    fun `cancelling a finish before the write preserves the saved game`() = runTest {
        val (session, archive) = session()
        session.commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, 0, SeatNo(2))))
        val cancelled = object : GameArchive by archive {
            override suspend fun save(id: String, game: Game, finishedAt: Long?) {
                throw CancellationException("cancelled before write")
            }
        }
        val resumed = assertNotNull(GameSession.restore(session.id, cancelled))
        assertFailsWith<CancellationException> { resumed.finish(5000L) }
        assertEquals(session.events, resumed.events)
        assertEquals(session.state.value, resumed.state.value)
    }

    @Test
    fun `restoring a winning vote retries only the unfinished archive close`() = runTest {
        val (session, archive) = session()
        session.commitNight(emptyList())
        session.commitVote(listOf(VoteRound(emptyList(), mapOf(SeatNo(1) to 2))))
        archive.failOnSave = true
        assertFailsWith<IllegalStateException> { session.finish(5000L) }

        val resumed = assertNotNull(GameSession.restore(session.id, archive))
        assertTrue(resumed.state.value.phase is Phase.Night)
        archive.failOnSave = false
        assertFailsWith<IllegalStateException> { resumed.commitNight(emptyList()) }
        assertTrue(resumed.finishIfDecided(6000L))
        val reopened = assertNotNull(GameSession.restore(session.id, archive))
        assertTrue(reopened.finishIfDecided(7000L))
        assertEquals(6000L, archive.lastFinishedAt)
        assertEquals(1, reopened.events.count { it is GameEvent.VoteResolved })
        assertEquals(1, reopened.events.count { it is GameEvent.GameFinished })
        assertEquals(Phase.Finished, reopened.state.value.phase)
    }

    @Test
    fun `restoring a playable day or night does not write a finish`() = runTest {
        val (session, archive) = session()
        session.commitNight(emptyList())
        val day = assertNotNull(GameSession.restore(session.id, archive))
        assertFalse(day.finishIfDecided(5000L))
        day.endDay()
        val night = assertNotNull(GameSession.restore(session.id, archive))
        val saves = archive.saves
        assertFalse(night.finishIfDecided(6000L))
        assertEquals(saves, archive.saves)
        assertEquals(null, archive.lastFinishedAt)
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

    /**
     * Правка роли сегодня не меняет партию, сыгранную вчера.
     *
     * `TableSet` несёт роли партии целиком, и восстановленная сессия читает каталог
     * оттуда, а не из библиотеки ведущего. Теперь, когда встроенную роль можно
     * перекрыть, это перестало быть теорией: ведущий правит «Шерифа» — и старая
     * партия обязана остаться той же, какой её сыграли.
     */
    @Test
    fun `editing a role today does not rewrite yesterday's game`() = runTest {
        val roles = FakeCustomRoleRepository()
        val yesterday = roles.catalog(RoleCatalog.builtIn())
        val archive = FakeArchive()
        val roster = mapOf(BuiltInRoles.SHERIFF to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 1)
        val game = Game(yesterday)
        game.start(
            TableConfig(roster),
            (1..3).map { Seat(SeatNo(it), "И$it") },
            roster.keys.map { yesterday.role(it) },
        )
        game.assignRoles(
            mapOf(
                SeatNo(1) to BuiltInRoles.SHERIFF,
                SeatNo(2) to BuiltInRoles.MAFIA,
                SeatNo(3) to BuiltInRoles.CIVILIAN,
            )
        )
        archive.create("g-yesterday", startedAt = 0L)
        GameSession("g-yesterday", game, yesterday, archive)
            .commitNight(listOf(NightAction(SeatNo(2), BuiltInRoles.MAFIA, 0, SeatNo(3))))

        // Сегодня ведущий переделал встроенного шерифа: другое имя, другая фракция,
        // вместо проверки — выстрел.
        val sheriff = yesterday.role(BuiltInRoles.SHERIFF)
        roles.save(
            sheriff.copy(
                name = "Комиссар",
                faction = Faction.BLACK,
                abilities = yesterday.role(BuiltInRoles.GUNMAN).abilities,
            )
        )
        assertEquals("Комиссар", roles.catalog(RoleCatalog.builtIn()).role(BuiltInRoles.SHERIFF).name, "в библиотеке роль правда изменилась")

        val restored = assertNotNull(GameSession.restore("g-yesterday", archive))

        assertEquals(sheriff, restored.catalog.role(BuiltInRoles.SHERIFF), "архив читается как записан")
        val seatOne = assertNotNull(restored.state.value.player(SeatNo(1)).roleId)
        assertEquals(
            Faction.RED,
            restored.catalog.role(seatOne).faction,
            "первое место как играло за красных, так и играет: сегодняшняя правка туда не дотягивается",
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
