package me.strlnkv.mafia.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [PlayerEntity::class, GameEntity::class, CustomRoleEntity::class],
    version = 2,
    exportSchema = true,
)
internal abstract class MafiaDatabase : RoomDatabase() {
    abstract fun players(): PlayerDao
    abstract fun games(): GameDao
    abstract fun customRoles(): CustomRoleDao
}
