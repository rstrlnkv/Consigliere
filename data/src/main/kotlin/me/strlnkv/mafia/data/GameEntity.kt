package me.strlnkv.mafia.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "games")
internal data class GameEntity(
    @PrimaryKey val id: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val playerCount: Int,
    val winner: String?,
    val schemaVersion: Int,
    val events: String,
)
