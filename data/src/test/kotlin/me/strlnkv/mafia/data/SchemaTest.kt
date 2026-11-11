package me.strlnkv.mafia.data

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SchemaTest {

    /**
     * The Room version `MafiaDatabase` declares. The `@Database` annotation does not survive
     * to run time, so the version is read off the database Room builds from it.
     */
    private val DECLARED_VERSION: Int by lazy {
        val db = testDatabase()
        db.openHelper.readableDatabase.version.also { db.close() }
    }

    @Test
    fun `the exported schema exists and matches the declared version`() {
        val schemas = File("schemas/me.strlnkv.mafia.data.MafiaDatabase")
        assertTrue(schemas.isDirectory, "схема не выгружена — проверь room.schemaLocation")

        val versions = schemas.listFiles()!!.map { it.nameWithoutExtension.toInt() }.sorted()
        assertEquals((1..DECLARED_VERSION).toList(), versions, "каждой выгруженной версии положена своя миграция, написанная руками")
    }

    @Test
    fun `every table the app relies on is in the schema`() {
        val json = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/$DECLARED_VERSION.json").readText()

        for (table in listOf("players", "games", "custom_roles")) {
            assertTrue(json.contains("\"tableName\": \"$table\""), "в схеме нет таблицы $table")
        }
    }

    /**
     * Миграция 2 → 3 чинит данные, а не схему. Файлы версий 2 и 3 обязаны совпасть целиком,
     * кроме номера версии: `identityHash` считается по колонкам, и разойдись он — значит
     * под починку данных заодно проехала правка таблицы, которую никто не писал руками.
     */
    @Test
    fun `healing the data did not move a single column`() {
        val second = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/2.json").readText()
        val third = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/3.json").readText()

        assertEquals(
            second.replace("\"version\": 2", "\"version\": 3"),
            third,
            "версия выросла ради номера, по которому запускается починка, а не ради новой колонки",
        )
    }

    @Test
    fun `the frozen version 1 schema is not rewritten`() {
        val json = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/1.json").readText()

        assertTrue(
            json.contains("\"identityHash\": \"bb0f6afcc37500e86502633998bcc776\""),
            "версия 1 — то, что лежит в базах ведущего; переписать её значит проверять миграцию не тем",
        )
    }

    @Test
    fun `the club player keeps all three names, the surname and their gender`() {
        val json = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/$DECLARED_VERSION.json").readText()

        for (column in listOf("name", "shortName", "accusative", "surname", "gender")) {
            assertTrue(json.contains("\"fieldPath\": \"$column\""), "в схеме нет поля $column")
        }
    }

    /**
     * Фамилия появилась в версии 4 и только в ней. Проверка смотрит в обе стороны: колонка
     * есть в новой схеме и **нет в старой** — иначе миграция 3 → 4 добавляла бы то, что уже
     * лежало на телефоне, и первый же `INSERT ... SELECT` падал бы на боевой базе, а не здесь.
     */
    @Test
    fun `the surname arrived in version 4 and not before`() {
        val third = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/3.json").readText()
        val fourth = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/4.json").readText()

        assertTrue(!third.contains("\"fieldPath\": \"surname\""), "фамилия оказалась в версии 3 — миграции нечего добавлять")
        assertTrue(fourth.contains("\"fieldPath\": \"surname\""), "в версии 4 нет фамилии — колонку забыли")
    }

    /**
     * Версия выросла ради **одной** колонки. Файлы 3 и 4 обязаны совпасть везде, кроме номера,
     * отпечатка схемы и самой фамилии: под добавление поля легко проезжает переименованная
     * колонка соседней таблицы, и заметить её потом не с чем.
     *
     * Сравниваются тексты без пробелов: выгрузка Room форматируется отступами, и проверка,
     * завязанная на них, ловила бы смену версии плагина, а не смену схемы.
     */
    @Test
    fun `version 4 adds the surname and nothing else`() {
        val third = squeezed("3.json")
        val fourth = squeezed("4.json")
            .replace("""{"fieldPath":"surname","columnName":"surname","affinity":"TEXT","notNull":true},""", "")
            .replace("`surname`TEXTNOTNULL,", "")

        assertEquals(third, fourth, "кроме фамилии в схеме поменялось что-то ещё")
    }

    /**
     * Схема без пробелов, без номера версии и без отпечатка: остаются только колонки.
     * Отпечаток стирается везде, где встречается, — он лежит и полем `identityHash`,
     * и внутри `INSERT` в `room_master_table`.
     */
    private fun squeezed(name: String): String =
        File("schemas/me.strlnkv.mafia.data.MafiaDatabase/$name").readText()
            .replace(Regex("\\s+"), "")
            .replace(Regex("\"version\":\\d+"), "\"version\"")
            .replace(Regex("[0-9a-f]{32}"), "отпечаток")
}
