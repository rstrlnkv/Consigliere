package me.strlnkv.mafia.app.roles

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import me.strlnkv.mafia.data.CustomRoleRepository
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.setup.FakeCustomRoleRepository
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Priority
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId

/**
 * Редактор ролей — форма по полям `Role`, до двух способностей.
 *
 * Приоритета среди этих полей нет: он выводится из действия. Отказы, которые ведущий
 * обязан увидеть словами, проверяются здесь же — падать редактору не на чем.
 */
class RoleEditorViewModelTest {

    // Words read from values-ru/ by key — the view model takes
    // them from the caller now, the same shape `ArchiveViewModelTest`'s `words` already draws.
    private val words = testRoleWords()

    private val builtIn = RoleCatalog.builtIn()

    private val guard = Role(
        id = RoleId("guard"),
        name = "Сторож",
        faction = Faction.RED,
        abilities = emptyList(),
        passive = Passive.NONE,
        wakeOrder = 55,
        builtIn = false,
    )

    private suspend fun editor(roles: FakeCustomRoleRepository = FakeCustomRoleRepository()) =
        RoleEditorViewModel(roles, words).also { it.refresh(builtIn) }

    private fun RoleEditorViewModel.draftNow(): RoleDraft = assertNotNull(draft, "форма закрыта")

