package me.strlnkv.mafia.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The engine speaks no Russian in its literals (Task 19, Stage 5, part A): its refusals are
 * English, shown inside `:app`'s localized wrapper, and its one visible label, `FoulReason`'s,
 * left for `:app`'s resources. A Cyrillic literal back in `src/main/kotlin` is therefore either
 * a refusal that a Russian phone reads inside an English sentence and an English phone cannot
 * read at all, or visible text that no locale can reach.
 *
 * Comments are left alone: the engine's KDoc is Russian and is not text any screen shows.
 * `\uXXXX` escapes are decoded, so a letter written as an escape is still a letter.
 * The sources are a declared input of this task (`engine/build.gradle.kts`, `engineSources`).
 */
class EngineLiteralLanguageTest {

    private val root = File("src/main/kotlin")

    private val sources: List<File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.toList()

    @Test
    fun `the scan reads the engine's own literals`() {
        val game = assertNotNull(
            sources.firstOrNull { it.name == "Game.kt" },
            "no Game.kt under ${root.absolutePath} — the check below is looking at nothing",
        )
        assertTrue(literalsOf(game.readText()).isNotEmpty(), "no literal read from ${game.path}")
    }

    @Test
    fun `the lexer tells a literal from a comment`() {
        val snippet = """
            // @ in a line comment
            /* @ /* nested */ still a comment */
            val plain = "no letter here"
            val nested = "${'$'}{names.joinToString { "@" }}"
            val escaped = "\u0416"
            val raw = ~~~@ in a raw string~~~
        """.trimIndent()
            .replace("@", "\u0416")
            .replace("~~~", "\"\"\"")

        val flagged = literalsOf(snippet).filter { CYRILLIC.containsMatchIn(it.text) }.map { it.line }.toSet()

        assertEquals(setOf(4, 5, 6), flagged, "the lexer's own reading of a known snippet: ${literalsOf(snippet)}")
    }

    @Test
    fun `no string literal in the engine's sources holds a Cyrillic letter`() {
        val found = sources.flatMap { file ->
            literalsOf(file.readText())
                .filter { CYRILLIC.containsMatchIn(it.text) }
                .map { "${file.path}:${it.line} \"${it.text}\"" }
        }

        assertEquals(emptyList(), found, "a Russian literal is back in :engine — a refusal belongs in English, a label in :app's resources")
    }

    private data class Literal(val line: Int, val text: String)

    /** Every string and char literal of [source], with the line it opens on; template holes are blanked. */
    private fun literalsOf(source: String): List<Literal> = Lexer(source).apply { code(inTemplate = false) }.literals

    private class Lexer(private val s: String) {
        val literals = mutableListOf<Literal>()
        private var i = 0
        private var line = 1

        private fun step(n: Int = 1) = repeat(n) {
            if (i < s.length) {
                if (s[i] == '\n') line++
                i++
            }
        }

        /** Code up to the end, or up to the `}` closing a `${` when [inTemplate]. */
        fun code(inTemplate: Boolean) {
            var depth = 0
            while (i < s.length) {
                when {
                    s.startsWith("//", i) -> while (i < s.length && s[i] != '\n') step()
                    s.startsWith("/*", i) -> blockComment()
                    s.startsWith(RAW, i) -> string(RAW)
                    s[i] == '"' -> string("\"")
                    s[i] == '\'' -> char()
                    s[i] == '{' -> { depth++; step() }
                    s[i] == '}' -> {
                        step()
                        if (inTemplate && depth == 0) return
                        depth--
                    }
                    else -> step()
                }
            }
        }

        private fun blockComment() {
            var depth = 0
            do {
                when {
                    s.startsWith("/*", i) -> { depth++; step(2) }
                    s.startsWith("*/", i) -> { depth--; step(2) }
                    else -> step()
                }
            } while (depth > 0 && i < s.length)
        }

        private fun string(quote: String) {
            val opens = line
            val text = StringBuilder()
            step(quote.length)
            while (i < s.length && !s.startsWith(quote, i)) {
                when {
                    quote != RAW && s[i] == '\\' -> text.append(escape())
                    s.startsWith("\${", i) -> {
                        step(2)
                        code(inTemplate = true)
                        text.append(' ')
                    }
                    else -> { text.append(s[i]); step() }
                }
            }
            step(quote.length)
            literals += Literal(opens, text.toString())
        }

        /** A char literal, or a lone quote left as code when no closing quote follows closely. */
        private fun char() {
            val close = s.indexOf('\'', i + 1)
            if (close < 0 || close - i > 8) {
                step()
                return
            }
            val opens = line
            val text = StringBuilder()
            step()
            while (i < s.length && s[i] != '\'') {
                if (s[i] == '\\') text.append(escape()) else { text.append(s[i]); step() }
            }
            step()
            literals += Literal(opens, text.toString())
        }

        private fun escape(): Char =
            if (i + 5 < s.length && s[i + 1] == 'u') {
                val letter = s.substring(i + 2, i + 6).toInt(16).toChar()
                step(6)
                letter
            } else {
                val letter = s.getOrElse(i + 1) { ' ' }
                step(2)
                letter
            }
    }

    private companion object {
        const val RAW = "\"\"\""
        val CYRILLIC = Regex("[\u0400-\u04FF]")
    }
}
