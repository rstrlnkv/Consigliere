package me.strlnkv.mafia.app

import java.io.File
import me.strlnkv.mafia.app.SourceLexer.Literal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Neither `:engine` nor `:data` speaks Russian in a string literal (Task 19, Stage 5,
 * parts A and B): a refusal is English text shown inside `:app`'s localized wrapper, and
 * a visible label is `:app`'s own business, read from its resources, not a lower
 * module's. A Cyrillic literal back in either module's `src/main/kotlin` is therefore
 * either a refusal a Russian phone reads inside an English sentence and an English phone
 * cannot read at all, or visible text that no locale can reach.
 *
 * `:data`'s one declared exception is `Migrations.kt`'s history: `MIGRATION_1_2` and
 * `accusativeByTheOldRule` reproduce, word for word, the four-letter formula v1 records
 * were actually written by, and `nonCyrillic` carries the Unicode block boundary that
 * same repair (`MIGRATION_2_3`) reads to tell a Cyrillic name from a Latin one before
 * touching it — [HISTORIC_LITERALS] names all six code points, as `\uXXXX` escapes,
 * because a migration is history: see that file's own KDoc for why none of it may be
 * translated or otherwise touched. The allowance below is narrower than "this file":
 * every Cyrillic letter a literal holds must itself be one of [HISTORIC_LITERALS], so a
 * stray Russian sentence added to that file later still fails here, and a canary requires
 * every one of [HISTORIC_LITERALS] — not one of them — to still stand in a literal of that
 * file, so a dead allowance goes red rather than exempting nothing forever and a rewritten
 * history goes red rather than passing as an allowance nobody uses.
 *
 * Comments are left alone: both modules' KDoc is Russian and is not text any screen
 * shows. `\uXXXX` escapes are decoded, so a letter written as an escape is still a
 * letter. Both roots are declared Gradle inputs of this task (`app/build.gradle.kts`,
 * `engineMainSources` and `dataMainSources`).
 */
class LiteralLanguageTest {

    private val engineRoot = AppSourceTree.root("engine/src/main/kotlin")
    private val dataRoot = AppSourceTree.root("data/src/main/kotlin")

    private fun sourcesOf(root: File): List<File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.toList()

    @Test
    fun `the scan reads the engine's own literals`() {
        val game = assertNotNull(
            sourcesOf(engineRoot).firstOrNull { it.name == "Game.kt" },
            "no Game.kt under ${engineRoot.absolutePath} — the check below is looking at nothing",
        )
        assertTrue(literalsOf(game.readText()).isNotEmpty(), "no literal read from ${game.path}")
    }

    @Test
    fun `the scan reads data's own literals`() {
        val archive = assertNotNull(
            sourcesOf(dataRoot).firstOrNull { it.name == "GameArchive.kt" },
            "no GameArchive.kt under ${dataRoot.absolutePath} — the check below is looking at nothing",
        )
        assertTrue(literalsOf(archive.readText()).isNotEmpty(), "no literal read from ${archive.path}")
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
        val found = sourcesOf(engineRoot).flatMap { file ->
            literalsOf(file.readText())
                .filter { CYRILLIC.containsMatchIn(it.text) }
                .map { "${file.path}:${it.line} \"${it.text}\"" }
        }

        assertEquals(emptyList(), found, "a Russian literal is back in :engine — a refusal belongs in English, a label in :app's resources")
    }

    @Test
    fun `no string literal in data's sources holds a Cyrillic letter outside Migrations kt's history`() {
        val found = sourcesOf(dataRoot).flatMap { file ->
            literalsOf(file.readText())
                .filter { CYRILLIC.containsMatchIn(it.text) }
                .filterNot { isHistoricAllowance(file, it) }
                .map { "${file.path}:${it.line} \"${it.text}\"" }
        }

        assertEquals(
            emptyList(),
            found,
            "a Russian literal is back in :data — a refusal belongs in English, and only Migrations.kt's own " +
                "history (the old declension formula and the block boundary that gates its repair, see " +
                "HISTORIC_LITERALS) reads as Cyrillic rather than a live message",
        )
    }

    @Test
    fun `every historic literal the allowance names is still in Migrations kt`() {
        val migrations = assertNotNull(
            sourcesOf(dataRoot).firstOrNull { it.name == "Migrations.kt" },
            "no Migrations.kt under ${dataRoot.absolutePath} — the check below is looking at nothing",
        )
        val allowed = literalsOf(migrations.readText()).filter { isHistoricAllowance(migrations, it) }
        val present = allowed.flatMap { it.text.asIterable() }.filter { it.isCyrillic() }.toSet()

        // Every member, not "at least one". The weaker form passed by luck: while `Migrations.kt`
        // stood mutated, five of the six code points were gone from the tree and \u0430 alone kept
        // it green — a green test on a quantity, saying nothing about the five. This form goes red
        // both ways the allowance can rot: a code point [HISTORIC_LITERALS] names that the file no
        // longer holds (a dead allowance, widening the exemption past what it exempts), and a
        // history rewritten out of the file (the formula v1 records were actually written by, or
        // the block boundary its repair reads, quietly edited).
        assertEquals(
            emptyList(),
            (HISTORIC_LITERALS - present).sorted().map { "\\u%04X".format(it.code) },
            "HISTORIC_LITERALS names a code point no literal of ${migrations.path} holds any more — " +
                "either the allowance is wider than the history it exempts, or the history itself " +
                "was edited, and a migration is the one thing in this tree that may not move",
        )
    }

    /**
     * The one exemption this test grants: a literal in `Migrations.kt` that holds Cyrillic only
     * because it is (or embeds) the old declension formula v1 records were written by, or the
     * Unicode block boundary `nonCyrillic` reads to gate that same formula's repair — every
     * Cyrillic letter in it one of [HISTORIC_LITERALS]. Anything else in that file, or anywhere
     * else under either root, is a live message and stays English.
     */
    private fun isHistoricAllowance(file: File, literal: Literal): Boolean =
        file.name == "Migrations.kt" &&
            CYRILLIC.containsMatchIn(literal.text) &&
            literal.text.none { c -> c.isCyrillic() && c !in HISTORIC_LITERALS }

    private fun Char.isCyrillic(): Boolean = this in '\u0400'..'\u04FF'

    /**
     * Every string and char literal of [source], with the line it opens on; template holes are
     * blanked. `SourceLexer` is the one lexer this file and `RefusalWrapperTest` both read
     * (Task 19, Stage 5, part B, tester's third round): this file used to carry its own copy.
     */
    private fun literalsOf(source: String): List<Literal> = SourceLexer.scan(source).literals

    private companion object {
        val CYRILLIC = Regex("[\u0400-\u04FF]")

        /** \u0430, \u0443, \u044F, \u044E — the four letters `MIGRATION_1_2`'s and
         * `accusativeByTheOldRule`'s declension formula ever touches. \u0400 and \u04FF
         * are not letters read as text but `nonCyrillic`'s own range boundary — the whole
         * Cyrillic Unicode block, used to tell a Cyrillic name from a Latin one before
         * `MIGRATION_2_3` repairs exactly what the same formula corrupted. All six are
         * history the migration was written by or reads by, written as escapes per this
         * tree's rule against a bare Cyrillic letter outside `values-ru/`. */
        val HISTORIC_LITERALS = setOf('\u0430', '\u0443', '\u044F', '\u044E', '\u0400', '\u04FF')
    }
}
