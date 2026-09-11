package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog

/**
 * `night_verdict_not_template` in both locales (Task 19, Stage 3, part C, tester).
 *
 * `roleVerdict` passes the role name twice — as written, then with its first letter lowered —
 * and each locale's copy picks one: English the name verbatim, Russian the lowered one. The key
 * carries `tools:ignore="StringFormatCount"`, so lint no longer compares the two copies, and
 * before this file no test in the tree called `checkVerdict` with a `RevealedInfo.Match` at all:
 * swapping the index in either locale left all 1296 tests green.
 *
 * The expectation is taken from the catalog's own role name and never from the template under
 * test, so a check here cannot agree with the template it is checking.
 */
class NightVerdictFormTest {

    private val catalog = RoleCatalog.builtIn()
    private val sought = catalog.role(BuiltInRoles.SHERIFF).name
    private val lowered = sought.replaceFirstChar(Char::lowercase)
    private val miss = RevealedInfo.Match(BuiltInRoles.SHERIFF, matched = false)

    /** Without two different forms neither check below can tell which one the template read. */
    @Test
    fun `the two forms passed to the template differ`() {
        assertNotEquals(sought, lowered, "the sought role's name has no capital to lower")
    }

    @Test
    fun `an English negative verdict names the sought role as it is written`() {
        val english = testNightWords().copy(
            verdictNotTemplate = AppSourceTree.englishString("night_verdict_not_template"),
        )
        val verdict = checkVerdict(miss, catalog, english, testFactionWords())

        assertTrue(
            sought in verdict && lowered !in verdict,
            "English must read the name verbatim, not the lowered form: $verdict",
        )
    }

    @Test
    fun `a Russian negative verdict names the sought role with its first letter lowered`() {
        val verdict = checkVerdict(miss, catalog, testNightWords(), testFactionWords())

        assertTrue(
            lowered in verdict && sought !in verdict,
            "Russian must read the lowered form, not the name verbatim: $verdict",
        )
    }
}