    @Test
    fun `a pending delete cannot remove a newer custom role`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val vm = editor(roles)
        val replacement = guard.copy(name = "Later")
        roles.save(replacement)
        assertFalse(vm.delete(guard))
        assertEquals(listOf(replacement), editor(roles).state.custom)
        assertNotNull(vm.state.error)
    }

    @Test
    fun `a pending revert cannot remove a newer override`() = runTest {
        val roles = FakeCustomRoleRepository()
        val first = builtIn.role(BuiltInRoles.SHERIFF).copy(name = "First")
        roles.save(first)
        val vm = editor(roles)
        val replacement = first.copy(name = "Later")
        roles.save(replacement)
        assertFalse(vm.revert(first))
        assertEquals(replacement, roles.catalog(builtIn).role(first.id))
        assertNotNull(vm.state.error)
    }

    @Test
    fun `failed removal keeps the list intact and propagates cancellation`() = runTest {
        val storage = FakeCustomRoleRepository()
        storage.save(guard)
        var failure: Exception = android.database.sqlite.SQLiteException("write failed")
        val roles = object : CustomRoleRepository by storage {
            override suspend fun deleteIfUnchanged(role: Role): Boolean = throw failure
        }
        val vm = RoleEditorViewModel(roles, words)
        vm.refresh(builtIn)
        assertFalse(vm.delete(guard))
        assertNotNull(vm.state.error)
        failure = CancellationException("screen left")
        assertFailsWith<CancellationException> { vm.delete(guard) }
        assertEquals(listOf(guard), editor(storage).state.custom)
    }

    @Test
    fun `a failed transaction leaves the editor open for retry and cancellation propagates`() = runTest {
        val storage = FakeCustomRoleRepository()
        var failure: Exception? = android.database.sqlite.SQLiteException("storage unavailable")
        val roles = object : CustomRoleRepository by storage {
            override suspend fun saveEdit(role: Role, original: Role?): Boolean {
                failure?.let { throw it }
                return storage.saveEdit(role, original)
            }
        }
        val vm = RoleEditorViewModel(roles, words)
        vm.refresh(builtIn)
        vm.create()
        val draft = vm.draftNow().withName("Example")
        vm.change(draft)
        assertFalse(vm.save())
        assertNotNull(vm.state.error)
        assertEquals(draft, vm.draft)
        failure = CancellationException("screen left")
        assertFailsWith<CancellationException> { vm.save() }
        failure = null
        assertTrue(vm.save())
        assertEquals(1, storage.saves)
    }

    @Test
    fun `a restored custom draft cannot become a built-in override`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val old = editor(roles)
        old.edit(guard)
        val restored = editor(roles)
        restored.restoreDraft(old.draftNow().copy(builtInOrigin = true), old.sourceVersion, guard.id.value, true)
        assertFalse(restored.save())
        assertEquals(listOf(guard), editor(roles).state.custom)
    }

    @Test
    fun `a restored rename cannot remove a newer source`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val old = editor(roles)
        old.edit(guard)
        val rename = old.draftNow().withId("next")
        val replacement = guard.copy(name = "Replacement")
        roles.save(replacement)
        val fresh = editor(roles)
        fresh.restoreDraft(rename, old.sourceVersion, guard.id.value, custom = true)
        assertFalse(fresh.save())
        assertEquals(listOf(replacement), editor(roles).state.custom)
    }

    @Test
    fun `a restored edit must match the role requested by the activity`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val old = editor(roles)
        old.edit(guard)
        val fresh = editor(roles)
        fresh.restoreDraft(old.draftNow().withId("next"), old.sourceVersion, "other", custom = true)
        assertFalse(fresh.save())
        assertEquals(listOf(guard), editor(roles).state.custom)
    }

    @Test
    fun `restoring an unchanged custom source permits a rename`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val old = editor(roles)
        old.edit(guard)
        val fresh = editor(roles)
        fresh.restoreDraft(old.draftNow().withId("next"), old.sourceVersion, guard.id.value, custom = true)
        assertTrue(fresh.save())
        assertEquals("next", editor(roles).state.custom.single().id.value)
    }

    @Test
    fun `a legacy collision keeps the custom editor reachable`() = runTest {
        val roles = FakeCustomRoleRepository()
        val legacy = guard.copy(id = BuiltInRoles.SHERIFF)
        roles.implant(legacy)
        val state = editor(roles).state
        assertEquals(legacy, state.requestedRole(legacy.id, custom = true))
        assertEquals(builtIn.role(legacy.id), state.requestedRole(legacy.id, custom = false))
    }

    @Test
    fun `a legacy role and its built-in namesake have distinct list keys`() {
        val legacy = guard.copy(id = BuiltInRoles.SHERIFF)
        assertTrue(roleRowKey(legacy) != roleRowKey(builtIn.role(legacy.id)))
    }

    @Test
    fun `editing a custom role in place still saves`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val vm = editor(roles)
        vm.edit(guard)
        vm.change(vm.draftNow().withName("Updated"))
        assertTrue(vm.save())
        assertEquals("Updated", editor(roles).state.custom.single().name)
    }

    @Test
    fun `creating a role cannot overwrite another custom role`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val vm = editor(roles)
        vm.create()
        vm.change(vm.draftNow().withName("New").withId(guard.id.value))
        assertFalse(vm.save())
        assertNotNull(vm.state.error)
        assertNotNull(vm.draft)
        assertEquals(listOf(guard), editor(roles).state.custom)
    }

    @Test
    fun `renaming onto another custom id preserves both originals`() = runTest {
        val roles = FakeCustomRoleRepository()
        val second = guard.copy(id = RoleId("second"), name = "Second")
        roles.save(guard)
        roles.save(second)
        val vm = editor(roles)
        vm.edit(second)
        vm.change(vm.draftNow().withId(guard.id.value))
        assertFalse(vm.save())
        assertEquals(setOf(guard, second), editor(roles).state.custom.toSet())
    }

    @Test
    fun `a role with no abilities saves — the civilian is exactly that`() = runTest {
        val vm = editor()
        vm.create()
        vm.change(vm.draftNow().withName("Сторож"))

        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")

        val saved = vm.state.custom.single()
        assertEquals("Сторож", saved.name)
        assertEquals(emptyList(), saved.abilities)
        assertNull(vm.draft, "сохранённая роль закрывает форму")
    }

    @Test
    fun `a check that shows nothing cannot be saved`() = runTest {
        val vm = editor()
        vm.create()
        vm.change(vm.draftNow().withName("Провидица").addAbility())
        vm.change(vm.draftNow().withAbility(0, AbilityDraft(action = ActionKind.CHECK, reveals = null)))

        assertEquals(
            words.problemCheckWithoutReveals,
            vm.draftNow().problem(words),
        )
        assertFalse(vm.save())
        assertTrue(vm.state.custom.isEmpty(), "неисправная роль в библиотеку не попала")
        assertNotNull(vm.draft, "форма остаётся открытой — отказ это не потеря работы")
    }

    @Test
    fun `the same check with reveals saves`() = runTest {
        val vm = editor()
        vm.create()
        vm.change(vm.draftNow().withName("Провидица").addAbility())
        vm.change(
            vm.draftNow().withAbility(0, AbilityDraft(action = ActionKind.CHECK, reveals = Reveals.FACTION)),
        )

        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")
        assertEquals(Reveals.FACTION, vm.state.custom.single().abilities.single().reveals)
    }

    /**
     * This id clash is now caught by `RoleDraft.problem` itself —
     * `RoleDraft.kt`'s `idTakenByBuiltIn` mirrors `CustomRoleRepository.kt:65` — so it never
     * reaches `roles.save` at all. `saves == 0` is the proof: a refusal caught here and a
     * refusal caught by `:data` both leave the same words on screen, and only the counter
     * tells them apart.
     *
     * The refusal is checked on structure — the id it refuses must appear in the words shown —
     * rather than by comparing `vm.state.error` with a second, independently-taken
     * `words.problemIdTakenTemplate.format("sheriff")`: that would compare `RoleDraft.problem`'s
     * own formula with itself and stay green even if the template lost its `%1$s` slot;
     * `RoleIdRefusalTest` proves that arity against the resource files instead.
     */
    @Test
    fun `an id a built-in role already holds is refused in words, not in a crash`() = runTest {
        val roles = FakeCustomRoleRepository()
        val vm = editor(roles)
        vm.create()
        vm.change(vm.draftNow().withName("Мой шериф").withId("sheriff"))

        assertFalse(vm.save())

        assertEquals(0, roles.saves, "the form must refuse before reaching the repository")
        val error = assertNotNull(vm.state.error, "the refusal must be words, not a crash")
        assertTrue("sheriff" in error, "the refusal must name the id it refuses: $error")
        assertNotNull(vm.draft, "the form stays open")
        assertEquals("Sheriff", vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }.name)
    }

    @Test
    fun `a built-in role cannot be deleted`() = runTest {
        val vm = editor()
        val sheriff = vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }

        assertFalse(vm.delete(sheriff))

        assertNotNull(vm.state.error)
        assertTrue(vm.state.builtIn.any { it.id == BuiltInRoles.SHERIFF }, "встроенная роль на месте")
    }

    @Test
    fun `a custom role can be deleted`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.save(guard)
        val vm = editor(roles)

        assertTrue(vm.delete(vm.state.custom.single()))
        assertTrue(vm.state.custom.isEmpty())
    }

    /**
     * Копию заводят из открытой карточки роли, а не из строки списка, и копируется то, что
     * на экране: ведущий правит форму, жмёт «Завести копию» и получает новую роль с этими
     * правками. Оригинал на диске при этом не меняется — иначе «копия» тихо стала бы
     * «сохранить и разветвить».
     */
    @Test
    fun `a copy made from the open card carries the unsaved edits and leaves the original alone`() = runTest {
        val vm = editor()
        val sheriff = vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }

        vm.edit(sheriff)
        vm.change(vm.draftNow().withName("Комиссар"))

        // Ровно то, что делает экран: копия снимается с черновика, а не с сохранённой роли.
        vm.duplicate(vm.draftNow().toRole())

        assertEquals("Комиссар", vm.draftNow().name, "копия не унесла правку с экрана")
        assertNull(vm.draftNow().editing, "копия обязана быть новой ролью, а не правкой старой")
        assertTrue(vm.draftNow().id != "sheriff", "копия не может занять идентификатор оригинала")

        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")
        assertEquals("Комиссар", vm.state.custom.single().name)
        assertEquals(
            "Sheriff",
            vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }.name,
            "оригинал переименовался вслед за копией",
        )
    }

    @Test
    fun `a built-in role can be copied, and the copy is editable`() = runTest {
        val vm = editor()
        val sheriff = vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }

        vm.duplicate(sheriff)
        assertEquals("Sheriff", vm.draftNow().name)
        assertTrue(vm.draftNow().id != "sheriff", "копия не может занять идентификатор оригинала")

        vm.change(vm.draftNow().withName("Комиссар"))
        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")

        val copy = vm.state.custom.single()
        assertEquals("Комиссар", copy.name)
        assertEquals(sheriff.abilities, copy.abilities, "копия унесла способности оригинала")
        assertFalse(copy.builtIn, "копия встроенной роли встроенной не становится")

        vm.edit(copy)
        vm.change(vm.draftNow().withFaction(Faction.BLACK))
        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")

        assertEquals(Faction.BLACK, vm.state.custom.single().faction)
        assertEquals(1, vm.state.custom.size, "правка не заводит вторую роль")
    }

    /**
     * Встроенная роль правится напрямую: владелец просит менять «Шерифа», а не разводить
     * «Шериф» и «Мой шериф». Правило каталога при этом не нарушено — удалить роль по-прежнему нельзя,
     * рядом с изменённой всегда стоит возврат.
     */
    @Test
    fun `a built-in role opens for editing and the change sticks`() = runTest {
        val roles = FakeCustomRoleRepository()
        val vm = editor(roles)
        val sheriff = vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }

        vm.edit(sheriff)
        vm.change(vm.draftNow().withName("Комиссар"))
        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")

        assertEquals("Комиссар", vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }.name)
        assertTrue(BuiltInRoles.SHERIFF in vm.state.overridden, "список обязан сказать, что роль изменена")
        assertTrue(vm.state.custom.isEmpty(), "перекрытие не переезжает в «Ваши роли»")
        assertEquals(21, roles.catalog(builtIn).all.size, "перекрытие не заводит лишнюю роль")
        assertEquals("Комиссар", roles.catalog(builtIn).role(BuiltInRoles.SHERIFF).name)
    }

    @Test
    fun `taking the original back returns the built-in role`() = runTest {
        val roles = FakeCustomRoleRepository()
        val vm = editor(roles)
        vm.edit(vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF })
        vm.change(vm.draftNow().withName("Комиссар"))
        vm.save()

        assertTrue(vm.revert(vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }))

        assertEquals("Sheriff", vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }.name)
        assertTrue(vm.state.overridden.isEmpty())
        assertEquals("Sheriff", roles.catalog(builtIn).role(BuiltInRoles.SHERIFF).name)
    }

    @Test
    fun `an untouched built-in role has nothing to take back`() = runTest {
        val vm = editor()

        assertFalse(vm.revert(vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }))
    }

    /**
     * Перекрытие узнаётся по служебному имени встроенной роли. Сменить его — перестать
     * перекрывать, то есть завести вторую роль вместо правки первой: для этого есть «Копия».
     */
    @Test
    fun `the service name of an override cannot be retyped`() = runTest {
        val vm = editor()
        vm.edit(vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF })

        vm.change(vm.draftNow().withId("my-sheriff"))

        assertEquals("sheriff", vm.draftNow().id)
    }

    @Test
    fun `a copy of a built-in role is a role of its own, not an override`() = runTest {
        val roles = FakeCustomRoleRepository()
        val vm = editor(roles)
        vm.duplicate(vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF })
        vm.change(vm.draftNow().withName("Комиссар"))

        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")

        assertFalse(vm.state.custom.single().builtIn, "копия встроенной роли перекрытием не становится")
        assertTrue(vm.state.overridden.isEmpty())
        assertEquals("Sheriff", vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }.name)
    }

    @Test
    fun `an overridden built-in role still cannot be deleted`() = runTest {
        val vm = editor()
        vm.edit(vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF })
        vm.change(vm.draftNow().withName("Комиссар"))
        vm.save()

        assertFalse(vm.delete(vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }))

        assertNotNull(vm.state.error)
        assertTrue(vm.state.builtIn.any { it.id == BuiltInRoles.SHERIFF }, "встроенная роль на месте")
    }

    /** Список говорит о правке словом, а не только кнопкой: строка роли называет её изменённой. */
    @Test
    fun `the list line says the role was changed`() = runTest {
        val vm = editor()
        val sheriff = vm.state.builtIn.single { it.id == BuiltInRoles.SHERIFF }

        assertFalse(words.changedMarker in describe(sheriff, words, testFactionWords(), changed = false))
        assertTrue(words.changedMarker in describe(sheriff, words, testFactionWords(), changed = true))
    }

    @Test
    fun `an empty feminine form is not an error`() = runTest {
        val vm = editor()
        vm.create()
        vm.change(vm.draftNow().withName("Сторож"))

        assertNull(vm.draftNow().problem(words), "«шериф» женского рода не имеет, и это не претензия")
        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")
        assertNull(vm.state.custom.single().nameFeminine, "пустая форма едет в базу как «её нет»")
    }

    @Test
    fun `the saved role gets its priority from the action, though nobody typed one`() = runTest {
        val vm = editor()
        vm.create()
        vm.change(vm.draftNow().withName("Сторож").addAbility())
        vm.change(vm.draftNow().withAbility(0, AbilityDraft(action = ActionKind.PROTECT_NIGHT)))

        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")
        assertEquals(Priority.PROTECT, vm.state.custom.single().abilities.single().priority)
    }

    /**
     * Роль, которую каталог отбросил, потому что её идентификатор заняла встроенная.
     * Список обязан её показать: она не потеряна, она не играет.
     */
    @Test
    fun `a role clashing with a built-in id is listed as idle, not hidden`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.implant(guard.copy(id = BuiltInRoles.SHERIFF, name = "Мой шериф"))
        val vm = editor(roles)

        assertEquals(listOf("Мой шериф"), vm.state.custom.map { it.name })
        assertTrue(BuiltInRoles.SHERIFF in vm.state.idle, "роль стоит в стороне от игры")
    }

    @Test
    fun `renaming the clashing id puts the role back in play`() = runTest {
        val roles = FakeCustomRoleRepository()
        roles.implant(guard.copy(id = BuiltInRoles.SHERIFF, name = "Мой шериф"))
        val vm = editor(roles)

        vm.edit(vm.state.custom.single())
        vm.change(vm.draftNow().withId("my-sheriff"))
        assertTrue(vm.save(), vm.state.error ?: "отказано без причины")

        assertTrue(vm.state.idle.isEmpty())
        assertEquals(
            listOf("my-sheriff"),
            vm.state.custom.map { it.id.value },
            "старая запись снята: правка идентификатора — не заведение второй роли",
        )
        assertTrue(roles.catalog(builtIn).contains(RoleId("my-sheriff")), "роль доехала до каталога")
    }
}
