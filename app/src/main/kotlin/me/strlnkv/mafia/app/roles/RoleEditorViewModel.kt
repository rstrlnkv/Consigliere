package me.strlnkv.mafia.app.roles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import me.strlnkv.mafia.data.CustomRoleRepository
import me.strlnkv.mafia.engine.Role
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
 */
data class RolesUiState(
    val custom: List<Role> = emptyList(),
    val builtIn: List<Role> = emptyList(),
    val idle: Set<RoleId> = emptySet(),
    val error: String? = null,
)

/**
 * Экран 13 из §10: форма по полям `Role`, до двух способностей.
 *
 * Отказы приходят от `CustomRoleRepository` — того же фасада, который решает, чему попадать
 * в базу. Редактор их не повторяет, а пересказывает: вторая копия правил разошлась бы
 * с первой молча, и разошлась бы именно в тот день, когда правило поменяют.
 */
class RoleEditorViewModel(private val roles: CustomRoleRepository) {

    var state: RolesUiState by mutableStateOf(RolesUiState())
        private set

    /** Открытая форма. `null` — ведущий смотрит список. */
    var draft: RoleDraft? by mutableStateOf(null)
        private set

    suspend fun refresh() {
        val catalog = roles.catalog()
        val custom = roles.observeAll().first()
        state = state.copy(
            custom = custom,
            builtIn = catalog.all.filter { it.builtIn },
            idle = custom.map { it.id }.filter { catalog.contains(it) && catalog.role(it).builtIn }.toSet(),
            error = null,
        )
    }

    /** «Завести роль»: чистая форма, красная, без способностей — как мирный. */
    fun create() {
        state = state.copy(error = null)
        draft = RoleDraft()
    }

    fun edit(role: Role) {
        state = state.copy(error = null)
        draft = RoleDraft.of(role)
    }

    /**
     * Встроенную роль нельзя удалить, но можно скопировать и править копию — этим и живёт
     * §8 вместе с конструктором: «свой шериф» заводится не с чистого листа.
     *
     * Служебное имя копии заведомо свободно: копия по смыслу повторяет оригинал, и
     * упереться в занятое имя ведущий должен только тогда, когда занял его сам.
     */
    fun duplicate(role: Role) {
        state = state.copy(error = null)
        draft = RoleDraft.of(role).copy(editing = null, id = freeId(role.id.value))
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
        val problem = current.problem
        if (problem != null) {
            state = state.copy(error = problem)
            return false
        }

        try {
            roles.save(current.toRole())
        } catch (invalid: IllegalArgumentException) {
            // Фасад отвергает то, чего форма не предусмотрела — занятый идентификатор
            // прежде всего. Это отказ, а не падение: экран показывает причину словами.
            state = state.copy(error = invalid.message ?: "Роль сохранить не удалось")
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

    /** Возвращает, удалилось ли. Встроенная роль не удаляется — и говорит об этом. */
    suspend fun delete(role: Role): Boolean {
        if (role.builtIn) {
            state = state.copy(error = "«${role.name}» — встроенная роль, её нельзя удалить. Скопируйте её и правьте копию")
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
