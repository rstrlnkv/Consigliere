package me.strlnkv.mafia.app.roles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.app.common.reasonOf
import me.strlnkv.mafia.data.CustomRoleRepository
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId

/**
 * Библиотека ролей глазами ведущего.
 *
 * `custom` — то, что лежит в его базе, `builtIn` — то, что принесла сборка. Разделены они
 * не для красоты: встроенную роль удалить нельзя, самодельную можно, и список обязан
 * говорить об этом до нажатия, а не после.
 *
 * `idle` — самодельные роли, которые каталог отбросил, потому что их идентификатор занят
 * встроенной. Они не потеряны и не удалены: запись цела, ведущий видит её в списке
 * и даёт ей другое служебное имя. Молча потерять роль ведущего так же неправильно,
 * как уронить экран.
 *
 * `overridden` — встроенные роли, которых ведущий поправил. В `builtIn` они стоят уже
 * с его полями, и без этого множества список не отличил бы правленого шерифа от того,
 * что принесла сборка. Правка встроенной роли обратима всегда, но сказать об этом
 * должен список, а не память ведущего.
 */
data class RolesUiState(
    val custom: List<Role> = emptyList(),
    val builtIn: List<Role> = emptyList(),
    val idle: Set<RoleId> = emptySet(),
    val overridden: Set<RoleId> = emptySet(),
    val error: String? = null,
)

/**
 * Экран 13: форма по полям `Role`, до двух способностей ([[what-computes-what#The role catalogue]]).
 *
 * Отказы приходят от `CustomRoleRepository` — того же фасада, который решает, чему попадать
 * в базу. Редактор их не повторяет, а пересказывает: вторая копия правил разошлась бы
 * с первой молча, и разошлась бы именно в тот день, когда правило поменяют.
 */
