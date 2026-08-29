package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class RoleCatalogTest {

    private val catalog = RoleCatalog.builtIn()

    @Test
    fun `catalog has sixteen built-in roles`() {
        assertEquals(16, catalog.all.size)
        assertTrue(catalog.all.all { it.builtIn })
    }

    @Test
    fun `role ids are unique`() {
        assertEquals(catalog.all.size, catalog.all.map { it.id }.toSet().size)
    }

    @Test
    fun `every built-in role is valid`() {
        val broken = catalog.all.filter { RoleValidator.validate(it).isNotEmpty() }
        assertEquals(emptyList(), broken)
    }

    @Test
    fun `don has collective attack and personal check`() {
        val don = catalog.role(BuiltInRoles.DON)
        assertEquals(2, don.abilities.size)
        val attack = don.abilities.single { it.action == ActionKind.ATTACK }
        val check = don.abilities.single { it.action == ActionKind.CHECK }
        assertEquals(Actor.FACTION, attack.actor)
        assertEquals(Actor.SOLO, check.actor)
        assertEquals(Reveals.EXACT_ROLE, check.reveals)
    }

    @Test
    fun `mafia shoots as a faction`() {
        val mafia = catalog.role(BuiltInRoles.MAFIA)
        assertEquals(Actor.FACTION, mafia.abilities.single().actor)
        assertEquals(Faction.BLACK, mafia.faction)
    }

    @Test
    fun `civilian has no abilities`() {
        assertEquals(emptyList(), catalog.role(BuiltInRoles.CIVILIAN).abilities)
    }

    @Test
    fun `doctor cannot heal the same seat twice in a row`() {
        val doctor = catalog.role(BuiltInRoles.DOCTOR)
        assertEquals(TargetRule.NOT_SAME_AS_LAST_NIGHT, doctor.abilities.single().target)
    }

    @Test
    fun `maniac is neutral`() {
        assertEquals(Faction.NEUTRAL, catalog.role(BuiltInRoles.MANIAC).faction)
    }

    @Test
    fun `custom roles join the catalog`() {
        val custom = Role(
            id = RoleId("custom-guard"),
            name = "Сторож",
            faction = Faction.RED,
            abilities = emptyList(),
            passive = Passive.NONE,
            wakeOrder = 90,
            builtIn = false,
        )
        val extended = catalog.withCustom(listOf(custom))
        assertEquals(17, extended.all.size)
        assertEquals("Сторож", extended.role(RoleId("custom-guard")).name)
    }

    @Test
    fun `unknown role id fails loudly`() {
        assertFailsWith<IllegalArgumentException> { catalog.role(RoleId("nope")) }
    }
}
