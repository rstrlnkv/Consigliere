package me.strlnkv.mafia.app.vote

import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.app.KotlinCode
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
import kotlin.test.fail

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

    /**
     * The screen's half of the fix, which the two checks above cannot see: they name `ask` by
     * hand, so they stay green whatever `VoteScreen` and `MafiaApp` actually send. With
     * `onAskSkip`'s increment removed, the sheet's confirm sending a constant, and `MafiaApp`
     * dropping `ask` on its way to `VoteViewModel.putSkipToTheCity` - all three at once - the whole
     * `:app` suite stayed green before this check. No JVM test composes the screen, so this half is
     * held in the text:
     * - every statement that opens the ask-skip sheet (`asking = true`) advances one counter in
     *   the same block, and nothing else writes that counter but an increment;
     * - the counter lives in a `remember` with no key: `SkipAttempt` outlives a round inside one
     *   `VoteController`, and a counter a key restarts would stamp an `ask` already published;
     * - every call of `onPutSkipToCity` hands that counter on as its second argument;
     * - `MafiaApp`'s handler hands the `ask` it receives to `putSkipToTheCity`, not the default.
     */
    @Test
    fun `every opening of the skip sheet stamps a fresh ask, and that ask reaches the model`() {
        val screenFile = AppSourceTree.file("${AppSourceTree.PACKAGE}/vote/VoteScreen.kt")
        val screen = if (screenFile.isFile) KotlinCode.mask(screenFile.readText()) else ""
        assertTrue(
            Regex("""\bfun\s+VoteScreen\s*\(""").containsMatchIn(screen),
            "${screenFile.path} read empty or without `fun VoteScreen(` - the check looks at nothing",
        )

        val opens = Regex("""(?<![\w.])asking\s*=(?!=)\s*true\b""").findAll(screen).toList()
        assertTrue(opens.isNotEmpty(), "no statement in VoteScreen.kt opens the ask-skip sheet (`asking = true`) - the check looks at nothing")
        val counters = opens.map { open ->
            val line = KotlinCode.lineOf(screen, open.range.first)
            val block = enclosingBlock(screen, open.range.first)
                ?: fail("VoteScreen.kt:$line opens the ask-skip sheet outside any block - the check cannot tell what goes with the opening")
            val bumped = increments(screen.substring(block.first, block.last + 1))
            assertEquals(
                1, bumped.size,
                "VoteScreen.kt:$line opens the ask-skip sheet and advances " +
                    (if (bumped.isEmpty()) "no counter" else "several counters $bumped") + " in the same block: a reopened " +
                    "sheet then stamps the ask of the last opening, and a second miss with the same heads publishes a " +
                    "SkipAttempt equal to the first, so the 'not enough' line never comes back",
            )
            bumped.single()
        }.toSet()
        assertEquals(1, counters.size, "the openings of the ask-skip sheet advance different counters $counters, so at most one of them is the one sent")
        val counter = counters.single()

        val declared = Regex("""\bvar\s+$counter\s+by\s+remember\w*\s*(\([^)]*\))?\s*\{""").find(screen)
            ?: fail("VoteScreen.kt declares no `var $counter by remember { … }`: the counter the openings advance is not the screen's own state")
        assertTrue(
            declared.groupValues[1].removeSurrounding("(", ")").isBlank(),
            "VoteScreen.kt:${KotlinCode.lineOf(screen, declared.range.first)} keys the remember holding `$counter` " +
                "${declared.groupValues[1]}: a key change restarts it at its start value while the model's SkipAttempt " +
                "stays, so the next opening stamps an ask that is already published",
        )
        val incrementsAt = incrementRanges(screen)
        Regex("""(?<![\w.])$counter\s*(?:=(?!=)|-=|\*=|/=|--)""").findAll(screen)
            .filter { write -> incrementsAt.none { write.range.first in it } }
            .forEach { write ->
                fail(
                    "VoteScreen.kt:${KotlinCode.lineOf(screen, write.range.first)} writes `$counter` other than by an " +
                        "increment: a counter moved back can stamp an ask the model has already published",
                )
            }

        val calls = Regex("""(?<![\w.])onPutSkipToCity\s*\(""").findAll(screen).toList()
        assertTrue(calls.isNotEmpty(), "VoteScreen.kt never calls `onPutSkipToCity(` - the check looks at nothing")
        calls.forEach { call ->
            val open = call.range.last
            val args = KotlinCode.splitTopLevel(screen.substring(open + 1, KotlinCode.closing(screen, open))).map { it.trim() }
            assertTrue(
                args.size == 2 && Regex("""(?:\w+\s*=\s*)?$counter""").matches(args[1]),
                "VoteScreen.kt:${KotlinCode.lineOf(screen, call.range.first)} calls onPutSkipToCity(${args.joinToString()}): " +
                    "the second argument is not `$counter`, so every opening of the sheet reaches the model as the same ask",
            )
        }

        val appFile = AppSourceTree.file("${AppSourceTree.PACKAGE}/MafiaApp.kt")
        val app = if (appFile.isFile) KotlinCode.mask(appFile.readText()) else ""
        val handlers = Regex("""\bonPutSkipToCity\s*=\s*\{""").findAll(app).toList()
        assertTrue(handlers.isNotEmpty(), "${appFile.path} read empty or passes no `onPutSkipToCity = { … }` - the check looks at nothing")
        handlers.forEach { handler ->
            val line = KotlinCode.lineOf(app, handler.range.first)
            val open = handler.range.last
            val body = app.substring(open + 1, KotlinCode.closing(app, open))
            val params = Regex("""^\s*(\w+)\s*,\s*(\w+)\s*->""").find(body)
                ?: fail("MafiaApp.kt:$line: onPutSkipToCity takes no `voters, ask ->` pair, so the opening the screen names is dropped before the model")
            val ask = params.groupValues[2]
            val put = Regex("""\bputSkipToTheCity\s*\(""").find(body)
                ?: fail("MafiaApp.kt:$line: onPutSkipToCity never calls putSkipToTheCity - the check looks at nothing")
            val args = KotlinCode.splitTopLevel(body.substring(put.range.last + 1, KotlinCode.closing(body, put.range.last))).map { it.trim() }
            assertTrue(
                args.size == 2 && Regex("""(?:ask\s*=\s*)?$ask""").matches(args[1]),
                "MafiaApp.kt:$line calls putSkipToTheCity(${args.joinToString()}): the `$ask` the screen stamped does not reach " +
                    "the model, which answers every opening with the default, and a second miss with the same heads publishes nothing",
            )
        }
    }

    /** The names [code] increments: `x++`, `++x`, `x += 1` or `x = x + 1`. */
    private fun increments(code: String): Set<String> =
        incrementForms.flatMap { form -> form.findAll(code).map { it.groupValues[1] }.toList() }.toSet()

    /** Where [code] increments anything, in the same four forms as [increments]. */
    private fun incrementRanges(code: String): List<IntRange> =
        incrementForms.flatMap { form -> form.findAll(code).map { it.range }.toList() }

    // Each form stays on one line, and the prefix form cannot start inside a postfix `x++`:
    // otherwise `skipAsk++` followed by `asking = true` on the next line would read as `++asking`.
    private val incrementForms = listOf(
        Regex("""(?<![\w.])(\w+)[ \t]*(?:\+\+|\+=[ \t]*1\b)"""),
        Regex("""(?<![\w+])\+\+[ \t]*(\w+)\b"""),
        Regex("""(?<![\w.])(\w+)[ \t]*=[ \t]*\1[ \t]*\+[ \t]*1\b"""),
    )

    /** The `{ … }` block directly enclosing [at] in masked code, or `null`. */
    private fun enclosingBlock(code: String, at: Int): IntRange? {
        var depth = 0
        for (k in at - 1 downTo 0) {
            when (code[k]) {
                '}' -> depth++
                '{' -> if (depth == 0) return KotlinCode.closing(code, k).takeIf { it > 0 }?.let { k..it } else depth--
            }
        }
        return null
    }
}