class RoleEditorViewModel(
    private val roles: CustomRoleRepository,
    /**
     * Words this view model has no `Context` to resolve — Task 19, Stage 3: resolved once by
     * the composable caller ([RoleEditorActivity]/[RolesActivity]) and handed down, the same
     * shape [me.strlnkv.mafia.app.archive.ArchiveViewModel]'s `words` already draws.
     */
    private val words: RoleWords,
) {

    var state: RolesUiState by mutableStateOf(RolesUiState())
        private set

    /** Открытая форма. `null` — ведущий смотрит список. */
    var draft: RoleDraft? by mutableStateOf(null)
        private set

    /**
     * Язык встроенного каталога — снимок, взятый на первый [refresh] и переживающий все
     * последующие. Экран передаёт его один раз, при открытии; ходы вроде [save] или
     * [delete] зовут [refresh] без довода и получают тот же язык, а не решают его заново.
     */
    private var builtIn: RoleCatalog = RoleCatalog.builtIn()

    /**
     * Записи библиотеки делятся по тому же признаку, по какому их различает
     * `CustomRoleRepository`: `builtIn = true` — перекрытие встроенной роли, оно живёт
     * в разделе встроенных и помечается изменённым; `builtIn = false` — своя роль.
     *
     * [builtIn] несёт язык каталога: `:app` собирает его из ресурсов
     * (`me.strlnkv.mafia.app.common.roleNamePack`) и передаёт сюда снимком, потому что решать
     * это должен экран, а не `CustomRoleRepository` (у него нет `Resources`). Довод обязателен
     * только на первый вызов; ходы экрана зовут перегрузку без довода, чтобы не решать язык
     * заново на каждом сохранении.
     */
    suspend fun refresh(builtIn: RoleCatalog) {
        this.builtIn = builtIn
        val catalog = roles.catalog(builtIn)
        val stored = roles.observeAll().first()
        val custom = stored.filterNot { it.builtIn }
        state = state.copy(
            custom = custom,
            builtIn = catalog.all.filter { it.builtIn },
            idle = custom.map { it.id }.filter { catalog.contains(it) && catalog.role(it).builtIn }.toSet(),
            overridden = catalog.overridden,
            error = null,
        )
    }

    /** Тот же ход, языком последнего [refresh] — им зовут себя [save], [delete] и [revert]. */
    private suspend fun refresh() = refresh(builtIn)

    /** «Завести роль»: чистая форма, красная, без способностей — как мирный. */
    /** Форма, поднятая из сохранённого состояния после пересоздания активности. */
    fun restoreDraft(saved: RoleDraft) {
        state = state.copy(error = null)
        draft = saved
    }

    fun create() {
        state = state.copy(error = null)
        draft = RoleDraft()
    }

    fun edit(role: Role) {
        state = state.copy(error = null)
        draft = RoleDraft.of(role)
    }

    /**
     * Копия — не перекрытие: она заводит новую роль рядом с оригиналом, а не заменяет его.
     * Встроенную роль теперь можно править и напрямую ([edit]), но копия осталась —
     * «свой шериф вдобавок к обычному» и «другой обычный шериф» это разные желания.
     *
     * Служебное имя копии заведомо свободно: копия по смыслу повторяет оригинал, и
     * упереться в занятое имя ведущий должен только тогда, когда занял его сам.
     */
    fun duplicate(role: Role) {
        state = state.copy(error = null)
        draft = RoleDraft.of(role)
            .copy(editing = null, id = freeId(role.id.value), builtInOrigin = false)
    }

    fun change(next: RoleDraft) {
        draft = next
    }

    fun dismiss() {
        draft = null
    }

    /**
     * Возвращает, сохранилось ли. Отказ не закрывает форму: ведущий заполнял её руками,
     * и терять эту работу ради сообщения об ошибке нельзя.
     */
    suspend fun save(): Boolean {
        val current = draft ?: return false
        val problem = current.problem(words)
        if (problem != null) {
            state = state.copy(error = problem)
            return false
        }

        try {
            roles.save(current.toRole())
        } catch (invalid: IllegalArgumentException) {
            // The facade refuses what the form did not foresee — a fault `problem` above did not
            // catch. This is a rare, English `:data` refusal (`CustomRoleRepository.kt:63,68`
            // are unreachable from the screen; the taken-id case is caught by `problem` now),
            // and it stands inside the same localized wrapper every other refusal does
            // (Task 19, Stage 5, part B): `invalid.message` never reaches the screen bare.
            state = state.copy(
                error = words.roleSaveFailedTemplate.format(reasonOf(invalid, words.refusalReasonUnknown)),
            )
            return false
        }

        // Служебное имя правится — значит, старая запись больше не нужна. Снимается она
        // после удачной записи новой, а не до: иначе неудача стоила бы ведущему роли.
        val was = current.editing
        if (was != null && was.value != current.id) roles.delete(was)

        draft = null
        refresh()
        return true
    }

    /**
     * Возвращает, удалилось ли. Встроенная роль не удаляется — и говорит об этом.
     *
     * Правило ([[what-computes-what#The role catalogue]]) держится ровно здесь: править встроенную роль можно, удалять — нет. Правленую
     * возвращают [revert], а не сносят: снять перекрытие и потерять роль — разные исходы.
     */
    suspend fun delete(role: Role): Boolean {
        if (role.builtIn) {
            val way = if (role.id in state.overridden) words.revertHint else words.editOrCopyHint
            state = state.copy(error = String.format(words.builtInDeleteRefusalTemplate, role.name, way))
            return false
        }
        roles.delete(role.id)
        refresh()
        return true
    }

    /**
     * Вернуть исходную встроенную роль: перекрытие снимается, оригинал возвращается
     * из сборки. Возвращает, было ли что снимать — нетронутую роль возвращать не к чему.
     */
    suspend fun revert(role: Role): Boolean {
        if (role.id !in state.overridden) {
            state = state.copy(error = null)
            return false
        }
        roles.delete(role.id)
        refresh()
        return true
    }

    private fun freeId(base: String): String {
        val taken = (state.builtIn + state.custom).map { it.id.value }.toSet()
        if (base !in taken) return base
        return generateSequence(2) { it + 1 }.map { "$base-$it" }.first { it !in taken }
    }
}

/**
 * Кто просыпается вплотную до и сразу после этой ступени. Порядок пробуждения — число,
 * но ведущему важно не оно, а соседи: между путаной и мафией или после доктора.
 */
fun wakeNeighbours(order: Int, catalog: List<Role>): Pair<Role?, Role?> {
    val waking = catalog.filter { it.abilities.isNotEmpty() }.sortedBy { it.wakeOrder }
    return waking.lastOrNull { it.wakeOrder < order } to waking.firstOrNull { it.wakeOrder > order }
}
