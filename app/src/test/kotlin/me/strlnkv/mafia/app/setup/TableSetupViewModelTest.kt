package me.strlnkv.mafia.app.setup

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RosterError
import me.strlnkv.mafia.engine.RosterWarning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TableSetupViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    private fun vm(playerCount: Int = 10) = TableSetupViewModel(catalog).apply { setPlayerCount(playerCount) }

    @Test
    fun `the suggested roster arrives filled in`() {
        assertEquals(
            mapOf(
                BuiltInRoles.DON to 1,
                BuiltInRoles.MAFIA to 2,
                BuiltInRoles.SHERIFF to 1,
                BuiltInRoles.CIVILIAN to 6,
            ),
            vm(10).state.roster,
        )
    }

    @Test
    fun `changing the player count re-suggests`() {
        val vm = vm(10)
        vm.setPlayerCount(13)
        assertEquals(13, vm.state.roster.values.sum())
    }

    @Test
    fun `a hand-edited roster is not silently re-suggested`() {
        // Ведущий правит состав руками — и подсказчик не должен затирать его правку
        // при следующей перерисовке экрана.
        val vm = vm(10)
        vm.setCount(BuiltInRoles.DOCTOR, 1)
        vm.setCount(BuiltInRoles.CIVILIAN, 5)

        assertEquals(1, vm.state.roster[BuiltInRoles.DOCTOR])
    }

    @Test
    fun `a roster that does not add up blocks the game`() {
        val vm = vm(10)
        vm.setCount(BuiltInRoles.CIVILIAN, 2)

        assertTrue(RosterError.CountMismatch in vm.state.errors)
        assertFalse(vm.state.canStart)
    }

    @Test
    fun `a lopsided but legal roster only warns`() {
        val vm = vm(10)
        vm.setCount(BuiltInRoles.DON, 0)
        vm.setCount(BuiltInRoles.MAFIA, 1)
        vm.setCount(BuiltInRoles.CIVILIAN, 8)

        assertTrue(RosterWarning.BlackTooWeak in vm.state.warnings)
        assertTrue(vm.state.canStart, "предупреждение не запрещает играть")
    }

    @Test
    fun `the toggles reach the table config`() {
        val vm = vm(10)
        vm.setFirstNightIsIntro(false)
        vm.setRaiseAllOnTie(false)

        assertFalse(vm.tableConfig().firstNightIsIntro)
        assertFalse(vm.tableConfig().raiseAllOnTie)
        assertEquals(vm.state.roster, vm.tableConfig().roster)
    }

    @Test
    fun `the city may refuse to vote only when the host turns it on`() {
        // Правило по умолчанию выключено — стол играет его, только если ведущий сам попросил.
        val vm = vm(10)
        assertFalse(vm.state.skipVoteOnMajority)
        assertFalse(vm.tableConfig().skipVoteOnMajority)

        vm.setSkipVoteOnMajority(true)
        assertTrue(vm.tableConfig().skipVoteOnMajority, "включённое правило должно доехать до стола")
    }

    @Test
    fun `resetting brings the suggestion back`() {
        val vm = vm(10)
        vm.setCount(BuiltInRoles.CIVILIAN, 2)
        vm.resetToSuggestion()

        assertEquals(emptyList(), vm.state.errors)
        assertTrue(vm.state.canStart)
    }
}
