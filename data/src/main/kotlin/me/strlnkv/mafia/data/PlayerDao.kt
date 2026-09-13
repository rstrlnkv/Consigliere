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

    /** How many rows the table holds right now — read inside a transaction where materialising
     * the whole table just to count it would be wasted work. */
    @Query("SELECT COUNT(*) FROM players")
    suspend fun count(): Int

    @Insert
    suspend fun insert(player: PlayerEntity)

    @Query(
        "UPDATE players SET name = :name, shortName = :shortName, accusative = :accusative, " +
            "surname = :surname, gender = :gender WHERE id = :id",
    )
    suspend fun edit(
        id: String,
        name: String,
        shortName: String,
        accusative: String,
        surname: String,
        gender: String?,
    )

    @Query("UPDATE players SET active = 0 WHERE id = :id")
    suspend fun retire(id: String)

    @Query("UPDATE players SET active = 1 WHERE id = :id")
    suspend fun unretire(id: String)

    /**
     * Удаление — только из клуба. Партии лежат в своей таблице, и связи между ними нет
     * ни внешним ключом, ни каскадом: `Seat.playerId` едет внутри записанных событий партии,
     * а не колонкой. Ровно поэтому строка отсюда уходит, а история остаётся.
     */
    @Query("DELETE FROM players WHERE id = :id")
    suspend fun delete(id: String)
}
