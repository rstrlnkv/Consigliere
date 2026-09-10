package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleId

/**
 * Каталог, которым играет приложение: встроенные роли плюс заведённые ведущим.
 *
 * Дефект, ради которого этот тест написан: `MafiaApp` брал `RoleCatalog.builtIn()`
 * напрямую, а `CustomRoleRepository.catalog()` — тот самый «встроенные плюс самодельные» —
 * не звался ниоткуда. Роль, сохранённая редактором, за стол не попадала.
 */
class TableCatalogTest {

    // Task 19, Stage 3: TableSetupViewModel has no Context of its own, so this message is a
    // required argument — none of this file's assertions read its text.
    private val minPlayersMessage = AppSourceTree.russianString("setup_min_players_below_floor")

    private val guard = Role(
        id = RoleId("guard"),
        name = "Сторож",
        faction = Faction.RED,
        abilities = emptyList(),
        passive = Passive.NONE,
        wakeOrder = 95,
        builtIn = false,
    )

    @Test
    fun `a role the host saved is in the catalog the table is assembled from`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)

        val setup = TableSetupViewModel.forNewTable(roles, FakeSettingsRepository(), playerCount = 10, minPlayersMessage = minPlayersMessage)

        assertTrue(setup.catalog.contains(guard.id), "самодельная роль обязана доехать до стола")
        assertEquals("Сторож", setup.catalog.role(guard.id).name)
    }

    @Test
    fun `the built-in roles are still there`() = runTest {
        val setup = TableSetupViewModel.forNewTable(FakeCustomRoleRepository(), FakeSettingsRepository(), playerCount = 10, minPlayersMessage = minPlayersMessage)

        assertEquals(21, setup.catalog.all.size)
    }

    @Test
    fun `a table already assembled keeps the roles it was assembled with`() = runTest {
        // Вторая ловушка: каталог берётся один раз, при сборке стола. Ведущий правит роль
        // в редакторе, пока партия идёт, — стол этого не замечает, иначе архивная партия
        // перестаёт быть самодостаточной (см. KDoc `GameEvent.TableSet`).
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val setup = TableSetupViewModel.forNewTable(roles, FakeSettingsRepository(), playerCount = 10, minPlayersMessage = minPlayersMessage)

        roles.save(guard.copy(name = "Ночной сторож"))

        assertEquals("Сторож", setup.catalog.role(guard.id).name)
    }

    /**
     * Проверка на исходном тексте, потому что дефект был именно такой: рабочий метод
     * существовал и не звался. Тест на самом методе остался бы зелёным и после того, как
     * приложение перестало бы его звать.
     */
    @Test
    fun `the app builds its catalog through the repository, not out of the built-ins`() {
        val app = sourceFile("MafiaApp.kt")

        assertFalse(
            app.readText().contains("RoleCatalog.builtIn()"),
            "каталог для стола собирает `CustomRoleRepository`; `RoleCatalog.builtIn()` здесь " +
                "означает, что самодельные роли снова потерялись по дороге",
        )
        assertTrue(
            app.readText().contains("TableSetupViewModel.forNewTable"),
            "стол собирается каталогом из репозитория — иначе редактор ролей декоративен",
        )
    }

    /**
     * **Стол пересобирается, только если рассадка изменила число мест.**
     *
     * Ведущий ходит между рассадкой и составом стола: правит роли, вспоминает, что Лену
     * зовут Еленой, возвращается и идёт вперёд снова. Безусловный `forNewTable` на каждом
     * таком заходе заводил бы стол заново — то есть стирал бы правки состава всякий раз,
     * когда ведущий поправил букву в имени, и заодно перечитывал бы каталог посреди сборки
     * одного и того же стола.
     *
     * Проверка на исходном тексте по той же причине, что и соседняя: правка тут — одна
     * строка, и в диффе она выглядит безобидно.
     */
    @Test
    fun `the table is rebuilt only when the seating changed the number of seats`() {
        val app = sourceFile("MafiaApp.kt").readText()

        assertTrue(
            "if (tableSetupViewModel?.state?.playerCount != seats) {" in app,
            "стол снова пересобирается на каждом проходе с рассадки — вместе с правками состава",
        )
    }

    private fun sourceFile(name: String): File {
        val root = AppSourceTree.root(SOURCE_PATH)
        val file = root.walkTopDown().firstOrNull { it.isFile && it.name == name }
        assertTrue(file != null, "не найден $name в $SOURCE_PATH — тест смотрит в пустоту")
        return file
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
    }
}
