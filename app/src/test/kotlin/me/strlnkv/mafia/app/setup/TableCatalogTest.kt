package me.strlnkv.mafia.app.setup

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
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

        val setup = TableSetupViewModel.forNewTable(roles, FakeSettingsRepository(), playerCount = 10)

        assertTrue(setup.catalog.contains(guard.id), "самодельная роль обязана доехать до стола")
        assertEquals("Сторож", setup.catalog.role(guard.id).name)
    }

    @Test
    fun `the built-in roles are still there`() = runTest {
        val setup = TableSetupViewModel.forNewTable(FakeCustomRoleRepository(), FakeSettingsRepository(), playerCount = 10)

        assertEquals(21, setup.catalog.all.size)
    }

    @Test
    fun `a table already assembled keeps the roles it was assembled with`() = runTest {
        // Вторая ловушка: каталог берётся один раз, при сборке стола. Ведущий правит роль
        // в редакторе, пока партия идёт, — стол этого не замечает, иначе архивная партия
        // перестаёт быть самодостаточной (см. KDoc `GameEvent.TableSet`).
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val setup = TableSetupViewModel.forNewTable(roles, FakeSettingsRepository(), playerCount = 10)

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

    private fun sourceFile(name: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, SOURCE_PATH).isDirectory) {
            dir = dir.parentFile
        }
        val root = File(dir ?: File("."), SOURCE_PATH)
        val file = root.walkTopDown().firstOrNull { it.isFile && it.name == name }
        assertTrue(file != null, "не найден $name в $SOURCE_PATH — тест смотрит в пустоту")
        return file
    }

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin"
    }
}
