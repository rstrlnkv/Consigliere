package me.strlnkv.mafia.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class PurityTest {

    @Test
    fun `engine sources never import android`() {
        val sources = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }
        val offenders = sources.filter { file ->
            file.readLines().any { it.trimStart().startsWith("import android") }
        }.map { it.name }.toList()

        assertEquals(emptyList(), offenders, "Модуль :engine должен оставаться чистым Kotlin")
    }
}
