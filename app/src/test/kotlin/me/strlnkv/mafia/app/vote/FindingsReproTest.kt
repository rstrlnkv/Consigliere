package me.strlnkv.mafia.app.vote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.app.KotlinCode
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.FoulReason
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Regression coverage for two findings from the confirming tester's review of `067e93d`: F1, the
 * skip answer handed to the sheet, and F2, the vote's input mode surviving a controller rebuild.
 * Both were red before the fix; they stay here as permanent checks against a repeat.
 *
 * F1 has two halves and a check for each: the model publishes its answer once the queued call has
 * run, and the sheet takes its "not enough" line from that publication and from nothing else.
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

    /** Seven seats: two mafia, the rest civilians, and a mayor at [mayorAt] if one is asked for. */
    private suspend fun session(skipVoteOnMajority: Boolean = false, mayorAt: Int? = null): GameSession {
        val roles = (1..7).associate { seat ->
            SeatNo(seat) to when (seat) {
                1, 2 -> BuiltInRoles.MAFIA
                mayorAt -> BuiltInRoles.MAYOR
                else -> BuiltInRoles.CIVILIAN
            }
        }
        val roster = roles.values.groupingBy { it }.eachCount()
        val archive = FakeArchive()
        val game = Game(catalog)
        game.start(
            TableConfig(roster, skipVoteOnMajority = skipVoteOnMajority, firstNightIsIntro = true),
            (1..7).map { Seat(SeatNo(it), "P$it") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(roles)
        archive.create("g1", startedAt = 0L)
        return GameSession("g1", game, catalog, archive).also { it.commitNight(emptyList()) }
    }

    /**
     * F1, the model's half. `MafiaApp.kt`'s `onPutSkipToCity` handler used to read a `carried`
     * flag right after `move` returned, and `move` only launches its block: `rememberCoroutineScope`
     * runs on `AndroidUiDispatcher`, whose `dispatch` posts to a `Handler` and a `Choreographer`
     * and which does not override `isDispatchNeeded`, so the block had not run when `carried` was
     * read. `StandardTestDispatcher` queues the same way. What this check holds is that the model
     * publishes the answer in `VoteUiState.lastSkipAttempt` once the queued call has run. It reads
     * the model and not the screen, so it stays green with `VoteScreen` back on the synchronous read;
     * the sheet's half is the next check.
     */
    @Test
    fun `F1 the model publishes the skip's answer once the queued call has run`() = runTest {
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
        val onPutSkipToCity = { voters: Set<SeatNo> -> move { vm.putSkipToTheCity(voters) } }

        onPutSkipToCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(4)))
        assertEquals(null, vm.ui.lastSkipAttempt, "precondition: the call ran before `move` returned — the probe does not queue")
        advanceUntilIdle()

        assertTrue(vm.ui.outcome is VoteOutcome.Skipped, "precondition: four of seven did not carry the skip")
        assertEquals(true, vm.ui.lastSkipAttempt?.carried, "ui.lastSkipAttempt must say the skip carried once the queued call has run")
    }

    /**
     * F1, the sheet's half, which is what the confirming tester's repro asserted: the sheet is told
     * the answer the model gave. `onPutSkipToCity` goes through `move`, which only queues the call,
     * so nothing it could hand back has been answered yet. The "not enough" line (`skipMissed`)
     * therefore has one lawful source: `ui.lastSkipAttempt`, read in an effect keyed on it, and
     * filled only when that attempt did not carry. With `VoteScreen` back on the old synchronous
     * read, `if (!onPutSkipToCity(voters)) skipMissed = voters.size`, the whole `:app` suite stayed
     * green before this check. No JVM test composes the screen, so this half is held in the text.
     */
    @Test
    fun `F1 the sheet's not-enough line is filled only from the answer the model published`() {
        val file = AppSourceTree.file("${AppSourceTree.PACKAGE}/vote/VoteScreen.kt")
        val code = if (file.isFile) KotlinCode.mask(file.readText()) else ""
        assertTrue(
            Regex("""\bfun\s+VoteScreen\s*\(""").containsMatchIn(code),
            "${file.path} read empty or without `fun VoteScreen(` — the check looks at nothing",
        )

        val effects = KotlinCode.blocks(code, Regex("""\bLaunchedEffect\s*\(\s*ui\s*\.\s*lastSkipAttempt\s*\)\s*\{"""))
        val fills = Regex("""(?<![\w.])skipMissed\s*=(?!=)\s*([^\n]*)""").findAll(code)
            .filter { isStatement(code, it.range.first) && it.groupValues[1].trim() != "null" }
            .toList()
        assertTrue(fills.isNotEmpty(), "no statement in VoteScreen.kt fills `skipMissed` — the check looks at nothing")

        fills.forEach { fill ->
            val line = KotlinCode.lineOf(code, fill.range.first)
            val value = fill.groupValues[1].trim()
            val effect = effects.firstOrNull { fill.range.first in it }
                ?: fail(
                    "VoteScreen.kt:$line fills `skipMissed = $value` outside `LaunchedEffect(ui.lastSkipAttempt)`: the line " +
                        "then says what the sheet counted, or what a call `move` had only queued answered, and not what the model answered",
                )
            val body = code.substring(effect.first, effect.last + 1)
            val published = Regex("""\bval\s+(\w+)\s*=\s*ui\s*\.\s*lastSkipAttempt\b""").findAll(body).map { it.groupValues[1] }.toSet()
            val root = Regex("""^(\w+)""").find(value)?.groupValues?.get(1)
            assertTrue(
                root in published || Regex("""^ui\s*\.\s*lastSkipAttempt\b""").containsMatchIn(value),
                "VoteScreen.kt:$line fills `skipMissed = $value`, which is not read from `ui.lastSkipAttempt`: the line counts something other than the model's answer",
            )
            val attempt = if (root in published) """\b$root""" else """\bui\s*\.\s*lastSkipAttempt"""
            assertTrue(
                Regex("""$attempt\s*\??\.\s*carried\b""").containsMatchIn(body),
                "VoteScreen.kt:$line fills the not-enough line without reading whether the skip carried: a skip the model " +
                    "carried leaves the line behind for the round a cancel reopens",
            )
        }

        val handed = Regex("""\bonPutSkipToCity\s*:\s*\([^)]*\)\s*->\s*(\w+)""").find(code)
            ?: fail("VoteScreen.kt declares no `onPutSkipToCity: (…) -> …` parameter — the check looks at nothing")
        assertEquals(
            "Unit", handed.groupValues[1],
            "onPutSkipToCity hands back a ${handed.groupValues[1]} (VoteScreen.kt:${KotlinCode.lineOf(code, handed.range.first)}): " +
                "`move` only queues the call, so whatever the sheet reads from it was read before the model answered",
        )
    }

    /** An assignment statement, as opposed to a named argument: the nearest open bracket before it is a brace. */
    private fun isStatement(code: String, at: Int): Boolean {
        var depth = 0
        for (k in at - 1 downTo 0) {
            when (code[k]) {
                ')', ']', '}' -> depth++
                '(', '[' -> if (depth == 0) return false else depth--
                '{' -> if (depth == 0) return true else depth--
            }
        }
        return true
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

    /** F2's neighbour: the removal taken back is a second rebuild, onto round one again. */
    @Test
    fun `F2 taking the removal back keeps the count mode as well`() = runTest {
        val s = session()
        val vm = VoteViewModel(s, words)
        vm.setByCount(true)
        vm.setVotes(SeatNo(7), 2)
        assertTrue(s.giveFoul(SeatNo(3), FoulReason.ABUSE), "precondition: the foul did not remove the seat")
        assertTrue(vm.syncToGame(), "precondition: the removal did not rebuild the vote")

        s.undo()
        assertTrue(s.state.value.player(SeatNo(3)).alive, "precondition: the undo did not bring the seat back")
        assertTrue(vm.syncToGame(), "precondition: the seat's return did not rebuild the vote")

        assertEquals(1, vm.ui.round, "precondition: the round changed, so MafiaApp's mode effect would run again")
        assertTrue(vm.ui.byCount, "the removal was taken back and the round came back by name while the host counts by hand")
    }

    /**
     * F2's other door: `cancel()` rebuilds the controller too, after a skip that carried in round
     * one — both before it was recorded (the outcome's own "cancel") and after (taken back from the
     * night). Round one stays round one, so `MafiaApp`'s mode effect is not keyed to run again.
     */
    @Test
    fun `F2 taking back a skip that carried in round one keeps the count mode`() = runTest {
        for (recorded in listOf(false, true)) {
            val s = session(skipVoteOnMajority = true)
            val vm = VoteViewModel(s, words)
            vm.setByCount(true)
            vm.setVotes(SeatNo(7), 2)
            assertTrue(vm.putSkipToTheCity((1..4).map(::SeatNo).toSet()), "precondition: four of seven did not carry the skip")
            if (recorded) vm.commit()

            vm.cancel()

            val how = if (recorded) "after it was recorded" else "before it was recorded"
            assertEquals(Phase.Day(1), s.state.value.phase, "precondition: the skip taken back $how did not return the day")
            assertFalse(vm.ui.finished, "precondition: the skip taken back $how left the vote decided")
            assertEquals(1, vm.ui.round, "precondition: the round changed, so MafiaApp's mode effect would run again")
            assertTrue(vm.ui.byCount, "a skip taken back $how reopened the round by name while the host counts by hand")
        }
    }

    /**
     * F2's refusal. A rebuild onto a table that can no longer be counted — the mayor back after
     * his removal is taken back — swallows `setByCount`'s refusal. What it leaves has to be a whole
     * vote by name: no count carried over, the mayor's hand weighing what the table says, a count
     * refused, the host's mode effect a silent no-op, and a vote the facade takes.
     */
    @Test
    fun `F2 a rebuild onto a table that cannot be counted leaves a whole vote by name`() = runTest {
        val s = session(mayorAt = 7)
        val vm = VoteViewModel(s, words)
        assertFalse(vm.countableTable, "precondition: the mayor's table can be counted — the probe looks at nothing")
        assertTrue(s.giveFoul(SeatNo(7), FoulReason.ABUSE), "precondition: the foul did not remove the mayor")
        assertTrue(vm.syncToGame(), "precondition: the mayor's removal did not rebuild the vote")
        vm.setByCount(true) // what MafiaApp's mode effect does once the round it is keyed on changes
        vm.setVotes(SeatNo(6), 2)
        assertTrue(vm.ui.byCount, "precondition: without the mayor the round did not take counts")

        s.undo()
        assertTrue(s.state.value.player(SeatNo(7)).alive, "precondition: the undo did not bring the mayor back")
        assertTrue(vm.syncToGame(), "precondition: the mayor's return did not rebuild the vote")

        assertFalse(vm.ui.byCount, "the table with the mayor back took counts, and his second vote is lost")
        assertEquals(emptyMap(), vm.ui.tally, "the rebuilt round kept counts from the table before it")
        assertFailsWith<IllegalStateException>("the round by name took a count") { vm.setVotes(SeatNo(6), 2) }
        vm.setByCount(true)
        assertFalse(vm.ui.byCount, "the host's mode effect switched a table with a mayor to counting")

        vm.setVoters(SeatNo(6), setOf(SeatNo(7), SeatNo(1)))
        assertEquals(
            vm.ui.weights.getValue(SeatNo(7)) + vm.ui.weights.getValue(SeatNo(1)), vm.ui.tally[SeatNo(6)],
            "the mayor's hand did not weigh what the table says in the rebuilt round",
        )
        vm.finishRound()
        assertTrue(vm.ui.finished, "precondition: one candidate with every hand did not decide the day")
        vm.commit()
        assertTrue(vm.committed, "the facade did not take the vote the rebuild left")
    }
}
