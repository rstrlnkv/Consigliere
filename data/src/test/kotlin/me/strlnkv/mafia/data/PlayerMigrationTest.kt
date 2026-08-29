package me.strlnkv.mafia.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Миграция проверяется на базе, собранной по замороженной схеме версии 1, а не на живой базе
 * ведущего: в ней лежат его настоящие партии, и второй попытки там не будет.
 *
 * База версии 1 собирается не по памяти, а по `schemas/1.json` — тем же `createSql`, который
 * Room выгрузил, когда версия 1 была текущей. Список игроков сочинён здесь, схема — нет.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class PlayerMigrationTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `a player written by version 1 keeps their name and identity after the migration`() = runTest {
        createVersion1(
            "keeps-the-name.db",
            listOf(
                Version1Player("p1", "Лена", active = true),
                Version1Player("p2", "Глеб", active = true),
                Version1Player("p3", "Валя", active = false),
            ),
        )

        val db = open("keeps-the-name.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(listOf("p1", "p2", "p3"), players.map { it.id }, "миграция не должна терять игроков и их порядок")
        assertEquals(listOf("Лена", "Глеб", "Валя"), players.map { it.name })
        assertEquals(listOf(true, true, false), players.map { it.active }, "отставка переживает миграцию")
    }

    @Test
    fun `the new fields of an old player are filled without inventing anything`() = runTest {
        createVersion1(
            "fills-the-new-fields.db",
            listOf(
                Version1Player("p1", "Лена", active = true),
                Version1Player("p2", "Глеб", active = true),
                Version1Player("p3", "Валя", active = true),
            ),
        )

        val db = open("fills-the-new-fields.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(
            listOf("Лена", "Глеб", "Валя"),
            players.map { it.shortName },
            "короткого имени у старого игрока взяться неоткуда: пока это его имя, и ведущий его поправит",
        )
        assertEquals(
            listOf("Лену", "Глеба", "Валю"),
            players.map { it.accusative },
            "вторая форма ставится правилом по последней букве",
        )
        for (player in players) {
            assertNull(
                player.gender,
                "рода у старого игрока нет и взяться ему неоткуда: подставить мужской или женский — выдумать данные",
            )
        }
    }

    @Test
    fun `a migrated database has the same schema as one created at version 2`() {
        createVersion1("migrated.db", listOf(Version1Player("p1", "Лена", active = true)))

        val migrated = open("migrated.db")
        val migratedSchema = describeSchema(migrated)
        migrated.close()

        context.getDatabasePath("fresh.db").delete()
        val fresh = open("fresh.db")
        val freshSchema = describeSchema(fresh)
        fresh.close()

        assertEquals(freshSchema, migratedSchema, "мигрированная база должна быть неотличима от новой")
    }

    private data class Version1Player(val id: String, val name: String, val active: Boolean)

    /** Ровно та схема, что выгружена в `schemas/1.json`: версия 1 заморожена и переписыванию не подлежит. */
    private fun createVersion1(name: String, players: List<Version1Player>) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/me.strlnkv.mafia.data.MafiaDatabase/1.json").readText())
            .getJSONObject("database")
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            // `createSql` уже приходит с обратными кавычками вокруг `${'$'}{TABLE_NAME}` — своих добавлять не надо.
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
            arrayOf(schema.getString("identityHash")),
        )
        for (player in players) {
            db.execSQL(
                "INSERT INTO players (id, name, active) VALUES (?, ?, ?)",
                arrayOf<Any>(player.id, player.name, if (player.active) 1 else 0),
            )
        }
        db.version = 1
        db.close()
    }

    /**
     * `fallbackToDestructiveMigration` не зовётся намеренно: если миграции не хватит, тест должен
     * упасть, а не молча получить пустую базу — ровно как приложение на телефоне владельца.
     */
    private fun open(name: String): MafiaDatabase =
        Room.databaseBuilder(context, MafiaDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

    /**
     * Сравнивать `sqlite_master` дословно нельзя: пересозданная таблица хранит свой `CREATE TABLE`
     * с именем, переписанным `RENAME`. Схема — это колонки и индексы, а не текст, которым их завели.
     */
    private fun describeSchema(db: MafiaDatabase): String {
        val sqlite = db.openHelper.writableDatabase
        val tables = mutableListOf<String>()
        sqlite.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name")
            .use { cursor -> while (cursor.moveToNext()) tables += cursor.getString(0) }

        return buildString {
            for (table in tables) {
                appendLine(table)
                sqlite.query("PRAGMA table_info(`$table`)").use { cursor ->
                    while (cursor.moveToNext()) {
                        val default = cursor.getString(4) ?: "нет"
                        appendLine(
                            "  ${cursor.getString(1)} ${cursor.getString(2)} " +
                                "notNull=${cursor.getInt(3)} default=$default pk=${cursor.getInt(5)}",
                        )
                    }
                }
                sqlite.query("PRAGMA index_list(`$table`)").use { cursor ->
                    while (cursor.moveToNext()) {
                        appendLine("  индекс ${cursor.getString(1)} unique=${cursor.getInt(2)}")
                    }
                }
            }
        }
    }
}
