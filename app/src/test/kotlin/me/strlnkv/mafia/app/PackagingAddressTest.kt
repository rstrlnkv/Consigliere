package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The packaging task's citations, in every standing document that carries them, name the lines
 * the build file actually declares the copy task on.
 *
 * **Why these citations are owed a check of their own.** `DocLineTest` pairs an address with an
 * entity its own sentence names, and the sentence that cites these lines, in `ARCHITECTURE.md § Where a built APK lands`, names none: a directory, an APK file-name template
 * and a glob are not identifiers, and that test says so in its own words rather than pretending
 * otherwise. `DocAddressTest` proves only that a cited line exists, which every number under the
 * file's length does. Between the two, these citations are supervised by nobody — and they are the
 * ones most exposed to going wrong without an edit of their own, because they cite the tail of a
 * build file: a line added anywhere above moves all three citations at once while every existing
 * check stays green.
 *
 * That is not a hypothesis. The three citations have been wrong twice already — once naming
 * prose inside the build file's own comment block instead of its code, and once again after a
 * uniform shift applied to repair the first fell fourteen lines short. Both times a person found
 * it by reading, which is the reading this test now does on every run.
 *
 * **What is compared.** The line numbers the documents cite, against the line numbers found
 * by searching the build file for the three constructs the documents' own words describe: the
 * registration of the copy task, the renaming of the file it copies, and the binding of that
 * task to `assemble*`. No line number is written in this file, so a lawful edit that moves the
 * block reddens this test until every citing document follows, and no lawful edit can redden it while
 * the documents are right. At least one document must cite the block, and every document that
 * cites it must cite the same three lines, so two copies of one citation cannot drift apart
 * while each stays true of itself — and a document that stops citing the block, as `CLAUDE.md`
 * did when its orders became pointers to their reasons, is not a failure.
 *
 * The search runs over [AppSourceTree.codeLines], comment lines dropped, the same reader
 * `PackagingCacheTest` uses to read this file's code: a comment that merely quoted one of the
 * five constructs below once matched here over a build file that was otherwise correct, and its
 * author reworded the comment rather than the guard. The two checks that read this file for its
 * code now share one filter instead of two copies free to drift.
 *
 * **Why the citations are found by where they point rather than by the words around them.** Every
 * other address into the build file in any document points above the copy-task block; the
 * block is the file's tail. Selecting citations by that boundary needs no sentence-finding and no
 * list of which paragraph is the packaging one — and a new citation into the block, added by
 * somebody else for a reason of their own, reddens here and is named, which is what a boundary
 * read off the code rather than declared by hand buys.
 *
 * The build file is a declared Gradle input of this task, as are the standing documents.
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
    fun `every document citing the copy task cites its own lines, and one does`() {
        val code = AppSourceTree.codeLines(BUILD_FILE)
        val expected = setOf(
            "${soleLine(code, "registration")}",
            "${soleLine(code, "renaming")}",
            "${soleLine(code, "binding")}-${soleLine(code, "finalizer")}",
        )
        val citing = StandingDocuments.all().filter { citationsIntoTheBlock(it, blockStart(code)).isNotEmpty() }
        assertTrue(citing.isNotEmpty(), "no standing document cites the copy task — the comparison below is over nothing")
        for (doc in citing) {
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
            .filter { it.doc == doc && it.kind != DocAddresses.Kind.FILE && it.text.substringBeforeLast(":") == BUILD_FILE }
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

        /**
         * The constructs the citing sentence describes in words, as they are written in the build file.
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
