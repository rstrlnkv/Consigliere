package me.strlnkv.mafia.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Engine
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * **Выгрузка отдаёт партию тем самым текстом, который лежит в базе.**
 *
 * Это главное её свойство и единственное, ради которого стоит писать тест: пересборка
 * событий из разобранных означала бы второй кодек рядом с `EventCodec`, и первым же
 * расхождением этих двоих стала бы партия, которую выгрузили и не смогли прочесть обратно.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DataExportTest {

    @Test
    fun `партия выгружается байт в байт с записанным`() = runTest {
        val db = testDatabase()
        val events = """[{"kind":"GameStarted","seats":10}]"""
        db.games().upsert(
            GameEntity(
                id = "партия-1",
                startedAt = 100,
                finishedAt = 200,
                playerCount = 10,
                winner = "RED",
                schemaVersion = Engine.SCHEMA_VERSION,
                events = events,
            ),
        )

        val dump = onSettings { settings ->
            DataExporter(RoomPlayerRepository(db.players()), db.games(), db.customRoles(), settings)
                .snapshot(at = 555)
        }

        assertEquals(1, dump.games.size)
        assertEquals(events, dump.games.single().events, "события выгрузились не тем текстом")
        assertEquals(Engine.SCHEMA_VERSION, dump.games.single().schemaVersion, "версия схемы потерялась — читать нечем")
        assertEquals(555, dump.exportedAt, "метка времени пришла не снаружи")
        db.close()
    }

    @Test
    fun `клуб и скрытые роли едут вместе с архивом`() = runTest {
        val db = testDatabase()
        val players = RoomPlayerRepository(db.players())
        players.add(name = "Лена", shortName = "Лена", accusative = "Лену", surname = "Ким", gender = Gender.FEMALE)

        val dump = onSettings { settings ->
            settings.update { it.copy(hiddenRoles = setOf(BuiltInRoles.MANIAC)) }
            DataExporter(players, db.games(), db.customRoles(), settings).snapshot(at = 1)
        }

        assertEquals(listOf("Лена"), dump.players.map { it.name })
        assertEquals("Ким", dump.players.single().surname, "фамилия не выгрузилась")
        assertEquals(listOf(BuiltInRoles.MANIAC.value), dump.hiddenRoles)
        db.close()
    }

    /**
     * Файл открывают глазами — за тем и выгружают, чтобы убедиться, что архив цел. Поэтому
     * он с отступами и поэтому же обязан читаться обратно: выгрузка, которую нельзя разобрать,
     * страховкой не является.
     */
    @Test
    fun `выгрузка читается обратно`() = runTest {
        val db = testDatabase()
        val text = onSettings { settings ->
            DataExporter(RoomPlayerRepository(db.players()), db.games(), db.customRoles(), settings)
                .json(at = 7)
        }

        assertTrue("\n" in text, "выгрузка в одну строку — её не открыть глазами")
        val back = Json { ignoreUnknownKeys = true }.decodeFromString<DataExport>(text)
        assertEquals(DataExport.FORMAT_VERSION, back.version)
        assertEquals(7, back.exportedAt)
        db.close()
    }

    /**
     * DataStore держит статический реестр активных экземпляров на файл и падает, если открыть
     * второй над тем же файлом; область по умолчанию она заводит себе сама и не отпускает.
     * Поэтому область передаётся явно и гасится — так же, как в `SettingsRepositoryTest`.
     */
    private suspend fun <T> onSettings(block: suspend (SettingsRepository) -> T): T {
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val file = File.createTempFile("export", ".preferences_pb").also { it.delete() }
        try {
            val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }
            return block(DataStoreSettingsRepository(store))
        } finally {
            job.cancelAndJoin()
        }
    }
}
