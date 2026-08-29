package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoleValidatorTest {

    private fun role(vararg abilities: Ability) = Role(
        id = RoleId("test"),
        name = "Тест",
        faction = Faction.RED,
        abilities = abilities.toList(),
        passive = Passive.NONE,
        wakeOrder = 10,
        builtIn = false,
    )

    private val check = Ability(
        action = ActionKind.CHECK,
        reveals = Reveals.FACTION,
        target = TargetRule.NOT_SELF,
        cadence = Cadence.EVERY_NIGHT,
        actor = Actor.SOLO,
        priority = 20,
    )

    @Test
    fun `role without abilities is valid`() {
        assertEquals(emptyList(), RoleValidator.validate(role()))
    }

    @Test
    fun `check without reveals is invalid`() {
        val problems = RoleValidator.validate(role(check.copy(reveals = null)))
        assertTrue(RoleProblem.CheckWithoutReveals in problems)
    }

    @Test
    fun `reveals on non-check ability is invalid`() {
        val attack = check.copy(action = ActionKind.ATTACK, reveals = Reveals.FACTION, priority = 40)
        assertTrue(RoleProblem.RevealsOnNonCheck in RoleValidator.validate(role(attack)))
    }

    @Test
    fun `priority outside one to ninety nine is invalid`() {
        assertTrue(RoleProblem.PriorityOutOfRange in RoleValidator.validate(role(check.copy(priority = 0))))
        assertTrue(RoleProblem.PriorityOutOfRange in RoleValidator.validate(role(check.copy(priority = 100))))
    }

    @Test
    fun `more than two abilities is invalid`() {
        val problems = RoleValidator.validate(role(check, check.copy(priority = 21), check.copy(priority = 22)))
        assertTrue(RoleProblem.TooManyAbilities in problems)
    }

    @Test
    fun `blank name is invalid`() {
        assertTrue(RoleProblem.BlankName in RoleValidator.validate(role().copy(name = "  ")))
    }
}
