package me.strlnkv.mafia.app.club

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ClubViewModelTest {

    @Test
    fun `adding an empty name does not add a player and reports an error`() = runTest {
        val vm = ClubViewModel(FakePlayerRepository())

        vm.add("   ")

        assertTrue(vm.state.value.players.isEmpty())
        assertNotNull(vm.state.value.error, "пустое имя — ошибка на экране, а не исключение")
    }

    @Test
    fun `adding a name with surrounding spaces saves it trimmed`() = runTest {
        val vm = ClubViewModel(FakePlayerRepository())

        vm.add("  Глеб  ")

        assertEquals("Глеб", vm.state.value.players.single().name)
    }

    @Test
    fun `renaming does not create a second player`() = runTest {
        val vm = ClubViewModel(FakePlayerRepository())
        vm.add("Глеб")
        val id = vm.state.value.players.single().id

        vm.rename(id, "Глеб Т.")

        assertEquals(1, vm.state.value.players.size, "переименование правит запись, а не заводит вторую")
        assertEquals("Глеб Т.", vm.state.value.players.single().name)
    }

    @Test
    fun `retiring removes a player from who you can seat, but not from the club`() = runTest {
        val repository = FakePlayerRepository()
        val vm = ClubViewModel(repository)
        vm.add("Глеб")
        val id = vm.state.value.players.single().id

        vm.retire(id)

        assertTrue(
            vm.state.value.players.any { it.id == id },
            "отставка — не удаление: партии, сыгранные с этим игроком, остаются в архиве",
        )
        assertTrue(
            repository.observeActive().first().none { it.id == id },
            "отставленный не должен появляться там, откуда рассаживают стол",
        )
    }

    @Test
    fun `bringing a retired player back makes them seatable again`() = runTest {
        val repository = FakePlayerRepository()
        val vm = ClubViewModel(repository)
        vm.add("Глеб")
        val id = vm.state.value.players.single().id
        vm.retire(id)

        vm.unretire(id)

        assertTrue(repository.observeActive().first().any { it.id == id }, "промах пальцем по отставке должен быть поправим")
        assertTrue(vm.state.value.players.single { it.id == id }.active)
    }

    @Test
    fun `namesakes are allowed and stay distinct`() = runTest {
        val vm = ClubViewModel(FakePlayerRepository())

        vm.add("Глеб")
        vm.add("Глеб")

        assertEquals(2, vm.state.value.players.size, "тёзки допустимы")
        assertEquals(2, vm.state.value.players.map { it.id }.distinct().size, "и различаются по id")
    }
}
