package me.strlnkv.mafia.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * No text source under the three modules carries a NUL byte.
 *
 * **Why a byte is worth a check.** `grep` decides a file is binary on the first NUL it meets and
 * from then on prints `Binary file <path> matches` instead of the matching line. Every count and
 * every search this tree's own orders are given as — the number of checks, where a name is
 * written, which files hold a pointer — goes silent on such a file rather than wrong, and a
 * silent reader is indistinguishable from a clean tree. The compiler says nothing either: a NUL
 * is a legal character inside a Kotlin comment or string, so the file builds, the tests pass,
 * and only a person grepping for a name they can see with their eyes notices the answer is
 * missing.
 *
 * This has happened here, in a test source, where a space was meant. It was found by reading a
 * `grep` output carefully enough to notice it said `Binary file` rather than a line — which is
 * not a way of finding things that scales, and is what this test replaces.
 *
 * **NUL only, deliberately, and not every control character.** This tree writes one on purpose:
 * the unit separator that joins a saved draft's fields, declared as a character literal in the
 * root package's draft encoder. A guard that reddened on a separator somebody chose would be
 * weakened or deleted rather than obeyed, and the byte that matters is the one that silences a
 * reader. NUL is the only byte here with no use and that effect.
 *
 * **Binary files under `src/` are skipped by extension, not by content.** Fonts and images are
 * not text and are full of NULs by nature; deciding "is this text" by looking for the very byte
 * the test is about would make the check exclude exactly what it means to catch.
 */
class GreppableSourceTest {

    @Test
    fun `the scan reads text sources from all three modules`() {
        val files = textSources()
        assertTrue(
            files.size >= MIN_SOURCES,
            "only ${files.size} text sources under the three modules' `src/` — the scan is looking " +
                "at almost nothing, and a scan that finds no files is green on everything",
        )
        for (module in MODULES) {
            assertTrue(
                files.any { it.path.contains("/$module/src/") },
                "no text source read from `$module` — the scan below covers fewer modules than it names",
            )
        }
    }

    @Test
    fun `no text source carries a NUL byte`() {
        val root = AppSourceTree.repoRoot()
        val offenders = textSources()
            .mapNotNull { file -> nulAt(file)?.let { "${file.relativeTo(root).path}: NUL at byte offset $it" } }
        assertEquals(
            emptyList(),
            offenders,
            "a NUL byte in a text source makes `grep` answer `Binary file … matches` instead of the " +
                "line, so every search of this tree silently skips the file while it still compiles " +
                "and its tests still pass:\n" + offenders.joinToString("\n"),
        )
    }

    /** The offset of the first NUL in [file], or `null` — the offset rather than a flag, because
     * a byte nobody can see is found only by its position, and a message saying merely "somewhere
     * in this file" leaves the reader the search this test exists to spare them. */
    private fun nulAt(file: File): Int? = file.readBytes().indexOfFirst { it == ZERO }.takeIf { it >= 0 }

    private fun textSources(): List<File> =
        AppSourceTree.projectFiles().filter { it.extension.lowercase() in TEXT_EXTENSIONS }

    private companion object {
        const val ZERO: Byte = 0

        val MODULES = listOf("engine", "data", "app")

        /** Every extension the three `src/` trees hold that is text. A new one arriving unlisted
         * is not silently trusted: it is simply not read, and the floor below is what notices if
         * the listed ones stop covering the tree. */
        val TEXT_EXTENSIONS = setOf("kt", "kts", "xml", "json", "txt", "properties", "pro", "md")

        /** Well under the population, so adding or deleting sources does not redden it, and a
         * root that resolved to nothing does. */
        const val MIN_SOURCES = 300
    }
}
