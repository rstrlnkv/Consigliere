package me.strlnkv.mafia.app.vote

import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Regression coverage for the residual left behind by `341242d`, which fixed the double-tap on
 * the skip but left `VoteScreen`'s comment claiming a `SkipAttempt.seq` that was never added.
 *
 * `VoteScreen` learns a missed skip only from `LaunchedEffect(ui.lastSkipAttempt)`
 * (`VoteScreen.kt`), and reopening the ask-skip sheet clears the line (`onAskSkip`). Before the
 * fix, a second miss with the same head count published a `SkipAttempt` equal to the first — the
 * effect's key did not change, and `mutableStateOf`'s structural policy did not even recompose the
 * screen — so the host raised other hands, tapped "Done", and the screen said nothing at all.
 *
 * The fix carries the identity of the *ask* — which opening of the sheet a call belongs to — as
 * `SkipAttempt.ask`, supplied by the caller (`VoteScreen`'s `skipAsk`) rather than counted inside
 * [VoteController]: see the KDoc on [SkipAttempt] and [VoteController.putSkipToTheCity]. Every
 * direct call below that does not name an `ask` leaves it at its default, so two calls with the
 * same default still answer as one repeated tap must — the same rule every other repeated tap in
 * [VoteController] holds, held here by construction rather than restated.
 */
class ResidualSkipReproTest {

    private val catalog = RoleCatalog.builtIn()
    private fun w(key: String) = AppSourceTree.russianString(key)
    private val words = VoteViewModelWords(
        dayOnly = w("vote_view_model_day_only"),
        alreadyCommitted = w("vote_view_model_already_committed"),
        notDecided = w("vote_view_model_not_decided"),
        controller = VoteControllerWords(
            w("vote_error_closed"), w("vote_error_input_locked"), w("vote_error_not_countable"),
            w("vote_error_voter_not_alive"), w("vote_error_voter_already_cast"), w("vote_error_not_standing"),
            w("vote_error_round_by_name"), w("vote_error_negative_hands"), w("vote_error_hands_exceed_alive"),
            w("vote_error_already_finished"), w("vote_error_awaiting_raise_all"), w("vote_error_raise_all_not_asked"),
            w("vote_error_skip_not_offered"), w("vote_error_skip_strangers"),
        ),
    )
    private val roster = mapOf(BuiltInRoles.MAFIA to 2, BuiltInRoles.CIVILIAN to 5)

    private suspend fun session(): GameSession {
        val archive = FakeArchive()
        val game = Game(catalog)
        game.start(
            TableConfig(roster, skipVoteOnMajority = true, firstNightIsIntro = true),
            (1..7).map { Seat(SeatNo(it), "P$it") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles((1..7).associate { SeatNo(it) to if (it <= 2) BuiltInRoles.MAFIA else BuiltInRoles.CIVILIAN })
        archive.create("g1", startedAt = 0L)
        return GameSession("g1", game, catalog, archive).also { it.commitNight(emptyList()) }
    }

    /**
     * Two attempts from two different openings of the ask-skip sheet — `ask = 1` and `ask = 2`,
     * as `VoteScreen`'s `skipAsk` would stamp them — with the same three heads short both times.
     * Without `ask` the second `ui = snapshot()` would write a `SkipAttempt` equal to the one
     * already held, and `mutableStateOf`'s structural policy would record no write at all: the
     * screen would not even be recomposed, and nothing in `VoteScreen` could learn of the second
     * attempt.
     */
    @Test
    fun `a second miss with the same head count reaches the screen`() = runTest {
        val vm = VoteViewModel(session(), words)
        val applied = mutableListOf<Set<Any>>()
        val handle = Snapshot.registerApplyObserver { changed, _ -> applied += changed }
        try {
            vm.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3)), ask = 1)
            Snapshot.sendApplyNotifications()
            val first = vm.ui.lastSkipAttempt
            assertEquals(false, first?.carried, "precondition: three of seven carried the skip — the probe looks at nothing")
            assertTrue(applied.flatten().isNotEmpty(), "precondition: the first miss wrote no state either — the probe is blind")
            applied.clear()

            // The host reopens the sheet (VoteScreen.kt's onAskSkip clears skipMissed and moves
            // skipAsk to 2) and raises three other hands.
            vm.putSkipToTheCity(setOf(SeatNo(5), SeatNo(6), SeatNo(7)), ask = 2)
            Snapshot.sendApplyNotifications()

            assertTrue(
                applied.flatten().isNotEmpty(),
                "the second miss wrote no state at all (${vm.ui.lastSkipAttempt} both times): the vote screen is not even " +
                    "recomposed, skipMissed stays null, and the host sees no 'not enough' line",
            )
            assertNotEquals(first, vm.ui.lastSkipAttempt, "the second miss published the same SkipAttempt as the first")
        } finally {
            handle.dispose()
        }
    }

    /**
     * A hand raised between the two misses, from an ordinary vote cast in the round while the
     * ask-skip sheet is closed — the screen does recompose, since the tally moved, but that alone
     * was never what the fix relies on: `ask` still has to move from 1 to 2 for the second miss to
     * publish a different `SkipAttempt`, the incidental recomposition notwithstanding.
     */
    @Test
    fun `a second miss after a ballot changes the effect's key`() = runTest {
        val vm = VoteViewModel(session(), words)
        vm.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3)), ask = 1)
        val first = vm.ui.lastSkipAttempt
        assertEquals(false, first?.carried, "precondition: three of seven carried the skip — the probe looks at nothing")
        vm.setVoters(SeatNo(7), setOf(SeatNo(4)))

        vm.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3)), ask = 2)

        assertNotEquals(
            first, vm.ui.lastSkipAttempt,
            "the second miss published the same SkipAttempt as the first: the effect keyed on it does not relaunch, " +
                "and the 'not enough' line cleared by reopening the sheet never comes back",
        )
    }
}
