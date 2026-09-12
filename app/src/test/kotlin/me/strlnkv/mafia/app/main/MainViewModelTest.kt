package me.strlnkv.mafia.app.main

import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Главная забота этого экрана — «продолжить партию»: показать её, только если она
 * действительно читается, и не уронить экран, если архив побит.
 */
class MainViewModelTest {

    // A test double, not the real word: none of the tests below inspect the error's text, only
    // that it is set, so this stays decoupled from whatever values/values-ru actually say
    // (Task 19, Stage 3 — MainViewModel takes the resolved word from its caller).
    private val UNREADABLE = "unreadable"

    // [UNREADABLE]'s companion for the two catch blocks that carry the broken archive's own
    // message (Task 19, Stage 5, part B) — a test double for `unreadableTemplate`, not the real
    // word, for the same reason [UNREADABLE] is not.
    private val UNREADABLE_TEMPLATE = "unreadable: %1\$s"

    // What [UNREADABLE_TEMPLATE] falls back to when the caught exception's own `message` is
    // `null` (Task 19, Stage 5, part B, tester's second round) — a test double, not the real
    // word, for the same reason [UNREADABLE] is not.
    private val REFUSAL_REASON_UNKNOWN = "unknown reason"

    private val catalog = RoleCatalog.builtIn()

    /** Партия на трёх местах, дошедшая до ночи — как в `GameSessionTest`. */
    private fun freshGame(): Game {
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
        return game
    }

    @Test
    fun `an empty archive offers nothing to continue`() = runTest {
        val vm = MainViewModel(FakeArchive(), UNREADABLE, UNREADABLE_TEMPLATE, REFUSAL_REASON_UNKNOWN)
        vm.refresh()

        assertNull(vm.state.value.resumable)
    }

    @Test
    fun `an unfinished game is offered, with when it started and how many played`() = runTest {
        val archive = FakeArchive()
        archive.create("g1", startedAt = 1000L)
        archive.save("g1", freshGame(), finishedAt = null)

        val vm = MainViewModel(archive, UNREADABLE, UNREADABLE_TEMPLATE, REFUSAL_REASON_UNKNOWN)
        vm.refresh()

        val resumable = assertNotNull(vm.state.value.resumable)
        assertEquals(1000L, resumable.startedAt)
        assertEquals(3, resumable.playerCount)
    }

    @Test
    fun `games that are all finished offer nothing to continue`() = runTest {
        val archive = FakeArchive()
        archive.create("g1", startedAt = 1000L)
        archive.save("g1", freshGame(), finishedAt = 2000L)

        val vm = MainViewModel(archive, UNREADABLE, UNREADABLE_TEMPLATE, REFUSAL_REASON_UNKNOWN)
        vm.refresh()

        assertNull(vm.state.value.resumable)
    }

    @Test
    fun `resuming hands back a session with the same state that was recorded`() = runTest {
        val archive = FakeArchive()
        archive.create("g1", startedAt = 1000L)
        val game = freshGame()
        archive.save("g1", game, finishedAt = null)

        val vm = MainViewModel(archive, UNREADABLE, UNREADABLE_TEMPLATE, REFUSAL_REASON_UNKNOWN)
        vm.refresh()
        val session = assertNotNull(vm.resume())

        assertEquals(game.state.phase, session.state.value.phase)
        assertEquals(game.state.players, session.state.value.players)
    }

    @Test
    fun `an unfinished game that cannot be read is not offered, and the screen gets an error instead of a crash`() =
        runTest {
            val archive = FakeArchive()
            archive.create("g1", startedAt = 1000L)
            archive.save("g1", freshGame(), finishedAt = null)
            archive.corrupt("g1")

            val vm = MainViewModel(archive, UNREADABLE, UNREADABLE_TEMPLATE, REFUSAL_REASON_UNKNOWN)
            vm.refresh()

            assertNull(vm.state.value.resumable)
            assertNotNull(vm.state.value.error)
        }
}
