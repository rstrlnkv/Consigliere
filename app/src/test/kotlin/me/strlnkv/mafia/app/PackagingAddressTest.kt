package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The packaging order's citations, in both documents that carry it, name the lines the build
 * file actually declares the copy task on.
 *
 * **Why this order is owed a check of its own.** `DocLineTest` pairs an address with an entity
 * its own sentence names, and this sentence names none: a directory, an APK file-name template
 * and a glob are not identifiers, and that test says so in its own words rather than pretending
 * otherwise. `DocAddressTest` proves only that a cited line exists, which every number under the
 * file's length does. Between the two, this one order is supervised by nobody — and it is the
 * order most exposed to going wrong without an edit of its own, because it cites the tail of a
 * build file: a line added anywhere above moves all three citations at once while every existing
 * check stays green.
 *
 * That is not a hypothesis. The three citations have been wrong twice already — once naming
 * prose inside the build file's own comment block instead of its code, and once again after a
 * uniform shift applied to repair the first fell fourteen lines short. Both times a person found
 * it by reading, which is the reading this test now does on every run.
 *
 * **What is compared.** The line numbers the two documents cite, against the line numbers found
 * by searching the build file for the three constructs the documents' own words describe: the
 * registration of the copy task, the renaming of the file it copies, and the binding of that
 * task to `assemble*`. No line number is written in this file, so a lawful edit that moves the
 * block reddens this test until both documents follow, and no lawful edit can redden it while
 * the documents are right. Both documents must cite the same three lines, so the two copies of
 * one order cannot drift apart while each stays true of itself.
 *
 * The search runs over [AppSourceTree.codeLines], comment lines dropped, the same reader
 * `PackagingCacheTest` uses to read this file's code: a comment that merely quoted one of the
 * five constructs below once matched here over a build file that was otherwise correct, and its
 * author reworded the comment rather than the guard. The two checks that read this file for its
 * code now share one filter instead of two copies free to drift.
 *
 * **Why the citations are found by where they point rather than by the words around them.** Every
 * other address into the build file in either document points above the copy-task block; the
 * block is the file's tail. Selecting citations by that boundary needs no sentence-finding and no
 * list of which paragraph is the packaging one — and a new citation into the block, added by
 * somebody else for a reason of their own, reddens here and is named, which is what a boundary
 * read off the code rather than declared by hand buys.
 *
 * The build file is a declared Gradle input of this task, as are the four documents.
 */
class PackagingAddressTest {

    @Test
    fun `the reader finds the copy task where the build file declares it`() {
        val file = AppSourceTree.file(BUILD_FILE)
        assertTrue(file.isFile, "no $BUILD_FILE under ${AppSourceTree.repoRoot().absolutePath} — reading nothing")
        assertTrue(
            file.readLines().size > MIN_BUILD_LINES,
            "$BUILD_FILE holds only ${file.readLines().size} lines — reading almost nothing",
        )
        val code = AppSourceTree.codeLines(BUILD_FILE)
        for ((name, pattern) in CONSTRUCTS) {
            assertEquals(
                1, linesMatching(code, pattern).size,
                "$name was found ${linesMatching(code, pattern).size} times in $BUILD_FILE's code by " +
                    "$pattern — the search below names the wrong line or none",
            )
        }
        assertTrue(
            blockStart(code) < soleLine(code, "registration"),
            "the copy-task loop opens after the registration inside it — the reader is misreading the block",
        )
    }

    @Test
    fun `both documents cite the copy task's own lines and cite the same ones`() {
        val code = AppSourceTree.codeLines(BUILD_FILE)
        val expected = setOf(
            "${soleLine(code, "registration")}",
            "${soleLine(code, "renaming")}",
            "${soleLine(code, "binding")}-${soleLine(code, "finalizer")}",
        )
        for (doc in DOCS) {
            assertEquals(
                expected, citationsIntoTheBlock(doc, blockStart(code)),
                "$doc cites the packaging task at lines that are not the ones $BUILD_FILE declares it on. " +
                    "The copy task is registered at line ${soleLine(code, "registration")}, the file is " +
                    "renamed at ${soleLine(code, "renaming")}, and the binding to `assemble*` spans " +
                    "${soleLine(code, "binding")}-${soleLine(code, "finalizer")}. Repoint the order in " +
                    "every document that carries it — reading the three lines rather than shifting the old " +
                    "numbers, which is how they went wrong last time.",
            )
        }
    }

    /** Every `$BUILD_FILE:<spec>` [doc] cites whose first line falls at or below [from] — the
     * copy-task block being the file's tail, that boundary is the packaging order and nothing
     * else, without a paragraph having to be identified by its words. */
    private fun citationsIntoTheBlock(doc: String, from: Int): Set<String> =
        DocAddresses.addresses
            .filter { it.doc == doc && it.text.substringBeforeLast(":") == BUILD_FILE }
            .map { it.text.substringAfterLast(":") }
            .filter { DocAddresses.lineNumbers(it).min() >= from }
            .toSet()

    private fun blockStart(code: List<Pair<Int, String>>): Int = soleLine(code, "loop")

    private fun soleLine(code: List<Pair<Int, String>>, name: String): Int =
        linesMatching(code, CONSTRUCTS.getValue(name)).single()

    private fun linesMatching(code: List<Pair<Int, String>>, pattern: Regex): List<Int> =
        code.filter { (_, text) -> pattern.containsMatchIn(text) }.map { it.first }

    private companion object {
        const val BUILD_FILE = "app/build.gradle.kts"

        /** The documents that carry this order. Both, deliberately: an order written twice is
         * checked in both copies or the copy nobody checks is the one that drifts. */
        val DOCS = listOf("CLAUDE.md", "ARCHITECTURE.md")

        /**
         * The constructs the order describes in words, as they are written in the build file.
         * Each must occur exactly once, which the canary above requires: a pattern matching twice
         * would make `single()` throw with nothing said about why, and a pattern matching nothing
         * would leave the comparison below reading an empty set.
         */
        val CONSTRUCTS = mapOf(
            "loop" to Regex("""listOf\("debug", "release"\)\.forEach"""),
            "registration" to Regex("""tasks\.register<Copy>\("collect"""),
            "renaming" to Regex("""rename \{"""),
            "binding" to Regex("""tasks\.matching \{"""),
            "finalizer" to Regex("""finalizedBy\(collect\)"""),
        )

        /** A floor on the build file, so a truncated or unreadable one fails here rather than
         * letting the search below find nothing and say nothing. */
        const val MIN_BUILD_LINES = 100
    }
}
