package me.strlnkv.mafia.app.deal

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo

class DealViewModelTest {

    private val catalog = RoleCatalog.builtIn()
    private val roster = mapOf(BuiltInRoles.SHERIFF to 1, BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 1)
    private val seats = (1..3).map { Seat(SeatNo(it), "И$it") }

    private fun manualVm() = DealViewModel(seats, roster, catalog, DealMode.MANUAL)
    private fun appVm(random: Random = Random(1)) = DealViewModel(seats, roster, catalog, DealMode.APP_DEALS, random)

    @Test
    fun `manual mode blocks next until every seat has a role`() {
        val vm = manualVm()
        assertFalse(vm.state.manualCanFinish)

        vm.assignManual(SeatNo(1), BuiltInRoles.SHERIFF)
        vm.assignManual(SeatNo(2), BuiltInRoles.MAFIA)
        assertFalse(vm.state.manualCanFinish, "третье место ещё без роли")

        vm.assignManual(SeatNo(3), BuiltInRoles.CIVILIAN)
        assertTrue(vm.state.manualCanFinish)
    }

    @Test
    fun `manual mode refuses a second sheriff when the roster has one`() {
        val vm = manualVm()
        vm.assignManual(SeatNo(1), BuiltInRoles.SHERIFF)

        vm.assignManual(SeatNo(2), BuiltInRoles.SHERIFF)

        assertNotNull(vm.state.error)
        assertNull(vm.state.manualAssignments[SeatNo(2)], "второй шериф не встал на место")
    }

    @Test
    fun `reassigning a seat to the role it already holds is not a duplicate`() {
        val vm = manualVm()
        vm.assignManual(SeatNo(1), BuiltInRoles.SHERIFF)

        vm.assignManual(SeatNo(1), BuiltInRoles.SHERIFF)

        assertNull(vm.state.error)
    }

    @Test
    fun `changing a seat's role frees the role it held for someone else`() {
        val vm = manualVm()
        vm.assignManual(SeatNo(1), BuiltInRoles.SHERIFF)
        vm.assignManual(SeatNo(1), BuiltInRoles.MAFIA)

        vm.assignManual(SeatNo(2), BuiltInRoles.SHERIFF)

        assertNull(vm.state.error)
        assertEquals(BuiltInRoles.SHERIFF, vm.state.manualAssignments[SeatNo(2)])
    }

    @Test
    fun `finish in manual mode refuses while a seat still has no role`() {
        val vm = manualVm()
        vm.assignManual(SeatNo(1), BuiltInRoles.SHERIFF)

        assertFailsWith<IllegalStateException> { vm.finish() }
    }

    @Test
    fun `app mode view model has a full deal the moment it is built, no dealByApp needed`() {
        // Именно этот пробел и был багом: раньше только тест вызывал `dealByApp()`, а
        // экран получал пустое `appAssignments`. Тут намеренно нет вызова `dealByApp()` —
        // проверяется, что раздача происходит сама, как только модель построена.
        val vm = appVm()

        assertEquals(seats.map { it.no }.toSet(), vm.state.appAssignments.keys)
        assertEquals(roster, vm.state.appAssignments.values.groupingBy { it }.eachCount())
    }

    @Test
    fun `manual mode view model has no deal on construction`() {
        // Ручной режим ждёт руки ведущего: карты уже розданы физически, и раздача в init
        // здесь была бы неверна — `manualAssignments` должен остаться пустым до первого
        // `assignManual`.
        val vm = manualVm()

        assertTrue(vm.state.manualAssignments.isEmpty())
        assertTrue(vm.state.appAssignments.isEmpty())
    }

    @Test
    fun `dealByApp redeals, still producing a full deal matching the roster`() {
        val vm = appVm()

        vm.dealByApp()

        assertEquals(seats.map { it.no }.toSet(), vm.state.appAssignments.keys)
        assertEquals(roster, vm.state.appAssignments.values.groupingBy { it }.eachCount())
    }

    @Test
    fun `two view models with different seeds deal differently`() {
        val bigRoster = mapOf(BuiltInRoles.MAFIA to 3, BuiltInRoles.CIVILIAN to 7)
        val bigSeats = (1..10).map { Seat(SeatNo(it), "И$it") }

        val a = DealViewModel(bigSeats, bigRoster, catalog, DealMode.APP_DEALS, Random(1))
        val b = DealViewModel(bigSeats, bigRoster, catalog, DealMode.APP_DEALS, Random(2))

        assertFalse(a.state.appAssignments == b.state.appAssignments)
    }

    @Test
    fun `a role counts as shown only after the long press, and finishing requires showing everyone`() {
        val vm = appVm()
        assertFalse(vm.state.appDealCanFinish)

        vm.markShown(SeatNo(1))
        assertFalse(vm.state.appDealCanFinish, "показано только одно из трёх")

        vm.markShown(SeatNo(2))
        vm.markShown(SeatNo(3))
        assertTrue(vm.state.appDealCanFinish)
    }

    @Test
    fun `finish in app mode refuses until everyone has seen their role`() {
        val vm = appVm()

        assertFailsWith<IllegalStateException> { vm.finish() }
    }

    @Test
    fun `walking the seats in app mode advances one at a time and stops at the last`() {
        val vm = appVm()
        assertEquals(SeatNo(1), vm.state.currentSeat?.no)

        vm.advance()
        assertEquals(SeatNo(2), vm.state.currentSeat?.no)

        vm.advance()
        assertEquals(SeatNo(3), vm.state.currentSeat?.no)

        vm.advance()
        assertEquals(SeatNo(3), vm.state.currentSeat?.no, "с последнего места дальше идти некуда")
    }
}
