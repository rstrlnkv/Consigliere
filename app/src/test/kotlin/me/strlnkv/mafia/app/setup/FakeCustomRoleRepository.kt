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

    override fun observeAll(): Flow<List<Role>> = MutableStateFlow(saved.value.values.toList())

    /**
     * Перекрытие (`builtIn = true`) и своя роль (`builtIn = false`) разводятся так же,
     * как в `RoomCustomRoleRepository`: у первого идентификатор обязан принадлежать
     * встроенной роли, у второй — быть свободным. Двойник, забывший это различие,
     * разрешал бы редактору то, чего база не примет.
     */
    override suspend fun save(role: Role) {
        require(RoleValidator.validate(role).isEmpty()) { "Роль неисправна" }
        val builtIn = RoleCatalog.builtIn().contains(role.id)
        if (role.builtIn) {
            require(builtIn) { "Перекрывать нечего: встроенной роли ${role.id.value} нет" }
        } else {
            require(!builtIn) { "Идентификатор ${role.id.value} занят встроенной ролью" }
        }
        saved.value = saved.value + (role.id to role)
    }

    override suspend fun delete(id: RoleId) {
        saved.value = saved.value - id
    }

    override suspend fun roleById(id: RoleId): Role? = saved.value[id]

    /**
     * Встроенная роль выигрывает, спорная не играет и из базы не пропадает — ровно как
     * в `RoomCustomRoleRepository`. Без этой строки двойник обещал бы каталогу больше,
     * чем настоящий репозиторий: `withCustom` на спорной роли бросает, и «Новая партия»
     * умерла бы навсегда.
     */
    override suspend fun catalog(): RoleCatalog {
        val builtIn = RoleCatalog.builtIn()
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
