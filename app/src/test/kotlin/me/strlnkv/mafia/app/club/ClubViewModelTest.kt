package me.strlnkv.mafia.app.club

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.data.Gender
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClubViewModelTest {

    // A test double, not the real word: none of the tests below inspect the error's text, only
    // that it is set (Task 19, Stage 5, part B — ClubViewModel takes the resolved template
    // from its caller, the same shape MainViewModelTest's UNREADABLE_TEMPLATE already draws).
    private val PLAYER_SAVE_FAILED_TEMPLATE = "player save failed: %1\$s"

    // What [PLAYER_SAVE_FAILED_TEMPLATE] falls back to when the caught exception's own
    // `message` is `null` (Task 19, Stage 5, part B, tester's second round) — a test double,
    // for the same reason [PLAYER_SAVE_FAILED_TEMPLATE] is not the real word.
    private val REFUSAL_REASON_UNKNOWN = "unknown reason"

    /**
     * Клубу нужен архив: секция «Играли гостями сегодня» читает его на каждом `refresh`.
     * Проверкам ниже до гостей дела нет, и архив у них пустой — а секции тогда нет вовсе.
     */
    private fun viewModel(repository: FakePlayerRepository = FakePlayerRepository()) =
        ClubViewModel(repository, FakeArchive(), PLAYER_SAVE_FAILED_TEMPLATE, REFUSAL_REASON_UNKNOWN)

    @Test
    fun `adding an empty name does not add a player and reports an error`() = runTest {
        val vm = viewModel()

        vm.add("   ")

        assertTrue(vm.state.value.players.isEmpty())
        assertNotNull(vm.state.value.error, "пустое имя — ошибка на экране, а не исключение")
    }

    @Test
    fun `adding a name with surrounding spaces saves it trimmed`() = runTest {
        val vm = viewModel()

        vm.add("  Глеб  ")

        assertEquals("Глеб", vm.state.value.players.single().name)
    }

    @Test
    fun `editing the card does not create a second player`() = runTest {
        val vm = viewModel()
        vm.add("Глеб")
        val stored = vm.state.value.players.single()

        vm.edit(stored.id, name = "Глеб Т.", shortName = "Глеб", accusative = "Глеба", surname = "", gender = Gender.MALE)

        assertEquals(1, vm.state.value.players.size, "правка карточки правит запись, а не заводит вторую")
        assertEquals("Глеб Т.", vm.state.value.players.single().name)
    }

    @Test
    fun `adding a player fills the table name and the second form by the rule`() = runTest {
        val vm = viewModel()

        vm.add("Лена")

        val added = vm.state.value.players.single()
        assertEquals("Лена", added.shortName)
        assertEquals("Лену", added.accusative, "«Ночью город потерял Лену» — вторая форма ставится сразу")
    }

    @Test
    fun `what the host typed by hand is stored as typed`() = runTest {
        val vm = viewModel()

        vm.add(name = "Александра", shortName = "Саша", accusative = "Александру", gender = Gender.FEMALE)

        val added = vm.state.value.players.single()
        assertEquals("Саша", added.shortName, "в плитку места помещается 60 dp, «Александра» — 92.3")
        assertEquals("Александру", added.accusative)
        assertEquals(Gender.FEMALE, added.gender)
    }

    @Test
    fun `the rule does not come back over an edited card`() = runTest {
        val vm = viewModel()
        vm.add("Пётр")
        val id = vm.state.value.players.single().id

        vm.edit(id, name = "Пётр", shortName = "Петя", accusative = "Петра", surname = "", gender = Gender.MALE)
        vm.refresh()

        val stored = vm.state.value.players.single()
        assertEquals("Петя", stored.shortName)
        assertEquals("Петра", stored.accusative, "правило дало бы «Пётра» — правка руками сильнее правила")
    }

    @Test
    fun `a player added without an answer about gender has none`() = runTest {
        val vm = viewModel()

        vm.add("Женя")

        assertNull(vm.state.value.players.single().gender, "не спрошено — это пусто, а не мужской по умолчанию")
    }

    @Test
    fun `clearing a field on the card puts the rule back rather than nothing`() = runTest {
        val vm = viewModel()
        vm.add(name = "Лена", shortName = "Ленка", accusative = "Ленку", gender = Gender.FEMALE)
        val id = vm.state.value.players.single().id

        vm.edit(id, name = "Лена", shortName = "", accusative = "", surname = "", gender = Gender.FEMALE)

        val stored = vm.state.value.players.single()
        assertEquals("Лена", stored.shortName, "пустое поле — это «поставь по правилу», а не пустое имя за столом")
        assertEquals("Лену", stored.accusative)
    }

    @Test
    fun `retiring removes a player from who you can seat, but not from the club`() = runTest {
        val repository = FakePlayerRepository()
        val vm = viewModel(repository)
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
        val vm = viewModel(repository)
        vm.add("Глеб")
        val id = vm.state.value.players.single().id
        vm.retire(id)

        vm.unretire(id)

        assertTrue(repository.observeActive().first().any { it.id == id }, "промах пальцем по отставке должен быть поправим")
        assertTrue(vm.state.value.players.single { it.id == id }.active)
    }

    @Test
    fun `namesakes are allowed and stay distinct`() = runTest {
        val vm = viewModel()

        vm.add("Глеб")
        vm.add("Глеб")

        assertEquals(2, vm.state.value.players.size, "тёзки допустимы")
        assertEquals(2, vm.state.value.players.map { it.id }.distinct().size, "и различаются по id")
    }

    /**
     * «Пусто» и «ещё не читали» — разные вещи, и различить их обязан не экран, а состояние:
     * без этого пустой клуб первого запуска и мигание перед приходом списка выглядят
     * одинаково, а на первый ведущему надо ответить словами, на второе — молчанием.
     */
    @Test
    fun `an empty club is told apart from a club not read yet`() = runTest {
        val vm = viewModel()

        assertFalse(vm.state.value.loaded, "до чтения репозитория экран ещё ничего не знает")

        vm.refresh()

        assertTrue(vm.state.value.loaded, "клуб прочитан — и он правда пуст")
        assertTrue(vm.state.value.players.isEmpty())
    }

    @Test
    fun `a club that got its first player is loaded and not empty`() = runTest {
        val vm = viewModel()

        vm.add("Глеб")

        assertTrue(vm.state.value.loaded)
        assertEquals(1, vm.state.value.players.size)
    }
}
