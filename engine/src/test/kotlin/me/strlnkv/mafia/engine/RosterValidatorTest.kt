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
}
