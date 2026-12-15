package me.strlnkv.mafia.app.stats

import me.strlnkv.mafia.app.REFUSAL_REASON_UNKNOWN
import kotlinx.coroutines.CancellationException
import me.strlnkv.mafia.data.GameArchive
import kotlin.test.assertFailsWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.club.FakePlayerRepository
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Что из архива вообще попадает в счёт. Сами числа проверяет `StatsTallyTest` — здесь
 * проверяются три отказа, каждый из которых легко сделать неверно:
 *
 * - у гостя нет клубного идентификатора, и приписать его партии некому;
 * - у незакрытой партии нет победителя, и засчитать её хоть чем-нибудь — выдумка;
 * - нечитаемая запись обязана быть пропущена и названа, а не уронить экран.
 */
class StatsViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    // Test doubles, not the real words: none of the tests below inspect an error's text, only
    // that the read still completes (StatsViewModel takes both resolved templates from its caller, the same shape
    // ClubViewModelTest's PLAYER_SAVE_FAILED_TEMPLATE already draws).
    private val CLUB_READ_FAILED_TEMPLATE = "club read failed: %1\$s"
    private val ARCHIVE_READ_FAILED_TEMPLATE = "archive read failed: %1\$s"

    private fun viewModel(archive: FakeArchive, players: FakePlayerRepository) =
        StatsViewModel(archive, players, CLUB_READ_FAILED_TEMPLATE, ARCHIVE_READ_FAILED_TEMPLATE, REFUSAL_REASON_UNKNOWN)

    /**
     * Стол на троих: место 1 — мафия, места 2 и 3 — мирные. `playerIds` раздаёт местам
     * клубных игроков; null — гость, каким его записывает рассадка.
     */
    private fun table(vararg playerIds: String?): Game {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            playerIds.mapIndexed { i, id -> Seat(SeatNo(i + 1), "Игрок ${i + 1}", id) },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(
            mapOf(
                SeatNo(1) to BuiltInRoles.MAFIA,
                SeatNo(2) to BuiltInRoles.CIVILIAN,
                SeatNo(3) to BuiltInRoles.CIVILIAN,
            ),
        )
        return game
    }

    /** Мафия уводит место 3 — за столом паритет, и партия закрывается победой чёрных. */
    private fun wonByBlack(vararg playerIds: String?): Game = table(*playerIds).apply {
        commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(3))))
        finish()
    }

    /** Мафию сняли со стола — чёрных не осталось, партия закрывается победой красных. */
    private fun wonByRed(vararg playerIds: String?): Game = table(*playerIds).apply {
        removePlayer(SeatNo(1), RemovalReason.HOST_DECISION)
        finish()
    }

    private suspend fun FakeArchive.put(id: String, at: Long, game: Game, finished: Boolean = true) {
        create(id, at)
        save(id, game, finishedAt = if (finished) at + 1 else null)
    }

    private fun StatsUiState.row(playerId: String) = table.first { it.playerId == playerId }

    @Test
    fun `a cancelled archive refresh does not publish an error`() = runTest {
        val archive = object : GameArchive by FakeArchive() {
            override fun observeAll() = throw CancellationException("screen left")
        }
        val vm = StatsViewModel(archive, FakePlayerRepository(), CLUB_READ_FAILED_TEMPLATE,
            ARCHIVE_READ_FAILED_TEMPLATE, REFUSAL_REASON_UNKNOWN)
        val before = vm.state.value
        assertFailsWith<CancellationException> { vm.refresh() }
        assertEquals(before, vm.state.value)
    }

    @Test
    fun `a failed row read reports an archive error instead of crashing or publishing partial stats`() = runTest {
        val source = FakeArchive()
        source.put("row", 1L, wonByBlack(null, null, null))
        val archive = object : GameArchive by source {
            override suspend fun loadEvents(id: String) = throw java.io.IOException("storage unavailable")
        }
        val vm = StatsViewModel(archive, FakePlayerRepository(), CLUB_READ_FAILED_TEMPLATE,
            ARCHIVE_READ_FAILED_TEMPLATE, REFUSAL_REASON_UNKNOWN)
        vm.refresh()
        assertTrue(vm.state.value.loaded)
        assertTrue(vm.state.value.error.orEmpty().contains("storage unavailable"))
        assertTrue(vm.state.value.table.isEmpty())
    }

    @Test
    fun `an empty archive says so instead of showing an empty screen`() = runTest {
        val players = FakePlayerRepository()
        players.add("Кирилл")

        val vm = viewModel(FakeArchive(), players)
        vm.refresh()

        val state = vm.state.value
        assertTrue(state.loaded, "экран обязан отличать «ещё не читали» от «считать нечего»")
        assertEquals(0, state.counted)
        assertEquals(1, state.table.size, "клуб виден и до первой партии")
        assertEquals(0, state.table.single().games)
    }

    /**
     * Гость в статистику не попадает. Это не потеря, а честность: у места гостя `playerId`
     * пустой, и приложение не знало, кто за ним сидел, — приписать партию некому.
     */
    @Test
    fun `a guest does not reach the statistics`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")
        val lena = players.add("Лена")

        val archive = FakeArchive()
        archive.put("g1", at = 100, game = wonByBlack(kirill.id, null, lena.id))

        val vm = viewModel(archive, players)
        vm.refresh()

        val state = vm.state.value
        assertEquals(1, state.counted)
        assertEquals(setOf(kirill.id, lena.id), state.table.map { it.playerId }.toSet())
        assertEquals(1, state.row(kirill.id).games)
        assertEquals(1, state.row(lena.id).games)
        assertEquals(0, state.row(lena.id).wins, "гость сидел на месте 2, а не Лена")
    }

    /**
     * Партия, сыгранная одними гостями, закрыта и читается — но приписать её некому,
     * и «в счёт» она не идёт. Иначе экран говорил «в счёт: 3 партии из 3» над таблицей,
     * где у каждого по две: три партии в архиве было, третья не дала клубу ничего.
     */
    @Test
    fun `a game played by guests alone counts for nobody`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")

        val archive = FakeArchive()
        archive.put("гостевая", at = 100, game = wonByBlack(null, null, null))
        archive.put("клубная", at = 200, game = wonByRed(kirill.id, null, null))

        val vm = viewModel(archive, players)
        vm.refresh()

        val state = vm.state.value
        assertEquals(2, state.total)
        assertEquals(1, state.counted, "гостевая партия пошла в счёт")
        assertEquals(1, state.guestOnly)
        assertEquals(0, state.unfinished, "гостевая партия закрыта")
        assertEquals(1, state.row(kirill.id).games)
    }

    /**
     * Незакрытая партия не считается ни победой, ни поражением, ни ничьей: победителя
     * у неё нет, и любой из трёх ответов был бы выдуман. У владельца архива таких
     * партий большинство — это основной случай, а не редкий.
     */
    @Test
    fun `an unfinished game is neither a win nor a loss nor a draw`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")

        val archive = FakeArchive()
        archive.put("done", at = 100, game = wonByBlack(kirill.id, null, null))
        archive.put("open", at = 200, game = table(kirill.id, null, null), finished = false)

        val vm = viewModel(archive, players)
        vm.refresh()

        val state = vm.state.value
        assertEquals(2, state.total)
        assertEquals(1, state.counted)
        assertEquals(1, state.unfinished)
        assertEquals(1, state.row(kirill.id).games, "незакрытая партия пошла в счёт партий")
        assertEquals(1, state.row(kirill.id).wins)
        assertEquals(100L, state.row(kirill.id).lastPlayedAt, "последней оказалась незакрытая партия")
    }

    /**
     * Нечитаемая запись пропускается, а не роняет счёт. `readable = false` значит
     * «записана более новой сборкой»: данные целы, читать их этой сборке нечем.
     */
    @Test
    fun `a record written by a newer build is skipped, not fatal`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")

        val archive = FakeArchive()
        archive.put("good", at = 100, game = wonByBlack(kirill.id, null, null))
        archive.put("newer", at = 200, game = wonByBlack(kirill.id, null, null))
        archive.recordedByNewerBuild("newer")

        val vm = viewModel(archive, players)
        vm.refresh()

        val state = vm.state.value
        assertEquals(1, state.counted)
        assertEquals(1, state.unreadable)
        assertEquals(1, state.row(kirill.id).games)
    }

    /** Испорченная запись — тот же случай с другой причиной, и ведёт себя так же. */
    @Test
    fun `a corrupt record is skipped too`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")

        val archive = FakeArchive()
        archive.put("good", at = 100, game = wonByBlack(kirill.id, null, null))
        archive.put("broken", at = 200, game = wonByBlack(kirill.id, null, null))
        archive.corrupt("broken")

        val vm = viewModel(archive, players)
        vm.refresh()

        val state = vm.state.value
        assertEquals(1, state.counted)
        assertEquals(1, state.unreadable)
        assertEquals(1, state.row(kirill.id).games)
    }

    /**
     * Единственная нечитаемая запись не оставляет экран пустым: клуб на месте, счётчик
     * называет причину. За проект это четвёртый случай, когда одна плохая запись могла
     * убить экран.
     */
    @Test
    fun `one bad record does not empty the screen`() = runTest {
        val players = FakePlayerRepository()
        players.add("Кирилл")

        val archive = FakeArchive()
        archive.put("broken", at = 100, game = wonByBlack(null, null, null))
        archive.corrupt("broken")

        val vm = viewModel(archive, players)
        vm.refresh()

        val state = vm.state.value
        assertTrue(state.loaded)
        assertEquals(1, state.total)
        assertEquals(0, state.counted)
        assertEquals(1, state.unreadable)
        assertEquals(1, state.table.size)
    }

    /** Стороны считаются раздельно и через архив, а не только в чистой функции. */
    @Test
    fun `the sides stay apart all the way from the archive`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")

        val archive = FakeArchive()
        // Место 1 — мафия: партия, выигранная чёрными, — его победа.
        archive.put("black", at = 100, game = wonByBlack(kirill.id, null, null))
        // Место 2 — мирный: та же партия для него проигрыш за красных.
        archive.put("red", at = 200, game = wonByBlack(null, kirill.id, null))

        val vm = viewModel(archive, players)
        vm.refresh()

        val row = vm.state.value.row(kirill.id)
        assertEquals(FactionRecord(games = 1, wins = 1), row.black)
        assertEquals(FactionRecord(games = 1, wins = 0), row.red)
        // Обе роли сыграны по разу — порядок решает вторичный ключ, имя, и «Civilian» < «Mafia»
        // по-английски ровно наоборот тому, как «Мафия» < «Мирный» стояли по-русски.
        assertEquals(listOf(RoleTally(BuiltInRoles.CIVILIAN, "Civilian", 1), RoleTally(BuiltInRoles.MAFIA, "Mafia", 1)), row.roles)
    }

    /** Победа красных приходит из события, а не из догадки по фазе. */
    @Test
    fun `a game the reds won is a win for the reds`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")

        val archive = FakeArchive()
        archive.put("g1", at = 100, game = wonByRed(null, kirill.id, null))

        val vm = viewModel(archive, players)
        vm.refresh()

        val row = vm.state.value.row(kirill.id)
        assertEquals(FactionRecord(games = 1, wins = 1), row.red)
    }

    /** «Давно не звали» доезжает до экрана готовым списком, а не собирается в разметке. */
    @Test
    fun `the screen gets the who-to-call list ready made`() = runTest {
        val players = FakePlayerRepository()
        val kirill = players.add("Кирилл")
        val lena = players.add("Лена")
        players.add("Новичок")

        val archive = FakeArchive()
        archive.put("old", at = 100, game = wonByBlack(lena.id, null, null))
        archive.put("new", at = 200, game = wonByBlack(kirill.id, null, null))

        val vm = viewModel(archive, players)
        vm.refresh()

        assertEquals(listOf(lena.id, kirill.id), vm.state.value.notCalled.map { it.playerId })
    }
}
