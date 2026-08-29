package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Query

@Dao
internal interface PlayerDao {
    @Query("SELECT COUNT(*) FROM players")
    suspend fun count(): Int
}
