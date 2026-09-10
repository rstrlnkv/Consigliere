package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every mutating tap goes through `move`.
 *
 * `move` is the one place where a facade refusal becomes words on screen instead of a
 * crash: `record` rethrows a refusal on purpose, after rolling the event back. One handler —
 * "Finish night" — stood on a bare `scope.launch`, and a refusal on it killed the app
 * mid-evening while the data stayed whole.
 *
 * A registry, not a derivation: the list of mutating handlers below is kept by hand, because
 * whether a handler mutates the game does not follow from its text.
 */
class EveryMoveGoesThroughMoveTest {

    private val source = AppSourceTree.file("app/src/main/kotlin/me/strlnkv/mafia/app/MafiaApp.kt")

    private val mutating = listOf(
        "onStart", "onAssignRoles", "onCommitNight", "onFinishNight",
        "onCommitVote", "onUndoVote", "onUndo", "onFinish", "onFoul",
    )

    @Test
    fun `the test actually reads the source`() {
        val text = source.readText()
        assertEquals(true, text.length > 10_000, "MafiaApp.kt read empty — the check below looks at nothing")
        assertEquals(true, "fun move(" in text, "the source has no `move` at all — the wrong file is being read")
    }

    @Test
    fun `no mutating handler opens on a bare scope launch`() {
        val lines = source.readLines()
        val bare = mutating.filter { name ->
            val at = lines.indexOfFirst { it.trimStart().startsWith("$name = {") }
            at >= 0 && lines.drop(at + 1).take(3).any { it.trimStart().startsWith("scope.launch") }
        }
        assertEquals(
            emptyList(), bare,
            "a handler bypasses `move`: a facade refusal on it is not words on screen but a crash mid-game",
        )
    }
}
