package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Query

@Dao
internal interface CustomRoleDao {
    @Query("SELECT COUNT(*) FROM custom_roles")
    suspend fun count(): Int
}
