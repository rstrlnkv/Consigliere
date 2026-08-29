package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.engine.DealMode
import java.io.File
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SettingsRepositoryTest {

    /**
     * DataStore держит статический реестр активных экземпляров на файл и падает, если открыть
     * второй над тем же файлом. Область по умолчанию она заводит себе сама и никогда не отпускает,
     * поэтому здесь область передаётся явно и гасится — иначе тест на то, что настройки реально
     * легли на диск, написать нельзя вовсе.
     *
     * Не «упрощать», убирая область: тесты 2 и 3 сломаются сообщением про multiple DataStores,
     * которое выглядит как поломка стенда, а не как потерянная проверка.
     */
    private suspend fun <T> onSettings(file: File, block: suspend (SettingsRepository) -> T): T {
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { file }
            return block(DataStoreSettingsRepository(store))
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun tempFile() = File.createTempFile("settings", ".preferences_pb").also { it.delete() }

    @Test
    fun `defaults are the sport classic`() = runTest {
        assertEquals(
            HostSettings(
                lastPlayerCount = 10,
                dealMode = DealMode.MANUAL,
                firstNightIsIntro = true,
                firstDayNoVote = false,
                raiseAllOnTie = true,
                keepScreenOn = true,
            ),
            onSettings(tempFile()) { it.observe().first() },
        )
    }

    @Test
    fun `an update survives a new repository over the same file`() = runTest {
        val file = tempFile()
        onSettings(file) {
            it.update(HostSettings(lastPlayerCount = 13, dealMode = DealMode.APP_DEALS, keepScreenOn = false))
        }

        val reopened = onSettings(file) { it.observe().first() }

        assertEquals(13, reopened.lastPlayerCount)
        assertEquals(DealMode.APP_DEALS, reopened.dealMode)
        assertEquals(false, reopened.keepScreenOn)
    }

    @Test
    fun `a field that was never written keeps its default`() = runTest {
        val file = tempFile()
        onSettings(file) { it.update(HostSettings(lastPlayerCount = 13)) }

        assertEquals(true, onSettings(file) { it.observe().first() }.raiseAllOnTie)
    }
}
