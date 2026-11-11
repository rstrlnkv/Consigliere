package me.strlnkv.mafia.app.club

import kotlin.test.Test
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * A blank player name is refused by the screen before it ever reaches `PlayerRepository`
 * (Task 19, Stage 5, part B): `PlayerDraft.readyToAdd`/`readyToEdit` are correct on their own,
 * but correctness proves nothing about who calls them — "a test on the callee passes with no
 * caller at all"
 * ([[how-the-checking-is-arranged#What makes a check]]). This is the check on the caller: it reads `ClubScreen.kt` itself
 * and requires the confirm button's `enabled` to read `isReady(draft)`, and both card openings
 * to hand `isReady` the draft's own refusal rather than a stand-in that always says yes.
 *
 * Anchored on the call (`isReady(draft)`, `it.readyToAdd`, `it.readyToEdit`), not on a bare
 * name: a substring has superstrings, and a `readyToAdd` sitting anywhere in the file would
 * pass just as easily with the wiring torn out.
 */
class ClubConfirmGuardTest {

    @Test
    fun `the confirm button is disabled while the draft is not ready`() {
        assertTrue(
            CONFIRM_ENABLED.containsMatchIn(source()),
            "ClubScreen.kt no longer reads `enabled = isReady(draft)` on the confirm button — " +
                "a blank name would reach PlayerRepository unrefused",
        )
    }

    @Test
    fun `both card openings ask the draft itself, not a stand-in that always says yes`() {
        val code = source()
        assertTrue(
            ADD_BINDING.containsMatchIn(code),
            "the new-player card no longer binds isReady to readyToAdd",
        )
        assertTrue(
            EDIT_BINDING.containsMatchIn(code),
            "the player card no longer binds isReady to readyToEdit",
        )
    }

    private fun source(): String {
        val file = AppSourceTree.file(PATH)
        assertTrue(file.isFile, "$PATH not found — this check would be looking at nothing")
        return file.readText()
    }

    private companion object {
        const val PATH = "app/src/main/kotlin/me/strlnkv/mafia/app/club/ClubScreen.kt"
        val CONFIRM_ENABLED = Regex("""enabled\s*=\s*isReady\(draft\)""")
        val ADD_BINDING = Regex("""isReady\s*=\s*\{\s*it\.readyToAdd\s*\}""")
        val EDIT_BINDING = Regex("""isReady\s*=\s*\{\s*it\.readyToEdit\s*\}""")
    }
}
