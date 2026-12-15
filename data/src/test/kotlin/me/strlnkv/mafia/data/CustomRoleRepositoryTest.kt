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
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.TargetRule
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
    fun `conditional deletion refuses changed and missing records`() = runTest {
        val roles = repo()
        roles.save(guard)
        val newer = guard.copy(name = "Later")
        roles.save(newer)
        assertFalse(roles.deleteIfUnchanged(guard))
        assertEquals(listOf(newer), roles.observeAll().first())
        assertTrue(roles.deleteIfUnchanged(newer))
        assertFalse(roles.deleteIfUnchanged(newer))
    }

    @Test
    fun `a failed source deletion rolls back the destination insert`() = runTest {
        val db = testDatabase()
        try {
            val dao = db.customRoles()
            val roles = RoomCustomRoleRepository(dao)
            roles.save(guard)
            val before = dao.all()
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_delete BEFORE DELETE ON custom_roles BEGIN SELECT RAISE(ABORT, 'blocked'); END",
            )
            assertFailsWith<android.database.sqlite.SQLiteException> {
                roles.saveEdit(guard.copy(id = RoleId("new")), guard)
            }
            assertEquals(before, dao.all())
        } finally {
            db.close()
        }
    }

    @Test
    fun `a readable role with unknown fields cannot lose them on edit`() = runTest {
        val db = testDatabase()
        try {
            val dao = db.customRoles()
            val roles = RoomCustomRoleRepository(dao)
            val json = RoleJson.encode(guard).dropLast(1) + ""","extra":true}"""
            val row = CustomRoleEntity(guard.id.value, json)
            dao.upsert(row)
            assertEquals(guard, roles.observeAll().first().single())
            assertFalse(roles.saveEdit(guard.copy(name = "Changed"), guard))
            assertEquals(row, dao.all().single())
        } finally {
            db.close()
        }
    }

    @Test
    fun `an unreadable destination stays intact during rename`() = runTest {
        val db = testDatabase()
        try {
            val dao = db.customRoles()
            val roles = RoomCustomRoleRepository(dao)
            roles.save(guard)
            val hidden = CustomRoleEntity("future", "{invalid}")
            dao.upsert(hidden)
            val before = dao.all()
            assertFalse(roles.saveEdit(guard.copy(id = RoleId(hidden.id)), guard))
            assertEquals(before, dao.all())
        } finally {
            db.close()
        }
    }

    @Test
    fun `a stale rename cannot delete the replacement at the old id`() = runTest {
        val roles = repo()
        roles.save(guard)
        val changed = guard.copy(name = "Changed")
        roles.save(changed)
        assertFalse(roles.saveEdit(guard.copy(id = RoleId("other")), guard))
        assertEquals(listOf(changed), roles.observeAll().first())
    }

    @Test
    fun `two concurrent renames from one snapshot have one winner`() = runTest {
        val roles = repo()
        roles.save(guard)
        val attempts = listOf("first", "second").map { id ->
            async { roles.saveEdit(guard.copy(id = RoleId(id)), guard) }
        }.awaitAll()
        assertEquals(1, attempts.count { it })
        assertEquals(1, roles.observeAll().first().size)
    }

    @Test
    fun `two concurrent creates cannot replace each other`() = runTest {
        val roles = repo()
        val contenders = listOf(guard, guard.copy(name = "Other"))
        val results = contenders.map { async { roles.saveEdit(it, null) } }.awaitAll()
        assertEquals(1, results.count { it })
        assertEquals(contenders[results.indexOf(true)], roles.observeAll().first().single())
    }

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

        val catalog = repo.catalog(RoleCatalog.builtIn())
        assertEquals(22, catalog.all.size)
        assertEquals("Сторож", catalog.role(RoleId("guard")).name)
        assertEquals("Sheriff", catalog.role(BuiltInRoles.SHERIFF).name)
    }

    @Test
    fun `an empty club still gets the built-in catalog`() = runTest {
        assertEquals(21, repo().catalog(RoleCatalog.builtIn()).all.size)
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

    /**
     * `builtIn = true` у сохраняемой роли значит ровно одно: это перекрытие встроенной.
     * Роль со свободным идентификатором перекрывать нечего — отказ, а не тихое понижение
     * флага: иначе «я правлю встроенного шерифа» и «я завожу свою роль» стали бы одним
     * и тем же вызовом, и ошибиться экраном стало бы невозможно заметить.
     */
    @Test
    fun `an override of a free id is refused`() = runTest {
        assertFailsWith<IllegalArgumentException> { repo().save(guard.copy(builtIn = true)) }
    }

    @Test
    fun `editing a built-in role overrides it in the catalog`() = runTest {
        val repo = repo()
        val sheriff = RoleCatalog.builtIn().role(BuiltInRoles.SHERIFF)

        repo.save(sheriff.copy(name = "Комиссар", faction = Faction.BLACK))

        val catalog = repo.catalog(RoleCatalog.builtIn())
        assertEquals(21, catalog.all.size, "перекрытие не заводит лишнюю роль")
        assertEquals("Комиссар", catalog.role(BuiltInRoles.SHERIFF).name)
        assertEquals(Faction.BLACK, catalog.role(BuiltInRoles.SHERIFF).faction)
        assertEquals(setOf(BuiltInRoles.SHERIFF), catalog.overridden)
        assertTrue(catalog.role(BuiltInRoles.SHERIFF).builtIn, "перекрытая роль остаётся встроенной")
    }

    /**
     * Встроенную роль нельзя удалить. Это держится не запретом
     * на правку, а возвратом: снял перекрытие — получил исходную роль обратно.
     */
    @Test
    fun `deleting the override brings the built-in role back`() = runTest {
        val repo = repo()
        val sheriff = RoleCatalog.builtIn().role(BuiltInRoles.SHERIFF)
        repo.save(sheriff.copy(name = "Комиссар", faction = Faction.BLACK))

        repo.delete(BuiltInRoles.SHERIFF)

        val catalog = repo.catalog(RoleCatalog.builtIn())
        assertEquals(sheriff, catalog.role(BuiltInRoles.SHERIFF))
        assertEquals(emptySet(), catalog.overridden)
        assertTrue(repo.observeAll().first().isEmpty(), "запись перекрытия снята вместе с ним")
    }

    @Test
    fun `an override that breaks the engine is refused like any other role`() = runTest {
        val sheriff = RoleCatalog.builtIn().role(BuiltInRoles.SHERIFF)
        val broken = sheriff.copy(abilities = listOf(sheriff.abilities.single().copy(reveals = null)))

        assertFailsWith<IllegalArgumentException> { repo().save(broken) }
    }

    /**
     * Перекрытие роли, которую убрала следующая сборка, ведёт себя как спорная запись:
     * каталог его не берёт и не падает, а запись остаётся у ведущего в списке.
     */
    @Test
    fun `an override left without its built-in role degrades the catalog rather than bricking it`() = runTest {
        val db = testDatabase()
        val orphan = guard.copy(id = RoleId("role-from-a-future-build"), builtIn = true)
        db.customRoles().upsert(CustomRoleEntity(orphan.id.value, RoleJson.encode(orphan)))
        val repo = RoomCustomRoleRepository(db.customRoles())

        assertEquals(21, repo.catalog(RoleCatalog.builtIn()).all.size)
        assertEquals(listOf("role-from-a-future-build"), repo.observeAll().first().map { it.id.value })
    }

    @Test
    fun `a deleted role leaves the catalog`() = runTest {
        val repo = repo()
        repo.save(guard)
        repo.delete(RoleId("guard"))

        assertEquals(21, repo.catalog(RoleCatalog.builtIn()).all.size)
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

        assertEquals(22, repo.catalog(RoleCatalog.builtIn()).all.size, "21 встроенная плюс одна читаемая самодельная")
    }

    /**
     * `save` роль с идентификатором встроенной не пустит — но встроенная роль с таким
     * идентификатором может появиться позже, уже поверх записи, давно лежащей в базе.
     * `RoleCatalog.withCustom` в этом случае бросает намеренно, и каталог, собранный напрямую из него, уронил бы «Новую партию» навсегда —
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

        val catalog = repo.catalog(RoleCatalog.builtIn())

        assertEquals(21, catalog.all.size, "спорная роль не играет, но и каталога не отменяет")
        assertEquals("Sheriff", catalog.role(BuiltInRoles.SHERIFF).name, "встроенная роль выигрывает")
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

        repo.catalog(RoleCatalog.builtIn())

        assertEquals(listOf("Мой шериф"), repo.observeAll().first().map { it.name })
    }
}
