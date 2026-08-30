package me.strlnkv.mafia.data

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchemaTest {

    @Test
    fun `the exported schema exists and matches the declared version`() {
        val schemas = File("schemas/me.strlnkv.mafia.data.MafiaDatabase")
        assertTrue(schemas.isDirectory, "схема не выгружена — проверь room.schemaLocation")

        val versions = schemas.listFiles()!!.map { it.nameWithoutExtension.toInt() }.sorted()
        assertEquals(listOf(1, 2, 3), versions, "каждой выгруженной версии положена своя миграция, написанная руками")
    }

    @Test
    fun `every table the app relies on is in the schema`() {
        val json = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/3.json").readText()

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
    fun `the club player keeps all three names and their gender`() {
        val json = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/3.json").readText()

        for (column in listOf("name", "shortName", "accusative", "gender")) {
            assertTrue(json.contains("\"fieldPath\": \"$column\""), "в схеме нет поля $column")
        }
    }
}
