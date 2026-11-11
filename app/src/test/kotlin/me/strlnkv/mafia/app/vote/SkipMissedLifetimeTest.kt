package me.strlnkv.mafia.app.vote

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.KotlinCode
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Regression coverage found while fixing the double-tap crash (cd3fc1d..292bac1), predating it:
 * `VoteScreen`'s "not enough hands" line (`skipMissed`) used to be reset only where the ask-skip
 * sheet reopens (`onAskSkip`), never where the attempt it names disappears. A cancel rebuilds the
 * `VoteController` from scratch (`VoteViewModel.cancel`), and a fresh controller starts with
 * `lastSkipAttempt == null`; the effect that fills `skipMissed` is keyed on that value and does
 * relaunch on a cancel, but its body only ever wrote `skipMissed` when the new attempt was non-null
 * and missed — never when it went back to `null`. The stale line then hung over the round the
 * cancel returned to.
 *
 * No JVM test composes the screen (`:app` has no Compose bench), so this is held in the source, the
 * same shape [SkipAnswerAndCountModeTest] and [ResidualSkipReproTest] use for the half of the fix that is not
 * the model's.
 */
class SkipMissedLifetimeTest {

    /**
     * The fill that raises the "not enough" line (`skipMissed = attempt.votes`, guarded on
     * `attempt != null && !attempt.carried`) must sit beside an `else` that clears the same state
     * when the guard is false — which covers both an attempt that carried and no attempt at all,
     * the case a cancel produces. Anchored on the guarded fill itself and not on a bare
     * `skipMissed = null` anywhere in the file: a stray reset elsewhere would not tie the line's
     * lifetime to the attempt's.
     */
    @Test
    fun `the not-enough line is cleared in the same branch that fills it, not only where the sheet reopens`() {
        val file = AppSourceTree.file("${AppSourceTree.PACKAGE}/vote/VoteScreen.kt")
        val code = if (file.isFile) KotlinCode.mask(file.readText()) else ""
        assertTrue(
            Regex("""\bfun\s+VoteScreen\s*\(""").containsMatchIn(code),
            "${file.path} read empty or without `fun VoteScreen(` — the check looks at nothing",
        )

        val effects = KotlinCode.blocks(code, Regex("""\bLaunchedEffect\s*\(\s*ui\s*\.\s*lastSkipAttempt\s*\)\s*\{"""))
        assertTrue(effects.isNotEmpty(), "VoteScreen.kt has no `LaunchedEffect(ui.lastSkipAttempt)` — the check looks at nothing")

        effects.forEach { effect ->
            val body = code.substring(effect.first, effect.last + 1)
            val fill = Regex(
                """\bif\s*\(\s*attempt\s*!=\s*null\s*&&\s*!\s*attempt\.carried\s*\)\s*\{?\s*skipMissed\s*=(?!=)\s*attempt\.votes\b""",
            ).find(body)
                ?: fail(
                    "VoteScreen.kt: LaunchedEffect(ui.lastSkipAttempt) at line ${KotlinCode.lineOf(code, effect.first)} " +
                        "no longer fills skipMissed from a missed attempt — the check looks at nothing",
                )
            val after = body.substring(fill.range.last + 1)
            assertTrue(
                Regex("""^\s*\}?\s*else\s*\{?\s*skipMissed\s*=(?!=)\s*null\b""").containsMatchIn(after),
                "VoteScreen.kt:${KotlinCode.lineOf(code, effect.first + fill.range.last)}: the fill that raises the " +
                    "'not enough' line has no `else skipMissed = null` beside it — the line outlives the attempt it " +
                    "names, and a cancel that clears ui.lastSkipAttempt (VoteViewModel.cancel rebuilds the controller " +
                    "with a fresh lastSkipAttempt = null) leaves the stale line standing over the round the cancel " +
                    "returned to",
            )
        }
    }
}
