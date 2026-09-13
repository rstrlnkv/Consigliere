package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface CustomRoleDao {

    @Query("SELECT * FROM custom_roles ORDER BY rowid")
    fun observeAll(): Flow<List<CustomRoleEntity>>

    @Query("SELECT * FROM custom_roles ORDER BY rowid")
    suspend fun all(): List<CustomRoleEntity>

    @Query("SELECT * FROM custom_roles WHERE id = :id")
    suspend fun byId(id: String): CustomRoleEntity?

    /** How many custom roles the table holds right now — read inside a transaction where
     * materialising the whole list just to count it would be wasted work. */
    @Query("SELECT COUNT(*) FROM custom_roles")
    suspend fun count(): Int

    // `@Insert(onConflict = REPLACE)` — это DELETE плюс INSERT: строка получает новый rowid,
    // а обе выборки выше сортируют по нему. Переименовать роль значило бы уронить её в конец
    // списка. `@Upsert` правит строку на месте и rowid не трогает.
    @Upsert
    suspend fun upsert(role: CustomRoleEntity)

    @Query("DELETE FROM custom_roles WHERE id = :id")
    suspend fun delete(id: String)
}
