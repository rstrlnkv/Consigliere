package me.strlnkv.mafia.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider

internal fun testDatabase(): MafiaDatabase =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        MafiaDatabase::class.java,
    ).allowMainThreadQueries().build()
