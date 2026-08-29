package me.strlnkv.mafia.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "players")
internal data class PlayerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val active: Boolean,
)
