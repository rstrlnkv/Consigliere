package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RosterValidatorTest {

    @Test
    fun `a sane roster has no complaints`() {
        val report = RosterValidator.validate(RosterSuggester.suggest(10), 10, catalog)
        assertEquals(emptyList(), report.errors)
        assertEquals(emptyList(), report.warnings)
    }

    @Test
    fun `sum mismatch is an error`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 5)
        assertTrue(RosterError.CountMismatch in RosterValidator.validate(roster, 10, catalog).errors)
    }

    @Test
    fun `no black side is an error`() {
        val roster = mapOf(BuiltInRoles.SHERIFF to 1, BuiltInRoles.CIVILIAN to 5)
        assertTrue(RosterError.NoBlack in RosterValidator.validate(roster, 6, catalog).errors)
    }

    @Test
    fun `no red side is an error`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 6)
        assertTrue(RosterError.NoRed in RosterValidator.validate(roster, 6, catalog).errors)
    }

    @Test
    fun `a role that fails its own validation blocks the roster`() {
        // Роль, не прошедшая проверку, блокирует старт партии (`ARCHITECTURE.md § Three positions on errors`), но эта роль
        // сама по себе валидна с точки зрения состава — поломку видит RoleValidator, который
        // RosterValidator прогоняет по каждой роли состава.
        val brokenCheck = Ability(
            action = ActionKind.CHECK,
            reveals = null,
            target = TargetRule.NOT_SELF,
            cadence = Cadence.EVERY_NIGHT,
            actor = Actor.SOLO,
            priority = 20,
        )
        val broken = Role(
            id = RoleId("broken-check"),
            name = "Сломанный",
            faction = Faction.RED,
            abilities = listOf(brokenCheck),
            passive = Passive.NONE,
            wakeOrder = 70,
            builtIn = false,
        )
        val extended = catalog.withCustom(listOf(broken))
        val roster = mapOf(BuiltInRoles.MAFIA to 1, broken.id to 1, BuiltInRoles.CIVILIAN to 4)

        assertTrue(RosterError.UnusableRole in RosterValidator.validate(roster, 6, extended).errors)
    }

    @Test
    fun `unknown role is an error`() {
        val roster = mapOf(RoleId("ghost") to 1, BuiltInRoles.CIVILIAN to 5)
        assertTrue(RosterError.UnknownRole in RosterValidator.validate(roster, 6, catalog).errors)
    }

    @Test
    fun `too much black is a warning`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 5, BuiltInRoles.CIVILIAN to 5)
        assertTrue(RosterWarning.BlackTooStrong in RosterValidator.validate(roster, 10, catalog).warnings)
    }

    @Test
    fun `too little black is a warning`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 9)
        assertTrue(RosterWarning.BlackTooWeak in RosterValidator.validate(roster, 10, catalog).warnings)
    }

    @Test
    fun `two neutrals at a small table is a warning`() {
        val roster = mapOf(BuiltInRoles.MANIAC to 2, BuiltInRoles.MAFIA to 3, BuiltInRoles.CIVILIAN to 5)
        assertTrue(RosterWarning.TooManyNeutrals in RosterValidator.validate(roster, 10, catalog).warnings)
    }

    @Test
    fun `every suggested roster is valid`() {
        for (n in 4..24) {
            assertEquals(emptyList(), RosterValidator.validate(RosterSuggester.suggest(n), n, catalog).errors)
        }
    }

    @Test
    fun `a broken roster is not also judged for balance`() {
        // Охрана errors.isEmpty(): доля чёрных от числа, которое не сходится с составом,
        // ничего не значит, и ругать за баланс стол, который всё равно не начнётся, незачем.
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 5)
        val report = RosterValidator.validate(roster, 10, catalog)

        assertTrue(RosterError.CountMismatch in report.errors)
        assertEquals(emptyList(), report.warnings)
    }

    @Test
    fun `warnings do not block the game`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 9)
        assertEquals(emptyList(), RosterValidator.validate(roster, 10, catalog).errors)
    }

    /**
     * Стол, целиком собранный из коробочных ролей: они обязаны не только пройти
     * `RoleValidator` поодиночке, но и сложиться в состав, который движок примет.
     */
    @Test
    fun `a table built from the box roles assembles`() {
        val roster = mapOf(
            BuiltInRoles.SHERIFF_SHOOTER to 1,
            BuiltInRoles.JUDGE to 1,
            BuiltInRoles.BEAUTY to 1,
            BuiltInRoles.CIVILIAN to 4,
            BuiltInRoles.MAFIA to 2,
            BuiltInRoles.THIEF to 1,
            BuiltInRoles.LAWYER_CHECKER to 1,
        )

        val report = RosterValidator.validate(roster, 11, catalog)

        assertEquals(emptyList(), report.errors)
        assertEquals(emptyList(), report.warnings)
    }

    @Test
    fun `each of the box roles passes RoleValidator`() {
        val box = listOf(
            BuiltInRoles.JUDGE, BuiltInRoles.BEAUTY, BuiltInRoles.THIEF,
            BuiltInRoles.SHERIFF_SHOOTER, BuiltInRoles.LAWYER_CHECKER,
        )
        val broken = box.map(catalog::role).filter { RoleValidator.validate(it).isNotEmpty() }
        assertEquals(emptyList(), broken)
    }
}
