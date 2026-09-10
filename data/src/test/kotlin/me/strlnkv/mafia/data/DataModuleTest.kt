package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import me.strlnkv.mafia.engine.RoleCatalog

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DataModuleTest {

    @Test
    fun `the module hands out working repositories`() = runTest {
        val data = MafiaData.create(ApplicationProvider.getApplicationContext())

        data.players.add("Аня")

        // Проверяется своё, а не список целиком. MafiaData — синглтон процесса поверх
        // настоящего файла базы: он переживает и соседний тест, и соседний тестовый класс.
        // Утверждение «ровно один игрок» держалось бы только на порядке методов JUnit,
        // то есть на хеше имени — переименуй тест, и он начнёт падать.
        assertTrue(data.players.observeAll().first().any { it.name == "Аня" })
        assertEquals(21, data.customRoles.catalog(RoleCatalog.builtIn()).all.size)
        assertEquals(10, data.settings.observe().first().lastPlayerCount)
    }

    @Test
    fun `the module is built once per process`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertSame(MafiaData.create(context), MafiaData.create(context))
    }

    @Test
    fun `a corrupted settings file recovers instead of failing every read`() = runTest {
        // Байты — не protobuf вовсе; так выглядит `.preferences_pb`, обрезанный сбоем записи.
        // Пишется до первого обращения к `settingsStore` этого контекста — иначе делегат
        // уже откроет файл, и порча останется незамеченной этим тестом.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = context.preferencesDataStoreFile("host_settings")
        file.parentFile?.mkdirs()
        file.writeBytes(byteArrayOf(1, 2, 3, 4, 5))

        val settings = DataStoreSettingsRepository(context.settingsStore).observe().first()

        assertEquals(HostSettings(), settings)
    }
}
