package me.strlnkv.mafia.data

import java.security.MessageDigest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RoleValidator

/**
 * Библиотека ролей ведущего. Хранит две разные вещи под одной крышей, и различает их
 * по `Role.builtIn` сохраняемой роли:
 *
 * - `builtIn = false` — своя роль. Её идентификатор обязан быть свободен.
 * - `builtIn = true` — **перекрытие** встроенной: та же роль, поправленная ведущим.
 *   Идентификатор обязан принадлежать встроенной роли, иначе перекрывать нечего.
 *
 * Флаг — заявленное намерение, а не подсказка. Без него «правлю встроенного шерифа»
 * и «завожу свою роль, случайно назвав её sheriff» были бы одним вызовом, и вторая
 * однажды молча заместила бы первую.
 */
interface CustomRoleRepository {
    fun observeAll(): Flow<List<Role>>
    suspend fun save(role: Role)
    /** Null expects a free id. Otherwise the opened role must still own its row. */
    suspend fun saveEdit(role: Role, original: Role?): Boolean

    /** Своя роль удаляется совсем; перекрытие снимается, и встроенная роль возвращается. */
    suspend fun delete(id: RoleId)
    suspend fun deleteIfUnchanged(role: Role): Boolean

    /**
     * Встроенные роли плюс самодельные. Это и есть каталог, которым играют.
     *
     * [builtIn] comes from the caller rather than being built here: `:data` cannot see
     * `android.*` and has no business choosing which language the catalogue speaks — that is
     * `:app`'s decision, made by reading resources (`me.strlnkv.mafia.app.common.RoleNamePack`).
     * A localised name is not an override: [RoleCatalog.withOverrides] below applies on top of
     * [builtIn] as given, and does not confuse the role's language with the host's edit.
     */
    suspend fun catalog(builtIn: RoleCatalog): RoleCatalog
}

/** Opaque saved-state check. No second copy of the role goes into the activity bundle. */
fun roleEditVersion(role: Role): String =
    MessageDigest.getInstance("SHA-256").digest(RoleJson.encode(role).toByteArray()).joinToString("") { "%02x".format(it) }

internal class RoomCustomRoleRepository(private val dao: CustomRoleDao) : CustomRoleRepository {

    override fun observeAll(): Flow<List<Role>> = dao.observeAll().map { rows -> rows.mapNotNull(::decodeOrNull) }

    /**
     * Перекрытие и конфликт разводятся здесь, один раз и явно.
     *
     * `builtIn = true` — ведущий открыл встроенную роль и поправил её: идентификатор
     * обязан принадлежать встроенной роли. `builtIn = false` — своя роль: идентификатор
     * обязан быть свободен, как и раньше. Смешать эти два случая одним послаблением
     * значило бы разрешить чужой роли занять место встроенной по совпадению имени.
     */
    private fun validated(role: Role): CustomRoleEntity {
        // Роль, которую движок не выразит, не должна доживать до стола: RosterValidator
        // поймает её при сборке состава, но лучше не пустить её в базу вовсе.
        val faults = RoleValidator.validate(role)
        require(faults.isEmpty()) { "The role is broken: $faults" }

        val builtIn = RoleCatalog.builtIn().contains(role.id)
        if (role.builtIn) {
            require(builtIn) {
                "Nothing to override: there is no built-in role ${role.id.value}"
            }
        } else {
            require(!builtIn) {
                "The id ${role.id.value} is taken by a built-in role"
            }
        }

        return CustomRoleEntity(role.id.value, RoleJson.encode(role))
    }

    override suspend fun save(role: Role) = dao.upsert(validated(role))

    override suspend fun saveEdit(role: Role, original: Role?): Boolean {
        if (original != null && (original.builtIn != role.builtIn || role.builtIn && original.id != role.id)) return false
        return dao.saveEdit(validated(role), original)
    }

    override suspend fun delete(id: RoleId) = dao.delete(id.value)

    override suspend fun deleteIfUnchanged(role: Role): Boolean = dao.deleteIfUnchanged(role)

    /**
     * Спорную роль каталог отбрасывает, а не наследует её отказ.
     *
     * `RoleCatalog.withCustom` бросает, когда **своя** роль заняла идентификатор
     * встроенной, и правильно делает: заместить встроенную роль можно только заявленным
     * перекрытием, а не совпадением имён. Но отказ этот — про каталог, а не про экран.
     * `save` такую роль сегодня не пустит; заведёт её будущая сборка, добавив встроенную роль с идентификатором, который
     * ведущий уже занял своим. Тогда запись, давно лежащая в базе, начала бы ронять
     * «Новую партию» — единственную дорогу к столу, без обхода.
     *
     * Поэтому встроенная роль выигрывает, а спорная просто не играет. Из базы она при этом
     * **не удаляется**: ведущий увидит её в списке ролей и переименует. Молча потерять
     * роль ведущего так же неправильно, как уронить экран.
     */
    override suspend fun catalog(builtIn: RoleCatalog): RoleCatalog {
        val stored = dao.all().mapNotNull(::decodeOrNull)
        val (overrides, custom) = stored.partition { it.builtIn }
        return builtIn
            // Перекрытие, потерявшее свою встроенную роль (сборка её убрала), ведёт себя
            // как спорная запись: не играет, но и каталога не отменяет.
            .withOverrides(overrides.filter { builtIn.contains(it.id) })
            .withCustom(custom.filterNot { builtIn.contains(it.id) })
    }

    /** Роль, записанную сборкой с незнакомой способностью, лучше не показать, чем не дать начать партию. */
    private fun decodeOrNull(entity: CustomRoleEntity): Role? =
        runCatching { RoleJson.decode(entity.json) }.getOrNull()?.takeIf { it.id.value == entity.id }
}
