package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface GameDao {

    @Query("SELECT * FROM games ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun byId(id: String): GameEntity?

    @Query("SELECT * FROM games WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun newestUnfinished(): GameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(game: GameEntity)

    @Query("DELETE FROM games WHERE id = :id")
    suspend fun delete(id: String)
}
