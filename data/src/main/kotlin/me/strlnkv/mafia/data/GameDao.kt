package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Query

@Dao
internal interface GameDao {
    @Query("SELECT COUNT(*) FROM games")
    suspend fun count(): Int
}
