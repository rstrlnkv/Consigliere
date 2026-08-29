package me.strlnkv.mafia.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface PlayerDao {

    @Query("SELECT * FROM players ORDER BY rowid")
    fun observeAll(): Flow<List<PlayerEntity>>

    @Query("SELECT * FROM players WHERE active = 1 ORDER BY rowid")
    fun observeActive(): Flow<List<PlayerEntity>>

    @Insert
    suspend fun insert(player: PlayerEntity)

    @Query("UPDATE players SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query(
        "UPDATE players SET name = :name, shortName = :shortName, accusative = :accusative, " +
            "gender = :gender WHERE id = :id",
    )
    suspend fun edit(id: String, name: String, shortName: String, accusative: String, gender: String?)

    @Query("UPDATE players SET active = 0 WHERE id = :id")
    suspend fun retire(id: String)

    @Query("UPDATE players SET active = 1 WHERE id = :id")
    suspend fun unretire(id: String)
}
