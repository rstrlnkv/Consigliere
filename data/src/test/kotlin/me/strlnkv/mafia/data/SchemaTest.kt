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
        assertEquals(listOf(1), versions, "версий схемы больше одной — миграции пишутся отдельно, вручную")
    }

    @Test
    fun `every table the app relies on is in the schema`() {
        val json = File("schemas/me.strlnkv.mafia.data.MafiaDatabase/1.json").readText()

        for (table in listOf("players", "games", "custom_roles")) {
            assertTrue(json.contains("\"tableName\": \"$table\""), "в схеме нет таблицы $table")
        }
    }
}
