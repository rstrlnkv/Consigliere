package me.strlnkv.mafia.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PurityTest {

    /**
     * Canary: with the working directory pointed away from the module, `File("src/main/kotlin")`
     * finds no sources and the checks below go green over an empty read. Half of today's count,
     * not today's count — a pinned number goes red on the next legitimate file.
     */
    @Test
    fun `this class actually reads engine sources`() {
        val files = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(files.size >= 11, "found only ${files.size} engine sources — the check below is looking at nothing")
    }

    @Test
    fun `engine sources never import android`() {
        val sources = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }
        val offenders = sources.filter { file ->
            file.readLines().any { it.trimStart().startsWith("import android") }
        }.map { it.name }.toList()

        assertEquals(emptyList(), offenders, "Модуль :engine должен оставаться чистым Kotlin")
    }

    @Test
    fun `engine declares no android dependency`() {
        // Проверка выше сегодня избыточна: Android нет на classpath, и любой
        // `import android.*` не компилируется раньше всяких тестов. Настоящая
        // дыра — не импорт, а зависимость: появись она в сборке, импорт станет
        // разрешаться, и дисциплину не поймает уже ничто.
        val build = File("build.gradle.kts").readText()

        assertFalse(
            build.contains("android", ignoreCase = true),
            "в :engine появилась android-зависимость — модуль перестал быть переносимым",
        )
    }
}
