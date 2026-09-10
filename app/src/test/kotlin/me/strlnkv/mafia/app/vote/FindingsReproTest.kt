package me.strlnkv.mafia.app.vote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.FoulReason
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Regression coverage for two findings from the confirming tester's review of `067e93d`: F1, the
 * skip answer handed to the sheet, and F2, the vote's input mode surviving a controller rebuild.
 * Both were red before the fix; they stay here as permanent checks against a repeat.
 */
class FindingsReproTest {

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

    private suspend fun session(skipVoteOnMajority: Boolean = false): GameSession {
        val archive = FakeArchive()
        val game = Game(catalog)
        game.start(
            TableConfig(roster, skipVoteOnMajority = skipVoteOnMajority, firstNightIsIntro = true),
            (1..7).map { Seat(SeatNo(it), "P$it") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles((1..7).associate { SeatNo(it) to if (it <= 2) BuiltInRoles.MAFIA else BuiltInRoles.CIVILIAN })
        archive.create("g1", startedAt = 0L)
        return GameSession("g1", game, catalog, archive).also { it.commitNight(emptyList()) }
    }

    /**
     * F1. `MafiaApp.kt`'s `onPutSkipToCity` handler used to read a `carried` flag right after
     * `move` returned, and `move` only launches its block: `rememberCoroutineScope` runs on
     * `AndroidUiDispatcher`, whose `dispatch` posts to a `Handler` and a `Choreographer` and
     * which does not override `isDispatchNeeded`, so the block had not run when `carried` was
     * read. `StandardTestDispatcher` queues the same way, which is what lets this test reproduce
     * the bug without Android on the classpath. The fix reads `VoteUiState.lastSkipAttempt`,
     * published by the model once the queued call actually runs, instead of a value handed back
     * synchronously — see `VoteController.SkipAttempt`'s KDoc.
     */
    @Test
    fun `F1 the skip answer handed to the sheet is the answer the model gave`() = runTest {
        val vm = VoteViewModel(session(skipVoteOnMajority = true), words)
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        var busy = false
        // MafiaApp.move, in shape: gate, launch, release.
        fun move(block: suspend () -> Unit) {
            if (busy) return
            busy = true
            scope.launch {
                try { block() } finally { busy = false }
            }
        }
        // MafiaApp.kt's onPutSkipToCity handler, current shape: `move` only queues the call,
        // and the answer comes from state the model publishes, not from this call's return.
        val onPutSkipToCity = { voters: Set<SeatNo> -> move { vm.putSkipToTheCity(voters) } }

        onPutSkipToCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(4)))
        advanceUntilIdle()

        assertTrue(vm.ui.outcome is VoteOutcome.Skipped, "precondition: four of seven did not carry the skip")
        val answer = vm.ui.lastSkipAttempt?.carried
        assertEquals(true, answer, "ui.lastSkipAttempt must say the skip carried once the queued call has run")
    }

    /**
     * F2. A foul that removes a seat in the first round of a vote counted by hand rebuilds the
     * controller, which starts by name. `MafiaApp.kt:964` re-applies the host's mode only when
     * the setting or `vm.ui.round` changes, and neither does, so the round silently turns into a
     * round by name.
     */
    @Test
    fun `F2 a foul that removes a seat during a vote counted by hand keeps the count mode`() = runTest {
        val s = session()
        val vm = VoteViewModel(s, words)
        vm.setByCount(true)
        vm.setVotes(SeatNo(7), 2)
        val round = vm.ui.round

        assertTrue(s.giveFoul(SeatNo(3), FoulReason.ABUSE), "precondition: the foul did not remove the seat")
        assertTrue(vm.syncToGame(), "precondition: the removal did not rebuild the vote")

        assertEquals(round, vm.ui.round, "precondition: the round changed, so MafiaApp's mode effect would run again")
        assertTrue(vm.ui.byCount, "the host counts by hand; after the rebuild the round takes names, and nothing sets the mode back")
    }
}
