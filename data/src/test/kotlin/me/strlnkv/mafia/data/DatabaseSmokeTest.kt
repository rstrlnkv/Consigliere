package me.strlnkv.mafia.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DatabaseSmokeTest {

    @Test
    fun `an in-memory database opens and closes`() {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            MafiaDatabase::class.java,
        ).allowMainThreadQueries().build()

        // Room 2.8's connection pool opens lazily: `build()` alone leaves `isOpen` false.
        // Touching the writable database is what actually opens the connection.
        db.openHelper.writableDatabase
        assertTrue(db.isOpen)
        db.close()
    }
}
