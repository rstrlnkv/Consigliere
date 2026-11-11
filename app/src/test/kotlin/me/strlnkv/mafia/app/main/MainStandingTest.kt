package me.strlnkv.mafia.app.main

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.engine.Phase

/**
 * Which resource [standingPhase] names for a phase, and the number it carries.
 *
 * Task 19, Stage 3 moved the rendered words to `values/` and
 * `values-ru/`, and `standingPhase` itself no longer holds any — resolving a
 * resource id needs `stringResource`, which needs a composable scope this plain-JVM test does
 * not have. So the assertion below is about structure, not a value: which resource, and which
 * number, exactly the rule this tree already applies elsewhere ([[how-the-checking-is-arranged#What makes a check]]: assert structure,
 * never pin a value). The words themselves are covered separately, by `AppIdentityTest`'s kind
 * of check reading `values/` and `values-ru/` directly.
 */
class MainStandingTest {

    @Test
    fun `фаза называется по номеру ресурса, а не строкой`() {
        assertEquals(StandingPhase.Numbered(R.string.main_standing_night, 3), standingPhase(Phase.Night(3)))
        assertEquals(StandingPhase.Numbered(R.string.main_standing_day, 2), standingPhase(Phase.Day(2)))
        assertEquals(StandingPhase.Named(R.string.main_standing_role_assignment), standingPhase(Phase.RoleAssignment))
        assertEquals(StandingPhase.Named(R.string.main_standing_setup), standingPhase(Phase.Setup))
        assertEquals(StandingPhase.Named(R.string.main_standing_finished), standingPhase(Phase.Finished))
    }

    /**
     * [standingAliveRes] does not branch — every language takes the same two numbers in the
     * same order — so there is nothing left to assert about it beyond the wiring: the card
     * passes `alive` before `total`, the order `main_standing_alive`'s `%1$d`/`%2$d` declares.
     * The word itself is not repeated here a second time; `values-ru/` already holds
     * it verbatim, character for character, from the Kotlin literal it replaced.
     */
    @Test
    fun `дробь живых передаёт числа в объявленном порядке`() {
        val screen = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/main/MainScreen.kt")
            .readText()
        assertTrue(
            "stringResource(standingAliveRes, standing.alive, standing.total)" in screen,
            "порядок чисел разошёлся с тем, что main_standing_alive объявляет: alive, затем total",
        )
    }
}
