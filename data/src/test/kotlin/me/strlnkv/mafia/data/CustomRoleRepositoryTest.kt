package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.TargetRule
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class CustomRoleRepositoryTest {

    private val guard = Role(
        id = RoleId("guard"),
        name = "Сторож",
        faction = Faction.RED,
        abilities = listOf(
            Ability(
                action = ActionKind.PROTECT_NIGHT,
                target = TargetRule.NOT_SELF,
                cadence = Cadence.EVERY_NIGHT,
                actor = Actor.SOLO,
                priority = Priority.PROTECT,
            )
        ),
        passive = Passive.NONE,
        wakeOrder = 55,
        builtIn = false,
    )

    private fun repo() = testDatabase().let { RoomCustomRoleRepository(it.customRoles()) }

    @Test
    fun `a saved role comes back whole`() = runTest {
        val repo = repo()
        repo.save(guard)

        assertEquals(listOf(guard), repo.observeAll().first())
    }

    @Test
    fun `the catalog carries built-ins and custom roles together`() = runTest {
        val repo = repo()
        repo.save(guard)

        val catalog = repo.catalog()
        assertEquals(17, catalog.all.size)
        assertEquals("Сторож", catalog.role(RoleId("guard")).name)
        assertEquals("Шериф", catalog.role(BuiltInRoles.SHERIFF).name)
    }

    @Test
    fun `an empty club still gets the built-in catalog`() = runTest {
        assertEquals(16, repo().catalog().all.size)
    }

    @Test
    fun `saving the same id twice replaces the role`() = runTest {
        val repo = repo()
        repo.save(guard)
        repo.save(guard.copy(name = "Ночной сторож"))

        assertEquals(listOf("Ночной сторож"), repo.observeAll().first().map { it.name })
    }

    @Test
    fun `a role that fails validation is refused`() = runTest {
        // CHECK без reveals — движок такую роль не выразит, и в базу ей попадать незачем.
        val broken = guard.copy(
            id = RoleId("broken"),
            abilities = listOf(guard.abilities.single().copy(action = ActionKind.CHECK, reveals = null)),
        )

        assertFailsWith<IllegalArgumentException> { repo().save(broken) }
    }

    @Test
    fun `a role may not take a built-in id`() = runTest {
        assertFailsWith<IllegalArgumentException> { repo().save(guard.copy(id = BuiltInRoles.SHERIFF)) }
    }

    @Test
    fun `a saved role is never built-in, whatever the caller claims`() = runTest {
        val repo = repo()
        repo.save(guard.copy(builtIn = true))

        assertTrue(repo.observeAll().first().none { it.builtIn })
    }

    @Test
    fun `a deleted role leaves the catalog`() = runTest {
        val repo = repo()
        repo.save(guard)
        repo.delete(RoleId("guard"))

        assertEquals(16, repo.catalog().all.size)
    }

    @Test
    fun `roleById fetches one role without filtering the whole list`() = runTest {
        val repo = repo()
        repo.save(guard)

        assertEquals(guard, repo.roleById(RoleId("guard")))
    }

    @Test
    fun `roleById returns null for a role that does not exist`() = runTest {
        assertEquals(null, repo().roleById(RoleId("нет такой")))
    }

    @Test
    fun `renaming a role does not move it to the end of the list`() = runTest {
        // @Insert(onConflict = REPLACE) — это DELETE плюс INSERT: строка получает новый rowid,
        // и обе выборки, отсортированные по нему, кидают её в конец. @Upsert правит на месте.
        val repo = repo()
        val first = guard
        val second = guard.copy(id = RoleId("second"), name = "Второй")
        repo.save(first)
        repo.save(second)

        repo.save(first.copy(name = "Ночной сторож")) // правим первую роль, а не заводим новую

        assertEquals(
            listOf("guard", "second"),
            repo.observeAll().first().map { it.id.value },
            "правка роли не должна переставлять её в конец списка",
        )
    }

    // Испорченную строку пишем напрямую через DAO: `save` такую роль в базу не пустит,
    // а вот откат сборки или роль, записанную новее знакомой этой версии способности, — пустит.

    @Test
    fun `a corrupted custom role is skipped rather than killing the list`() = runTest {
        val db = testDatabase()
        db.customRoles().upsert(CustomRoleEntity("broken", "точно не json"))
        val repo = RoomCustomRoleRepository(db.customRoles())
        repo.save(guard)

        assertEquals(listOf(guard), repo.observeAll().first())
    }

    @Test
    fun `the catalog skips a role this build cannot decode`() = runTest {
        val db = testDatabase()
        db.customRoles().upsert(CustomRoleEntity("broken", "точно не json"))
        val repo = RoomCustomRoleRepository(db.customRoles())
        repo.save(guard)

        assertEquals(17, repo.catalog().all.size, "16 встроенных плюс одна читаемая самодельная")
    }

    /**
     * `save` роль с идентификатором встроенной не пустит — но встроенная роль с таким
     * идентификатором может появиться позже, уже поверх записи, давно лежащей в базе.
     * `RoleCatalog.withCustom` в этом случае бросает намеренно (§8: встроенную роль нельзя
     * подменить), и каталог, собранный напрямую из него, уронил бы «Новую партию» навсегда —
     * обхода у ведущего нет. Встроенная роль выигрывает, каталог собирается без спорной.
     */
    @Test
    fun `a role clashing with a built-in id degrades the catalog rather than bricking it`() = runTest {
        val db = testDatabase()
        db.customRoles().upsert(
            CustomRoleEntity(
                BuiltInRoles.SHERIFF.value,
                RoleJson.encode(guard.copy(id = BuiltInRoles.SHERIFF, name = "Мой шериф")),
            )
        )
        val repo = RoomCustomRoleRepository(db.customRoles())

        val catalog = repo.catalog()

        assertEquals(16, catalog.all.size, "спорная роль не играет, но и каталога не отменяет")
        assertEquals("Шериф", catalog.role(BuiltInRoles.SHERIFF).name, "встроенная роль выигрывает")
    }

    /**
     * Отброшенная каталогом — не удалённая: запись ведущего цела, он увидит её в списке ролей
     * и переименует. Молча потерять роль ведущего так же неправильно, как уронить экран.
     */
    @Test
    fun `a clashing role stays in the base, to be renamed`() = runTest {
        val db = testDatabase()
        db.customRoles().upsert(
            CustomRoleEntity(
                BuiltInRoles.SHERIFF.value,
                RoleJson.encode(guard.copy(id = BuiltInRoles.SHERIFF, name = "Мой шериф")),
            )
        )
        val repo = RoomCustomRoleRepository(db.customRoles())

        repo.catalog()

        assertEquals(listOf("Мой шериф"), repo.observeAll().first().map { it.name })
    }
}
