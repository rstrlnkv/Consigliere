package me.strlnkv.mafia.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RoleValidator

interface CustomRoleRepository {
    fun observeAll(): Flow<List<Role>>
    suspend fun save(role: Role)
    suspend fun delete(id: RoleId)

    /**
     * Одна роль по идентификатору, или null — как для отсутствующей, так и для той,
     * что эта сборка не может разобрать. Редактору нужна одна запись, а не фильтр по списку.
     */
    suspend fun roleById(id: RoleId): Role?

    /** Встроенные роли плюс самодельные. Это и есть каталог, которым играют. */
    suspend fun catalog(): RoleCatalog
}

internal class RoomCustomRoleRepository(private val dao: CustomRoleDao) : CustomRoleRepository {

    override fun observeAll(): Flow<List<Role>> = dao.observeAll().map { rows -> rows.mapNotNull(::decodeOrNull) }

    override suspend fun save(role: Role) {
        // Роль, которую движок не выразит, не должна доживать до стола: RosterValidator
        // поймает её при сборке состава, но лучше не пустить её в базу вовсе.
        val faults = RoleValidator.validate(role)
        require(faults.isEmpty()) { "Роль неисправна: $faults" }
        require(!RoleCatalog.builtIn().contains(role.id)) {
            "Идентификатор ${role.id.value} занят встроенной ролью"
        }

        val stored = role.copy(builtIn = false)
        dao.upsert(CustomRoleEntity(stored.id.value, RoleJson.encode(stored)))
    }

    override suspend fun delete(id: RoleId) = dao.delete(id.value)

    override suspend fun roleById(id: RoleId): Role? = dao.byId(id.value)?.let(::decodeOrNull)

    /**
     * Спорную роль каталог отбрасывает, а не наследует её отказ.
     *
     * `RoleCatalog.withCustom` бросает, когда самодельная роль заняла идентификатор
     * встроенной, и правильно делает: §8 обещает, что встроенную роль нельзя подменить.
     * Но отказ этот — про каталог, а не про экран. `save` такую роль сегодня не пустит;
     * заведёт её будущая сборка, добавив встроенную роль с идентификатором, который
     * ведущий уже занял своим. Тогда запись, давно лежащая в базе, начала бы ронять
     * «Новую партию» — единственную дорогу к столу, без обхода.
     *
     * Поэтому встроенная роль выигрывает, а спорная просто не играет. Из базы она при этом
     * **не удаляется**: ведущий увидит её в списке ролей и переименует. Молча потерять
     * роль ведущего так же неправильно, как уронить экран.
     */
    override suspend fun catalog(): RoleCatalog {
        val builtIn = RoleCatalog.builtIn()
        return builtIn.withCustom(dao.all().mapNotNull(::decodeOrNull).filterNot { builtIn.contains(it.id) })
    }

    /** Роль, записанную сборкой с незнакомой способностью, лучше не показать, чем не дать начать партию. */
    private fun decodeOrNull(entity: CustomRoleEntity): Role? =
        runCatching { RoleJson.decode(entity.json) }.getOrNull()
}
