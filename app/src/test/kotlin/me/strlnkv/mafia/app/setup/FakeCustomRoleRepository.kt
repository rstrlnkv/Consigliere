package me.strlnkv.mafia.app.setup

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import me.strlnkv.mafia.data.CustomRoleRepository
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RoleValidator

/**
 * Тестовый двойник [CustomRoleRepository]. Robolectric не нужен: правила («роль обязана
 * быть исправной», «идентификатор встроенной занят») повторяют `RoomCustomRoleRepository`
 * ровно настолько, чтобы проверять сборку каталога, а не саму базу под ним.
 */
class FakeCustomRoleRepository : CustomRoleRepository {

    private val saved = MutableStateFlow<Map<RoleId, Role>>(emptyMap())

    /**
     * How many times [save] was entered — counted before any `require`, so a caller can prove
     * a refusal caught earlier (the screen's own `RoleDraft.problem`)
     * never reached this door at all, rather than merely reaching it and being turned away.
     */
    var saves: Int = 0
        private set

    override fun observeAll(): Flow<List<Role>> = MutableStateFlow(saved.value.values.toList())

    /**
     * Перекрытие (`builtIn = true`) и своя роль (`builtIn = false`) разводятся так же,
     * как в `RoomCustomRoleRepository`: у первого идентификатор обязан принадлежать
     * встроенной роли, у второй — быть свободным. Двойник, забывший это различие,
     * разрешал бы редактору то, чего база не примет.
     */
    override suspend fun save(role: Role) {
        saves++
        require(RoleValidator.validate(role).isEmpty()) { "The role is broken" }
        val builtIn = RoleCatalog.builtIn().contains(role.id)
        if (role.builtIn) {
            require(builtIn) { "Nothing to override: there is no built-in role ${role.id.value}" }
        } else {
            require(!builtIn) { "The id ${role.id.value} is taken by a built-in role" }
        }
        saved.value = saved.value + (role.id to role)
    }

    override suspend fun saveEdit(role: Role, original: Role?): Boolean {
        if (original != null && saved.value[original.id] != original) return false
        if (original?.id != role.id && role.id in saved.value) return false
        save(role)
        if (original != null && original.id != role.id) delete(original.id)
        return true
    }

    override suspend fun deleteIfUnchanged(role: Role): Boolean {
        if (saved.value[role.id] != role) return false
        delete(role.id)
        return true
    }

    override suspend fun delete(id: RoleId) {
        saved.value = saved.value - id
    }

    /**
     * Встроенная роль выигрывает, спорная не играет и из базы не пропадает — ровно как
     * в `RoomCustomRoleRepository`. Без этой строки двойник обещал бы каталогу больше,
     * чем настоящий репозиторий: `withCustom` на спорной роли бросает, и «Новая партия»
     * умерла бы навсегда.
     */
    override suspend fun catalog(builtIn: RoleCatalog): RoleCatalog {
        val (overrides, custom) = saved.value.values.partition { it.builtIn }
        return builtIn
            .withOverrides(overrides.filter { builtIn.contains(it.id) })
            .withCustom(custom.filterNot { builtIn.contains(it.id) })
    }

    /**
     * Запись, обошедшая [save], — как строка, положенная в базу мимо репозитория.
     * Так туда попадёт роль, чей идентификатор займёт встроенная роль будущей сборки:
     * сегодня `save` такую не пустит, а завтра она уже лежит.
     */
    fun implant(role: Role) {
        saved.value = saved.value + (role.id to role)
    }
}
