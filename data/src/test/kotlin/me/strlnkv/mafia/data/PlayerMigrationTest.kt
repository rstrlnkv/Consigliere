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
    fun `a migrated database has the same schema as a fresh one`() {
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

    /**
     * Починка данных схемы не трогает — и это надо проверять, а не обещать: `UPDATE` по колонке
     * ошибиться не может, а пересозданная по недосмотру таблица могла бы.
     */
    @Test
    fun `healing the second name form leaves the schema alone`() {
        createVersion2("healed-schema.db", listOf(Version2Player("p1", "Anna", accusative = "Anna\u0430")))

        val healed = open("healed-schema.db")
        val healedSchema = describeSchema(healed)
        healed.close()

        context.getDatabasePath("fresh-from-2.db").delete()
        val fresh = open("fresh-from-2.db")
        val freshSchema = describeSchema(fresh)
        fresh.close()

        assertEquals(freshSchema, healedSchema, "миграция 2 → 3 меняет данные, а не схему")
    }

    /**
     * Правило падежа приписывало кириллическую «а» латинскому имени: «Anna» → «Annaа».
     * Испорченного не видно глазами — разница в одной букве, которая в исходнике неотличима
     * от латинской, — поэтому и здесь она пишется escape-последовательностью, а не списывается.
     */
    @Test
    fun `the second name form spoiled by the old rule is healed`() = runTest {
        createVersion2(
            "heals-the-spoiled.db",
            listOf(
                Version2Player("p1", "Anna", accusative = "Anna\u0430"),
                Version2Player("p2", "Dan", accusative = "Dan\u0430"),
            ),
        )

        val db = open("heals-the-spoiled.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(
            listOf("Anna", "Dan"),
            players.map { it.accusative },
            "у нерусского имени винительный совпадает с именительным",
        )
    }

    /**
     * Ручная правка сильнее починки. «Ева» второй формой к «Eve» — выбор ведущего, а не промах
     * правила: правило дало бы «Eveа». Условие починки — точное совпадение со старой формулой,
     * и всё, что от неё отличается, миграция обязана оставить как есть.
     */
    @Test
    fun `a second name form set by hand survives the healing`() = runTest {
        createVersion2(
            "keeps-the-handwork.db",
            listOf(
                Version2Player("p1", "Eve", accusative = "Ева"),
                Version2Player("p2", "Dan", accusative = "Dan"),
                Version2Player("p3", "Anna", accusative = ""),
            ),
        )

        val db = open("keeps-the-handwork.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals("Ева", players[0].accusative, "правленая руками форма права всегда")
        assertEquals("Dan", players[1].accusative, "уже верную форму переписывать не на что")
        assertEquals("", players[2].accusative, "пустая вторая форма — не догадка правила, и починке не подлежит")
    }

    /**
     * Русское имя не трогается ни при каком раскладе. Три случая, и последний — самый опасный:
     * «Пётра» у «Пётра» и есть догадка правила, дословно. Но для кириллицы правило право,
     * и починка, которая смотрела бы только на совпадение с формулой, стёрла бы верную форму.
     */
    @Test
    fun `a russian name is never touched`() = runTest {
        createVersion2(
            "keeps-the-russian.db",
            listOf(
                Version2Player("p1", "Лена", accusative = "Лену"),
                Version2Player("p2", "Пётр", accusative = "Петра"),
                Version2Player("p3", "Пётр", accusative = "Пётра"),
                Version2Player("p4", "Anna Петрова", accusative = "Anna Петрову"),
            ),
        )

        val db = open("keeps-the-russian.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(
            listOf("Лену", "Петра", "Пётра", "Anna Петрову"),
            players.map { it.accusative },
            "у кириллицы падежи есть, и починке там нечего делать — смешанное имя тоже кириллица",
        )
    }

    /**
     * Дорога с самой старой базы: 1 → 2 подставляет вторую форму той же ошибочной формулой,
     * 2 → 3 её же и чинит. Обе миграции ведущий проходит одним обновлением, и промежуточного
     * состояния он не увидит — но увидит его результат.
     */
    @Test
    fun `a latin name written by version 1 arrives healed`() = runTest {
        createVersion1(
            "from-version-1.db",
            listOf(
                Version1Player("p1", "Anna", active = true),
                Version1Player("p2", "Лена", active = true),
            ),
        )

        val db = open("from-version-1.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals("Anna", players[0].accusative, "то, что испортила 1 → 2, чинит 2 → 3")
        assertEquals("Лену", players[1].accusative, "русскому имени обе миграции оставляют падеж")
    }

    private data class Version1Player(val id: String, val name: String, val active: Boolean)

    /** Игрок версии 2 — уже со всеми тремя именами: их-то и чинит миграция 2 → 3. */
    private data class Version2Player(
        val id: String,
        val name: String,
        val accusative: String,
        val active: Boolean = true,
    )

    /** Ровно та схема, что выгружена в `schemas/1.json`: версия 1 заморожена и переписыванию не подлежит. */
    private fun createVersion1(name: String, players: List<Version1Player>) {
        val db = createEmpty(name, version = 1)
        for (player in players) {
            db.execSQL(
                "INSERT INTO players (id, name, active) VALUES (?, ?, ?)",
                arrayOf<Any>(player.id, player.name, if (player.active) 1 else 0),
            )
        }
        db.close()
    }

    /**
     * База версии 2 — та, что лежит на телефоне владельца сейчас. Собирается по `schemas/2.json`
     * тем же способом, что и версия 1: миграцию 2 → 3 надо проверять на записях, сделанных
     * приложением, а не на записях, сочинённых миграцией 1 → 2 по дороге сюда.
     */
    private fun createVersion2(name: String, players: List<Version2Player>) {
        val db = createEmpty(name, version = 2)
        for (player in players) {
            db.execSQL(
                "INSERT INTO players (id, name, shortName, accusative, gender, active) " +
                    "VALUES (?, ?, ?, ?, NULL, ?)",
                arrayOf<Any>(
                    player.id,
                    player.name,
                    player.name,
                    player.accusative,
                    if (player.active) 1 else 0,
                ),
            )
        }
        db.close()
    }

    /** Пустая база ровно той схемы и версии, что выгружены в `schemas/<version>.json`. */
    private fun createEmpty(name: String, version: Int): SQLiteDatabase {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/me.strlnkv.mafia.data.MafiaDatabase/$version.json").readText())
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
        db.version = version
        return db
    }

    /**
     * `fallbackToDestructiveMigration` не зовётся намеренно: если миграции не хватит, тест должен
     * упасть, а не молча получить пустую базу — ровно как приложение на телефоне владельца.
     */
    private fun open(name: String): MafiaDatabase =
        Room.databaseBuilder(context, MafiaDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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
