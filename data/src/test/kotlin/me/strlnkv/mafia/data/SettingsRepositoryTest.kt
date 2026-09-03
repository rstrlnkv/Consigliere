package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.DealMode
import java.io.File
import kotlin.test.assertNotEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
    private suspend fun <T> onStore(file: File, block: suspend (DataStore<Preferences>) -> T): T {
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        try {
            return block(PreferenceDataStoreFactory.create(scope = scope) { file })
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun <T> onSettings(file: File, block: suspend (SettingsRepository) -> T): T =
        onStore(file) { block(DataStoreSettingsRepository(it)) }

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

    /**
     * Предел системного масштаба шрифта объявляется вслух, и ответ ведущего обязан пережить
     * закрытие приложения: спрашивать про него на каждом запуске — то же самое, что не
     * спрашивать вовсе.
     */
    @Test
    fun `the answer about the system font scale survives a new repository`() = runTest {
        val file = tempFile()
        assertEquals(false, onSettings(file) { it.observe().first() }.ignoreSystemFontScaleInGame)

        onSettings(file) { it.update { current -> current.copy(ignoreSystemFontScaleInGame = true) } }

        assertEquals(true, onSettings(file) { it.observe().first() }.ignoreSystemFontScaleInGame)
    }

    /**
     * Пятый переключатель стола обязан доехать **до файла**, а не только до `HostSettings`:
     * четвёртый туда не доехал, и ведущий включает его заново каждый вечер. Проверка нарочно
     * идёт через новый репозиторий над тем же файлом.
     */
    @Test
    fun `the own-fire rule survives a new repository`() = runTest {
        val file = tempFile()
        assertEquals(false, onSettings(file) { it.observe().first() }.factionMayShootItsOwn)

        onSettings(file) { it.update { current -> current.copy(factionMayShootItsOwn = true) } }

        assertEquals(true, onSettings(file) { it.observe().first() }.factionMayShootItsOwn)
    }

    /**
     * **Каждое** поле обязано доехать до файла, а не только то, о котором сегодня вспомнили.
     *
     * Этот класс ошибки уже случался дважды: поле добавляли в [HostSettings], а ключ в хранилище
     * заводить забывали. Тесты при этом оставались зелёными — подделка репозитория гоняет
     * дата-класс в памяти, и отсутствие ключа ей незаметно. Ведущий обнаруживал пропажу сам,
     * включая переключатель заново каждый вечер.
     *
     * Поэтому проверка идёт **отражением по всем полям**: она не знает их имён и потому
     * не может отстать от типа. Значения ставятся заведомо не умолчательные — иначе поле
     * без ключа вернуло бы умолчание и совпало бы с ожиданием по случайности.
     */
    @Test
    fun `every field survives a new repository`() = runTest {
        val file = tempFile()
        val stored = HostSettings(
            lastPlayerCount = 13,
            dealMode = DealMode.APP_DEALS,
            firstNightIsIntro = false,
            firstDayNoVote = true,
            raiseAllOnTie = false,
            skipVoteOnMajority = true,
            factionMayShootItsOwn = true,
            foulLimit = 3,
            speechSeconds = 90,
            keepScreenOn = false,
            gameBrightness = 0.75f,
            ignoreSystemFontScaleInGame = true,
            lastRoster = mapOf(BuiltInRoles.DON to 1, BuiltInRoles.CIVILIAN to 5),
            hiddenRoles = setOf(BuiltInRoles.MANIAC, BuiltInRoles.DON),
            voteByCount = true,
            doNotDisturbOffered = true,
            lessMotion = true,
        )
        onSettings(file) { it.update(stored) }

        val reopened = onSettings(file) { it.observe().first() }

        // Отражение Java, а не Kotlin: `kotlin-reflect` на пути классов тестов нет, и тащить
        // его ради одной проверки дороже, чем прочитать поля дата-класса напрямую.
        val defaults = HostSettings()
        val fields = HostSettings::class.java.declaredFields.filterNot { it.isSynthetic }
        assertTrue(fields.size >= 11, "полей стало меньше одиннадцати — проверка смотрит не туда")

        for (field in fields) {
            field.isAccessible = true
            assertNotEquals(
                field.get(defaults),
                field.get(stored),
                "поле `${field.name}` записано умолчанием: без ключа оно совпало бы по случайности",
            )
            assertEquals(
                field.get(stored),
                field.get(reopened),
                "поле `${field.name}` не пережило перезапуск: скорее всего у него нет ключа в хранилище",
            )
        }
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
    fun `unspecified fields are written with their defaults`() = runTest {
        // Имя важно: `update` пишет все ключи разом, поэтому raiseAllOnTie сюда попадает —
        // просто со значением по умолчанию. Это не «поле, которого нет в файле».
        val file = tempFile()
        onSettings(file) { it.update(HostSettings(lastPlayerCount = 13)) }

        assertEquals(true, onSettings(file) { it.observe().first() }.raiseAllOnTie)
    }

    @Test
    fun `a key missing from the file falls back to the default`() = runTest {
        // Так выглядит файл, записанный прошлой версией приложения, которая про этот ключ
        // ещё не знала. Через `update` такое состояние не получить — она пишет всё.
        val file = tempFile()
        onStore(file) { store ->
            store.edit { it[intPreferencesKey("last_player_count")] = 13 }
        }

        val loaded = onSettings(file) { it.observe().first() }

        assertEquals(13, loaded.lastPlayerCount)
        assertEquals(true, loaded.raiseAllOnTie, "ключа в файле нет — берётся умолчание")
        assertEquals(DealMode.MANUAL, loaded.dealMode)
    }

    /**
     * Яркость приезжает в окно числом, и число это светит ведущему в лицо. Единица, попавшая
     * в файл из сборки с другим диапазоном (или ноль, который у Android значит «погасить
     * экран»), обязана упереться в край здесь, а не на окне.
     */
    @Test
    fun `a brightness outside the range is clamped instead of reaching the window`() = runTest {
        val tooBright = tempFile()
        onStore(tooBright) { store -> store.edit { it[floatPreferencesKey("game_brightness")] = 4f } }
        assertEquals(1f, onSettings(tooBright) { it.observe().first() }.gameBrightness)

        val dark = tempFile()
        onStore(dark) { store -> store.edit { it[floatPreferencesKey("game_brightness")] = 0f } }
        assertEquals(0.1f, onSettings(dark) { it.observe().first() }.gameBrightness)

        val broken = tempFile()
        onStore(broken) { store -> store.edit { it[floatPreferencesKey("game_brightness")] = Float.NaN } }
        assertEquals(0.4f, onSettings(broken) { it.observe().first() }.gameBrightness)
    }

    @Test
    fun `an unrecognised deal mode falls back to the default instead of crashing`() = runTest {
        // Так выглядит режим раздачи из сборки новее этой — `update` такую строку не запишет.
        val file = tempFile()
        onStore(file) { store -> store.edit { it[stringPreferencesKey("deal_mode")] = "JESTER_MODE" } }

        val loaded = onSettings(file) { it.observe().first() }

        assertEquals(DealMode.MANUAL, loaded.dealMode)
    }

    @Test
    fun `lastRoster survives a round trip through the file`() = runTest {
        val file = tempFile()
        val roster = mapOf(BuiltInRoles.SHERIFF to 1, BuiltInRoles.CIVILIAN to 6)
        onSettings(file) { it.update(HostSettings(lastRoster = roster)) }

        assertEquals(roster, onSettings(file) { it.observe().first() }.lastRoster)
    }

    @Test
    fun `an unreadable lastRoster falls back to empty instead of crashing`() = runTest {
        // Так выглядит ростер, записанный сборкой, которая знает роль, каких эта не знает.
        val file = tempFile()
        onStore(file) { store -> store.edit { it[stringPreferencesKey("last_roster")] = "точно не json" } }

        assertEquals(emptyMap(), onSettings(file) { it.observe().first() }.lastRoster)
    }

    @Test
    fun `update by transform sees the value already on disk, not a stale default`() = runTest {
        val file = tempFile()
        onSettings(file) { it.update(HostSettings(lastPlayerCount = 13)) }

        onSettings(file) { it.update { current -> current.copy(keepScreenOn = false) } }

        val settings = onSettings(file) { it.observe().first() }
        assertEquals(13, settings.lastPlayerCount, "трансформация должна была увидеть уже сохранённое значение")
        assertEquals(false, settings.keepScreenOn)
    }

    @Test
    fun `a throwing transform leaves the settings on disk untouched`() = runTest {
        val file = tempFile()
        onSettings(file) { it.update(HostSettings(lastPlayerCount = 13)) }

        val result = runCatching {
            onSettings(file) { it.update { throw IllegalStateException("трансформация сломана") } }
        }

        assertTrue(result.isFailure, "исключение из трансформации должно дойти до вызывающего, а не потеряться")
        assertEquals(
            13,
            onSettings(file) { it.observe().first() }.lastPlayerCount,
            "упавшая трансформация не должна была ничего записать",
        )
    }
}
