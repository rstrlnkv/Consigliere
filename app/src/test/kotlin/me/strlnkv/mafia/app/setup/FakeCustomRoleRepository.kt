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

    override suspend fun save(role: Role) {
        require(RoleValidator.validate(role).isEmpty()) { "Роль неисправна" }
        require(!RoleCatalog.builtIn().contains(role.id)) {
            "Идентификатор ${role.id.value} занят встроенной ролью"
        }
        saved.value = saved.value + (role.id to role.copy(builtIn = false))
    }

    override suspend fun delete(id: RoleId) {
        saved.value = saved.value - id
    }

    override suspend fun roleById(id: RoleId): Role? = saved.value[id]

    override suspend fun catalog(): RoleCatalog =
        RoleCatalog.builtIn().withCustom(saved.value.values.toList())
}
