package me.strlnkv.mafia.app.setup

import me.strlnkv.mafia.data.ClubPlayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeatingViewModelTest {

    private val gleb = ClubPlayer(id = "p1", name = "Глеб", active = true)
    private val anna = ClubPlayer(id = "p2", name = "Анна", active = true)

    @Test
    fun `seats number from one with no gaps`() {
        val vm = SeatingViewModel(requiredCount = 3)
        vm.assignGuest(0, "Игрок А")
        vm.assignGuest(1, "Игрок Б")
        vm.assignGuest(2, "Игрок В")

        assertEquals(listOf(1, 2, 3), vm.seats().map { it.no.value })
    }

    @Test
    fun `a club player picked into a seat carries their playerId`() {
        val vm = SeatingViewModel(requiredCount = 1)
        vm.assignClubPlayer(0, gleb)

        val seat = vm.seats().single()
        assertEquals("p1", seat.playerId)
        assertEquals("Глеб", seat.name)
    }

    @Test
    fun `a hand-typed guest carries no playerId, and that is fine`() {
        val vm = SeatingViewModel(requiredCount = 1)
        vm.assignGuest(0, "Гость")

        assertNull(vm.seats().single().playerId)
    }

    @Test
    fun `next is blocked until the seated count matches table setup`() {
        val vm = SeatingViewModel(requiredCount = 2)
        assertFalse(vm.state.canProceed, "ещё никто не рассажен")

        vm.assignGuest(0, "Игрок А")
        assertFalse(vm.state.canProceed, "рассажен один из двух")

        vm.assignGuest(1, "Игрок Б")
        assertTrue(vm.state.canProceed)
    }

    @Test
    fun `the same club member cannot be seated twice`() {
        val vm = SeatingViewModel(requiredCount = 2)
        vm.assignClubPlayer(0, gleb)

        vm.assignClubPlayer(1, gleb)

        assertNotNull(vm.state.error, "второе место не должно тихо забрать того же игрока")
        assertEquals(1, vm.state.slots.count { it.playerId == gleb.id })
        assertNull(vm.state.slots[1].playerId, "второе место осталось пустым")
    }

    @Test
    fun `reassigning a slot to the player already sitting there is not a duplicate`() {
        val vm = SeatingViewModel(requiredCount = 1)
        vm.assignClubPlayer(0, gleb)

        vm.assignClubPlayer(0, gleb)

        assertNull(vm.state.error)
        assertEquals("p1", vm.state.slots[0].playerId)
    }

    @Test
    fun `moving a seated club player elsewhere frees their old seat for someone else`() {
        val vm = SeatingViewModel(requiredCount = 2)
        vm.assignClubPlayer(0, gleb)

        vm.assignClubPlayer(1, gleb)
        assertNotNull(vm.state.error)

        vm.assignGuest(0, "")
        vm.assignClubPlayer(1, gleb)

        assertNull(vm.state.error)
        assertEquals("p1", vm.state.slots[1].playerId)
    }

    @Test
    fun `dragging reorders seats and the order sticks`() {
        val vm = SeatingViewModel(requiredCount = 3)
        vm.assignGuest(0, "Первый")
        vm.assignGuest(1, "Второй")
        vm.assignGuest(2, "Третий")

        vm.move(from = 0, to = 2)

        assertEquals(listOf("Второй", "Третий", "Первый"), vm.seats().map { it.name })
        assertEquals(listOf(1, 2, 3), vm.seats().map { it.no.value })
    }
}
