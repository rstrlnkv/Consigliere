package me.strlnkv.mafia.app.night

import kotlin.test.Test
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.Death
import me.strlnkv.mafia.engine.DeathCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

/**
 * The case-form guard part B's tester left open (Task 19, Stage 3, part C).
 *
 * Three call sites pass a name's nominative and accusative to a template together, always in
 * the same order, and let the locale's own copy pick the one its grammar needs — no branch on
 * language (CLAUDE.md). `NicknameTest` exercises this rule end to end, but every table there
 * carries a gender for every seat, so a single death always takes `headlineDiedMTemplate`/
 * `FTemplate` and never reaches `night_took_template`'s own branch — the one a seat with **no**
 * known gender takes (`NightBreakdown.headline`, `NightBreakdown.deed`, `NightText.phrase`).
 * A flip of that branch's chosen index would go unnoticed by every test in the tree but this one.
 *
 * Each assertion below was proved against a mutation by hand: the index in `values(-ru)/
 * strings.xml` was swapped for a neighbour, the named test went red with the message quoted
 * here, a `cp` copy of the file restored the original, and the suite went green again.
 */
class NightCaseFormTest {

    private val catalog = RoleCatalog.builtIn()
    private val lena = "Лена"
    private val boris = "Боря"

    private val players = listOf(
        PlayerState(SeatNo(1), "Кирилл", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(2), boris, roleId = BuiltInRoles.MAFIA),
        PlayerState(SeatNo(3), lena, roleId = BuiltInRoles.CIVILIAN, alive = false),
    )
    private val names = SeatNames.of(
        players.map { Seat(it.seat, it.name) },
        unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )
    private val factionWords = testFactionWords()

    /**
     * The fixture's own case forms — the oracle below, not a hand-declined "Лену"/"Борю"
     * (Task 19, Stage 3, part C, tester's finding 8): [SeatNames.accusative] is exactly what
     * the templates under test read, so a check against it cannot silently agree with a typo
     * neither the template nor the check made.
     */
    private val accusativeLena = checkNotNull(names.accusative(SeatNo(3))) { "seat 3 has no accusative form" }
    private val accusativeBoris = checkNotNull(names.accusative(SeatNo(2))) { "seat 2 has no accusative form" }

    private fun outcome(deaths: List<Int> = emptyList(), checks: List<CheckResult> = emptyList()) = NightOutcome(
        deaths = deaths.map { Death(SeatNo(it), DeathCause.NIGHT_ATTACK) },
        checks = checks,
        blocked = emptySet(),
        absorbed = emptyList(),
        immortalitySpent = emptySet(),
        voteProtected = emptySet(),
    )

    // ── (a) The Russian control: night_took_template, gender unknown ────────────────────────

    /**
     * **R2.** A flip of `night_took_template` back to `%1$s` (the nominative) is exactly the
     * mutation `NicknameTest`'s equivalent check for `archive_eliminated_template` catches —
     * this is that same guard for the night's own template, since no existing test reaches it
     * with a declinable Cyrillic name and an unasked gender.
     */
    @Test
    fun `R2 a Russian headline with no gender still reads the dead seat in the accusative`() {
        val headline = nightAloud(outcome(deaths = listOf(3)), players, names, emptyMap(), testNightWords()).headline

        assertTrue(accusativeLena in headline && lena !in headline, headline)
    }

    // ── (b) The three English sites: the template must pick the nominative ──────────────────

    private val nightEn = testNightWords().copy(
        tookTemplate = AppSourceTree.englishString("night_took_template"),
        deedCasedTemplate = AppSourceTree.englishString("night_deed_cased_template"),
        claimCasedTemplate = AppSourceTree.englishString("night_claim_cased_template"),
    )

    /** N1 — `NightBreakdown.kt`'s `headline`, the `tookTemplate` branch. */
    @Test
    fun `N1 an English headline names a genderless Cyrillic-named dead seat in the nominative`() {
        val headline = nightAloud(outcome(deaths = listOf(3)), players, names, emptyMap(), nightEn).headline
        assertTrue(lena in headline && accusativeLena !in headline, headline)
    }

    /** N2 — `NightBreakdown.kt`'s `deed`, the `deedCasedTemplate` branch (gender known). */
    @Test
    fun `N2 an English check line names the checked Cyrillic-named seat in the nominative`() {
        val check = CheckResult(SeatNo(1), SeatNo(2), RevealedInfo.OfFaction(Faction.BLACK))
        val line = buildSections(
            outcome(checks = listOf(check)), emptyList(), players, catalog, names,
            mapOf(SeatNo(1) to Gender.MALE), nightEn, factionWords,
        ).flatMap { it.lines }.single { boris in it }
        assertTrue(boris in line && accusativeBoris !in line, line)
    }

    /** N3 — `NightText.kt`'s `phrase`, the `claimCasedTemplate` branch. */
    @Test
    fun `N3 an English claim names a Cyrillic-named target in the nominative`() {
        val phrase = actionPhraseWithTargetSingular(ActionKind.ATTACK, SeatNo(3), names, nightEn)
        assertTrue(lena in phrase && accusativeLena !in phrase, phrase)
    }
}
