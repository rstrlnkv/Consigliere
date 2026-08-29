package me.strlnkv.mafia.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "players")
internal data class PlayerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val shortName: String,
    val accusative: String,
    /** Имя константы [Gender] или `null` — «не спрошено». Хранится строкой, как и `winner` партии. */
    val gender: String?,
    val active: Boolean,
)
