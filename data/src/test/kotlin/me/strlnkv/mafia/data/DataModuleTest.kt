package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertSame

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DataModuleTest {

    @Test
    fun `the module hands out working repositories`() = runTest {
        val data = MafiaData.create(ApplicationProvider.getApplicationContext())

        data.players.add("Аня")
        assertEquals(listOf("Аня"), data.players.observeAll().first().map { it.name })
        assertEquals(16, data.customRoles.catalog().all.size)
        assertEquals(10, data.settings.observe().first().lastPlayerCount)
        assertEquals(emptyList(), data.archive.observeAll().first())
    }

    @Test
    fun `the module is built once per process`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertSame(MafiaData.create(context), MafiaData.create(context))
    }
}
