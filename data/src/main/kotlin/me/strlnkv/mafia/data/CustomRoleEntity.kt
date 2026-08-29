package me.strlnkv.mafia.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "custom_roles")
internal data class CustomRoleEntity(
    @PrimaryKey val id: String,
    val json: String,
)
