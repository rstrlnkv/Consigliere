package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.strlnkv.mafia.engine.Role

@Dao
internal interface CustomRoleDao {

    @Query("SELECT * FROM custom_roles ORDER BY rowid")
    fun observeAll(): Flow<List<CustomRoleEntity>>

    @Query("SELECT * FROM custom_roles ORDER BY rowid")
    suspend fun all(): List<CustomRoleEntity>

    /** How many custom roles the table holds right now — read inside a transaction where
     * materialising the whole list just to count it would be wasted work. */
    @Query("SELECT COUNT(*) FROM custom_roles")
    suspend fun count(): Int

    // `@Insert(onConflict = REPLACE)` — это DELETE плюс INSERT: строка получает новый rowid,
    // а обе выборки выше сортируют по нему. Переименовать роль значило бы уронить её в конец
    // списка. `@Upsert` правит строку на месте и rowid не трогает.
    @Upsert
    suspend fun upsert(role: CustomRoleEntity)

    @Query("SELECT * FROM custom_roles WHERE id = :id")
    suspend fun byId(id: String): CustomRoleEntity?

    // Check raw occupancy even for a row this build cannot display. Never release the
    // old id outside the transaction that claims the new one.
    @Transaction
    suspend fun saveEdit(next: CustomRoleEntity, original: Role?): Boolean {
        val oldId = original?.id?.value
        if (oldId != next.id && byId(next.id) != null) return false
        if (original != null && !original.matches(byId(original.id.value))) return false
        upsert(next)
        if (oldId != null && oldId != next.id) delete(oldId)
        return true
    }

    @Transaction
    suspend fun deleteIfUnchanged(role: Role): Boolean {
        if (!role.matches(byId(role.id.value))) return false
        delete(role.id.value)
        return true
    }

    @Query("DELETE FROM custom_roles WHERE id = :id")
    suspend fun delete(id: String)
}

private fun Role.matches(row: CustomRoleEntity?): Boolean =
    row != null && runCatching { RoleJson.decodeForEdit(row.json) }.getOrNull() == this
