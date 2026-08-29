package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface CustomRoleDao {

    @Query("SELECT * FROM custom_roles ORDER BY rowid")
    fun observeAll(): Flow<List<CustomRoleEntity>>

    @Query("SELECT * FROM custom_roles ORDER BY rowid")
    suspend fun all(): List<CustomRoleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(role: CustomRoleEntity)

    @Query("DELETE FROM custom_roles WHERE id = :id")
    suspend fun delete(id: String)
}
