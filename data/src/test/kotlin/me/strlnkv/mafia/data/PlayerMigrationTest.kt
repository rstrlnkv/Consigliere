package me.strlnkv.mafia.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.engine.Engine
import me.strlnkv.mafia.engine.EventCodec
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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

    /**
     * Фамилии у заведённого до сегодня взяться неоткуда, и миграция её не выдумывает.
     *
     * Пустая строка тут — ответ, а не заглушка: «не спрашивали». Вывести фамилию из имени
     * нельзя ничем, и попытка была бы тем же классом ошибки, что «Annaа», только на фамилии,
     * которую человек носит в паспорте.
     */
    @Test
    fun `an old player has no surname, and the migration does not invent one`() = runTest {
        createVersion3(
            "no-surname.db",
            listOf(
                Version3Player("p1", "Лена", shortName = "Лена", accusative = "Лену"),
                Version3Player("p2", "Anna", shortName = "Аня", accusative = "Anna"),
            ),
        )

        val db = open("no-surname.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(listOf("", ""), players.map { it.surname }, "фамилию неоткуда взять, и выдумывать её нечем")
        assertEquals(listOf("Лена", "Anna"), players.map { it.fullName }, "без фамилии полное имя — это имя, и лишнего пробела в нём нет")
    }

    /**
     * **Правило падежа к фамилии не притрагивается.** Оно уже испортило семь записей из девяти
     * (`Annaа`), и добавление поля рядом с ним — ровно тот момент, когда его тянет применить
     * ещё раз. Вторая форма после миграции обязана остаться дословно той, что лежала в базе,
     * а фамилия — не попасть ни в неё, ни в короткое имя.
     */
    @Test
    fun `the surname does not go through the case rule`() = runTest {
        createVersion3(
            "surname-and-the-case-rule.db",
            listOf(
                Version3Player("p1", "Лена", shortName = "Лена", accusative = "Лену"),
                Version3Player("p2", "Пётр", shortName = "Петя", accusative = "Петра"),
                Version3Player("p3", "Anna", shortName = "Anna", accusative = "Anna"),
            ),
        )

        val db = open("surname-and-the-case-rule.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(listOf("Лену", "Петра", "Anna"), players.map { it.accusative }, "вторая форма имени переписана миграцией фамилии")
        assertEquals(listOf("Лена", "Петя", "Anna"), players.map { it.shortName }, "короткое имя переписано миграцией фамилии")
    }

    /** Отставка и порядок переживают и эту миграцию: таблица пересоздаётся, и терять их легко. */
    @Test
    fun `the surname migration keeps the order and the retirement`() = runTest {
        createVersion3(
            "surname-keeps-order.db",
            listOf(
                Version3Player("p1", "Лена", shortName = "Лена", accusative = "Лену"),
                Version3Player("p2", "Глеб", shortName = "Глеб", accusative = "Глеба", active = false),
                Version3Player("p3", "Валя", shortName = "Валя", accusative = "Валю"),
            ),
        )

        val db = open("surname-keeps-order.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(listOf("p1", "p2", "p3"), players.map { it.id }, "порядок клуба сбился при пересоздании таблицы")
        assertEquals(listOf(true, false, true), players.map { it.active }, "отставка не пережила пересоздание таблицы")
    }

    /**
     * Вся дорога с самой старой базы разом: 1 → 2 заводит три имени, 2 → 3 чинит вторую форму,
     * 3 → 4 добавляет фамилию. Ведущий пройдёт её одним обновлением и промежуточных состояний
     * не увидит.
     */
    @Test
    fun `a player written by version 1 arrives with three names and no surname`() = runTest {
        createVersion1(
            "the-whole-road.db",
            listOf(
                Version1Player("p1", "Anna", active = true),
                Version1Player("p2", "Лена", active = true),
            ),
        )

        val db = open("the-whole-road.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        db.close()

        assertEquals(listOf("Anna", "Лену"), players.map { it.accusative })
        assertEquals(listOf("", ""), players.map { it.surname })
        for (player in players) assertNull(player.gender, "рода у старого игрока нет — и после третьей миграции тоже")
    }

    /**
     * **Непустая база — та, что стоит на телефоне владельца:** десять игроков клуба
     * и пятнадцать партий в архиве. Миграция 3 → 4 пересоздаёт таблицу игроков, и цена
     * ошибки здесь не «поле не заполнилось», а «архив ведущего исчез»: `DROP TABLE` рядом
     * с `players` не имеет права задеть `games`.
     *
     * Поэтому проверяется не только клуб, но и архив — вместе с событиями партий, которые
     * и есть вся история: статистика считается по ним, а не по готовым счётчикам.
     */
    @Test
    fun `a real club of ten with fifteen games in the archive survives`() = runTest {
        val club = (1..10).map { Version3Player("p$it", "Игрок $it", shortName = "И$it", accusative = "Игрока $it") }
        createVersion3("real-club.db", club, games = 15)

        val db = open("real-club.db")
        val players = RoomPlayerRepository(db.players()).observeAll().first()
        val archived = RoomGameArchive(db.games()).observeAll().first()
        val events = RoomGameArchive(db.games()).loadEvents("g1")
        db.close()

        assertEquals(club.map { it.id }, players.map { it.id }, "миграция потеряла игроков живого клуба")
        assertEquals(club.map { it.name }, players.map { it.name })
        assertEquals(List(10) { "" }, players.map { it.surname }, "фамилий у них нет — их не спрашивали")
        assertEquals(15, archived.size, "пересоздание таблицы игроков унесло с собой архив")
        assertNotNull(events, "события партии должны читаться после миграции клуба")
    }

    private data class Version1Player(val id: String, val name: String, val active: Boolean)

    /** Игрок версии 2 — уже со всеми тремя именами: их-то и чинит миграция 2 → 3. */
    private data class Version2Player(
        val id: String,
        val name: String,
        val accusative: String,
        val active: Boolean = true,
    )

    /** Игрок версии 3 — то, что лежит на телефоне владельца сейчас: три имени и род. */
    private data class Version3Player(
        val id: String,
        val name: String,
        val shortName: String,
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

    /**
     * База версии 3 собирается по `schemas/3.json` — тем же способом, что версии 1 и 2.
     * Миграцию 3 → 4 надо проверять на записях, сделанных приложением, а не на записях,
     * сочинённых миграцией 1 → 2 по дороге сюда.
     */
    private fun createVersion3(name: String, players: List<Version3Player>, games: Int = 0) {
        val db = createEmpty(name, version = 3)
        for (game in 1..games) {
            db.execSQL(
                "INSERT INTO games (id, startedAt, finishedAt, playerCount, winner, schemaVersion, events) " +
                    "VALUES (?, ?, NULL, ?, NULL, ?, ?)",
                arrayOf<Any>(
                    "g$game",
                    1_700_000_000_000L + game,
                    10,
                    Engine.SCHEMA_VERSION,
                    EventCodec.encode(emptyList()),
                ),
            )
        }
        for (player in players) {
            db.execSQL(
                "INSERT INTO players (id, name, shortName, accusative, gender, active) " +
                    "VALUES (?, ?, ?, ?, NULL, ?)",
                arrayOf<Any>(
                    player.id,
                    player.name,
                    player.shortName,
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
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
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
